package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.hiruna_e46.imoladeck.ui.theme.ACCENTS as THEME_ACCENTS
import io.github.hiruna_e46.imoladeck.ui.theme.AccentFill as ThemeAccentFill
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.contrast as themeContrast
import io.github.hiruna_e46.imoladeck.ui.theme.inkOver as themeInkOver
import io.github.hiruna_e46.imoladeck.ui.theme.lum as themeLum

// The accent maths moved to ui/theme/AccentPalette.kt with the design-system tokens. These
// forwarders keep the screens building until each one moves to the theme package; the clean-up
// package deletes this file.

@Deprecated("Moved to ui.theme", ReplaceWith("ACCENTS", "io.github.hiruna_e46.imoladeck.ui.theme.ACCENTS"))
val ACCENTS: List<Pair<String, Color>> get() = THEME_ACCENTS

@Deprecated("Moved to ui.theme", ReplaceWith("lum()", "io.github.hiruna_e46.imoladeck.ui.theme.lum"))
fun Color.lum(): Float = themeLum()

@Deprecated("Moved to ui.theme", ReplaceWith("contrast(a, b)", "io.github.hiruna_e46.imoladeck.ui.theme.contrast"))
fun contrast(a: Color, b: Color): Float = themeContrast(a, b)

@Deprecated("Use Palette.inkDark", ReplaceWith("Palette.inkDark", "io.github.hiruna_e46.imoladeck.ui.theme.Palette"))
val InkDark: Color get() = Palette.inkDark

@Deprecated("Use Palette.inkStrong", ReplaceWith("Palette.inkStrong", "io.github.hiruna_e46.imoladeck.ui.theme.Palette"))
val InkStrongDay = Color(0xFFE6E8EB)

@Deprecated("Use Palette.inkStrong", ReplaceWith("Palette.inkStrong", "io.github.hiruna_e46.imoladeck.ui.theme.Palette"))
val InkStrongNight = Color(0xFFBCC0C6)

@Deprecated("Use Palette.inkFace", ReplaceWith("Palette.inkFace", "io.github.hiruna_e46.imoladeck.ui.theme.Palette"))
val FaceInk: Color get() = Palette.inkFace

@Deprecated("Moved to ui.theme", ReplaceWith("inkOver(fills, light, dark)", "io.github.hiruna_e46.imoladeck.ui.theme.inkOver"))
fun inkOver(fills: List<Color>, light: Color, dark: Color = Palette.inkDark): Color = themeInkOver(fills, light, dark)

@Deprecated("Moved to ui.theme", ReplaceWith("Band", "io.github.hiruna_e46.imoladeck.ui.theme.Band"))
typealias Band = io.github.hiruna_e46.imoladeck.ui.theme.Band

@Deprecated("Moved to ui.theme", ReplaceWith("AccentLabel", "io.github.hiruna_e46.imoladeck.ui.theme.AccentLabel"))
typealias AccentLabel = io.github.hiruna_e46.imoladeck.ui.theme.AccentLabel

/** Forwards to ui.theme.AccentFill. Tokens: AccentPalette in the same package. */
@Deprecated("Moved to ui.theme; for a token use AccentPalette")
object AccentFill {
    fun band(accent: Color, night: Boolean): Color = ThemeAccentFill.band(accent, night)
    fun sheetButton(accent: Color, night: Boolean) = ThemeAccentFill.sheetButton(accent, night)

    /**
     * The old darker My car editor button. Kept only until the editor moves to PrimaryButton (its
     * tokens, accent-editor-top/-bottom, are retired); not in the contrast family any more.
     */
    @Deprecated("The My car editor uses PrimaryButton")
    fun editorButton(accent: Color, night: Boolean): io.github.hiruna_e46.imoladeck.ui.theme.Band {
        fun shade(byDay: Float, atNight: Float): Color {
            val extra = maxOf(0f, accent.themeLum() - 0.2f) * 0.55f
            return lerp(accent, Color.Black, if (night) atNight + extra else byDay)
        }
        return io.github.hiruna_e46.imoladeck.ui.theme.Band(shade(0.15f, 0.30f), shade(0.35f, 0.45f))
    }

    fun listRowStart(accent: Color, night: Boolean): Color = ThemeAccentFill.listRowStart(accent, night)
    fun listRowMid(accent: Color, night: Boolean): Color = ThemeAccentFill.listRowMid(accent, night)
    const val LIST_ROW_MID = ThemeAccentFill.LIST_ROW_MID
    fun faceTop(accent: Color): Color = ThemeAccentFill.faceTop(accent)
    fun faceFlat(accent: Color): Color = ThemeAccentFill.faceFlat(accent)
    const val FACE_FLAT = ThemeAccentFill.FACE_FLAT
    fun label(accent: Color, night: Boolean, light: Color): Color = ThemeAccentFill.label(accent, night, light)
    fun darkLabels(accent: Color, night: Boolean): Boolean = ThemeAccentFill.darkLabels(accent, night)
    fun listRowInk(accent: Color, night: Boolean): Color = ThemeAccentFill.listRowInk(accent, night)
    fun faceInk(accent: Color): Color = ThemeAccentFill.faceInk(accent)
    fun swatchLit(color: Color): Color = ThemeAccentFill.swatchLit(color)
    fun swatchShaded(color: Color): Color = ThemeAccentFill.swatchShaded(color)
    fun swatchInk(color: Color): Color = ThemeAccentFill.swatchInk(color)
}
