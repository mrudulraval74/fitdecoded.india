package com.fitdecoded.india.health

/** The boxes on the Watch & health page. [key] is the stored metric type; [label] is how it reads inside a sentence. */
enum class WatchMetric(val key: String, val label: String) {
    STEPS("steps", "steps"),
    DISTANCE("distance_km", "distance"),
    ACTIVE_ENERGY("active_kcal", "active energy"),
    RESTING_HR("resting_hr", "resting heart rate"),
    HEART_RATE("avg_hr", "heart rate"),
    HRV("hrv_ms", "HRV"),
    BLOOD_OXYGEN("spo2", "blood oxygen"),
    SLEEP("sleep_min", "sleep"),
}

/** What Health Connect itself holds for one metric, whichever app wrote it. [apps] are package names. */
data class MetricCheck(val state: State, val apps: Set<String> = emptySet()) {
    enum class State { FOUND, EMPTY, NOT_ALLOWED, FAILED }
}

/** One sleep session: when it ran, and the stretches inside it spent awake. */
data class SleepSpan(val start: Long, val end: Long, val awake: List<Pair<Long, Long>> = emptyList())

/** Works out where watch data comes from and explains, in plain words, why a box is empty. */
object WatchData {
    private const val ZEPP = "com.huami.watch.hmwatchmanager"

    /** Apps that send watch or band data. Any other app still works; it only lacks a friendly name here. */
    private val KNOWN = mapOf(
        ZEPP to "Zepp",
        "com.xiaomi.hm.health" to "Zepp Life",
        "com.xiaomi.wearable" to "Mi Fitness",
        "com.mi.health" to "Mi Fitness",
        "com.sec.android.app.shealth" to "Samsung Health",
        "com.fitbit.FitbitMobile" to "Fitbit",
        "com.garmin.android.apps.connectmobile" to "Garmin Connect",
        "com.google.android.apps.fitness" to "Google Fit",
    )
    val knownApps: Set<String> get() = KNOWN.keys

    /** Steps counted by the phone itself: "android", or the per-device name newer Health Connect versions use. */
    fun isPhone(pkg: String) = pkg == "android" || pkg.startsWith("com.android.healthconnect.phone")

    /** "Zepp and this phone". Apps without a known name are grouped as "another app". */
    fun sourceNames(checks: Collection<MetricCheck>): String = joinWords(
        checks.flatMap { it.apps }.map { if (isPhone(it)) "this phone" else KNOWN[it] ?: "another app" }.distinct()
            .sortedBy { if (it == "this phone") 2 else if (it == "another app") 1 else 0 },
    )

    /** True when data arrives, but all of it was counted by the phone, so no watch app is sharing. */
    fun onlyPhone(checks: Collection<MetricCheck>): Boolean = checks.flatMap { it.apps }.let { a -> a.isNotEmpty() && a.all(::isPhone) }

    /** The line under an empty box. Null while the check is still running. */
    fun emptyNote(check: MetricCheck?): String? = when (check?.state) {
        null -> null
        MetricCheck.State.FOUND -> "Found. Tap Sync now"
        MetricCheck.State.EMPTY -> "Not shared by any app"
        MetricCheck.State.NOT_ALLOWED -> "Not allowed yet"
        MetricCheck.State.FAILED -> "Couldn't read. Tap Sync now"
    }

    fun missing(checks: Map<WatchMetric, MetricCheck>): List<WatchMetric> =
        WatchMetric.entries.filter { checks[it]?.state == MetricCheck.State.EMPTY }

    fun joinWords(words: List<String>, last: String = "and"): String =
        if (words.size < 2) words.joinToString() else words.dropLast(1).joinToString() + " $last " + words.last()

    /** Minutes asleep. Time awake is left out, and nights reported by two apps are counted once. */
    fun sleepMinutes(spans: List<SleepSpan>): Double {
        val asleep = spans.flatMap { s ->
            val parts = mutableListOf<Pair<Long, Long>>(); var from = s.start
            s.awake.sortedBy { it.first }.forEach { (a, b) ->
                if (a > from) parts += from to minOf(a, s.end)
                from = maxOf(from, b)
            }
            if (from < s.end) parts += from to s.end
            parts
        }.sortedBy { it.first }
        var total = 0L; var reached = Long.MIN_VALUE
        asleep.forEach { (a, b) ->
            val start = maxOf(a, reached)
            if (b > start) { total += b - start; reached = b }
        }
        return total / 60_000.0
    }
}
