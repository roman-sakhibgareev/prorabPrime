package ru.prorabprime.assistantprototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingContactDeletionTest {
    @Test
    fun clarificationKeepsTheOriginalObject() {
        val pending = pendingContactDeletion("удали контакт из объекта параша")!!
        assertEquals("параша", pending.target)
        assertEquals("манюню", pending.contactReply("манюню удали"))
    }

    @Test
    fun fourMessagesCanResolveAfterTwoUnsuccessfulAnswers() {
        val pending = pendingContactDeletion("удали контакт из объекта Астон плаза")!!
        val names = listOf("Манюня", "Иван")
        assertNull(matchDeletionContact(pending.contactReply("не знаю"), names, { it }, { null }))
        assertNull(matchDeletionContact(pending.contactReply("Светлана"), names, { it }, { null }))
        assertEquals("Манюня", matchDeletionContact(pending.contactReply("манюню удали"), names, { it }, { null }))
    }

    @Test
    fun phoneCanDisambiguateDuplicateContactNames() {
        val contacts = listOf("Анна" to "1234567", "Анна" to "7654321")
        assertNull(matchDeletionContact("Анну", contacts, { it.first }, { it.second }))
        assertEquals(contacts[1], matchDeletionContact("765-43-21", contacts, { it.first }, { it.second }))
    }

    @Test
    fun completeNewDeletionIsNotAContactAnswer() {
        val pending = PendingContactDeletion("Астон плаза")
        assertNull(pending.contactReply("удали объект Библиотечная 38"))
    }
}
