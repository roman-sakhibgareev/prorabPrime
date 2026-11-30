package ru.prorabprime.feature.objects.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import ru.prorabprime.designsystem.theme.Spacing
import ru.prorabprime.domain.model.CoverCrop
import ru.prorabprime.domain.model.ObjectStatus
import ru.prorabprime.feature.objects.components.COVER_ASPECT_RATIO
import ru.prorabprime.feature.objects.components.CoverCropImage
import ru.prorabprime.feature.objects.components.StatusChip
import ru.prorabprime.feature.objects.resources.Res
import ru.prorabprime.feature.objects.resources.photoviewer_crop_hint
import ru.prorabprime.feature.objects.resources.photoviewer_crop_reset
import ru.prorabprime.feature.objects.resources.photoviewer_crop_save
import ru.prorabprime.feature.objects.resources.photoviewer_crop_title
import ru.prorabprime.feature.objects.resources.photoviewer_crop_zoom
import ru.prorabprime.feature.objects.resources.photoviewer_note_cancel

// Keep the dialog's save lifecycle and editor state together.
@Suppress("LongMethod")
@Composable
internal fun CoverCropEditor(
    photo: ViewerPhoto,
    objectTitle: String,
    objectStatus: ObjectStatus,
    initial: CoverCrop,
    onDismiss: () -> Unit,
    onSave: suspend (CoverCrop) -> Boolean,
) {
    var zoom by rememberSaveable { mutableFloatStateOf(initial.zoom) }
    var horizontalBias by rememberSaveable { mutableFloatStateOf(initial.horizontalBias) }
    var verticalBias by rememberSaveable { mutableFloatStateOf(initial.verticalBias) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val crop = CoverCrop(zoom, horizontalBias, verticalBias)
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(Res.string.photoviewer_crop_title)) },
        text = {
            Column {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(COVER_ASPECT_RATIO)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .pointerInput(photo.width, photo.height) {
                            detectTransformGestures { _, pan, scale, _ ->
                                if (!saving) {
                                    val next = panCover(
                                        CoverCrop(zoom, horizontalBias, verticalBias),
                                        size,
                                        IntSize(photo.width, photo.height),
                                        pan,
                                        scale,
                                    )
                                    zoom = next.zoom
                                    horizontalBias = next.horizontalBias
                                    verticalBias = next.verticalBias
                                }
                            }
                        },
                ) {
                    CoverCropImage(photo.path, crop, Modifier.matchParentSize())
                    Box(Modifier.align(Alignment.TopStart).padding(Spacing.s)) { StatusChip(objectStatus) }
                    Text(
                        text = objectTitle,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.align(Alignment.BottomStart).padding(Spacing.s)
                            .background(CoverTitleBackground, MaterialTheme.shapes.small)
                            .padding(horizontal = Spacing.s, vertical = Spacing.xs),
                    )
                }
                Text(
                    stringResource(Res.string.photoviewer_crop_hint),
                    modifier = Modifier.padding(vertical = Spacing.s),
                )
                Text(stringResource(Res.string.photoviewer_crop_zoom))
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 1f..CoverCrop.MAX_ZOOM,
                    enabled = !saving,
                )
                TextButton(
                    enabled = !saving,
                    onClick = {
                        zoom = 1f
                        horizontalBias = 0f
                        verticalBias = 0f
                    },
                ) { Text(stringResource(Res.string.photoviewer_crop_reset)) }
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text(stringResource(Res.string.photoviewer_note_cancel))
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        try {
                            if (onSave(crop)) onDismiss()
                        } finally {
                            saving = false
                        }
                    }
                },
            ) { Text(stringResource(Res.string.photoviewer_crop_save)) }
        },
    )
}

private val CoverTitleBackground = Color.Black.copy(alpha = 0.65f)

private fun panCover(
    crop: CoverCrop,
    frame: IntSize,
    source: IntSize,
    pan: Offset,
    scale: Float,
): CoverCrop {
    val sourceWidth = source.width.coerceAtLeast(1).toFloat()
    val sourceHeight = source.height.coerceAtLeast(1).toFloat()
    val zoom = (crop.zoom * scale).coerceIn(1f, CoverCrop.MAX_ZOOM)
    val fit = maxOf(frame.width / sourceWidth, frame.height / sourceHeight) * zoom
    return CoverCrop(
        zoom,
        panBias(crop.horizontalBias, pan.x, sourceWidth * fit - frame.width),
        panBias(crop.verticalBias, pan.y, sourceHeight * fit - frame.height),
    )
}

private fun panBias(
    bias: Float,
    delta: Float,
    overflow: Float,
): Float = if (overflow > 1f) (bias - 2f * delta / overflow).coerceIn(-1f, 1f) else bias
