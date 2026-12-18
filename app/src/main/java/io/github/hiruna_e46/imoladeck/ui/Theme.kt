package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.R

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

fun Color.mix(other: Color, t: Float): Color = lerp(this, other, t)

/**
 * Text colours: light greys, never pure white. At night they drop to dimmer greys that still pass
 * 7:1 on the panels. Only the symbols on icons and media buttons use [bright].
 */
object Ink {
    val text: Color get() = if (Night.on) Color(0xFFB0B4BA) else Color(0xFFD3D6DB)

    /** The selected row in Settings: a step lighter than [text]. */
    val strong: Color get() = if (Night.on) InkStrongNight else InkStrongDay
    val bright: Color get() = if (Night.on) Color(0xFFBCC0C6) else Color(0xFFF4F5F7)
    val title: Color get() = if (Night.on) Color(0xFFB8BCC2) else Color(0xFFD3D6DB)

    /** Secondary text: the date, sub-labels, small headings. */
    val sec: Color get() = if (Night.on) Color(0xFFA3A7AF) else Color(0xFFB8BCC2)
    val soft: Color get() = if (Night.on) Color(0xFF9EA2A9) else Color(0xFFC9CCD1)
    val muted: Color get() = if (Night.on) Color(0xFF8C9097) else Color(0xFFA3A7AF)

    /** Hints under a setting's name, and other small labels beside something brighter. */
    val hint: Color get() = if (Night.on) Color(0xFF8C9097) else Color(0xFFA6ABB3)
    val faint = Color(0xFF8F949C)
    val line = Color(0xFF26292E)

    /** Chrome highlights are capped at night so the rings don't glare. */
    val chromeTop: Color get() = if (Night.on) Color(0xFF9AA0A8) else Color(0xFFFAFBFC)
    val glowAlpha: Float get() = if (Night.on) 0.25f else 0.55f
}

/**
 * Settings › Display › Text size. Applied in [ts], so every label scales the same way. The screen's
 * own font scale is left alone: changing it crashes the launcher on the AC8257.
 */
object TextScale {
    /** Set once at start-up; reading its Text size here makes each label recompose when it changes. */
    var prefs: io.github.hiruna_e46.imoladeck.Prefs? = null
    val factor: Float get() = when {
        prefs?.smallTitles == true -> SMALL_TEXT
        prefs?.largeText == true -> LARGE_TEXT
        else -> 1f
    }

    /**
     * [size] at the chosen Text size. Text drawn at [TEXT_FLOOR] or more is what gets read while
     * driving, and Small never takes it below that; smaller text (captions, diagnostics) just scales.
     */
    fun scaled(size: Int): Float = (size * factor).let { if (size >= TEXT_FLOOR) maxOf(it, TEXT_FLOOR.toFloat()) else it }
}

const val LARGE_TEXT = 1.15f
const val TEXT_FLOOR = 20

fun ts(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Ink.text) =
    TextStyle(fontFamily = Barlow, fontSize = TextScale.scaled(size).sp, fontWeight = weight, color = color)

/** Title-tab fill. Primary: accent, deepened below the top quarter so light labels stay readable. */
fun tabFill(primary: Boolean, accent: Color): Brush = if (primary) {
    Brush.verticalGradient(
        0f to if (Night.on) accent else accent.mix(Color.White, 0.12f),
        0.26f to AccentFill.band(accent, Night.on),
        1f to AccentFill.band(accent, Night.on),
    )
} else if (Night.on) {
    Brush.verticalGradient(listOf(Color(0xFF2A2C31), Color(0xFF1E2024)))
} else {
    Brush.verticalGradient(0f to Color(0xFF4A4D54), 0.5f to Color(0xFF33363C), 1f to Color(0xFF24262A))
}
