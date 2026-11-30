package ru.prorabprime.feature.objects.details

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import ru.prorabprime.designsystem.components.SectionCard
import ru.prorabprime.designsystem.components.ServerImage
import ru.prorabprime.designsystem.components.TextButton
import ru.prorabprime.designsystem.components.TonalButton
import ru.prorabprime.designsystem.theme.Spacing
import ru.prorabprime.feature.objects.components.StatusChip
import ru.prorabprime.feature.objects.resources.Res
import ru.prorabprime.feature.objects.resources.objectdetails_call
import ru.prorabprime.feature.objects.resources.objectdetails_client
import ru.prorabprime.feature.objects.resources.objectdetails_notes
import ru.prorabprime.feature.objects.resources.objectdetails_open_chat
import ru.prorabprime.feature.objects.resources.objectdetails_photos

private const val COVER_WIDTH_SHARE = 0.42f

/**
 * What the card says about the object, most important first: its status and address as a heading, then the
 * client and the notes, each a titled card. A part with nothing in it is not drawn.
 */
@Composable
internal fun DetailsFields(
    details: ObjectDetailsUi,
    onEditStatus: () -> Unit,
    onOpenPhoto: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        ObjectSummary(details, onEditStatus, onOpenPhoto)
        if (details.clientName != null || details.clientPhone != null || details.chatLink != null) {
            ClientCard(details)
        }
        details.notes?.let { notes ->
            SectionCard(stringResource(Res.string.objectdetails_notes)) {
                Text(notes, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun ObjectSummary(
    details: ObjectDetailsUi,
    onEditStatus: () -> Unit,
    onOpenPhoto: (String) -> Unit,
) {
    val cover = details.photos.firstOrNull { it.isCover } ?: details.photos.firstOrNull()
    Surface(
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.s),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val photoSize = Modifier.weight(COVER_WIDTH_SHARE).height(100.dp).clip(MaterialTheme.shapes.medium)
            ServerImage(
                path = cover?.thumb,
                contentDescription = cover?.let { stringResource(Res.string.objectdetails_photos) },
                modifier = if (cover == null) photoSize else photoSize.clickable { onOpenPhoto(cover.id) },
            )
            Column(
                modifier = Modifier.weight(1f - COVER_WIDTH_SHARE),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                StatusChip(details.status, onClick = onEditStatus)
                details.address?.let { address ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(address, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientCard(details: ObjectDetailsUi) {
    val uriHandler = LocalUriHandler.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.objectdetails_client), style = MaterialTheme.typography.labelMedium)
                    details.clientName?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    details.clientPhone?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                details.clientPhone?.let { phone ->
                    TextButton(onClick = { uriHandler.openUri(phone.asTelUri()) }) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            stringResource(Res.string.objectdetails_call),
                            modifier = Modifier.padding(start = Spacing.xs),
                        )
                    }
                }
            }
            details.chatLink?.let { link ->
                TonalButton(onClick = { uriHandler.openUri(link) }) {
                    Text(stringResource(Res.string.objectdetails_open_chat))
                }
            }
        }
    }
}
