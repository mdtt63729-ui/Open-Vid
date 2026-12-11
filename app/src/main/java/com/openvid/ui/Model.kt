package com.openvid.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.openvid.OpenVidApp
import com.openvid.ai.core.*
import com.openvid.ai.provider.AgentSettings
import com.openvid.ai.provider.ProviderRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

enum class Role { User, Ai }
enum class Kind { Image, Video, File }
data class Attach(val uri: Uri, val name: String, val kind: Kind)
data class Message(
    val id: Long, val role: Role, val text: String,
    val attachments: List<Attach> = emptyList(),
    val streaming: Boolean = false, val thinking: Boolean = false, val feedback: Int = 0,
    /** Links this answer to its live activity state in the engine / Room history. */
    val requestId: String? = null,
    val error: AgentError? = null,
)

class Chat(val id: Long) {
    val conversationId: String = UUID.randomUUID().toString()
    var title by mutableStateOf("New chat")
    val messages = mutableStateListOf<Message>()
    fun update(id: Long, f: (Message) -> Message) {
        val i = messages.indexOfFirst { it.id == id }
        if (i >= 0) messages[i] = f(messages[i])
    }
}

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as OpenVidApp).graph
    val engine = graph.engine
    val settings = graph.settings
    val providers = graph.providers
    val keys = graph.keys

    var userName by mutableStateOf("Manik")
    val chats = mutableStateListOf<Chat>()
    private var ids = 1L
    private fun nextId() = ids++
    var current by mutableStateOf(Chat(nextId()))
        private set
    /** True while the visible chat has a running request. Each chat streams independently. */
    val streaming: Boolean get() = current.messages.lastOrNull()?.streaming == true

    fun send(text: String, atts: List<Attach>) {
        val chat = current
        if (chat !in chats) chats.add(0, chat)
        if (chat.messages.isEmpty()) chat.title = text.trim().ifEmpty { "Attachments" }.take(32)
        val history = chat.messages.toTurns()
        val userId = nextId(); val aiId = nextId()
        chat.messages += Message(userId, Role.User, text.trim(), atts)
        chat.messages += Message(aiId, Role.Ai, "", streaming = true, thinking = true)
        startRequest(chat, aiId, userId, history, text.trim(), atts)
    }

    private fun startRequest(chat: Chat, aiId: Long, userId: Long, history: List<Turn>, text: String, atts: List<Attach>) {
        val rid = engine.start(AgentInput(chat.conversationId, userId, aiId, history, text, atts.map { AttachmentRef(it.uri, it.name) }))
        chat.update(aiId) { it.copy(requestId = rid) }
        viewModelScope.launch {
            engine.observe(rid).filterNotNull().onEach { st ->
                chat.update(aiId) { m ->
                    val partial = st.responseText.ifEmpty { m.text }
                    m.copy(
                        text = if (st.phase == RequestPhase.CANCELLED && partial.isEmpty()) "Stopped." else partial,
                        thinking = st.phase == RequestPhase.RUNNING && st.responseText.isEmpty(),
                        streaming = st.phase == RequestPhase.RUNNING, error = st.error?.takeIf { st.phase == RequestPhase.FAILED },
                    )
                }
            }.first { it.phase.isTerminal }
        }
    }

    fun stop() { current.messages.lastOrNull { it.streaming }?.requestId?.let(engine::cancel) }

    /** Re-runs the user message that precedes a failed/stopped answer. */
    fun retry(aiMessageId: Long) {
        val chat = current
        val i = chat.messages.indexOfFirst { it.id == aiMessageId }
        if (i < 1) return
        val user = chat.messages[i - 1]
        if (user.role != Role.User) return
        val history = chat.messages.take(i - 1).toTurns()
        chat.messages.removeAt(i)
        val aiId = nextId()
        chat.messages.add(i, Message(aiId, Role.Ai, "", streaming = true, thinking = true))
        startRequest(chat, aiId, user.id, history, user.text, user.attachments)
    }

    fun newChat() { current = Chat(nextId()) }
    fun open(c: Chat) { current = c }
    fun delete(id: Long) {
        current.messages.firstOrNull { it.id == id && it.streaming }?.requestId?.let(engine::cancel)
        current.messages.removeAll { it.id == id }
    }
    fun feedback(id: Long, v: Int) = current.update(id) { it.copy(feedback = if (it.feedback == v) 0 else v) }

    /** Removes the message and everything after it (cancelling running requests), returns its text for re-editing. */
    fun editFrom(id: Long): String {
        val m = current.messages
        val i = m.indexOfFirst { it.id == id }
        if (i < 0) return ""
        val t = m[i].text
        m.drop(i).forEach { if (it.streaming) it.requestId?.let(engine::cancel) }
        while (m.size > i) m.removeAt(m.lastIndex)
        return t
    }

    fun clearActivityHistory() { viewModelScope.launch { graph.repository.clearAll() } }

    /** True when the selected provider has a key, i.e. a request can actually be made. Observable by the UI. */
    var aiReady by mutableStateOf(
        runCatching { graph.providers.get(graph.settings.snapshot().providerId).isConfigured() }.getOrDefault(false)
    )
        private set

    private fun refreshAiReady() {
        aiReady = runCatching { providers.get(settings.snapshot().providerId).isConfigured() }.getOrDefault(false)
    }

    fun saveSettings(s: AgentSettings, newKey: String) {
        if (newKey.isNotBlank()) keys.put(s.providerId, newKey.trim())
        // an empty model would build a URL with no model name and fail at the provider: keep the default
        settings.save(s.copy(model = s.model.ifBlank { settings.modelFor(s.providerId) }))
        refreshAiReady()
    }

    /**
     * Sends one tiny real request with the current settings and reports exactly what happened, so a failing key,
     * model or network shows its real error instead of an answer that never arrives.
     */
    suspend fun testConnection(s: AgentSettings, newKey: String): String {
        if (newKey.isNotBlank()) keys.put(s.providerId, newKey.trim())
        val model = s.model.ifBlank { settings.modelFor(s.providerId) }
        val provider = if (s.providerId == "openai_compat") {
            com.openvid.ai.provider.OpenAICompatibleProvider(
                apiKey = { newKey.trim().takeIf { it.isNotBlank() } ?: keys.get(s.providerId) },
                baseUrl = { s.baseUrl },
            )
        } else providers.get(s.providerId)
        if (!provider.isConfigured()) return "No API key saved for ${provider.displayName}."
        return runCatching {
            val events = provider.stream(
                ProviderRequest(model, "", listOf(Turn(TurnRole.USER, listOf(Part.Text("Reply with the single word: ready")))), emptyList(), false, false, false)
            ).toList()
            val failure = events.filterIsInstance<com.openvid.ai.provider.ProviderEvent.Failure>().firstOrNull()
            if (failure != null) "Failed: ${failure.error.message}"
            else {
                val answer = events.filterIsInstance<com.openvid.ai.provider.ProviderEvent.TextDelta>().joinToString("") { it.text }
                if (answer.isNotBlank()) "Connected. ${provider.displayName} / $model answered: \"${answer.take(80)}\""
                else if (events.any { it is com.openvid.ai.provider.ProviderEvent.Finished }) "Connected. ${provider.displayName} / $model replied."
                else "Failed: The server closed the stream without a response. Check the model ID and API endpoint."
            }
        }.getOrElse { "Failed: ${com.openvid.ai.provider.ErrorMapper.map(it).message}" }
    }

    private fun List<Message>.toTurns(): List<Turn> =
        filter { it.text.isNotBlank() && !it.streaming && it.error == null }
            .map { Turn(if (it.role == Role.User) TurnRole.USER else TurnRole.MODEL, listOf(Part.Text(it.text))) }
}
