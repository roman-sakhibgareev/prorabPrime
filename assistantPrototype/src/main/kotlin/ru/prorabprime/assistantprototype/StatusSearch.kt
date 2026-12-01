package ru.prorabprime.assistantprototype

import ru.prorabprime.domain.model.ObjectStatus

internal fun statusSearch(request: String): ObjectStatus? {
    val normalized = request.lowercase().trim().trimEnd('.', '?', '!').replace(Regex("""\s+"""), " ")
    val status = statusRequest.matchEntire(normalized)?.groupValues?.get(1) ?: return null
    return when (status) {
        "в работе" -> ObjectStatus.IN_PROGRESS
        "на паузе" -> ObjectStatus.PAUSED
        "завершён", "завершен", "завершены", "завершёны" -> ObjectStatus.DONE
        "запланирован", "запланированы" -> ObjectStatus.PLANNED
        else -> null
    }
}

private val statusRequest = Regex(
    "(?:найди|покажи|выведи)(?: список)?(?: всех?| всеъ)? объект(?:ы|ов)" +
        "(?:,? котор(?:ые|ый) (?:сейчас )?наход(?:ятся|ится)| со статусом)?[ :«„\"-]+" +
        "(в работе|на паузе|заверш[её]н(?:ы)?|запланирован(?:ы)?)[»“\"]?",
)
