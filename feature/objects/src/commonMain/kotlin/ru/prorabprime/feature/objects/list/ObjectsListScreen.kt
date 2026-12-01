package ru.prorabprime.feature.objects.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import ru.prorabprime.designsystem.components.EmptyMessage
import ru.prorabprime.designsystem.components.ErrorMessage
import ru.prorabprime.designsystem.components.FormTextField
import ru.prorabprime.designsystem.components.LoadingBox
import ru.prorabprime.designsystem.components.PendingMark
import ru.prorabprime.designsystem.components.ServerImage
import ru.prorabprime.designsystem.components.TopAppBar
import ru.prorabprime.designsystem.components.TopBarTextButton
import ru.prorabprime.designsystem.icons.ProrabIcons
import ru.prorabprime.designsystem.theme.ProrabTheme
import ru.prorabprime.designsystem.theme.Spacing
import ru.prorabprime.domain.model.AttachmentKind
import ru.prorabprime.domain.model.CoverCrop
import ru.prorabprime.domain.model.ObjectStatus
import ru.prorabprime.feature.objects.components.CoverCropImage
import ru.prorabprime.feature.objects.components.ObjectShortcuts
import ru.prorabprime.feature.objects.components.StatusChip
import ru.prorabprime.feature.objects.photos.PHOTO_NOTE_LIMIT
import ru.prorabprime.feature.objects.photos.rememberPhotoSources
import ru.prorabprime.feature.objects.resources.Res
import ru.prorabprime.feature.objects.resources.objectslist_add
import ru.prorabprime.feature.objects.resources.objectslist_camera_photo
import ru.prorabprime.feature.objects.resources.objectslist_camera_receipt
import ru.prorabprime.feature.objects.resources.objectslist_capture_note
import ru.prorabprime.feature.objects.resources.objectslist_capture_photo
import ru.prorabprime.feature.objects.resources.objectslist_capture_receipt
import ru.prorabprime.feature.objects.resources.objectslist_capture_title_photo
import ru.prorabprime.feature.objects.resources.objectslist_capture_title_receipt
import ru.prorabprime.feature.objects.resources.objectslist_create
import ru.prorabprime.feature.objects.resources.objectslist_empty
import ru.prorabprime.feature.objects.resources.objectslist_empty_action
import ru.prorabprime.feature.objects.resources.objectslist_expenses
import ru.prorabprime.feature.objects.resources.objectslist_finance_shortcut
import ru.prorabprime.feature.objects.resources.objectslist_map
import ru.prorabprime.feature.objects.resources.objectslist_nothing_found
import ru.prorabprime.feature.objects.resources.objectslist_settings
import ru.prorabprime.feature.objects.resources.objectslist_tasks
import ru.prorabprime.feature.objects.resources.objectslist_title
import ru.prorabprime.ui.UiText

@Composable
fun ObjectsListScreen(
    onOpenObject: (id: String) -> Unit,
    onCreateObject: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenFinanceJournal: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null where the report is not offered. */
    onOpenExpenses: (() -> Unit)? = null,
    onOpenAssistant: (() -> Unit)? = null,
) {
    ObjectsListScreen(
        onOpenObject,
        onCreateObject,
        onOpenSettings,
        onOpenMap,
        onOpenTasks,
        onOpenFinanceJournal,
        onOpenExpenses,
        onOpenAssistant,
        modifier,
        koinViewModel(),
    )
}

@Composable
private fun ObjectsListScreen(
    onOpenObject: (id: String) -> Unit,
    onCreateObject: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenFinanceJournal: () -> Unit,
    onOpenExpenses: (() -> Unit)?,
    onOpenAssistant: (() -> Unit)?,
    modifier: Modifier,
    viewModel: ObjectsListViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val coverCrops by viewModel.coverCrops.collectAsStateWithLifecycle(emptyMap())
    val photoCamera = rememberPhotoSources(
        onPicked = { viewModel.onEvent(ObjectsListEvent.PhotosCaptured(it, AttachmentKind.PHOTO)) },
    )
    val receiptCamera = rememberPhotoSources(
        onPicked = { viewModel.onEvent(ObjectsListEvent.PhotosCaptured(it, AttachmentKind.RECEIPT)) },
    )
    ObjectsListContent(
        state = state,
        onEvent = viewModel::onEvent,
        onOpenObject = onOpenObject,
        onCreateObject = onCreateObject,
        onOpenSettings = onOpenSettings,
        onOpenMap = onOpenMap,
        onOpenTasks = onOpenTasks,
        onOpenFinanceJournal = onOpenFinanceJournal,
        onOpenExpenses = onOpenExpenses,
        onOpenAssistant = onOpenAssistant,
        onOpenPhotoCamera = photoCamera::takePhoto,
        onOpenReceiptCamera = receiptCamera::takePhoto,
        coverCrops = coverCrops,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ObjectsListContent(
    state: ObjectsListState,
    onEvent: (ObjectsListEvent) -> Unit,
    onOpenObject: (id: String) -> Unit,
    onCreateObject: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPhotoCamera: () -> Unit = {},
    onOpenReceiptCamera: () -> Unit = {},
    onOpenMap: () -> Unit = {},
    onOpenTasks: () -> Unit = {},
    onOpenFinanceJournal: () -> Unit = {},
    onOpenExpenses: (() -> Unit)? = null,
    coverCrops: Map<String, CoverCrop> = emptyMap(),
    onOpenAssistant: (() -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            ListTopBar(onCreateObject, onOpenSettings, onOpenExpenses, onOpenAssistant)
        },
        bottomBar = {
            Column(
                modifier = Modifier.navigationBarsPadding().padding(horizontal = Spacing.m, vertical = Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                ObjectShortcuts(
                    items = listOf(
                        Triple(ProrabIcons.CalendarMonth, Res.string.objectslist_tasks, onOpenTasks),
                        Triple(ProrabIcons.Payments, Res.string.objectslist_finance_shortcut, onOpenFinanceJournal),
                        Triple(ProrabIcons.Pin, Res.string.objectslist_map, onOpenMap),
                    ),
                )
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                ) {
                    CameraButton(
                        onOpenPhotoCamera,
                        ProrabIcons.Camera,
                        Res.string.objectslist_capture_photo,
                        Res.string.objectslist_camera_photo,
                    )
                    CameraButton(
                        onOpenReceiptCamera,
                        ProrabIcons.Receipt,
                        Res.string.objectslist_capture_receipt,
                        Res.string.objectslist_camera_receipt,
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            FilterRow(state, onEvent)
            ListBody(state, onEvent, onOpenObject, onCreateObject, coverCrops)
        }
    }
    state.capture?.let { CaptureSheet(it, state.items, onEvent) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListTopBar(
    onCreateObject: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExpenses: (() -> Unit)?,
    onOpenAssistant: (() -> Unit)?,
) {
    val addDescription = stringResource(Res.string.objectslist_add)
    TopAppBar(
        title = { Text(stringResource(Res.string.objectslist_title)) },
        actions = {
            if (onOpenAssistant != null) {
                TopBarTextButton(onClick = onOpenAssistant) { Text("AI") }
            }
            TopBarTextButton(
                onClick = onCreateObject,
                modifier = Modifier.semantics { contentDescription = addDescription },
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.objectslist_create), modifier = Modifier.padding(start = Spacing.xs))
            }
            if (onOpenExpenses != null) {
                IconButton(onClick = onOpenExpenses) {
                    Icon(ProrabIcons.Wallet, contentDescription = stringResource(Res.string.objectslist_expenses))
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = stringResource(Res.string.objectslist_settings))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListBody(
    state: ObjectsListState,
    onEvent: (ObjectsListEvent) -> Unit,
    onOpenObject: (id: String) -> Unit,
    onCreateObject: () -> Unit,
    coverCrops: Map<String, CoverCrop>,
) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { onEvent(ObjectsListEvent.Refresh) },
        modifier = Modifier.fillMaxSize(),
    ) {
        when (val status = state.status) {
            ObjectsListStatus.Content -> ObjectCards(state, onOpenObject, coverCrops)

            ObjectsListStatus.Empty -> EmptyMessage(
                message = UiText.Resource(Res.string.objectslist_empty),
                actionLabel = UiText.Resource(Res.string.objectslist_empty_action),
                onAction = onCreateObject,
            )

            ObjectsListStatus.NothingFound -> EmptyMessage(
                UiText.Resource(Res.string.objectslist_nothing_found),
            )

            ObjectsListStatus.Loading -> LoadingBox()

            is ObjectsListStatus.Error -> ErrorMessage(status.message, onRetry = {
                onEvent(ObjectsListEvent.Retry)
            })
        }
    }
}

@Composable
private fun ObjectCards(
    state: ObjectsListState,
    onOpenObject: (id: String) -> Unit,
    coverCrops: Map<String, CoverCrop>,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(GRID_COLUMNS),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        items(state.items, key = { it.id }) { item ->
            ObjectTile(
                item,
                onClick = { onOpenObject(item.id) },
                crop = item.cover?.value?.let(coverCrops::get),
            )
        }
    }
}

@Composable
private fun ObjectTile(
    item: ObjectCardUi,
    onClick: () -> Unit,
    crop: CoverCrop? = null,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Box {
            if (crop != null && item.cover != null) {
                CoverCropImage(item.cover, crop, Modifier.matchParentSize())
            } else {
                if (item.cover != null) {
                    ServerImage(
                        path = item.cover,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize().blur(16.dp),
                    )
                }
                ServerImage(
                    path = item.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = TILE_HEIGHT),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.padding(start = Spacing.s, top = Spacing.s, end = Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    StatusChip(item.status)
                    if (item.isPending) PendingMark()
                }
                Spacer(Modifier.height(Spacing.s))
                Box(
                    modifier = Modifier.padding(horizontal = Spacing.s).padding(bottom = Spacing.s)
                        .background(
                            color = if (item.cover == null) MaterialTheme.colorScheme.surface else TileTitleBackground,
                            shape = MaterialTheme.shapes.small,
                        )
                        .padding(horizontal = Spacing.s, vertical = Spacing.xs),
                ) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (item.cover == null) MaterialTheme.colorScheme.onSurface else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraButton(
    onClick: () -> Unit,
    icon: ImageVector,
    label: StringResource,
    description: StringResource,
) {
    LargeFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Icon(icon, contentDescription = stringResource(description), modifier = Modifier.size(40.dp))
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CaptureSheet(
    capture: CaptureUi,
    items: ImmutableList<ObjectCardUi>,
    onEvent: (ObjectsListEvent) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = { onEvent(ObjectsListEvent.CaptureDismissed) }) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.m).padding(bottom = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            val title = if (capture.kind == AttachmentKind.RECEIPT) {
                Res.string.objectslist_capture_title_receipt
            } else {
                Res.string.objectslist_capture_title_photo
            }
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            // One line: the sheet is for choosing an object, the note is a side thing.
            FormTextField(
                value = capture.note,
                onValueChange = { onEvent(ObjectsListEvent.CaptureNoteChanged(it.take(PHOTO_NOTE_LIMIT))) },
                placeholder = stringResource(Res.string.objectslist_capture_note),
            )
            // The same two-column tiles as the main screen, so choosing an object needs little scrolling.
            LazyVerticalGrid(
                columns = GridCells.Fixed(GRID_COLUMNS),
                modifier = Modifier.heightIn(max = CAPTURE_LIST_MAX_HEIGHT),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                items(items, key = { it.id }) { item ->
                    ObjectTile(item, onClick = { onEvent(ObjectsListEvent.CaptureTargetChosen(item.id)) })
                }
            }
        }
    }
}

private const val GRID_COLUMNS = 2
private val TILE_HEIGHT = 102.dp
private val TileTitleBackground = Color(0xA6000000)
private val CAPTURE_LIST_MAX_HEIGHT = 360.dp

@Preview
@Composable
private fun ObjectsListContentPreview() {
    ProrabTheme {
        ObjectsListContent(
            state = ObjectsListState(
                status = ObjectsListStatus.Content,
                items = persistentListOf(
                    ObjectCardUi("1", "Кухня у Ивановых", "ул. Ленина, 1, кв. 5", ObjectStatus.IN_PROGRESS, 2, null),
                    ObjectCardUi("2", "Тверская, 5", null, ObjectStatus.DONE, 0, null),
                ),
            ),
            onEvent = {},
            onOpenObject = {},
            onCreateObject = {},
            onOpenSettings = {},
        )
    }
}
