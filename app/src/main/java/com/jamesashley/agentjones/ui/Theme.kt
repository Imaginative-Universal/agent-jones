package com.jamesashley.agentjones.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.pico.spatial.ui.design.LocalContentColor
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.defaultColorScheme

/**
 * The interface's colours ("Lightwork", the design refresh of 16 December): light on frosted glass. Ice-white text, one
 * aqua accent, coral for a warning; the Harness keeps its amber. In chapter 5's film-noir look every panel goes silver
 * glass, black and white (read each time it is drawn; the panels redraw on [com.jamesashley.agentjones.Game.tick]).
 * The names are the old ones (Cyan is the accent) so every panel keeps its calls.
 */
object Ink {
    private val noir get() = com.jamesashley.agentjones.Game.look == com.jamesashley.agentjones.core.Look.NOIR
    /** The darkest ink: text on a lit accent. */
    val Ground get() = if (noir) Color(0xFF0D0D0D) else Color(0xFF041016)
    /** A lifted surface on the glass: a button, a field. Translucent, so the frost shows through. */
    val Raised get() = if (noir) Color(0x38FFFFFF) else Color(0x30A6E9F2)
    /** A hairline. */
    val Line get() = if (noir) Color(0x66FFFFFF) else Color(0x6690DDE6)
    val Cyan get() = if (noir) Color(0xFFF4F4F4) else Color(0xFF7FF7EA)
    val CyanDim get() = if (noir) Color(0xFFA8A8A8) else Color(0xFF58BDB8)
    val Text get() = if (noir) Color(0xFFEDEDED) else Color(0xFFF0FAFF)
    val Text2 get() = if (noir) Color(0xFFB0B0B0) else Color(0xFFA9C9D0)
    val Amber get() = if (noir) Color(0xFFCFCFCF) else Color(0xFFFFB648)
    /** The user's messages: a faint wash of the accent. */
    val User get() = if (noir) Color(0x33FFFFFF) else Color(0x2E7FF7EA)
    val Red = Color(0xFFFF7A66)
    /** The glass's own tint over the system frost: top and bottom of a plate. */
    val TintTop get() = if (noir) Color(0x8C1A1A1A) else Color(0x8F0B2430)
    val TintLow get() = if (noir) Color(0xB30A0A0A) else Color(0xB8051318)
}

/**
 * The display face: Rajdhani (Indian Type Foundry, SIL Open Font License 1.1, assets/licenses/Rajdhani-OFL.txt), for
 * titles, labels and numbers in Latin script. Body text and all Chinese stay in the system face, which reads better at
 * headset resolution.
 */
val Display = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.jamesashley.agentjones.R.font.rajdhani_medium, androidx.compose.ui.text.font.FontWeight.Medium),
    androidx.compose.ui.text.font.Font(com.jamesashley.agentjones.R.font.rajdhani_semibold, androidx.compose.ui.text.font.FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(com.jamesashley.agentjones.R.font.rajdhani_bold, androidx.compose.ui.text.font.FontWeight.Bold),
)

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
