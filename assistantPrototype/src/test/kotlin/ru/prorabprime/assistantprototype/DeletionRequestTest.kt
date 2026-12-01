package ru.prorabprime.assistantprototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeletionRequestTest {
    @Test
    fun parsesObjectAndContactDeletion() {
        assertEquals(DeletionRequest("параша"), parseDeletion("удали обхект параша"))
        assertEquals(
            DeletionRequest("параша", "надежда"),
            parseDeletion("удали из обхекта параша контакт надежда"),
        )
        assertNull(parseDeletion("не удаляй объект параша"))
    }
}
