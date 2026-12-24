package com.jamesashley.agentjones

import androidx.compose.runtime.key
import com.jamesashley.agentjones.ui.GameScreen
import com.jamesashley.agentjones.ui.JonesTheme
import com.pico.spatial.ui.foundation.dsl.DefaultStage
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultStage {
            JonesTheme {
                // Restart rebuilds the whole scene from scratch.
                key(Game.generation) { GameScreen() }
            }
        }
    }
