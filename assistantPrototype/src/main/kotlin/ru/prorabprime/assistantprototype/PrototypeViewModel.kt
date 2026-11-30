package ru.prorabprime.assistantprototype

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class PrototypeViewModel(
    private val application: Application,
) : AndroidViewModel(application) {
    private val gemma = GemmaPrototype(application)
    private var image: ByteArray? = null
    private var audio: ByteArray? = null
    private var recorder: VoiceCapture? = null
    private val mutableState = MutableStateFlow(PrototypeState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                val current = withContext(Dispatchers.IO) { gemma.state() }
                mutableState.update { it.copy(model = current) }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun download() = launchOperation {
        gemma.download()
    }

    fun attachImage(uri: Uri) = launchOperation {
        image = readImage(uri)
        mutableState.update { it.copy(hasImage = true) }
    }

    fun record() {
        if (recorder != null || state.value.busy) return
        val capture = VoiceCapture()
        recorder = capture
        mutableState.update { it.copy(recording = true, error = null) }
        viewModelScope.launch {
            try {
                audio = withContext(Dispatchers.IO) { capture.record() }
                mutableState.update { it.copy(hasAudio = true) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update { it.copy(error = "Не удалось записать звук.") }
            } finally {
                recorder = null
                mutableState.update { it.copy(recording = false) }
            }
        }
    }

    fun stopRecording() {
        recorder?.stop()
    }

    fun microphoneDenied() {
        mutableState.update { it.copy(error = "Разрешите доступ к микрофону или введите запрос текстом.") }
    }

    fun clearInputs() {
        image = null
        audio = null
        mutableState.update { it.copy(hasImage = false, hasAudio = false, error = null) }
    }

    fun propose(text: String) {
        val input = PrototypeInput(text.trim(), image, audio)
        if (input.text.isEmpty() && input.image == null && input.audio == null) return
        launchOperation {
            val start = SystemClock.elapsedRealtime()
            val reply = gemma.propose(input)
            val elapsed = (SystemClock.elapsedRealtime() - start) / MS_PER_SECOND
            val proposal = PrototypeProposal(input.text, summarize(reply), reply, elapsed)
            mutableState.update { it.copy(proposals = it.proposals + proposal) }
        }
    }

    private fun launchOperation(block: suspend () -> Unit) {
        if (state.value.busy || state.value.recording) return
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                runCatching { withContext(Dispatchers.IO) { block() } }.onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    val message = failure.localizedMessage?.take(ERROR_LIMIT).orEmpty()
                    mutableState.update { it.copy(error = "Операция не завершена. $message") }
                }
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    private fun readImage(uri: Uri): ByteArray {
        val resolver = application.contentResolver
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        check(options.outWidth > 0 && options.outHeight > 0) { "Фото не удалось прочитать." }
        val longest = maxOf(options.outWidth, options.outHeight)
        options.inSampleSize = Integer.highestOneBit((longest / IMAGE_EDGE).coerceAtLeast(1))
        options.inJustDecodeBounds = false
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        checkNotNull(bitmap) { "Фото не удалось прочитать." }
        return try {
            ByteArrayOutputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output))
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val IMAGE_EDGE = 1_280
        const val JPEG_QUALITY = 90
        const val POLL_INTERVAL_MS = 1_000L
        const val MS_PER_SECOND = 1_000L
        const val ERROR_LIMIT = 240
    }
}

internal data class PrototypeState(
    val model: ModelState = ModelState.Missing,
    val recording: Boolean = false,
    val hasAudio: Boolean = false,
    val hasImage: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val proposals: List<PrototypeProposal> = emptyList(),
)

internal data class PrototypeProposal(
    val typed: String,
    val details: List<Pair<String, String>>,
    val raw: String,
    val seconds: Long,
)

private fun summarize(raw: String): List<Pair<String, String>> {
    val fields = linkedMapOf(
        "transcript" to "Распознано",
        "object" to "Объект",
        "journal_note" to "В журнал",
        "task_title" to "Задача",
        "due_phrase" to "Когда",
        "receipt_total" to "Сумма чека",
        "purchased_on" to "Дата чека",
        "clarification" to "Уточнение",
    )
    val json = runCatching { JSONObject(raw.substringAfter('{').substringBeforeLast('}').let { "{$it}" }) }
        .getOrNull() ?: return emptyList()
    return fields.mapNotNull { (key, label) ->
        if (json.isNull(key)) null else json.optString(key).trim().takeIf { it.isNotEmpty() }?.let { label to it }
    }
}
