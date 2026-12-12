package ru.prorabprime.feature.objects.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import org.jetbrains.compose.resources.stringResource
import ru.prorabprime.designsystem.theme.Spacing
import ru.prorabprime.domain.model.ObjectStatus
import ru.prorabprime.feature.objects.components.label
import ru.prorabprime.feature.objects.resources.Res
import ru.prorabprime.feature.objects.resources.objectdetails_pick_photos
import ru.prorabprime.feature.objects.resources.objectdetails_status_title
import ru.prorabprime.feature.objects.resources.objectdetails_take_photo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatusSheet(
    current: ObjectStatus?,
    onPick: (ObjectStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow) {
        Text(
            stringResource(Res.string.objectdetails_status_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
        )
        Column(
            modifier = Modifier.padding(horizontal = Spacing.m).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            ObjectStatus.entries.forEach { status ->
                val selected = status == current
                ListItem(
                    headlineContent = { Text(stringResource(status.label)) },
                    trailingContent = if (selected) {
                        { Icon(Icons.Default.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                        headlineColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
                        trailingIconColor = colors.onPrimaryContainer,
                    ),
                    modifier = Modifier.clip(MaterialTheme.shapes.medium).selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onPick(status) },
                    ),
                )
            }
        }
        Spacer(Modifier.height(Spacing.l))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoSourceSheet(
    onTakePhoto: () -> Unit,
    onPickPhotos: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val rowColors = ListItemDefaults.colors(containerColor = colors.surfaceContainerHigh)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            ListItem(
                headlineContent = { Text(stringResource(Res.string.objectdetails_take_photo)) },
                leadingContent = { Icon(Icons.Default.Add, contentDescription = null) },
                colors = rowColors,
                modifier = Modifier.clip(shape).clickable(role = Role.Button, onClick = onTakePhoto),
            )
            ListItem(
                headlineContent = { Text(stringResource(Res.string.objectdetails_pick_photos)) },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                colors = rowColors,
                modifier = Modifier.clip(shape).clickable(role = Role.Button, onClick = onPickPhotos),
            )
        }
    }
}
