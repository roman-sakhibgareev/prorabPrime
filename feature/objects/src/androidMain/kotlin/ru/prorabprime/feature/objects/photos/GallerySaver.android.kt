package ru.prorabprime.feature.objects.photos

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Saves a copy of a camera capture into the device gallery (`Pictures/ProrabPrime`) so photos
 * survive app updates, uninstalls, or failed uploads.
 */
internal object GallerySaver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun saveInBackground(
        context: Context,
        sourceUri: Uri,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        val appContext = context.applicationContext
        scope.launch(dispatcher) {
            save(appContext, sourceUri, dispatcher)
        }
    }

    suspend fun save(
        context: Context,
        sourceUri: Uri,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
    ): Boolean = withContext(dispatcher) {
        try {
            val fileName = "ProrabPrime_${timestampFormat().format(Date())}.jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveWithMediaStore(context, sourceUri, fileName)
            } else {
                saveLegacy(context, sourceUri, fileName)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
            Log.w(TAG, "Could not save photo copy to gallery: $sourceUri", failure)
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveWithMediaStore(
        context: Context,
        sourceUri: Uri,
        fileName: String,
    ): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, MIME_JPEG)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM_NAME")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val destination = resolver.insert(collection, values) ?: return false
        return try {
            val copied = resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(destination)?.use { output ->
                    input.copyTo(output)
                    true
                } ?: false
            } ?: false
            if (!copied) {
                resolver.delete(destination, null, null)
                return false
            }
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(destination, ready, null, null)
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
            resolver.delete(destination, null, null)
            throw failure
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(
        context: Context,
        sourceUri: Uri,
        fileName: String,
    ): Boolean {
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val albumDir = File(picturesDir, ALBUM_NAME).apply { mkdirs() }
        val target = File(albumDir, fileName)
        val copied = context.contentResolver.openInputStream(sourceUri)?.use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
                true
            }
        } ?: false
        if (!copied) {
            target.delete()
            return false
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(MIME_JPEG), null)
        return true
    }

    private fun timestampFormat(): SimpleDateFormat = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)

    private const val ALBUM_NAME = "ProrabPrime"
    private const val MIME_JPEG = "image/jpeg"
    private const val TAG = "GallerySaver"
}
