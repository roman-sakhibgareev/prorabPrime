package ru.prorabprime.assistantprototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantAttachmentTest {
    @Test
    fun acceptsTheReportedFollowUpAndMatchesTheTransliteratedProject() {
        val name = attachmentObjectName("eto check dlya Aston plaza")
        assertEquals("Aston plaza", name)
        assertEquals(objectNameKey("Астон плаза"), objectNameKey(requireNotNull(name)))
    }

    @Test
    fun acceptsTheCurrencySuffixReturnedForTheReceiptImage() {
        assertEquals("233,00", receiptAmount("233,00 руб."))
        assertEquals("233.00", receiptAmount("233.00 RUB"))
        assertNull(receiptAmount("Сумма неизвестна"))
    }

    @Test
    fun leavesAnUnrelatedWriteRequestForNormalInterpretation() {
        assertNull(attachmentObjectName("Добавь запись в журнал Астон плаза"))
    }
}
