package com.fitdecoded.india.ai

import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.data.repo.goals
import com.fitdecoded.india.domain.MUSCLE_GROUPS
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.WorkoutRecommender
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1

/**
 * Offline, data-grounded coach. Answers common questions directly from the database with the
 * calculation shown, and builds the fact sheet given to an LLM (when enabled) so AI answers are grounded too.
 */
class CoachEngine(private val repo: FitRepository) {
    private val analytics = Analytics(repo)

    suspend fun answer(q: String): String {
        val s = q.lowercase()
        return when {
            s.contains("protein") && (s.contains("today") || s.contains("consum") || s.contains("eat")) && !s.contains("meal") && !s.contains("suggest") -> proteinToday()
            s.contains("calorie") || s.contains("kcal") -> calorieTarget()
            (s.contains("workout") || s.contains("train")) && (s.contains("tomorrow") || s.contains("next") || s.contains("today") || s.contains("should") || s.contains("suggest")) -> nextWorkout()
            asksForWater(s) -> waterToday()
            asksForRecords(s) -> personalRecordsQuery(s)
            s.contains("plan") && (s.contains("active") || s.contains("my") || s.contains("split") || s.contains("routine")) -> activePlanQuery()
            s.contains("neglect") || (s.contains("muscle") && (s.contains("miss") || s.contains("which"))) -> neglected()
            s.contains("compare") || s.contains("four weeks") || s.contains("4 weeks") -> compareWeeks()
            s.contains("meal") || s.contains("suggest") || s.contains("recipe") || s.contains("high-protein") || s.contains("high protein") -> mealIdea()
            s.contains("month") && s.contains("weight") -> monthWeight()
            s.contains("weight") || (s.contains("progress") && s.contains("weigh")) -> weightProgress()
            s.contains("summar") || s.contains("progress") || s.contains("overview") -> summary()
            else -> "I can answer from your recorded data. Try:\n• How much protein did I consume today?\n• What should I train tomorrow?\n" +
                "• What are my personal records / bench PR?\n• Show my active workout plan.\n• Am I progressing in weight?\n• Which muscle groups have I neglected?\n• How much weight have I gained this month?\n" +
                "• Am I meeting my calorie target?\n• Suggest a vegetarian high-protein meal.\n• Compare my last four weeks of workouts.\n• Summarise my fitness progress.\n\n" +
                NEEDS_AI_HINT
        }
    }

    private suspend fun personalRecordsQuery(q: String): String {
        val records = repo.sessionDao.allRecords()
        if (records.isEmpty()) return "No personal records yet. Complete working sets in Train to start setting PRs."
        val allEx = repo.exerciseDao.all().associateBy { it.id }
        val filtered = records.filter { r ->
            val n = allEx[r.exerciseId]?.name?.lowercase().orEmpty()
            when {
                q.contains("bench") -> "bench" in n
                q.contains("squat") -> "squat" in n
                q.contains("deadlift") -> "deadlift" in n
                else -> true
            }
        }.ifEmpty { records }
        val grouped = filtered.groupBy { it.exerciseId }.entries.take(6)
        return "Personal records from your completed sets:\n" + grouped.joinToString("\n") { (exId, list) ->
            val name = allEx[exId]?.name ?: "Exercise"
            val bestW = list.firstOrNull { it.recordType == "max_weight" }
            val est1 = list.firstOrNull { it.recordType == "est_1rm" }
            val parts = listOfNotNull(
                bestW?.let { "best ${TrainingMath.fmt(it.value)} kg" + (it.reps?.let { r -> "×$r" } ?: "") },
                est1?.let { "est 1RM ${it.value.fmt1()} kg" },
            ).joinToString(", ")
            "• $name: ${parts.ifBlank { list.firstOrNull()?.let { "${it.recordType} ${it.value.fmt1()}" }.orEmpty() }}"
        }
    }

    private suspend fun activePlanQuery(): String {
        val plan = repo.planDao.active() ?: return "You don't have an active workout plan yet. Open Train › AI plan builder or Plans to create one."
        val days = repo.planDao.days(plan.id)
        val lines = days.joinToString("\n") { d -> "• ${d.name}" + if (d.isRestDay) " (Rest)" else "" }
        return "Active plan: ${plan.name} (${plan.daysPerWeek} days/week):\n$lines"
    }

    private suspend fun waterToday(): String {
        val ml = repo.lifestyleDao.waterTotal(Dates.today())
        val target = repo.profileDao.targets()?.waterMl
        if (ml <= 0) return "You haven't logged any water today." + (target?.let { " Your target is $it ml." } ?: "") + " Log it with + Log › Water."
        return "You've logged $ml ml of water today." + (target?.let { if (ml >= it) " That meets your $it ml target ✔" else " ${it - ml} ml to go to your $it ml target." } ?: "")
    }

    private suspend fun proteinToday(): String {
        val d = repo.mealDao.dailyTotals(Dates.today(), Dates.today()).firstOrNull()
            ?: return "You haven't logged any food today, so I can't tell your protein intake yet (no data, which isn't the same as zero). Log a meal in Food."
        val t = repo.profileDao.targets()
        val items = repo.mealDao.itemsInRange(Dates.today(), Dates.today()).sortedByDescending { it.protein }.take(3)
        val top = items.joinToString { "${it.name} ${it.protein.fmt1()} g" }
        return "Today you've logged ${d.protein.fmt1()} g protein across ${d.meals} meal(s)." +
            (t?.let { " Your target is ${it.proteinG} g, so ${if (d.protein >= it.proteinG) "you've met it ✔" else "${(it.proteinG - d.protein).fmt0()} g remain"}." } ?: "") +
            (if (top.isNotBlank()) "\nTop sources: $top." else "") +
            (if (items.any { it.isEstimate }) "\nSome values are estimates (photo/recipe based)." else "")
    }

    private suspend fun calorieTarget(): String {
        val t = repo.profileDao.targets() ?: return "No calorie target set yet. Complete your profile first."
        val week = repo.mealDao.dailyTotals(Dates.today() - 6, Dates.today())
        val today = week.firstOrNull { it.epochDay == Dates.today() }
        val sb = StringBuilder("Your target is ${t.calories} kcal (acceptable range ${t.caloriesMin}–${t.caloriesMax}).")
        sb.append(if (today != null) "\nToday: ${today.kcal.fmt0()} kcal → ${if (today.kcal < t.caloriesMin) "${(t.caloriesMin - today.kcal).fmt0()} kcal below range" else if (today.kcal > t.caloriesMax) "${(today.kcal - t.caloriesMax).fmt0()} kcal above range" else "within range ✔"}."
            else "\nToday: nothing logged yet.")
        if (week.isNotEmpty()) {
            val inRange = week.count { it.kcal in t.caloriesMin.toDouble()..t.caloriesMax.toDouble() }
            sb.append("\nLast 7 days: logged ${week.size} day(s), average ${week.map { it.kcal }.average().fmt0()} kcal, in range on $inRange of ${week.size} logged days.")
        }
        return sb.toString()
    }

    private suspend fun nextWorkout(): String {
        val r = WorkoutRecommender(repo).recommend()
        if (r.isRestDay) return "Recommendation: ${r.title}.\nWhy: ${r.explanation}"
        val lines = r.exercises.joinToString("\n") { e ->
            "• ${e.exercise.name}: ${e.sets} × ${e.repMin}–${e.repMax}" + (e.suggestedWeightKg?.let { " @ ${TrainingMath.fmt(it)} kg" } ?: "") + ", rest ${e.restSeconds}s"
        }
        return "Suggested next workout: ${r.title} (${r.focus.joinToString()}).\n$lines\nWhy: ${r.explanation}\nOpen Train › Coach pick to accept, edit or reject."
    }

    private suspend fun neglected(): String {
        val today = Dates.today()
        val sets = repo.sessionDao.completedSets(today - 27, today).filter { !it.isWarmup }
        if (sets.isEmpty()) return "No completed workouts in the last 4 weeks, so there's nothing to compare yet."
        val counts = sets.groupingBy { it.primaryMuscle }.eachCount()
        val trainable = MUSCLE_GROUPS.filter { it != "Full body" && it != "Cardio" }
        val none = trainable.filter { (counts[it] ?: 0) == 0 }
        val low = trainable.filter { (counts[it] ?: 0) in 1..5 }
        return "Working sets per muscle group over the last 28 days:\n" +
            trainable.sortedByDescending { counts[it] ?: 0 }.joinToString("\n") { "• $it: ${counts[it] ?: 0}" } +
            (if (none.isNotEmpty()) "\nNot trained at all: ${none.joinToString()}." else "") +
            (if (low.isNotEmpty()) "\nLow volume (≤5 sets in 4 weeks): ${low.joinToString()}." else "") +
            "\nMost lifters grow well on roughly 10+ weekly sets for major muscles; adjust to your recovery."
    }

    private suspend fun compareWeeks(): String {
        val today = Dates.today()
        val thisWeekStart = today - Math.floorMod(today + 3, 7)
        val rows = (3 downTo 0).map { w ->
            val from = thisWeekStart - w * 7
            val to = from + 6
            val sessions = repo.sessionDao.completedInRange(from, to)
            val sets = repo.sessionDao.completedSets(from, to)
            "Week of ${Dates.fmtShort(from)}: ${sessions.size} session(s), ${sets.count { !it.isWarmup }} sets, " +
                "${TrainingMath.volume(sets).fmt0()} kg volume, ${sessions.sumOf { it.accumulatedActiveMs } / 60000} min"
        }
        return "Your last four weeks (volume = Σ weight × reps of completed working sets):\n" + rows.joinToString("\n") { "• $it" } +
            if (today - thisWeekStart < 6) "\n(The current week is still in progress.)" else ""
    }

    private suspend fun mealIdea(): String {
        val p = repo.profileDao.get()
        val diet = DietType.of(p?.dietType)
        val t = repo.profileDao.targets()
        val d = repo.mealDao.dailyTotals(Dates.today(), Dates.today()).firstOrNull()
        val remaining = if (t != null) (t.proteinG - (d?.protein ?: 0.0)).coerceAtLeast(0.0) else null
        val avoid = listOf(p?.allergies, p?.intolerances, p?.foodsToAvoid).joinToString(",").lowercase()
        val ideas = buildList {
            if (diet != DietType.VEGAN) {
                add("Paneer bhurji (150 g paneer) + 2 roti: about 37 g protein, ~650 kcal")
                add("Greek yoghurt (200 g) + 1 tbsp chia + banana: about 23 g protein, ~320 kcal")
                add("Moong dal chilla (2) + 100 g paneer filling: about 30 g protein, ~480 kcal")
            }
            add("Tofu stir-fry (200 g tofu) + 1 katori brown rice: about 38 g protein, ~480 kcal")
            add("Soy chunks curry (50 g dry) + 1 katori rice: about 31 g protein, ~370 kcal")
            add("Chana salad (1.5 katori) + sprouts + peanuts (20 g): about 24 g protein, ~430 kcal")
            if (diet == DietType.EGGETARIAN || diet == DietType.NON_VEGETARIAN) add("3-egg omelette + 2 slices whole-wheat bread: about 27 g protein, ~400 kcal")
        }.filterNot { idea -> avoid.split(",").map { it.trim() }.filter { it.length > 2 }.any { idea.lowercase().contains(it) } }
        return "${diet.label} high-protein ideas (estimates from the food database):\n" + ideas.joinToString("\n") { "• $it" } +
            (remaining?.let { "\nYou have about ${it.fmt0()} g protein left for today." } ?: "")
    }

    private suspend fun weightProgress(): String {
        val all = repo.weightDao.all()
        if (all.size < 2) return if (all.isEmpty()) "No weight entries yet. Add one with + Log › Weight." else "Only one weight entry (${all[0].weightKg.fmt1()} kg on ${Dates.fmtDay(all[0].epochDay)}). Add more to see a trend."
        val p = repo.profileDao.get()
        val goal = Goal.of(repo.profileDao.currentGoal()?.primaryGoal)
        val first = all.first(); val last = all.last()
        val recent = all.filter { it.epochDay > Dates.today() - 28 }
        val trend = if (recent.size >= 2 && recent.last().epochDay - recent.first().epochDay >= 7)
            (recent.last().weightKg - recent.first().weightKg) / (recent.last().epochDay - recent.first().epochDay) * 7 else null
        val dir = when (goal) { Goal.FAT_LOSS -> -1; Goal.MUSCLE_GAIN, Goal.WEIGHT_GAIN -> 1; else -> 0 }
        val verdict = when {
            trend == null -> "Not enough entries in the last 4 weeks to judge the current trend."
            dir == 0 -> "Your goal is ${goal.label.lowercase()}; a trend near 0 kg/week fits it."
            trend * dir > 0.05 -> "That's moving in the right direction for ${goal.label.lowercase()}."
            else -> "That's not moving toward your ${goal.label.lowercase()} goal yet. Review calories and consistency for 2 weeks before changing."
        }
        return "Start: ${first.weightKg.fmt1()} kg (${Dates.fmtDay(first.epochDay)}). Latest: ${last.weightKg.fmt1()} kg (${Dates.fmtDay(last.epochDay)}).\n" +
            "Net change: ${signed(last.weightKg - first.weightKg)} kg." +
            (trend?.let { "\nLast 4 weeks trend: ${signed(it)} kg/week (first vs last entry ÷ days × 7)." } ?: "") +
            (p?.let { "\nTarget: ${it.targetWeightKg.fmt1()} kg (${signed(it.targetWeightKg - last.weightKg)} kg to go)." } ?: "") + "\n$verdict"
    }

    private suspend fun monthWeight(): String {
        val today = Dates.today()
        val start = Dates.date(today).withDayOfMonth(1).toEpochDay()
        val month = repo.weightDao.range(start, today)
        if (month.size < 2) return "Not enough weight entries this month (${month.size}) to calculate a change. Record your weight a few times a week."
        val diff = month.last().weightKg - month.first().weightKg
        return "This month: ${month.first().weightKg.fmt1()} kg on ${Dates.fmtDay(month.first().epochDay)} → ${month.last().weightKg.fmt1()} kg on ${Dates.fmtDay(month.last().epochDay)} = ${signed(diff)} kg " +
            "(${if (diff >= 0) "gained" else "lost"}). Daily weight naturally fluctuates by 0.5–1.5 kg, so compare weekly averages for a clearer picture."
    }

    private suspend fun summary(): String {
        val today = Dates.today()
        val r = analytics.report(today - 29, today)
        val parts = mutableListOf<String>()
        parts += r.weight.netChange?.let { "Weight: ${signed(it)} kg over the last 30 days (${r.weight.entries.size} entries)." } ?: "Weight: not enough entries in the last 30 days."
        parts += if (r.nutrition.daysLogged > 0) "Nutrition: logged ${r.nutrition.daysLogged}/30 days, avg ${r.nutrition.avgKcal!!.fmt0()} kcal and ${r.nutrition.avgProtein!!.fmt0()} g protein; protein target hit on ${r.nutrition.proteinTargetDays} days."
            else "Nutrition: no food logged in the last 30 days."
        parts += if (r.workouts.sessions > 0) "Training: ${r.workouts.sessions} sessions, ${r.workouts.totalSets} working sets, ${r.workouts.totalVolume.fmt0()} kg volume, ${r.workouts.newRecords.size} personal record(s)."
            else "Training: no completed workouts in the last 30 days."
        r.lifestyle.avgSleepHours?.let { parts += "Sleep: avg ${it.fmt1()} h over ${r.lifestyle.sleepDays} recorded nights." }
        r.lifestyle.avgWaterMl?.let { parts += "Water: avg ${it.fmt0()} ml on ${r.lifestyle.waterDays} logged days." }
        if (r.measurements.isNotEmpty()) parts += "Measurements: " + r.measurements.joinToString { "${it.label} ${signed(it.last - it.first)} cm" } + "."
        return "Last 30 days:\n" + parts.joinToString("\n") { "• $it" }
    }

    /** Compact factual summary given to the LLM. Contains no photos and no identifiers beyond first name. */
    suspend fun factSheet(): String {
        val today = Dates.today()
        val p = repo.profileDao.get()
        val t = repo.profileDao.targets()
        val g = repo.profileDao.currentGoal()
        val r = analytics.report(today - 29, today)
        val todayN = repo.mealDao.dailyTotals(today, today).firstOrNull()
        val weights = repo.weightDao.range(today - 60, today).joinToString { "${Dates.date(it.epochDay)}:${it.weightKg.fmt1()}" }
        val sessions = r.workouts.sessionsList.takeLast(12).joinToString("; ") { "${Dates.date(it.epochDay)} ${it.name} ${it.accumulatedActiveMs / 60000}min" }
        return buildString {
            p?.let { appendLine("Profile: age ${Dates.age(it.dateOfBirthEpochDay)}, height ${it.heightCm} cm, target ${it.targetWeightKg} kg, diet ${DietType.of(it.dietType).label}, experience ${it.experience.ifBlank { "not recorded" }}, trains ${it.workoutDaysPerWeek} days/week at ${it.trainingLocation}, equipment: ${it.equipment}. Allergies: ${it.allergies.ifBlank { "none recorded" }}.") }
            g?.let { appendLine("Goals: ${GoalMix.label(it.goals)} (calorie plan: ${Goal.of(it.primaryGoal).label})") }
            t?.let { appendLine("Targets: ${it.calories} kcal (${it.caloriesMin}-${it.caloriesMax}), protein ${it.proteinG} g, carbs ${it.carbsG} g, fat ${it.fatG} g, fibre ${it.fibreG} g, water ${it.waterMl} ml.") }
            appendLine("Today's food: " + (todayN?.let { "${it.kcal.fmt0()} kcal, P ${it.protein.fmt0()} g, C ${it.carbs.fmt0()} g, F ${it.fat.fmt0()} g, fibre ${it.fibre.fmt0()} g" } ?: "nothing logged"))
            // Today's own numbers: without them the AI took "no average" to mean nothing was logged today.
            val water = repo.lifestyleDao.waterTotal(today)
            appendLine("Today's water: " + if (water > 0) "$water ml" else "nothing logged")
            val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(repo.lifestyleDao.activityRange(today, today))
            appendLine("Today's steps: " + (steps?.toString() ?: "no data"))
            val slept = repo.lifestyleDao.sleepRange(today, today).lastOrNull()
            appendLine("Last night's sleep: " + (slept?.let { "${((it.sleepEnd - it.sleepStart) / 3_600_000.0).fmt1()} h, quality ${it.quality}/5" } ?: "no data"))
            appendLine("Weights last 60 days: ${weights.ifBlank { "none" }}")
            appendLine("Nutrition last 30 days: ${r.nutrition.daysLogged} days logged" + (r.nutrition.avgKcal?.let { ", avg ${it.fmt0()} kcal, avg protein ${r.nutrition.avgProtein!!.fmt0()} g" } ?: ""))
            appendLine("Workouts last 30 days: ${r.workouts.sessions} sessions, ${r.workouts.totalSets} sets, volume ${r.workouts.totalVolume.fmt0()} kg. Sets by muscle: ${r.workouts.muscleSets}. Recent: ${sessions.ifBlank { "none" }}")
            appendLine("Sleep avg: ${r.lifestyle.avgSleepHours?.fmt1() ?: "no data"} h; water avg: ${r.lifestyle.avgWaterMl?.fmt0() ?: "no data"} ml; recovery avg: ${r.lifestyle.avgRecovery?.fmt1() ?: "no data"}/5")
            repo.medicalDao.profile()?.let { mp ->
                val details = listOfNotNull(
                    mp.bloodGroup.takeIf { it.isNotBlank() }?.let { "blood group $it" },
                    mp.conditions.takeIf { it.isNotBlank() }?.let { "conditions: $it" },
                    mp.drugAllergies.takeIf { it.isNotBlank() }?.let { "drug allergies: $it" },
                ).joinToString("; ")
                if (details.isNotBlank()) appendLine("Medical notes (non-diagnostic): $details")
            }
            val meds = repo.medicalDao.activeMedications()
            if (meds.isNotEmpty()) appendLine("Active medications: " + meds.joinToString { m -> listOfNotNull(m.name, m.dosage.takeIf { it.isNotBlank() }, m.instructions.takeIf { it.isNotBlank() }).joinToString(" ") })
            repo.planDao.active()?.let { pl -> appendLine("Active workout plan: ${pl.name} (${pl.daysPerWeek} days/week)") }
            val topPrs = repo.sessionDao.allRecords().filter { it.recordType == "est_1rm" }.sortedByDescending { it.value }.take(5)
            if (topPrs.isNotEmpty()) {
                val exMap = repo.exerciseDao.all().associateBy { it.id }
                appendLine("Top estimated 1RMs: " + topPrs.joinToString { "${exMap[it.exerciseId]?.name ?: "?"} ${it.value.fmt0()} kg" })
            }
        }
    }

    private fun signed(v: Double) = (if (v > 0) "+" else "") + v.fmt1()

    companion object {
        internal const val NEEDS_AI_HINT = "For open-ended questions, allow AI features in Settings › Privacy & data › AI features."
        private val RECORDS = Regex("""\b(prs?|personal records?|personal bests?|bench|squat|deadlift)\b""")
        private val WATER = Regex("""\b(water|hydrat\w*)\b""")

        /** Whole words only: "progress" and "April" also hold the letters "pr". */
        internal fun asksForRecords(q: String) = RECORDS.containsMatchIn(q.lowercase())
        internal fun asksForWater(q: String) = WATER.containsMatchIn(q.lowercase())
    }
}
