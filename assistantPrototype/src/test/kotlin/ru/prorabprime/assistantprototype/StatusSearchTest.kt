package ru.prorabprime.assistantprototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.prorabprime.domain.model.ObjectStatus

class StatusSearchTest {
    @Test
    fun recognizesRussianStatusQueries() {
        listOf(
            "найди все объекты со статусом в работе",
            "выведи список всеъ объектов который находится в работе",
            "Выведи список всех объектов, которые находятся в работе.",
        ).forEach { assertEquals(ObjectStatus.IN_PROGRESS, statusSearch(it)) }
    }

    @Test
    fun leavesWriteAndCompoundRequestsForInterpretation() {
        assertNull(statusSearch("переведи все объекты в работе на паузу"))
        assertNull(statusSearch("найди все объекты в работе и добавь запись в журнал"))
    }
}
