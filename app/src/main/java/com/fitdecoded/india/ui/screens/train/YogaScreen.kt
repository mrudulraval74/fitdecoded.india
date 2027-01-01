package com.fitdecoded.india.ui.screens.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.components.FDChip
import com.fitdecoded.india.ui.components.FDHeroBanner
import com.fitdecoded.india.ui.components.PrimaryButton
import com.fitdecoded.india.ui.components.ScreenScaffold
import com.fitdecoded.india.ui.components.SecondaryButton
import com.fitdecoded.india.ui.components.SectionTitle
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD

private val yogaExerciseNames = com.fitdecoded.india.domain.Stretches.FLOWS.reversed() + com.fitdecoded.india.domain.Stretches.STRETCHES

@Composable
fun YogaScreen(nav: (String) -> Unit, back: () -> Unit, sessionId: Long = 0L, prs: Int = 0) {
    val repo = LocalContext.current.container.repo
    val exercises by remember(repo) { repo.exerciseDao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val poses = yogaExerciseNames.mapNotNull { name -> exercises.firstOrNull { it.name.equals(name, ignoreCase = true) } }
    var trainedMuscles by remember(sessionId) { mutableStateOf<List<String>>(emptyList()) }
    var workedExercises by remember(sessionId) { mutableStateOf<List<Exercise>>(emptyList()) }
    var allowedCooldownIds by remember(sessionId) { mutableStateOf<Set<Long>>(emptySet()) }
    var blockedByVitals by remember(sessionId) { mutableStateOf(false) }
    LaunchedEffect(sessionId, poses) {
        if (sessionId > 0L) {
            val sessionRows = repo.sessionDao.sessionSets(sessionId).filter { !it.isWarmup && it.setType != "warmup" }
            val worked = sessionRows.distinctBy { it.exerciseId }.mapNotNull { repo.exerciseDao.get(it.exerciseId) }
            workedExercises = worked
            trainedMuscles = worked.flatMap { listOf(it.primaryMuscle) + it.secondaryMuscles.split(",") }
                .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
            val screening = runCatching { com.fitdecoded.india.domain.HealthScreening.load(repo) }.getOrNull()
            blockedByVitals = screening?.stopToday?.isNotEmpty() == true
            allowedCooldownIds = if (blockedByVitals) emptySet() else poses.filter {
                screening?.exerciseOk(it.name, it.primaryMuscle, it.secondaryMuscles) != false
            }.map { it.id }.toSet()
        }
    }
    val cooldown = remember(poses, workedExercises, allowedCooldownIds, blockedByVitals, sessionId) {
        if (sessionId <= 0L) emptyList()
        else com.fitdecoded.india.domain.Stretches.forWorkout(workedExercises, poses.filter { it.id in allowedCooldownIds }, count = 4, exclude = workedExercises.map { it.id }.toSet())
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

        // Every other stretch and mobility drill in the exercise library (all with photo demos), filtered by muscle.
        val libraryNames = remember { (com.fitdecoded.india.domain.Stretches.LIBRARY_STRETCHES + com.fitdecoded.india.domain.Stretches.LIBRARY_MOBILITY).map { it.lowercase() }.toSet() }
        val more = remember(exercises) { exercises.filter { it.name.lowercase() in libraryNames }.sortedBy { it.name } }
        if (more.isNotEmpty()) {
            var muscle by rememberSaveable { mutableStateOf("All") }
            val muscles = remember(more) { listOf("All", "Warm-up") + more.map { it.primaryMuscle }.distinct().sorted() }
            val mobility = remember { com.fitdecoded.india.domain.Stretches.LIBRARY_MOBILITY.toSet() }
            SectionTitle("More stretches & mobility (${more.size})")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                muscles.forEach { m -> FDChip(m, muscle == m) { muscle = m } }
            }
            val shown = when (muscle) {
                "All" -> more
                "Warm-up" -> more.filter { it.name in mobility }
                else -> more.filter { it.primaryMuscle == muscle }
            }
            FDCard(padding = 4.dp) {
                shown.forEach { e -> StretchRow(e, warmup = e.name in mobility) { nav(R.exercise(e.id)) } }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Choose a comfortable range and stop if a pose causes pain, dizziness or unusual shortness of breath. Yoga guidance is general and does not replace advice from your clinician.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    }
}

@Composable
private fun StretchRow(exercise: Exercise, warmup: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.SelfImprovement, null, tint = FD.Accent)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(exercise.name, style = MaterialTheme.typography.bodyMedium)
            val helpers = exercise.secondaryMuscles.takeIf { it.isNotBlank() }?.let { " · also $it" }.orEmpty()
            Text((if (warmup) "Warm-up · " else "") + exercise.primaryMuscle + helpers + " · ${exercise.repRangeMin}–${exercise.repRangeMax}s",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
        Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
    }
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
