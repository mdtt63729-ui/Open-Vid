package com.openvid.ai.provider

/** Registry of provider adapters. Add a new provider by registering another [AIProvider]. */
class AIProviderManager(keys: SecureKeyStore, settings: SettingsStore) {
    private val map = LinkedHashMap<String, AIProvider>()
    init {
        register(GeminiProvider(apiKey = { keys.get("gemini") }))
        register(OpenAICompatibleProvider({ keys.get("openai_compat") }, { settings.snapshot().baseUrl }))
    }
    fun register(p: AIProvider) { map[p.id] = p }
    fun get(id: String): AIProvider = map[id] ?: map.values.first()
    fun all(): List<AIProvider> = map.values.toList()
}
