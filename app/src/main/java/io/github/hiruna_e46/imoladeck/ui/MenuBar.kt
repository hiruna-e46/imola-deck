package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.Radios
import io.github.hiruna_e46.imoladeck.bar.BarKey
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.bar.barKeys
import io.github.hiruna_e46.imoladeck.bar.glyph
import io.github.hiruna_e46.imoladeck.bar.label
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import io.github.hiruna_e46.imoladeck.ui.theme.TypeToken

/** The divider between the date and the marks: one pixel wide, as in BarView. */
private val BAR_HAIRLINE = 1.dp

/**
 * The menu bar at the top of every launcher screen, Home included: the same bar that BarView draws
 * over other apps, so it looks and works the same in and out of Imola Deck.
 * The clock, the date and the Wi-Fi and Bluetooth marks sit on the far side; Quick controls, Back
 * and Home on the driver's side, Home outermost (mirrored for left-hand drive). On Imola Deck's
 * own pages the page's name ([title]) takes the date's place, so no page needs a title strip of
 * its own; Home (title null) shows the date. While Discover records, a small amber dot follows.
 *
 * It is as tall as the overlay bar ([BarService.barHeightPx]: the unit's own status bar, or 48 at
 * 1024 x 600), so nothing moves when an app opens. Only the keys grow with that height
 * (s = height / 48); the clock, the date or name and the marks keep their design sizes, and none
 * of it follows Settings › Text size. Its inks follow night. A key fills with bar-pressed at once
 * on touch-down, sliding off lets go, and the key acts on release, as in BarView. Quick controls
 * is underlined in the accent while its sheet is open ([quickOpen]). Home is never underlined, also
 * on Home. The keys are 112 x 48: under the 76 dp touch size, a recorded exception for the bar
 * (design system, OverlayBar).
 */
@Composable
fun MenuBar(quickOpen: Boolean, title: String?, recording: Boolean, onKey: (BarKey) -> Unit) {
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val h = remember(density) { with(density) { BarService.barHeightPx(ctx).toDp() } }
    val s = h / Dims.sizeBar
    Row(
        Modifier
            .fillMaxWidth()
            .height(h)
            .drawBehind {
                drawRect(Palette.barBg)
                // The 1 px line along the bottom, under everything but a key's underline.
                drawRect(Palette.barLine, Offset(0f, size.height - 1f), Size(size.width, 1f))
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (p.driverRight) {
            BarInfo(right = true, title, recording)
            Spacer(Modifier.weight(1f))
            BarKeys(s, quickOpen, onKey)
        } else {
            BarKeys(s, quickOpen, onKey)
            Spacer(Modifier.weight(1f))
            BarInfo(right = false, title, recording)
        }
    }
}

/**
 * The clock and the date, or the page's name in the date's place (all body, 24: the clock Medium
 * and tabular, the date Regular and grey, a name in the clock's ink at Settings › Title weight),
 * then the recording dot, and, when Wi-Fi or Bluetooth is on, a faint divider and their marks: out
 * from the far edge, 24 from it and 16 apart, the clock nearest the edge on either side. Wi-Fi
 * comes before Bluetooth reading from the left, as in BarView.
 */
@Composable
private fun BarInfo(right: Boolean, title: String?, recording: Boolean) {
    val p = LocalPrefs.current
    val now by rememberNow()
    val divider = Palette.barDivider
    val fade = remember(divider) { Brush.verticalGradient(listOf(Color.Transparent, divider, Color.Transparent)) }
    val wifi = Radios.wifiOn == true
    val bluetooth = Radios.bluetoothOn == true
    val clockStyle = barText(TypeScale.body, Palette.barClock, FontWeight.Medium, tabular = true)
    val dateStyle = barText(TypeScale.body, Palette.barDate, FontWeight.Normal, tabular = false)
    val titleStyle = barText(TypeScale.body, Palette.barClock, FontWeight(p.titleWeight), tabular = false)
    val clock: @Composable () -> Unit = { BasicText(clockText(now, p.clock24), style = clockStyle, maxLines = 1) }
    val second: @Composable () -> Unit = {
        if (title != null) {
            BasicText(title, style = titleStyle, maxLines = 1)
        } else {
            BasicText(dateText(now), style = dateStyle, maxLines = 1)
        }
    }
    val dot: @Composable () -> Unit = {
        if (recording) {
            Box(
                Modifier
                    .size(Dims.space12)
                    .background(Palette.statusWait, CircleShape)
                    .semantics { contentDescription = "Discover is recording" },
            )
        }
    }
    val line: @Composable () -> Unit = {
        Box(Modifier.width(BAR_HAIRLINE).height(Dims.overlayBarDividerH).background(fade))
    }
    val marks: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space14)) {
            if (wifi) Glyph(Glyphs.WIFI, Dims.space22, Palette.barMark, stroke = 1.8f)
            if (bluetooth) Glyph(Glyphs.BLUETOOTH, Dims.space22, Palette.barMark, stroke = 1.8f)
        }
    }
    val any = wifi || bluetooth
    Row(
        Modifier.padding(horizontal = Dims.space24),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space16),
    ) {
        if (right) {
            clock()
            second()
            dot()
            if (any) {
                line()
                marks()
            }
        } else {
            if (any) {
                marks()
                line()
            }
            dot()
            second()
            clock()
        }
    }
}

/** A bar text style: the token's size, not the Text size setting (the bar keeps its own sizes). */
private fun barText(t: TypeToken, color: Color, weight: FontWeight, tabular: Boolean) = TextStyle(
    fontFamily = Barlow,
    fontSize = t.size.sp,
    lineHeight = t.lineHeight.sp,
    fontWeight = weight,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

/** Quick controls, Back and Home, each 112 wide and the bar's full height. */
@Composable
private fun BarKeys(s: Float, quickOpen: Boolean, onKey: (BarKey) -> Unit) {
    val p = LocalPrefs.current
    val accent = p.accent
    val act by rememberUpdatedState(onKey)
    // Read only while drawing, so a press redraws the key and recomposes nothing.
    var pressed by remember { mutableStateOf<BarKey?>(null) }
    Row(Modifier.fillMaxHeight()) {
        for (key in barKeys(p.driverRight)) {
            val open = key == BarKey.QUICK && quickOpen
            Box(
                Modifier
                    .width(Dims.overlayBarKeyW)
                    .fillMaxHeight()
                    .drawBehind {
                        // The press fills the key down to the bar's bottom line; the underline covers that line.
                        if (pressed == key) drawRect(Palette.barPressed, size = Size(size.width, size.height - 1f))
                        if (open) {
                            val u = (Dims.overlayBarUnderlineH * s).toPx()
                            drawRect(accent, Offset(0f, size.height - u), Size(size.width, u))
                        }
                    }
                    .barKey(
                        key.label,
                        onPress = { down ->
                            if (down) {
                                pressed = key
                            } else if (pressed == key) {
                                pressed = null
                            }
                        },
                        action = { act(key) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(key.glyph, Dims.space28 * s, Palette.barKey, stroke = 2f, fill = key == BarKey.HOME)
            }
        }
    }
}

/**
 * The bar's own touch: [onPress] true on touch-down, false when the finger slides off the key
 * sideways or lifts; [action] runs on release over the key. No delay and no dim, unlike [tap], so
 * it feels the same as BarView. A screen reader reads it as a button named [label].
 */
private fun Modifier.barKey(label: String, onPress: (Boolean) -> Unit, action: () -> Unit): Modifier = this
    .semantics {
        contentDescription = label
        role = Role.Button
        onClick {
            action()
            true
        }
    }
    // Keyed by the key's name: the keys swap places when the driver side changes, and each place
    // must then act for the key now drawn there.
    .pointerInput(label) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            onPress(true)
            var inside = true
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    // Like BarView, only sliding along the bar to another key lets go.
                    val x = change.position.x
                    if (inside && (x < 0f || x >= size.width.toFloat())) {
                        inside = false
                        onPress(false)
                    }
                    // An up that something else already consumed is a cancelled touch (Compose sends
                    // one when the gesture is taken away): it lets go without acting.
                    val cancelled = change.isConsumed
                    change.consume()
                    if (!change.pressed) {
                        if (inside && !cancelled) action()
                        break
                    }
                }
            } finally {
                onPress(false)
            }
        }
    }
