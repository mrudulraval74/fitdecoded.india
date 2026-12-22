package com.fitdecoded.india.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD

private val REASONS = listOf(
    "offensive" to "Offensive or inappropriate",
    "unsafe" to "Unsafe health or exercise advice",
    "wrong" to "Wrong or misleading",
    "other" to "Something else",
)

/**
 * "Report" link under an AI answer (Google Play AI-generated content policy: users can flag offensive or harmful AI
 * output without leaving the app). The report, with the answer text the user can see, goes to the owner console.
 * [feature] is one of coach, recipes, body_photo, workout_plan, food_photo (meal photo or typed-food estimate), other.
 */
@Composable
fun AiReportButton(feature: String, aiText: String, modifier: Modifier = Modifier) {
    val actions = rememberActions()
    var open by remember { mutableStateOf(false) }
    var sent by remember(aiText) { mutableStateOf(false) }
    TextButton({ if (!sent) open = true }, modifier, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
        Icon(Icons.Outlined.Flag, null, tint = FD.TextFaint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(if (sent) "Reported" else "Report", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
    }
    if (open) {
        var reason by remember { mutableStateOf("offensive") }
        var note by remember { mutableStateOf("") }
        FDDialog("Report this AI answer?", { open = false }, "Send report", onConfirm = {
            actions.run("Thanks, we'll review it", onDone = { sent = true; open = false }, guardKey = "ai_report") {
                owner.reportAi(feature, reason, note, aiText)
            }
        }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                REASONS.forEach { (key, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(reason == key, { reason = key })
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                TextInput(note, { note = it.take(1000) }, "What was wrong? (optional)", singleLine = false)
                Text("The AI answer you're reporting is sent with your report so we can review it. Nothing else from your data is included.",
                    style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            }
        }
    }
}
