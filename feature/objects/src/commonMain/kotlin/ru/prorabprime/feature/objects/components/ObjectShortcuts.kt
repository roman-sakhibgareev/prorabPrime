package ru.prorabprime.feature.objects.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import ru.prorabprime.designsystem.theme.Spacing

@Composable
internal fun ObjectShortcuts(
    items: List<Triple<ImageVector, StringResource, () -> Unit>>,
    modifier: Modifier = Modifier,
    grouped: Boolean = false,
) {
    val shape = MaterialTheme.shapes.medium
    val background = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        modifier = modifier.fillMaxWidth().then(
            if (grouped) Modifier.clip(shape).background(background) else Modifier,
        ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        items.forEachIndexed { index, (icon, label, onClick) ->
            if (grouped && index > 0) {
                VerticalDivider(Modifier.height(32.dp).align(Alignment.CenterVertically))
            }
            Column(
                modifier = Modifier.weight(1f)
                    .clip(shape)
                    .background(background)
                    .clickable(onClick = onClick)
                    .heightIn(min = 60.dp)
                    .padding(vertical = Spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically),
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
