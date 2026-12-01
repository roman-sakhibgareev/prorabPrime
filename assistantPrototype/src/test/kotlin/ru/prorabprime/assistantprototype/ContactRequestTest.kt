package ru.prorabprime.assistantprototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.prorabprime.domain.model.ContactRole

class ContactRequestTest {
    @Test
    fun recognizesTheReportedRequestWithTypos() {
        assertEquals(
            ContactRequest("Рашит", "параша", "2553544", ContactRole.CLIENT),
            contactRequest("добавь клиента Рашит в объект параша с нгомером теелфона 2553544"),
        )
    }

    @Test
    fun extractsContactAndHandlesASeparateProjectReply() {
        assertEquals(
            ContactRequest("Рашит", null, "2553544", ContactRole.CLIENT),
            contactRequest("добавь клиента Рашит с номером телефона 2553544"),
        )
        assertEquals("параша", contactTargetReply("в обхект параша"))
    }

    @Test
    fun leavesCompoundRequestsForInterpretation() {
        assertNull(contactRequest("Добавь контакт Анна в объект Дом с номером 2553544 и создай задачу"))
    }

    @Test
    fun projectBeforeContactProducesOnlyTheRequestedAction() {
        val request = contactRequest("добавь в парашу контакт мамуня с номером 9999999")
        assertEquals(ContactRequest("мамуня", "парашу", "9999999", ContactRole.OTHER), request)
    }

    @Test
    fun parsesContactNameAfterProjectAndColon() {
        val request = contactRequest("добавь контакт клиента в парашу: пупуня с номером 7777777")
        assertEquals(ContactRequest("пупуня", "парашу", "7777777", ContactRole.CLIENT), request)
    }

    @Test
    fun acceptsObjectNameWithoutPrepositionInClarification() {
        assertEquals("параша", contactTargetReply("объект параша"))
    }
}
