package ru.prorabprime.assistantprototype

import org.json.JSONObject
import ru.prorabprime.domain.model.ContactRole

internal data class ContactRequest(
    val name: String,
    val target: String?,
    val phone: String,
    val role: ContactRole,
) {
    fun toJson() = JSONObject()
        .put("object", target)
        .put(if (role == ContactRole.CLIENT) "edit_client" else "contact_name", name)
        .put(if (role == ContactRole.CLIENT) "edit_phone" else "contact_phone", phone)
}

internal fun contactRequest(request: String): ContactRequest? {
    val text = request.trim().trimEnd('.', '!', '?')
    val match = namedContact.matchEntire(text)
        ?: addContact.matchEntire(text)
        ?: addContactWithTargetFirst.matchEntire(text)
        ?: return null
    val fields = match.groups
    return ContactRequest(
        name = fields["name"]?.value.orEmpty().trim().trim('«', '»', '"'),
        target = fields["target"]?.value.orEmpty().trim().trim('«', '»', '"').takeIf { it.isNotBlank() },
        phone = fields["phone"]?.value.orEmpty().trim(),
        role = when (fields["role"]?.value.orEmpty().lowercase()) {
            "клиента", "заказчика", "контакт клиента" -> ContactRole.CLIENT
            "исполнителя" -> ContactRole.EXECUTOR
            else -> ContactRole.OTHER
        },
    )
}

internal fun contactTargetReply(text: String): String? =
    projectReply.matchEntire(text.trim().trimEnd('.', '!', '?'))?.groupValues?.get(1)?.trim('«', '»', '"', ' ')

private const val CONTACT_ROLE = "(?<role>клиента|заказчика|исполнителя|контакт)"
private const val CONTACT_PHONE =
    """ с (?:номером|нгомером)(?: (?:телефона|теелфона|тилифона))?\s*[:–-]?\s*(?<phone>\+?[\d(][\d ()-]*\d)"""

private val namedContact = Regex(
    """добавь(?:те)? (?<role>контакт(?: клиента)?) (?:в|на) """ +
        """(?:(?:объект|обхект|проект) )?(?<target>[^:]+):\s*(?<name>.+?)""" +
        CONTACT_PHONE,
    RegexOption.IGNORE_CASE,
)

private val addContactWithTargetFirst = Regex(
    """добавь(?:те)? (?:в|на) (?:(?:объект|обхект|проект) )?(?<target>.+?) $CONTACT_ROLE (?<name>.+?)""" +
        CONTACT_PHONE,
    RegexOption.IGNORE_CASE,
)

private val addContact = Regex(
    """добавь(?:те)? $CONTACT_ROLE (?<name>.+?)""" +
        """(?: (?:в|на) (?:объект|обхект|проект) (?<target>.+?))?""" +
        CONTACT_PHONE,
    RegexOption.IGNORE_CASE,
)

private val projectReply = Regex(
    """(?:(?:в|на|для) )?(?:объект(?:а)?|обхект|проект(?:а)?)\s*[:–-]?\s+(.+)""",
    RegexOption.IGNORE_CASE,
)
