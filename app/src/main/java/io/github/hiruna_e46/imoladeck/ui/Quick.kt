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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.Radios
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.UnitPage
import io.github.hiruna_e46.imoladeck.UnitPages
import kotlinx.coroutines.delay

/** Night mode's four choices, in the order Settings and Quick controls show them. */
internal val NIGHT_MODES = listOf("auto", "lights", "on", "off")
internal val NIGHT_LABELS = listOf("Sunset", "Headlights", "On", "Off")

/**
 * Quick controls: one sheet with the four things reached for most (Wi-Fi, Bluetooth, the hotspot's
 * state, the unit's sound page) and Night mode. It opens from the key in the top strip, and from
 * the bar in other apps, where [top] puts it just under the bar instead of in the middle.
 *
 * Everything on it works while driving: each is one touch, and Night mode is a safety setting.
 * Only the way into Settings waits until the car is parked.
 *
 * Brightness is left to the unit: Headlights night mode reads the unit's own dimming, and a second
 * slider here would fight it.
 */
@Composable
fun QuickControls(apps: List<AppEntry>, top: Dp? = null, onClose: () -> Unit, onSettings: () -> Unit) {
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val driving = UnitData.moving
    // Which of the unit's pages exist here, asked once as the sheet opens.
    val pages = remember(apps) {
        listOf(UnitPage.WIFI, UnitPage.BLUETOOTH, UnitPage.SOUND).filter { UnitPages.intent(ctx, it, apps, p) != null }.toSet()
    }
    val open: (UnitPage) -> Unit = { page -> if (UnitPages.open(ctx, page, apps, p)) onClose() }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).tapGuard().tap("Close", onClick = onClose),
        contentAlignment = if (top == null) Alignment.Center else Alignment.TopCenter,
    ) {
        // The sheet is as tall as its rows, no taller.
        Box(Modifier.padding(top = top ?: 0.dp).width(900.dp).height(IntrinsicSize.Min).swallowTaps()) {
            TabbedPanel(
                "Quick controls",
                Glyphs.QUICK,
                primary = false,
                solid = true,
                modifier = Modifier.fillMaxWidth(),
                afterLabel = if (driving) ({ QuickDrivingChip() }) else null,
                trailing = { SettingsKeyFace(locked = driving) },
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WifiTile(UnitPage.WIFI in pages) { open(UnitPage.WIFI) }
                        BluetoothTile(UnitPage.BLUETOOTH in pages) { open(UnitPage.BLUETOOTH) }
                        HotspotTile()
                        QuickTile("Sound", Glyphs.SOUND, if (UnitPage.SOUND in pages) "Unit’s own page" else "Not found on this unit") {
                            if (UnitPage.SOUND in pages) ValueButton("Open", icon = Glyphs.OPEN) { open(UnitPage.SOUND) }
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .drawBehind { drawLine(Color.White.copy(alpha = 0.07f), Offset(0f, 0.5f), Offset(size.width, 0.5f), 1f) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(Glyphs.MOON, 28.dp, Ink.sec)
                        Spacer(Modifier.width(14.dp))
                        BasicText("Night mode", style = ts(26, FontWeight.Medium), maxLines = 1, modifier = Modifier.weight(1f))
                        Segmented(
                            NIGHT_LABELS,
                            NIGHT_MODES.indexOf(p.nightMode).coerceAtLeast(0),
                            // Wider at Text size › Large, so "Headlights" is never cut.
                            modifier = Modifier.width(if (p.largeText) 540.dp else 480.dp),
                            controlHeight = 56.dp,
                            fill = true,
                        ) { p.nightMode = NIGHT_MODES[it] }
                    }
                }
            }
            // The Settings key's touch area: the full 76 dp, taller than the title bar it sits in.
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(if (driving) 236.dp else 204.dp, 76.dp)
                    .tap(if (driving) "Settings, waits until parked" else "Settings") { if (!UnitData.moving) onSettings() },
            )
        }
    }
}

@Composable
private fun QuickDrivingChip() {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .padding(start = 4.dp)
            .height(36.dp)
            .background(Color.White.copy(alpha = 0.08f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Glyph(Glyphs.STEER, 20.dp, Ink.text)
        BasicText("Driving · Settings waits until parked", style = ts(20, FontWeight.Medium, Ink.text), maxLines = 1)
    }
}

/** How the Settings key looks in the title bar; its touch area is laid over it by [QuickControls]. */
@Composable
private fun SettingsKeyFace(locked: Boolean) {
    Row(
        Modifier.height(48.dp).alpha(if (locked) 0.5f else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (locked) Glyph(Glyphs.LOCK, 20.dp, Ink.sec)
        Glyph(Glyphs.GEAR, 24.dp, Ink.strong, stroke = 1.6f)
        BasicText("Settings", style = ts(22, FontWeight.Medium, Ink.strong), maxLines = 1)
        Glyph(Glyphs.CHEVRON, 18.dp, Ink.strong, stroke = 2.2f)
    }
}

/** One upright tile: what it is, its state in words, and one control at the bottom right. */
@Composable
private fun RowScope.QuickTile(title: String, icon: String, sub: String, control: @Composable () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    val quiet = Ink.sec
    Column(
        Modifier
            .weight(1f)
            .height(176.dp)
            .background(Color.White.copy(alpha = 0.05f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(start = 16.dp, top = 16.dp, end = 10.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Glyph(icon, 28.dp, quiet)
            BasicText(title, style = ts(26, FontWeight.Medium).copy(lineHeight = 32.sp), maxLines = 1)
        }
        BasicText(
            sub,
            style = ts(20, color = quiet).copy(lineHeight = 26.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().heightIn(min = 76.dp), contentAlignment = Alignment.CenterEnd) { control() }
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
            if (reported != asked) delay(5_000)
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
            hotspot -> if (hasPage) {
                ValueButton(
                    if (LocalPrefs.current.largeText) "Open" else "Wi-Fi page",
                    icon = Glyphs.OPEN,
                    onClick = openPage,
                )
            }

            shown == null -> if (hasPage) ValueButton("Open", icon = Glyphs.OPEN, onClick = openPage)

            else -> Toggle(shown) { want -> if (Radios.setWifi(want)) ask(want) else openPage() }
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
            if (hasPage) ValueButton("Open", icon = Glyphs.OPEN, onClick = openPage)
        } else {
            Toggle(shown) { want -> if (Radios.setBluetooth(want)) ask(want) else openPage() }
        }
    }
}

/** Android 9 gives apps no way to switch a hotspot or open its page, so this only says what it is doing. */
@Composable
private fun RowScope.HotspotTile() {
    val on = Radios.hotspotOn
    QuickTile("Hotspot", Glyphs.HOTSPOT, "Status only") {
        Row(
            Modifier.padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (on != null) Box(Modifier.size(12.dp).background(if (on) Ink.strong else Color.White.copy(alpha = 0.28f), CircleShape))
            BasicText(
                when (on) {
                    true -> "On"
                    false -> "Off"
                    null -> "Not known"
                },
                style = ts(22, FontWeight.Medium),
                maxLines = 1,
            )
        }
    }
}
