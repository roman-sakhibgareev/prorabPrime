package ru.prorabprime.domain.usecase

import kotlinx.collections.immutable.persistentMapOf
import ru.prorabprime.domain.model.AppError
import ru.prorabprime.domain.model.AttachmentKind
import ru.prorabprime.domain.model.FieldProblem
import ru.prorabprime.domain.model.LocalDay
import ru.prorabprime.domain.model.LocalImageRef
import ru.prorabprime.domain.model.NoteDraft
import ru.prorabprime.domain.model.ObjectField
import ru.prorabprime.domain.model.ObjectId
import ru.prorabprime.domain.model.PhotoId
import ru.prorabprime.domain.model.ReceiptInfo
import ru.prorabprime.domain.model.TaskDraft
import ru.prorabprime.domain.model.asAppError
import ru.prorabprime.domain.repository.NotesRepository
import ru.prorabprime.domain.repository.TasksRepository

/** App-resolved drafts for the confirmation screen. IDs and local files come from the app. */
sealed interface AssistantAction {
    data class AddJournalEntry(
        val objectId: ObjectId,
        val draft: NoteDraft,
    ) : AssistantAction

    data class AddCalendarTask(
        val draft: TaskDraft,
    ) : AssistantAction

    data class AttachReceipt(
        val objectId: ObjectId,
        val image: LocalImageRef,
        val amountKopecks: Long,
        val purchasedOn: LocalDay?,
    ) : AssistantAction

    /** Produced after an attachment has been saved and only the receipt details need a retry. */
    data class SaveReceiptDetails(
        val photoId: PhotoId,
        val details: ReceiptInfo,
    ) : AssistantAction
}

sealed interface AssistantActionOutcome {
    /** The local repository accepted the write. Sync may still be pending. */
    data object Saved : AssistantActionOutcome

    data class Rejected(
        val error: AppError.Validation,
    ) : AssistantActionOutcome

    data class Failed(
        val error: AppError,
        val retry: AssistantAction,
    ) : AssistantActionOutcome
}

/** Applies one action after confirmation so callers can log each result as it arrives. */
class ApplyAssistantActionUseCase(
    private val notes: NotesRepository,
    private val tasks: TasksRepository,
    private val uploadPhoto: UploadPhotoUseCase,
    private val setReceipt: SetReceiptUseCase,
) {
    suspend operator fun invoke(action: AssistantAction): AssistantActionOutcome = when (action) {
        is AssistantAction.AddJournalEntry -> {
            val draft = action.draft.normalized()
            val errors = draft.validate()
            if (errors.isEmpty()) {
                notes.add(action.objectId, draft).toOutcome(action)
            } else {
                AssistantActionOutcome.Rejected(AppError.Validation(errors))
            }
        }

        is AssistantAction.AddCalendarTask -> {
            val draft = action.draft.normalized()
            val errors = draft.validate()
            if (errors.isEmpty()) {
                tasks.add(draft).toOutcome(action)
            } else {
                AssistantActionOutcome.Rejected(AppError.Validation(errors))
            }
        }

        is AssistantAction.AttachReceipt -> attachReceipt(action)

        is AssistantAction.SaveReceiptDetails -> saveReceiptDetails(action)
    }

    private suspend fun attachReceipt(action: AssistantAction.AttachReceipt): AssistantActionOutcome {
        if (action.amountKopecks <= 0) return invalidAmount()
        val details = ReceiptInfo(action.amountKopecks, action.purchasedOn?.toIso())
        return uploadPhoto(action.objectId, action.image, AttachmentKind.RECEIPT).fold(
            onSuccess = { saveReceiptDetails(AssistantAction.SaveReceiptDetails(it.id, details)) },
            onFailure = { AssistantActionOutcome.Failed(it.asAppError(), action) },
        )
    }

    private suspend fun saveReceiptDetails(action: AssistantAction.SaveReceiptDetails): AssistantActionOutcome {
        if (action.details.amountKopecks <= 0) return invalidAmount()
        return setReceipt(action.photoId, action.details).toOutcome(action)
    }
}

private fun Result<Unit>.toOutcome(action: AssistantAction): AssistantActionOutcome = fold(
    onSuccess = { AssistantActionOutcome.Saved },
    onFailure = { AssistantActionOutcome.Failed(it.asAppError(), action) },
)

private fun invalidAmount() = AssistantActionOutcome.Rejected(
    AppError.Validation(persistentMapOf(ObjectField.PAYMENT_AMOUNT to FieldProblem.INVALID)),
)
