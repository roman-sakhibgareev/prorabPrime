package ru.prorabprime.feature.objects.list

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.google.common.truth.Truth.assertThat
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Test
import ru.prorabprime.designsystem.theme.ProrabTheme
import ru.prorabprime.domain.model.AttachmentKind
import ru.prorabprime.domain.model.LocalImageRef
import ru.prorabprime.domain.model.ObjectSort
import ru.prorabprime.domain.model.ObjectStatus
import ru.prorabprime.ui.UiText

@OptIn(ExperimentalTestApi::class)
class ObjectsListContentTest {

    private val events = mutableListOf<ObjectsListEvent>()
    private val opened = mutableListOf<String>()
    private var created = 0
    private var photoCameraOpened = 0
    private var receiptCameraOpened = 0
    private var settingsOpened = 0
    private var expensesOpened = 0
    private var assistantOpened = 0
    private var offerAssistant = false
    private var offerExpenses = false

    private val cards = persistentListOf(
        ObjectCardUi("1", "Кухня", "Тверская, 5", ObjectStatus.IN_PROGRESS, 3, null),
        ObjectCardUi("2", "Арбат, 3", null, ObjectStatus.DONE, 0, null),
    )

    @Composable
    private fun show(state: ObjectsListState) {
        ProrabTheme {
            ObjectsListContent(
                state = state,
                onEvent = { events += it },
                onOpenObject = { opened += it },
                onCreateObject = { created++ },
                onOpenSettings = { settingsOpened++ },
                onOpenPhotoCamera = { photoCameraOpened++ },
                onOpenReceiptCamera = { receiptCameraOpened++ },
                onOpenExpenses = if (offerExpenses) ({ expensesOpened++ }) else null,
                onOpenAssistant = if (offerAssistant) ({ assistantOpened++ }) else null,
            )
        }
    }

    @Test
    fun `tiles show title and status, and open on tap`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards)) }

        onNodeWithText("Арбат, 3").assertIsDisplayed()
        // The chip of the filter row has the same words, so the tile is the last one.
        onAllNodesWithText("В работе").onLast().assertIsDisplayed()
        onNodeWithText("Кухня").performClick()

        assertThat(opened).containsExactly("1")
    }

    @Test
    fun `settings opens directly when expenses are unavailable`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards)) }
        onNodeWithContentDescription("Расходы").assertDoesNotExist()
        onNodeWithText("AI").assertDoesNotExist()
        onNodeWithContentDescription("Настройки").performClick()
        assertThat(settingsOpened).isEqualTo(1)
    }

    @Test
    fun `the expenses action opens the report directly`() = runComposeUiTest {
        offerExpenses = true
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards)) }

        onNodeWithContentDescription("Расходы").performClick()

        assertThat(expensesOpened).isEqualTo(1)
    }

    @Test
    fun `the AI action opens the integrated assistant`() = runComposeUiTest {
        offerAssistant = true
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards)) }

        onNodeWithText("AI").performClick()

        assertThat(assistantOpened).isEqualTo(1)
    }

    @Test
    fun `no objects offers to add the first one`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Empty)) }

        onNodeWithText("Добавить первый объект").performClick()

        assertThat(created).isEqualTo(1)
    }

    @Test
    fun `a search with no match says so`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.NothingFound, search = "xyz")) }

        onNodeWithText("Ничего не найдено").assertIsDisplayed()
    }

    @Test
    fun `an error offers a retry`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Error(UiText.Raw("Сервер не отвечает")))) }

        onNodeWithText("Сервер не отвечает").assertIsDisplayed()
        onNodeWithText("Повторить").performClick()

        assertThat(events).containsExactly(ObjectsListEvent.Retry)
    }

    @Test
    fun `the search line is hidden until its icon is tapped, and then takes the typing`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards)) }

        onNode(hasSetTextAction()).assertDoesNotExist()
        onNodeWithText("Адрес или название").performClick()
        assertThat(events).containsExactly(ObjectsListEvent.SearchToggled)
    }

    @Test
    fun `an open search takes the place of the chips and the word at its end closes it`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards, searchOpen = true)) }

        onNodeWithContentDescription("Фильтры").assertDoesNotExist()
        onNodeWithContentDescription("Сортировка: По дате изменений").assertDoesNotExist()
        onNodeWithText("Отменить").performClick()

        assertThat(events).containsExactly(ObjectsListEvent.SearchToggled)
    }

    @Test
    fun `an open search line sends the search text`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards, searchOpen = true)) }

        onNode(hasSetTextAction()).performTextInput("лен")

        assertThat(events).containsExactly(ObjectsListEvent.SearchChanged("лен"))
    }

    @Test
    fun `the filters button opens a sheet whose chips send their choice and which resets them`() = runComposeUiTest {
        setContent {
            show(
                ObjectsListState(
                    status = ObjectsListStatus.Content,
                    items = cards,
                    statuses = persistentSetOf(ObjectStatus.DONE),
                ),
            )
        }

        onNodeWithContentDescription("Фильтры").performClick()
        onNode(hasText("На паузе") and hasClickAction()).performClick()
        onNodeWithText("Сбросить все").performClick()

        assertThat(events).containsExactly(
            ObjectsListEvent.StatusToggled(ObjectStatus.PAUSED),
            ObjectsListEvent.FiltersCleared,
        ).inOrder()
    }

    @Test
    fun `a red dot on the filters says they are on, and the sheet has nothing to reset without them`() =
        runComposeUiTest {
            setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards)) }

            onNodeWithContentDescription("Фильтры включены").assertDoesNotExist()
            onNodeWithContentDescription("Фильтры").performClick()

            onNodeWithText("Сбросить все").assertIsNotEnabled()
        }

    @Test
    fun `the filters chip carries a dot when a status is chosen`() = runComposeUiTest {
        setContent {
            show(
                ObjectsListState(
                    status = ObjectsListStatus.Content,
                    items = cards,
                    statuses = persistentSetOf(ObjectStatus.DONE),
                ),
            )
        }

        onNodeWithContentDescription("Фильтры включены").assertIsDisplayed()
    }

    @Test
    fun `the sort chip names the current sort, and its sheet sends the chosen one`() = runComposeUiTest {
        setContent {
            show(ObjectsListState(status = ObjectsListStatus.Content, items = cards, sort = ObjectSort.UPDATED_NEWEST))
        }

        onNodeWithContentDescription("Сортировка: По дате изменений").performClick()
        onNodeWithText("По адресу Я–А").performClick()

        assertThat(events).containsExactly(ObjectsListEvent.SortSelected(ObjectSort.ADDRESS_DESC))
    }

    @Test
    fun `the top bar adds an object`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards)) }

        onNodeWithText("Создать").performClick()

        assertThat(created).isEqualTo(1)
    }

    @Test
    fun `the two camera buttons open the camera for a photo and for a receipt`() = runComposeUiTest {
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards)) }

        onNodeWithText("Фото").assertIsDisplayed()
        onNodeWithText("Чек").assertIsDisplayed()
        onNodeWithContentDescription("Сфотографировать объект").performClick()
        assertThat(photoCameraOpened).isEqualTo(1)
        assertThat(receiptCameraOpened).isEqualTo(0)

        onNodeWithContentDescription("Сфотографировать чек").performClick()
        assertThat(receiptCameraOpened).isEqualTo(1)
    }

    @Test
    fun `a captured picture asks for the object only and sends the chosen one`() = runComposeUiTest {
        val capture = CaptureUi(persistentListOf(LocalImageRef("file:///shot.jpg")), AttachmentKind.RECEIPT)
        setContent { show(ObjectsListState(status = ObjectsListStatus.Content, items = cards, capture = capture)) }

        onNodeWithText("Чек: на какой объект?").assertIsDisplayed()
        // The same title is on the list behind the sheet; the sheet is the last one.
        onAllNodesWithText("Кухня").onLast().performClick()

        assertThat(events).containsExactly(ObjectsListEvent.CaptureTargetChosen("1"))
    }
}
