package com.openvid.ai.provider

import com.openvid.ai.core.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/** Google Gemini (generateContent SSE). Key is sent in a header, never in the URL, and never logged. */
class GeminiProvider(private val apiKey: () -> String?, private val http: StreamingHandler = StreamingHandler()) : AIProvider {
    override val id = "gemini"
    override val displayName = "Gemini"
    override val capabilities = ProviderCapabilities(streaming = true, toolCalling = true, webSearch = true, thoughtSummaries = true, inlineMedia = true, codeExecution = true, inlineMimeTypes = setOf("image/*", "video/*", "audio/*", "application/pdf"))
    override fun isConfigured() = !apiKey().isNullOrBlank()

    override fun stream(request: ProviderRequest): Flow<ProviderEvent> {
        val key = apiKey()
        val parser = Parser()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${request.model}:streamGenerateContent?alt=sse"
        return http.events(url, mapOf("x-goog-api-key" to key.orEmpty()), body(request).toString(), key) { data ->
            parser.parse(data).forEach { send(it) }
        }
    }

    private fun body(r: ProviderRequest) = JSONObject().apply {
        if (r.systemPrompt.isNotBlank()) put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", r.systemPrompt))))
        put("contents", JSONArray().also { arr ->
            r.turns.forEach { t ->
                arr.put(JSONObject().put("role", if (t.role == TurnRole.USER) "user" else "model")
                    .put("parts", JSONArray().also { pa -> t.parts.forEach { pa.put(part(it)) } }))
            }
        })
        // Gemini does not allow Google Search grounding together with function declarations on every model, so they're exclusive here.
        val toolArr = JSONArray()
        if (r.enableWebSearch) toolArr.put(JSONObject().put("google_search", JSONObject()))
        else if (r.enableCodeExecution) toolArr.put(JSONObject().put("code_execution", JSONObject()))
        if (toolArr.length() == 0 && r.tools.isNotEmpty()) toolArr.put(JSONObject().put("functionDeclarations", JSONArray().also { a ->
            r.tools.forEach { a.put(JSONObject().put("name", it.name).put("description", it.description).put("parameters", JSONObject(it.parametersJson))) }
        }))
        if (toolArr.length() > 0) put("tools", toolArr)
        if (r.includeThoughts) put("generationConfig", JSONObject().put("thinkingConfig", JSONObject().put("includeThoughts", true)))
    }

    private fun part(p: Part): JSONObject = when (p) {
        is Part.Text -> JSONObject().put("text", p.text)
        is Part.Inline -> JSONObject().put("inlineData", JSONObject().put("mimeType", p.mimeType).put("data", p.base64))
        is Part.FunctionCall -> JSONObject().put("functionCall", JSONObject().put("name", p.name).put("args", JSONObject(p.argsJson)))
            .also { o -> p.signature?.let { o.put("thoughtSignature", it) } }
        is Part.FunctionResponse -> JSONObject().put("functionResponse", JSONObject().put("name", p.name).put("response", JSONObject(p.responseJson)))
            .also { o -> p.callId?.let { o.getJSONObject("functionResponse").put("id", it) } }
    }

    private class Parser {
        private val seenQueries = mutableSetOf<String>()
        fun parse(data: String): List<ProviderEvent> {
            val out = ArrayList<ProviderEvent>()
            val root = JSONObject(data)
            root.optJSONObject("error")?.let { throw HttpStatusException(it.optInt("code", 500), data) }
            root.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotEmpty() }?.let {
                throw AgentException(AgentError(ErrorKind.PROVIDER_ERROR, "The request was blocked by the provider ($it).", false))
            }
            val cand = root.optJSONArray("candidates")?.optJSONObject(0) ?: return out
            cand.optJSONObject("content")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    val fc = p.optJSONObject("functionCall")
                    when {
                        fc != null -> out += ProviderEvent.ToolCall(Part.FunctionCall(
                            fc.optString("name"), (fc.optJSONObject("args") ?: JSONObject()).toString(),
                            p.optString("thoughtSignature").ifEmpty { null }, fc.optString("id").ifEmpty { null }))
                        p.has("executableCode") -> p.getJSONObject("executableCode").let { out += ProviderEvent.CodeStarted(it.optString("language"), it.optString("code")) }
                        p.has("codeExecutionResult") -> p.getJSONObject("codeExecutionResult").let { out += ProviderEvent.CodeFinished(it.optString("outcome"), it.optString("output")) }
                        p.has("text") -> {
                            val t = p.getString("text")
                            if (t.isNotEmpty()) out += if (p.optBoolean("thought")) ProviderEvent.ThoughtSummary(t) else ProviderEvent.TextDelta(t)
                        }
                    }
                }
            }
            cand.optJSONObject("groundingMetadata")?.let { g ->
                val qa = g.optJSONArray("webSearchQueries")
                val queries = (0 until (qa?.length() ?: 0)).map { qa!!.getString(it) }.filter { seenQueries.add(it) }
                if (queries.isNotEmpty()) {
                    val ca = g.optJSONArray("groundingChunks")
                    val sources = (0 until (ca?.length() ?: 0)).mapNotNull { ca!!.optJSONObject(it)?.optJSONObject("web")?.optString("title") }.filter { it.isNotBlank() }
                    out += ProviderEvent.SearchPerformed(queries, sources)
                }
            }
            cand.optString("finishReason").takeIf { it.isNotEmpty() }?.let { out += ProviderEvent.Finished(it) }
            return out
        }
    }
}
