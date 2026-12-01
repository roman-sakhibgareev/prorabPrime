package ru.prorabprime.assistantprototype

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.koin.core.Koin
import ru.prorabprime.domain.model.AssistantActionKind
import ru.prorabprime.domain.model.AttachmentKind
import ru.prorabprime.domain.model.ContactDraft
import ru.prorabprime.domain.model.ContactRole
import ru.prorabprime.domain.model.ExtraWorkDraft
import ru.prorabprime.domain.model.LocalDay
import ru.prorabprime.domain.model.LocalImageRef
import ru.prorabprime.domain.model.MaterialDraft
import ru.prorabprime.domain.model.NoteDraft
import ru.prorabprime.domain.model.ObjectDraft
import ru.prorabprime.domain.model.ObjectQuery
import ru.prorabprime.domain.model.ObjectStatus
import ru.prorabprime.domain.model.ObjectSummary
import ru.prorabprime.domain.model.PaymentDraft
import ru.prorabprime.domain.model.PaymentMethod
import ru.prorabprime.domain.model.PaymentSide
import ru.prorabprime.domain.model.TaskDraft
import ru.prorabprime.domain.repository.ContactsRepository
import ru.prorabprime.domain.repository.FinanceRepository
import ru.prorabprime.domain.repository.MaterialsRepository
import ru.prorabprime.domain.repository.NotesRepository
import ru.prorabprime.domain.repository.ObjectsRepository
import ru.prorabprime.domain.repository.SettingsRepository
import ru.prorabprime.domain.repository.TasksRepository
import ru.prorabprime.domain.usecase.ApplyAssistantActionUseCase
import ru.prorabprime.domain.usecase.AssistantAction
import ru.prorabprime.domain.usecase.AssistantActionOutcome
import ru.prorabprime.domain.usecase.ChangeObjectStatusUseCase
import ru.prorabprime.domain.usecase.CreateObjectUseCase
import ru.prorabprime.domain.usecase.DeleteContactUseCase
import ru.prorabprime.domain.usecase.DeleteObjectUseCase
import ru.prorabprime.domain.usecase.UpdateObjectUseCase
import ru.prorabprime.domain.usecase.UploadPhotoUseCase

internal data class PilotWrite(
    val title: String,
    val details: String,
    val kind: AssistantActionKind,
    val save: suspend () -> PilotSaveResult,
)

internal enum class PilotSaveResult(
    val message: String,
) {
    SAVED("Сохранено на устройстве · ожидает синхронизации"),
    REJECTED("Проверьте данные"),
    FAILED("Не удалось сохранить"),
    PARTIAL("Запись могла сохраниться частично. Проверьте объект."),
    INTERRUPTED("Операция прервана. Проверьте данные перед повтором."),
}

internal class PilotActions(
    private val koin: Koin,
) {
    private val settings get() = koin.get<SettingsRepository>()
    private val objects get() = koin.get<ObjectsRepository>()

    fun accountSettings() = settings.serverSettings

    fun observeObjects(): Flow<Result<List<ObjectSummary>>> = objects.observeObjects(ObjectQuery())

    suspend fun refreshObjects() = objects.refresh()

    suspend fun plan(
        json: JSONObject,
        target: ObjectSummary?,
        attachment: LocalImageRef?,
    ): List<PilotWrite> = buildList {
        if (json.optBoolean("delete_object") || json.field("delete_contact") != null) {
            target?.let { deletionWrite(json, it) }?.let(::add)
            return@buildList
        }
        val address = json.field("create_address")
        if (address != null) {
            val draft = ObjectDraft(title = json.field("create_title"), address = address)
            addWrite(
                "Создать объект",
                listOfNotNull(draft.title, address).joinToString("\n"),
                AssistantActionKind.CREATE_OBJECT,
            ) {
                koin.get<CreateObjectUseCase>()(draft).resultMessage()
            }
        }
        val task = json.field("task_title")
        val day = taskDay(json.field("due_phrase"))
        val time = json.field("task_time")
        val minutes = time?.let(::taskMinutes)
        val validTime = time == null || minutes != null
        val canSchedule = (json.field("object") == null || target != null) && validTime
        if (task != null && day != null && canSchedule) {
            val draft = TaskDraft(title = task, day = day, remindAtMinutes = minutes, objectId = target?.id)
            val details = listOfNotNull(task, day.format(), time, target?.displayTitle).joinToString("\n")
            addWrite(
                "Создать задачу",
                details,
                AssistantActionKind.CREATE_TASK,
            ) {
                apply(AssistantAction.AddCalendarTask(draft))
            }
        }
        if (target != null) {
            addAll(objectWrites(json, target, attachment))
            addAll(financeWrites(json, target))
        }
    }

    private suspend fun deletionWrite(json: JSONObject, target: ObjectSummary): PilotWrite? {
        if (json.optBoolean("delete_object")) {
            return PilotWrite(
                "Удалить объект",
                target.displayTitle,
                AssistantActionKind.DELETE_OBJECT,
            ) {
                koin.get<DeleteObjectUseCase>()(target.id).resultMessage()
            }
        }
        val name = json.field("delete_contact") ?: return null
        val contact = resolveDeletionContact(target, name) ?: return null
        val details = listOfNotNull(contact.name, contact.phone, target.displayTitle).joinToString("\n")
        return PilotWrite(
            "Удалить контакт",
            details,
            AssistantActionKind.DELETE_CONTACT,
        ) {
            koin.get<DeleteContactUseCase>()(contact.id).resultMessage()
        }
    }

    suspend fun resolveDeletionContact(target: ObjectSummary, answer: String) =
        objects.observeObject(target.id).first().getOrNull()?.contacts?.let { contacts ->
            matchDeletionContact(answer, contacts, { it.name }, { it.phone })
        }

    private fun objectWrites(
        json: JSONObject,
        target: ObjectSummary,
        attachment: LocalImageRef?,
    ): List<PilotWrite> = buildList {
        json.field("journal_note")?.let { note ->
            addWrite(
                "Добавить запись в журнал",
                note,
                AssistantActionKind.ADD_JOURNAL_ENTRY,
            ) {
                apply(AssistantAction.AddJournalEntry(target.id, NoteDraft(note)))
            }
        }
        json.field("object_status")?.let { value ->
            ObjectStatus.entries.find { it.name == value }?.let { status ->
                addWrite(
                    "Изменить статус объекта",
                    "${target.status.label()} → ${status.label()}",
                    AssistantActionKind.CHANGE_OBJECT_STATUS,
                ) {
                    ChangeObjectStatusUseCase(objects)(target.id, status).resultMessage()
                }
            }
        }
        objectEdit(json, target)?.let(::add)
        json.field("material_title")?.let { title ->
            val draft = MaterialDraft(title).normalized()
            if (draft.validate().isEmpty()) {
                addWrite(
                    "Добавить материал",
                    draft.title,
                    AssistantActionKind.ADD_MATERIAL,
                ) {
                    koin.get<MaterialsRepository>().add(target.id, draft).resultMessage()
                }
            }
        }
        json.field("contact_name")?.let { name ->
            val draft = ContactDraft(name, json.field("contact_phone"), ContactRole.OTHER).normalized()
            if (draft.validate().isEmpty()) {
                val details = listOfNotNull(draft.name, draft.phone).joinToString("\n")
                addWrite(
                    "Добавить контакт",
                    details,
                    AssistantActionKind.ADD_CONTACT,
                ) {
                    koin.get<ContactsRepository>().create(target.id, draft).resultMessage()
                }
            }
        }
        if (attachment != null) addAll(attachmentWrites(json, target, attachment))
    }

    private fun attachmentWrites(
        json: JSONObject,
        target: ObjectSummary,
        attachment: LocalImageRef,
    ): List<PilotWrite> = buildList {
        val amount = json.field("receipt_total")?.toKopecks()
        val date = LocalDay.parseIso(json.field("purchased_on").orEmpty())
        when {
            amount != null -> {
                val details = listOfNotNull(json.field("receipt_total"), date?.format()).joinToString(" · ")
                addWrite(
                    "Прикрепить чек",
                    details,
                    AssistantActionKind.ATTACH_RECEIPT,
                ) {
                    apply(AssistantAction.AttachReceipt(target.id, attachment, amount, date))
                }
            }

            json.field("attachment_kind") == "receipt" -> addWrite(
                "Прикрепить чек",
                "Сумма не указана",
                AssistantActionKind.ATTACH_RECEIPT,
            ) {
                koin.get<UploadPhotoUseCase>()(target.id, attachment, AttachmentKind.RECEIPT).resultMessage()
            }

            json.field("attachment_kind") == "photo" -> addWrite(
                "Прикрепить фото",
                "Выбранное изображение",
                AssistantActionKind.ATTACH_PHOTO,
            ) {
                koin.get<UploadPhotoUseCase>()(target.id, attachment, AttachmentKind.PHOTO).resultMessage()
            }
        }
    }

    private fun objectEdit(json: JSONObject, target: ObjectSummary): PilotWrite? {
        val title = json.field("edit_title")
        val address = json.field("edit_address")
        val client = json.field("edit_client")
        val phone = json.field("edit_phone")
        val notes = json.field("edit_notes")
        val values = listOfNotNull(
            title?.let { "Название: $it" },
            address?.let { "Адрес: $it" },
            client?.let { "Клиент: $it" },
            phone?.let { "Телефон: $it" },
            notes?.let { "Заметки объекта: $it" },
        )
        if (values.isEmpty()) return null
        return PilotWrite(
            "Изменить данные объекта",
            values.joinToString("\n"),
            AssistantActionKind.EDIT_OBJECT,
        ) {
            val current = objects.observeObject(target.id).first().getOrThrow()
            val draft = ObjectDraft(
                title = title ?: current.title,
                address = address ?: current.address,
                status = current.status,
                clientName = client ?: current.clientName,
                clientPhone = phone ?: current.clientPhone,
                notes = notes ?: current.notes,
                chatLink = current.chatLink,
                point = current.point.takeIf { address == null || address == current.address },
            )
            koin.get<UpdateObjectUseCase>()(target.id, draft).resultMessage()
        }
    }

    private fun financeWrites(json: JSONObject, target: ObjectSummary): List<PilotWrite> = buildList {
        val side = PaymentSide.entries.find { it.name == json.field("payment_side") }
        val method = PaymentMethod.entries.find { it.name == json.field("payment_method") }
        val payment = json.field("payment_amount")
        val paidOn = taskDay(json.field("payment_day"))
        val methodAndSide = method?.let { chosen -> side?.let { chosen to it } }
        if (methodAndSide != null && payment != null && paidOn != null) {
            val (paymentMethod, paymentSide) = methodAndSide
            val draft = PaymentDraft(paymentSide, payment.toKopecks(), paymentMethod, paidOn)
            if (draft.validate().isEmpty()) {
                val direction = if (paymentSide == PaymentSide.CLIENT) "От клиента" else "Бригаде"
                val methodLabel = paymentMethod.label()
                addWrite(
                    "Добавить платёж",
                    "$direction · $payment ₽ · $methodLabel · ${paidOn.format()}",
                    AssistantActionKind.ADD_PAYMENT,
                ) {
                    koin.get<FinanceRepository>().addPayment(target.id, draft).resultMessage()
                }
            }
        }
        val extraTitle = json.field("extra_title")
        val extraAmount = json.field("extra_amount")
        if (extraTitle != null && extraAmount != null) {
            val draft = ExtraWorkDraft(extraTitle, extraAmount.toKopecks()).normalized()
            if (draft.validate().isEmpty()) {
                addWrite(
                    "Добавить допработу",
                    "${draft.title} · $extraAmount ₽ · Не согласовано",
                    AssistantActionKind.ADD_EXTRA_WORK,
                ) {
                    koin.get<FinanceRepository>().addExtraWork(target.id, draft).resultMessage()
                }
            }
        }
    }

    private suspend fun apply(action: AssistantAction): PilotSaveResult {
        val useCase = ApplyAssistantActionUseCase(
            koin.get<NotesRepository>(),
            koin.get<TasksRepository>(),
            koin.get(),
            koin.get(),
        )
        return when (useCase(action)) {
            AssistantActionOutcome.Saved -> PilotSaveResult.SAVED
            is AssistantActionOutcome.Rejected -> PilotSaveResult.REJECTED
            is AssistantActionOutcome.Failed -> PilotSaveResult.PARTIAL
        }
    }
}

private fun MutableList<PilotWrite>.addWrite(
    title: String,
    details: String,
    kind: AssistantActionKind,
    save: suspend () -> PilotSaveResult,
) {
    add(PilotWrite(title, details, kind, save))
}

private fun Result<*>.resultMessage() = if (isSuccess) PilotSaveResult.SAVED else PilotSaveResult.FAILED

internal fun JSONObject.field(key: String): String? = when (val value: Any? = opt(key)) {
    is String -> value.trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    is Number, is Boolean -> value.toString()
    else -> null
}

internal fun taskDay(phrase: String?): LocalDay? {
    val today = LocalDay(LocalDate.now().toEpochDay().toInt())
    return when (val value = phrase?.lowercase()) {
        "сегодня", "today" -> today
        "завтра", "tomorrow" -> today.plusDays(1)
        "послезавтра" -> today.plusDays(2)
        else -> LocalDay.parseIso(value.orEmpty())
    }
}

internal fun taskMinutes(value: String): Int? {
    if (!value.matches(Regex("""(?:[01]\d|2[0-3]):[0-5]\d"""))) return null
    return java.time.LocalTime.parse(value).toSecondOfDay() / SECONDS_PER_MINUTE
}

internal fun String.toKopecks(): Long? = replace(" ", "").replace('\u00A0', ' ').replace(" ", "")
    .replace(',', '.').toBigDecimalOrNull()?.movePointRight(2)?.let {
        runCatching { it.longValueExact() }.getOrNull()?.takeIf { amount -> amount > 0 }
    }

internal fun ObjectStatus.label() = when (this) {
    ObjectStatus.PLANNED -> "Запланирован"
    ObjectStatus.IN_PROGRESS -> "В работе"
    ObjectStatus.DONE -> "Завершён"
    ObjectStatus.PAUSED -> "На паузе"
}

private fun PaymentMethod.label() = when (this) {
    PaymentMethod.CASH -> "Наличные"
    PaymentMethod.TRANSFER -> "Перевод"
    PaymentMethod.CARD -> "Карта"
    PaymentMethod.OTHER -> "Другой способ"
}

private const val SECONDS_PER_MINUTE = 60
