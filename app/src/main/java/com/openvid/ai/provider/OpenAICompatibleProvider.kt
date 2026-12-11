package com.openvid.ai.provider

import com.openvid.ai.core.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/** OpenAI Chat Completions compatible adapter: SSE text + streamed function calls + image input. */
class OpenAICompatibleProvider(
    private val apiKey: () -> String?,
    private val baseUrl: () -> String,
    private val http: StreamingHandler = StreamingHandler(),
) : AIProvider {
    override val id = "openai_compat"
    override val displayName = "OpenAI-compatible"
    override val capabilities = ProviderCapabilities(
        streaming = true, toolCalling = true, webSearch = false, thoughtSummaries = false,
        inlineMedia = true, codeExecution = false, inlineMimeTypes = setOf("image/*")
    )

    override fun isConfigured() = baseUrl().isNotBlank()

    override fun stream(request: ProviderRequest): Flow<ProviderEvent> {
        val key = apiKey()
        val url = completionsUrl(baseUrl())
        val body = buildBody(request)
        val pendingCalls = linkedMapOf<Int, PendingCall>()
        val headers = if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key")
        return http.events(url, headers, body.toString(), key) { data ->
            if (data.trim() == "[DONE]") {
                emitCalls(pendingCalls)
                send(ProviderEvent.Finished("stop"))
            } else {
                val root = JSONObject(data)
                root.optJSONObject("error")?.let { throw HttpStatusException(it.optInt("code", 400), data) }
                val choice = root.optJSONArray("choices")?.optJSONObject(0)
                val delta = choice?.optJSONObject("delta")
                delta?.opt("content")?.let { content ->
                    when (content) {
                        is String -> if (content.isNotEmpty()) send(ProviderEvent.TextDelta(content))
                        is JSONArray -> for (i in 0 until content.length()) {
                            val item = content.optJSONObject(i) ?: continue
                            if (item.optString("type") == "text") item.optString("text").takeIf { it.isNotEmpty() }?.let { send(ProviderEvent.TextDelta(it)) }
                        }
                    }
                }
                delta?.optJSONArray("tool_calls")?.let { chunks ->
                    for (i in 0 until chunks.length()) {
                        val chunk = chunks.optJSONObject(i) ?: continue
                        val index = chunk.optInt("index", i)
                        val pending = pendingCalls.getOrPut(index) { PendingCall() }
                        chunk.optString("id").takeIf { it.isNotBlank() && it != "null" }?.let { pending.id = it }
                        val fn = chunk.optJSONObject("function")
                        fn?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }?.let { pending.name.append(it) }
                        fn?.optString("arguments")?.takeIf { it.isNotBlank() && it != "null" }?.let { pending.args.append(it) }
                    }
                }
                val finish = choice?.optString("finish_reason")
                if (finish != null && finish != "null" && finish.isNotBlank()) {
                    if (finish == "tool_calls" || pendingCalls.isNotEmpty()) {
                        emitCalls(pendingCalls)
                    }
                    send(ProviderEvent.Finished(finish))
                }
            }
        }
    }

    private fun buildBody(r: ProviderRequest): JSONObject = JSONObject().apply {
        put("model", r.model)
        put("stream", true)
        put("messages", JSONArray().apply {
            if (r.systemPrompt.isNotBlank()) put(JSONObject().put("role", "system").put("content", r.systemPrompt))
            r.turns.forEach { turn ->
                val calls = turn.parts.filterIsInstance<Part.FunctionCall>()
                val responses = turn.parts.filterIsInstance<Part.FunctionResponse>()
                val texts = turn.parts.filterIsInstance<Part.Text>()
                val images = turn.parts.filterIsInstance<Part.Inline>().filter { it.mimeType.startsWith("image/") }
                if (turn.role == TurnRole.MODEL && calls.isNotEmpty()) {
                    val msg = JSONObject().put("role", "assistant")
                    if (texts.isNotEmpty()) msg.put("content", texts.joinToString("\n") { it.text }) else msg.put("content", JSONObject.NULL)
                    msg.put("tool_calls", JSONArray().apply {
                        calls.forEach { call ->
                            put(JSONObject().put("id", call.id ?: "call_${call.name}")
                                .put("type", "function")
                                .put("function", JSONObject().put("name", call.name).put("arguments", call.argsJson)))
                        }
                    })
                    put(msg)
                } else {
                    if (turn.role == TurnRole.USER && responses.isNotEmpty()) {
                        responses.forEach { response ->
                            put(JSONObject().put("role", "tool").put("tool_call_id", response.callId ?: "call_${response.name}")
                                .put("content", response.responseJson))
                        }
                    }
                    if (texts.isNotEmpty() || images.isNotEmpty()) {
                        val role = if (turn.role == TurnRole.USER) "user" else "assistant"
                        val content = if (images.isEmpty()) texts.joinToString("\n") { it.text } else JSONArray().apply {
                            texts.forEach { put(JSONObject().put("type", "text").put("text", it.text)) }
                            images.forEach { put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:${it.mimeType};base64,${it.base64}"))) }
                        }
                        put(JSONObject().put("role", role).put("content", content))
                    }
                }
            }
        })
        val toolSpecs = r.tools
        if (toolSpecs.isNotEmpty()) put("tools", JSONArray().apply {
            toolSpecs.forEach { spec ->
                put(JSONObject().put("type", "function").put("function", JSONObject()
                    .put("name", spec.name).put("description", spec.description)
                    .put("parameters", JSONObject(spec.parametersJson))))
            }
        }).put("tool_choice", "auto")
    }

    private fun completionsUrl(raw: String): String {
        val clean = raw.trim().trimEnd('/')
        require(clean.startsWith("https://") || clean.startsWith("http://")) { "Base URL must start with http:// or https://" }
        return when {
            clean.endsWith("/chat/completions") -> clean
            clean.endsWith("/v1") -> "$clean/chat/completions"
            else -> "$clean/v1/chat/completions"
        }
    }

    private fun kotlinx.coroutines.channels.ProducerScope<ProviderEvent>.emitCalls(calls: Map<Int, PendingCall>) {
        calls.toSortedMap().values.forEach { p ->
            val name = p.name.toString()
            if (name.isNotBlank()) {
                val args = p.args.toString().ifBlank { "{}" }
                // Reject malformed partial JSON rather than passing a broken call into the tool runner.
                runCatching { JSONObject(args) }.onSuccess {
                    trySend(ProviderEvent.ToolCall(Part.FunctionCall(name, args, id = p.id)))
                }.onFailure {
                    trySend(ProviderEvent.Failure(AgentError(ErrorKind.PROVIDER_ERROR, "The API returned malformed tool arguments for $name.", false)))
                }
            }
        }
        (calls as? MutableMap<Int, PendingCall>)?.clear()
    }

    private class PendingCall { var id: String? = null; val name = StringBuilder(); val args = StringBuilder() }
}
