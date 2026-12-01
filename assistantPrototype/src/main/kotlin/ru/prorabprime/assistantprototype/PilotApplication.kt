package ru.prorabprime.assistantprototype

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Composable
internal fun rememberAssistantInputs(model: PrototypeViewModel): Pair<() -> Unit, () -> Unit> {
    val context = LocalContext.current
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.record() else model.microphoneDenied()
    }
    val image = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.attachImage(uri)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.stopRecording() }
    DisposableEffect(model) { onDispose { model.stopRecording() } }
    val record: () -> Unit = {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            model.record()
        } else {
            microphone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    return record to { image.launch(arrayOf("image/*", "application/pdf")) }
}
