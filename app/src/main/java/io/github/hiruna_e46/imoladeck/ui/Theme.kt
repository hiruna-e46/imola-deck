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
}

/** Text size › Large: every style 15% bigger. */
const val LARGE_TEXT = 1.15f

/**
 * Text size › Small: every style at 85%, Android's own Small font size (AOSP Settings offers 0.85,
 * 1, 1.15 and 1.3). Small is the driver's own choice, so it may go under the 32 / 24 floor that
 * Medium and Large keep.
 */
const val SMALL_TEXT = 0.85f

/**
 * A type style at the chosen Text size. Medium is the table in tokens.json; Small is x0.85 and
 * Large x1.15, for every style. The line height grows with the size by the same number of points:
 * scaled size plus the token's (line - size), which gives the design system's numbers at every
 * Text size. [tabular] sets figures of one width (the clock, progress times, the diagnostics tables).
 */
fun text(t: TypeToken, color: Color = Palette.inkText, weight: FontWeight = t.weight, tabular: Boolean = false): TextStyle {
    val size = (t.size * TextScale.factor).roundToInt()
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
