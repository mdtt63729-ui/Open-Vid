package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources

/**
 * The CloudStream `Plugin` base class.
 *
 * It lives in CloudStream's app module, not in the `library` artifact, but every .cs3
 * extension extends it (`class X : Plugin()`) — so the engine provides it here with the
 * same shape: `load(context)` defaults to `load()`, and `resources` / `openSettings` exist
 * for extensions that use them.
 */
abstract class Plugin : BasePlugin() {

    @Throws(Throwable::class)
    open fun load(context: Context) {
        load()
    }

    /** Resources of the .cs3, filled in when its manifest asks for requiresResources. */
    var resources: Resources? = null

    /** Optional settings button hook some extensions set inside load(). */
    var openSettings: ((context: Context) -> Unit)? = null
}
