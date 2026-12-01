package ru.prorabprime.assistantprototype

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ru.prorabprime.domain.model.ObjectSummary

@Composable
internal fun PilotApproval(
    suggestedObject: String?,
    exactObjectMatch: Boolean,
    objects: List<ObjectSummary>,
    busy: Boolean,
    plan: suspend (ObjectSummary?) -> List<PilotWrite>,
    refresh: () -> Unit,
    dismiss: () -> Unit,
    reject: () -> Unit,
    approve: (List<PilotWrite>) -> Unit,
) {
    var target by remember(suggestedObject, objects) {
        mutableStateOf(suggestedObject?.let { initialReviewTarget(it, objects, exactObjectMatch) })
    }
    val writes = key(target) {
        val result by produceState(emptyList<PilotWrite>()) { value = plan(target) }
        result
    }
    var unchecked by remember(target) { mutableStateOf(emptySet<String>()) }
    val selected = writes.filter { it.title !in unchecked }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Проверка действий") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Отметьте, что сохранить в вашем аккаунте.")
                TextButton(enabled = !busy, onClick = reject) { Text("Отклонить предложение") }
                suggestedObject?.let { Text("Распознанный объект: $it") }
                ObjectPicker(target, objects, busy, refresh) { target = it }
                if (writes.isEmpty()) Text("Нет действий с заполненными данными. Выберите объект или уточните запрос.")
                writes.forEach { write ->
                    val checked = write.title !in unchecked
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) {
                                unchecked = if (it) unchecked - write.title else unchecked + write.title
                            }.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Column {
                                Text(write.title, style = MaterialTheme.typography.titleSmall)
                                Text(write.details, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = !busy && selected.isNotEmpty(), onClick = { approve(selected) }) {
                Text("Сохранить · ${selected.size}")
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Закрыть") } },
    )
}

private fun initialReviewTarget(
    name: String,
    objects: List<ObjectSummary>,
    exact: Boolean,
): ObjectSummary? = if (exact) {
    objects.singleOrNull { it.displayTitle.equals(name, ignoreCase = true) }
} else {
    matchSuggestedObject(name, objects)
}

@Composable
private fun ObjectPicker(
    target: ObjectSummary?,
    objects: List<ObjectSummary>,
    busy: Boolean,
    refresh: () -> Unit,
    select: (ObjectSummary?) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    Button(onClick = { picking = !picking }) {
        Text(target?.displayTitle ?: "Выбрать объект")
    }
    if (picking) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Название или адрес") },
            singleLine = true,
        )
        if (objects.isEmpty()) TextButton(enabled = !busy, onClick = refresh) { Text("Обновить список") }
        objects.filter { it.displayTitle.contains(search, true) || it.address.contains(search, true) }
            .take(MAX_OBJECT_CHOICES).forEach { candidate ->
                TextButton(onClick = {
                    select(candidate)
                    picking = false
                }) {
                    Text("${candidate.displayTitle}\n${candidate.address}")
                }
            }
        TextButton(onClick = {
            select(null)
            picking = false
        }) { Text("Без объекта") }
    }
}

private const val MAX_OBJECT_CHOICES = 12

internal fun matchSuggestedObject(suggestion: String, objects: List<ObjectSummary>): ObjectSummary? {
    val name = objectNameKey(suggestion)
    if (name.isEmpty()) return null
    val candidates = objects.map { it to objectNameKey(it.displayTitle) }
    val exact = candidates.filter { (_, candidate) -> candidate == name }
    if (exact.isNotEmpty()) return exact.singleOrNull()?.first
    return candidates.singleOrNull { (_, candidate) ->
        candidate.length == name.length && candidate.indices.count { candidate[it] != name[it] } == 1
    }?.first
}
