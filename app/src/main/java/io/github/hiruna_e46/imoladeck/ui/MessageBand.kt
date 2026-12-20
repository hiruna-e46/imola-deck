package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlinx.coroutines.delay

// The message band: the one place Imola Deck shows a short message (Settings, the launcher and My
// car alike, in place of the old pill and Android's own Toast). A full-width flat band on the
// bottom edge of the screen, 64 tall: an icon (INFO, or LOCK for a message about access), then one
// line of text. It stays [Durations.durationMessage] (5 s); a touch on it closes it sooner.
//
// Wiring: one [MessageBandState] for the whole launcher, one [MessageBandHost] in the root Box of
// the activity (outside the padded screen layers, so the band touches both edges), and
// `state.say("…")` from anywhere that has the state.

/** The icon at the start of the band. */
private val BAND_GLYPH = 28.dp

/** The band's 1 dp top line. */
private const val BAND_LINE_PX = 1f

/** What the band shows. [say] shows a message and restarts the 5 s; [dismiss] closes it. */
@Stable
class MessageBandState {
    /** The message on show, or null when the band is closed. */
    var text by mutableStateOf<String?>(null)
        private set

    /** The icon before the text: Glyphs.INFO, or Glyphs.LOCK for a message about access. */
    var glyph by mutableStateOf(Glyphs.INFO)
        private set

    /** Bumped by every [say], so the same message said twice keeps the band up for another 5 s. */
    var serial by mutableIntStateOf(0)
        private set

    fun say(text: String, glyph: String = Glyphs.INFO) {
        this.text = text
        this.glyph = glyph
        serial++
    }

    fun dismiss() {
        text = null
    }
}

/**
 * The band, driven by [state]: shown while it has a message, closed after
 * [Durations.durationMessage] or at a touch. Place it at the bottom of the screen's root
 * (`Modifier.align(Alignment.BottomCenter)` in a full-screen Box).
 */
@Composable
fun MessageBandHost(state: MessageBandState, modifier: Modifier = Modifier) {
    LaunchedEffect(state.serial) {
        if (state.text != null) {
            delay(Durations.durationMessage.toLong())
            state.dismiss()
        }
    }
    MessageBand(state.text, modifier, state.glyph) { state.dismiss() }
}

/**
 * The band itself, for a caller that keeps its own message: shown while [text] is not null, and
 * [onDismiss] at a touch. It fades in and out as the old pill did; the text it last showed stays
 * on it while it fades out. No radius, no shadow.
 */
@Composable
fun MessageBand(text: String?, modifier: Modifier = Modifier, glyph: String = Glyphs.INFO, onDismiss: () -> Unit) {
    var last by remember { mutableStateOf("") }
    var lastGlyph by remember { mutableStateOf(glyph) }
    if (text != null) {
        last = text
        lastGlyph = glyph
    }
    AnimatedVisibility(text != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dims.sizeMessageBand)
                .background(Palette.surfaceToast)
                .drawBehind {
                    val y = BAND_LINE_PX / 2f
                    drawLine(Palette.lineStrong, Offset(0f, y), Offset(size.width, y), BAND_LINE_PX)
                }
                .semantics { liveRegion = LiveRegionMode.Polite }
                .tap("Close message", onClick = onDismiss)
                .padding(horizontal = Dims.sizeMargin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dims.space14),
        ) {
            Glyph(lastGlyph, BAND_GLYPH, Palette.inkSec)
            BasicText(last, style = bandStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}

private fun bandStyle() = text(TypeScale.body, Palette.inkStrong, FontWeight.Medium)
