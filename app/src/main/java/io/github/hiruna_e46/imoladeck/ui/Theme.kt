package io.github.hiruna_e46.imoladeck.ui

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
import io.github.hiruna_e46.imoladeck.ui.theme.AccentPalette
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeToken
import kotlin.math.roundToInt

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

fun Color.mix(other: Color, t: Float): Color = lerp(this, other, t)

/**
 * Text colours, kept for the screens that have not moved to [Palette] yet: each one forwards to
 * the token of the same name (`Ink.text` is `Palette.inkText`). Same values, day and night.
 */
@Deprecated("Use Palette.ink*", ReplaceWith("Palette", "io.github.hiruna_e46.imoladeck.ui.theme.Palette"))
object Ink {
    val text: Color get() = Palette.inkText
    val strong: Color get() = Palette.inkStrong
    val bright: Color get() = Palette.inkBright
    val sec: Color get() = Palette.inkSec
    val soft: Color get() = Palette.inkSoft
    val muted: Color get() = Palette.inkMuted
    val hint: Color get() = Palette.inkHint
    val faint: Color get() = Palette.inkFaint

    /** The old app picker's row dividers; goes with them (the AppChooser has none). */
    @Deprecated("AppChooser rows have no dividers")
    val line = Color(0xFF26292E)
}

/**
 * Settings › Display › Text size, applied by [text]. The screen's own font scale is left alone:
 * changing it crashes the launcher on the AC8257.
 */
object TextScale {
    /** Set once at start-up; reading its Text size here makes each label recompose when it changes. */
    var prefs: io.github.hiruna_e46.imoladeck.Prefs? = null
    val factor: Float get() = when {
        prefs?.smallTitles == true -> SMALL_TEXT
        prefs?.largeText == true -> LARGE_TEXT
        else -> 1f
    }

    /** [size] at the chosen Text size, never under [TEXT_FLOOR] for text at or over it. */
    @Deprecated("Use text(TypeScale.x)")
    @Suppress("DEPRECATION")
    fun scaled(size: Int): Float = (size * factor).let { if (size >= TEXT_FLOOR) maxOf(it, TEXT_FLOOR.toFloat()) else it }
}

/** Text size › Large: every style 15% bigger. (Small, [SMALL_TEXT], is in Parts.kt until the title bars move.) */
const val LARGE_TEXT = 1.15f

@Deprecated("The floor is the type scale itself: nothing under TypeScale.body")
const val TEXT_FLOOR = 20

@Deprecated("Use text(TypeScale.x)")
@Suppress("DEPRECATION")
fun ts(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Ink.text) =
    TextStyle(fontFamily = Barlow, fontSize = TextScale.scaled(size).sp, fontWeight = weight, color = color)

/**
 * A type style at the chosen Text size. Medium is the table in tokens.json; Large is x1.15 for every
 * style; Small shrinks only display and title-l (x0.88), so nothing is drawn under the 32 / 24
 * floor. The line height grows with the size by the same number of points: scaled size plus the
 * token's (line - size), which gives the design system's numbers at every Text size.
 * [tabular] sets figures of one width (the clock, progress times, the diagnostics tables).
 */
fun text(t: TypeToken, color: Color = Palette.inkText, weight: FontWeight = t.weight, tabular: Boolean = false): TextStyle {
    val f = TextScale.factor
    val size = if (f < 1f && !t.shrinksAtSmall) t.size else (t.size * f).roundToInt()
    return TextStyle(
        fontFamily = Barlow,
        fontSize = size.sp,
        lineHeight = (size + t.lineHeight - t.size).sp,
        fontWeight = weight,
        color = color,
        fontFeatureSettings = if (tabular) "tnum" else null,
    )
}

/** Title-tab fill. Primary: accent, deepened below the top quarter so light labels stay readable. */
fun tabFill(primary: Boolean, accent: Color): Brush {
    val night = Night.on
    return if (primary) {
        val band = AccentPalette.accentBand(accent, night)
        Brush.verticalGradient(0f to AccentPalette.accentTabTop(accent, night), 0.26f to band, 1f to band)
    } else if (night) {
        Brush.verticalGradient(listOf(Palette.tabNeutralTop, Palette.tabNeutralBottom))
    } else {
        Brush.verticalGradient(0f to Palette.tabNeutralTop, 0.5f to Palette.tabNeutralMid, 1f to Palette.tabNeutralBottom)
    }
}
