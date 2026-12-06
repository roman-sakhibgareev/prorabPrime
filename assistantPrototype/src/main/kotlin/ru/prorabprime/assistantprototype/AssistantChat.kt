package ru.prorabprime.assistantprototype

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun AssistantChat(onBack: () -> Unit, onOpenObject: (String) -> Unit) {
    val model: NanoAssistantViewModel = viewModel()
    val state by model.ui.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onBack) { Text("Назад") }
            Text("Gemini Nano 4", style = MaterialTheme.typography.titleLarge)
        }
        NanoDiagnostics(state.diagnostics)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                if (state.prompt.isNotEmpty()) Text(state.prompt)
                if (state.busy) Text("Обрабатываем запрос…")
                if (state.answer.isNotEmpty()) Text(state.answer)
                if (state.message.isNotEmpty()) Text(state.message)
            }
            items(state.responses.size) { index ->
                val result = state.responses[index]
                key(result) {
                    ToolResultContent(
                        result = result,
                        locked = state.saving || state.busy,
                        onOpenObject = onOpenObject,
                        onSelectObject = { model.send("Выбран объект с ID ${it.id}. Запрос: ${state.prompt}") },
                        onCancel = { model.discard(result) },
                        onConfirm = { row, phone -> model.confirm(result, row, phone) },
                    )
                }
            }
            if (state.trace.isNotEmpty()) item { Text(state.trace.joinToString("\n")) }
        }
        RequestInput(state.diagnostics.ready && !state.busy && !state.saving, model::send)
    }
}

@Composable
private fun NanoDiagnostics(status: NanoStatus) {
    Text(status.availability)
    Text("Версия модели: ${status.version ?: "не определена"}")
    val calling = when (status.functionCalling) {
        true -> "поддерживается"
        false -> "не поддерживается"
        null -> "не проверен"
    }
    Text("Вызов функций: $calling")
}

@Composable
private fun RequestInput(enabled: Boolean, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Запрос") }, enabled = enabled)
    Button(
        enabled = enabled && text.isNotBlank(),
        onClick = {
            onSend(text.trim())
            text = ""
        },
    ) { Text("Отправить") }
}

@Composable
internal fun ToolResultContent(
    result: ToolResult,
    locked: Boolean,
    onOpenObject: (String) -> Unit,
    onSelectObject: (AssistantRow) -> Unit,
    onCancel: () -> Unit,
    onConfirm: (AssistantRow, String) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val data = result.data
    if (data.message.isNotBlank()) Text(data.message)
    when (result.name) {
        SEARCH_OBJECTS -> data.rows.forEach { row ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(row.title, style = MaterialTheme.typography.titleMedium)
                    Text(row.detail)
                    TextButton(onClick = { onOpenObject(row.id) }) { Text("Открыть объект") }
                    if (data.rows.size > 1) {
                        TextButton(onClick = { onSelectObject(row) }, enabled = !locked) { Text("Выбрать объект") }
                    }
                }
            }
        }

        LIST_CONTACTS -> data.rows.forEachIndexed { index, row -> Text("${index + 1}. ${row.title} · ${row.detail}") }

        DRAFT_PHONE -> if (data.rows.isNotEmpty()) PhoneForm(data, locked, onCancel, onConfirm)
    }
    Text("${result.name} · ${result.elapsedMs} мс", style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun PhoneForm(
    data: AssistantResult,
    locked: Boolean,
    onCancel: () -> Unit,
    onConfirm: (AssistantRow, String) -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf(data.rows.singleOrNull()?.id) }
    var number by rememberSaveable { mutableStateOf(data.newPhone) }
    val selected = data.rows.firstOrNull { it.id == selectedId }
    if (selected == null) {
        data.rows.forEach { row ->
            TextButton(onClick = { selectedId = row.id }, enabled = !locked) { Text("${row.title} · ${row.detail}") }
        }
    } else {
        Text("${selected.title} · текущий номер ${selected.detail.ifEmpty { "не указан" }}")
        OutlinedTextField(
            number,
            { number = it },
            label = { Text("Новый номер") },
            enabled = !locked,
            singleLine = true,
        )
        Button(
            enabled = !locked && number.isNotBlank(),
            onClick = { onConfirm(selected, number) },
        ) { Text("Подтвердить") }
    }
    TextButton(onClick = onCancel, enabled = !locked) { Text("Отмена") }
}
