package com.fitdecoded.india.ui.components

import android.net.Uri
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
import com.fitdecoded.india.container

class ImagePicker(val takePhoto: () -> Unit, val pickGallery: () -> Unit)

/**
 * Camera uses the system camera app writing into a private FileProvider file (no CAMERA permission needed);
 * gallery uses the Android Photo Picker (no storage permission needed). Only the chosen image is accessed.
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
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(onImage) }
    return remember {
        ImagePicker(
            takePhoto = {
                val (file, uri) = ctx.container.images.newCaptureUri()
                pendingPath = file.absolutePath; pendingUri = uri
                runCatching { camera.launch(uri) }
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
