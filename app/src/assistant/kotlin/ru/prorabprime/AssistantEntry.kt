package ru.prorabprime

import androidx.compose.runtime.Composable
import ru.prorabprime.assistantprototype.AssistantChat

internal val assistantEntry: @Composable (() -> Unit, (String) -> Unit) -> Unit = { onBack, onOpen ->
    AssistantChat(onBack, onOpen)
}
