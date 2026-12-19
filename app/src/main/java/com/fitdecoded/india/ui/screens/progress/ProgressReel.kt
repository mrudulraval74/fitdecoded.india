package com.fitdecoded.india.ui.screens.progress

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.backup.ProgressReelMaker
import com.fitdecoded.india.data.db.ProgressPhoto
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/**
 * Pick a pose, then the phone renders a 9:16 progress reel (intro, photo timeline, before/after wipe, stats),
 * ready to share to Instagram Reels, WhatsApp Status or YouTube Shorts, or to save to Movies/FitDecoded.
 */
@Composable
fun ProgressReelDialog(photos: List<ProgressPhoto>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    val scope = rememberCoroutineScope()
    val poses = remember(photos) { ProgressReelMaker.posesWithProgress(photos) }
    var pose by remember(poses) { mutableStateOf(poses.firstOrNull() ?: "front") }
    var progress by remember { mutableStateOf<Float?>(null) }
    var result by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun create() {
        error = null; result = null; progress = 0f
        job = scope.launch {
            try {
                val maker = ProgressReelMaker(ctx)
                val story = maker.story(pose)
                result = maker.render(story) { p -> progress = p }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                error = e.message ?: "Couldn't make the reel on this phone"
            } finally { progress = null }
        }
    }

    val done = result
    FDDialog(
        title = "Progress reel",
        onDismiss = { job?.cancel(); onDismiss() },
        confirmLabel = when { done != null -> "Share"; progress != null -> "Making…"; else -> "Create reel" },
        confirmEnabled = progress == null && poses.isNotEmpty(),
        onConfirm = { if (done != null) ProgressReelMaker.share(ctx, done) else create() },
        dismissLabel = if (progress != null) "Cancel" else "Close",
    ) {
        if (poses.isEmpty()) {
            Text("Take at least two photos of the same pose on different days, then come back.", color = FD.TextMuted)
            return@FDDialog
        }
        Text("A 15-second vertical video: your photos from day one to today, a before/after reveal and your numbers. Made on your phone; nothing is uploaded.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        if (poses.size > 1 && progress == null && done == null) {
            Text("Pose", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                poses.forEach { p -> FDChip(p.replaceFirstChar { it.uppercase() } + " (${photos.count { it.pose == p }})", pose == p) { pose = p } }
            }
        }
        progress?.let { p ->
            Text("Rendering ${(p * 100).toInt()}%", style = MaterialTheme.typography.titleSmall, color = FD.Accent)
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = FD.Accent)
        }
        if (done != null) {
            Text("Your reel is ready (${done.length() / 1024} KB). Share it, or save it to Movies/FitDecoded. Add music in Instagram or WhatsApp when you post.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            if (android.os.Build.VERSION.SDK_INT >= 29) SecondaryButton("Save to Photos", {
                actions.run("Saved to Movies/FitDecoded") { ProgressReelMaker.saveToGallery(ctx, done) }
            }, Modifier.fillMaxWidth())
            SecondaryButton("Make another", { result = null }, Modifier.fillMaxWidth())
        }
        error?.let { Text(it, color = FD.Error, style = MaterialTheme.typography.bodySmall) }
    }
}
