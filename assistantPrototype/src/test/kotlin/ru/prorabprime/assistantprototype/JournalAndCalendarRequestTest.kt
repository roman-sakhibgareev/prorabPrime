package ru.prorabprime.assistantprototype

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class JournalAndCalendarRequestTest {
    @Test
    fun extractsBothActionsAndAfternoonTimeFromTheTranscript() {
        val request = "В объект Астанплаза журнал добавь сообщение помыть ноги и заодно " +
            "запланируй задачу помыть ноги на третье декабря на два часа дня"

        assertEquals(
            JournalAndCalendarRequest(
                target = "Астанплаза",
                note = "помыть ноги",
                task = "помыть ноги",
                date = LocalDate.of(2026, 12, 3),
                time = LocalTime.of(14, 0),
            ),
            journalAndCalendarRequest(request, LocalDate.of(2026, 11, 30)),
        )
    }
}
