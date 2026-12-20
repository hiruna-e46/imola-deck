package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.Radios
import io.github.hiruna_e46.imoladeck.UnitPage
import io.github.hiruna_e46.imoladeck.UnitPages
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlinx.coroutines.delay

/** Night mode's four choices, in the order Settings and Quick controls show them. */
internal val NIGHT_MODES = listOf("auto", "lights", "on", "off")
internal val NIGHT_LABELS = listOf("Sunset", "Headlights", "On", "Off")

// TODO(WP4): add tokens for the Night mode group's width (quick-night-segmented-w 520 / -large 600 in
// tokens.json, Code-handoff rule 3) and use them here. 520 fits "Headlights" in SemiBold at Medium
// (4 x 130); at Large it needs 590 (4 x 147), and the row still leaves "Night mode" its 215.
private val NightGroupW = 520.dp
private val NightGroupWLarge = 590.dp

/**
 * Quick controls: one sheet with the four things reached for most (Wi-Fi, Bluetooth, the hotspot's
 * state, the unit's sound page) and Night mode. It opens from the key in the top strip, and from
 * the bar in other apps, where [top] puts it just under the bar instead of in the middle. The
 * Settings key in its title bar leads to Settings, parked or moving.
 *
 * Brightness is left to the unit: Headlights night mode reads the unit's own dimming, and a second
 * slider here would fight it.
 */
@Composable
fun QuickControls(apps: List<AppEntry>, top: Dp? = null, onClose: () -> Unit, onSettings: () -> Unit) {
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    // Which of the unit's pages exist here, asked once as the sheet opens.
    val pages = remember(apps) {
        listOf(UnitPage.WIFI, UnitPage.BLUETOOTH, UnitPage.SOUND).filter { UnitPages.intent(ctx, it, apps, p) != null }.toSet()
    }
    val open: (UnitPage) -> Unit = { page -> if (UnitPages.open(ctx, page, apps, p)) onClose() }
    // Its own frame, not Sheet: it sits under the bar when opened from it ([top]) and carries the
    // Settings key in its title bar.
    Box(
        Modifier.fillMaxSize().background(Palette.scrimSheet).tapGuard().tap("Close", onClick = onClose),
        contentAlignment = if (top == null) Alignment.Center else Alignment.TopCenter,
    ) {
        // The sheet is as tall as its rows, no taller.
        Box(Modifier.padding(top = top ?: 0.dp).width(Dims.sizeSheetL).height(IntrinsicSize.Min).swallowTaps()) {
            TabbedPanel(
                "Quick controls",
                Glyphs.QUICK,
                primary = false,
                solid = true,
                modifier = Modifier.fillMaxWidth(),
                trailing = {
                    // Drawn in the title bar, but it answers in the full 76 dp: the touch box reaches
                    // past the bar's top and bottom edges equally, so the key stays centred in it.
                    FlatKey(
                        Glyphs.GEAR,
                        "Settings",
                        Modifier.requiredHeight(Dims.sizeTouch),
                        mono = true,
                        trailingGlyph = Glyphs.CHEVRON,
                        onClick = onSettings,
                    )
                },
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = Dims.space24)) {
                    // The tiles share the tallest one's height, which grows with Text size › Large.
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = Dims.space18),
                        horizontalArrangement = Arrangement.spacedBy(Dims.space12),
                    ) {
                        WifiTile(UnitPage.WIFI in pages) { open(UnitPage.WIFI) }
                        BluetoothTile(UnitPage.BLUETOOTH in pages) { open(UnitPage.BLUETOOTH) }
                        HotspotTile()
                        QuickTile("Sound", Glyphs.SOUND, if (UnitPage.SOUND in pages) "Unit’s own page" else "Not found on this unit") {
                            if (UnitPage.SOUND in pages) OpenKey("Open") { open(UnitPage.SOUND) }
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(Dims.quickTileNightH)
                            .drawBehind { drawLine(Palette.lineDivider, Offset(0f, 0.5f), Offset(size.width, 0.5f), 1f) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(Glyphs.MOON, Dims.sizeMargin, Palette.inkSec)
                        Spacer(Modifier.width(Dims.space14))
                        BasicText(
                            "Night mode",
                            style = quickTitleStyle(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Segmented(
                            NIGHT_LABELS,
                            NIGHT_MODES.indexOf(p.nightMode).coerceAtLeast(0),
                            // Wider at Text size › Large, so "Headlights" is never cut.
                            modifier = Modifier.width(if (p.largeText) NightGroupWLarge else NightGroupW),
                            controlHeight = Dims.sizeControlStrip,
                            fill = true,
                        ) { p.nightMode = NIGHT_MODES[it] }
                    }
                }
            }
        }
    }
}

private fun quickTitleStyle() = text(TypeScale.title, Palette.inkText)

private fun quickStateStyle() = text(TypeScale.body, Palette.inkSec)

/** A tile's key to one of the unit's own pages: it leaves Imola Deck, so OPEN follows the word. */
@Composable
private fun OpenKey(label: String, onClick: () -> Unit) {
    FlatKey(Glyphs.OPEN, label, fit = FlatKeyFit.Value, trailing = true, onClick = onClick)
}

/**
 * One upright tile: what it is, its state in words, and one control at the bottom right. At least
 * 176 tall; it grows when the text does (Text size › Large), never cutting the control.
 */
@Composable
private fun RowScope.QuickTile(title: String, icon: String, sub: String, control: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Dims.radius4)
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .heightIn(min = Dims.quickTileH)
            .background(Palette.cardQuickTile, shape)
            .border(1.dp, Palette.cardBorder, shape)
            .padding(start = Dims.space16, top = Dims.space16, end = Dims.space10, bottom = Dims.space8),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space10)) {
            Glyph(icon, Dims.sizeMargin, Palette.inkSec)
            BasicText(
                title,
                style = quickTitleStyle(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        BasicText(
            sub,
            style = quickStateStyle(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dims.space4),
        )
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().heightIn(min = Dims.sizeTouch), contentAlignment = Alignment.CenterEnd) { control() }
    }
}

/**
 * A switch that follows what the unit reports. After a touch it shows the new position at once and
 * says "Turning on…" until the unit confirms; if nothing comes back in five seconds it falls back
 * to what the unit last said.
 */
@Composable
private fun rememberAsk(reported: Boolean?): Pair<Boolean?, (Boolean?) -> Unit> {
    var asked by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(asked, reported) {
        if (asked != null) {
            if (reported != asked) delay(Durations.durationMessage.toLong())
            asked = null
        }
    }
    return asked to { asked = it }
}

@Composable
private fun RowScope.WifiTile(hasPage: Boolean, openPage: () -> Unit) {
    val reported = Radios.wifiOn
    val (asked, ask) = rememberAsk(reported)
    val shown = asked ?: reported
    // Android 9 lets only its own Settings switch Wi-Fi while a hotspot is on (wireless CarPlay
    // runs on one), so the tile leads to the unit's Wi-Fi page instead of offering a dead switch.
    val hotspot = Radios.hotspotOn == true
    val sub = when {
        hotspot -> "Hotspot in use"
        shown == null -> if (hasPage) "Unit’s own page" else "Not known on this unit"
        asked != null -> if (asked) "Turning on…" else "Turning off…"
        !shown -> "Off"
        Radios.wifiConnected -> "Connected"
        else -> "Not connected"
    }
    QuickTile("Wi-Fi", Glyphs.WIFI, sub) {
        when {
            // "Wi-Fi page" has no room on the tile at Large text.
            hotspot -> if (hasPage) OpenKey(if (LocalPrefs.current.largeText) "Open" else "Wi-Fi page", openPage)

            shown == null -> if (hasPage) OpenKey("Open", openPage)

            else -> Switch(shown, "Wi-Fi") { want -> if (Radios.setWifi(want)) ask(want) else openPage() }
        }
    }
}

@Composable
private fun RowScope.BluetoothTile(hasPage: Boolean, openPage: () -> Unit) {
    val reported = Radios.bluetoothOn
    val (asked, ask) = rememberAsk(reported)
    val shown = asked ?: reported
    val sub = when {
        shown == null -> if (hasPage) "Unit’s own page" else "Not known on this unit"
        asked != null -> if (asked) "Turning on…" else "Turning off…"
        !shown -> "Off"
        else -> Radios.bluetoothDevice ?: "On"
    }
    QuickTile("Bluetooth", Glyphs.BLUETOOTH, sub) {
        if (shown == null) {
            if (hasPage) OpenKey("Open", openPage)
        } else {
            Switch(shown, "Bluetooth") { want -> if (Radios.setBluetooth(want)) ask(want) else openPage() }
        }
    }
}

/** Android 9 gives apps no way to switch a hotspot or open its page, so this only says what it is doing. */
@Composable
private fun RowScope.HotspotTile() {
    val on = Radios.hotspotOn
    QuickTile("Hotspot", Glyphs.HOTSPOT, "Status only") {
        when (on) {
            true -> StatusTag(Status.Ok, "On")
            false -> StatusTag(Status.None, "Off")
            null -> StatusTag(Status.Wait, "Not known")
        }
    }
}
