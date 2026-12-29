package ru.prorabprime.server

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.google.common.truth.Truth.assertThat
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.server.routing.get
import java.util.UUID
import org.junit.Test
import org.slf4j.LoggerFactory

class RequestLoggingTest {
    @Test
    fun `requests log safe fields and ignore caller provided ids`() {
        val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
        val events = ListAppender<ILoggingEvent>().apply { start() }
        root.addAppender(events)
        try {
            testServer(extraRoutes = { get("/api/crash") { error("private-message") } }) { client ->
                val denied = client.get("/api/objects/private-id?token=private-query") {
                    bearerAuth("private-token")
                    header("X-Request-ID", "private-header")
                }
                val failed = client.get("/api/crash?q=private-query")
                val logs = events.list.joinToString("\n") { "${it.formattedMessage} ${it.throwableProxy?.message}" }
                assertThat(logs).doesNotContain("private-")
                val id = UUID.fromString(denied.headers["X-Request-ID"])
                val other = UUID.fromString(failed.headers["X-Request-ID"])
                assertThat(id).isNotEqualTo(other)
                assertThat(logs).contains("request=$id status=401 method=GET path=/api/objects/* auth_failure=true")
                assertThat(logs).contains("request=$other status=500 method=GET path=/api/*")
            }
        } finally {
            root.detachAppender(events)
            events.stop()
        }
    }
}
