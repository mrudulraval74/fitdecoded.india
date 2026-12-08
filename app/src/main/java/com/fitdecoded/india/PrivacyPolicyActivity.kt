package com.fitdecoded.india

import com.fitdecoded.india.ui.i18n.Text
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.ui.components.AppBackground
import com.fitdecoded.india.ui.components.FDHeroBanner
import com.fitdecoded.india.ui.components.ScreenScaffold
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FitDecodedTheme
import com.fitdecoded.india.ui.theme.ThemeMode

/**
 * Shows the privacy policy. Opened by Health Connect ("why does this app need access?") and from Settings.
 * Reads assets/privacy_policy.md and renders headings/bullets simply.
 */
class PrivacyPolicyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val text = runCatching { assets.open("privacy_policy.md").bufferedReader().readText() }.getOrDefault("Privacy policy unavailable.")
        val settingsFlow = (application as FitDecodedApp).container.settings.settings
        setContent {
            val prefs by settingsFlow.collectAsStateWithLifecycle(null)
            FitDecodedTheme(prefs?.themeMode ?: ThemeMode.SYSTEM) {
                AppBackground {
                    ScreenScaffold("Privacy policy", onBack = { finish() }, bottomPadding = 32.dp) {
                        FDHeroBanner(
                            imageRes = AppR.drawable.hero_profile_identity,
                            title = "Privacy & local-first control",
                            subtitle = "Zero ads, zero trackers, local encrypted storage by default",
                            badge = "Zero Trackers",
                            height = 104.dp,
                        )
                        text.lines().forEach { raw ->
                            val line = raw.replace("**", "").replace("*", "")
                            val trimmed = line.trimStart()
                            val indent = if (line.startsWith("  - ") || line.startsWith("    - ")) 16.dp else 0.dp
                            when {
                                trimmed.startsWith("# ") -> Text(trimmed.removePrefix("# "), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                                trimmed.startsWith("## ") -> Text(trimmed.removePrefix("## "), style = MaterialTheme.typography.titleMedium, color = FD.Accent, modifier = Modifier.padding(top = 10.dp).semantics { heading() })
                                trimmed.startsWith("- ") -> Text("•  " + trimmed.removePrefix("- "), style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted, modifier = Modifier.padding(start = indent))
                                trimmed.isBlank() -> {}
                                else -> Text(trimmed, style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                            }
                        }
                        TextButton({ finish() }) { Text("Close", color = FD.Accent, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
