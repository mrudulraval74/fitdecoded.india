package com.fitdecoded.india.ui.screens.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.components.FDHeroBanner
import com.fitdecoded.india.ui.components.PrimaryButton
import com.fitdecoded.india.ui.components.ScreenScaffold
import com.fitdecoded.india.ui.components.SecondaryButton
import com.fitdecoded.india.ui.components.SectionTitle
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD

private val yogaExerciseNames = listOf(
    "Yoga Flow",
    "Suryanamaskar (Sun Salutation)",
    "Cat-Cow Stretch",
    "World's Greatest Stretch",
    "Doorway Chest Stretch",
    "Cross-Body Shoulder Stretch",
    "Overhead Triceps Stretch",
    "Child's Pose",
    "Standing Quadriceps Stretch",
    "Seated Hamstring Stretch",
    "Figure-Four Glute Stretch",
    "Half-Kneeling Hip Flexor Stretch",
    "Wall Calf Stretch",
)

@Composable
fun YogaScreen(nav: (String) -> Unit, back: () -> Unit, sessionId: Long = 0L, prs: Int = 0) {
    val repo = LocalContext.current.container.repo
    val exercises by repo.exerciseDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val poses = yogaExerciseNames.mapNotNull { name -> exercises.firstOrNull { it.name.equals(name, ignoreCase = true) } }
    var trainedMuscles by remember(sessionId) { mutableStateOf<List<String>>(emptyList()) }
    var allowedCooldownIds by remember(sessionId) { mutableStateOf<Set<Long>>(emptySet()) }
    var blockedByVitals by remember(sessionId) { mutableStateOf(false) }
    LaunchedEffect(sessionId, poses) {
        if (sessionId > 0L) {
            val sessionRows = repo.sessionDao.sessionSets(sessionId).filter { !it.isWarmup && it.setType != "warmup" }
            val worked = sessionRows.distinctBy { it.exerciseId }.mapNotNull { repo.exerciseDao.get(it.exerciseId) }
            trainedMuscles = worked.flatMap { listOf(it.primaryMuscle) + it.secondaryMuscles.split(",") }
                .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
            val screening = runCatching { com.fitdecoded.india.domain.HealthScreening.load(repo) }.getOrNull()
            blockedByVitals = screening?.stopToday?.isNotEmpty() == true
            allowedCooldownIds = if (blockedByVitals) emptySet() else poses.filter {
                screening?.exerciseOk(it.name, it.primaryMuscle, it.secondaryMuscles) != false
            }.map { it.id }.toSet()
        }
    }
    val cooldown = remember(poses, trainedMuscles, allowedCooldownIds, blockedByVitals, sessionId) {
        val stretchMoves = poses.filter { it.name !in setOf("Yoga Flow", "Suryanamaskar (Sun Salutation)") && it.id in allowedCooldownIds }
        if (sessionId <= 0L) emptyList() else {
            val ranked = stretchMoves.map { it to stretchMatchScore(it, trainedMuscles) }
                .filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(4)
            val general = listOf("Cat-Cow Stretch", "Child's Pose", "World's Greatest Stretch")
                .mapNotNull { name -> stretchMoves.firstOrNull { it.name == name } }
            (ranked + general).distinctBy { it.id }.take(4)
        }
    }

    ScreenScaffold("Yoga & mobility", back) {
        FDHeroBanner(
            imageRes = com.fitdecoded.india.R.drawable.hero_train_workout,
            title = if (sessionId > 0L) "Cool down after your workout" else "Move, stretch & reset",
            subtitle = if (sessionId > 0L && trainedMuscles.isNotEmpty()) "A few gentle stretches for ${trainedMuscles.take(4).joinToString()}." else "Beginner-friendly yoga and stretches with clear steps and video guides",
            badge = if (sessionId > 0L) "YOUR COOLDOWN" else "YOGA & MOBILITY",
            height = 150.dp,
        )
        if (sessionId > 0L) {
            SectionTitle("Suggested for the muscles you trained")
            if (blockedByVitals) {
                Text("Your latest health check recommends avoiding exercise today. Rest and follow your clinician's advice.", color = FD.Warning)
            } else if (cooldown.isEmpty()) {
                Text("Try a gentle full-body stretch and stop if anything hurts.", color = FD.TextMuted)
            } else {
                cooldown.forEach { move -> YogaMoveCard(move) { nav(R.exercise(move.id)) } }
            }
            PrimaryButton("Finish cooldown & view workout", { nav(R.sessionDetail(sessionId, prs)) }, Modifier.fillMaxWidth(), icon = Icons.Default.PlayCircle)
            Text("You can pause or skip any stretch. This cooldown is guidance, not medical care.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        }
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.SelfImprovement, null, tint = FD.Accent)
                Column {
                    Text("Go at your own pace", style = MaterialTheme.typography.titleSmall)
                    Text("Choose a movement to see step-by-step instructions, a demo when available, and a video tutorial.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
        }
        SectionTitle(if (sessionId > 0L) "More yoga & stretches" else "Yoga & mobility moves")
        poses.filter { pose -> cooldown.none { it.id == pose.id } }.forEach { pose -> YogaMoveCard(pose) { nav(R.exercise(pose.id)) } }
        if (poses.isEmpty()) {
            Text("Yoga moves are being added to your exercise library. Check back after it finishes loading.", color = FD.TextMuted)
        }
        Spacer(Modifier.height(4.dp))
        Text("Choose a comfortable range and stop if a pose causes pain, dizziness or unusual shortness of breath. Yoga guidance is general and does not replace advice from your clinician.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    }
}

private fun stretchMatchScore(exercise: Exercise, trainedMuscles: List<String>): Int {
    fun group(raw: String): String = when {
        "chest" in raw.lowercase() -> "chest"
        "shoulder" in raw.lowercase() -> "shoulders"
        "tricep" in raw.lowercase() -> "triceps"
        "hamstring" in raw.lowercase() -> "hamstrings"
        "quad" in raw.lowercase() -> "quadriceps"
        "glute" in raw.lowercase() -> "glutes"
        "hip" in raw.lowercase() -> "hips"
        "calf" in raw.lowercase() || "calves" in raw.lowercase() -> "calves"
        "back" in raw.lowercase() || "lat" in raw.lowercase() -> "back"
        "abs" in raw.lowercase() || "core" in raw.lowercase() -> "core"
        else -> raw.lowercase().trim()
    }
    val trained = trainedMuscles.map(::group).toSet()
    return (listOf(exercise.primaryMuscle) + exercise.secondaryMuscles.split(","))
        .map(::group).distinct().count { it in trained }
}

@Composable
private fun YogaMoveCard(exercise: Exercise, onOpen: () -> Unit) {
    val target = targetText(exercise)
    val targetDescription = if (target.first == "Reps") "${target.second} reps" else "${target.second} ${target.third}"
    FDCard(onClick = onOpen, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Accessibility, null, tint = FD.Accent)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(exercise.name, style = MaterialTheme.typography.titleSmall)
                Text("${exercise.difficulty.replaceFirstChar { it.uppercase() }} · $targetDescription", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Text(exercise.description, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
            }
            Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
        }
        Spacer(Modifier.height(8.dp))
        SecondaryButton("Steps & video", onOpen, Modifier.fillMaxWidth(), icon = Icons.Default.PlayCircle)
    }
}
