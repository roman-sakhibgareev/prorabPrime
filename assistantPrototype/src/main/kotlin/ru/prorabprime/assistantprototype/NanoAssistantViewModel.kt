package ru.prorabprime.assistantprototype

import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.genai.agent.Agent
import com.google.mlkit.genai.agent.AgentEvent
import com.google.mlkit.genai.agent.AgentRunner
import com.google.mlkit.genai.agent.AgentSession
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Content
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.ModelPreference
import com.google.mlkit.genai.prompt.ModelReleaseStage
import com.google.mlkit.genai.prompt.generationConfig
import com.google.mlkit.genai.prompt.modelConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.prorabprime.domain.model.AppErrorException

internal const val SEARCH_OBJECTS = "searchObjects"
internal const val LIST_CONTACTS = "listContacts"
internal const val DRAFT_PHONE = "draftPhoneChange"

internal data class NanoStatus(
    val availability: String = "Проверяем AICore…",
    val version: String? = null,
    val functionCalling: Boolean? = null,
    val ready: Boolean = false,
)

internal data class AssistantUiState(
    val diagnostics: NanoStatus = NanoStatus(),
    val busy: Boolean = false,
    val saving: Boolean = false,
    val prompt: String = "",
    val answer: String = "",
    val message: String = "",
    val responses: List<ToolResult> = emptyList(),
    val trace: List<String> = emptyList(),
) {
    val working get() = busy || saving
}

internal data class ToolResult(
    val name: String,
    val data: AssistantResult,
    val elapsedMs: Long,
)

internal class NanoAssistantViewModel : ViewModel() {
    private val state = MutableStateFlow(AssistantUiState())
    val ui = state.asStateFlow()
    private val model = Generation.getClient(
        generationConfig {
            modelConfig = modelConfig {
                releaseStage = ModelReleaseStage.PREVIEW
                preference = ModelPreference.FAST
            }
        },
    )
    private var activeRunner: AgentRunner? = null
    private val session by lazy { createSession() }

    private fun createSession(): AgentSession {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) error("AppFunctions require Android 16.")
        val runner = AgentRunner(
            agent = Agent.builder()
                .setName("ProrabPrime")
                .setInstructions(
                    """
                    Assist users in Russian. Use the tools for real account data.
                    Search by object name or address before operating on an unknown object.
                    When search finds several objects, stop and ask the user to select one.
                    Use contact IDs and their displayed order from listContacts for follow-up requests.
                    For phone changes, use draftPhoneChange only if the user supplied the new number.
                    Never claim the change was saved. The app asks the user to confirm the draft.
                    """.trimIndent(),
                )
                .enableAppFunctions(true)
                .addAppFunctionIds(
                    ProrabAppFunctionService.FUNCTION_ID_SEARCH_OBJECTS,
                    ProrabAppFunctionService.FUNCTION_ID_LIST_CONTACTS,
                    ProrabAppFunctionService.FUNCTION_ID_DRAFT_PHONE_CHANGE,
                )
                .build(),
            generativeModel = model,
        )
        activeRunner = runner
        return runner.getOrCreateSession("prorab")
    }

    init {
        viewModelScope.launch {
            val diagnostics = try {
                inspectNano()
            } catch (error: GenAiException) {
                NanoStatus("AICore недоступен. ${error.localizedMessage.orEmpty()}")
            }
            state.update { it.copy(diagnostics = diagnostics) }
        }
    }

    private suspend fun inspectNano(): NanoStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return NanoStatus("Для AppFunctions требуется Android 16 или новее.")
        }
        val status = model.checkStatus()
        if (status != FeatureStatus.AVAILABLE) {
            val label = when (status) {
                FeatureStatus.DOWNLOADABLE -> "Nano 4 доступен для скачивания в AICore."
                FeatureStatus.DOWNLOADING -> "AICore скачивает Nano 4."
                else -> "Nano 4 недоступен на этом устройстве."
            }
            return NanoStatus(label)
        }
        val version = model.getBaseModelName()
        val supportsTools = Feature.FUNCTION_CALLING in model.getAvailableFeatures()
        val ready = version == "nano-v4-fast" && supportsTools
        val label = if (ready) "Nano 4 готов." else "AICore не подтвердил Nano 4 Fast с вызовом функций."
        return NanoStatus(label, version, supportsTools, ready)
    }

    fun send(text: String) {
        if (text.isBlank() || !state.value.diagnostics.ready || state.value.working) return
        state.update {
            it.copy(busy = true, prompt = text, answer = "", message = "", responses = emptyList(), trace = emptyList())
        }
        viewModelScope.launch {
            val started = SystemClock.elapsedRealtime()
            try {
                session.runAsync(Content.builder().text(text).build()).collect { event ->
                    when (event) {
                        is AgentEvent.FunctionCall -> state.update {
                            it.copy(trace = it.trace + "${event.name} ${event.args}")
                        }

                        is AgentEvent.FunctionResponse -> recordResult(event, SystemClock.elapsedRealtime() - started)

                        is AgentEvent.TextMessage -> if (!event.isPartial) state.update { it.copy(answer = event.text) }
                    }
                }
            } catch (error: GenAiException) {
                state.update { it.copy(message = error.localizedMessage ?: "Не удалось выполнить запрос.") }
            } finally {
                state.update { it.copy(busy = false) }
            }
        }
    }

    private fun recordResult(event: AgentEvent.FunctionResponse, elapsed: Long) {
        val name = event.name.substringAfterLast('#').substringAfterLast('.')
        val result = decodeToolResult(event.response)
        state.update { current ->
            when {
                current.responses.any { it.name == SEARCH_OBJECTS && it.data.rows.size > 1 } -> current

                result == null -> current.copy(message = "Функция не вернула результат. Уточните запрос.")

                else -> current.copy(
                    responses = current.responses.filterNot { it.name == name } + ToolResult(name, result, elapsed),
                )
            }
        }
    }

    fun discard(result: ToolResult) {
        state.update { it.copy(responses = it.responses - result) }
    }

    fun confirm(
        result: ToolResult,
        row: AssistantRow,
        phone: String,
    ) {
        val current = state.value
        if (current.working || result !in current.responses || row !in result.data.rows) return
        state.update { it.copy(saving = true, message = "") }
        viewModelScope.launch {
            try {
                assistantData().save(result.data.objectId, row, phone)
                discard(result)
                state.update { it.copy(message = "Номер сохранён.") }
            } catch (error: IllegalArgumentException) {
                state.update { it.copy(message = error.localizedMessage ?: "Проверьте номер.") }
            } catch (_: AppErrorException) {
                state.update { it.copy(message = "Не удалось сохранить номер.") }
            } finally {
                state.update { it.copy(saving = false) }
            }
        }
    }

    override fun onCleared() {
        activeRunner?.close() ?: model.close()
    }
}
