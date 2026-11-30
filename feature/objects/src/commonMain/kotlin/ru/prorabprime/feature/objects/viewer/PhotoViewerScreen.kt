package ru.prorabprime.feature.objects.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import ru.prorabprime.designsystem.components.ErrorMessage
import ru.prorabprime.designsystem.components.LoadingBox
import ru.prorabprime.designsystem.components.ServerImage
import ru.prorabprime.designsystem.components.TextButton
import ru.prorabprime.designsystem.components.TopAppBar
import ru.prorabprime.designsystem.components.quarterTurns
import ru.prorabprime.designsystem.theme.Spacing
import ru.prorabprime.domain.model.CoverCrop
import ru.prorabprime.feature.objects.photos.PHOTO_NOTE_LIMIT
import ru.prorabprime.feature.objects.resources.Res
import ru.prorabprime.feature.objects.resources.photoviewer_back
import ru.prorabprime.feature.objects.resources.photoviewer_crop_title
import ru.prorabprime.feature.objects.resources.photoviewer_note_add
import ru.prorabprime.feature.objects.resources.photoviewer_note_cancel
import ru.prorabprime.feature.objects.resources.photoviewer_note_edit
import ru.prorabprime.feature.objects.resources.photoviewer_note_save
import ru.prorabprime.feature.objects.resources.photoviewer_note_title
import ru.prorabprime.feature.objects.resources.photoviewer_position
import ru.prorabprime.feature.objects.resources.photoviewer_receipt_add
import ru.prorabprime.feature.objects.resources.photoviewer_receipt_amount
import ru.prorabprime.feature.objects.resources.photoviewer_receipt_date
import ru.prorabprime.feature.objects.resources.photoviewer_receipt_paid
import ru.prorabprime.feature.objects.resources.photoviewer_receipt_title
import ru.prorabprime.feature.objects.resources.photoviewer_receipt_unpaid
import ru.prorabprime.feature.objects.resources.photoviewer_rotate
import ru.prorabprime.feature.objects.resources.photoviewer_share

@Composable
fun PhotoViewerScreen(
    objectId: String,
    photoId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: PhotoViewerViewModel = koinViewModel(key = "viewer-$objectId") {
        parametersOf(PhotoViewerArgs(objectId, photoId))
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val coverCrops by viewModel.coverCrops.collectAsStateWithLifecycle(emptyMap())
    PhotoViewerContent(
        state,
        onBack,
        onRotate = viewModel::rotate,
        onSaveNote = viewModel::saveNote,
        onSaveReceipt = viewModel::saveReceipt,
        onSetPaid = viewModel::setPaid,
        onShare = viewModel::share,
        onSaveCrop = viewModel::saveCoverCrop,
        coverCrops = coverCrops,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoViewerContent(
    state: PhotoViewerState,
    onBack: () -> Unit,
    onRotate: (String) -> Unit,
    onSaveNote: (String, String) -> Unit,
    onSaveReceipt: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
    onSetPaid: (String, Boolean) -> Unit = { _, _ -> },
    onShare: (String) -> Unit = {},
    onSaveCrop: (suspend (String, CoverCrop) -> Boolean)? = null,
    coverCrops: Map<String, CoverCrop> = emptyMap(),
) {
    Box(modifier.fillMaxSize().background(Color.Black)) {
        when (val status = state.status) {
            PhotoViewerStatus.Content -> Pages(
                state, onBack, onRotate, onSaveNote, onSaveReceipt, onSetPaid, onShare, onSaveCrop, coverCrops,
            )

            PhotoViewerStatus.Loading -> LoadingBox()

            is PhotoViewerStatus.Error -> ErrorMessage(status.message, onRetry = onBack)
        }
    }
}

// The pager owns its toolbar and the selected photo's editor together.
@Suppress("LongMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Pages(
    state: PhotoViewerState,
    onBack: () -> Unit,
    onRotate: (String) -> Unit,
    onSaveNote: (String, String) -> Unit,
    onSaveReceipt: (String, String, String) -> Unit,
    onSetPaid: (String, Boolean) -> Unit,
    onShare: (String) -> Unit,
    onSaveCrop: (suspend (String, CoverCrop) -> Boolean)?,
    coverCrops: Map<String, CoverCrop>,
) {
    val pager = rememberPagerState(initialPage = state.initialPage) { state.photos.size }
    // A zoomed photo takes the drag for panning; the pager only swipes at normal size.
    var zoomed by remember { mutableStateOf(false) }
    val current = state.photos.getOrNull(pager.currentPage)
    var editingCoverId by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pager, userScrollEnabled = !zoomed, modifier = Modifier.fillMaxSize()) { page ->
            ZoomableImage(
                photo = state.photos[page],
                onZoomChanged = { if (page == pager.currentPage) zoomed = it },
            )
        }
        TopAppBar(
            title = {
                Text(
                    stringResource(Res.string.photoviewer_position, pager.currentPage + 1, state.photos.size),
                    color = Color.White,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(Res.string.photoviewer_back),
                        tint = Color.White,
                    )
                }
            },
            actions = {
                if (current?.canCropCover == true && onSaveCrop != null) {
                    IconButton(onClick = { editingCoverId = current.id }) {
                        Icon(Icons.Default.Star, stringResource(Res.string.photoviewer_crop_title), tint = Color.White)
                    }
                }
                IconButton(onClick = { current?.let { onShare(it.id) } }) {
                    Icon(Icons.Default.Share, stringResource(Res.string.photoviewer_share), tint = Color.White)
                }
                IconButton(onClick = { current?.let { onRotate(it.id) } }) {
                    Icon(Icons.Default.Refresh, stringResource(Res.string.photoviewer_rotate), tint = Color.White)
                }
            },
            containerColor = BAR_SCRIM,
            contentColor = Color.White,
        )
        // Keyed by the photo, so swiping to another one shows its own note.
        current?.let { photo ->
            key(photo.id) {
                NoteBar(
                    photo = photo,
                    onSaveNote = { onSaveNote(photo.id, it) },
                    onSaveReceipt = { amount, date -> onSaveReceipt(photo.id, amount, date) },
                    onSetPaid = { onSetPaid(photo.id, it) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
    if (onSaveCrop != null) {
        state.photos.find { it.id == editingCoverId && it.canCropCover }?.let { photo ->
            key(photo.id) {
                CoverCropEditor(
                    photo = photo,
                    objectTitle = state.objectTitle,
                    objectStatus = state.objectStatus,
                    initial = coverCrops[photo.thumbnailPath.value] ?: CoverCrop(),
                    onDismiss = { editingCoverId = null },
                    onSave = { onSaveCrop(photo.id, it) },
                )
            }
        }
    }
}

/** The photo's note over its bottom edge, and a receipt's sum above it; a tap on either writes or changes it. */
@Composable
private fun NoteBar(
    photo: ViewerPhoto,
    onSaveNote: (String) -> Unit,
    onSaveReceipt: (String, String) -> Unit,
    onSetPaid: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Which editor is open means nothing beyond this bar.
    var editing by rememberSaveable { mutableStateOf<Editor?>(null) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(NOTE_SCRIM)
            .navigationBarsPadding(),
    ) {
        if (photo.isReceipt) {
            BarLine(
                text = photo.receiptLine ?: stringResource(Res.string.photoviewer_receipt_add),
                hint = photo.receiptLine == null,
                bold = true,
                description = Res.string.photoviewer_receipt_title,
                onClick = { editing = Editor.Receipt },
            )
            PaidLine(photo.isReceiptPaid, onSetPaid)
        }
        BarLine(
            text = photo.note ?: stringResource(Res.string.photoviewer_note_add),
            hint = photo.note == null,
            bold = false,
            description = Res.string.photoviewer_note_edit,
            onClick = { editing = Editor.Note },
        )
    }
    when (editing) {
        Editor.Note -> NoteDialog(photo.note.orEmpty(), onDismiss = { editing = null }, onSave = {
            editing = null
            onSaveNote(it)
        })

        Editor.Receipt -> ReceiptDialog(photo, onDismiss = { editing = null }, onSave = { amount, date ->
            editing = null
            onSaveReceipt(amount, date)
        })

        null -> Unit
    }
}

private enum class Editor { Note, Receipt }

/** A receipt's paid / not paid switch; the whole line is the target. */
@Composable
private fun PaidLine(paid: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = paid, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(
                if (paid) Res.string.photoviewer_receipt_paid else Res.string.photoviewer_receipt_unpaid,
            ),
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = paid, onCheckedChange = null)
    }
}

@Composable
private fun BarLine(
    text: String,
    hint: Boolean,
    bold: Boolean,
    description: StringResource,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = if (hint) Color.White.copy(alpha = HINT_ALPHA) else Color.White,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            maxLines = NOTE_PREVIEW_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.Default.Edit,
            stringResource(description),
            tint = Color.White,
            modifier = Modifier.padding(start = Spacing.s),
        )
    }
}

@Composable
private fun ReceiptDialog(
    photo: ViewerPhoto,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var amount by remember { mutableStateOf(photo.amountInput) }
    var date by remember { mutableStateOf(photo.dateInput) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.photoviewer_receipt_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.take(AMOUNT_LIMIT) },
                    label = { Text(stringResource(Res.string.photoviewer_receipt_amount)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it.take(DATE_LIMIT) },
                    label = { Text(stringResource(Res.string.photoviewer_receipt_date)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(amount, date) }) { Text(stringResource(Res.string.photoviewer_note_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.photoviewer_note_cancel)) }
        },
    )
}

@Composable
private fun NoteDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.photoviewer_note_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(PHOTO_NOTE_LIMIT) },
                maxLines = DIALOG_NOTE_LINES,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) { Text(stringResource(Res.string.photoviewer_note_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.photoviewer_note_cancel)) }
        },
    )
}

/** Pinch to zoom, drag to pan while zoomed, double tap to go back to fit. */
@Composable
private fun ZoomableImage(photo: ViewerPhoto, onZoomChanged: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = 1f
                    offset = Offset.Zero
                    onZoomChanged(false)
                })
            }.pointerInput(Unit) {
                // Not detectTransformGestures: it takes one-finger drags too, and the pager would
                // never see a swipe. Here a drag is taken only for a pinch or to pan a zoomed photo.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pinching = event.changes.count { it.pressed } > 1
                        if (pinching || scale > 1f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, MAX_ZOOM)
                            offset = if (scale > 1f) offset + event.calculatePan() else Offset.Zero
                            onZoomChanged(scale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        ServerImage(
            path = photo.path,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .quarterTurns(photo.quarterTurns)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

private const val MAX_ZOOM = 5f
private const val HINT_ALPHA = 0.7f
private const val NOTE_PREVIEW_LINES = 3
private const val DIALOG_NOTE_LINES = 6
private const val AMOUNT_LIMIT = 14
private const val DATE_LIMIT = 10
private val BAR_SCRIM = Color(0xD9000000)

/** Darker than the top bar: it carries text over a picture that may be white, like a receipt. */
private val NOTE_SCRIM = Color(0xCC000000)
