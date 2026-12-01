package ru.prorabprime.assistantprototype

import org.json.JSONObject
import ru.prorabprime.domain.model.ObjectSummary

internal suspend fun contactDeletionReply(
    text: String,
    previous: PendingContactDeletion?,
    objects: List<ObjectSummary>,
    actions: PilotActions,
): Pair<ModelReply, PendingContactDeletion?>? {
    val newRequest = pendingContactDeletion(text)
    val pending = newRequest ?: previous ?: return null
    val response = if (newRequest == null) pending.contactReply(text) ?: return null else null
    val target = matchSuggestedObject(pending.target, objects)
    val contact = if (target != null && response != null) actions.resolveDeletionContact(target, response) else null
    if (target != null && response != null && contact != null) {
        val json = DeletionRequest(target.displayTitle, response).toJson()
        return ModelReply(null, json.toString(), localDeletion = true) to null
    }
    val question = if (response == null) {
        "Кого удалить из контактов объекта «${pending.target}»? Укажите имя или телефон."
    } else {
        "Не удалось однозначно найти контакт в объекте «${pending.target}». Укажите точное имя или телефон."
    }
    val json = JSONObject().put("clarification", question)
    return ModelReply(null, json.toString()) to pending
}
