package ru.prorabprime.assistantprototype

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.prorabprime.domain.AnalyticsTracker
import ru.prorabprime.domain.model.AnalyticsEvent
import ru.prorabprime.domain.model.AssistantActionKind

class ApprovedWritesTest {
    @Test
    fun eachSupportedActionReportsOnceAfterASuccessfulApprovedSave() = runBlocking {
        val events = RecordingAnalytics()
        val saved = mutableListOf<AssistantActionKind>()
        val offered = AssistantActionKind.entries.map { kind ->
            PilotWrite(kind.name, "", kind) {
                saved += kind
                PilotSaveResult.SAVED
            }
        }
        assertTrue(saved.isEmpty())
        assertTrue(events.events.isEmpty())

        offered.forEach { write ->
            assertEquals(
                listOf(write.title to PilotSaveResult.SAVED.message),
                saveApprovedWrites(listOf(write), events),
            )
        }

        assertEquals(AssistantActionKind.entries, saved)
        assertEquals(AssistantActionKind.entries.map(AnalyticsEvent::AssistantActionPerformed), events.events)
    }

    @Test
    fun uncheckedAndUnsuccessfulActionsDoNotCount() = runBlocking {
        val events = RecordingAnalytics()
        val offered = listOf(
            PilotWrite("unchecked", "", AssistantActionKind.DELETE_OBJECT) { error("Unapproved write ran") },
            PilotWrite("failed", "", AssistantActionKind.DELETE_CONTACT) { PilotSaveResult.FAILED },
            PilotWrite("rejected", "", AssistantActionKind.CREATE_TASK) { PilotSaveResult.REJECTED },
            PilotWrite("partial", "", AssistantActionKind.ATTACH_RECEIPT) { PilotSaveResult.PARTIAL },
            PilotWrite("interrupted", "", AssistantActionKind.ADD_PAYMENT) { error("Write interrupted") },
        )

        val outcomes = saveApprovedWrites(offered.drop(1), events)

        assertEquals(offered.drop(1).map(PilotWrite::title), outcomes.map { it.first })
        assertTrue(events.events.isEmpty())
    }

    private class RecordingAnalytics : AnalyticsTracker {
        val events = mutableListOf<AnalyticsEvent>()

        override fun track(event: AnalyticsEvent) {
            events += event
        }
    }
}
