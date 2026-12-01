package ru.prorabprime.assistantprototype

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

internal class ChatHistory(
    private val directory: File,
) {
    private val index = AtomicFile(File(directory, "history.json"))

    fun read(): List<PrototypeProposal> {
        val input = try {
            index.openRead()
        } catch (_: FileNotFoundException) {
            return emptyList()
        }
        val entries = JSONArray(input.bufferedReader().use { it.readText() })
        return (0 until entries.length()).map { entries.getJSONObject(it).toHistoryEntry() }
    }

    fun save(entries: List<PrototypeProposal>, voice: ByteArray? = null) {
        val recent = entries.takeLast(CHAT_HISTORY_LIMIT)
        check(directory.isDirectory || directory.mkdirs())
        if (voice != null) voiceFile(recent.last().id).writeBytes(voice)
        val json = JSONArray(recent.map { it.toHistoryJson() })
        val output = index.startWrite()
        try {
            output.write(json.toString().toByteArray())
            index.finishWrite(output)
        } catch (failure: IOException) {
            index.failWrite(output)
            throw failure
        }
        val retained = recent.mapTo(mutableSetOf()) { voiceFile(it.id).name }
        directory.listFiles { file -> file.extension == "wav" && file.name !in retained }?.forEach(File::delete)
    }

    fun voiceFile(id: Long): File = File(directory, "$id.wav")
}

private fun JSONObject.toHistoryEntry() = PrototypeProposal(
    id = getLong("id"),
    request = getString("request"),
    details = getJSONArray("details").toPairs(),
    raw = getString("raw"),
    actionJson = "",
    canReview = false,
    seconds = getLong("seconds"),
    attachment = null,
    outcomes = optJSONArray("outcomes")?.toPairs()
        ?: listOf("Действия" to "Требуется новый запрос").takeIf { optBoolean("canReview") },
    hasVoice = optBoolean("hasVoice"),
    sentAt = optLong("sentAt", getLong("id")),
    pendingDeletion = optString("pendingDeleteContactObject").takeIf(String::isNotBlank)?.let(::PendingContactDeletion),
)

private fun PrototypeProposal.toHistoryJson() = JSONObject()
    .put("id", id)
    .put("request", request)
    .put("details", details.toJson())
    .put("raw", raw)
    .put("canReview", canReview)
    .put("seconds", seconds)
    .put("outcomes", outcomes?.toJson())
    .put("hasVoice", hasVoice)
    .put("sentAt", sentAt)
    .put("pendingDeleteContactObject", pendingDeletion?.target)

private fun List<Pair<String, String>>.toJson() = JSONArray(map { (label, value) -> JSONArray(listOf(label, value)) })

private fun JSONArray.toPairs() = (0 until length()).map { index ->
    getJSONArray(index).let { it.getString(0) to it.getString(1) }
}

internal const val CHAT_HISTORY_LIMIT = 30
