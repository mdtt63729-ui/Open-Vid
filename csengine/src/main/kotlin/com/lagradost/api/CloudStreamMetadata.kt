package com.lagradost.api

import android.content.Context

/**
 * Name/icon/description of the .cs3 extensions installed from a repository list.
 *
 * A repository's plugins.json carries an iconUrl and a description per entry, but a .cs3
 * file itself does not, so they are remembered here at install time and shown in the
 * plugin list (the same way a JavaScript plugin shows its logo).
 */
object CloudStreamMetadata {

    private const val PREFS = "cs_meta"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(context: Context, internalName: String, iconUrl: String?, description: String?, version: Int) {
        if (internalName.isBlank()) return
        prefs(context).edit()
            .putString("icon_$internalName", iconUrl.orEmpty())
            .putString("desc_$internalName", description.orEmpty())
            .putInt("ver_$internalName", version)
            .apply()
    }

    fun iconUrl(context: Context, internalName: String): String? =
        prefs(context).getString("icon_$internalName", null)?.takeIf { it.isNotBlank() }

    fun description(context: Context, internalName: String): String? =
        prefs(context).getString("desc_$internalName", null)?.takeIf { it.isNotBlank() }

    fun version(context: Context, internalName: String): Int =
        prefs(context).getInt("ver_$internalName", 1)

    fun forget(context: Context, internalName: String) {
        prefs(context).edit()
            .remove("icon_$internalName")
            .remove("desc_$internalName")
            .remove("ver_$internalName")
            .apply()
    }
}
