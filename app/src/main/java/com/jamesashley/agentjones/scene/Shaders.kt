package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial

/**
 * Agent Jones's Shader Graph materials, from the bundle tools/shaders/pack.ps1 writes (Hologram: the chapter 5
 * Vitruvian figure). The route is D:/Source/Repos/PICO-SHADER-GRAPH.md; this loader is off-the-page's.
 *
 * A loaded material can't be copied: [load] makes a new instance each call. The first load of a session takes a few
 * hundred milliseconds on the main thread, so it is done while the scene is built, never in the frame loop. A missing
 * bundle or material is logged and the effect is left out.
 */
object Shaders {
    private const val BUNDLE = "asset://agentjonesshaders.bundle"
    private var bundle: AssetBundle? = null
    private var failed = false
    /** The 6.2 Editor writes `Scenes/<scene>/Root/...`, the 6.1 Editor `<scene>/Root/...`: whichever answers is kept. */
    private var prefix: String? = null

    private fun bundle(): AssetBundle? {
        bundle?.let { return it }
        if (failed) return null
        val t0 = System.nanoTime()
        return runCatching { AssetBundle.load(BUNDLE) }
            .onSuccess { bundle = it; Log.i(Game.TAG, "shaders: bundle open in %.0f ms".format((System.nanoTime() - t0) / 1e6)) }
            .onFailure { failed = true; Log.w(Game.TAG, "shaders: no bundle: $it") }
            .getOrNull()
    }

    /** A new instance of the material called [name], or null. Main thread. */
    fun load(name: String): ShaderGraphMaterial? {
        val b = bundle() ?: return null
        val scene = name.lowercase()
        val t0 = System.nanoTime()
        for (p in prefix?.let { listOf(it) } ?: listOf("Scenes/", "")) {
            val m = runCatching { ShaderGraphMaterial.loadFromAssetBundle(b, "$p$scene/Root/${name}Card/$name") }.getOrNull() ?: continue
            if (prefix == null) prefix = p
            Log.i(Game.TAG, "shaders: $name in %.0f ms %s".format((System.nanoTime() - t0) / 1e6, runCatching { m.getParameterNames().toList() }.getOrDefault(emptyList())))
            return m
        }
        Log.w(Game.TAG, "shaders: $name did not load")
        return null
    }
}
