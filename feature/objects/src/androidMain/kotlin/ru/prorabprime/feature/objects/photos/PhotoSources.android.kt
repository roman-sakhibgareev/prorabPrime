package ru.prorabprime.feature.objects.photos

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import ru.prorabprime.domain.model.LocalImageRef

@Composable
internal actual fun rememberPhotoSources(onPicked: (List<LocalImageRef>) -> Unit): PhotoSources {
    val context = LocalContext.current
    val deliver by rememberUpdatedState(onPicked)
    // Saveable: while the camera app is in front the system may kill this process; the file it
    // is writing to must still be known when the result comes back.
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val capture = pendingCapture
        pendingCapture = null
        if (capture == null) return@rememberLauncherForActivityResult
        if (saved) {
            GallerySaver.saveInBackground(context, Uri.parse(capture))
            deliver(listOf(LocalImageRef(capture)))
        } else {
            deleteCaptureFile(context, capture)
        }
    }
    val gallery =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKED)) { uris ->
            if (uris.isNotEmpty()) deliver(uris.map { LocalImageRef(it.toString()) })
        }

    return remember(camera, gallery) {
        object : PhotoSources {
            override fun takePhoto() {
                val uri = newCaptureUri(context) ?: return
                pendingCapture = uri.toString()
                camera.launch(uri)
            }

            override fun pickFromGallery() {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
    }
}

/** A new file in the app's cache for the camera to write to, shared through the FileProvider. */
private fun newCaptureUri(context: Context): Uri? = try {
    val directory = File(context.cacheDir, CAPTURE_DIRECTORY).apply { mkdirs() }
    pruneStaleCaptures(directory)
    val file = File.createTempFile("capture-", ".jpg", directory)
    FileProvider.getUriForFile(context, "${context.packageName}.captures", file)
} catch (failure: IOException) {
    Log.w(TAG, "Could not create temp file for camera capture", failure)
    null
} catch (failure: IllegalArgumentException) {
    Log.w(TAG, "Could not share temp file for camera capture", failure)
    null
}

private fun deleteCaptureFile(context: Context, uriString: String) {
    val name = Uri.parse(uriString).lastPathSegment ?: return
    val file = File(File(context.cacheDir, CAPTURE_DIRECTORY), name)
    if (file.isFile) file.delete()
}

private fun pruneStaleCaptures(directory: File) {
    val cutoff = System.currentTimeMillis() - STALE_CAPTURE_AGE_MS
    directory.listFiles()?.forEach { file ->
        if (file.isFile && file.lastModified() < cutoff) file.delete()
    }
}

private const val CAPTURE_DIRECTORY = "captures"
private const val MAX_PICKED = 20
private const val STALE_CAPTURE_AGE_MS = 24L * 60 * 60 * 1000
private const val TAG = "PhotoSources"
