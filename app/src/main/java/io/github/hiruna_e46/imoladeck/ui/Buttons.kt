package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.ui.theme.AccentPalette
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale

// The button family of the design system (PrimaryButton, NeutralButton and FlatKey pages):
// primary = the one filled accent button that moves the driver on; secondary = SecondaryButton, a
// faint white face with a 1 dp edge, for an action that matters but does not move on; tertiary =
// FlatKey, a word with its glyph and no face. Every one sits in a 76 dp touch area.

/** The 1 dp outline of a filled button. */
private val BORDER = 1.dp

/** The glyph inside a PrimaryButton (in the label's colour) or a SecondaryButton (in ink-soft). */
private val PRIMARY_GLYPH = 24.dp

/** Stroke of the glyphs on keys, a little heavier than the 1.8 default so they hold at 22 to 24. */
private const val KEY_STROKE = 2.2f

/** The family's three drawn heights: in a row 48, on a sheet 60, on a page 64 (with the larger label). */
enum class ButtonSize(val height: Dp) {
    Row(Dims.sizeControl),
    Sheet(Dims.sizeButtonSheet),
    Page(Dims.sizeButtonLarge),
}

/**
 * The one filled accent button on a screen: the action that moves the driver on (Done, Reset,
 * Allow, Next). Drawn [size] tall at radius 4 inside a 76 dp touch area; the press dims it to 0.78.
 * [glyph], when given, is drawn in the label's colour, before the label or, with [trailing], after it
 * (OPEN for a button that leaves Imola Deck). With [enabled] false it is drawn as an outline with a
 * muted label and takes no touches.
 */
@Composable
fun PrimaryButton(
    label: String,
    modifier: Modifier = Modifier,
    size: ButtonSize = ButtonSize.Sheet,
    glyph: String? = null,
    trailing: Boolean = false,
    a11y: String = label,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val accent = LocalPrefs.current.accent
    val night = Night.on
    val shape = RoundedCornerShape(Dims.radius4)
    val ink = if (enabled) AccentPalette.inkOnAccent(accent, night) else Palette.inkMuted
    val fill = remember(accent, night) {
        Brush.verticalGradient(listOf(AccentPalette.accentButtonTop(accent, night), AccentPalette.accentButtonBottom(accent, night)))
    }
    val style = text(if (size == ButtonSize.Page) TypeScale.bodyL else TypeScale.body, ink, FontWeight.SemiBold)
    Box(modifier.heightIn(min = Dims.sizeTouch).keyTouch(enabled, a11y, onClick), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .height(size.height)
                .widthIn(min = Dims.sizeButtonMinW)
                .then(if (enabled) Modifier.background(fill, shape) else Modifier)
                .border(BORDER, if (enabled) AccentPalette.primaryButtonBorder(accent, night) else Palette.buttonFlatBorder, shape)
                .padding(horizontal = Dims.space24),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dims.space10, Alignment.CenterHorizontally),
        ) {
            if (glyph != null && !trailing) Glyph(glyph, PRIMARY_GLYPH, ink, stroke = KEY_STROKE, fill = glyph in Glyphs.FILLED)
            BasicText(label, style = style, maxLines = 1)
            if (glyph != null && trailing) Glyph(glyph, PRIMARY_GLYPH, ink, stroke = KEY_STROKE, fill = glyph in Glyphs.FILLED)
        }
    }
}

/** The secondary button's face: white 7% to 3%, top to bottom. The same in day and night. */
private val SecondaryFace = Brush.verticalGradient(listOf(Palette.buttonFlatTop, Palette.buttonFlatBottom))

/**
 * The secondary button (the design system's NeutralButton look): a faint white face with a 1 dp
 * white edge and an ink-text Medium label, for an action that matters on the screen but is not the
 * one that moves the driver on (the My car editor's Choose photo, beside Done). Drawn [size] tall at
 * radius 4, at least 140 wide, inside a 76 dp touch area; the press dims it to 0.78. [glyph], when
 * given, is drawn in ink-soft, before the label or, with [trailing], after it. With [enabled] false
 * the face goes, the edge stays, the label and glyph turn ink-muted and it takes no touches.
 */
@Composable
fun SecondaryButton(
    label: String,
    modifier: Modifier = Modifier,
    size: ButtonSize = ButtonSize.Sheet,
    glyph: String? = null,
    trailing: Boolean = false,
    a11y: String = label,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(Dims.radius4)
    val glyphInk = if (enabled) Palette.inkSoft else Palette.inkMuted
    val style = text(
        if (size == ButtonSize.Page) TypeScale.bodyL else TypeScale.body,
        if (enabled) Palette.inkText else Palette.inkMuted,
        FontWeight.Medium,
    )
    Box(modifier.heightIn(min = Dims.sizeTouch).keyTouch(enabled, a11y, onClick), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .height(size.height)
                .widthIn(min = Dims.sizeButtonMinW)
                .then(if (enabled) Modifier.background(SecondaryFace, shape) else Modifier)
                .border(BORDER, Palette.buttonFlatBorder, shape)
                .padding(horizontal = Dims.space24),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dims.space10, Alignment.CenterHorizontally),
        ) {
            if (glyph != null && !trailing) Glyph(glyph, PRIMARY_GLYPH, glyphInk, stroke = KEY_STROKE, fill = glyph in Glyphs.FILLED)
            BasicText(label, style = style, maxLines = 1)
            if (glyph != null && trailing) Glyph(glyph, PRIMARY_GLYPH, glyphInk, stroke = KEY_STROKE, fill = glyph in Glyphs.FILLED)
        }
    }
}

/** A key's touch: [onClick] at a tap, or, with [enabled] false, a button that says it is off and takes no touches. */
private fun Modifier.keyTouch(enabled: Boolean, a11y: String, onClick: () -> Unit): Modifier = if (enabled) {
    tap(a11y, onClick = onClick)
} else {
    semantics {
        contentDescription = a11y
        role = Role.Button
        disabled()
    }
}

/** A FlatKey's drawn [height] and its [glyph] size. Every size takes the same 24/30 label. */
enum class FlatKeySize(val height: Dp, val glyph: Dp) {
    /** In a Settings row or a sheet line. */
    Row(Dims.sizeControl, 22.dp),

    /** In a sheet's footer, beside a PrimaryButton. */
    Sheet(Dims.sizeButtonSheet, 24.dp),

    /** On a page (the My car editor). */
    Page(Dims.sizeButtonLarge, 24.dp),

    /** The whole touch height, padding 20: the first-run footer (Skip set-up, Back), a page's key row (Open app). */
    Touch(Dims.sizeTouch, 22.dp),
}

/** How a FlatKey takes its width. */
enum class FlatKeyFit {
    /** Padding 18 each side (20 for [FlatKeySize.Touch]). */
    Hug,

    /** The end of a Settings row: padding 12, 72 to 280 wide; a long label ends in "…". */
    Value,

    /** Beside a PrimaryButton in a sheet footer: at least 140, centred. */
    Paired,

    /** Developer tools: padding 12, at least 112, centred. */
    Diag,

    /** No start padding, 18 at the end, so the word lines up with the text above ("Use … again"). */
    FlushStart,
}

/**
 * The tertiary button: a word with its glyph, no face. The glyph names the action: before the word
 * for an action; with [trailing], after it: CHEVRON for "opens something in Imola Deck", OPEN for
 * "leaves Imola Deck". [mono] draws the glyph in the label's colour. [trailingGlyph] adds a second
 * glyph after the word (the Quick controls Settings key: GEAR, then CHEVRON). [dot] draws a "•" in
 * place of [glyph] (the My car editor's Dot key).
 *
 * The press shows a white 12% face behind the key (no dim). A key drawn shorter than 76 sits in a
 * 76 dp touch box, centred, and the face is drawn at the key's own height. [muted] is quieter but
 * still active (Reset); [enabled] false greys it and takes no touches.
 */
@Composable
fun FlatKey(
    glyph: String,
    label: String,
    modifier: Modifier = Modifier,
    size: FlatKeySize = FlatKeySize.Row,
    fit: FlatKeyFit = FlatKeyFit.Hug,
    trailing: Boolean = false,
    mono: Boolean = false,
    muted: Boolean = false,
    enabled: Boolean = true,
    a11y: String = label,
    trailingGlyph: String? = null,
    dot: Boolean = false,
    onClick: () -> Unit,
) {
    val labelInk = when {
        !enabled -> Palette.inkMuted
        muted -> Palette.inkHint
        else -> Palette.inkStrong
    }
    val quietInk = when {
        !enabled -> Palette.inkMuted
        muted -> Palette.inkHint
        else -> Palette.inkSec
    }
    val glyphInk = if (mono) labelInk else quietInk
    val touch = if (enabled) {
        Modifier.tap(a11y, pressFace = Palette.buttonTextPressed, pressFaceHeight = size.height, onClick = onClick)
    } else {
        Modifier.semantics {
            contentDescription = a11y
            role = Role.Button
            disabled()
        }
    }
    val padding = when (fit) {
        FlatKeyFit.Hug -> PaddingValues(horizontal = if (size == FlatKeySize.Touch) Dims.space20 else Dims.space18)
        FlatKeyFit.Value, FlatKeyFit.Diag -> PaddingValues(horizontal = Dims.space12)
        FlatKeyFit.Paired -> PaddingValues(horizontal = Dims.space18)
        FlatKeyFit.FlushStart -> PaddingValues(end = Dims.space18)
    }
    val width = when (fit) {
        FlatKeyFit.Value -> Modifier.widthIn(min = Dims.sizeValueKeyMinW, max = Dims.sizeValueKeyMaxW)
        FlatKeyFit.Paired -> Modifier.widthIn(min = Dims.sizeButtonMinW)
        FlatKeyFit.Diag -> Modifier.widthIn(min = Dims.sizeDiagKeyMinW)
        FlatKeyFit.Hug, FlatKeyFit.FlushStart -> Modifier
    }
    val centred = fit == FlatKeyFit.Paired || fit == FlatKeyFit.Diag
    val lead: @Composable () -> Unit = {
        if (dot) {
            BasicText("•", style = dotStyle(), maxLines = 1)
        } else {
            Glyph(glyph, size.glyph, glyphInk, stroke = KEY_STROKE, fill = glyph in Glyphs.FILLED)
        }
    }
    Box(modifier.heightIn(min = Dims.sizeTouch).then(touch), contentAlignment = Alignment.Center) {
        Row(
            Modifier.height(size.height).then(width).padding(padding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (centred) {
                Arrangement.spacedBy(Dims.space10, Alignment.CenterHorizontally)
            } else {
                Arrangement.spacedBy(Dims.space10)
            },
        ) {
            if (!trailing) lead()
            // Only a Value key has a width cap, so only its label gives way to the glyphs and ends in
            // "…". The others always take their full width: in a row of keys that wraps (the
            // developer tools), a key that doesn't fit moves to the next line whole.
            val value = fit == FlatKeyFit.Value
            BasicText(
                label,
                style = flatKeyStyle(labelInk),
                maxLines = 1,
                overflow = if (value) TextOverflow.Ellipsis else TextOverflow.Clip,
                modifier = if (value) Modifier.weight(1f, fill = false) else Modifier,
            )
            if (trailing) lead()
            // The second glyph is never mono: it is the "goes somewhere" mark, in the quieter ink.
            if (trailingGlyph != null) Glyph(trailingGlyph, size.glyph, quietInk, stroke = KEY_STROKE)
        }
    }
}

private fun flatKeyStyle(ink: Color) = text(TypeScale.body, ink, FontWeight.Medium)

/** The Dot key's "•": drawn at title-l size so it reads as a mark, not a word. */
private fun dotStyle() = text(TypeScale.titleL, Palette.inkSec)
