package com.jamesashley.agentjones.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.pico.spatial.ui.design.LocalContentColor
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.defaultColorScheme

/** Chapter 1's colours: a terminal at night. Black glass, cyan signal, a warm amber for the Harness. */
/**
 * The interface's colours. In chapter 5's film-noir look every panel goes black and white (read each time it is drawn;
 * the panels redraw on [com.jamesashley.agentjones.Game.tick]).
 */
object Ink {
    private val noir get() = com.jamesashley.agentjones.Game.look == com.jamesashley.agentjones.core.Look.NOIR
    val Ground get() = if (noir) Color(0xFF0D0D0D) else Color(0xFF050B10)
    val Raised get() = if (noir) Color(0xFF1E1E1E) else Color(0xFF0C1A22)
    val Line get() = if (noir) Color(0xFF4A4A4A) else Color(0xFF1E4552)
    val Cyan get() = if (noir) Color(0xFFF2F2F2) else Color(0xFF40F2FF)
    val CyanDim get() = if (noir) Color(0xFF9C9C9C) else Color(0xFF2A9DAA)
    val Text get() = if (noir) Color(0xFFE2E2E2) else Color(0xFFDDF7FA)
    val Text2 get() = if (noir) Color(0xFF999999) else Color(0xFF8FB9C0)
    val Amber get() = if (noir) Color(0xFFC9C9C9) else Color(0xFFFFB648)
    val User get() = if (noir) Color(0xFF2C2C2C) else Color(0xFF16303A)
    val Red = Color(0xFFFF5A5A)
}

private val Scheme = defaultColorScheme(
    fillPrimary = Ink.Cyan,
    fillSecondary = Ink.Raised,
    fillTertiary = Ink.Raised,
    fillLight = Ink.Raised,
    labelPrimaryLight = Ink.Ground,
    labelPrimary = Ink.Text,
    labelSecondary = Ink.Text2,
    labelTertiary = Ink.Text2,
    labelQuaternary = Ink.Text2,
    lightenHover = Color(0.6f, 1f, 1f, 0.14f),
    lightenPressed = Color(0.6f, 1f, 1f, 0.26f),
    error = Ink.Red,
    alert = Ink.Amber,
    passable = Ink.Cyan,
    interaction = Ink.Cyan,
    dividerLine = Ink.Line,
)

@Composable
fun JonesTheme(content: @Composable () -> Unit) = PicoTheme(colorScheme = Scheme) {
    CompositionLocalProvider(LocalContentColor provides Ink.Text, content = content)
}
