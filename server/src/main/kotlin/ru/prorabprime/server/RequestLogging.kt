package ru.prorabprime.server

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.hooks.ResponseSent
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.util.AttributeKey
import java.util.UUID

private val RequestId = AttributeKey<UUID>("ServerRequestId")
internal val ApplicationCall.requestId: UUID get() = attributes[RequestId]

private val methods = setOf("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
private val resources = setOf(
    "objects", "contacts", "payments", "materials", "tasks", "notes", "photos", "geocode", "trash", "account",
)

internal val RequestLogging = createApplicationPlugin("RequestLogging") {
    onCall { call ->
        call.attributes.put(RequestId, UUID.randomUUID())
        call.response.header("X-Request-ID", call.requestId.toString())
    }
    on(ResponseSent) { call ->
        val status = call.response.status()
        val method = call.request.httpMethod.value.takeIf { it in methods } ?: "OTHER"
        val path = safePath(call.request.path())
        val failure = if (status == HttpStatusCode.Unauthorized) " auth_failure=true" else ""
        call.application.environment.log.info(
            "request=${call.requestId} status=${status?.value} method=$method path=$path$failure",
        )
    }
}

private fun safePath(path: String): String {
    if (path == "/health") return path
    if (!path.startsWith("/api/")) return "/*"
    val resource = path.removePrefix("/api/").substringBefore('/')
    return when {
        resource !in resources -> "/api/*"
        path == "/api/$resource" -> path
        else -> "/api/$resource/*"
    }
}
