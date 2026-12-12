package ru.prorabprime.feature.objects.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import ru.prorabprime.domain.model.AttachmentKind
import ru.prorabprime.domain.model.CoverCrop
import ru.prorabprime.domain.model.ObjectId
import ru.prorabprime.domain.model.Photo
import ru.prorabprime.domain.model.PhotoId
import ru.prorabprime.domain.model.asAppError
import ru.prorabprime.domain.repository.SettingsRepository
import ru.prorabprime.domain.usecase.ObserveObjectUseCase
import ru.prorabprime.domain.usecase.RotatePhotoUseCase
import ru.prorabprime.domain.usecase.SetCoverPhotoUseCase
import ru.prorabprime.domain.usecase.SetPhotoNoteUseCase
import ru.prorabprime.domain.usecase.SetReceiptPaidUseCase
import ru.prorabprime.domain.usecase.SetReceiptUseCase
import ru.prorabprime.domain.usecase.ShareImagesUseCase
import ru.prorabprime.feature.objects.photos.ReceiptInput
import ru.prorabprime.feature.objects.photos.amountInput
import ru.prorabprime.feature.objects.photos.dateInput
import ru.prorabprime.feature.objects.photos.line
import ru.prorabprime.feature.objects.photos.readReceiptInput
import ru.prorabprime.feature.objects.photos.report
import ru.prorabprime.feature.objects.resources.Res
import ru.prorabprime.feature.objects.resources.photoviewer_crop_saved
import ru.prorabprime.feature.objects.resources.photoviewer_receipt_bad_amount
import ru.prorabprime.feature.objects.resources.photoviewer_receipt_bad_date
import ru.prorabprime.ui.SnackbarNotifier
import ru.prorabprime.ui.StateOwner
import ru.prorabprime.ui.UiText
import ru.prorabprime.ui.toUiText

/**
 * Small enough to own its state directly: two transitions and no collaborators to share them
 * with, so a separate StateHolder would only forward calls.
 */
// Dependencies mirror the photo actions available in the viewer.
@Suppress("LongParameterList")
internal class PhotoViewerViewModel(
    private val args: PhotoViewerArgs,
    observeObject: ObserveObjectUseCase,
    private val rotatePhoto: RotatePhotoUseCase,
    private val setPhotoNote: SetPhotoNoteUseCase,
    private val setReceipt: SetReceiptUseCase,
    private val setReceiptPaid: SetReceiptPaidUseCase,
    private val shareImages: ShareImagesUseCase,
    private val notifier: SnackbarNotifier,
    private val settings: SettingsRepository,
    private val setCoverPhoto: SetCoverPhotoUseCase,
) : ViewModel(),
    StateOwner<PhotoViewerState> {

    private val _state = MutableStateFlow(PhotoViewerState())
    override val state: StateFlow<PhotoViewerState> = _state.asStateFlow()

    val coverCrops = settings.coverCrops

    init {
        observeObject(ObjectId(args.objectId))
            .onEach { result ->
                result
                    .onSuccess { details ->
                        // Photos and receipts are separate folders: page through the tapped one's.
                        val kind = details.photos.find { it.id.value == args.photoId }?.kind
                        val folder = details.photos.filter { kind == null || it.kind == kind }
                        val index = folder.indexOfFirst { it.id.value == args.photoId }.coerceAtLeast(0)
                        _state.update {
                            PhotoViewerState(
                                PhotoViewerStatus.Content,
                                folder.map {
                                    it.toViewer()
                                }.toImmutableList(),
                                index,
                                details.title ?: details.address,
                                details.status,
                            )
                        }
                    }.onFailure { failure ->
                        _state.update { it.copy(status = PhotoViewerStatus.Error(failure.asAppError().toUiText())) }
                    }
            }.launchIn(viewModelScope)
    }

    /** An empty sum clears the receipt; a sum or day that cannot be read is said so and nothing is saved. */
    fun saveReceipt(
        photoId: String,
        amountText: String,
        dateText: String,
    ) {
        val was = state.value.photos.find { it.id == photoId }?.receipt
        val receipt = when (val input = readReceiptInput(amountText, dateText, was)) {
            ReceiptInput.Clear -> null
            is ReceiptInput.Valid -> input.receipt
            ReceiptInput.BadAmount -> return reject(Res.string.photoviewer_receipt_bad_amount)
            ReceiptInput.BadDate -> return reject(Res.string.photoviewer_receipt_bad_date)
        }
        viewModelScope.launch {
            setReceipt(PhotoId(photoId), receipt).onFailure { notifier.showError(it.asAppError().toUiText()) }
        }
    }

    fun setPaid(photoId: String, paid: Boolean) {
        viewModelScope.launch {
            setReceiptPaid(PhotoId(photoId), paid).onFailure { notifier.showError(it.asAppError().toUiText()) }
        }
    }

    /** Sends the full-size picture through the share sheet; a refusal is said in a message. */
    fun share(photoId: String) {
        val path = state.value.photos.find { it.id == photoId }?.path ?: return
        viewModelScope.launch {
            shareImages(listOf(path)).report(notifier)
        }
    }

    private fun reject(message: StringResource) {
        viewModelScope.launch { notifier.showError(UiText.Resource(message)) }
    }

    fun saveNote(photoId: String, note: String) {
        viewModelScope.launch {
            setPhotoNote(PhotoId(photoId), note).onFailure { notifier.showError(it.asAppError().toUiText()) }
        }
    }

    suspend fun saveCoverCrop(photoId: String, crop: CoverCrop): Boolean {
        val photo = state.value.photos.find { it.id == photoId && it.canCropCover } ?: return false
        runCatching {
            settings.saveCoverCrop(photo.thumbnailPath.value, crop)
            setCoverPhoto(ObjectId(args.objectId), PhotoId(photoId)).getOrThrow()
        }.onFailure { failure ->
            if (failure is CancellationException) throw failure
            notifier.showError(failure.asAppError().toUiText())
            return false
        }
        notifier.showSuccess(UiText.Resource(Res.string.photoviewer_crop_saved))
        return true
    }

    fun rotate(photoId: String) {
        viewModelScope.launch {
            rotatePhoto(PhotoId(photoId)).onFailure { notifier.showError(it.asAppError().toUiText()) }
        }
    }
}

private fun Photo.toViewer() = ViewerPhoto(
    id = id.value,
    path = path,
    thumbnailPath = thumbPath,
    width = width,
    height = height,
    canCropCover = kind == AttachmentKind.PHOTO && !isPending && quarterTurns == 0,
    quarterTurns = quarterTurns,
    note = note,
    receiptLine = receipt?.line(),
    isReceipt = kind == AttachmentKind.RECEIPT,
    amountInput = receipt?.amountInput().orEmpty(),
    dateInput = receipt?.dateInput().orEmpty(),
    receipt = receipt,
    isReceiptPaid = isReceiptPaid,
)
