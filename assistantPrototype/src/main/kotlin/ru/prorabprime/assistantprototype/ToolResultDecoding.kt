package ru.prorabprime.assistantprototype

internal fun decodeToolResult(response: Map<String, Any?>): AssistantResult? = runCatching {
    val result = response["result"] as Map<*, *>
    val rows = (result["rows"] as List<*>).map { value ->
        val row = value as Map<*, *>
        AssistantRow(row["id"] as String, row["title"] as String, row["detail"] as String)
    }
    AssistantResult(rows, result["message"] as String, result["objectId"] as String, result["newPhone"] as String)
}.getOrNull()
