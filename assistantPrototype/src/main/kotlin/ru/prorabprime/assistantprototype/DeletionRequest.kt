package ru.prorabprime.assistantprototype

import org.json.JSONObject

internal data class DeletionRequest(
    val target: String,
    val contact: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().put("object", target).apply {
        if (contact == null) put("delete_object", true) else put("delete_contact", contact)
    }
}

internal fun parseDeletion(text: String): DeletionRequest? {
    val request = text.trim().trimEnd('.', '!', '?')
    return contactDeletion.matchEntire(request)?.destructured?.let { (target, contact) ->
        DeletionRequest(target.unquote(), contact.unquote())
    } ?: objectDeletion.matchEntire(request)?.destructured?.let { (target) ->
        DeletionRequest(target.unquote())
    }
}

private fun String.unquote(): String = trim().trim('«', '»', '"').trim()

private val objectDeletion = Regex("""удали(?:те)? (?:объект|обхект|проект)\s+(.+)""", RegexOption.IGNORE_CASE)
private val contactDeletion = Regex(
    """удали(?:те)? из (?:объекта|обхекта|проекта)\s+(.+?)\s+контакт\s+(.+)""",
    RegexOption.IGNORE_CASE,
)
