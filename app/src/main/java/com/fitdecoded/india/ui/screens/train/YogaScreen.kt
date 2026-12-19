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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.components.FDHeroBanner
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
)

@Composable
fun YogaScreen(nav: (String) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val exercises by repo.exerciseDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val poses = yogaExerciseNames.mapNotNull { name -> exercises.firstOrNull { it.name.equals(name, ignoreCase = true) } }

    ScreenScaffold("Yoga & mobility", back) {
        FDHeroBanner(
            imageRes = com.fitdecoded.india.R.drawable.hero_train_workout,
            title = "Move, stretch & reset",
            subtitle = "Beginner-friendly routines with clear steps and video guides",
            badge = "YOGA",
            height = 150.dp,
        )
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.SelfImprovement, null, tint = FD.Accent)
                Column {
                    Text("Go at your own pace", style = MaterialTheme.typography.titleSmall)
                    Text("Choose a movement to see step-by-step instructions, a demo when available, and a video tutorial.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
        }
        SectionTitle("Yoga & mobility moves")
        poses.forEach { pose -> YogaMoveCard(pose) { nav(R.exercise(pose.id)) } }
        if (poses.isEmpty()) {
            Text("Yoga moves are being added to your exercise library. Check back after it finishes loading.", color = FD.TextMuted)
        }
        Spacer(Modifier.height(4.dp))
        Text("Choose a comfortable range and stop if a pose causes pain, dizziness or unusual shortness of breath. Yoga guidance is general and does not replace advice from your clinician.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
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
