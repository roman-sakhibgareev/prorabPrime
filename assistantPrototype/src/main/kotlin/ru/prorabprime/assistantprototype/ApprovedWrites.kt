package ru.prorabprime.assistantprototype

import kotlinx.coroutines.CancellationException
import ru.prorabprime.domain.AnalyticsTracker
import ru.prorabprime.domain.model.AnalyticsEvent

internal suspend fun saveApprovedWrites(
    writes: List<PilotWrite>,
    analytics: AnalyticsTracker,
): List<Pair<String, String>> = writes.map { write ->
    val outcome = try {
        write.save()
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: Exception) {
        PilotSaveResult.INTERRUPTED
    }
    if (outcome == PilotSaveResult.SAVED) analytics.track(AnalyticsEvent.AssistantActionPerformed(write.kind))
    write.title to outcome.message
}
