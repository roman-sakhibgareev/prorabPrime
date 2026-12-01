package ru.prorabprime.assistantprototype

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun ChatMessageFooter(
    timestamp: Long,
    action: String,
    onClick: (() -> Unit)?,
) {
    val time = remember(timestamp) {
        CLOCK_FORMAT.format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(end = 8.dp)) {
            if (onClick != null) {
                Text(
                    action,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Text(time, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun ChatDateBoundary(timestamp: Long, preceding: Long?) {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val previousDay = preceding?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    if (day == previousDay) return
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(day),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
