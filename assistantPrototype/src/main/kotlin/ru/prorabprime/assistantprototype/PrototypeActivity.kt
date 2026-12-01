package ru.prorabprime.assistantprototype

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun AssistantChat(onBack: () -> Unit) {
    val owner = LocalActivity.current as ViewModelStoreOwner
    val model: PrototypeViewModel = viewModel(viewModelStoreOwner = owner)
    val (record, attach) = rememberAssistantInputs(model)
    PrototypeScreen(model, record, attach, onBack)
}
