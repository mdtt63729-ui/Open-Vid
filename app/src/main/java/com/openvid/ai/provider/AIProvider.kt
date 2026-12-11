package com.openvid.ai.provider

import com.openvid.ai.core.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.io.IOException
import java.net.*

data class ProviderCapabilities(val streaming: Boolean, val toolCalling: Boolean, val webSearch: Boolean, val thoughtSummaries: Boolean, val inlineMedia: Boolean, val codeExecution: Boolean = false, val inlineMimeTypes: Set<String> = emptySet())
data class ToolSpec(val name: String, val description: String, val parametersJson: String)
data class ProviderRequest(
    val model: String, val systemPrompt: String, val turns: List<Turn>, val tools: List<ToolSpec>,
    val enableWebSearch: Boolean, val includeThoughts: Boolean, val enableCodeExecution: Boolean = false,
)

sealed interface ProviderEvent {
    data class TextDelta(val text: String) : ProviderEvent
    data class ThoughtSummary(val text: String) : ProviderEvent
    data class ToolCall(val call: Part.FunctionCall) : ProviderEvent
    /** Search performed server-side by the provider (reported after the fact). */
    data class SearchPerformed(val queries: List<String>, val sources: List<String>) : ProviderEvent
    /** Code run in the provider's own sandbox (reported by the provider). */
    data class CodeStarted(val language: String, val code: String) : ProviderEvent
    data class CodeFinished(val outcome: String, val output: String) : ProviderEvent
    data class Finished(val reason: String?) : ProviderEvent
    data class Failure(val error: AgentError) : ProviderEvent
}

interface AIProvider {
    val id: String
    val displayName: String
    val capabilities: ProviderCapabilities
    fun isConfigured(): Boolean
    fun stream(request: ProviderRequest): Flow<ProviderEvent>
}

class HttpStatusException(val code: Int, val body: String) : IOException("HTTP $code")

object ErrorMapper {
    fun redact(s: String, secret: String?) = if (secret.isNullOrBlank()) s else s.replace(secret, "***")

    fun map(t: Throwable, secret: String? = null): AgentError = when (t) {
        is AgentException -> t.error
        is HttpStatusException -> http(t.code, redact(t.body, secret))
        is SocketTimeoutException -> AgentError(ErrorKind.TIMEOUT, "The request timed out.", true)
        is UnknownHostException, is ConnectException, is NoRouteToHostException ->
            AgentError(ErrorKind.NETWORK_UNAVAILABLE, "Can't reach the server. Check your internet connection.", true)
        is IOException -> AgentError(ErrorKind.NETWORK_UNAVAILABLE, "Connection lost.", true)
        else -> AgentError(ErrorKind.PROVIDER_ERROR, redact(t.message ?: "Unexpected error", secret).take(200), true)
    }

    private fun http(code: Int, body: String): AgentError {
        val err = runCatching { JSONObject(body).optJSONObject("error") }.getOrNull()
        val msg = err?.optString("message")?.takeIf { it.isNotBlank() } ?: body.take(200)
        // A 429 is not always "you used too much": Google also sends RESOURCE_EXHAUSTED with "limit: 0" when the
        // model is simply not enabled for this key's plan or region. Say which one it is, and show what was said.
        val limitZero = body.contains("limit: 0", true) || body.contains("\"limit\":0") || body.contains("\"limit\": 0")
        val quota = body.contains("quota", true) || body.contains("RESOURCE_EXHAUSTED", true)
        val retry = Regex("\"retryDelay\"\\s*:\\s*\"([0-9.]+s)\"").find(body)?.groupValues?.getOrNull(1)
        val said = msg.take(240)
        return when {
            code == 401 || code == 403 || (code == 400 && msg.contains("API key", true)) ->
                AgentError(ErrorKind.AUTH_FAILED, "The API key was rejected. Check it in AI settings. Provider said: $said", false)
            code == 429 && (limitZero || quota) ->
                AgentError(
                    ErrorKind.RATE_LIMITED,
                    "This key has no quota for this model (limit: 0), so nothing was sent — you have not used anything. " +
                        "Pick another model in AI settings (for example gemini-2.0-flash) or enable billing on the key's project." +
                        (retry?.let { " Retry after $it." } ?: "") + " Provider said: $said",
                    false
                )
            code == 429 ->
                AgentError(ErrorKind.RATE_LIMITED, "The provider is rate limiting this key" +
                    (retry?.let { " — retry after $it" } ?: "") + ". Provider said: $said", true)
            code == 404 && msg.contains("model", true) ->
                AgentError(ErrorKind.PROVIDER_ERROR, "This model is not available for this key. Choose another model in AI settings. Provider said: $said", false)
            code == 400 && msg.contains("model", true) ->
                AgentError(ErrorKind.PROVIDER_ERROR, "The model name was refused. Check the model in AI settings. Provider said: $said", false)
            code == 408 || code == 504 -> AgentError(ErrorKind.TIMEOUT, "The request timed out.", true)
            else -> AgentError(ErrorKind.PROVIDER_ERROR, "Provider error ($code): $said", code >= 500)
        }
    }
}
