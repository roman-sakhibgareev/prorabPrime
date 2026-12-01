package ru.prorabprime.domain.model

/**
 * Every event the app reports, and the only way to make one: the catalog in `docs/ANALYTICS.md` is this list. A
 * prop is a word or a yes/no from a fixed set, never something the user typed and never an id (ADR-0029).
 */
sealed class AnalyticsEvent(
    val name: String,
    val props: Map<String, String> = emptyMap(),
) {
    data class ScreenView(
        val screen: AppScreen,
    ) : AnalyticsEvent("screen_view", mapOf("screen" to screen.name))

    data class ObjectCreated(
        val status: ObjectStatus,
    ) : AnalyticsEvent("object_created", mapOf("status" to status.word()))

    data class ObjectStatusChanged(
        val to: ObjectStatus,
    ) : AnalyticsEvent("object_status_changed", mapOf("to" to to.word()))

    data object ObjectDeleted : AnalyticsEvent("object_deleted")

    data class PhotoAdded(
        val kind: AttachmentKind,
    ) : AnalyticsEvent("photo_added", mapOf("kind" to kind.name.lowercase()))

    data class ReceiptPaidChanged(
        val paid: Boolean,
    ) : AnalyticsEvent("receipt_paid_changed", mapOf("paid" to if (paid) "yes" else "no"))

    data class ImagesShared(
        val count: Int,
    ) : AnalyticsEvent("images_shared", mapOf("count" to countWord(count)))

    data object PaymentAdded : AnalyticsEvent("payment_added")

    data object ExtraWorkAdded : AnalyticsEvent("extra_work_added")

    data class TaskCreated(
        val withReminder: Boolean,
    ) : AnalyticsEvent("task_created", mapOf("reminder" to if (withReminder) "yes" else "no"))

    data class AssistantMessageSent(
        val input: AssistantInputKind,
    ) : AnalyticsEvent("assistant_message_sent", mapOf("input" to input.name.lowercase()))

    data class AssistantActionPerformed(
        val action: AssistantActionKind,
    ) : AnalyticsEvent("assistant_action_performed", mapOf("action" to action.name.lowercase()))
}

enum class AssistantInputKind { TEXT, VOICE, PHOTO, PDF }

enum class AssistantActionKind {
    CREATE_OBJECT,
    EDIT_OBJECT,
    DELETE_OBJECT,
    CHANGE_OBJECT_STATUS,
    CREATE_TASK,
    ADD_JOURNAL_ENTRY,
    ADD_MATERIAL,
    ADD_CONTACT,
    DELETE_CONTACT,
    ATTACH_RECEIPT,
    ATTACH_PHOTO,
    ADD_PAYMENT,
    ADD_EXTRA_WORK,
}

private fun ObjectStatus.word() = name.lowercase()

private const val FEW_IMAGES = 4

/** How many pictures went out, as a word: the exact number is not worth knowing. */
private fun countWord(count: Int) = when {
    count <= 1 -> "one"
    count <= FEW_IMAGES -> "few"
    else -> "many"
}

/** A screen by a fixed word; never a key's arguments, which are ids of the user's objects. */
enum class AppScreen {
    ObjectsList,
    ObjectDetails,
    ObjectEdit,
    PhotoViewer,
    Gallery,
    Settings,
    Finance,
    FinanceJournal,
    Materials,
    Journal,
    Map,
    PlacePicker,
    Tasks,
    Expenses,
    Trash,
    Other,
}
