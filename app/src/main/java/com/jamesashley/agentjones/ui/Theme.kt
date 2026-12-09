package com.jamesashley.agentjones.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.pico.spatial.ui.design.LocalContentColor
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.defaultColorScheme

/** Chapter 1's colours: a terminal at night. Black glass, cyan signal, a warm amber for the Harness. */
object Ink {
    val Ground = Color(0xFF050B10)
    val Raised = Color(0xFF0C1A22)
    val Line = Color(0xFF1E4552)
    val Cyan = Color(0xFF40F2FF)
    val CyanDim = Color(0xFF2A9DAA)
    val Text = Color(0xFFDDF7FA)
    val Text2 = Color(0xFF8FB9C0)
    val Amber = Color(0xFFFFB648)
    val User = Color(0xFF16303A)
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
