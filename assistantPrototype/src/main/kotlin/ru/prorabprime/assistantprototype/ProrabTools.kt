package ru.prorabprime.assistantprototype

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionAccessLevel
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.ExperimentalAppFunctionsApi
import androidx.appfunctions.metadata.AppFunctionMetadata
import kotlinx.coroutines.flow.first
import org.koin.core.context.GlobalContext
import ru.prorabprime.domain.model.ContactDraft
import ru.prorabprime.domain.model.ObjectId
import ru.prorabprime.domain.model.ObjectQuery
import ru.prorabprime.domain.repository.ContactsRepository
import ru.prorabprime.domain.repository.ObjectsRepository

/**
 * A matching object or contact.
 * @property id Exact ID used to select this row.
 * @property title Display name.
 * @property detail Address for an object, or current phone for a contact.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantRow(
    val id: String,
    val title: String,
    val detail: String,
)

/**
 * The result of querying in-app data or preparing a phone change.
 * @property rows Matching rows, ordered as displayed to the user.
 * @property message Status or explanation to show to the user.
 * @property objectId Object ID resolved for a contact request.
 * @property newPhone Proposed phone number when preparing a change.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantResult(
    val rows: List<AssistantRow>,
    val message: String,
    val objectId: String,
    val newPhone: String,
)

@OptIn(ExperimentalAppFunctionsApi::class)
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
@AppFunctionServiceEntryPoint(
    serviceName = "ProrabAppFunctionService",
    appFunctionXmlFileName = "prorab_app_functions",
)
abstract class ProrabTools : AppFunctionService() {
    /**
     * Search objects by name or address. Return all matches up to ten in display order.
     * @param query Object name, address, or a distinctive fragment.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    @AppFunctionAccessLevel(level = AppFunctionMetadata.ACCESS_LEVEL_SELF, isCompatEnforcementEnabled = true)
    suspend fun searchObjects(query: String): AssistantResult = assistantData().search(query)

    /**
     * List contacts of an object. Search objects first if its exact ID is unknown.
     * @param objectId Exact object ID from searchObjects.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    @AppFunctionAccessLevel(level = AppFunctionMetadata.ACCESS_LEVEL_SELF, isCompatEnforcementEnabled = true)
    suspend fun listContacts(objectId: String): AssistantResult = assistantData().contacts(objectId)

    /**
     * Prepare a phone change for review. The user must confirm the draft in the app.
     * @param objectId Exact object ID from searchObjects.
     * @param contact Contact name or exact ID from listContacts. For ordinal references use the corresponding ID.
     * @param newPhone New phone number copied from the user's request.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    @AppFunctionAccessLevel(level = AppFunctionMetadata.ACCESS_LEVEL_SELF, isCompatEnforcementEnabled = true)
    suspend fun draftPhoneChange(
        objectId: String,
        contact: String,
        newPhone: String,
    ): AssistantResult = assistantData().draft(objectId, contact, newPhone)
}

internal fun assistantData(): AssistantData = GlobalContext.get().let { AssistantData(it.get(), it.get()) }

private const val MAX_OBJECT_QUERY_LENGTH = 240
private const val MAX_OBJECT_MATCHES = 10

internal class AssistantData(
    private val objects: ObjectsRepository,
    private val contacts: ContactsRepository,
) {
    suspend fun search(query: String): AssistantResult {
        require(query.isNotBlank() && query.length <= MAX_OBJECT_QUERY_LENGTH) { "Укажите название или адрес объекта." }
        val matches = objects.observeObjects(ObjectQuery(search = query.trim())).first().getOrThrow()
        val rows = matches.take(MAX_OBJECT_MATCHES).map { AssistantRow(it.id.value, it.displayTitle, it.address) }
        val message = when {
            rows.isEmpty() -> "Объекты не найдены."
            matches.size > rows.size -> "Показаны первые 10 объектов. Уточните адрес или название."
            rows.size > 1 -> "Выберите объект."
            else -> ""
        }
        return AssistantResult(rows, message, "", "")
    }

    suspend fun contacts(objectId: String): AssistantResult {
        val rows = objectContacts(objectId).map { AssistantRow(it.id.value, it.name, it.phone.orEmpty()) }
        return AssistantResult(rows, if (rows.isEmpty()) "Контактов нет." else "", objectId, "")
    }

    suspend fun draft(
        objectId: String,
        selector: String,
        newPhone: String,
    ): AssistantResult {
        require(newPhone.isNotBlank() && newPhone.length <= ContactDraft.MAX_PHONE) { "Укажите новый номер." }
        require(selector.isNotBlank()) { "Укажите контакт." }
        val all = objectContacts(objectId)
        val rows = all.filter { it.id.value == selector }.ifEmpty {
            all.filter { it.name.contains(selector.trim(), ignoreCase = true) }
        }.map { AssistantRow(it.id.value, it.name, it.phone.orEmpty()) }
        val message = when (rows.size) {
            0 -> "Контакт не найден."
            1 -> ""
            else -> "Выберите контакт."
        }
        return AssistantResult(rows, message, objectId, newPhone.trim())
    }

    suspend fun save(
        objectId: String,
        row: AssistantRow,
        newPhone: String,
    ) {
        val current = objectContacts(objectId).singleOrNull { it.id.value == row.id }
        require(current != null && current.phone.orEmpty() == row.detail) { "Контакт изменился. Повторите запрос." }
        val draft = ContactDraft(current.name, newPhone, current.role).normalized()
        require(!draft.phone.isNullOrBlank() && draft.validate().isEmpty()) { "Проверьте номер телефона." }
        contacts.update(current.id, draft).getOrThrow()
    }

    private suspend fun objectContacts(objectId: String) =
        objects.observeObject(ObjectId(objectId)).first().getOrThrow().contacts
}
