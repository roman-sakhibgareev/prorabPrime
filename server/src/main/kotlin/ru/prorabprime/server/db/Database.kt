package ru.prorabprime.server.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import javax.sql.DataSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.core.TextColumnType
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import ru.prorabprime.server.config.DatabaseConfig
import ru.prorabprime.server.model.AuditRequest

private const val MAX_POOL_SIZE = 5

fun createDataSource(config: DatabaseConfig): HikariDataSource = HikariDataSource(
    HikariConfig().apply {
        jdbcUrl = config.url
        username = config.user
        password = config.password
        maximumPoolSize = MAX_POOL_SIZE
    },
)

/** Brings the schema up to date. Runs before anything touches the database. */
fun migrate(dataSource: DataSource) {
    Flyway.configure()
        .dataSource(dataSource)
        .load()
        .migrate()
}

/**
 * Makes several repository calls one atomic unit. Services depend on this, not on Exposed, so
 * they stay testable with fakes.
 */
interface Transactor {
    suspend fun <T> inTransaction(block: suspend () -> T): T
}

/**
 * Runs database work off the caller's thread: JDBC blocks. Exposed's `suspendTransaction`
 * takes no context (its `newSuspendedTransaction` did, and is deprecated), hence `withContext`.
 *
 * A [query] inside [inTransaction] joins the outer transaction instead of opening its own
 * (Exposed's default with nested transactions off), so it commits or rolls back with it.
 */
class DbExecutor(
    private val database: Database,
    private val dispatcher: CoroutineDispatcher,
) : Transactor {
    suspend fun <T> query(block: suspend JdbcTransaction.() -> T): T = withContext(dispatcher) {
        val audit = currentCoroutineContext()[AuditRequest]
        suspendTransaction(database) {
            if (audit != null) bindAudit(audit)
            block()
        }
    }

    override suspend fun <T> inTransaction(block: suspend () -> T): T = query { block() }
}

// Transaction-local settings cannot follow a pooled connection into the next request.
private fun JdbcTransaction.bindAudit(audit: AuditRequest) {
    val values = listOf(
        audit.actor.owner.toString(),
        audit.actor.tokenId.toString(),
        audit.actor.source.name,
        audit.requestId.toString(),
        audit.platform.orEmpty(),
        audit.instance?.toString().orEmpty(),
    )
    exec(
        "SELECT set_config('prorab.actor', ?, true), set_config('prorab.token_id', ?, true), " +
            "set_config('prorab.source', ?, true), set_config('prorab.request_id', ?, true), " +
            "set_config('prorab.platform', ?, true), set_config('prorab.instance', ?, true)",
        values.map { TextColumnType() to it },
    )
}
