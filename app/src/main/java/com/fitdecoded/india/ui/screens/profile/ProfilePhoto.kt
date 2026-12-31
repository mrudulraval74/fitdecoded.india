package com.fitdecoded.india.ui.screens.profile

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.repo.ValidationException
import com.fitdecoded.india.domain.PhotoFrame
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.i18n.tr
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Your picture with a small camera; tap it to add, adjust, change or remove the photo. */
@Composable
fun ProfilePhotoButton(name: String?, size: Dp, onClick: () -> Unit) {
    val title = tr("Edit profile photo")
    val badge = (size * 0.3f).coerceAtLeast(20.dp)
    Box(Modifier.semantics { contentDescription = title }.clickable(role = Role.Button, onClick = onClick)) {
        ProfileAvatar(name, size)
        Box(Modifier.align(Alignment.BottomEnd).size(badge).clip(CircleShape).background(FD.Panel), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.PhotoCamera, null, tint = FD.Accent, modifier = Modifier.size(badge * 0.6f))
        }
    }
}

/** The sheet and the adjust page behind every profile photo button. Returns what opens the sheet. */
@Composable
fun rememberProfilePhotoEditor(): () -> Unit {
    val images = LocalContext.current.container.images
    val actions = rememberActions()
    val version by images.avatarVersion.collectAsStateWithLifecycle()
    val hasPhoto = remember(version) { images.avatarFile.exists() }
    var menu by remember { mutableStateOf(false) }
    var adjusting by remember { mutableStateOf<Bitmap?>(null) }
    val picker = rememberImagePicker { uri ->
        menu = false
        actions.run(guardKey = "profile_photo") {
            adjusting = withContext(Dispatchers.IO) { images.openForAvatar(uri) } ?: throw ValidationException("Couldn't read that image. Try another photo.")
        }
    }
    if (menu) FDBottomSheet({ menu = false }, title = if (hasPhoto) "Change profile photo" else "Add profile photo") {
        if (hasPhoto) PrimaryButton("Adjust photo", {
            menu = false
            actions.run(guardKey = "profile_photo") {
                adjusting = withContext(Dispatchers.IO) { images.avatarOriginal() } ?: throw ValidationException("Couldn't open your photo. Choose it again.")
            }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.Crop)
        ImageSourceButtons(picker)
        Text("Saved privately on this phone as a small, high-quality copy. Location data is removed.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        if (hasPhoto) SecondaryButton("Remove photo", { images.removeAvatar(); menu = false }, Modifier.fillMaxWidth(), color = FD.Error)
    }
    adjusting?.let { photo ->
        PhotoAdjustDialog(photo, onCancel = { adjusting = null }) { adjusted, crop ->
            actions.run("Profile photo updated", onFinally = { adjusting = null }, guardKey = "profile_photo") {
                if (!withContext(Dispatchers.IO) { images.saveAvatar(adjusted, crop) }) throw ValidationException("Couldn't save the photo. Check the free space on your phone and try again.")
            }
        }
    }
    return { menu = true }
}

/** Full page to place a photo in the round frame: drag to move, pinch or slide to zoom, and turn it. */
@Composable
internal fun PhotoAdjustDialog(source: Bitmap, onCancel: () -> Unit, onSave: (Bitmap, PhotoFrame.Crop) -> Unit) {
    var photo by remember(source) { mutableStateOf(source) }
    var frame by remember(photo) { mutableStateOf(PhotoFrame.of(photo.width, photo.height)) }
    var saving by remember { mutableStateOf(false) }
    val image = remember(photo) { photo.asImageBitmap() }
    val label = tr("Your photo in a round frame")
    Dialog({ if (!saving) onCancel() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier.fillMaxSize().background(FD.Bg).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Adjust photo", style = MaterialTheme.typography.headlineMedium, color = FD.Text)
            Text("Drag to move. Pinch or use the slider to zoom.", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted, textAlign = TextAlign.Center)
            Canvas(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f).clipToBounds().semantics { contentDescription = label }
                    .pointerInput(photo) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            if (saving) return@detectTransformGestures
                            val d = size.width * FRAME
                            frame = frame.zoomed(frame.zoom * zoom, (centroid.x - size.width / 2f) / d, (centroid.y - size.height / 2f) / d)
                                .panned(pan.x / d, pan.y / d)
                        }
                    },
            ) {
                val d = size.width * FRAME
                val scale = d / frame.side
                val edge = (size.width - d) / 2
                drawImage(image, dstOffset = IntOffset((edge - frame.left * scale).roundToInt(), (edge - frame.top * scale).roundToInt()),
                    dstSize = IntSize((photo.width * scale).roundToInt(), (photo.height * scale).roundToInt()), filterQuality = FilterQuality.Medium)
                val round = Rect(Offset(edge, edge), androidx.compose.ui.geometry.Size(d, d))
                drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(round) }, Color.Black.copy(alpha = 0.6f))
                drawCircle(Color.White, d / 2, style = Stroke(2.dp.toPx()))
            }
            val zoomLabel = tr("Zoom")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.widthIn(max = 420.dp)) {
                Text("Zoom", style = MaterialTheme.typography.labelLarge, color = FD.Text)
                Spacer(Modifier.width(12.dp))
                Slider(frame.zoom, { frame = frame.zoomed(it) }, Modifier.weight(1f).semantics { contentDescription = zoomLabel }, enabled = !saving, valueRange = 1f..PhotoFrame.MAX_ZOOM,
                    colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent, inactiveTrackColor = FD.Border))
            }
            SecondaryButton("Rotate", {
                photo = Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, Matrix().apply { postRotate(90f) }, true)
            }, enabled = !saving, icon = Icons.AutoMirrored.Filled.RotateRight)
            Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton("Cancel", onCancel, Modifier.weight(1f), enabled = !saving)
                PrimaryButton("Save photo", { saving = true; onSave(photo, frame.crop()) }, Modifier.weight(1f), enabled = !saving)
            }
        }
    }
}

/** Width of the round frame, as a part of the picture area. */
private const val FRAME = 0.9f
