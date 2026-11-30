package ru.prorabprime.assistantprototype

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
internal fun PrototypeScreen(
    model: PrototypeViewModel,
    onRecord: () -> Unit,
    onAttach: () -> Unit,
) {
    val state by model.state.collectAsState()
    val ready = state.model == ModelState.Ready
    val available = ready && !state.busy && !state.recording
    var request by rememberSaveable { mutableStateOf("") }
    MaterialTheme(colorScheme = lightColorScheme(primary = BrandGreen)) {
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text("ProrabPrime AI Test", style = MaterialTheme.typography.headlineMedium)
                    Text("Gemma 4 E2B · Предложения для проверки")
                }
                item { ModelPanel(state.model, state.busy, model::download) }
                if (ready) {
                    item {
                        OutlinedTextField(
                            value = request,
                            onValueChange = { request = it },
                            label = { Text("Запрос") },
                            enabled = available,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !state.busy,
                                onClick = if (state.recording) model::stopRecording else onRecord,
                            ) { Text(if (state.recording) "Стоп" else "Записать голос") }
                            OutlinedButton(enabled = available, onClick = onAttach) { Text("Фото чека") }
                        }
                        val attachments = listOfNotNull(
                            "Голос".takeIf { state.hasAudio },
                            "Чек".takeIf { state.hasImage },
                        )
                        if (attachments.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(attachments.joinToString(" · "), Modifier.padding(top = 12.dp))
                                TextButton(enabled = available, onClick = model::clearInputs) { Text("Очистить") }
                            }
                        }
                        Button(
                            enabled = available && (request.isNotBlank() || attachments.isNotEmpty()),
                            onClick = { model.propose(request) },
                        ) { Text("Проверить запрос") }
                    }
                }
                if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.error?.let { message ->
                    item { Text(message, color = MaterialTheme.colorScheme.error) }
                }
                items(state.proposals.asReversed()) { proposal -> ProposalPanel(proposal) }
            }
        }
    }
}

@Composable
private fun ModelPanel(
    state: ModelState,
    busy: Boolean,
    onDownload: () -> Unit,
) {
    when (state) {
        ModelState.Ready -> Text("Модель готова. Запросы обрабатываются на этом устройстве.")

        is ModelState.Downloading -> {
            Text("Загрузка модели · 2,59 ГБ")
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
        }

        ModelState.Missing, ModelState.Failed -> {
            if (state == ModelState.Failed) Text("Загрузка не завершена.")
            Button(enabled = !busy, onClick = onDownload) { Text("Загрузить модель · 2,59 ГБ") }
        }
    }
}

@Composable
private fun ProposalPanel(proposal: PrototypeProposal) {
    var showRaw by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Предложение · ${proposal.seconds} с", style = MaterialTheme.typography.titleMedium)
            if (proposal.typed.isNotBlank()) Text(proposal.typed)
            proposal.details.forEach { (label, value) ->
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(value)
            }
            Text("Записи в ProrabPrime не изменены.")
            TextButton(onClick = { showRaw = !showRaw }) { Text(if (showRaw) "Скрыть ответ" else "Ответ модели") }
            if (showRaw || proposal.details.isEmpty()) SelectionContainer { Text(proposal.raw) }
        }
    }
}

private val BrandGreen = Color(0xFF087638)
