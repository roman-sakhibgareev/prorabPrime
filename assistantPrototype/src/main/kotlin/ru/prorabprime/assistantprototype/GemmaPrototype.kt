package ru.prorabprime.assistantprototype

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import java.time.LocalDate

internal class GemmaPrototype(
    private val context: Context,
) {
    private val downloads = context.getSystemService(DownloadManager::class.java)
    private val preferences = context.getSharedPreferences("model-download", Context.MODE_PRIVATE)
    fun selectedModel(): GemmaModel =
        GemmaModel.entries.firstOrNull { it.name == preferences.getString("selected", null) } ?: GemmaModel.E4B

    fun selectModel(model: GemmaModel) {
        preferences.edit().putString("selected", model.name).apply()
    }

    private fun modelFile(model: GemmaModel) =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), model.fileName)

    private fun downloadKey(model: GemmaModel) = if (model == GemmaModel.E2B) "id" else "id-e4b"

    fun state(selected: GemmaModel): ModelState {
        val model = modelFile(selected)
        if (model.length() == selected.bytes) return ModelState.Ready
        val id = preferences.getLong(downloadKey(selected), -1)
        if (id == -1L) return ModelState.Missing

        downloads.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            if (!cursor.moveToFirst()) return ModelState.Missing
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            return when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    if (model.length() == selected.bytes) ModelState.Ready else ModelState.Failed
                }

                DownloadManager.STATUS_FAILED -> ModelState.Failed

                else -> {
                    val column = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val bytes = cursor.getLong(column)
                    ModelState.Downloading((bytes.toDouble() / selected.bytes).coerceIn(0.0, 1.0).toFloat())
                }
            }
        }
    }

    fun download(selected: GemmaModel, source: ModelSource) {
        val current = state(selected)
        if (current == ModelState.Ready || current is ModelState.Downloading) return
        val model = modelFile(selected)
        val baseUrl = BuildConfig.MODEL_SERVER_URL.trimEnd('/')
        val url = when (source) {
            ModelSource.SERVER -> "$baseUrl/models/${selected.fileName}"
            ModelSource.HUGGING_FACE -> selected.huggingFaceUrl
        }
        check(url.startsWith("https://")) { "Адрес сервера модели не настроен." }
        val id = preferences.getLong(downloadKey(selected), -1)
        if (id != -1L) downloads.remove(id)
        model.delete()
        check(model.parentFile?.usableSpace?.let { it > selected.bytes + FREE_SPACE_RESERVE } == true) {
            "Освободите место для загрузки модели (${selected.sizeLabel})."
        }
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("ProrabPrime AI · ${selected.label}")
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, selected.fileName)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        preferences.edit().putLong(downloadKey(selected), downloads.enqueue(request)).apply()
    }

    suspend fun propose(
        selected: GemmaModel,
        input: PrototypeInput,
        onStep: (AssistantStep, String?) -> Unit,
        isDraftReply: (String) -> Boolean,
    ): ModelReply {
        check(state(selected) == ModelState.Ready) { "Сначала загрузите модель." }
        if (input.audio == null && input.image == null) {
            localResponse(input.text, null, onStep)?.let { return it }
        }
        onStep(AssistantStep.StartingModel, null)
        val engineConfig = EngineConfig(
            modelPath = modelFile(selected).absolutePath,
            backend = Backend.CPU(),
            visionBackend = Backend.CPU(),
            audioBackend = Backend.CPU(),
            cacheDir = context.cacheDir.absolutePath,
        )
        return Engine(engineConfig).use { engine ->
            engine.initialize()
            val transcript = input.audio?.let {
                onStep(AssistantStep.Transcribing, null)
                transcribe(engine, it)
            }
            if (input.image == null && transcript?.let(isDraftReply) == true) {
                return@use ModelReply(transcript, "")
            }
            val request = listOfNotNull(input.text.takeIf { it.isNotBlank() }, transcript).joinToString("\n")
            onStep(if (input.image == null) AssistantStep.Interpreting else AssistantStep.ReadingAttachment, transcript)
            if (input.image == null) {
                localResponse(request, transcript, onStep)?.let { return@use it }
            }
            val parts = buildList {
                val image = input.image
                if (image != null) {
                    add(Content.ImageBytes(image))
                    add(Content.Text(ATTACHMENT_PROMPT))
                } else {
                    add(Content.Text(PROMPT + "\nСегодня: " + LocalDate.now() + "\nЗапрос: " + request))
                }
            }
            val raw = engine.createConversation().use { conversation ->
                conversation.generate(Contents.of(parts)) {
                    onStep(AssistantStep.Generating, transcript)
                }
            }
            ModelReply(transcript, raw)
        }
    }

    private fun transcribe(engine: Engine, audio: ByteArray): String = engine.createConversation().use { conversation ->
        conversation.sendMessage(
            Contents.of(listOf(Content.AudioBytes(audio), Content.Text(TRANSCRIBE))),
        ).toString().trim()
    }

    private companion object {
        const val FREE_SPACE_RESERVE = 400_000_000L
        const val TRANSCRIBE = "Распознай речь дословно на русском. Верни только расшифровку без кавычек и пояснений."
        const val ATTACHMENT_PROMPT = """Определи тип изображения: чек, квитанция, подтверждение оплаты или обычное фото.
Верни только один плоский JSON. Пример для чека или подтверждения оплаты:
{"kind":"receipt","receipt_total":"233.00","purchased_on":"2026-11-29","merchant":"Газпромбанк"}.
Для обычного фото: {"kind":"photo"}.
Итоговая сумма — строка в рублях с точкой. Дата — yyyy-MM-dd. Пропускай нечитаемые поля.
Извлекай только то, что видно на изображении. Не предлагай других действий.
"""
        const val PROMPT = """Ты помощник строительного журнала. Верни только JSON.
Верни один объект JSON. Не выводи отсутствующие поля.
Поля: object (название объекта), journal_note (только текст заметки),
task_title (только название задачи), due_phrase (слова пользователя без вычисления даты),
receipt_total (итог в рублях как на чеке), purchased_on (дата чека), clarification (уточняющий вопрос).
Дополнительные поля: create_address и create_title (только для создания объекта), object_status
(PLANNED, IN_PROGRESS, DONE или PAUSED), material_title, contact_name, contact_phone,
attach_photo (true, только если попросили прикрепить обычное фото).
Для обычного контакта используй только contact_name и contact_phone, без роли.
Для основного клиента объекта используй только edit_client и edit_phone.
Для одного контакта не предлагай других действий. Если объект не назван, не выдумывай название.
Для правки существующего объекта: edit_title, edit_address, edit_client, edit_phone, edit_notes.
Заполняй только явно изменяемые поля. edit_notes заменяет заметки объекта, journal_note добавляет запись в журнал.
Для нового платежа: payment_amount (рубли), payment_side (CLIENT или CREW), payment_day (день),
payment_method (CASH, TRANSFER, CARD или OTHER). Для допработы: extra_title, extra_amount (рубли).
Для просмотра списка объектов по статусу используй только list_status (PLANNED, IN_PROGRESS, DONE или PAUSED).
«Найди все объекты в работе» → {"list_status":"IN_PROGRESS"}.
«Создай объект с названием Дом» → {"create_title":"Дом"}. Не выдумывай адрес.
Для задачи верни due_phrase: сегодня, завтра, послезавтра или дату yyyy-MM-dd.
Если год не назван, выбери ближайшую соответствующую дату начиная с сегодня.
Если указано время, верни task_time в формате HH:mm (два часа дня → 14:00).
Если просят запись в журнал и задачу, заполни journal_note и task_title одновременно.
Читай сумму и дату только из чека: сумма числом в рублях, дата yyyy-MM-dd.
Предлагай только запрошенные действия. Если запрос непонятен, заполни clarification.
"""
    }
}

private fun localResponse(
    request: String,
    transcript: String?,
    onStep: (AssistantStep, String?) -> Unit,
): ModelReply? = parseDeletion(request)?.let { ModelReply(transcript, it.toJson().toString(), localDeletion = true) }
    ?: statusSearch(request)?.let {
        onStep(AssistantStep.Searching, transcript)
        ModelReply(transcript, statusSearchJson(it))
    }
    ?: (contactRequest(request)?.toJson() ?: journalAndCalendarRequest(request, LocalDate.now())?.toJson())
        ?.let { ModelReply(transcript, it.toString()) }

private suspend fun Conversation.generate(contents: Contents, onFirstOutput: () -> Unit): String {
    val result = StringBuilder()
    sendMessageAsync(contents).collect { message ->
        val chunk = message.toString()
        if (result.isEmpty() && chunk.isNotEmpty()) onFirstOutput()
        result.append(chunk)
    }
    return result.toString()
}

private fun statusSearchJson(status: ru.prorabprime.domain.model.ObjectStatus) =
    org.json.JSONObject().put("list_status", status.name).toString()

internal data class ModelReply(
    val transcript: String?,
    val raw: String,
    val localDeletion: Boolean = false,
)

internal data class PrototypeInput(
    val text: String,
    val image: ByteArray?,
    val audio: ByteArray?,
)

private const val E4B_BYTES = 3_659_530_240L
private const val E2B_BYTES = 2_588_147_712L

internal enum class GemmaModel(
    val label: String,
    val fileName: String,
    val bytes: Long,
    val sizeLabel: String,
    val huggingFaceUrl: String,
) {
    E4B(
        "Gemma 4 E4B",
        "gemma-4-E4B-it.litertlm",
        E4B_BYTES,
        "3,66 ГБ",
        "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/" +
            "28299f30ee4d43294517a4ac93abd6163412f07f/gemma-4-E4B-it.litertlm",
    ),
    E2B(
        "Gemma 4 E2B",
        "gemma-4-E2B-it.litertlm",
        E2B_BYTES,
        "2,59 ГБ",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
    ),
}

internal enum class ModelSource {
    SERVER,
    HUGGING_FACE,
}

internal sealed interface ModelState {
    data object Missing : ModelState
    data object Ready : ModelState
    data object Failed : ModelState
    data class Downloading(
        val progress: Float,
    ) : ModelState
}
