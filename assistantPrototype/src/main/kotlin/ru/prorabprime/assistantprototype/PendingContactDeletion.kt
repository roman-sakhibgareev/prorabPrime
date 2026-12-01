package ru.prorabprime.assistantprototype

internal data class PendingContactDeletion(
    val target: String,
) {
    fun contactReply(text: String): String? {
        val answer = text.trim().trimEnd('.', '!', '?')
        if (newRequestVerb.containsMatchIn(answer) || parseDeletion(answer) != null) return null
        return answer.replace(deleteVerb, "").trim().takeIf { it.isNotBlank() }
    }
}

internal fun pendingContactDeletion(text: String): PendingContactDeletion? =
    missingContact.matchEntire(text.trim().trimEnd('.', '!', '?'))?.groupValues?.get(1)
        ?.trim()?.trim('«', '»', '"')?.trim()?.takeIf(String::isNotEmpty)?.let(::PendingContactDeletion)

internal fun <T> matchDeletionContact(
    answer: String?,
    contacts: List<T>,
    name: (T) -> String,
    phone: (T) -> String?,
): T? {
    val query = answer?.trim()?.lowercase() ?: return null
    if (phoneQuery.matches(query)) {
        return contacts.singleOrNull { phone(it)?.filter(Char::isDigit) == query.filter(Char::isDigit) }
    }
    val exact = contacts.filter { name(it).trim().equals(query, ignoreCase = true) }
    if (exact.isNotEmpty()) return exact.singleOrNull()
    val nominative = when {
        query.endsWith('ю') -> query.dropLast(1) + "я"
        query.endsWith('у') -> query.dropLast(1) + "а"
        else -> return null
    }
    return contacts.singleOrNull { name(it).trim().equals(nominative, ignoreCase = true) }
}

private val deleteVerb = Regex("""^(?:удали|удалите)\s+|\s+(?:удали|удалите)$""", RegexOption.IGNORE_CASE)
private val newRequestVerb = Regex(
    """^(?:добавь|создай|измени|найди|покажи|выведи|поставь)\b""",
    RegexOption.IGNORE_CASE,
)
private val phoneQuery = Regex("""[+\d() -]*\d[+\d() -]*""")
private val missingContact = Regex(
    """удали(?:те)?\s+контакт\s+из\s+(?:объекта|обхекта|проекта)\s+(.+)""",
    RegexOption.IGNORE_CASE,
)
