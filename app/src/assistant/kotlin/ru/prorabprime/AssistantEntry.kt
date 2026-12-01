package ru.prorabprime

import androidx.compose.runtime.Composable
import ru.prorabprime.assistantprototype.AssistantChat

internal val assistantEntry: (@Composable (() -> Unit) -> Unit) = { onBack -> AssistantChat(onBack) }
