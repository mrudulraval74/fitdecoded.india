package com.fitdecoded.india.backup

import com.fitdecoded.india.backup.ShareCard.Kind
import com.fitdecoded.india.backup.ShareCard.Stat
import com.fitdecoded.india.data.db.ActivityEntry
import com.fitdecoded.india.data.db.DayNutrition
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.data.db.PersonalRecord
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutSession
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Hyrox
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.health.HealthConnectSync
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Builds the workout, record, meal, streak and week cards from logged data. Pure, apart from the two that read the database. */
object ShareCardFactory {

    fun number(v: Double): String = String.format(Locale.US, "%,d", v.roundToInt())

    /** "Push day" becomes "Push": the shorter the word, the larger it can be behind the athlete. */
    internal fun workoutWord(name: String): String =
        name.trim().replace(Regex("(?i)\\s+(day|workout|session)$"), "").ifBlank { "Workout" }

    /** The heaviest working set. With the same weight, the one with more reps. Null when nothing was lifted. */
    internal fun bestSet(sets: List<SetRow>): SetRow? = sets
        .filter { !TrainingMath.isWarmupRow(it) && it.trackingType == "weight_reps" && (it.weightKg ?: 0.0) > 0 && (it.reps ?: 0) > 0 }
        .maxWithOrNull(compareBy({ it.weightKg }, { it.reps }))

    /** 135 lb is stored in kg and comes back as 134.9999, which has to read 135. */
    private fun oneDecimal(v: Double): String = ((v * 10).roundToInt() / 10.0).trimmed()

    fun workout(s: WorkoutSession, sets: List<SetRow>, newRecords: Int, unitSys: String?): ShareCard {
        val working = sets.count { !TrainingMath.isWarmupRow(it) }
        val minutes = (s.accumulatedActiveMs / 60_000L).toInt().coerceAtLeast(1)
        val best = bestSet(sets)
        val unit = Units.weightUnit(unitSys)
        val weight = best?.let { oneDecimal(Units.kgToDisplay(it.weightKg!!, unitSys)) }
        val bestName = best?.let { exerciseWords(it.exerciseName) }.orEmpty()
        val exercises = sets.map { it.exerciseId }.distinct().size
        return ShareCard(
            kind = Kind.WORKOUT, tab = s.name.ifBlank { "Workout" }, title = workoutWord(s.name),
            // One real set, not the sum over all sets: thousands of kilos look like a mistake to anyone who sees the card.
            // Cardio and bodyweight workouts have no lifted weight, so the time leads.
            big = weight ?: "$minutes", unit = if (best != null) "$unit × ${best.reps}" else "min",
            label = if (best != null) "best set, $bestName" else "of training, done",
            date = Dates.fmtShort(s.epochDay),
            stats = buildList {
                if (best != null) add(Stat("$minutes min", "Time"))
                add(Stat("$working", if (working == 1) "Set" else "Sets"))
                if (newRecords > 0) add(Stat("$newRecords", if (newRecords == 1) "New record" else "New records"))
                else if (exercises > 0) add(Stat("$exercises", if (exercises == 1) "Exercise" else "Exercises"))
            },
            caption = "${s.name} done in $minutes min." + (if (best != null) " Best set: $weight $unit × ${best.reps}, $bestName." else ""),
            filePrefix = "fitdecoded_workout",
        )
    }

    /** "Barbell Bench Press (Flat)" reads as "barbell bench press" after the unit; "HYROX" and "T-Bar" keep their capitals. */
    internal fun exerciseWords(name: String): String = name.substringBefore(" (").trim().split(Regex("\\s+"))
        .joinToString(" ") { w -> if (w.drop(1).any(Char::isUpperCase)) w else w.lowercase() }

    /** The heaviest working weight of the first day someone did the exercise, against the record. */
    internal fun gainSince(record: PersonalRecord, history: List<SetRow>, unitSys: String?): String? {
        if (record.recordType != "max_weight") return null
        val rows = history.filter { !TrainingMath.isWarmupRow(it) && (it.weightKg ?: 0.0) > 0 }
        val firstDay = rows.minOfOrNull { it.epochDay } ?: return null
        val recordDay = Dates.dayOf(record.achievedAt)
        val gain = Units.kgToDisplay(record.value - rows.filter { it.epochDay == firstDay }.maxOf { it.weightKg!! }, unitSys)
        if (gain < 0.5 || recordDay - firstDay < 7) return null
        val from = Dates.date(firstDay)
        val pattern = if (from.year == Dates.date(recordDay).year) "MMMM" else "MMM yyyy"
        return "+${gain.trimmed()} ${Units.weightUnit(unitSys)} since ${from.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))}"
    }

    /** One card for an exercise, from its most telling record. Null when there is none. The highest total is left out: it reads like a mistake on a card. */
    fun record(exercise: String, records: List<PersonalRecord>, history: List<SetRow>, unitSys: String?): ShareCard? {
        val order = listOf("max_weight", Hyrox.FASTEST, "longest_distance", "max_reps", "longest_duration", "est_1rm")
        val r = records.filter { it.recordType in order }.minByOrNull { order.indexOf(it.recordType) } ?: return null
        val name = exerciseWords(exercise).ifBlank { "personal best" }
        val wUnit = Units.weightUnit(unitSys)
        val (big, unit) = when (r.recordType) {
            "max_weight", "est_1rm" -> Units.kgToDisplay(r.value, unitSys).trimmed() to wUnit
            "max_reps" -> "${r.value.toInt()}" to "reps"
            "longest_duration" -> if (r.value >= 120) Hyrox.clock(r.value.toInt()) to "min" else "${r.value.toInt()}" to "sec"
            "longest_distance" -> "%.1f".format(Locale.US, Units.kmToDisplay(r.value / 1000, unitSys)) to Units.distanceUnit(unitSys)
            else -> Hyrox.clock(r.value.toInt()) to "min"
        }
        val gain = gainSince(r, history, unitSys)
        return ShareCard(
            kind = Kind.RECORD, tab = exercise.substringBefore(" ("), title = "$unit $name", big = big, unit = unit,
            label = "My new record", date = Dates.fmtShort(Dates.dayOf(r.achievedAt)), pill = gain, quotes = ShareQuotes.Theme.RECORD,
            caption = "New record: $big $unit $name." + (gain?.let { " $it." } ?: ""), filePrefix = "fitdecoded_pr",
        )
    }

    /** "Paneer bhurji & roti": the two foods with the most calories. */
    internal fun dishName(items: List<MealItem>): String {
        val names = items.sortedByDescending { it.kcal }.map { it.name.substringBefore(" (").substringBefore(",").trim() }.filter { it.isNotEmpty() }.distinct()
        val first = names.firstOrNull() ?: return "My meal"
        val both = names.getOrNull(1)?.let { "$first & ${it.replaceFirstChar(Char::lowercase)}" }
        return if (both != null && both.length <= 30) both else first
    }

    fun meal(tab: String, title: String, date: String, kcal: Double, protein: Double, carbs: Double, fat: Double, fibre: Double, photoPath: String? = null, caption: String? = null, prefix: String = "fitdecoded_food") = ShareCard(
        kind = Kind.MEAL, tab = tab, title = title, big = protein.fmt0(), unit = "g", label = "protein", date = date,
        stats = listOf(Stat(number(kcal), "kcal"), Stat("${carbs.fmt0()} g", "Carbs"), Stat("${fat.fmt0()} g", "Fat"), Stat("${fibre.fmt0()} g", "Fibre")),
        dishPhotoPath = photoPath, quotes = ShareQuotes.Theme.FOOD,
        caption = caption ?: "$title: ${protein.fmt0()} g protein, ${number(kcal)} kcal.", filePrefix = prefix,
    )

    fun meal(tab: String, items: List<MealItem>, photoPath: String?): ShareCard = meal(
        tab = tab, title = dishName(items), date = tab,
        kcal = items.sumOf { it.kcal }, protein = items.sumOf { it.protein }, carbs = items.sumOf { it.carbs },
        fat = items.sumOf { it.fat }, fibre = items.sumOf { it.fibre }, photoPath = photoPath,
    )

    fun streak(days: Int, what: String = "in a row"): ShareCard = ShareCard(
        kind = Kind.STREAK, tab = "My streak", title = "My streak", big = "$days",
        // A streak shield can cover a missed day, so the card doesn't claim that none was missed.
        label = if (days == 1) "day done, many to come" else "days $what, still going",
        quotes = ShareQuotes.Theme.HABIT, caption = "$days day${if (days == 1) "" else "s"} $what and still going.", filePrefix = "fitdecoded_streak",
    )

    /** The seven days up to [today]. Null when nothing was logged. */
    internal fun week(today: Long, sessions: List<WorkoutSession>, food: List<DayNutrition>, activity: List<ActivityEntry>): ShareCard? {
        val days = (today - 6)..today
        val minutes = days.map { d -> sessions.filter { it.epochDay == d }.sumOf { (it.accumulatedActiveMs / 60_000L).toInt().coerceAtLeast(1) } }
        val steps = days.map { d -> HealthConnectSync.effectiveSteps(activity.filter { it.epochDay == d }) ?: 0 }
        val protein = food.filter { it.epochDay in days && it.kcal > 0 }.map { it.protein }
        val trained = minutes.count { it > 0 }
        if (trained == 0 && protein.isEmpty() && steps.sum() == 0) return null
        val bars = if (trained > 0) minutes else if (steps.sum() > 0) steps else days.map { d -> food.firstOrNull { it.epochDay == d }?.protein?.toInt() ?: 0 }
        val max = bars.max().coerceAtLeast(1)
        val words = listOf("One", "Two", "Three", "Four", "Five", "Six", "Seven")
        val month = Dates.date(today - 6).month == Dates.date(today).month
        return ShareCard(
            kind = Kind.WEEK, tab = "My week",
            title = if (trained == 0) "My week, logged" else "${words[trained - 1]} strong day${if (trained == 1) "" else "s"}",
            big = if (trained > 0) "$trained" else number(if (steps.sum() > 0) steps.sum().toDouble() else protein.average()),
            unit = if (trained > 0 || steps.sum() > 0) "" else "g",
            label = if (trained > 0) "training day${if (trained == 1) "" else "s"} this week" else if (steps.sum() > 0) "steps this week" else "protein a day",
            date = "${if (month) Dates.date(today - 6).dayOfMonth else Dates.fmtShort(today - 6)} to ${Dates.fmtShort(today)}",
            stats = buildList {
                if (protein.isNotEmpty()) add(Stat("${protein.average().fmt0()} g", "protein a day"))
                if (steps.sum() > 0) add(Stat(number(steps.sum().toDouble()), "steps"))
                if (size < 2 && trained > 0) add(Stat("${minutes.sum()} min", "of training"))
            },
            week = days.mapIndexed { i, d -> Dates.date(d).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH) to bars[i].toFloat() / max },
            quotes = ShareQuotes.Theme.HABIT,
            caption = "My week: " + listOfNotNull(
                "$trained training day${if (trained == 1) "" else "s"}".takeIf { trained > 0 },
                "${protein.takeIf { it.isNotEmpty() }?.average()?.fmt0()} g protein a day".takeIf { protein.isNotEmpty() },
                "${number(steps.sum().toDouble())} steps".takeIf { steps.sum() > 0 },
            ).joinToString(", ") + ".",
            filePrefix = "fitdecoded_week",
        )
    }

    suspend fun week(repo: FitRepository, today: Long = Dates.today()): ShareCard? = week(
        today, repo.sessionDao.completedInRange(today - 6, today), repo.mealDao.dailyTotals(today - 6, today), repo.lifestyleDao.activityRange(today - 6, today),
    )

    /** The workout first, then one card for each exercise that got a record in it. */
    suspend fun session(repo: FitRepository, s: WorkoutSession, sets: List<SetRow>, celebratePrs: Int, unitSys: String?): List<ShareCard> {
        val records = repo.sessionDao.allRecords().filter { it.sessionId == s.id }
        val names = sets.associate { it.exerciseId to it.exerciseName }
        val cards = records.groupBy { it.exerciseId }.entries.sortedBy { e -> if (e.value.any { it.recordType == "max_weight" }) 0 else 1 }.take(4)
            .mapNotNull { (id, list) -> record(names[id] ?: return@mapNotNull null, list, repo.sessionDao.exerciseHistory(id), unitSys) }
        return listOf(workout(s, sets, if (celebratePrs > 0) celebratePrs else records.size, unitSys)) + cards
    }

    /** Weight, tape measurements and photos: a card without them, which the user can switch to the full one. */
    fun progress(days: Int, what: String, picture: Int, private: ShareCard.PrivateVersion?, prefix: String, stats: List<Stat> = emptyList()) = ShareCard(
        kind = Kind.STATS, tab = "Progress", title = "My progress", big = "$days", unit = if (days == 1) "day" else "days", label = what,
        stats = stats, picture = picture, quotes = ShareQuotes.Theme.HABIT, caption = "$days day${if (days == 1) "" else "s"} $what.", filePrefix = prefix, private = private,
    )
}
