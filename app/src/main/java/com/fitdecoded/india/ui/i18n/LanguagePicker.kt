package com.fitdecoded.india.ui.i18n

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.components.InlineLoader
import com.fitdecoded.india.ui.theme.FD

/** English and seven Indian languages. Language names are always shown in their own script. */
@Composable
fun LanguagePicker() {
    FDCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Translate, null, tint = FD.Accent)
            Spacer(Modifier.width(10.dp))
            androidx.compose.material3.Text("Language · भाषा · ભાષા", style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(10.dp))
        // Three per row, two on narrow screens or with large text, one with both, so every name fits; the last row is padded so chips keep the same width.
        val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 380
        val largeText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
        val perRow = if (narrow && largeText) 1 else if (narrow || largeText) 2 else 3
        Translator.Lang.entries.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { l ->
                    val selected = Translator.lang == l
                    FilterChip(selected, { Translator.setLanguage(l) }, label = { androidx.compose.material3.Text(l.label, maxLines = 1) },
                        leadingIcon = if (selected) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                        modifier = Modifier.weight(1f))
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        when (val s = Translator.status) {
            Translator.Status.Downloading -> { Spacer(Modifier.height(8.dp)); InlineLoader("Downloading the ${Translator.lang.englishName} language pack (one time, about 30 MB)") }
            is Translator.Status.Failed -> {
                Text(s.message, style = MaterialTheme.typography.bodySmall, color = FD.Error, modifier = Modifier.padding(top = 8.dp))
                TextButton({ Translator.setLanguage(Translator.lang) }) { Text("Try again", color = FD.Accent) }
            }
            Translator.Status.Ready -> if (Translator.lang != Translator.Lang.EN) Text(
                "Translated on your phone and works offline. Some words may read a little machine-translated.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
