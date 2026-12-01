package ru.prorabprime.assistantprototype

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftChangeTest {
    @Test
    fun reschedulesBySpokenWeekdayAndHour() {
        val today = LocalDate.of(2026, 12, 1)
        assertEquals(
            DraftChange.Schedule(LocalDate.of(2026, 12, 4), LocalTime.of(15, 0)),
            parseTaskRevision("На пятницу в три", today),
        )
        assertNull(parseTaskRevision("Создай задачу на пятницу в три", today))
    }

    @Test
    fun acceptsOrdinaryContactWithMisspelledPhonePrompt() {
        val contact = contactRequest("Добавь контакт Надежда в объект параша с номером тилифона 91263114")
        assertEquals("Надежда", contact?.name)
        assertEquals("параша", contact?.target)
        assertEquals("91263114", contact?.phone)
    }
}
