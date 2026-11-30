package ru.prorabprime.domain.usecase

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.prorabprime.domain.model.AppError
import ru.prorabprime.domain.model.AttachmentKind
import ru.prorabprime.domain.model.LocalDay
import ru.prorabprime.domain.model.LocalImageRef
import ru.prorabprime.domain.model.NoteDraft
import ru.prorabprime.domain.model.ObjectId
import ru.prorabprime.domain.model.PhotoId
import ru.prorabprime.domain.model.ReceiptInfo
import ru.prorabprime.domain.model.TaskDraft
import ru.prorabprime.domain.model.asFailure
import ru.prorabprime.domain.repository.PhotosRepository
import ru.prorabprime.testing.FakeImageCompressor
import ru.prorabprime.testing.FakeNotesRepository
import ru.prorabprime.testing.FakePhotosRepository
import ru.prorabprime.testing.FakeTasksRepository

class ApplyAssistantActionUseCaseTest {
    private val objectId = ObjectId("bibliotechnaya-38")
    private val notes = FakeNotesRepository()
    private val tasks = FakeTasksRepository()
    private val photos = FakePhotosRepository()
    private val compressor = FakeImageCompressor()
    private val photoId = PhotoId("uploaded-1")
    private val receipt = ReceiptInfo(890_000, "2026-11-30")
    private val attachment = AssistantAction.AttachReceipt(
        objectId,
        LocalImageRef("receipt.jpg"),
        receipt.amountKopecks,
        LocalDay.parseIso(checkNotNull(receipt.purchasedAt)),
    )

    @Test
    fun `a confirmed receipt journal note and calendar task use the same object`() = runTest {
        val apply = useCase()
        val task = TaskDraft("Проверить доставку", LocalDay.parseIso("2026-12-04"), objectId = objectId)

        assertThat(apply(attachment)).isEqualTo(AssistantActionOutcome.Saved)
        assertThat(apply(AssistantAction.AddJournalEntry(objectId, NoteDraft(" Плитку привезли "))))
            .isEqualTo(AssistantActionOutcome.Saved)
        assertThat(apply(AssistantAction.AddCalendarTask(task))).isEqualTo(AssistantActionOutcome.Saved)

        assertThat(photos.uploaded.single().first).isEqualTo(objectId)
        assertThat(photos.uploadedKinds).containsExactly(AttachmentKind.RECEIPT)
        assertThat(photos.receipts).containsExactly(photoId to receipt)
        assertThat(notes.added).containsExactly(objectId to NoteDraft("Плитку привезли"))
        assertThat(tasks.added).containsExactly(task)
    }

    @Test
    fun `retries the details without uploading the receipt twice`() = runTest {
        var failDetails = true
        val repository = object : PhotosRepository by photos {
            override suspend fun setReceipt(id: PhotoId, receipt: ReceiptInfo?): Result<Unit> =
                if (failDetails) AppError.Network.asFailure() else photos.setReceipt(id, receipt)
        }
        val apply = useCase(repository)
        val retry = AssistantAction.SaveReceiptDetails(photoId, receipt)

        assertThat(apply(attachment)).isEqualTo(AssistantActionOutcome.Failed(AppError.Network, retry))
        failDetails = false
        assertThat(apply(retry)).isEqualTo(AssistantActionOutcome.Saved)

        assertThat(photos.uploaded).hasSize(1)
        assertThat(photos.receipts).containsExactly(photoId to receipt)
    }

    @Test
    fun `invalid drafts are rejected before writing`() = runTest {
        val apply = useCase()

        assertThat(apply(AssistantAction.AddJournalEntry(objectId, NoteDraft(" "))))
            .isInstanceOf(AssistantActionOutcome.Rejected::class.java)
        assertThat(apply(AssistantAction.AddCalendarTask(TaskDraft(title = "Проверить доставку"))))
            .isInstanceOf(AssistantActionOutcome.Rejected::class.java)
        assertThat(apply(attachment.copy(amountKopecks = 0)))
            .isInstanceOf(AssistantActionOutcome.Rejected::class.java)

        assertThat(notes.added).isEmpty()
        assertThat(tasks.added).isEmpty()
        assertThat(compressor.compressed).isEmpty()
    }

    private fun useCase(repository: PhotosRepository = photos) = ApplyAssistantActionUseCase(
        notes,
        tasks,
        UploadPhotoUseCase(compressor, repository),
        SetReceiptUseCase(repository),
    )
}
