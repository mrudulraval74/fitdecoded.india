package com.fitdecoded.india

import com.fitdecoded.india.ui.i18n.Text
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.components.AppBackground
import com.fitdecoded.india.ui.components.verticalScrollSafe
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FitDecodedTheme

/**
 * Shows the privacy policy. Opened by Health Connect ("why does this app need access?") and from Settings.
 * Reads assets/privacy_policy.md and renders headings/bullets simply.
 */
class PrivacyPolicyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val text = runCatching { assets.open("privacy_policy.md").bufferedReader().readText() }.getOrDefault("Privacy policy unavailable.")
        val mode = kotlinx.coroutines.runBlocking { (application as FitDecodedApp).container.settings.current().themeMode }
        setContent {
            FitDecodedTheme(mode) {
                AppBackground {
                    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScrollSafe().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        text.lines().forEach { raw ->
                            val line = raw.replace("**", "")
                            when {
                                line.startsWith("# ") -> Text(line.removePrefix("# "), style = MaterialTheme.typography.headlineSmall)
                                line.startsWith("## ") -> Text(line.removePrefix("## "), style = MaterialTheme.typography.titleMedium, color = FD.Accent, modifier = Modifier.padding(top = 10.dp))
                                line.startsWith("- ") -> Text("•  " + line.removePrefix("- "), style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                                line.isBlank() -> {}
                                else -> Text(line, style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                            }
                        }
                        TextButton({ finish() }) { Text("Close", color = FD.Accent, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
