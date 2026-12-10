package com.ai.kiss.videomz.generator.repo

import android.content.Context
import com.ai.kiss.videomz.generator.api.KissApi
import java.util.concurrent.Executors

/** Coin cost of each AI tool, taken from GET /api/images and cached; the defaults are used offline. */
object ToolCatalog {
    private const val PREFS = "tool_catalog"
    private val defaults = mapOf(
        "butt_enhancement" to 10,
        "try_on_clothes_pro" to 20,
        "breast_expansion" to 10,
        "lip_bite_expressions" to 15,
        "red_lip_gloss" to 10,
        "waist_slimming" to 10
    )
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun cost(id: String): Int = prefs?.getInt(id, -1)?.takeIf { it > 0 } ?: defaults[id] ?: 10

    /** Registers the device (welcome coins + balance) and refreshes the costs, in the background. */
    fun refreshAsync(context: Context) {
        val app = context.applicationContext
        Executors.newSingleThreadExecutor().execute {
            runCatching { KissApi.registerDevice(app) }
            runCatching {
                val costs = KissApi.catalogCosts()
                prefs?.edit()?.apply { costs.forEach { (id, c) -> putInt(id, c) } }?.apply()
            }
        }
    }
}
