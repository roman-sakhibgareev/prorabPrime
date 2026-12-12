package ru.prorabprime.feature.objects.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import ru.prorabprime.designsystem.theme.Sizes
import ru.prorabprime.designsystem.theme.Spacing
import ru.prorabprime.domain.model.ObjectStatus
import ru.prorabprime.feature.objects.resources.Res
import ru.prorabprime.feature.objects.resources.objects_status_change
import ru.prorabprime.feature.objects.resources.objects_status_done
import ru.prorabprime.feature.objects.resources.objects_status_in_progress
import ru.prorabprime.feature.objects.resources.objects_status_paused
import ru.prorabprime.feature.objects.resources.objects_status_planned

private val InProgressBackground = Color(0xFFB6F2C3)
private val InProgressText = Color(0xFF123C24)

internal val ObjectStatus.label: StringResource
    get() = when (this) {
        ObjectStatus.PLANNED -> Res.string.objects_status_planned
        ObjectStatus.IN_PROGRESS -> Res.string.objects_status_in_progress
        ObjectStatus.DONE -> Res.string.objects_status_done
        ObjectStatus.PAUSED -> Res.string.objects_status_paused
    }

/** With [onClick] the chip shows a pencil and can be tapped to change the status. */
@Composable
internal fun StatusChip(
    status: ObjectStatus,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (status) {
        ObjectStatus.PLANNED -> colors.secondaryContainer to colors.onSecondaryContainer
        ObjectStatus.IN_PROGRESS -> InProgressBackground to InProgressText
        ObjectStatus.DONE -> colors.primary to colors.onPrimary
        ObjectStatus.PAUSED -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    val chip: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = if (onClick == null) 10.dp else Spacing.m, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val style = MaterialTheme.typography.run { if (onClick == null) labelMedium else labelLarge }
            Text(stringResource(status.label), style = style)
            if (onClick != null) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = stringResource(Res.string.objects_status_change),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    if (onClick == null) {
        Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small, modifier = modifier) {
            chip()
        }
    } else {
        Surface(
            onClick = onClick,
            color = container,
            contentColor = content,
            shape = MaterialTheme.shapes.large,
            // The same height as the other buttons, since this one is tapped.
            modifier = modifier.height(Sizes.control),
        ) { chip() }
    }
}
