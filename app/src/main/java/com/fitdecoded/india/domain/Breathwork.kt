package com.fitdecoded.india.domain

/**
 * Guided breathing and quick mobility protocols (pure Kotlin).
 */
object Breathwork {
    data class Phase(val label: String, val seconds: Int)
    data class Protocol(val id: String, val name: String, val subtitle: String, val rounds: Int, val phases: List<Phase>) {
        val totalSeconds get() = rounds * phases.sumOf { it.seconds }
    }

    val PROTOCOLS = listOf(
        Protocol("box", "Box breathing (4-4-4-4)", "Pre-lift focus and nervous system steady-state", 6,
            listOf(Phase("Inhale", 4), Phase("Hold", 4), Phase("Exhale", 4), Phase("Hold empty", 4))),
        Protocol("sigh", "Physiological sigh", "Fastest 2-minute down-regulation after training or stress", 8,
            listOf(Phase("Deep inhale", 3), Phase("Top-off sip", 2), Phase("Long slow exhale", 7))),
        Protocol("478", "4-7-8 Sleep calm", "Wind down before sleep", 4,
            listOf(Phase("Inhale", 4), Phase("Hold", 7), Phase("Exhale", 8))),
        Protocol("coherent", "Coherent breathing (5-5)", "HRV & recovery pacing", 10,
            listOf(Phase("Inhale smoothly", 5), Phase("Exhale smoothly", 5))),
        Protocol("mobility", "5-minute post-workout stretch", "30s per posture: calves, quads, hamstrings, hips, chest, shoulders", 10,
            listOf(Phase("Hold stretch & breathe", 25), Phase("Switch side / pose", 5))),
    )
}
