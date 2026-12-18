package com.fitdecoded.india.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.owner.OwnerSync
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.launch

private val ISSUE_TYPES = listOf(
    "bug" to "Something is broken",
    "data" to "Incorrect food or fitness data",
    "ui" to "Screen or usability problem",
    "performance" to "Slow or stuck",
    "other" to "Other",
)

@Composable
fun IssueReportDialog(page: String, owner: OwnerSync, onDismiss: () -> Unit, onSent: () -> Unit) {
    var category by remember { mutableStateOf("bug") }
    var categoryMenu by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    var expected by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val selectedType = ISSUE_TYPES.first { it.first == category }.second
    val canSend = !busy && title.trim().length >= 5 && description.trim().length >= 15

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = FD.Panel,
        title = { Text("Report an issue") },
        text = {
            Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Page: $page", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                Text("Tell us what happened and how to reproduce it. The report includes this page, app version, Android version, phone model and an anonymous install ID. A one-way network hash is kept for up to 7 days to limit spam. No health data or photos are attached; don't include passwords or personal or health details.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Box {
                    OutlinedButton(onClick = { categoryMenu = true }) { Text(selectedType) }
                    DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                        ISSUE_TYPES.forEach { (id, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { category = id; categoryMenu = false }) }
                    }
                }
                OutlinedTextField(title, { title = it.take(160); error = null }, Modifier.fillMaxWidth(), label = { Text("Short title") }, singleLine = true)
                OutlinedTextField(description, { description = it.take(5000); error = null }, Modifier.fillMaxWidth(), label = { Text("What happened?") }, minLines = 3, maxLines = 6)
                OutlinedTextField(steps, { steps = it.take(3000) }, Modifier.fillMaxWidth(), label = { Text("Steps to reproduce (optional)") }, minLines = 2, maxLines = 5)
                OutlinedTextField(expected, { expected = it.take(2000) }, Modifier.fillMaxWidth(), label = { Text("What did you expect? (optional)") }, minLines = 2, maxLines = 4)
                error?.let { Text(it, color = FD.Error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = canSend, onClick = {
                scope.launch {
                    busy = true; error = null
                    try {
                        owner.sendIssue(category, page, title, description, expected, steps)
                        onSent()
                    } catch (e: Exception) {
                        error = e.message ?: "Couldn't send your report. Please try again."
                    } finally { busy = false }
                }
            }) { Text(if (busy) "Sending…" else "Send report", color = FD.Accent) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel", color = FD.TextMuted) } },
    )
}
