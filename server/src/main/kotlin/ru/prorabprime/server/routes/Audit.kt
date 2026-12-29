package ru.prorabprime.server.routes

import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.principal
import java.util.UUID
import kotlinx.coroutines.withContext
import ru.prorabprime.server.auth.UserPrincipal
import ru.prorabprime.server.model.AuditRequest
import ru.prorabprime.server.requestId

private val platforms = setOf("android", "desktop", "web", "jvm", "wasm")
private val uuidPattern = Regex("[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}")

internal suspend fun <T> ApplicationCall.audited(operation: String, block: suspend () -> T): T {
    val actor = checkNotNull(principal<UserPrincipal>()).token
    val headers = request.headers
    val audit = AuditRequest(
        actor,
        headers["X-Client-Platform"]?.lowercase()?.takeIf { it in platforms },
        headers["X-Client-Instance"]?.takeIf(uuidPattern::matches)?.let(UUID::fromString),
        requestId,
    )
    application.environment.log.info(
        "Audit request={} operation={} actor={} tokenId={} source={}",
        audit.requestId,
        operation,
        actor.owner,
        actor.tokenId,
        actor.source,
    )
    return withContext(audit) { block() }
}
