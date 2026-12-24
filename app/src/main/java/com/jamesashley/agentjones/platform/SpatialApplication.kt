package com.jamesashley.agentjones.platform

import android.app.Application
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.mainApp
import com.pico.spatial.ui.foundation.dsl.launch

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Game.init(this)
        launch(::mainApp)
    }
}
