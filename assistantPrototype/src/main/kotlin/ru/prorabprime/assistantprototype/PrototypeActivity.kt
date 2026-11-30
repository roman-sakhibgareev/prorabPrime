package ru.prorabprime.assistantprototype

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider

// This Activity uses the contract directly and has no Fragment dependency.
@SuppressLint("InvalidFragmentVersionForActivityResult")
class PrototypeActivity : ComponentActivity() {
    private val model by lazy { ViewModelProvider(this)[PrototypeViewModel::class.java] }
    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.record() else model.microphoneDenied()
    }
    private val image = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.attachImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PrototypeScreen(
                model = model,
                onRecord = ::requestRecording,
                onAttach = { image.launch("image/*") },
            )
        }
    }

    override fun onStop() {
        model.stopRecording()
        super.onStop()
    }

    private fun requestRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            model.record()
        } else {
            microphone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
