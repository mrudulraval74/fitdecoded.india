package com.fitdecoded.india.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.AppContainer
import com.fitdecoded.india.backup.ShareCardExporter
import com.fitdecoded.india.backup.ShareCardExporter.Format
import com.fitdecoded.india.backup.ShareCardExporter.Target
import com.fitdecoded.india.ui.theme.FD

/**
 * The app-wide social share entry point: a share icon that opens a small sheet to pick
 * Post 4:5 / Story 9:16 / Square 1:1, then Share (WhatsApp, Instagram, Facebook, X…) or Save to Photos.
 * [build] gathers the numbers when tapped, so the card always shows current data; return null if there is nothing to share.
 */
@Composable
fun ShareButton(description: String, build: suspend AppContainer.() -> ShareCardExporter.StatCard?) {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) { Icon(Icons.Default.Share, description) }
    if (open) ShareSheet(description, onDismiss = { open = false }, build = build)
}

/** The same, styled for the photo hero header. */
@Composable
fun HeroShareButton(description: String, build: suspend AppContainer.() -> ShareCardExporter.StatCard?) {
    var open by remember { mutableStateOf(false) }
    HeroIconButton(Icons.Default.Share, description) { open = true }
    if (open) ShareSheet(description, onDismiss = { open = false }, build = build)
}

@Composable
fun ShareSheet(title: String, onDismiss: () -> Unit, build: suspend AppContainer.() -> ShareCardExporter.StatCard?) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    var format by remember { mutableStateOf(Format.POST) }
    fun go(target: Target) {
        // Close the sheet only when the card is made. Closing it first ended this composable's coroutine scope, which
        // cancelled the card while it was being drawn: Share did nothing at all (found in FIT-54 testing).
        actions.run(success = if (target == Target.SAVE) "Saved to Pictures/FitDecoded" else null, guardKey = "share", onFinally = onDismiss) {
            // ValidationException so this text reaches the user; error() showed "Something went wrong" (FIT-54).
            val card = build() ?: throw com.fitdecoded.india.data.repo.ValidationException("Nothing to share yet. Log something first.")
            ShareCardExporter(ctx).shareStats(card, format, target).getOrThrow()
        }
    }
    FDDialog(title, onDismiss, confirmLabel = "Share", onConfirm = { go(Target.SHARE) }) {
        Text("Pick a size for where you'll post it.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Format.entries.forEach { f -> FDChip(f.label, format == f) { format = f } }
        }
        Text(
            when (format) {
                Format.POST -> "Instagram and Facebook feed posts."
                Format.STORY -> "Instagram or Facebook Story, WhatsApp Status, Reels cover."
                Format.SQUARE -> "WhatsApp chats, X, LinkedIn."
            },
            style = MaterialTheme.typography.bodySmall, color = FD.TextFaint,
        )
        Text("The caption includes the app link and #FitDecoded. Your health details stay private unless they're on the card.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        if (ShareCardExporter.canSaveToGallery) SecondaryButton("Save to Photos", { go(Target.SAVE) }, Modifier.fillMaxWidth())
    }
}
