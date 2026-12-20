package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The accent colours: reds only, after classic BMW interiors (owner's call, 20 Dec 2026). Dash red,
 * the first, is the default. The other two are named after factory leathers: Imola Red Nappa (E46
 * M3, 2000 to 2006, trim N5IM) and Cardinal Red Bison (E30 M3, 1986 to 1989). BMW publishes no
 * screen colour for either, so these values are our own, kept bright enough for 3:1 against the
 * darkest panels (WCAG 1.4.11); the real leathers are deeper.
 */
val ACCENTS = listOf(
    "Dash red" to Color(0xFFE8261C),
    "Imola red" to Color(0xFFD42A2A),
    "Cardinal red" to Color(0xFFD01F45),
)

/** WCAG relative luminance. */
fun Color.lum(): Float {
    fun ch(c: Float) = if (c <= 0.03928f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    return 0.2126f * ch(red) + 0.7152f * ch(green) + 0.0722f * ch(blue)
}

fun contrast(a: Color, b: Color): Float {
    val la = a.lum()
    val lb = b.lum()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** Near-black, for labels on fills that are too light for light text (none of the reds needs it today). */
val InkDark = Color(0xFF141518)

/** [Ink.strong] by day and at night. */
val InkStrongDay = Color(0xFFE6E8EB)
val InkStrongNight = Color(0xFFBCC0C6)

/** The near-white of the symbols on app faces. */
val FaceInk = Color(0xFFF6F7F9)

/** For a label that crosses a fade: whichever of [light] and [dark] is better at its worst point. */
fun inkOver(fills: List<Color>, light: Color, dark: Color = InkDark): Color =
    if (fills.minOf { contrast(light, it) } >= fills.minOf { contrast(dark, it) }) light else dark

/** A vertical fill behind a label, and the colour at the label's height. */
data class Band(val top: Color, val bottom: Color) {
    val mid: Color get() = lerp(top, bottom, 0.5f)
}

/** Something drawn on an accent-coloured fill: the shades behind it and the light colour it would use. */
class AccentLabel(val name: String, val fills: List<Color>, val light: Color, val symbol: Boolean = false) {
    fun worst(ink: Color): Float = fills.minOf { contrast(ink, it) }
}

/**
 * The shades behind labels on everything filled with the accent colour. They are darker than the
 * accent itself, and darker again at night, so a label's colour has to be chosen against these and
 * not against the accent. The drawing code takes its shades from here, and the labels take their
 * colour from [label], [listRowInk], [faceInk] and [swatchInk]; AccentInkTest checks every accent
 * by day and by night.
 */
object AccentFill {
    private fun Color.dark(t: Float) = lerp(this, Color.Black, t)

    /**
     * Extra darkening for lighter accents (luminance over 0.2). None of the reds is that light; it
     * stays so that a lighter accent added later still gets fills that text reads well on.
     */
    private fun Color.extra() = maxOf(0f, lum() - 0.2f) * 0.55f

    private fun Color.shade(night: Boolean, byDay: Float, atNight: Float) = if (night) dark(atNight + extra()) else dark(byDay)

    /** Title tab, selected Settings row and selected segment, below the shine in the top quarter. */
    fun band(accent: Color, night: Boolean): Color = accent.shade(night, 0.30f, 0.40f)

    /** The main button on a sheet (Done, Reset). */
    fun sheetButton(accent: Color, night: Boolean) = Band(accent.shade(night, 0.07f, 0.30f), accent.shade(night, 0.20f, 0.40f))

    /** The main button in the My car editor (Save). */
    fun editorButton(accent: Color, night: Boolean) = Band(accent.shade(night, 0.15f, 0.30f), accent.shade(night, 0.35f, 0.45f))

    /**
     * The CarPlay row of the All apps list, which fades to the right: its left end. Its label
     * crosses the fade, so lighter accents are darkened here by day as well.
     */
    fun listRowStart(accent: Color, night: Boolean): Color = accent.dark(accent.extra() + if (night) 0.45f else 0.25f)

    /** The same row at [LIST_ROW_MID] of its width, where the fade to nothing begins. */
    fun listRowMid(accent: Color, night: Boolean): Color = accent.dark(accent.extra() + if (night) 0.60f else 0.45f)

    const val LIST_ROW_MID = 0.55f

    /** The CarPlay app face: a shine at the top, then flat from [FACE_FLAT] of the way down. */
    fun faceTop(accent: Color): Color = lerp(accent, Color.White, 0.12f)
    fun faceFlat(accent: Color): Color = accent.dark(0.30f)
    const val FACE_FLAT = 0.45f

    private fun strong(night: Boolean) = if (night) InkStrongNight else InkStrongDay
    private fun white(night: Boolean) = if (night) InkStrongNight else Color.White

    /**
     * The labels that can share a screen. They take one answer between them, so a sheet never
     * shows a dark title next to a light button.
     */
    fun family(accent: Color, night: Boolean): List<AccentLabel> = listOf(
        AccentLabel("Tab and Settings row", listOf(band(accent, night)), strong(night)),
        AccentLabel("Segment", listOf(band(accent, night)), white(night)),
        AccentLabel("Sheet button", listOf(sheetButton(accent, night).mid), white(night)),
        AccentLabel("My car button", listOf(editorButton(accent, night).mid), strong(night)),
    )

    /** True where near-black reads better than light text at the worst of the accent fills. */
    fun darkLabels(accent: Color, night: Boolean): Boolean {
        val all = family(accent, night)
        return all.minOf { it.worst(InkDark) } > all.minOf { it.worst(it.light) }
    }

    /** The colour for a label on one of the accent fills: [light], or near-black for all of them. */
    fun label(accent: Color, night: Boolean, light: Color): Color = if (darkLabels(accent, night)) InkDark else light

    /**
     * The CarPlay row's label. It starts past the icon, about a quarter of the way from
     * [listRowStart] to [listRowMid], and may run to the middle. Past the middle the row fades into
     * the dark screen, so where this answers near-black the label has to stop at the middle.
     */
    fun listRowLabel(accent: Color, night: Boolean): AccentLabel {
        val a = listRowStart(accent, night)
        val b = listRowMid(accent, night)
        return AccentLabel("List row", listOf(lerp(a, b, 0.24f), b), strong(night))
    }

    fun listRowInk(accent: Color, night: Boolean): Color = listRowLabel(accent, night).let { inkOver(it.fills, it.light) }

    /** The symbol on the CarPlay face, which fills its middle half. */
    fun faceSymbol(accent: Color): AccentLabel = AccentLabel(
        "CarPlay face",
        listOf(lerp(faceTop(accent), faceFlat(accent), 0.23f / FACE_FLAT), faceFlat(accent)),
        FaceInk,
        symbol = true,
    )

    fun faceInk(accent: Color): Color = faceSymbol(accent).let { inkOver(it.fills, it.light) }

    /** The round swatch in Settings: lit from the top left, a little shaded at the bottom right. */
    fun swatchLit(color: Color): Color = lerp(color, Color.White, 0.30f)
    fun swatchShaded(color: Color): Color = color.dark(0.30f)

    /** The tick on the selected swatch, which covers the middle of it. */
    fun swatchTick(color: Color): AccentLabel = AccentLabel(
        "Swatch tick",
        listOf(lerp(swatchLit(color), color, 0.2f), color, lerp(color, swatchShaded(color), 0.3f)),
        Color.White,
        symbol = true,
    )

    fun swatchInk(color: Color): Color = swatchTick(color).let { inkOver(it.fills, it.light) }

    /** Everything drawn on the accent, with the colour it gets, for the contrast test. */
    fun everything(accent: Color, night: Boolean): List<Pair<AccentLabel, Color>> =
        family(accent, night).map { it to label(accent, night, it.light) } +
            (listRowLabel(accent, night) to listRowInk(accent, night)) +
            (faceSymbol(accent) to faceInk(accent)) +
            (swatchTick(accent) to swatchInk(accent))
}
