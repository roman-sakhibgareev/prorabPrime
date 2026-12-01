package ru.prorabprime.assistantprototype

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import ru.prorabprime.domain.AnalyticsTracker
import ru.prorabprime.domain.model.AssistantActionKind
import ru.prorabprime.domain.model.AttachmentKind
import ru.prorabprime.domain.model.Contact
import ru.prorabprime.domain.model.ContactId
import ru.prorabprime.domain.model.ContactRole
import ru.prorabprime.domain.model.LocalImageRef
import ru.prorabprime.domain.model.ObjectDetails
import ru.prorabprime.domain.model.ObjectId
import ru.prorabprime.domain.model.ObjectStatus
import ru.prorabprime.domain.model.ObjectSummary
import ru.prorabprime.domain.repository.ContactsRepository
import ru.prorabprime.domain.repository.FinanceRepository
import ru.prorabprime.domain.repository.MaterialsRepository
import ru.prorabprime.domain.repository.NotesRepository
import ru.prorabprime.domain.repository.ObjectsRepository
import ru.prorabprime.domain.repository.PhotosRepository
import ru.prorabprime.domain.repository.TasksRepository
import ru.prorabprime.domain.usecase.CreateObjectUseCase
import ru.prorabprime.domain.usecase.DeleteContactUseCase
import ru.prorabprime.domain.usecase.DeleteObjectUseCase
import ru.prorabprime.domain.usecase.SetReceiptUseCase
import ru.prorabprime.domain.usecase.UpdateObjectUseCase
import ru.prorabprime.domain.usecase.UploadPhotoUseCase
import ru.prorabprime.testing.FakeContactsRepository
import ru.prorabprime.testing.FakeFinanceRepository
import ru.prorabprime.testing.FakeImageCompressor
import ru.prorabprime.testing.FakeMaterialsRepository
import ru.prorabprime.testing.FakeNotesRepository
import ru.prorabprime.testing.FakeObjectsRepository
import ru.prorabprime.testing.FakePhotosRepository
import ru.prorabprime.testing.FakeTasksRepository

class PilotActionsDeviceTest {
    private val objects = FakeObjectsRepository()
    private val contacts = FakeContactsRepository()
    private val finance = FakeFinanceRepository()
    private val materials = FakeMaterialsRepository()
    private val notes = FakeNotesRepository()
    private val photos = FakePhotosRepository()
    private val tasks = FakeTasksRepository()
    private val id = ObjectId("object-1")
    private val contactId = ContactId("contact-1")
    private val date = Instant.parse("2026-12-01T10:00:00Z")
    private val target = ObjectSummary(id, "параша", "Колхозников 87", ObjectStatus.PLANNED, null, null, 0, date, date)
    private val details = ObjectDetails(
        id = id,
        title = target.title,
        address = target.address,
        status = target.status,
        clientName = null,
        clientPhone = null,
        notes = null,
        coverPhotoId = null,
        contacts = persistentListOf(Contact(contactId, "Манюня", "7654321", ContactRole.OTHER)),
        photos = persistentListOf(),
        createdAt = date,
        updatedAt = date,
    )

    @Test
    fun plannerDispatchesEveryCurrentlySupportedActionOnlyAfterApproval() = runBlocking {
        withActions { actions ->
            val attachment = LocalImageRef("file:///receipt.jpg")
            val cases = listOf(
                Triple(AssistantActionKind.CREATE_OBJECT, """{"create_address":"Улица 42"}""", null),
                Triple(AssistantActionKind.EDIT_OBJECT, """{"edit_title":"Новое название"}""", null),
                Triple(AssistantActionKind.CHANGE_OBJECT_STATUS, """{"object_status":"IN_PROGRESS"}""", null),
                Triple(
                    AssistantActionKind.CREATE_TASK,
                    """{"task_title":"Проверить поставку","due_phrase":"2027-01-03"}""",
                    null,
                ),
                Triple(AssistantActionKind.ADD_JOURNAL_ENTRY, """{"journal_note":"Стены готовы"}""", null),
                Triple(AssistantActionKind.ADD_MATERIAL, """{"material_title":"Цемент"}""", null),
                Triple(AssistantActionKind.ADD_CONTACT, """{"contact_name":"Иван"}""", null),
                Triple(AssistantActionKind.ATTACH_RECEIPT, """{"receipt_total":"233.00"}""", attachment),
                Triple(AssistantActionKind.ATTACH_PHOTO, """{"attachment_kind":"photo"}""", attachment),
                Triple(
                    AssistantActionKind.ADD_PAYMENT,
                    """{"payment_amount":"500","payment_side":"CLIENT","payment_method":"CASH",""" +
                        """"payment_day":"2027-01-03"}""",
                    null,
                ),
                Triple(AssistantActionKind.ADD_EXTRA_WORK, """{"extra_title":"Крыша","extra_amount":"500"}""", null),
                Triple(AssistantActionKind.DELETE_OBJECT, """{"delete_object":true}""", null),
                Triple(AssistantActionKind.DELETE_CONTACT, """{"delete_contact":"Манюня"}""", null),
            )
            assertEquals(AssistantActionKind.entries.toSet(), cases.map { it.first }.toSet())
            val writes = cases.map { (kind, json, image) ->
                actions.plan(JSONObject(json), target, image).single().also { assertEquals(kind, it.kind) }
            }
            assertTrue(objects.created.isEmpty())
            assertTrue(objects.updated.isEmpty())
            assertTrue(objects.deleted.isEmpty())
            assertTrue(contacts.deleted.isEmpty())
            val results = saveApprovedWrites(writes, AnalyticsTracker.None)
            assertTrue(results.all { it.second == PilotSaveResult.SAVED.message })
            assertEquals(listOf(id), objects.deleted)
            assertEquals(listOf(contactId), contacts.deleted)
            assertEquals("Улица 42", objects.created.single().address)
            assertEquals("Новое название", objects.updated.first().second.title)
            assertEquals(ObjectStatus.IN_PROGRESS, objects.updated.last().second.status)
            assertEquals("Проверить поставку", tasks.added.single().title)
            assertEquals(listOf(AttachmentKind.RECEIPT, AttachmentKind.PHOTO), photos.uploadedKinds)
            assertEquals(23_300L, photos.receipts.single().second?.amountKopecks)
            assertEquals("Иван", contacts.created.single().second.name)
            assertEquals("Цемент", materials.added.single().second.title)
            assertEquals(id, notes.added.single().first)
            assertEquals(id, finance.addedPayments.single().first)
            assertEquals(id, finance.addedWorks.single().first)
        }
    }

    @Test
    fun twoToFourTurnDeletionSurvivesReopeningAndWaitsForApproval() = runBlocking {
        withActions { actions ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val directory = File(context.cacheDir, "assistant-history-${System.nanoTime()}")
            try {
                val first = requireNotNull(
                    contactDeletionReply("удали контакт из объекта параша", null, listOf(target), actions),
                )
                assertNull(JSONObject(first.first.raw).field("delete_contact"))
                val entry = PrototypeProposal(1, "удали контакт", emptyList(), first.first.raw, "", false, 0, null)
                ChatHistory(directory).save(listOf(entry.copy(pendingDeletion = first.second)))
                val restored = ChatHistory(directory).read().single().pendingDeletion
                assertNotNull(restored)
                val unsuccessfulAnswers = listOf("не знаю", "Светлана")
                val plans = (0..unsuccessfulAnswers.size).map { count ->
                    val pending = unsuccessfulAnswers.take(count).fold(restored) { previous, answer ->
                        val turn = requireNotNull(contactDeletionReply(answer, previous, listOf(target), actions))
                        assertEquals(restored, turn.second)
                        assertTrue(actions.plan(JSONObject(turn.first.raw), target, null).isEmpty())
                        turn.second
                    }
                    val resolved = requireNotNull(
                        contactDeletionReply("манюню удали", pending, listOf(target), actions),
                    )
                    assertNull(resolved.second)
                    actions.plan(JSONObject(resolved.first.raw), target, null).also { plan ->
                        assertEquals(AssistantActionKind.DELETE_CONTACT, plan.single().kind)
                    }
                }
                assertTrue(contacts.deleted.isEmpty())
                saveApprovedWrites(plans.last(), AnalyticsTracker.None)
                assertEquals(listOf(contactId), contacts.deleted)
            } finally {
                directory.deleteRecursively()
            }
        }
    }

    private suspend fun withActions(test: suspend (PilotActions) -> Unit) {
        objects.details.value = mapOf(id to details)
        val application = koinApplication {
            modules(
                module {
                    single<ObjectsRepository> { objects }
                    single<ContactsRepository> { contacts }
                    single<FinanceRepository> { finance }
                    single<MaterialsRepository> { materials }
                    single<NotesRepository> { notes }
                    single<PhotosRepository> { photos }
                    single<TasksRepository> { tasks }
                    single { CreateObjectUseCase(get()) }
                    single { UpdateObjectUseCase(get()) }
                    single { DeleteObjectUseCase(get()) }
                    single { DeleteContactUseCase(get()) }
                    single { SetReceiptUseCase(get()) }
                    single { UploadPhotoUseCase(FakeImageCompressor(), get()) }
                },
            )
        }
        try {
            test(PilotActions(application.koin))
        } finally {
            application.close()
        }
    }
}
