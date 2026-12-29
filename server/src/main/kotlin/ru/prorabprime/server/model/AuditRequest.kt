package ru.prorabprime.server.model

import java.util.UUID
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

internal class AuditRequest(
    val actor: AuthenticatedToken,
    val platform: String?,
    val instance: UUID?,
    val requestId: UUID = UUID.randomUUID(),
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<AuditRequest>
}
