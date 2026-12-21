package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.SignalState
import io.github.hiruna_e46.imoladeck.Signals
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlinx.coroutines.delay

/** The glyph of a SignalLine, centred in its 44 box (InfoRows: no token, drawn inside the one component). */
private val SIGNAL_GLYPH = 30.dp

/**
 * Settings › Unit › This unit: the three things Imola Deck reads from the head unit that change what
 * the driver sees (headlights, the phone's connection, what is playing), and where each stands on
 * this one. A state is told by a tag with a mark and a word, never by colour alone: Working (seen
 * since the unit came on), Not seen yet, Not on this unit. Each line says in plain words what the
 * driver gets or loses. Music is the one line with something to do: without Android's notification
 * access it offers Allow, the sheet's only accent key. See [Signals] for how a state is decided.
 *
 * The speed is not listed: nothing on screen uses it now that nothing locks while driving. It is
 * still read for the Unit report.
 *
 * Drawn over the whole screen under the menu bar: the 100 dp lines and the note don't fit under the
 * Settings tabs. It closes like the other sheets: tap its title or outside it, or press Back.
 */
@Composable
fun ThisUnitSheet() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    // "Not on this unit" is never said in the first minute of a start; if the sheet is open as that
    // minute ends, it catches up.
    val settled by produceState(UnitData.runningMs() >= Signals.SETTLE_MS) {
        val left = Signals.SETTLE_MS - UnitData.runningMs()
        if (left > 0) {
            delay(left)
            value = true
        }
    }
    val lights = UnitData.lightsSignal()
    val phone = UnitData.phoneSignal(settled)
    val earlier = "Seen before, not yet since the unit came on"
    var noPage by remember { mutableStateOf(false) }
    Sheet("This unit", Glyphs.CARD, Dims.sizeSheetM, onClose = { st.sheet = null }, margin = Dims.space12) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Dims.space24)) {
            // If a unit has no room for all the lines (Text size › Large on a small screen), they scroll and the note stays.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                SignalLine(
                    Glyphs.HEADLIGHT,
                    "Headlights",
                    when (lights) {
                        SignalState.WORKING -> "Night mode by headlights"
                        SignalState.NOT_SEEN_YET -> if (p.seenLights) earlier else "Switch the lights on once so it can be checked"
                        SignalState.NOT_ON_UNIT -> "The unit’s screen level can’t be read"
                    },
                ) { SignalTag(lights) }
                // Only CarPlay reports its connection; an Android phone's tile has no status line.
                val phoneWorking = if (p.phoneType == "android") "Reported for CarPlay only" else "Connected or not, on the phone tile"
                SignalLine(
                    Glyphs.PHONE,
                    "Phone connection",
                    when (phone) {
                        SignalState.WORKING -> phoneWorking
                        SignalState.NOT_SEEN_YET -> if (p.seenPhone) earlier else "The unit hasn’t reported it yet"
                        SignalState.NOT_ON_UNIT -> "The phone tile will not show a status line"
                    },
                ) { SignalTag(phone) }
                when {
                    UnitData.musicAccess -> SignalLine(Glyphs.MUSIC, "Music", "What is playing, for the Music card on Home", last = true) {
                        SignalTag(SignalState.WORKING)
                    }

                    // Android 9 gives no app notification access on a unit it marks as low on memory.
                    !UnitData.musicPossible -> SignalLine(Glyphs.MUSIC, "Music", "This unit gives no notification access", last = true) {
                        SignalTag(SignalState.NOT_ON_UNIT)
                    }

                    else -> SignalLine(
                        Glyphs.MUSIC,
                        "Music",
                        if (noPage) {
                            "Android’s page for it didn’t open on this unit"
                        } else {
                            "Needs notification access to see what is playing"
                        },
                        last = true,
                    ) {
                        // Leaves Imola Deck for Android's page, so the "open" arrow follows the word.
                        PrimaryButton(
                            "Allow",
                            size = ButtonSize.Row,
                            glyph = Glyphs.OPEN,
                            trailing = true,
                            a11y = "Allow notification access",
                        ) {
                            noPage = !Discover.openNotificationAccess(ctx)
                        }
                    }
                }
            }
            BasicText(
                "Checked since the unit came on. Nothing is assumed from the make of the unit.",
                style = noteStyle(),
                modifier = Modifier.padding(top = Dims.space12, bottom = Dims.space18),
            )
        }
    }
}

private fun noteStyle() = text(TypeScale.body, Palette.inkSec)

private fun signalTitleStyle() = text(TypeScale.title, Palette.inkStrong)

private fun signalHintStyle() = text(TypeScale.body, Palette.inkSec)

@Composable
private fun SignalLine(icon: String, title: String, hint: String, last: Boolean = false, state: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dims.infoRowsSignalMinH)
            .drawBehind {
                if (!last) {
                    drawLine(Palette.lineDivider, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                }
            }
            .padding(horizontal = Dims.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space18),
    ) {
        Box(Modifier.width(Dims.infoRowsIconBox), contentAlignment = Alignment.Center) { Glyph(icon, SIGNAL_GLYPH, Palette.inkSec) }
        Column(Modifier.weight(1f)) {
            BasicText(title, style = signalTitleStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Two lines rather than an ellipsis: the hint is the point of the line.
            BasicText(hint, style = signalHintStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        state()
    }
}

/** A signal's state as the design system's StatusTag: green Working, amber Not seen yet, grey Not on this unit. */
@Composable
private fun SignalTag(state: SignalState) {
    StatusTag(state.toStatus(), state.word())
}

/** The tag colour for a signal's state. Never red: a missing signal is not a fault. */
internal fun SignalState.toStatus(): Status = when (this) {
    SignalState.WORKING -> Status.Ok
    SignalState.NOT_SEEN_YET -> Status.Wait
    SignalState.NOT_ON_UNIT -> Status.None
}

/** The word for a signal's state, the same on This unit and the Unit report. */
internal fun SignalState.word(): String = when (this) {
    SignalState.WORKING -> "Working"
    SignalState.NOT_SEEN_YET -> "Not seen yet"
    SignalState.NOT_ON_UNIT -> "Not on this unit"
}
