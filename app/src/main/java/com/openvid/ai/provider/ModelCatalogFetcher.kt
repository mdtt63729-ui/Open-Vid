package com.openvid.ai.provider

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Fetches the models exposed by the selected API. API keys are sent only in request headers. */
data class RemoteModel(val id: String, val label: String = id)

object ModelCatalogFetcher {
    suspend fun fetch(providerId: String, apiKey: String, baseUrl: String): List<RemoteModel> =
        withContext(Dispatchers.IO) {
            when (providerId) {
                "gemini" -> fetchGemini(apiKey)
                "openai_compat" -> fetchOpenAiCompatible(apiKey, baseUrl)
                else -> throw IllegalArgumentException("Model discovery is not supported for this provider.")
            }
        }

    private fun fetchGemini(key: String): List<RemoteModel> {
        require(key.isNotBlank()) { "Enter your Gemini API key first." }
        val result = linkedMapOf<String, RemoteModel>()
        var pageToken: String? = null
        var pages = 0
        do {
            val query = buildString {
                append("pageSize=1000")
                if (!pageToken.isNullOrBlank()) append("&pageToken=").append(URLEncoder.encode(pageToken, "UTF-8"))
            }
            val root = getJson("https://generativelanguage.googleapis.com/v1beta/models?$query", mapOf("x-goog-api-key" to key), key)
            val models = root.optJSONArray("models")
            for (i in 0 until (models?.length() ?: 0)) {
                val item = models!!.optJSONObject(i) ?: continue
                val methods = item.optJSONArray("supportedGenerationMethods")
                val supportsGenerate = (0 until (methods?.length() ?: 0)).any { methods!!.optString(it) == "generateContent" }
                val fullName = item.optString("name")
                val id = fullName.removePrefix("models/").trim()
                if (supportsGenerate && id.isNotBlank()) {
                    val display = item.optString("displayName").ifBlank { id }
                    result[id] = RemoteModel(id, display)
                }
            }
            pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() && it != "null" }
            pages++
        } while (pageToken != null && pages < 20)
        return result.values.sortedBy { it.id.lowercase() }
    }

    private fun fetchOpenAiCompatible(key: String, rawBase: String): List<RemoteModel> {
        val base = rawBase.trim().trimEnd('/')
        require(base.startsWith("https://") || base.startsWith("http://")) { "Base URL must start with http:// or https://" }
        val modelsUrl = when {
            base.endsWith("/models") -> base
            base.endsWith("/chat/completions") -> base.removeSuffix("/chat/completions") + "/models"
            base.endsWith("/v1") -> "$base/models"
            else -> "$base/v1/models"
        }
        val headers = if (key.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key")
        val result = linkedMapOf<String, RemoteModel>()
        var after: String? = null
        var pages = 0
        do {
            val url = if (after.isNullOrBlank()) modelsUrl else modelsUrl + "?after=" + URLEncoder.encode(after, "UTF-8")
            val root = getJson(url, headers, key)
            val data = root.optJSONArray("data")
            for (i in 0 until (data?.length() ?: 0)) {
                val item = data!!.optJSONObject(i) ?: continue
                val id = item.optString("id").trim()
                if (id.isNotBlank()) result[id] = RemoteModel(id, id)
            }
            val hasMore = root.optBoolean("has_more", false)
            after = if (hasMore && (data?.length() ?: 0) > 0) data!!.optJSONObject(data.length() - 1)?.optString("id") else null
            pages++
        } while (after != null && pages < 20)
        return result.values.sortedBy { it.id.lowercase() }
    }

    private fun getJson(url: String, headers: Map<String, String>, secret: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val safeBody = ErrorMapper.redact(body, secret).take(500)
                val message = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: safeBody
                throw HttpStatusException(code, message)
            }
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
