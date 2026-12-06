package ru.prorabprime.assistantprototype

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.prorabprime.domain.model.Contact
import ru.prorabprime.domain.model.ContactId
import ru.prorabprime.domain.model.ContactRole
import ru.prorabprime.testing.FakeContactsRepository
import ru.prorabprime.testing.FakeObjectsRepository
import ru.prorabprime.testing.anObjectDetails
import ru.prorabprime.testing.anObjectSummary

class NanoAssistantDeviceTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun ambiguousSearchShowsBothAddressesAndRoutesSelectedObject() {
        val objects = FakeObjectsRepository().apply {
            this.objects.value = listOf(
                anObjectSummary("first", "Лесная", "Лесная 10"),
                anObjectSummary("second", "Лесная", "Лесная 20"),
            )
        }
        val result = runBlocking { AssistantData(objects, FakeContactsRepository()).search("Лесная") }
        var opened = ""
        var selected = ""
        compose.setContent {
            MaterialTheme {
                ToolResultContent(
                    ToolResult(SEARCH_OBJECTS, result, 15),
                    locked = false,
                    onOpenObject = { opened = it },
                    onSelectObject = { selected = it.id },
                    onCancel = {},
                    onConfirm = { _, _ -> },
                )
            }
        }
        compose.onNodeWithText("Лесная 10").assertExists()
        compose.onNodeWithText("Лесная 20").assertExists()
        compose.onAllNodesWithText("Выбрать объект").assertCountEquals(2)[1].performClick()
        compose.onAllNodesWithText("Открыть объект").assertCountEquals(2)[1].performClick()
        compose.runOnIdle {
            assertEquals("second", selected)
            assertEquals("second", opened)
            assertEquals("Лесная", objects.queries.single().search)
        }
    }

    @Test
    fun phoneDraftNeedsSelectionAndCancelDoesNotWrite() {
        val (data, writes) = contactFixture()
        val draft = runBlocking { data.draft("object-1", "Иван", "144411") }
        var shown by mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                if (shown) {
                    ToolResultContent(
                        ToolResult(DRAFT_PHONE, draft, 18),
                        locked = false,
                        onOpenObject = {},
                        onSelectObject = {},
                        onCancel = { shown = false },
                        onConfirm = { _, _ -> error("Cancellation must not confirm") },
                    )
                }
            }
        }
        compose.onNodeWithText("Подтвердить").assertDoesNotExist()
        compose.onNodeWithText("Иван Петров · 222222").performClick()
        compose.onNodeWithText("Подтвердить").assertExists()
        compose.onNodeWithText("Отмена").performClick()
        compose.onNodeWithText("Новый номер").assertDoesNotExist()
        assertTrue(writes.updated.isEmpty())
    }

    @Test
    fun phoneFormSavesEditedNumberForTheSecondContactOnlyAfterConfirmation() {
        val (data, writes) = contactFixture()
        val listing = runBlocking { data.contacts("object-1") }
        val draft = runBlocking { data.draft("object-1", listing.rows[1].id, "144411") }
        var confirmed: Pair<AssistantRow, String>? = null
        compose.setContent {
            MaterialTheme {
                ToolResultContent(
                    ToolResult(DRAFT_PHONE, draft, 21),
                    locked = false,
                    onOpenObject = {},
                    onSelectObject = {},
                    onCancel = {},
                    onConfirm = { row, number -> confirmed = row to number },
                )
            }
        }
        compose.onNodeWithText("Новый номер").performTextReplacement("155511")
        assertTrue(writes.updated.isEmpty())
        compose.onNodeWithText("Подтвердить").performClick()
        val (row, number) = compose.runOnIdle { checkNotNull(confirmed) }
        runBlocking { data.save(draft.objectId, row, number) }
        val (id, saved) = writes.updated.single()
        assertEquals(ContactId("second"), id)
        assertEquals("155511", saved.phone)
        assertEquals(ContactRole.CLIENT, saved.role)
    }

    private fun contactFixture(): Pair<AssistantData, FakeContactsRepository> {
        val detail = anObjectDetails().copy(
            contacts = persistentListOf(
                Contact(ContactId("first"), "Иван Иванов", "111111", ContactRole.OTHER),
                Contact(ContactId("second"), "Иван Петров", "222222", ContactRole.CLIENT),
            ),
        )
        val objects = FakeObjectsRepository().apply { details.value = mapOf(detail.id to detail) }
        val writes = FakeContactsRepository()
        return AssistantData(objects, writes) to writes
    }
}
