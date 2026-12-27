package com.lagradost.api

import android.content.Context
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI

/**
 * The providers the engine has loaded, in the shape the app needs: a name, a base url
 * and the live object it can call for home, search, details and sources.
 *
 * These are the real CloudStream [MainAPI] objects the extensions register in
 * [APIHolder.allProviders], so a .cs3 extension is used exactly like any other provider.
 */
object CloudStreamProviders {

    data class Provider(
        val internalName: String,
        val name: String,
        val mainUrl: String,
        val api: MainAPI
    )

    /** Every provider currently registered by a loaded extension. */
    fun all(): List<Provider> {
        val list: List<MainAPI> = runCatching {
            val all = APIHolder.allProviders
            all.withLock { all.toList() }
        }.getOrDefault(emptyList())
        return list.mapNotNull { api ->
            val name = runCatching { api.name }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: api.javaClass.simpleName
            val url = runCatching { api.mainUrl }.getOrNull().orEmpty()
            val internal = runCatching { PluginLoader.internalNameOf(api) }.getOrNull() ?: name
            Provider(internal, name, url, api)
        }
    }

    fun count(): Int = all().size

    fun names(): List<String> = all().map { it.name }

    /** One-line summary for the settings screen and the log. */
    fun summary(): String {
        val list = all()
        if (list.isEmpty()) return "no extensions loaded"
        return list.joinToString(", ") { it.name }
    }

    /** Loads the saved .cs3 files, then reports what came up. */
    fun loadSaved(context: Context): Int = RepoPipeline.loadSaved(context)
}
