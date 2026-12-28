package com.fitdecoded.india.ui.screens.train

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.screens.onboarding.EXPERIENCE_LEVELS
import com.fitdecoded.india.ui.screens.onboarding.FITNESS_LEVELS
import com.fitdecoded.india.ui.theme.FD

/**
 * Training experience and fitness level for the pages that make a workout plan with AI. Setup doesn't ask for them:
 * nothing is picked until the user answers here, and the answers are saved to the profile so they are asked once.
 */
@Stable
class TrainingLevelState {
    var experience by mutableStateOf("")
    var fitness by mutableStateOf("")
    /** True while the questions are shown; false once saved answers were found, which shows one line instead. */
    var asking by mutableStateOf(true)
    private var saved = "" to ""

    val answered get() = experience.isNotBlank() && fitness.isNotBlank()

    fun load(experience: String, fitness: String) {
        this.experience = experience
        this.fitness = fitness
        saved = experience to fitness
        asking = !answered
    }

    suspend fun save(repo: FitRepository) {
        val now = experience to fitness
        if (answered && now != saved) {
            repo.setTrainingLevel(experience, fitness)
            saved = now
        }
        asking = false
    }
}

@Composable
fun TrainingLevelQuestions(s: TrainingLevelState) {
    if (s.asking) {
        SectionTitle("Training experience")
        ChoiceChips(EXPERIENCE_LEVELS, s.experience, { it.replaceFirstChar(Char::uppercase) }, { s.experience = it })
        SectionTitle("Current fitness level")
        ChoiceChips(FITNESS_LEVELS, s.fitness, { it.replaceFirstChar(Char::uppercase) }, { s.fitness = it })
    } else {
        SectionTitle("Your level")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${s.experience.replaceFirstChar(Char::uppercase)} · ${s.fitness} fitness", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton({ s.asking = true }) { Text("Change", color = FD.Accent) }
        }
    }
}

/** Says why the button below is off while a question is unanswered. */
@Composable
fun TrainingLevelHint(s: TrainingLevelState) {
    if (!s.answered) Text("Pick your training experience and fitness level to continue.", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
}
