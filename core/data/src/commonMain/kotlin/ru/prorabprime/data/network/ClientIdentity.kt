package ru.prorabprime.data.network

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.prorabprime.data.local.RandomIds

private val UUID_V4 = Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")

class ClientIdentity(
    val platform: String,
    private val read: suspend () -> String?,
    private val save: suspend (String) -> Unit,
) {
    private val mutex = Mutex()
    private var cached: String? = null

    internal suspend fun instance(): String = mutex.withLock {
        cached?.let { return@withLock it }
        val instance = read()?.takeIf(UUID_V4::matches) ?: RandomIds.next().also { save(it) }
        cached = instance
        instance
    }
}
