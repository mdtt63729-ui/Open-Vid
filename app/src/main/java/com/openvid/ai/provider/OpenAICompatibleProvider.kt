package com.openvid.ai.provider

import com.openvid.ai.core.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/** Any server that speaks the OpenAI chat-completions SSE format. Text only: tool calling is NOT advertised. */
class OpenAICompatibleProvider(
    private val apiKey: () -> String?, private val baseUrl: () -> String, private val http: StreamingHandler = StreamingHandler(),
) : AIProvider {
    override val id = "openai_compat"
    override val displayName = "OpenAI-compatible"
    override val capabilities = ProviderCapabilities(streaming = true, toolCalling = false, webSearch = false, thoughtSummaries = false, inlineMedia = false)
    override fun isConfigured() = !apiKey().isNullOrBlank()

    override fun stream(request: ProviderRequest): Flow<ProviderEvent> {
        val key = apiKey()
        val msgs = JSONArray()
        if (request.systemPrompt.isNotBlank()) msgs.put(JSONObject().put("role", "system").put("content", request.systemPrompt))
        request.turns.forEach { t ->
            val text = t.parts.filterIsInstance<Part.Text>().joinToString("\n") { it.text }
            if (text.isNotBlank()) msgs.put(JSONObject().put("role", if (t.role == TurnRole.USER) "user" else "assistant").put("content", text))
        }
        val body = JSONObject().put("model", request.model).put("stream", true).put("messages", msgs)
        return http.events(baseUrl().trimEnd('/') + "/chat/completions", mapOf("Authorization" to "Bearer ${key.orEmpty()}"), body.toString(), key) { data ->
            if (data.trim() == "[DONE]") send(ProviderEvent.Finished("stop"))
            else {
                val c = JSONObject(data).optJSONArray("choices")?.optJSONObject(0)
                c?.optJSONObject("delta")?.optString("content")?.takeIf { it.isNotEmpty() }?.let { send(ProviderEvent.TextDelta(it)) }
                c?.optString("finish_reason")?.takeIf { it.isNotEmpty() && it != "null" }?.let { send(ProviderEvent.Finished(it)) }
            }
        }
    }
}
