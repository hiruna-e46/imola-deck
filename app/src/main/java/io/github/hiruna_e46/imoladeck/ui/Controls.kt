package io.github.hiruna_e46.imoladeck.ui

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.ui.theme.Alphas
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
import io.github.hiruna_e46.imoladeck.ui.theme.Easings
import io.github.hiruna_e46.imoladeck.ui.theme.Elevations
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlin.math.abs

// Small shared controls of the design system, one function each: Switch, StepDots, StatusTag,
// SectionHeading, InsetCard, OpeningIndicator and MediaKey. Each takes only tokens.

/** A 1 dp outline. */
private val HAIRLINE = 1.dp

private val PILL = RoundedCornerShape(percent = 50)

// ---- Switch ----

/**
 * An on/off switch that also says On or Off ([showWord]), so its state is never colour alone. On:
 * a white knob at the end of an accent track; off: a light grey knob at the start of a dark track.
 * No knob animation (the system draws none). [label] is the setting's name, read with the state.
 * The touch area is the full 76 dp row height. [showWord] false where a bigger control says it.
 */
@Composable
fun Switch(on: Boolean, label: String, modifier: Modifier = Modifier, showWord: Boolean = true, onChange: (Boolean) -> Unit) {
    val accent = LocalPrefs.current.accent
    val word = if (on) "On" else "Off"
    Row(
        modifier
            .heightIn(min = Dims.sizeTouch)
            .semantics {
                stateDescription = word
                toggleableState = ToggleableState(on)
            }
            .tap(label, role = Role.Switch) { onChange(!on) }
            .padding(start = Dims.space12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space12),
    ) {
        if (showWord) BasicText(word, style = text(TypeScale.body, Palette.inkText), maxLines = 1)
        Box(
            Modifier
                .size(Dims.sizeSwitchTrackW, Dims.sizeSwitchTrackH)
                .background(if (on) accent else Palette.buttonRaisedBottom, PILL)
                .border(HAIRLINE, if (on) accent else Palette.appfaceRim, PILL)
                // 2 inside the 1 dp outline, as the system's border-box track.
                .padding(HAIRLINE + Dims.space2),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .size(Dims.sizeSwitchKnob)
                    .shadow(Elevations.shadowKnob, CircleShape)
                    .background(if (on) Palette.toggleKnobOn else Palette.toggleKnobOff, CircleShape),
            )
        }
    }
}

// ---- StepDots ----

/**
 * Where the first run is: [count] dots, the [current] one a 28 x 10 accent pill. Moving on glides
 * the pill along in 260 ms; with Android's animations off it jumps. Drawn in one canvas from one
 * animated value read only while drawing, so the glide never lays the row out again.
 */
@Composable
fun StepDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val accent = LocalPrefs.current.accent
    val off = Palette.dotOff
    val ctx = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val spec: AnimationSpec<Float> = if (still) snap() else tween(Durations.durationMedium, easing = Easings.easingEnter)
    val at = animateFloatAsState(current.toFloat(), spec, label = "step")
    val dot = Dims.sizeStepDot
    val grow = Dims.sizeStepPill - dot
    val gap = Dims.space10
    Spacer(
        modifier
            .size(dot * count + grow + gap * (count - 1), dot)
            .semantics { contentDescription = "Step ${current + 1} of $count" }
            .drawWithCache {
                val d = dot.toPx()
                val extra = grow.toPx()
                val g = gap.toPx()
                val r = CornerRadius(d / 2f)
                onDrawBehind {
                    val t = at.value
                    var x = 0f
                    for (i in 0 until count) {
                        // 1 for the current dot, 0 for the rest, in between while gliding.
                        val k = (1f - abs(t - i)).coerceIn(0f, 1f)
                        val w = d + extra * k
                        drawRoundRect(lerp(off, accent, k), Offset(x, 0f), Size(w, d), r)
                        x += w + g
                    }
                }
            },
    )
}

// ---- StatusTag ----

/** A state for [StatusTag]: green, amber or grey. Never red. */
enum class Status { Ok, Wait, None }

/** The design system's StatusMark glyph size. */
private val STATUS_GLYPH = 20.dp

/**
 * A state as a tinted pill: a mark and a word in the state's colour on that colour at 16%. Ok is
 * CHECK, Wait is WAITING, None is DASH, so the state is never colour alone.
 */
@Composable
fun StatusTag(status: Status, word: String, modifier: Modifier = Modifier) {
    val tone = when (status) {
        Status.Ok -> Palette.statusOk
        Status.Wait -> Palette.statusWait
        Status.None -> Palette.statusNone
    }
    Row(
        modifier
            .height(Dims.sizeTag)
            .background(tone.copy(alpha = Alphas.statusMarkTint), PILL)
            .semantics(mergeDescendants = true) {}
            .padding(start = Dims.space10, end = Dims.space14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space8),
    ) {
        when (status) {
            Status.Ok -> Glyph(Glyphs.CHECK, STATUS_GLYPH, tone, stroke = 2.4f)
            Status.Wait -> Glyph(Glyphs.WAITING, STATUS_GLYPH, tone, stroke = 2f)
            Status.None -> Glyph(Glyphs.DASH, STATUS_GLYPH, tone, stroke = 2.4f)
        }
        BasicText(word, style = text(TypeScale.body, tone, FontWeight.Medium), maxLines = 1)
    }
}

// ---- SectionHeading ----

/**
 * One sentence-case label over a group of fields, facts or apps, with an optional quieter [note] on
 * the same line ("Most used", "your 5 most opened"). Not upper-cased, no letter spacing.
 */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, note: String? = null) {
    Row(
        modifier.padding(top = Dims.space6, bottom = Dims.space4).semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space12),
    ) {
        BasicText(text, style = headingStyle())
        if (note != null) BasicText(note, style = headingNoteStyle())
    }
}

private fun headingStyle() = text(TypeScale.body, Palette.inkSec, FontWeight.SemiBold)

private fun headingNoteStyle() = text(TypeScale.body, Palette.inkMuted, FontWeight.Medium)

// ---- InsetCard ----

/** The Unit tile fill: white 7% at the top to 2.5% at the bottom. */
private val InsetCardFill = Brush.verticalGradient(listOf(Palette.cardFillOn, Palette.cardUnitTileBottom))

/** The read-only card's flat fill (Unit report "Send it with…"). */
private val InsetCardFlat = SolidColor(Palette.cardSendTo)

/**
 * A flat card: a white-alpha fill and a 1 dp white-alpha outline at radius 4. With [onClick] it is a
 * button (the Settings › This unit tiles: lit fill, press dim, [a11y] read out); without, a
 * read-only note (flat fill). The card draws only its surface: [content] brings its own padding.
 */
@Composable
fun InsetCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    a11y: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Dims.radius4)
    Box(
        modifier
            .background(if (onClick != null) InsetCardFill else InsetCardFlat, shape)
            .border(HAIRLINE, Palette.cardBorder, shape)
            .then(if (onClick != null) Modifier.tap(a11y, onClick = onClick) else Modifier),
        content = content,
    )
}

// ---- OpeningIndicator ----

/** The spinner's stroke. */
private val SPINNER_STROKE = 2.5.dp

/** The spinner's lit arc, in degrees. */
private const val SPINNER_ARC = 90f

/**
 * "Opening…" while an app is on its way to the front: a turning accent arc ([spinner]) and the
 * word ([word]). The Home small tile and the phone tile show the word alone (their ring is lit
 * instead); an All apps row shows both. The arc is read only while drawing, so only it redraws.
 */
@Composable
fun OpeningIndicator(modifier: Modifier = Modifier, word: Boolean = true, spinner: Boolean = true) {
    Row(
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space10),
    ) {
        if (spinner) Spinner()
        if (word) BasicText("Opening…", style = text(TypeScale.body, Palette.inkStrong, FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun Spinner() {
    val accent = LocalPrefs.current.accent
    val track = Palette.spinnerTrack
    val spin = rememberInfiniteTransition(label = "opening")
    val angle = spin.animateFloat(
        0f,
        360f,
        infiniteRepeatable(tween(Durations.durationSpin, easing = Easings.easingLinear)),
        label = "spin",
    )
    Spacer(
        Modifier
            .size(Dims.openingIndicatorSpinner)
            .drawWithCache {
                val w = SPINNER_STROKE.toPx()
                val inset = Offset(w / 2f, w / 2f)
                val box = Size(size.width - w, size.height - w)
                val ring = Stroke(w)
                val arc = Stroke(w, cap = StrokeCap.Round)
                onDrawBehind {
                    drawArc(track, 0f, 360f, false, inset, box, style = ring)
                    drawArc(accent, angle.value - 90f, SPINNER_ARC, false, inset, box, style = arc)
                }
            },
    )
}

// ---- MediaKey ----

/**
 * A bare media key: a filled glyph, no face. [modifier] gives the key its size (a third of the
 * Music card x 76; 112 x 96 on Now playing). On the Music card ([onCard]) the glyph sits 22 above
 * the bottom edge; elsewhere it is centred. [glyph] and [ink]: 28 `inkBright` on the card; on Now
 * playing 48 `inkStrong` for previous and next, 72 `inkBright` for play and pause.
 */
@Composable
fun MediaKey(icon: String, label: String, modifier: Modifier, glyph: Dp, ink: Color, onCard: Boolean = false, onClick: () -> Unit) {
    Box(modifier.tap(label, onClick = onClick), contentAlignment = if (onCard) Alignment.BottomCenter else Alignment.Center) {
        Glyph(icon, glyph, ink, modifier = if (onCard) Modifier.padding(bottom = Dims.space22) else Modifier, fill = true)
    }
}
