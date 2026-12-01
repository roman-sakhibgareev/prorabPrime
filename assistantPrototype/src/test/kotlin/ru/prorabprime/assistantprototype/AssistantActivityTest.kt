package ru.prorabprime.assistantprototype

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantActivityTest {
    @Test
    fun keepsTheTranscriptVisibleWhileTheReplyStreams() {
        val activity = AssistantActivity(startedAt = 42)
            .advance(AssistantStep.StartingModel, null)
            .advance(AssistantStep.Transcribing, null)
            .advance(AssistantStep.Interpreting, "Покажи объекты")
            .advance(AssistantStep.Generating, null)
            .advance(AssistantStep.Generating, null)

        assertEquals(42L, activity.startedAt)
        assertEquals("Покажи объекты", activity.transcript)
        assertEquals(AssistantStep.Generating, activity.current)
        assertEquals(
            listOf(AssistantStep.StartingModel, AssistantStep.Transcribing, AssistantStep.Interpreting),
            activity.completed,
        )
    }
}
