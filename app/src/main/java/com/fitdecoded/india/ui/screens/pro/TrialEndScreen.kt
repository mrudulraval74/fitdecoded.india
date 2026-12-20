package com.fitdecoded.india.ui.screens.pro

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.billing.ProPlans
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.theme.FD

/** What the user did during the free trial, counted on this phone. */
data class TrialRecap(val meals: Int, val questions: Int) {
    /** "You logged 9 meals and asked the coach 4 questions". */
    val line: String get() = "You logged ${plural(meals, "meal")} and asked the coach ${plural(questions, "question")}"

    companion object {
        private fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"
        /** The trial's window: the [ProPlans.TRIAL_DAYS] days that ended at [until]. */
        fun window(until: Long): LongRange = (until - ProPlans.TRIAL_DAYS * 24L * 60 * 60 * 1000)..until
    }
}

/**
 * Shown once after the free trial ends (and the user hasn't bought a plan): a recap of the trial, then the plans.
 * Opened from MainActivity on the first open after the trial ends.
 */
@Composable
fun TrialEndScreen(onBack: () -> Unit) {
    val c = LocalContext.current.container
    var recap by remember { mutableStateOf<TrialRecap?>(null) }
    LaunchedEffect(Unit) {
        val until = c.billing.endedTrialUntil ?: return@LaunchedEffect
        val w = TrialRecap.window(until)
        recap = TrialRecap(c.repo.mealDao.countLoggedBetween(w.first, w.last), c.repo.habitDao.countCoachQuestionsBetween(w.first, w.last))
    }
    PaywallScreen(onBack, title = "Your trial has ended") {
        FDCard(padding = 18.dp) {
            Text("Your ${ProPlans.TRIAL_DAYS}-day Pro trial is over", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            recap?.let {
                Text("${it.line}. Keep going with a plan below.", style = MaterialTheme.typography.bodyMedium, color = FD.Accent, modifier = Modifier.padding(top = 6.dp))
            }
            Text("Your logs stay on this phone and the free features keep working. Pro features unlock again with any plan.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
