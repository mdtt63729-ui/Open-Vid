package com.openvid.ai.provider

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class AgentSettings(
    val providerId: String, val model: String, val systemPrompt: String,
    val enableWebSearch: Boolean, val includeThoughts: Boolean, val baseUrl: String,
    val enableCode: Boolean = false, val dynamicColor: Boolean = false, val colorfulIcons: Boolean = true,
)

/** Non-secret settings only. Secrets live in [SecureKeyStore]. */
class SettingsStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("agent_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AgentSettings> = _state
    fun snapshot() = _state.value

    fun modelFor(provider: String) = prefs.getString("model_$provider", null) ?: if (provider == "gemini") "gemini-2.5-flash" else "gpt-4o-mini"

    private fun load(): AgentSettings {
        val p = prefs.getString("provider", "gemini") ?: "gemini"
        return AgentSettings(p, modelFor(p), prefs.getString("system", "") ?: "", prefs.getBoolean("web", false), prefs.getBoolean("thoughts", false),
            prefs.getString("base_url", "https://api.openai.com/v1") ?: "https://api.openai.com/v1", prefs.getBoolean("code", false), prefs.getBoolean("dynamic", false), prefs.getBoolean("colorful_icons", true))
    }

    fun save(s: AgentSettings) {
        prefs.edit().putString("provider", s.providerId).putString("model_${s.providerId}", s.model).putString("system", s.systemPrompt)
            .putBoolean("web", s.enableWebSearch).putBoolean("thoughts", s.includeThoughts).putString("base_url", s.baseUrl)
            .putBoolean("code", s.enableCode).putBoolean("dynamic", s.dynamicColor).putBoolean("colorful_icons", s.colorfulIcons).apply()
        _state.value = s
    }
}
