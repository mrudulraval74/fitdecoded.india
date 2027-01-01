package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.util.Dates

/**
 * Offline health safety screen used by every workout and meal suggestion, with or without AI.
 *
 * It reads what the user has already entered on this phone (medical conditions, injuries, medicines, the latest
 * vitals and lab results, watch resting heart rate / SpO2, age and BMI) and turns it into:
 *  - [Result.stopToday]: red flags that mean "no training today, talk to a doctor" (e.g. BP 180/110+, very high or low
 *    blood sugar, SpO2 under 92 %, resting heart rate 120+). Suggestions become rest days.
 *  - exercise rules: movements to leave out ([Result.exerciseAvoid], matched against exercise name and muscles) and
 *    whether to keep effort moderate ([Result.lowerIntensity]).
 *  - meal rules: foods to leave out ([Result.foodAvoid], matched against food names), swaps (white → brown rice) and
 *    whether to skip protein-powder boosters ([Result.noProteinBoost]).
 *  - plain-language [Result.cautions] and [Result.mealNotes] that explain each change to the user.
 *
 * Thresholds follow common published guidance (ACC/AHA blood pressure categories, ADA glucose and HbA1c cut-offs,
 * ACSM pre-participation screening). It is a conservative filter, not a diagnosis. Pure Kotlin (unit tested);
 * nothing here leaves the phone.
 */
object HealthScreening {

    /**
     * Screening questions asked during onboarding (PAR-Q style) and their keywords in the conditions text.
     * [explanation] says in plain words what a less familiar name means. It is only shown, never saved: the saved
     * text is [label], which [matches] reads back.
     */
    enum class Condition(val label: String, val keywords: List<String>, val explanation: String? = null) {
        HEART("Heart condition", listOf("heart", "cardiac", "angina", "arrhythm", "stent", "bypass", "pacemaker", "valve")),
        CHEST_PAIN("Chest pain during activity", listOf("chest pain")),
        DIZZINESS("Dizziness or fainting", listOf("dizz", "faint", "syncope", "blackout")),
        HIGH_BP("High blood pressure", listOf("hypertension", "high bp", "high blood pressure", "blood pressure")),
        DIABETES("Diabetes / high sugar", listOf("diabet", "high sugar", "blood sugar", "prediabet", "insulin resist")),
        CHOLESTEROL("High cholesterol", listOf("cholesterol", "lipid", "triglycer")),
        ASTHMA("Asthma / breathing", listOf("asthma", "copd", "breathing", "bronch")),
        THYROID("Thyroid", listOf("thyroid", "hypothyroid", "hyperthyroid")),
        KIDNEY("Kidney disease", listOf("kidney", "renal", "ckd", "dialysis")),
        PREGNANCY("Pregnant or recently gave birth", listOf("pregnan", "postpartum", "post-partum", "gave birth")),
        PCOS("PCOS / PCOD", listOf("pcos", "pcod"), "PCOS / PCOD: a hormone condition that can affect periods and weight"),
        JOINTS("Joint, back or bone problem", listOf("arthritis", "joint", "slip disc", "slipped disc", "disc", "sciatica", "spondyl")),
        OSTEOPOROSIS("Osteoporosis", listOf("osteopor", "osteopen"), "Osteoporosis: weak bones that break easily"),
        HERNIA("Hernia", listOf("hernia")),
        GOUT("Gout / high uric acid", listOf("gout", "uric"), "Gout: sudden, painful joint swelling"),
        ;

        fun matches(text: String) = keywords.any { it in text }
    }

    data class Input(
        val age: Int? = null,
        val bmi: Double? = null,
        /** Medical conditions, injuries and training notes, free text (any case). */
        val conditions: String = "",
        val medicines: List<String> = emptyList(),
        /** Latest value per biomarker key ([Biomarkers.TYPES]); second value is diastolic BP. */
        val vitals: Map<String, Pair<Double, Double?>> = emptyMap(),
        val restingHr: Double? = null,
        val spo2: Double? = null,
    )

    data class Result(
        val stopToday: List<String>,
        val cautions: List<String>,
        val needsDoctorClearance: Boolean,
        val lowerIntensity: Boolean,
        val exerciseAvoid: Set<String>,
        val foodAvoid: Set<String>,
        val foodSwaps: Map<String, String>,
        val noProteinBoost: Boolean,
        val mealNotes: List<String>,
        val conditions: Set<Condition>,
        /** What the calorie and protein targets must respect (see [BodyCalculator.targets]). */
        val intake: IntakeLimits = IntakeLimits(),
    ) {
        val isClear get() = stopToday.isEmpty() && cautions.isEmpty() && mealNotes.isEmpty()

        fun exerciseOk(name: String, primaryMuscle: String = "", secondaryMuscles: String = ""): Boolean {
            if (exerciseAvoid.isEmpty()) return true
            val n = name.lowercase(); val m = "${primaryMuscle.lowercase()} ${secondaryMuscles.lowercase()}"
            return exerciseAvoid.none { w -> w in n || (w.length > 4 && w in m) }
        }

        fun foodOk(f: FoodItem): Boolean = foodNameOk(f.name)

        fun foodNameOk(name: String): Boolean {
            if (foodAvoid.isEmpty()) return true
            val n = name.lowercase()
            val unsweetened = listOf("no sugar", "sugar-free", "sugar free", "unsweetened", "without sugar").any { it in n }
            return foodAvoid.none { w -> w in n && !(w == "sugar" && unsweetened) }
        }

        /** One line for the AI health context. */
        fun summary(): String = buildList {
            if (stopToday.isNotEmpty()) add("STOP today: " + stopToday.joinToString(" "))
            if (needsDoctorClearance) add("Needs doctor clearance before hard exercise.")
            if (lowerIntensity) add("Keep exercise moderate (no maximal lifts, leave 3 reps in reserve).")
            if (exerciseAvoid.isNotEmpty()) add("Avoid exercises containing: ${exerciseAvoid.sorted().joinToString()}.")
            if (foodAvoid.isNotEmpty()) add("Avoid foods containing: ${foodAvoid.sorted().joinToString()}.")
            if (intake.noDeficit) add("No calorie deficit or weight-loss advice.")
            intake.maxProteinPerKg?.let { add("Protein at most $it g per kg of body weight a day unless the doctor set another amount.") }
        }.joinToString(" ")
    }

    /** Limits on the daily targets that come from a health condition. */
    data class IntakeLimits(
        /** Never eat below maintenance: pregnancy, the months after birth, or already underweight. */
        val noDeficit: Boolean = false,
        /** Kidney disease: the most protein to suggest per kg of body weight. */
        val maxProteinPerKg: Double? = null,
    )

    /** Underweight starts here (WHO), so weight loss is never the plan below it. */
    const val UNDERWEIGHT_BMI = 18.5
    /** KDIGO 2024: about 0.8 g/kg a day in chronic kidney disease. On dialysis more is lost, so KDOQI 2020 gives 1.0–1.2. */
    private const val KIDNEY_PROTEIN = 0.8
    private const val DIALYSIS_PROTEIN = 1.0

    private val BETA_BLOCKERS = listOf("metoprolol", "atenolol", "propranolol", "bisoprolol", "nebivolol", "carvedilol", "labetalol")
    private val HYPO_RISK = listOf("insulin", "glimepiride", "gliclazide", "glibenclamide", "glipizide", "glyburide")
    private val BLOOD_THINNERS = listOf("warfarin", "acenocoumarol", "apixaban", "rivaroxaban", "dabigatran", "clopidogrel", "ticagrelor", "prasugrel")

    private val SALTY = setOf("pickle", "achar", "papad", "namkeen", "bhujia", "chips", "instant noodles", "maggi", "salted")
    private val SUGARY = setOf("sugar", "jalebi", "gulab jamun", "rasgulla", "ladoo", "laddu", "barfi", "halwa", "kheer", "soft drink", "cola", "juice", "sweetened", "mithai", "candy", "chocolate",
        "katli", "rasmalai", "rajbhog", "peda", "penda", "kalakand", "basundi", "rabri", "shrikhand", "amrakhand", "mohanthal", "mohan thal", "mysore pak", "gund pak", "kopra pak", "ghari", "ghevar", "malpua", "imarti", "motichoor", "payasam", "payesh", "phirni", "dudhpak", "doodhpak", "mishti", "sandesh", "puran poli", "sheera", "sheero", "petha", "chikki", "murabba", "gulkand",
        "ice cream", "kulfi", "custard", "cake", "pastry", "muffin", "donut", "brownie", "biscuit", "cookie", "syrup", "honey (", "jaggery", "jam /", "milkshake", "sharbat", "energy drink", "fruit drink", "lemon-lime soda", "glucose powder")
    private val FRIED = setOf("fried", "pakora", "pakoda", "samosa", "puri", "bhatura", "kachori", "vada", "bhaji", "malai", "cream", "butter chicken", "vanaspati")
    private val HIGH_PURINE = setOf("mutton", "liver", "prawn", "shrimp", "crab", "organ", "sardine", "anchov")

    private val HIGH_IMPACT = setOf("jump", "burpee", "sprint", "box", "plyo", "skater", "tuck", "bound")
    private val SPINAL_FLEXION = setOf("crunch", "sit-up", "situp", "v-up", "toe touch", "jackknife", "russian twist")
    private val HEAVY_STRAIN = setOf("deadlift", "good morning", "rack pull", "clean", "snatch", "jerk")
    private val INVERTED = setOf("handstand", "headstand", "decline")

    fun screen(i: Input): Result {
        val text = i.conditions.lowercase()
        val meds = i.medicines.joinToString(" ").lowercase()
        val conds = Condition.entries.filter { it.matches(text) }.toMutableSet()
        val stop = mutableListOf<String>()
        val cautions = mutableListOf<String>()
        val meal = mutableListOf<String>()
        val exAvoid = mutableSetOf<String>()
        val foodAvoid = mutableSetOf<String>()
        val swaps = mutableMapOf<String, String>()
        var doctor = false
        var lower = false
        var noBoost = false
        var noDeficit = false
        var maxProtein: Double? = null

        // ---- Vitals and lab results -------------------------------------------------------------------------
        i.vitals["blood_pressure"]?.let { (sys, dia) ->
            val d = dia ?: 0.0
            when {
                sys >= 180 || d >= 110 -> stop += "Your last blood pressure (${sys.toInt()}/${d.toInt()}) is in the crisis range. Don't train today; see a doctor soon, or call 112 with chest pain, breathlessness or a severe headache."
                sys >= 140 || d >= 90 -> { conds += Condition.HIGH_BP; lower = true }
                sys >= 130 || d >= 80 -> conds += Condition.HIGH_BP
                sys < 90 || (dia != null && d < 60) -> cautions += "Your blood pressure was low. Drink water, warm up slowly and stand up gradually between exercises."
            }
        }
        val fasting = i.vitals["fasting_glucose"]?.first
        val post = i.vitals["postmeal_glucose"]?.first
        val hba1c = i.vitals["hba1c"]?.first
        when {
            (fasting != null && fasting >= 250) || (post != null && post >= 300) ->
                stop += "Your last blood sugar was very high. Don't do hard exercise until it's under control; check with your doctor, or call 112 with vomiting, drowsiness or confusion."
            (fasting != null && fasting < 70) ->
                stop += "Your last fasting sugar was low (${fasting.toInt()} mg/dL). Have something sweet now, check again, and don't train while it's low. Call 112 for fainting or confusion."
            (post != null && post < 70) ->
                stop += "Your last sugar after a meal was low (${post.toInt()} mg/dL). Have something sweet now, check again, and don't train while it's low. Call 112 for fainting or confusion."
        }
        if ((fasting != null && fasting >= 100) || (post != null && post >= 140) || (hba1c != null && hba1c >= 5.7)) conds += Condition.DIABETES
        if (listOf("ldl", "total_chol", "triglycerides").any { k -> i.vitals[k]?.let { (v, _) -> v > (Biomarkers.byKey(k)?.maxNormal ?: Double.MAX_VALUE) } == true }) conds += Condition.CHOLESTEROL
        val hb = i.vitals["hemoglobin"]?.first
        val ferritin = i.vitals["ferritin"]?.first
        when {
            hb != null && hb < 8 -> stop += "Your hemoglobin (${hb}) is very low. Please see a doctor before exercising."
            hb != null && hb < 10 -> { lower = true; cautions += "Low hemoglobin can make you tire and feel breathless sooner, so workouts are kept moderate." }
        }
        if ((hb != null && hb < 12) || (ferritin != null && ferritin < 20))
            meal += "Low iron markers: include iron-rich foods (dal, rajma, chana, green leafy vegetables, eggs or meat if you eat them) with vitamin C (lemon, amla, orange), and keep tea or coffee away from meals."
        i.vitals["tsh"]?.let { (v, _) ->
            if (v > 4.5 || v < 0.4) { conds += Condition.THYROID; cautions += "Your TSH is outside the typical range. Ask your doctor whether your thyroid treatment needs a review; energy for training may vary." }
        }
        i.vitals["vit_d"]?.let { (v, _) -> if (v < 30) meal += "Vitamin D is low: get 15–20 minutes of morning sun and ask your doctor about a supplement." }
        i.vitals["vit_b12"]?.let { (v, _) -> if (v < 200) meal += "Vitamin B12 is low: dairy, curd, eggs or fish help, and vegetarians often need a supplement (ask your doctor)." }

        i.restingHr?.let { hr ->
            when {
                hr >= 120 -> stop += "Your resting heart rate is about ${hr.toInt()} bpm, which is very high. Rest today and get it checked, or call 112 with chest pain, fainting or breathlessness."
                hr > 100 -> { lower = true; cautions += "Your resting heart rate is above 100 bpm. Keep effort moderate and check with a doctor if it stays high." }
            }
        }
        i.spo2?.let { s ->
            when {
                s < 92 -> stop += "Your blood oxygen (SpO2 ${s.toInt()}%) is low. Don't train today; see a doctor, or call 112 if you're breathless."
                s < 95 -> { lower = true; cautions += "Your SpO2 is a little low (${s.toInt()}%). Keep training light and stop if you feel breathless." }
            }
        }

        // ---- Conditions -------------------------------------------------------------------------------------
        if (Condition.HEART in conds || Condition.CHEST_PAIN in conds || Condition.DIZZINESS in conds) {
            doctor = true; lower = true
            exAvoid += HIGH_IMPACT + HEAVY_STRAIN + INVERTED
            cautions += "Heart symptoms or a heart condition: get your doctor's OK before hard exercise. Keep to an effort where you can still talk, and stop straight away with chest pain, dizziness or unusual breathlessness."
            foodAvoid += FRIED + SALTY
        }
        if (Condition.HIGH_BP in conds) {
            lower = true
            exAvoid += INVERTED + HEAVY_STRAIN
            cautions += "High blood pressure: no maximal lifts or holding your breath while straining (breathe out as you push). Moderate weights for 10–15 reps."
            foodAvoid += SALTY
            meal += "Blood pressure: pickles, papad, namkeen and instant noodles are left out. Keep added salt to about 1 teaspoon (5 g) a day."
        }
        if (Condition.DIABETES in conds) {
            foodAvoid += SUGARY
            swaps["Rice, white (cooked)"] = "Rice, brown (cooked)"
            cautions += "Blood sugar: check it before training if you use insulin or sugar-lowering tablets, carry a quick sugar snack, and a 10–15 minute walk after meals helps."
            meal += "Blood sugar: sweets, sugary tea and juices are left out, white rice is swapped for brown rice, and every meal has protein and fibre."
        }
        if (Condition.CHOLESTEROL in conds) {
            foodAvoid += FRIED
            meal += "Cholesterol: fried snacks, cream and butter-heavy dishes are left out. Oats, dals, nuts and vegetables help lower LDL."
        }
        if (Condition.KIDNEY in conds) {
            doctor = true; noBoost = true
            maxProtein = if ("dialysis" in text) DIALYSIS_PROTEIN else KIDNEY_PROTEIN
            foodAvoid += setOf("protein powder", "whey", "protein shake", "plant protein") + SALTY
            meal += "Kidney disease: protein powders are left out and salt is kept low. Your protein, potassium and fluid limits should come from your doctor or dietitian."
        }
        if (Condition.PREGNANCY in conds) {
            doctor = true; lower = true; noDeficit = true
            exAvoid += HIGH_IMPACT + SPINAL_FLEXION + HEAVY_STRAIN + INVERTED + setOf("lying leg raise", "hanging", "plank")
            foodAvoid += setOf("raw egg", "raw milk", "raw fish", "unpasteurised", "sushi", "half-boiled", "half boiled")
            cautions += "Pregnancy: get your doctor's OK first. Moderate effort only: no jumping, no lying flat on your back after the first trimester, and no contact or fall-risk moves."
            meal += "Pregnancy: raw or undercooked foods are left out. Ask your doctor about folic acid, iron and calcium. Your calorie target never goes below what you burn: this isn't the time to lose weight."
        }
        if (Condition.ASTHMA in conds) cautions += "Asthma: warm up for 10 minutes, keep your reliever inhaler with you, and stop if you wheeze."
        if (Condition.THYROID in conds && i.vitals["tsh"] == null) cautions += "Thyroid: take your tablet as prescribed (usually empty stomach) and build up training gradually."
        if (Condition.PCOS in conds) {
            swaps["Rice, white (cooked)"] = "Rice, brown (cooked)"
            foodAvoid += SUGARY
            meal += "PCOS: low-GI carbs, protein at every meal and fewer sweets help insulin sensitivity. Strength training helps too."
        }
        if (Condition.JOINTS in conds) { exAvoid += HIGH_IMPACT; cautions += "Joint or back problem: jumping is left out. Use a pain-free range and stop if pain is sharp." }
        if (Condition.OSTEOPOROSIS in conds) { exAvoid += SPINAL_FLEXION + HIGH_IMPACT; cautions += "Osteoporosis: crunches, sit-ups and twisting under load are left out; keep your back straight when lifting." }
        if (Condition.HERNIA in conds) { lower = true; exAvoid += HEAVY_STRAIN + SPINAL_FLEXION + setOf("leg press", "squat"); cautions += "Hernia: heavy straining and crunches are left out until your doctor clears you." }
        if (Condition.GOUT in conds) { foodAvoid += HIGH_PURINE; meal += "Gout: red meat, organ meat and shellfish are left out; drink plenty of water." }

        // Injury words in the notes (bad knee, lower back pain…).
        exAvoid += PlanBuilder.avoidWords(text)

        // ---- Medicines --------------------------------------------------------------------------------------
        if (BETA_BLOCKERS.any { it in meds }) cautions += "Your medicine (a beta blocker) keeps heart rate lower, so judge effort by how hard it feels, not by heart-rate zones."
        if (HYPO_RISK.any { it in meds }) cautions += "Your diabetes medicine can cause low sugar during exercise: check sugar before training and keep glucose tablets or juice handy."
        if (BLOOD_THINNERS.any { it in meds }) {
            exAvoid += setOf("box jump", "boxing", "sparring")
            cautions += "Blood thinners: avoid contact sports and fall risks, and tell your doctor about any heavy bruising."
            if ("warfarin" in meds || "acenocoumarol" in meds) meal += "Warfarin: keep green leafy vegetables steady from week to week rather than suddenly more or less."
        }

        // ---- Age and body size ------------------------------------------------------------------------------
        i.age?.let { a ->
            if (a < 18) { lower = true; cautions += "Under 18: focus on good form with moderate weights; no one-rep-max testing." }
            if (a >= 65) { lower = true; cautions += "Over 65: include balance work, build up slowly, and check with your doctor before hard exercise." }
        }
        i.bmi?.let { b ->
            if (b >= 35) { exAvoid += setOf("jump", "burpee", "skater", "tuck"); cautions += "To protect your knees, jumping moves are left out. Walking, cycling and strength training work great." }
            if (b < UNDERWEIGHT_BMI) noDeficit = true
            if (b < 17) meal += "Your BMI is low: aim to eat a little more than you burn, and talk to a doctor if weight keeps dropping."
        }

        return Result(
            stopToday = stop.distinct(), cautions = cautions.distinct(), needsDoctorClearance = doctor, lowerIntensity = lower,
            exerciseAvoid = exAvoid, foodAvoid = foodAvoid, foodSwaps = swaps, noProteinBoost = noBoost, mealNotes = meal.distinct(), conditions = conds,
            intake = IntakeLimits(noDeficit, maxProtein),
        )
    }

    /** Latest readings older than this don't count as "today's" red flag (they still shape the plan). */
    private const val STOP_MAX_AGE_DAYS = 14

    /** Screens with everything stored on this phone. */
    suspend fun load(repo: FitRepository): Result {
        val today = Dates.today()
        val p = repo.profileDao.get()
        val mp = repo.medicalDao.profile()
        val meds = repo.medicalDao.activeMedications().map { it.name }
        val w = repo.weightDao.latest()?.weightKg ?: p?.startWeightKg
        val bmi = if (p != null && p.heightCm > 0 && w != null) w / ((p.heightCm / 100) * (p.heightCm / 100)) else null
        val vitals = mutableMapOf<String, Pair<Double, Double?>>()
        val recentKeys = mutableSetOf<String>()
        Biomarkers.TYPES.forEach { spec ->
            repo.habitDao.biomarkersByType(spec.key).lastOrNull()?.let {
                vitals[spec.key] = it.value to it.secondaryValue
                if (today - it.epochDay <= STOP_MAX_AGE_DAYS) recentKeys += spec.key
            }
        }
        val metrics = repo.healthDao.range(today - 6, today)
        fun avg(type: String) = metrics.filter { it.type == type }.map { it.value }.takeIf { it.isNotEmpty() }?.average()
        val input = Input(
            age = p?.let { Dates.age(it.dateOfBirthEpochDay) }, bmi = bmi,
            conditions = listOfNotNull(mp?.conditions, mp?.pastSurgeries, p?.trainingPreferences).joinToString(", "),
            medicines = meds, vitals = vitals, restingHr = avg("resting_hr"), spo2 = avg("spo2"),
        )
        val full = screen(input)
        // Old readings shape the plan, but only recent ones stop today's training.
        val recent = screen(input.copy(vitals = vitals.filterKeys { it in recentKeys }))
        return full.copy(stopToday = recent.stopToday)
    }
}
