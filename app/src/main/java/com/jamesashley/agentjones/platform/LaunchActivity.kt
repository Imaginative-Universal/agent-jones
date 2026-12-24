package com.jamesashley.agentjones.platform

import android.content.pm.PackageManager
import android.os.Bundle
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

/**
 * The Stage's stub Activity. The game itself is declared in Main.kt. Asks for spatial data (the room scan: circuits on
 * the real walls, see [Walls]) and hand tracking; the system shows its own cards. Refused, the game draws a virtual room.
 */
class LaunchActivity : SpatialLaunchActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val missing = listOf(SPATIAL_PERMISSION, HAND_PERMISSION).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) runCatching { requestPermissions(missing.toTypedArray(), 1) }
    }
}
