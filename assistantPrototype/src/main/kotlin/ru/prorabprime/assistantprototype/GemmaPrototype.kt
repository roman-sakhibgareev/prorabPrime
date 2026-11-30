package ru.prorabprime.assistantprototype

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File

internal class GemmaPrototype(
    private val context: Context,
) {
    private val downloads = context.getSystemService(DownloadManager::class.java)
    private val preferences = context.getSharedPreferences("model-download", Context.MODE_PRIVATE)
    private val model = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), MODEL_FILE)

    fun state(): ModelState {
        val id = preferences.getLong(DOWNLOAD_ID, -1)
        if (id == -1L) return if (model.length() == MODEL_BYTES) ModelState.Ready else ModelState.Missing

        downloads.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            if (!cursor.moveToFirst()) return ModelState.Missing
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            return when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    if (model.length() == MODEL_BYTES) ModelState.Ready else ModelState.Failed
                }

                DownloadManager.STATUS_FAILED -> ModelState.Failed

                else -> {
                    val column = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val bytes = cursor.getLong(column)
                    ModelState.Downloading((bytes.toDouble() / MODEL_BYTES).coerceIn(0.0, 1.0).toFloat())
                }
            }
        }
    }

    fun download() {
        val id = preferences.getLong(DOWNLOAD_ID, -1)
        if (id != -1L) downloads.remove(id)
        model.delete()
        check(model.parentFile?.usableSpace?.let { it > MODEL_BYTES + FREE_SPACE_RESERVE } == true) {
            "Освободите не менее 3 ГБ для загрузки модели."
        }
        val request = DownloadManager.Request(Uri.parse(MODEL_URL))
            .setTitle("ProrabPrime AI · Gemma 4 E2B")
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, MODEL_FILE)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        preferences.edit().putLong(DOWNLOAD_ID, downloads.enqueue(request)).apply()
    }

    fun propose(input: PrototypeInput): String {
        check(state() == ModelState.Ready) { "Сначала загрузите модель." }
        val parts = buildList {
            input.image?.let { add(Content.ImageBytes(it)) }
            input.audio?.let { add(Content.AudioBytes(it)) }
            add(Content.Text(PROMPT + "\nЗапрос: " + input.text))
        }
        val engineConfig = EngineConfig(
            modelPath = model.absolutePath,
            backend = Backend.CPU(),
            visionBackend = Backend.CPU(),
            audioBackend = Backend.CPU(),
            cacheDir = context.cacheDir.absolutePath,
        )
        return Engine(engineConfig).use { engine ->
            engine.initialize()
            engine.createConversation().use { conversation ->
                conversation.sendMessage(Contents.of(parts)).toString()
            }
        }
    }

    private companion object {
        const val DOWNLOAD_ID = "id"
        const val MODEL_FILE = "gemma-4-E2B-it.litertlm"
        const val MODEL_BYTES = 2_588_147_712L
        const val FREE_SPACE_RESERVE = 400_000_000L
        const val MODEL_URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/" +
            "resolve/main/gemma-4-E2B-it.litertlm"
        const val PROMPT = """Ты помощник строительного журнала. Верни только JSON.
Поля: transcript (точная расшифровка речи), object (название объекта), journal_note (только текст заметки),
task_title (только название задачи), due_phrase (слова пользователя без вычисления даты),
receipt_total (итог в рублях как на чеке), purchased_on (дата чека), clarification (уточняющий вопрос).
Читай сумму и дату только из чека. Если данных нет, укажи null. Предлагай только то, что попросил пользователь.
"""
    }
}

internal data class PrototypeInput(
    val text: String,
    val image: ByteArray?,
    val audio: ByteArray?,
)

internal sealed interface ModelState {
    data object Missing : ModelState
    data object Ready : ModelState
    data object Failed : ModelState
    data class Downloading(
        val progress: Float,
    ) : ModelState
}
