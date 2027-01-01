package com.fitdecoded.india.domain

/**
 * Food words as a phone set to Hindi, Marathi or Gujarati writes them ("2 रोटी और 1 कटोरी दाल", "૨ રોટલી"), turned into the
 * spelling the food list uses. Words that aren't listed stay as they are, so nothing is guessed.
 */
object IndianScriptWords {
    private val words: Map<String, String> = """
        और=, व=, आणि=, अने=, અને=, ને=, के साथ=, साथ=, સાથે=,
        एक=1 दो=2 दोन=2 तीन=3 चार=4 पांच=5 पाँच=5 पाच=5 छह=6 छः=6 आधा=0.5 आधी=0.5 अर्धा=0.5 डेढ़=1.5 डेढ=1.5 ढाई=2.5
        એક=1 બે=2 ત્રણ=3 ચાર=4 પાંચ=5 છ=6 અડધો=0.5 અડધી=0.5 અડધું=0.5 દોઢ=1.5 અઢી=2.5
        कटोरी=katori कटोरा=bowl वाटी=vati गिलास=glass ग्लास=glass कप=cup प्लेट=plate चम्मच=tsp चमचा=tbsp टुकड़ा=piece टुकड़े=pieces मुट्ठी=handful पीस=piece ग्राम=g किलो=kg
        વાટકી=vatki વાટકો=bowl ગ્લાસ=glass કપ=cup પ્લેટ=plate ચમચી=tsp ચમચો=tbsp મુઠ્ઠી=handful ગ્રામ=g કિલો=kg
        रोटी=roti रोटियां=roti रोटियाँ=roti चपाती=chapati पोळी=chapati फुल्का=phulka पराठा=paratha पराठे=paratha परांठा=paratha नान=naan पूरी=puri पूड़ी=puri भाकरी=bhakri ब्रेड=bread पाव=pav
        રોટલી=roti રોટલો=rotlo રોટલા=rotla ભાખરી=bhakhri પરાઠા=paratha પૂરી=puri બ્રેડ=bread થેપલા=thepla થેપલું=thepla
        दाल=dal चावल=rice भात=rice खिचड़ी=khichdi खिचडी=khichdi पुलाव=pulao बिरयानी=biryani पोहा=poha पोहे=poha उपमा=upma इडली=idli डोसा=dosa सांभर=sambar सांबर=sambar वड़ा=vada ढोकला=dhokla
        દાળ=dal ભાત=rice ખીચડી=khichdi પુલાવ=pulao બિરયાની=biryani પૌંઆ=poha પૌવા=poha ઉપમા=upma ઈડલી=idli ઇડલી=idli ઢોસા=dosa ઢોંસા=dosa સાંભાર=sambar ઢોકળા=dhokla ખમણ=khaman હાંડવો=handvo ગાંઠિયા=gathiya ફાફડા=fafda
        राजमा=rajma छोले=chole चना=chana चने=chana सब्जी=sabzi सब्ज़ी=sabzi आलू=aloo बटाटा=batata गोभी=gobi भिंडी=bhindi पालक=palak मटर=matar बैंगन=baingan पनीर=paneer कढ़ी=kadhi सलाद=salad प्याज=onion टमाटर=tomato
        શાક=sabzi બટાકા=potato બટેટા=potato ભીંડા=bhindi પાલક=palak વટાણા=matar રીંગણ=ringan પનીર=paneer કઢી=kadhi સલાડ=salad ચણા=chana
        दूध=milk दही=dahi छाछ=chaas ताक=chaas लस्सी=lassi घी=ghee मक्खन=butter चाय=chai चहा=chai कॉफी=coffee पानी=water अंडा=egg अंडे=egg अंडी=egg चिकन=chicken मछली=fish मटन=mutton
        દૂધ=milk દહીં=dahi છાશ=chaas લસ્સી=lassi ઘી=ghee માખણ=butter ચા=chai કોફી=coffee ઈંડું=egg ઈંડા=egg ચિકન=chicken
        केला=banana केले=banana सेब=apple सफरचंद=apple आम=mango संतरा=orange पपीता=papaya अमरूद=guava अंगूर=grapes तरबूज=watermelon बादाम=badam काजू=cashew मूंगफली=peanuts शेंगदाणे=peanuts अखरोट=walnuts समोसा=samosa समोसे=samosa
        કેળું=banana કેળા=banana સફરજન=apple કેરી=mango સંતરા=orange પપૈયું=papaya જામફળ=guava બદામ=badam કાજુ=cashew સીંગ=peanuts સમોસા=samosa
    """.trim().split(Regex("\\s+")).filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }

    private val script = Regex("[\\u0900-\\u097F\\u0A80-\\u0AFF]")
    private val word = Regex("[\\u0900-\\u0963\\u0970-\\u097F\\u0A80-\\u0AE5\\u0AF0-\\u0AFF]+")

    fun toLatin(text: String): String {
        if (!script.containsMatchIn(text)) return text
        val digits = text.map { when (it) { in '०'..'९' -> '0' + (it - '०'); in '૦'..'૯' -> '0' + (it - '૦'); else -> it } }.joinToString("")
        return word.replace(digits) { words[it.value] ?: it.value }
    }
}
