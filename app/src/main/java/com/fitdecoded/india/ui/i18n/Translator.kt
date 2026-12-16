package com.fitdecoded.india.ui.i18n

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.coroutines.resume

/**
 * App language: English, Hindi or Gujarati. Every piece of text the app shows passes through [lookup]
 * (via the app's own Text composable), so the whole app, including exercise, recipe and first-aid
 * content, appears in the chosen language. Key labels come from a hand-written glossary; everything
 * else is translated on the device with Google ML Kit (the language model downloads once, about 30 MB,
 * then works offline; nothing is sent to a server) and cached. Until a phrase is ready it shows in English.
 */
object Translator {
    enum class Lang(val code: String, val label: String, val englishName: String, internal val mlkit: String?) {
        EN("en", "English", "English", null),
        HI("hi", "हिन्दी", "Hindi", TranslateLanguage.HINDI),
        GU("gu", "ગુજરાતી", "Gujarati", TranslateLanguage.GUJARATI);
        companion object { fun of(code: String?) = entries.firstOrNull { it.code == code } ?: EN }
    }

    sealed interface Status { data object Ready : Status; data object Downloading : Status; data class Failed(val message: String) : Status }

    var lang by mutableStateOf(Lang.EN); private set
    var status by mutableStateOf<Status>(Status.Ready); private set

    private val cache = mutableStateMapOf<String, String>()
    private val pending = LinkedHashSet<String>()
    private val queue = Channel<Pair<Int, String>>(Channel.UNLIMITED)
    private var generation = 0
    private var client: com.google.mlkit.nl.translate.Translator? = null
    private var ready = false
    private var saveJob: Job? = null
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val latin = Regex("[A-Za-z]")

    fun init(context: Context) {
        app = context.applicationContext
        val l = Lang.of(app.getSharedPreferences("fd_lang", Context.MODE_PRIVATE).getString("lang", "en"))
        scope.launch { worker() }
        apply(l)
    }

    fun setLanguage(l: Lang) {
        if (l == lang) { if (status is Status.Failed) apply(l); return }
        app.getSharedPreferences("fd_lang", Context.MODE_PRIVATE).edit().putString("lang", l.code).apply()
        apply(l)
    }

    private fun apply(l: Lang) {
        generation++
        lang = l
        ready = false
        pending.clear(); cache.clear()
        client?.close(); client = null
        if (l == Lang.EN) { status = Status.Ready; return }
        loadCache(l)
        val c = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(l.mlkit!!).build())
        client = c
        status = Status.Downloading
        val gen = generation
        c.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                if (gen != generation) return@addOnSuccessListener
                ready = true; status = Status.Ready
                synchronized(pending) { pending.toList() }.forEach { queue.trySend(gen to it) }
            }
            .addOnFailureListener {
                if (gen != generation) return@addOnFailureListener
                status = Status.Failed("Couldn't download the ${l.englishName} language pack. Connect to the internet and try again.")
            }
    }

    /** The text in the current language, or the English text while its translation is being prepared. */
    fun lookup(text: String): String {
        val l = lang
        if (l == Lang.EN || text.isBlank() || !latin.containsMatchIn(text) || text.length > 4000) return text
        glossary(l, text)?.let { return it }
        cache[text]?.let { return it }
        request(text)
        return text
    }

    /** For messages shown outside composables (snackbars): waits briefly for the translation. */
    suspend fun translate(text: String): String {
        if (lang == Lang.EN || !latin.containsMatchIn(text)) return text
        glossary(lang, text)?.let { return it }
        cache[text]?.let { return it }
        request(text)
        return withTimeoutOrNull(2500) { snapshotFlow { cache[text] }.filterNotNull().first() } ?: text
    }

    /** Extra instruction for the AI so answers come back in the chosen language. */
    fun aiInstruction(): String = if (lang == Lang.EN) "" else
        " Reply in ${lang.englishName} (${lang.label} script), in simple everyday words; keep exercise names, numbers and units (kg, g, kcal) as they are."

    private fun request(text: String) {
        if (pending.add(text) && ready) queue.trySend(generation to text)
    }

    private suspend fun worker() {
        for ((gen, text) in queue) {
            if (gen != generation) continue
            val c = client ?: continue
            val out = translateMasked(c, text)
            if (gen != generation) continue
            pending.remove(text)
            if (out != null) { cache[text] = out; scheduleSave() }
        }
    }

    /** Numbers are kept exactly: ML Kit sometimes rewrites digits, so they're swapped back afterwards when the count matches. */
    private suspend fun translateMasked(c: com.google.mlkit.nl.translate.Translator, text: String): String? {
        val raw = suspendCancellableCoroutine<String?> { cont ->
            c.translate(text).addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resume(null) }
        } ?: return null
        val src = Regex("\\d+(?:[.,]\\d+)?").findAll(text).map { it.value }.toList()
        val dst = Regex("[\\d०-९૦-૯]+(?:[.,][\\d०-९૦-૯]+)?").findAll(raw).toList()
        if (src.isEmpty() || src.size != dst.size) return raw
        val sb = StringBuilder(raw)
        dst.indices.reversed().forEach { i -> sb.replace(dst[i].range.first, dst[i].range.last + 1, src[i]) }
        return sb.toString()
    }

    private fun file(l: Lang) = File(app.filesDir, "i18n_${l.code}.json")

    private fun loadCache(l: Lang) {
        runCatching {
            val f = file(l); if (!f.exists()) return
            Json.parseToJsonElement(f.readText()).jsonObject.forEach { (k, v) -> cache[k] = v.jsonPrimitive.content }
        }
    }

    private fun scheduleSave() {
        val l = lang
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(3000)
            // Phrases with numbers change all the time (e.g. "1200 ml to go"); only reusable ones are stored.
            val snapshot = cache.filterKeys { k -> k.none { it.isDigit() } }.entries.toList().takeLast(6000)
            withContext(Dispatchers.IO) {
                runCatching { file(l).writeText(JsonObject(snapshot.associate { it.key to JsonPrimitive(it.value) }).toString()) }
            }
        }
    }

    private fun glossary(l: Lang, text: String): String? = when (l) {
        Lang.HI -> HI[text.trim().lowercase()]
        Lang.GU -> GU[text.trim().lowercase()]
        Lang.EN -> null
    }

    // Hand-written translations for the most visible labels, so navigation reads naturally.
    private val HI = mapOf(
        "home" to "होम", "train" to "ट्रेनिंग", "fuel" to "आहार", "progress" to "प्रगति", "profile" to "प्रोफ़ाइल", "settings" to "सेटिंग्स",
        "workout" to "वर्कआउट", "water" to "पानी", "sleep" to "नींद", "protein" to "प्रोटीन", "calories" to "कैलोरी", "carbs" to "कार्ब्स",
        "fat" to "फैट", "fibre" to "फाइबर", "breakfast" to "नाश्ता", "lunch" to "दोपहर का खाना", "dinner" to "रात का खाना", "snack" to "स्नैक",
        "save" to "सेव करें", "cancel" to "रद्द करें", "delete" to "हटाएँ", "add" to "जोड़ें", "done" to "हो गया", "back" to "वापस", "search" to "खोजें",
        "add weight" to "वज़न जोड़ें", "snap food" to "खाने की फ़ोटो", "add meal" to "भोजन जोड़ें", "first aid" to "प्राथमिक उपचार", "ai coach" to "AI कोच",
        "health & first aid" to "स्वास्थ्य और प्राथमिक उपचार", "your coach today" to "आज आपका कोच", "trainer" to "ट्रेनर", "dietitian" to "डाइटिशियन",
        "recovery" to "रिकवरी", "health" to "स्वास्थ्य", "ask" to "पूछें", "language" to "भाषा", "body" to "शरीर", "nutrition today" to "आज का पोषण",
        "today's workout" to "आज का वर्कआउट", "lifestyle" to "जीवनशैली", "fasting" to "उपवास", "i did it" to "मैंने कर लिया", "how" to "कैसे",
        "exercise library" to "व्यायाम लाइब्रेरी", "recipe library" to "रेसिपी लाइब्रेरी", "weight" to "वज़न", "coach" to "कोच", "sets" to "सेट",
        "reps" to "रेप्स", "rest" to "आराम", "time" to "समय", "level" to "स्तर", "equipment" to "उपकरण", "how to" to "कैसे करें", "safety" to "सुरक्षा",
        "all" to "सभी", "challenges & habits" to "चुनौतियाँ और आदतें", "reports" to "रिपोर्ट", "recipes" to "रेसिपी", "meal plan" to "भोजन योजना",
        "avoid" to "इनसे बचें", "see a doctor if" to "डॉक्टर को दिखाएँ अगर", "what to do" to "क्या करें", "do this now" to "अभी यह करें",
        "emergency" to "आपातकाल", "ambulance" to "एम्बुलेंस", "undo" to "वापस लें", "start" to "शुरू", "finish" to "पूरा",
        "today" to "आज", "you" to "आप", "log" to "लॉग", "log anything" to "कुछ भी लॉग करें", "activity log" to "गतिविधि लॉग",
        "jump to" to "यहाँ जाएँ", "jump to a feature" to "किसी फ़ीचर पर जाएँ", "all features" to "सभी फ़ीचर", "new to you" to "आपके लिए नया",
        "one tap" to "एक टैप", "open to log" to "लॉग करने के लिए खोलें", "everything you logged" to "आपने जो कुछ लॉग किया",
        "nothing logged here yet" to "यहाँ अभी कुछ लॉग नहीं हुआ", "show older" to "पुराना दिखाएँ", "show older entries" to "पुरानी एंट्री दिखाएँ",
        "food" to "भोजन", "training" to "ट्रेनिंग", "start fast" to "उपवास शुरू करें", "end fast" to "उपवास खत्म करें",
        "fast started" to "उपवास शुरू हुआ", "fast ended" to "उपवास खत्म हुआ", "logged" to "लॉग हो गया", "supplements" to "सप्लीमेंट",
        "medicines" to "दवाइयाँ", "measurements" to "माप", "progress photo" to "प्रगति फ़ोटो", "scale photo" to "तराज़ू की फ़ोटो",
        "steps & cardio" to "कदम और कार्डियो", "vitals & labs" to "वाइटल्स और लैब", "saved combo" to "सेव किया कॉम्बो", "search food" to "खाना खोजें",
        "snap a meal" to "भोजन की फ़ोटो लें", "barcode" to "बारकोड", "breathing" to "श्वास", "cycle" to "मासिक चक्र",
        "share usage analytics" to "उपयोग की जानकारी साझा करें",
    )
    private val GU = mapOf(
        "home" to "હોમ", "train" to "ટ્રેનિંગ", "fuel" to "આહાર", "progress" to "પ્રગતિ", "profile" to "પ્રોફાઇલ", "settings" to "સેટિંગ્સ",
        "workout" to "વર્કઆઉટ", "water" to "પાણી", "sleep" to "ઊંઘ", "protein" to "પ્રોટીન", "calories" to "કેલરી", "carbs" to "કાર્બ્સ",
        "fat" to "ચરબી", "fibre" to "ફાઇબર", "breakfast" to "નાસ્તો", "lunch" to "બપોરનું ભોજન", "dinner" to "રાતનું ભોજન", "snack" to "નાસ્તો",
        "save" to "સેવ કરો", "cancel" to "રદ કરો", "delete" to "કાઢી નાખો", "add" to "ઉમેરો", "done" to "થઈ ગયું", "back" to "પાછા", "search" to "શોધો",
        "add weight" to "વજન ઉમેરો", "snap food" to "ખોરાકનો ફોટો", "add meal" to "ભોજન ઉમેરો", "first aid" to "પ્રાથમિક સારવાર", "ai coach" to "AI કોચ",
        "health & first aid" to "આરોગ્ય અને પ્રાથમિક સારવાર", "your coach today" to "આજે તમારો કોચ", "trainer" to "ટ્રેનર", "dietitian" to "ડાયટિશિયન",
        "recovery" to "રિકવરી", "health" to "આરોગ્ય", "ask" to "પૂછો", "language" to "ભાષા", "body" to "શરીર", "nutrition today" to "આજનું પોષણ",
        "today's workout" to "આજનું વર્કઆઉટ", "lifestyle" to "જીવનશૈલી", "fasting" to "ઉપવાસ", "i did it" to "મેં કરી લીધું", "how" to "કેવી રીતે",
        "exercise library" to "કસરત લાઇબ્રેરી", "recipe library" to "રેસીપી લાઇબ્રેરી", "weight" to "વજન", "coach" to "કોચ", "sets" to "સેટ",
        "reps" to "રેપ્સ", "rest" to "આરામ", "time" to "સમય", "level" to "સ્તર", "equipment" to "સાધનો", "how to" to "કેવી રીતે કરવું", "safety" to "સલામતી",
        "all" to "બધા", "challenges & habits" to "પડકારો અને ટેવો", "reports" to "રિપોર્ટ", "recipes" to "રેસીપી", "meal plan" to "ભોજન યોજના",
        "avoid" to "આનાથી બચો", "see a doctor if" to "ડૉક્ટરને બતાવો જો", "what to do" to "શું કરવું", "do this now" to "હમણાં આ કરો",
        "emergency" to "કટોકટી", "ambulance" to "એમ્બ્યુલન્સ", "undo" to "પાછું લો", "start" to "શરૂ", "finish" to "પૂર્ણ",
        "today" to "આજે", "you" to "તમે", "log" to "લૉગ", "log anything" to "કંઈપણ લૉગ કરો", "activity log" to "પ્રવૃત્તિ લૉગ",
        "jump to" to "અહીં જાઓ", "jump to a feature" to "કોઈ ફીચર પર જાઓ", "all features" to "બધા ફીચર", "new to you" to "તમારા માટે નવું",
        "one tap" to "એક ટેપ", "open to log" to "લૉગ કરવા ખોલો", "everything you logged" to "તમે લૉગ કરેલું બધું",
        "nothing logged here yet" to "અહીં હજી કંઈ લૉગ થયું નથી", "show older" to "જૂનું બતાવો", "show older entries" to "જૂની એન્ટ્રી બતાવો",
        "food" to "ખોરાક", "training" to "ટ્રેનિંગ", "start fast" to "ઉપવાસ શરૂ કરો", "end fast" to "ઉપવાસ પૂરો કરો",
        "fast started" to "ઉપવાસ શરૂ થયો", "fast ended" to "ઉપવાસ પૂરો થયો", "logged" to "લૉગ થયું", "supplements" to "સપ્લીમેન્ટ",
        "medicines" to "દવાઓ", "measurements" to "માપ", "progress photo" to "પ્રગતિ ફોટો", "scale photo" to "વજનકાંટાનો ફોટો",
        "steps & cardio" to "પગલાં અને કાર્ડિયો", "vitals & labs" to "વાઇટલ્સ અને લેબ", "saved combo" to "સેવ કરેલ કોમ્બો", "search food" to "ખોરાક શોધો",
        "snap a meal" to "ભોજનનો ફોટો લો", "barcode" to "બારકોડ", "breathing" to "શ્વાસ", "cycle" to "માસિક ચક્ર",
        "share usage analytics" to "ઉપયોગની માહિતી શેર કરો",
    )
}
