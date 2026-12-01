package ru.prorabprime.assistantprototype

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ru.prorabprime.designsystem.theme.Spacing

internal enum class AssistantStep(
    val active: String,
    val completed: String? = null,
) {
    PreparingAttachment("Подготавливаю вложение…", "Вложение подготовлено"),
    StartingModel("Подготавливаю Gemma…", "Gemma готова"),
    Transcribing("Распознаю речь…", "Речь обработана"),
    Interpreting("Разбираю запрос…"),
    ReadingAttachment("Распознаю вложение…"),
    Searching("Ищу объекты…", "Поиск запущен"),
    Generating("Формирую ответ…", "Ответ получен"),
    Saving("Сохраняю выбранные действия…", "Действия обработаны"),
}

internal data class AssistantActivity(
    val startedAt: Long,
    val current: AssistantStep? = null,
    val completed: List<AssistantStep> = emptyList(),
    val transcript: String? = null,
) {
    fun advance(step: AssistantStep, transcript: String?) = copy(
        current = step,
        completed = completed + listOfNotNull(current?.takeUnless { it == step }),
        transcript = transcript?.takeIf { it.isNotBlank() } ?: this.transcript,
    )
}

@Composable
internal fun AssistantActivityCard(activity: AssistantActivity) {
    val step = activity.current ?: return
    val elapsed by produceState(0L, activity.startedAt) {
        while (true) {
            value = (SystemClock.elapsedRealtime() - activity.startedAt) / TICK_MS
            delay(TICK_MS)
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text("AI-помощник · на устройстве", style = MaterialTheme.typography.labelMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    step.active,
                    Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleSmall,
                )
                Text("$elapsed с", style = MaterialTheme.typography.labelMedium)
            }
            activity.completed.mapNotNull { it.completed }.forEach {
                Text("✓ $it", style = MaterialTheme.typography.bodySmall)
            }
            activity.transcript?.let {
                Text("Распознано", style = MaterialTheme.typography.labelMedium)
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private const val TICK_MS = 1_000L
