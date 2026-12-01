package ru.prorabprime.assistantprototype

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import ru.prorabprime.designsystem.components.TopAppBar
import ru.prorabprime.designsystem.theme.Spacing

@Composable
internal fun PrototypeScreen(
    model: PrototypeViewModel,
    onRecord: () -> Unit,
    onAttach: () -> Unit,
    onBack: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var reviewing by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        topBar = { ChatTopBar(onBack, state, model::selectModel) },
        bottomBar = { Composer(state, onRecord, onAttach, model) },
    ) { padding ->
        ChatTimeline(
            state,
            model::download,
            model::voicePath,
            { reviewing = it },
            model::repeat,
            Modifier.padding(padding),
        )
    }
    state.proposals.find { it.id == reviewing && it.outcomes == null }?.let { proposal ->
        PilotApproval(
            suggestedObject = proposal.details.firstOrNull { it.first == "Объект" }?.second,
            exactObjectMatch = proposal.details.any { it.first in deletionLabels },
            objects = state.objects,
            busy = state.busy,
            plan = { model.plan(proposal, it) },
            refresh = model::refreshObjects,
            dismiss = { reviewing = null },
            reject = {
                model.reject(proposal)
                reviewing = null
            },
            approve = { writes ->
                model.approve(proposal, writes)
                reviewing = null
            },
        )
    }
}

private val deletionLabels = setOf("Удалить объект", "Удалить контакт")

@Composable
private fun ChatTopBar(
    onBack: () -> Unit,
    state: PrototypeState,
    selectModel: (GemmaModel) -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    TopAppBar(
        title = { Text("AI-помощник") },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
            }
        },
        actions = {
            Box {
                TextButton(enabled = !state.busy && !state.recording, onClick = { choosing = true }) {
                    Text(state.selectedModel.name, color = MaterialTheme.colorScheme.onPrimary)
                }
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    GemmaModel.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text("${option.label} · ${option.sizeLabel}") },
                            enabled = option != state.selectedModel && !state.busy && !state.recording,
                            onClick = {
                                selectModel(option)
                                choosing = false
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun ChatTimeline(
    state: PrototypeState,
    download: (ModelSource) -> Unit,
    voicePath: (PrototypeProposal) -> String?,
    onReview: (Long) -> Unit,
    onRepeat: (PrototypeProposal) -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeline = rememberLazyListState()
    val playback = remember { VoicePlayback() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { playback.release() }
    DisposableEffect(playback) { onDispose { playback.release() } }
    LaunchedEffect(state.proposals.lastOrNull()?.id, state.pending, state.activity?.startedAt, state.selectedModel) {
        timeline.scrollToItem(0)
    }
    LazyColumn(
        state = timeline,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
        reverseLayout = true,
    ) {
        if (state.model != ModelState.Ready) {
            item { ChatIntro(state.selectedModel, state.model, state.connected, state.busy, download) }
        }
        state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
        if (state.pending != null || state.activity != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    state.pending?.let { UserMessage(it) }
                    state.activity?.let { AssistantActivityCard(it) }
                }
            }
        }
        val messages = state.proposals.asReversed()
        itemsIndexed(messages, key = { _, proposal -> proposal.id }) { index, proposal ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                ChatDateBoundary(proposal.sentAt, messages.getOrNull(index + 1)?.id)
                val voice = voicePath(proposal)
                UserMessage(
                    proposal.request,
                    voice,
                    playback,
                    timestamp = proposal.sentAt,
                    repeat = repeatAction(state, proposal, voice, onRepeat),
                )
                ChatDateBoundary(proposal.id, proposal.sentAt)
                ProposalPanel(proposal, state.connected && !state.busy) { onReview(proposal.id) }
            }
        }
        if (state.model == ModelState.Ready) {
            item { ChatIntro(state.selectedModel, state.model, state.connected, state.busy, download) }
        }
    }
}

@Composable
private fun ChatIntro(
    selected: GemmaModel,
    model: ModelState,
    connected: Boolean,
    busy: Boolean,
    onDownload: (ModelSource) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            when (model) {
                ModelState.Ready -> {
                    Text("Что сделать?", style = MaterialTheme.typography.titleMedium)
                    Text("Напишите или запишите запрос. Например: «Поставь на завтра задачу проверить доставку».")
                    if (!connected) Text("Для сохранения действий подключите аккаунт в настройках Прораб Прайм.")
                    Text("${selected.label} · обработка на устройстве")
                }

                is ModelState.Downloading -> {
                    Text("Загрузка модели · ${selected.sizeLabel}")
                    LinearProgressIndicator(
                        progress = { model.progress },
                        modifier = Modifier.fillMaxWidth(),
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }

                ModelState.Missing, ModelState.Failed -> {
                    if (model == ModelState.Failed) Text("Загрузка не завершена.")
                    Text("${selected.label} · ${selected.sizeLabel}")
                    Button(enabled = !busy, onClick = { onDownload(ModelSource.SERVER) }) {
                        Text("Загрузить с сервера")
                    }
                    OutlinedButton(enabled = !busy, onClick = { onDownload(ModelSource.HUGGING_FACE) }) {
                        Text("Загрузить с Hugging Face")
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(
    state: PrototypeState,
    onRecord: () -> Unit,
    onAttach: () -> Unit,
    model: PrototypeViewModel,
) {
    var request by rememberSaveable { mutableStateOf("") }
    val ready = state.model == ModelState.Ready
    val available = ready && state.history != null && !state.busy && !state.recording
    val hasDraft = request.isNotBlank() || state.hasAudio || state.hasImage
    val keyboard = LocalSoftwareKeyboardController.current
    val voiceFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.attachVoice(uri)
    }
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = Spacing.xs) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                .padding(start = Spacing.m, end = Spacing.m, top = Spacing.s),
        ) {
            if (state.hasAudio || state.hasImage) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val attachments = listOfNotNull("Голос".takeIf { state.hasAudio }, state.attachmentLabel)
                    Text(attachments.joinToString(" · "), style = MaterialTheme.typography.labelLarge)
                    TextButton(enabled = available, onClick = model::clearInputs) { Text("Убрать") }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.recording) {
                    RecordingStatus(Modifier.weight(1f), model::discardRecording)
                } else {
                    OutlinedTextField(
                        value = request,
                        onValueChange = { request = it },
                        placeholder = { Text("Сообщение") },
                        enabled = available,
                        modifier = Modifier.weight(1f),
                    )
                }
                ComposerAction(
                    recording = state.recording,
                    hasDraft = hasDraft,
                    available = available,
                    onStop = model::stopRecording,
                    onRecord = {
                        keyboard?.hide()
                        onRecord()
                    },
                    onSend = {
                        model.propose(request)
                        request = ""
                        keyboard?.hide()
                    },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                TextButton(enabled = available, onClick = { voiceFile.launch("audio/*") }) { Text("WAV") }
                TextButton(enabled = available, onClick = onAttach) { Text("Фото или PDF") }
            }
        }
    }
}

@Composable
private fun ComposerAction(
    recording: Boolean,
    hasDraft: Boolean,
    available: Boolean,
    onStop: () -> Unit,
    onRecord: () -> Unit,
    onSend: () -> Unit,
) {
    when {
        recording -> FilledIconButton(onClick = onStop) { VoiceGlyph(stop = true) }

        hasDraft -> FilledIconButton(enabled = available, onClick = onSend) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить")
        }

        else -> FilledIconButton(enabled = available, onClick = onRecord) { VoiceGlyph() }
    }
}

@Composable
private fun RecordingStatus(modifier: Modifier, cancel: () -> Unit) {
    var elapsed by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(RECORDING_TICK_MS.toLong())
            elapsed += RECORDING_TICK_MS
        }
    }
    Row(modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Text("●  ${voiceTime(elapsed)}", color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = cancel) { Text("Отмена") }
    }
}

@Composable
private fun UserMessage(
    message: String,
    voicePath: String? = null,
    playback: VoicePlayback? = null,
    timestamp: Long? = null,
    repeat: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            modifier = Modifier.fillMaxWidth(USER_MESSAGE_WIDTH),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (voicePath != null && playback != null) VoiceMessage(voicePath, playback)
                timestamp?.let { ChatMessageFooter(it, "Повторить запрос", repeat) }
            }
        }
    }
}

@Composable
private fun ProposalPanel(
    proposal: PrototypeProposal,
    canReview: Boolean,
    onReview: () -> Unit,
) {
    var showRaw by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(ASSISTANT_MESSAGE_WIDTH),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            val duration = if (proposal.seconds == 0L) "< 1 с" else "${proposal.seconds} с"
            Text("AI-помощник · $duration", style = MaterialTheme.typography.titleSmall)
            proposal.details.forEach { (label, value) ->
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(value)
            }
            proposal.outcomes?.forEach { (title, result) -> Text("$title · $result") }
            if (proposal.outcomes == null && proposal.canReview && canReview) {
                Button(onClick = onReview) {
                    Text(if (proposal.attachment != null) "Выбрать объект и проверить" else "Проверить действия")
                }
            }
            ChatMessageFooter(proposal.id, if (showRaw) "Скрыть детали" else "Технические детали") {
                showRaw = !showRaw
            }
            if (showRaw || proposal.details.isEmpty()) SelectionContainer { Text(proposal.raw) }
        }
    }
}

private const val RECORDING_TICK_MS = 1_000
private const val ASSISTANT_MESSAGE_WIDTH = 0.94f
private const val USER_MESSAGE_WIDTH = 0.84f

private fun repeatAction(
    state: PrototypeState,
    proposal: PrototypeProposal,
    voice: String?,
    onRepeat: (PrototypeProposal) -> Unit,
): (() -> Unit)? {
    val voiceAvailable = !proposal.hasVoice || voice != null
    if (!state.canRepeat || proposal.hasAttachment || !voiceAvailable) return null
    return { onRepeat(proposal) }
}
