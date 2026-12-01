package ru.prorabprime.assistantprototype

import org.json.JSONObject
import ru.prorabprime.domain.model.LocalImageRef

private fun attachmentAction(raw: String, isPdf: Boolean): JSONObject {
    val parsed = parseProposal(raw.replace(unquotedDecimal, "\$1\"\$2.\$3\""))
    val fields = parsed?.optJSONObject("object") ?: parsed
    val amount = fields?.field("receipt_total")?.let(::receiptAmount)
    val kind = fields?.field("kind")?.lowercase()
    val result = JSONObject()
    when {
        kind == "receipt" || amount != null -> result.put("attachment_kind", "receipt")
        kind == "photo" -> result.put("attachment_kind", "photo")
        isPdf -> result.put("attachment_kind", "receipt")
        else -> result.put("attachment_kind", "photo")
    }
    return result
        .put("receipt_total", amount)
        .put("purchased_on", fields?.field("purchased_on"))
        .put("receipt_merchant", fields?.field("merchant"))
}

internal fun receiptAmount(value: String): String? {
    val amount = value.trim().replace(rubleSuffix, "").trim()
    return amount.takeIf { it.toKopecks() != null }
}

private val rubleSuffix = Regex("""(?:₽|руб(?:\.|лей|ля)?|RUB)$""", RegexOption.IGNORE_CASE)

private val unquotedDecimal = Regex("""("receipt_total"\s*:\s*)(\d+),(\d{2})(?=\s*[,}])""")

internal fun attachmentObjectName(request: String): String? = attachmentTarget
    .matchEntire(request.trim().trimEnd('.', '!', '?'))?.groupValues?.get(1)?.trim()

private val attachmentTarget = Regex(
    """(?:(?:это|eto)\s+)?(?:чек|фото|квитанция|receipt|check|photo)\s+(?:для|на|к|dlya|for)\s+(.+)""",
    RegexOption.IGNORE_CASE,
)

internal fun objectNameKey(value: String): String = buildString {
    value.lowercase().filter(Char::isLetterOrDigit).forEach { append(transliterated[it] ?: it.toString()) }
}

private val transliterated = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя"
    .asIterable()
    .zip("a b v g d e e zh z i y k l m n o p r s t u f kh ts ch sh shch _ y _ e yu ya".split(" "))
    .toMap()

internal fun buildAttachmentProposal(
    id: Long,
    request: String,
    reply: ModelReply,
    seconds: Long,
    attachment: LocalImageRef,
    isPdf: Boolean,
): PrototypeProposal {
    val action = attachmentAction(reply.raw, isPdf)
    return PrototypeProposal(
        id = id,
        request = request,
        details = attachmentDetails(action),
        raw = reply.raw,
        actionJson = action.toString(),
        canReview = true,
        seconds = seconds,
        attachment = attachment,
    )
}

internal fun attachmentDetails(action: JSONObject, objectName: String? = null): List<Pair<String, String>> = buildList {
    val receipt = action.field("attachment_kind") == "receipt"
    add("Вложение" to if (receipt) "Чек или подтверждение оплаты" else "Фото")
    if (receipt) {
        action.field("receipt_merchant")?.let { add("Получатель или продавец" to it) }
        add("Сумма" to (action.field("receipt_total")?.let { "$it ₽" } ?: "Не распознана"))
        action.field("purchased_on")?.let { add("Дата" to it) }
    }
    if (objectName == null) {
        add("К какому объекту относится файл?" to "Выберите объект из списка или напишите его название.")
    } else {
        add("Объект" to objectName)
    }
}
