package com.jamesashley.agentjones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.layout.zOffset
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material

/** Size of the glass lab's test panel, dp. */
val GLASSLAB_DP = 1100 to 300

/**
 * The glass lab's test panel (scene/GlassLab.kt): five tiles, the system's frosted glass at Thin, Regular, Thick and
 * Thickest (each under a faint aqua tint), and a plain translucent tile with no system glass. Each tile has a
 * floating layer lifted 24 px by `zOffset`: does it stand off the glass?
 */
@Composable
fun GlassLabPanel() {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        val shape = RoundedCornerShape(18.dp)
        val styles = listOf(Material.Thin to "THIN", Material.Regular to "REGULAR", Material.Thick to "THICK", Material.Thickest to "THICKEST", null to "NO GLASS")
        for ((style, name) in styles) {
            val glass = if (style != null) Modifier.clip(shape).backgroundMaterial(enable = true, style = style).background(Color(0x1A9FE8FF))
                else Modifier.clip(shape).background(Color(0x80061418))
            Box(Modifier.size(200.dp, 300.dp).then(glass).border(1.dp, Color(0x80C8F4FF), shape)) {
                Column(Modifier.padding(16.dp)) {
                    Text(name, color = Color(0xFFE6FBFF), fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("light on glass", color = Color(0xCCE6FBFF), fontSize = 16.sp)
                }
                Box(Modifier.align(Alignment.Center).zOffset { 24f }.size(140.dp, 90.dp).border(1.5.dp, Color(0xFF7FF3FF), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                    Text("FLOATS +24", color = Color(0xFF7FF3FF), fontSize = 16.sp)
                }
            }
        }
    }
}
