package ru.prorabprime.assistantprototype

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.koin.core.context.GlobalContext
import ru.prorabprime.domain.AnalyticsTracker
import ru.prorabprime.domain.model.AnalyticsEvent
import ru.prorabprime.domain.model.AssistantInputKind
import ru.prorabprime.domain.model.LocalImageRef
import ru.prorabprime.domain.model.ObjectStatus
import ru.prorabprime.domain.model.ObjectSummary

@Suppress("TooManyFunctions") // Public methods are screen events; capture, writes, and inference live in services.
internal class PrototypeViewModel(
    private val application: Application,
) : AndroidViewModel(application) {
    private val gemma = GemmaPrototype(application)
    private val actions = PilotActions(GlobalContext.get())
    private val analytics = GlobalContext.get().get<AnalyticsTracker>()
    private var image: ByteArray? = null
    private var imageRef: LocalImageRef? = null
    private var audio: ByteArray? = null
    private var recorder: VoiceCapture? = null
    private val mutableState = MutableStateFlow(PrototypeState(selectedModel = gemma.selectedModel()))
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            actions.accountSettings().collect { settings ->
                val normalized = settings.normalized()
                val scope = historyScope(normalized.baseUrl, normalized.apiToken)
                if (state.value.historyScope != scope) {
                    val history = ChatHistory(application.noBackupFilesDir.resolve("assistant-chat/$scope"))
                    val recent = withContext(Dispatchers.IO) {
                        runCatching { history.read() }.getOrDefault(emptyList())
                    }
                    mutableState.update { it.copy(history = history, historyScope = scope, proposals = recent) }
                }
                val connected = normalized.hasUsableAddress && normalized.apiToken.isNotBlank()
                mutableState.update { it.copy(connected = connected) }
            }
        }
        viewModelScope.launch {
            actions.observeObjects().collect { result ->
                result.getOrNull()?.let { objects -> mutableState.update { it.copy(objects = objects) } }
            }
        }
        viewModelScope.launch {
            while (true) {
                val selected = state.value.selectedModel
                val current = withContext(Dispatchers.IO) { gemma.state(selected) }
                mutableState.update { if (it.selectedModel == selected) it.copy(model = current) else it }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun voicePath(proposal: PrototypeProposal): String? =
        state.value.history?.voiceFile(proposal.id)?.absolutePath?.takeIf { proposal.hasVoice }

    fun download(source: ModelSource) = launchOperation {
        val selected = state.value.selectedModel
        gemma.download(selected, source)
        mutableState.update { it.copy(model = gemma.state(selected)) }
    }

    fun selectModel(selected: GemmaModel) = launchOperation {
        gemma.selectModel(selected)
        val current = gemma.state(selected)
        mutableState.update { it.copy(selectedModel = selected, model = current) }
    }

    fun attachImage(uri: Uri) = launchOperation {
        showStep(AssistantStep.PreparingAttachment)
        val isPdf = application.contentResolver.getType(uri) == "application/pdf"
        val file = if (isPdf) renderAssistantPdf(application, uri) else null
        image = file?.readBytes() ?: readImage(uri)
        imageRef = LocalImageRef((file?.let(Uri::fromFile) ?: uri).toString())
        mutableState.update { it.copy(hasImage = true, attachmentLabel = if (isPdf) "PDF" else "Фото") }
    }

    fun attachVoice(uri: Uri) = launchOperation {
        val bytes = application.contentResolver.openInputStream(uri)?.use { stream ->
            val buffer = ByteArray(MAX_VOICE_BYTES + 1)
            var offset = 0
            while (offset < buffer.size) {
                val count = stream.read(buffer, offset, buffer.size - offset)
                if (count < 0) break
                offset += count
            }
            buffer.copyOf(offset)
        }
        check(
            bytes != null && bytes.size in WAV_HEADER_BYTES..MAX_VOICE_BYTES &&
                bytes.decodeToString(0, WAV_TAG_LENGTH) == "RIFF" &&
                bytes.decodeToString(WAV_FORMAT_OFFSET, WAV_FORMAT_OFFSET + WAV_TAG_LENGTH) == "WAVE",
        ) { "Выберите WAV-файл до одной минуты (16 кГц, моно)." }
        audio = bytes
        mutableState.update { it.copy(hasAudio = true) }
    }

    fun record() {
        if (recorder != null || state.value.busy) return
        val capture = VoiceCapture()
        recorder = capture
        mutableState.update { it.copy(recording = true, error = null) }
        viewModelScope.launch {
            try {
                val recording = withContext(Dispatchers.IO) { capture.record() }
                if (!capture.discarded) {
                    audio = recording
                    mutableState.update { it.copy(hasAudio = true) }
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                if (!capture.discarded) mutableState.update { it.copy(error = "Не удалось записать звук.") }
            } finally {
                recorder = null
                mutableState.update { it.copy(recording = false) }
            }
        }
    }

    fun stopRecording() {
        recorder?.stop()
    }

    fun discardRecording() {
        recorder?.discard()
    }

    fun microphoneDenied() {
        mutableState.update { it.copy(error = "Разрешите доступ к микрофону или введите запрос текстом.") }
    }

    fun clearInputs() {
        image = null
        imageRef = null
        audio = null
        mutableState.update { it.copy(hasImage = false, hasAudio = false, attachmentLabel = null, error = null) }
    }

    fun refreshObjects() = launchOperation { actions.refreshObjects() }

    suspend fun plan(proposal: PrototypeProposal, target: ObjectSummary?): List<PilotWrite> {
        if (!state.value.connected || !proposal.canReview || proposal.outcomes != null) return emptyList()
        val json = parseProposal(proposal.actionJson) ?: return emptyList()
        return actions.plan(json, target, proposal.attachment)
    }

    fun approve(proposal: PrototypeProposal, writes: List<PilotWrite>) {
        if (!state.value.connected || writes.isEmpty()) return
        if (state.value.proposals.none { it.id == proposal.id && it.canReview && it.outcomes == null }) return
        val history = state.value.history ?: return
        launchOperation {
            showStep(AssistantStep.Saving)
            val outcomes = saveApprovedWrites(writes, analytics)
            finishReview(history, proposal.id, outcomes)
        }
    }

    fun reject(proposal: PrototypeProposal) = launchOperation {
        val history = state.value.history
        if (history != null && proposal.canReview && proposal.outcomes == null) {
            finishReview(history, proposal.id, listOf("Действия" to "Отклонены"))
        }
    }

    private fun finishReview(
        history: ChatHistory,
        id: Long,
        outcomes: List<Pair<String, String>>,
    ) {
        if (state.value.history !== history) return
        mutableState.update { current ->
            current.copy(
                proposals = current.proposals.map { if (it.id == id) it.copy(outcomes = outcomes) else it },
            )
        }
        history.save(state.value.proposals)
    }

    fun propose(text: String) = submit(PrototypeInput(text.trim(), image, audio), imageRef, state.value.attachmentLabel)

    fun repeat(proposal: PrototypeProposal) {
        val current = state.value
        if (!current.canRepeat) return
        val voice = voicePath(proposal)?.let { java.io.File(it) }
        if (proposal.hasVoice && voice?.isFile != true) return
        val text = proposal.request.takeUnless { proposal.hasVoice && it == "Голосовое сообщение" }.orEmpty()
        if (proposal.hasAttachment) return
        submit(PrototypeInput(text, null, voice?.readBytes()), null, null)
    }

    private fun submit(
        input: PrototypeInput,
        attachment: LocalImageRef?,
        attachmentLabel: String?,
    ) {
        val sentAt = System.currentTimeMillis()
        val history = state.value.history ?: return
        if (state.value.busy || state.value.recording) return
        val request = listOfNotNull(
            input.text.takeIf { it.isNotBlank() },
            attachmentLabel,
        ).joinToString("\n")
        if (request.isEmpty() && input.audio == null) return
        val kind = when {
            attachmentLabel == "PDF" -> AssistantInputKind.PDF
            input.image != null -> AssistantInputKind.PHOTO
            input.audio != null -> AssistantInputKind.VOICE
            else -> AssistantInputKind.TEXT
        }
        analytics.track(AnalyticsEvent.AssistantMessageSent(kind))
        if (input.image == null && input.audio == null && assignDraftTarget(input.text, history)) return
        mutableState.update { it.copy(pending = request.ifEmpty { "Голосовое сообщение" }) }
        launchOperation { processSubmission(input, attachment, attachmentLabel, request, sentAt, history) }
    }

    private suspend fun processSubmission(
        input: PrototypeInput,
        attachment: LocalImageRef?,
        attachmentLabel: String?,
        request: String,
        sentAt: Long,
        history: ChatHistory,
    ) {
        val before = state.value
        val deletion = if (attachment == null && input.audio == null) {
            contactDeletionReply(input.text, before.proposals.lastOrNull()?.pendingDeletion, before.objects, actions)
        } else {
            null
        }
        val (initialReply, elapsed) = deletion?.let { it.first to 0L } ?: interpret(input)
        val current = state.value
        if (current.history !== history) return
        val voiceDeletion = initialReply.transcript?.takeIf { attachment == null }?.let {
            contactDeletionReply(it, before.proposals.lastOrNull()?.pendingDeletion, current.objects, actions)
        }
        val reply = voiceDeletion?.first?.copy(transcript = initialReply.transcript) ?: initialReply
        val revision = reply.transcript?.takeIf { attachment == null && voiceDeletion == null }?.let(::draftRevision)
        if (revision != null) {
            applyRevision(revision, reply.transcript.orEmpty(), history, input.audio, elapsed)
            clearInputs()
            return
        }
        val id = maxOf(System.currentTimeMillis(), (current.proposals.lastOrNull()?.id ?: 0L) + 1)
        val proposal = if (attachment != null) {
            buildAttachmentProposal(id, request, reply, elapsed, attachment, attachmentLabel == "PDF")
        } else {
            buildProposal(id, request, reply, elapsed, current.objects)
        }
        val sent = proposal.copy(
            hasVoice = input.audio != null,
            sentAt = sentAt,
            pendingDeletion = (voiceDeletion ?: deletion)?.second,
        )
        val recent = (current.proposals + sent).takeLast(CHAT_HISTORY_LIMIT)
        history.save(recent, input.audio)
        clearInputs()
        mutableState.update { if (it.history === history) it.copy(proposals = recent, pending = null) else it }
    }

    private suspend fun interpret(input: PrototypeInput): Pair<ModelReply, Long> {
        val start = SystemClock.elapsedRealtime()
        val reply = try {
            gemma.propose(state.value.selectedModel, input, ::showStep, ::isLocalFollowUp)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            ModelReply(null, "")
        }
        return reply to (SystemClock.elapsedRealtime() - start) / MS_PER_SECOND
    }

    private fun isLocalFollowUp(text: String): Boolean {
        val deletion = state.value.proposals.lastOrNull()?.pendingDeletion
        return pendingContactDeletion(text) != null ||
            deletion?.contactReply(text) != null || draftRevision(text) != null
    }

    private fun showStep(step: AssistantStep, transcript: String? = null) {
        mutableState.update { state ->
            val activity = state.activity ?: AssistantActivity(SystemClock.elapsedRealtime())
            state.copy(activity = activity.advance(step, transcript))
        }
    }

    private fun assignDraftTarget(text: String, history: ChatHistory): Boolean {
        val revision = draftRevision(text) ?: return false
        launchOperation { applyRevision(revision, text, history) }
        return true
    }

    private fun draftRevision(text: String): DraftRevision? {
        val current = state.value
        val attachmentReply = attachmentObjectName(text)
        val pending = pendingDraft(current.proposals, attachmentReply != null) ?: return null
        val change = parseProposal(pending.actionJson)?.let { json ->
            val schedule = if (json.field("task_title") != null && attachmentReply == null) {
                parseTaskRevision(text, java.time.LocalDate.now())
            } else {
                null
            }
            schedule ?: targetChange(text, attachmentReply, current.objects)
        }
        return change?.let { DraftRevision(pending, it) }
    }

    private fun pendingDraft(proposals: List<PrototypeProposal>, receipt: Boolean): PrototypeProposal? = if (receipt) {
        proposals.lastOrNull { it.attachment != null && it.canReview && it.outcomes == null }
    } else {
        proposals.lastOrNull()?.takeIf { it.canReview && it.outcomes == null }
    }

    private fun targetChange(
        text: String,
        attachmentReply: String?,
        objects: List<ObjectSummary>,
    ): DraftChange.Target? {
        val explicit = attachmentReply ?: contactTargetReply(text)
        val target = matchSuggestedObject(explicit ?: text, objects)
        return (target?.displayTitle ?: explicit)?.let(DraftChange::Target)
    }

    private fun applyRevision(
        revision: DraftRevision,
        text: String,
        history: ChatHistory,
        audio: ByteArray? = null,
        elapsed: Long = 0L,
    ) {
        val current = state.value
        if (current.history !== history) return
        val pending = revision.proposal
        val json = parseProposal(pending.actionJson) ?: return
        when (val change = revision.change) {
            is DraftChange.Target -> {
                json.put("object", change.name)
                json.remove("clarification")
            }

            is DraftChange.Schedule -> {
                json.put("due_phrase", change.date.toString())
                json.put("task_time", change.time.toString())
            }
        }
        val followUp = pending.copy(
            id = maxOf(System.currentTimeMillis(), current.proposals.last().id + 1),
            request = text,
            details = if (pending.attachment != null) {
                attachmentDetails(json, json.field("object"))
            } else {
                displayDetails(json)
            },
            raw = json.toString(),
            actionJson = json.toString(),
            seconds = elapsed,
            sentAt = System.currentTimeMillis() - elapsed * MS_PER_SECOND,
            hasVoice = audio != null,
        )
        val previous = current.proposals.map {
            if (it.id == pending.id) it.copy(outcomes = listOf("Предложение" to "Обновлено")) else it
        }
        val recent = (previous + followUp).takeLast(CHAT_HISTORY_LIMIT)
        history.save(recent, audio)
        mutableState.update { if (it.history === history) it.copy(proposals = recent) else it }
    }

    override fun onCleared() {
        stopRecording()
        super.onCleared()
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
                mutableState.update { it.copy(busy = false, pending = null, activity = null) }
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
        const val WAV_TAG_LENGTH = 4
        const val WAV_FORMAT_OFFSET = 8
        const val WAV_HEADER_BYTES = 44
        const val MAX_VOICE_BYTES = 1_920_044
        const val IMAGE_EDGE = 1_280
        const val JPEG_QUALITY = 90
        const val POLL_INTERVAL_MS = 1_000L
        const val MS_PER_SECOND = 1_000L
        const val ERROR_LIMIT = 240
    }
}

private data class DraftRevision(
    val proposal: PrototypeProposal,
    val change: DraftChange,
)

internal data class PrototypeState(
    val selectedModel: GemmaModel = GemmaModel.E4B,
    val model: ModelState = ModelState.Missing,
    val recording: Boolean = false,
    val history: ChatHistory? = null,
    val historyScope: String? = null,
    val hasAudio: Boolean = false,
    val hasImage: Boolean = false,
    val attachmentLabel: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val proposals: List<PrototypeProposal> = emptyList(),
    val pending: String? = null,
    val activity: AssistantActivity? = null,
    val connected: Boolean = false,
    val objects: List<ObjectSummary> = emptyList(),
)

internal data class PrototypeProposal(
    val id: Long,
    val request: String,
    val details: List<Pair<String, String>>,
    val raw: String,
    val actionJson: String,
    val canReview: Boolean,
    val seconds: Long,
    val attachment: LocalImageRef?,
    val outcomes: List<Pair<String, String>>? = null,
    val hasVoice: Boolean = false,
    val sentAt: Long = id,
    val pendingDeletion: PendingContactDeletion? = null,
)

internal fun parseProposal(raw: String): JSONObject? = runCatching {
    val payload = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    if (payload.startsWith("[")) {
        org.json.JSONArray(payload).let { array -> array.optJSONObject(0).takeIf { array.length() == 1 } }
    } else {
        JSONObject(payload)
    }
}.getOrNull()

private fun buildProposal(
    id: Long,
    request: String,
    reply: ModelReply,
    seconds: Long,
    objects: List<ObjectSummary>,
): PrototypeProposal {
    val json = parseProposal(reply.raw) ?: JSONObject()
    if (!reply.localDeletion) {
        json.remove("delete_object")
        json.remove("delete_contact")
    }
    val status = ObjectStatus.entries.find { it.name == json.field("list_status") }
    val needsAddress = json.field("create_title") != null && json.field("create_address") == null
    val canReview = status == null && !needsAddress && hasProposedWrite(json)
    val details = buildList {
        reply.transcript?.takeIf { it.isNotBlank() }?.let { add("Распознано" to it) }
        if (status != null) {
            val matches = objects.filter { it.status == status }
            val result = matches.joinToString("\n") { "• ${it.displayTitle}" }
            add("${status.label()} · ${matches.size}" to result.ifEmpty { "В загруженном списке таких объектов нет." })
        } else {
            addAll(displayDetails(json))
            if (json.optBoolean("delete_object")) add("Удалить объект" to json.field("object").orEmpty())
            if (json.field("contact_name") != null && json.field("object") == null) {
                add("К какому объекту добавить контакт?" to "Напишите название объекта или выберите его при проверке.")
            }
            if (needsAddress) {
                add("Нужен адрес" to "Укажите адрес в новом сообщении вместе с названием объекта.")
            } else if (!canReview && json.field("clarification") == null) {
                add("Запрос не выполнен" to "Уточните запрос или отправьте его текстом.")
            }
        }
    }
    return PrototypeProposal(id, request, details, reply.raw, json.toString(), canReview, seconds, null)
}

private fun hasProposedWrite(json: JSONObject): Boolean {
    val hasTask = json.field("task_title") != null && taskDay(json.field("due_phrase")) != null &&
        json.field("task_time")?.let { taskMinutes(it) != null } != false
    return json.field("create_address") != null || hasTask || objectWriteFields.any { json.field(it) != null }
}

private val objectWriteFields = listOf(
    "delete_object", "delete_contact", "journal_note", "object_status", "material_title", "contact_name",
    "edit_title", "edit_address",
    "edit_client", "edit_phone", "edit_notes", "payment_amount", "extra_title",
)

private fun displayDetails(json: JSONObject): List<Pair<String, String>> =
    displayFields.mapNotNull { (key, label) -> json.field(key)?.let { label to it } }

private val displayFields = mapOf(
    "object" to "Объект",
    "delete_contact" to "Удалить контакт",
    "contact_name" to "Добавить контакт",
    "contact_phone" to "Телефон",
    "edit_client" to "Основной клиент",
    "edit_phone" to "Телефон клиента",
    "create_title" to "Новый объект",
    "create_address" to "Адрес",
    "journal_note" to "В журнал",
    "task_title" to "Задача",
    "due_phrase" to "Дата",
    "task_time" to "Время напоминания",
    "receipt_total" to "Сумма чека",
    "purchased_on" to "Дата чека",
    "clarification" to "Уточнение",
)

private fun historyScope(baseUrl: String, apiToken: String): String = MessageDigest.getInstance("SHA-256")
    .digest("$baseUrl\n$apiToken".encodeToByteArray())
    .joinToString("") { "%02x".format(it) }

internal val PrototypeProposal.hasAttachment: Boolean
    get() = attachment != null || request.lineSequence().last() in listOf("PDF", "Фото")

internal val PrototypeState.canRepeat: Boolean
    get() = model == ModelState.Ready && !busy && !recording && !hasAudio && !hasImage
