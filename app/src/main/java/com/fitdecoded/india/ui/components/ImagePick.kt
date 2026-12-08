package com.fitdecoded.india.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fitdecoded.india.container

class ImagePicker(val takePhoto: () -> Unit, val pickGallery: () -> Unit)

/**
 * Camera uses the system camera app writing into a private FileProvider file (requests CAMERA permission
 * when declared in the manifest to prevent SecurityException on Android); gallery uses the Photo Picker.
 */
@Composable
fun rememberImagePicker(onImage: (Uri) -> Unit): ImagePicker {
    val ctx = LocalContext.current
    // Saved across activity recreation: the camera app may cause our activity to be recreated or even the
    // process to be restarted while it is open.
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        // Some OEM camera apps report "cancelled" even though they wrote the photo, so trust the file itself.
        val file = pendingPath?.let { java.io.File(it) }
        val uri = pendingUri
        if (uri != null && file != null && file.exists() && file.length() > 0) onImage(uri)
        else if (ok && uri != null) onImage(uri)
        pendingPath = null; pendingUri = null
    }
    fun launchCapture() {
        val (file, uri) = ctx.container.images.newCaptureUri()
        pendingPath = file.absolutePath; pendingUri = uri
        runCatching { camera.launch(uri) }
            .onFailure { Toast.makeText(ctx, com.fitdecoded.india.ui.i18n.Translator.lookup("Couldn't open camera."), Toast.LENGTH_SHORT).show() }
    }
    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCapture()
        else Toast.makeText(ctx, com.fitdecoded.india.ui.i18n.Translator.lookup("Allow Camera permission to take a photo."), Toast.LENGTH_SHORT).show()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(onImage) }
    return remember {
        ImagePicker(
            takePhoto = {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCapture()
                else camPermLauncher.launch(Manifest.permission.CAMERA)
            },
            pickGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
    }
}

@Composable
fun ImageSourceButtons(picker: ImagePicker, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PrimaryButton("Camera", picker.takePhoto, Modifier.weight(1f), icon = Icons.Default.PhotoCamera)
        SecondaryButton("Gallery", picker.pickGallery, Modifier.weight(1f), icon = Icons.Default.PhotoLibrary)
    }
}

/**
 * "Take photo / Gallery" pair for screens that read details from a photo (lab report, supplement label, medicine pack).
 * Shows a loader with [busyLabel] while the photo is being read.
 */
@Composable
fun ScanFromPhotoButtons(label: String, busy: Boolean, onImage: (Uri) -> Unit, modifier: Modifier = Modifier, busyLabel: String = "Reading photo…") {
    val picker = rememberImagePicker(onImage)
    if (busy) InlineLoader(busyLabel, modifier)
    else Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton(label, picker.takePhoto, Modifier.weight(1.4f), icon = Icons.Default.PhotoCamera)
        SecondaryButton("Gallery", picker.pickGallery, Modifier.weight(1f), icon = Icons.Default.PhotoLibrary)
    }
}
