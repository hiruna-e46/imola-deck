package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.SignalState
import io.github.hiruna_e46.imoladeck.Signals
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.diag.Discover
import kotlinx.coroutines.delay

/**
 * Settings › Unit › This unit: the four things Imola Deck reads from the head unit, and where each
 * stands on this one. A state is told by a mark and a word, never by colour: Working (seen since the
 * unit came on), Not seen yet, Not on this unit. Each line says in plain words what the driver gets
 * or loses. Music is the one line with something to do: without Android's notification access it
 * offers Allow, the sheet's only accent key. See [Signals] for how a state is decided.
 *
 * Drawn over the whole screen: four 100 dp lines and the note don't fit under the top strip. It
 * closes like the other sheets: tap its title or outside it, or press Back.
 */
@Composable
fun ThisUnitSheet() {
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
    val speed = UnitData.speedSignal(settled)
    val lights = UnitData.lightsSignal()
    val phone = UnitData.phoneSignal(settled)
    val earlier = "Seen before, not yet since the unit came on"
    var noPage by remember { mutableStateOf(false) }
    SheetFrame("This unit", Glyphs.CARD, 760, margin = 12.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            // If a unit has no room for all four lines (Text size › Large on a small screen), they scroll and the note stays.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                SignalLine(
                    Glyphs.GAUGE,
                    "Speed",
                    when (speed) {
                        SignalState.WORKING -> "Locks Settings while you drive"
                        SignalState.NOT_SEEN_YET -> if (p.seenSpeed) earlier else "No reading has come from the unit yet"
                        SignalState.NOT_ON_UNIT -> "Settings will not lock while you drive"
                    },
                ) { StateMark(speed) }
                SignalLine(
                    Glyphs.HEADLIGHT,
                    "Headlights",
                    when (lights) {
                        SignalState.WORKING -> "Night mode by headlights"
                        SignalState.NOT_SEEN_YET -> if (p.seenLights) earlier else "Switch the lights on once so it can be checked"
                        SignalState.NOT_ON_UNIT -> "The unit’s screen level can’t be read"
                    },
                ) { StateMark(lights) }
                SignalLine(
                    Glyphs.PHONE,
                    "Phone connection",
                    when (phone) {
                        // Only CarPlay reports its connection; an Android phone's tile has no status line.
                        SignalState.WORKING -> if (p.phoneType ==
                            "android"
                        ) {
                            "Reported for CarPlay only"
                        } else {
                            "Connected or not, on the phone tile"
                        }

                        SignalState.NOT_SEEN_YET -> if (p.seenPhone) earlier else "The unit hasn’t reported it yet"

                        SignalState.NOT_ON_UNIT -> "The phone tile will not show a status line"
                    },
                ) { StateMark(phone) }
                when {
                    UnitData.musicAccess -> SignalLine(Glyphs.MUSIC, "Music", "What is playing, for the Music card on Home", last = true) {
                        StateMark(SignalState.WORKING)
                    }

                    // Android 9 gives no app notification access on a unit it marks as low on memory.
                    !UnitData.musicPossible -> SignalLine(Glyphs.MUSIC, "Music", "This unit gives no notification access", last = true) {
                        StateMark(SignalState.NOT_ON_UNIT)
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
                        AllowKey(drawn = 56.dp) { noPage = !Discover.openNotificationAccess(ctx) }
                    }
                }
            }
            BasicText(
                "Checked since the unit came on. Nothing is assumed from the make of the unit.",
                style = ts(20, color = Ink.sec).copy(lineHeight = (TextScale.scaled(20) + 6f).sp),
                modifier = Modifier.padding(top = 12.dp, bottom = 18.dp),
            )
        }
    }
}

@Composable
private fun SignalLine(icon: String, title: String, hint: String, last: Boolean = false, state: @Composable () -> Unit) {
    val quiet = Ink.sec
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 100.dp)
            .drawBehind {
                if (!last) {
                    drawLine(
                        Color.White.copy(alpha = 0.07f),
                        Offset(0f, size.height - 0.5f),
                        Offset(size.width, size.height - 0.5f),
                        1f,
                    )
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) { Glyph(icon, 30.dp, quiet) }
        Column(Modifier.weight(1f)) {
            BasicText(
                title,
                style = ts(26, FontWeight.Medium).copy(lineHeight = (TextScale.scaled(26) + 6f).sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Two lines rather than an ellipsis: the hint is the point of the line.
            BasicText(
                hint,
                style = ts(20, color = quiet).copy(lineHeight = (TextScale.scaled(20) + 6f).sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        state()
    }
}

/** The state as a mark and a word. Working is the brighter of the three; the others differ by mark and wording too. */
@Composable
private fun StateMark(state: SignalState) {
    val quiet = Ink.sec
    val word = when (state) {
        SignalState.WORKING -> "Working"
        SignalState.NOT_SEEN_YET -> "Not seen yet"
        SignalState.NOT_ON_UNIT -> "Not on this unit"
    }
    val color = if (state == SignalState.WORKING) Ink.strong else quiet
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = word },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (state) {
            SignalState.WORKING -> Glyph(Glyphs.CHECK, 26.dp, color, stroke = 2.4f)
            SignalState.NOT_SEEN_YET -> Glyph(Glyphs.WAITING, 26.dp, color, stroke = 2f)
            SignalState.NOT_ON_UNIT -> Glyph(Glyphs.DASH, 26.dp, color, stroke = 2.4f)
        }
        BasicText(word, style = ts(22, FontWeight.Medium, color), maxLines = 1)
    }
}
