package io.github.hiruna_e46.imoladeck.ui

import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.R
import io.github.hiruna_e46.imoladeck.SELF_SETTINGS
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.UnitPage
import io.github.hiruna_e46.imoladeck.UnitPages
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.diag.Diag
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.ui.theme.ACCENTS
import io.github.hiruna_e46.imoladeck.ui.theme.AccentFill
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Settings: five sections, one decision per row. Each row has a title, one hint and one control at
 * its end; controls are drawn 48 dp tall in a 76 dp touch area. Every row can be changed at any
 * time, parked or moving. Messages ("Settings reset") go to the launcher's message band.
 */
private enum class Section(val label: String, val icon: String) {
    DISPLAY("Display", Glyphs.DISPLAY),
    HOME("Home screen", Glyphs.HOME_OUTLINE),
    APPS("Apps", Glyphs.APPS),
    STARTUP("Start-up", Glyphs.POWER),
    SYSTEM("System", Glyphs.SLIDERS),
}

/** A 1 dp outline or divider. */
private val HAIRLINE = 1.dp

@Composable
fun ColumnScope.SettingsScreen(onRequestHome: () -> Unit) {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    var section by remember { mutableStateOf(if (Diag.open) Section.SYSTEM else Section.DISPLAY) }
    // Settings stays built after it is left: close its sheets when another screen takes over.
    LaunchedEffect(st.screen) { if (st.screen != Screen.SETTINGS) st.sheet = null }
    val unitTab = st.settingsUnitTab
    BackHandler(enabled = Diag.open) { Diag.open = false }

    TopStrip(
        Screen.SETTINGS,
        title = "Settings",
        afterTitle = {
            // Two tabs: Imola Deck's own settings, and the way to the unit's pages.
            Spacer(Modifier.width(Dims.space28))
            Segmented(
                listOf("Imola Deck", "Unit"),
                if (unitTab) 1 else 0,
                controlHeight = Dims.sizeControlStrip,
                minWidth = Dims.sizeSegmentedTabMinW,
            ) {
                st.settingsUnitTab = it == 1
            }
        },
    )
    Box(Modifier.weight(1f).fillMaxWidth().padding(top = Dims.space10)) {
        if (unitTab) {
            UnitGrid()
        } else {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Dims.space24)) {
                // At Text size › Large the section names are 15% wider: the list grows with them, so
                // "Home screen" is never cut.
                val listW = if (p.largeText) Dims.navRowListW * LARGE_TEXT else Dims.navRowListW
                val sections: @Composable () -> Unit = {
                    FramedPanel(Modifier.width(listW).fillMaxHeight().tapGuard()) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Dims.space8),
                            verticalArrangement = Arrangement.spacedBy(Dims.space4),
                        ) {
                            Section.values().forEach { sec -> NavRow(sec.label, sec.icon, sec == section) { section = sec } }
                        }
                    }
                }
                val options: @Composable RowScope.() -> Unit = {
                    FramedPanel(Modifier.weight(1f).fillMaxHeight().tapGuard()) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.space24)) {
                            when (section) {
                                Section.DISPLAY -> DisplaySection()
                                Section.HOME -> HomeSection()
                                Section.APPS -> AppsSection()
                                Section.STARTUP -> StartupSection()
                                Section.SYSTEM -> SystemSection(ctx)
                            }
                        }
                    }
                }
                // The list of sections is what gets pressed, so it sits on the driver's side; the
                // options, which are mostly read, take the other. Changing Driver side swaps the two
                // under the finger (a section row lands where "Right" was pressed), so both panels
                // ignore touches for a moment when they arrive (tapGuard).
                if (p.driverRight) {
                    options()
                    sections()
                } else {
                    sections()
                    options()
                }
            }
        }
        // One layer for the sheets and Diagnostics; empty, it lets every touch through.
        Box(Modifier.matchParentSize()) {
            // Sheets sit over the page below the top strip, like the rest of Settings.
            if (st.screen == Screen.SETTINGS) {
                when (st.sheet) {
                    Sheet.DEFAULT_HOME -> Confirm(
                        "Make Imola Deck the Home app?",
                        "Android asks you to confirm. After that, the unit’s Home key opens Imola Deck.",
                        "Continue",
                    ) {
                        st.sheet = null
                        onRequestHome()
                    }

                    Sheet.RESET -> Confirm(
                        "Reset all settings?",
                        "Every setting goes back to its default. Your car photo, the My car text and your All apps edits stay.",
                        "Reset",
                    ) {
                        st.sheet = null
                        p.resetAll()
                        st.say("Settings reset")
                    }

                    Sheet.ABOUT, Sheet.LICENCES -> About(onDismiss = { st.sheet = null })

                    Sheet.PICK_CARPLAY, Sheet.PICK_RADIO, Sheet.PICK_NAV, Sheet.PICK_VEHICLE -> {
                        val sheet = st.sheet!!
                        val title = when (sheet) {
                            Sheet.PICK_CARPLAY -> phoneAppName(p)
                            Sheet.PICK_RADIO -> "Radio app"
                            Sheet.PICK_NAV -> "Navigation app"
                            else -> "Car settings app"
                        }
                        AppPicker(title, st.apps.filter { it.pkg != SELF_SETTINGS }, onDismiss = { st.sheet = null }) { app ->
                            when (sheet) {
                                Sheet.PICK_CARPLAY -> p.carplayPkg = app.pkg
                                Sheet.PICK_RADIO -> p.radioPkg = app.pkg
                                Sheet.PICK_NAV -> p.navPkg = app.pkg
                                else -> p.vehiclePkg = app.pkg
                            }
                            st.sheet = null
                        }
                    }

                    Sheet.BAR_SETUP -> BarSetup(onDone = { st.sheet = null })

                    // Drawn over the whole screen by MainActivity: they are too tall for the space under the strip.
                    Sheet.THIS_UNIT, Sheet.UNIT_REPORT -> Unit

                    null -> Unit
                }
                if (Diag.open) DiagnosticsOverlay(onDismiss = { Diag.open = false })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sections

@Composable
private fun DisplaySection() {
    val p = LocalPrefs.current
    // Following the headlights needs the unit to dim its screen for them. Until that has been seen
    // once on this unit, the row says so, where it would otherwise just stay on "day mode".
    val noLights = p.nightMode == "lights" && !p.seenLights
    // The longer line doesn't fit beside the four options at Text size › Large.
    val noLightsHint = if (p.largeText) "No signal yet" else "No headlights signal yet"
    SettingRow(
        "Night mode",
        if (noLights) {
            noLightsHint
        } else if (Night.on) {
            "Now: night mode"
        } else {
            "Now: day mode"
        },
    ) {
        Segmented(NIGHT_LABELS, NIGHT_MODES.indexOf(p.nightMode).coerceAtLeast(0)) { p.nightMode = NIGHT_MODES[it] }
    }
    SettingRow("Accent colour", "CarPlay tile, selections, play key") { Swatches() }
    SettingRow("Text size", "Every screen, tile titles included") {
        Segmented(
            listOf("Small", "Medium", "Large"),
            if (p.smallTitles) {
                0
            } else if (p.largeText) {
                2
            } else {
                1
            },
        ) {
            p.cardTitle = when (it) {
                0 -> "small"
                2 -> "large"
                else -> "medium"
            }
        }
    }
    SettingRow("Title weight", "Tile titles", last = true) {
        val weights = listOf(400, 500, 600)
        Segmented(listOf("Regular", "Medium", "Bold"), weights.indexOf(p.titleWeight).takeIf { it >= 0 } ?: 1) {
            p.titleWeight = weights[it]
        }
    }
}

@Composable
private fun HomeSection() {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    val unitRhd = remember { UnitData.unitRightHandDrive() }
    val sideHint = when {
        unitRhd == true && p.driverRight -> "Right-hand drive, read from your unit"
        unitRhd == false && !p.driverRight -> "Left-hand drive, read from your unit"
        else -> "Puts what you press nearest you"
    }
    SettingRow("Driver side", sideHint) {
        Segmented(listOf("Left", "Right"), if (p.driverRight) 1 else 0) { p.driverRight = it == 1 }
    }
    val carHint = listOf(p.carLine1, p.carLine2).filter {
        it.isNotBlank()
    }.joinToString(" · ").ifEmpty { "Your text and a photo of your car" }
    SettingRow("My car tile", carHint) { ValueButton("Edit tile") { st.screen = Screen.CAR } }
    // The card needs Android's notification access to see what is playing. Switched on without it,
    // the row says so and offers the way to give it: a plain On would promise a card that can
    // never appear.
    val ctx = LocalContext.current
    val needsAccess = p.musicCard && !UnitData.musicAccess
    SettingRow(
        "Music card",
        when {
            !needsAccess -> "Replaces Radio while music plays"
            UnitData.musicPossible -> "Needs notification access"
            else -> "This unit gives no notification access"
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space16)) {
            if (needsAccess && UnitData.musicPossible) {
                // Leaves Imola Deck for Android's page, so the "open" arrow follows the word.
                PrimaryButton("Allow", size = ButtonSize.Row, glyph = Glyphs.OPEN, trailing = true, a11y = "Allow notification access") {
                    if (!Discover.openNotificationAccess(ctx)) st.say("This unit didn’t open it")
                }
            }
            Switch(p.musicCard, "Music card") { p.musicCard = it }
        }
    }
    SettingRow("Clock", "Time and date on Home") {
        val sel = when {
            !p.clockInBar -> 0
            p.clock24 -> 2
            else -> 1
        }
        Segmented(listOf("Off", "12-hour", "24-hour"), sel) {
            when (it) {
                0 -> p.clockInBar = false

                1 -> {
                    p.clockInBar = true
                    p.clock24 = false
                }

                else -> {
                    p.clockInBar = true
                    p.clock24 = true
                }
            }
        }
    }
    SettingRow("Background glow", "A dim red dash light along the bottom", last = true) {
        Switch(p.lighting, "Background glow") { p.lighting = it }
    }
}

@Composable
private fun AppsSection() {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    LayoutRow()
    SettingRow("Phone", "Names the phone tile on Home") {
        Segmented(
            listOf("iPhone", "Android", "Both"),
            when (p.phoneType) {
                "iphone" -> 0
                "android" -> 1
                else -> 2
            },
        ) {
            p.phoneType = when (it) {
                0 -> "iphone"
                1 -> "android"
                else -> "both"
            }
        }
    }
    SettingRow(phoneAppName(p), "Opened by the ${phoneTitle(p)} tile") {
        // The app is guessed by its CarPlay name; for Android there is nothing to guess from.
        val chosen = if (p.phoneType == "android" && p.carplayPkg.isBlank()) null else roleLabel(p.carplayPkg, st.apps, "carplay")
        ValueButton(chosen ?: "Choose") { st.sheet = Sheet.PICK_CARPLAY }
    }
    // A maps app on the unit itself (CarPlay brings its own): listed right after the phone app in All apps.
    SettingRow("Navigation app", "Listed after ${phoneShort(p)} in All apps") {
        // A chosen app that has since been removed falls back to the best guess, as All apps does.
        val nav = roleLabel(p.navPkg, st.apps, "nav") ?: AppRepo.guess(st.apps, "nav")?.label
        ValueButton(nav ?: "None found") { st.sheet = Sheet.PICK_NAV }
    }
    SettingRow("Radio app", "Opened by the Radio tile") {
        ValueButton(roleLabel(p.radioPkg, st.apps, "radio") ?: "Choose") { st.sheet = Sheet.PICK_RADIO }
    }
    SettingRow("Car settings app", "Opened from the My car tile", last = true) {
        ValueButton(roleLabel(p.vehiclePkg, st.apps, "vehicle") ?: "Choose") { st.sheet = Sheet.PICK_VEHICLE }
    }
}

/** The row and sheet title for choosing the app behind the phone tile. */
private fun phoneAppName(p: Prefs): String = when (p.phoneType) {
    "iphone" -> "CarPlay app"
    "android" -> "Android Auto app"
    else -> "Phone app"
}

@Composable
private fun StartupSection() {
    val p = LocalPrefs.current
    val name = "Open ${phoneShort(p)} at start-up"
    SettingRow(name, "On: each drive starts in ${phoneShort(p)}", last = true) {
        Switch(p.autostartCarplay, name) { p.autostartCarplay = it }
    }
}

@Composable
private fun SystemSection(ctx: Context) {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    SettingRow("Full screen", "Hides Android’s status and navigation bars") { Switch(p.fullscreen, "Full screen") { p.fullscreen = it } }
    // Read again each time Imola Deck comes back from Android's page.
    val isHome = remember(st.resumes) { AppRepo.isDefaultHome(ctx) }
    SettingRow("Default home app", if (isHome) "Yes: the Home key opens Imola Deck" else "Not yet: the Home key opens another app") {
        // Both lead to Android's own Home app page, which leaves Imola Deck.
        ValueButton(if (isHome) "Change" else "Make default", glyph = Glyphs.OPEN) { st.sheet = Sheet.DEFAULT_HOME }
    }
    // The bar is an Android accessibility service: Android's own page holds the real switch, so
    // this row shows what Android says and leads there. Off unless the driver asks for it.
    val barOn = BarService.running
    SettingRow(
        "Menu bar in other apps",
        when {
            barOn -> "Back and Home keys over other apps"
            p.barWanted -> "Waiting for Android’s Accessibility switch"
            else -> "Off unless you switch it on"
        },
    ) {
        Switch(barOn, "Menu bar in other apps") { want ->
            if (want) {
                st.sheet = Sheet.BAR_SETUP
            } else {
                p.barWanted = false
                BarService.switchOff()
            }
        }
    }
    // The version is a PackageManager call: read once, not on every redraw of this section.
    val version = remember { versionName(ctx) }
    SettingRow("Diagnostics", "Frame timing, device facts, Discover logger") { ValueButton("Open") { Diag.open = true } }
    SettingRow("Unit report", "Details for the My unit form on GitHub") { ValueButton("Open") { st.sheet = Sheet.UNIT_REPORT } }
    SettingRow("About Imola Deck", "v$version · ${socName()} · Android ${androidVersion()}") {
        ValueButton("Licences") { st.sheet = Sheet.ABOUT }
    }
    SettingRow("Reset all settings", "Back to the defaults; your car photo and app edits stay", last = true) {
        ValueButton("Reset", muted = true) { st.sheet = Sheet.RESET }
    }
}

/**
 * The Android version from the API level. This unit's firmware reports "12" in Settings, but it
 * runs API 28, which is Android 9.
 */
internal fun androidVersion(): String = when (val api = Build.VERSION.SDK_INT) {
    26 -> "8.0"
    27 -> "8.1"
    28 -> "9"
    29 -> "10"
    30 -> "11"
    31, 32 -> "12"
    33 -> "13"
    34 -> "14"
    35 -> "15"
    else -> "API $api"
}

internal fun socName(): String {
    val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else ""
    return soc.takeIf { it.isNotBlank() && it != Build.UNKNOWN }?.uppercase() ?: Build.HARDWARE
}

/** Imola Deck's version name. A PackageManager call: read it once (remember), not while drawing. */
internal fun versionName(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
} catch (e: Exception) {
    "?"
}

// ---------------------------------------------------------------------------------------------
// Parts

/** The selected section row's band, white 13% to 6%. Sizes itself to each row. */
private val NavSelectedBand = Brush.verticalGradient(listOf(Palette.navSelectedTop, Palette.navSelectedBottom))

@Composable
private fun NavRow(label: String, icon: String, selected: Boolean, onClick: () -> Unit) {
    val accent = LocalPrefs.current.accent
    Row(
        Modifier
            .fillMaxWidth()
            // Inset rows with tight corners. The selected row is a lighter neutral band with an
            // accent bar on its leading edge: accent fills are kept for a screen's one main action.
            .padding(horizontal = Dims.space8)
            .clip(RoundedCornerShape(Dims.radius3))
            .height(Dims.sizeTouch)
            .drawWithCache {
                val hair = HAIRLINE.toPx()
                val bar = Size(Dims.space4.toPx(), size.height)
                onDrawBehind {
                    if (selected) {
                        drawRect(NavSelectedBand)
                        drawLine(Palette.navSelectedLine, Offset(0f, hair / 2f), Offset(size.width, hair / 2f), hair)
                        // The bar keeps the full accent at night too: it is small, and it has to stay
                        // 3:1 against the band to be found at a glance.
                        drawRect(accent, size = bar)
                    }
                }
            }
            .tap(label, onClick = onClick)
            .padding(start = Dims.space20, end = Dims.space16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space14),
    ) {
        Glyph(icon, Dims.space24, if (selected) Palette.inkStrong else Palette.inkSec)
        BasicText(
            label,
            style = navRowStyle(selected),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun navRowStyle(selected: Boolean) = if (selected) {
    text(TypeScale.title, Palette.inkStrong, FontWeight.SemiBold)
} else {
    text(TypeScale.title, Palette.inkText, FontWeight.Medium)
}

/** All apps layout: the three pictures, under the title. */
@Composable
private fun LayoutRow() {
    val p = LocalPrefs.current
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height - HAIRLINE.toPx() / 2f
                drawLine(Palette.lineDivider, Offset(0f, y), Offset(size.width, y), HAIRLINE.toPx())
            }
            .padding(top = Dims.space10, bottom = Dims.space12),
        verticalArrangement = Arrangement.spacedBy(Dims.space10),
    ) {
        RowText("All apps layout", "How the All apps screen shows your apps")
        Box(Modifier.padding(start = Dims.space8, top = Dims.space8)) {
            LayoutThumbs(AppsLayout.of(p.appsLayout), w = Dims.sizeLayoutThumbW, h = Dims.sizeLayoutThumbH) { p.appsLayout = it.key }
        }
    }
}

/**
 * A row's title (title 32/38, up to two lines) and its hint (body 24/30 in ink-hint). The hint may
 * take a second line rather than end in "…": it often says the row's state ("Not yet: …").
 */
@Composable
private fun RowText(title: String, sub: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        BasicText(title, style = rowTitleStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (sub != null) BasicText(sub, style = rowHintStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun rowTitleStyle() = text(TypeScale.title, Palette.inkText)

private fun rowHintStyle() = text(TypeScale.body, Palette.inkHint)

/** One setting: its title and hint, and the [control] at the end of the row. Grows to fit its text. */
@Composable
private fun SettingRow(title: String, sub: String?, last: Boolean = false, control: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dims.sizeRowSettingMin)
            .drawBehind {
                if (!last) {
                    val y = size.height - HAIRLINE.toPx() / 2f
                    drawLine(Palette.lineDivider, Offset(0f, y), Offset(size.width, y), HAIRLINE.toPx())
                }
            }
            .padding(vertical = Dims.space6),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space16),
    ) {
        RowText(title, sub, Modifier.weight(1f))
        control()
    }
}

/** The old switch, kept only until the first run moves to [Switch]. */
@Deprecated("Use Switch(on, label) { }", ReplaceWith("Switch(on, label, onChange = onChange)"))
@Composable
internal fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Switch(on, if (on) "On" else "Off", onChange = onChange)
}

/** The Settings tabs "Imola Deck" / "Unit" fill the strip's 56 dp; every other group is drawn 48 dp tall. */
@Composable
internal fun Segmented(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    /** How tall the buttons are drawn; the touch area is always the full 76 dp. */
    controlHeight: Dp = Dims.sizeControl,
    /** True shares [modifier]'s width equally between the options. */
    fill: Boolean = false,
    minWidth: Dp = Dims.sizeSegmentedOptionMinW,
    onSelect: (Int) -> Unit,
) {
    val accent = LocalPrefs.current.accent
    val r = Dims.radius4
    Row(
        modifier
            .height(Dims.sizeTouch)
            .drawWithCache {
                // The group's outline and fill, drawn around the band in the middle.
                val band = controlHeight.toPx()
                val top = (size.height - band) / 2f
                val cr = CornerRadius(r.toPx())
                val stroke = HAIRLINE.toPx()
                val outline = Stroke(stroke)
                onDrawBehind {
                    drawRoundRect(Palette.segmentGroup, Offset(0f, top), Size(size.width, band), cr)
                    drawRoundRect(
                        Palette.buttonFlatBorder,
                        Offset(stroke / 2, top + stroke / 2),
                        Size(size.width - stroke, band - stroke),
                        cr,
                        style = outline,
                    )
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val first = i == 0
            val last = i == options.size - 1
            val shape = RoundedCornerShape(
                topStart = if (first) r else 0.dp,
                bottomStart = if (first) r else 0.dp,
                topEnd = if (last) r else 0.dp,
                bottomEnd = if (last) r else 0.dp,
            )
            Box(
                Modifier
                    .fillMaxHeight()
                    .then(if (fill) Modifier.weight(1f) else Modifier)
                    .tap(if (on) "$label, selected" else label, role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .then(if (fill) Modifier.fillMaxWidth() else Modifier.widthIn(min = minWidth))
                        .height(controlHeight)
                        .clip(shape)
                        .drawWithCache {
                            val hair = HAIRLINE.toPx()
                            val bar = Dims.space3.toPx()
                            onDrawBehind {
                                if (on) {
                                    // The chosen one: a lighter neutral face with an accent bar along the bottom.
                                    drawRect(SegmentSelectedFace)
                                    drawLine(Palette.segmentSelectedLine, Offset(0f, hair / 2f), Offset(size.width, hair / 2f), hair)
                                    drawRect(accent, Offset(0f, size.height - bar), Size(size.width, bar))
                                }
                                if (!last) {
                                    val x = size.width - hair / 2f
                                    drawLine(Palette.segmentDivider, Offset(x, 0f), Offset(x, size.height), hair)
                                }
                            }
                        }
                        .padding(horizontal = if (fill) Dims.space4 else Dims.space16),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(label, style = segmentStyle(on), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The chosen option's face, white 17% to 9%. Sizes itself to each option. */
private val SegmentSelectedFace = Brush.verticalGradient(listOf(Palette.segmentSelectedTop, Palette.segmentSelectedBottom))

private fun segmentStyle(on: Boolean) = if (on) {
    text(TypeScale.body, Palette.inkStrong, FontWeight.SemiBold)
} else {
    text(TypeScale.body, Palette.inkText)
}

/** The swatch's light ring when not chosen (white 30%). */
// TODO(WP4): needs its own token. tokens.json's toggle-track-on-border (#ffffff4c), which the
// Swatches README names for this ring, is retired with the old switch; bar-divider has the same white 30%.
private val SwatchRingOff = Palette.barDivider

@Composable
private fun Swatches() {
    val p = LocalPrefs.current
    Row(horizontalArrangement = Arrangement.spacedBy(Dims.space4)) {
        ACCENTS.forEach { (name, color) ->
            val on = p.accent.toArgb() == color.toArgb()
            Column(
                Modifier
                    .size(Dims.sizeSwatchCellW, Dims.sizeSwatchCellH)
                    .tap(if (on) "$name, selected" else name, role = Role.RadioButton) { p.accentArgb = color.toArgb() },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dims.space6, Alignment.CenterVertically),
            ) {
                Box(
                    Modifier
                        .size(Dims.sizeSwatch)
                        .drawWithCache {
                            val r = size.minDimension / 2f
                            val ring = Dims.space4.toPx()
                            val gap = Dims.space2.toPx()
                            val rim = HAIRLINE.toPx()
                            // Lit from the upper left, like the other round controls.
                            val disc = Brush.radialGradient(
                                0f to AccentFill.swatchLit(color),
                                0.55f to color,
                                1f to AccentFill.swatchShaded(color),
                                center = Offset(size.width * 0.35f, size.height * 0.30f),
                                radius = r * 1.5f,
                            )
                            onDrawBehind {
                                if (on) {
                                    drawCircle(Palette.swatchRingOn, radius = r + ring)
                                    drawCircle(Palette.swatchGap, radius = r + gap)
                                } else {
                                    drawCircle(SwatchRingOff, radius = r + rim)
                                }
                                drawCircle(disc, radius = r)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) Glyph(Glyphs.CHECK, Dims.space24, Palette.swatchesTick, stroke = 3f)
                }
                BasicText(name, style = swatchStyle(on), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun swatchStyle(on: Boolean) = text(TypeScale.body, Palette.inkText, if (on) FontWeight.SemiBold else FontWeight.Normal)

/**
 * The key at the end of a Settings row: a FlatKey with the value or action and a trailing glyph,
 * CHEVRON for a page or chooser inside Imola Deck, OPEN for one of Android's pages. 72 to 280 wide;
 * a long app name ends in "…". [muted] is quieter but still active (Reset).
 */
@Composable
private fun ValueButton(label: String, muted: Boolean = false, glyph: String = Glyphs.CHEVRON, onClick: () -> Unit) {
    FlatKey(glyph, label, fit = FlatKeyFit.Value, trailing = true, muted = muted, onClick = onClick)
}

/** A question with one answer, closed by Cancel or a tap outside. */
@Composable
private fun Confirm(title: String, body: String, action: String, onConfirm: () -> Unit) {
    val st = LocalLauncher.current
    ConfirmSheet(title, body, action, onDismiss = { st.sheet = null }, onConfirm = onConfirm)
}

/**
 * Shown before the bar is switched on: what it does, and what Android will ask. The switch itself
 * is on Android's Accessibility page, which this opens.
 */
@Composable
private fun BarSetup(onDone: () -> Unit) {
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    // At Large text the four points are taller, so the sheet is set a little tighter to keep
    // everything on screen. If a unit still has no room, the points scroll and the buttons stay.
    val tight = p.largeText
    Sheet("Menu bar in other apps", Glyphs.CARD, Dims.sizeSheetBarSetup, onClose = onDone) {
        Column(
            Modifier.fillMaxWidth().padding(
                start = Dims.space26,
                end = Dims.space26,
                top = if (tight) Dims.space14 else Dims.space20,
                bottom = if (tight) Dims.space16 else Dims.space22,
            ),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (tight) Dims.space10 else Dims.space16),
            ) {
                BarPoint(
                    Glyphs.CARD,
                    "Draws the Imola Deck menu bar over the unit’s own bar in other apps, with Back, Home and Quick controls.",
                )
                BarPoint(
                    Glyphs.PERSON,
                    "Android may ask you to allow it under Accessibility, with a strong warning. It uses only the app and window names.",
                )
                BarPoint(
                    Glyphs.CAMERA,
                    "It should hide for the reverse camera and CarPlay. Check that, parked, before you drive with it on.",
                )
                BarPoint(
                    Glyphs.LOCK,
                    "If the menu bar is off again after each drive, one step from a computer lets it switch itself back on.",
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = if (tight) Dims.space16 else Dims.space28),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dims.space16, Alignment.End),
            ) {
                FlatKey(Glyphs.CLOSE, "Not now", size = FlatKeySize.Sheet) {
                    p.barWanted = false
                    onDone()
                }
                PrimaryButton("Open Accessibility", size = ButtonSize.Sheet, glyph = Glyphs.OPEN, trailing = true) {
                    p.barWanted = true
                    onDone()
                    // With the one-time step from a computer already done, Imola Deck can switch it on itself.
                    if (!BarService.enableSelf(ctx)) BarService.openAccessibility(ctx)
                }
            }
        }
    }
}

@Composable
private fun BarPoint(icon: String, words: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dims.space16)) {
        Glyph(icon, Dims.space26, Palette.inkSec, modifier = Modifier.padding(top = Dims.space2))
        BasicText(words, style = sheetTextStyle(), modifier = Modifier.weight(1f))
    }
}

/**
 * Settings › Unit: a tile for each of the unit's own pages that this unit really has, and This unit,
 * which opens the sheet of what Imola Deck reads from it (see ThisUnit.kt). Leaving Imola Deck is
 * marked with the "open" arrow.
 */
@Composable
private fun UnitGrid() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val pages = remember(st.apps, p.vehiclePkg) { UnitPage.values().filter { UnitPages.intent(ctx, it, st.apps, p) != null } }
    // null stands for This unit, which is always first.
    val cells: List<UnitPage?> = listOf<UnitPage?>(null) + pages
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Dims.space14)) {
        for (r in 0 until 3) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dims.space14)) {
                for (c in 0 until 3) {
                    val i = r * 3 + c
                    if (i >= cells.size) {
                        Spacer(Modifier.weight(1f))
                        continue
                    }
                    val page = cells[i]
                    UnitTile(
                        title = page?.title ?: "This unit",
                        sub = page?.sub ?: "What Imola Deck reads",
                        icon = page?.icon ?: Glyphs.CARD,
                        leaves = page != null,
                    ) {
                        when {
                            page == null -> st.sheet = Sheet.THIS_UNIT
                            !UnitPages.open(ctx, page, st.apps, p) -> st.say("This unit didn’t open it")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.UnitTile(title: String, sub: String, icon: String, leaves: Boolean, onClick: () -> Unit) {
    InsetCard(Modifier.weight(1f).fillMaxHeight(), onClick = onClick, a11y = title) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = Dims.space22),
            verticalArrangement = Arrangement.spacedBy(Dims.space6, Alignment.CenterVertically),
        ) {
            Glyph(icon, Dims.insetCardGlyph, Palette.inkStrong, stroke = 1.7f)
            BasicText(title, style = unitTileTitleStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(sub, style = unitTileSubStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Glyph(
            if (leaves) Glyphs.OPEN else Glyphs.CHEVRON,
            Dims.insetCardCorner,
            Palette.inkSec,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = Dims.space16, end = Dims.space16),
            stroke = if (leaves) 2f else 2.2f,
        )
    }
}

private fun unitTileTitleStyle() = text(TypeScale.title, Palette.inkText)

private fun unitTileSubStyle() = text(TypeScale.body, Palette.inkSec)

/** About's share of the screen's height: it scrolls. */
private const val ABOUT_HEIGHT = 0.96f

@Composable
private fun About(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    // The licence texts are files: read them off the main thread, once, as the sheet opens.
    val texts by produceState(emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) {
            fun raw(id: Int) = ctx.resources.openRawResource(id).bufferedReader().use { it.readText() }
            listOf(
                "Imola Deck" to "Copyright 2026 hiruna-e46. Licensed under the Apache License, Version 2.0 (below).",
                "Barlow typeface" to raw(R.raw.ofl_barlow),
                "AndroidX, Jetpack Compose, Kotlin and kotlinx.coroutines" to
                    "Copyright The Android Open Source Project, JetBrains s.r.o. and contributors. " +
                    "Licensed under the Apache License, Version 2.0:\n\n" + raw(R.raw.apache_2_0),
            )
        }
    }
    // Read once as the sheet opens, not on every speed reading while it is showing.
    val signals = remember { UnitData.detected() }
    val version = remember { versionName(ctx) }
    Sheet("About Imola Deck", Glyphs.FILES, Dims.sizeSheetM, onClose = onDismiss, heightFraction = ABOUT_HEIGHT) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.space24, vertical = Dims.space16),
        ) {
            Fact("Version", version)
            Fact("Head unit", "${socName()} · Android ${androidVersion()} (API ${Build.VERSION.SDK_INT})")
            Fact("Car signals", signals)
            BasicText(DISCLAIMER, style = disclaimerStyle(), modifier = Modifier.padding(top = Dims.space14, bottom = Dims.space6))
            SectionHeading("Open-source licences", Modifier.padding(top = Dims.space10))
            texts.forEach { (title, body) ->
                BasicText(title, style = licenceTitleStyle(), modifier = Modifier.padding(top = Dims.space10, bottom = Dims.space8))
                BasicText(body.trim(), style = licenceStyle())
            }
        }
    }
}

private fun disclaimerStyle() = text(TypeScale.body, Palette.inkSec)

private fun licenceTitleStyle() = text(TypeScale.body, Palette.inkText, FontWeight.SemiBold)

private fun licenceStyle() = text(TypeScale.body, Palette.inkSoft)

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = Dims.space6), horizontalArrangement = Arrangement.spacedBy(Dims.space16)) {
        BasicText(label, style = factLabelStyle(), modifier = Modifier.width(Dims.infoRowsFactLabelW))
        BasicText(value, style = factValueStyle(), modifier = Modifier.weight(1f))
    }
}

private fun factLabelStyle() = text(TypeScale.body, Palette.inkHint)

private fun factValueStyle() = text(TypeScale.body, Palette.inkText, FontWeight.Medium)

/** Settings › Apps: choose the app behind a tile. The same rows as the Home role chooser. */
@Composable
private fun AppPicker(title: String, apps: List<AppEntry>, onDismiss: () -> Unit, onPick: (AppEntry) -> Unit) {
    AppChooser(title, Glyphs.APPS, apps, ChooserKind.Picker, onDismiss = onDismiss, onPick = onPick)
}

private const val DISCLAIMER =
    "Imola Deck is an independent, unofficial, non-commercial project. It is not affiliated with, endorsed by, " +
        "sponsored by or approved by BMW AG, any BMW Group company, Apple or Google. BMW, iDrive and related names " +
        "are trademarks of BMW AG and are used only to describe compatibility and design inspiration. " +
        "Apple CarPlay is a trademark of Apple Inc. Android and Android Auto are trademarks of Google LLC. " +
        "Bluetooth is a trademark of Bluetooth SIG, Inc. Wi-Fi is a trademark of Wi-Fi Alliance. " +
        "Imola Deck contains no BMW software, logos, icons or fonts."

// ---------------------------------------------------------------------------------------------
// Old shared parts, kept only until their last callers in other files move (the clean-up package
// deletes them).

/** The old note pill. MainActivity moves to MessageBandHost; Settings already says through the launcher. */
@Deprecated("Use the message band: LauncherState.say(...) and MessageBandHost")
@Composable
internal fun Toast(message: String?, modifier: Modifier) {
    var last by remember { mutableStateOf("") }
    if (message != null) last = message
    AnimatedVisibility(message != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        // Radius 12 and shadow 12 are the old pill's own (their tokens are retired with it).
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier
                .shadow(12.dp, shape)
                .background(Palette.surfaceToast, shape)
                .border(HAIRLINE, Palette.lineStrong, shape)
                .padding(horizontal = Dims.space24, vertical = Dims.space14),
        ) {
            BasicText(last, style = text(TypeScale.body, Palette.inkStrong, FontWeight.Medium))
        }
    }
}

/** The old sheet button. All apps' Rename sheet goes with editing; every other sheet uses PrimaryButton / FlatKey. */
@Deprecated("Use PrimaryButton (primary) or FlatKey (Cancel, Not now)")
@Composable
internal fun SheetButton(label: String, primary: Boolean, modifier: Modifier = Modifier, icon: String? = null, onClick: () -> Unit) {
    if (primary) {
        PrimaryButton(label, modifier, size = ButtonSize.Sheet, glyph = icon, trailing = true, onClick = onClick)
    } else {
        FlatKey(icon ?: Glyphs.CLOSE, label, modifier, size = FlatKeySize.Sheet, fit = FlatKeyFit.Paired, onClick = onClick)
    }
}

/** The old upper-case heading. My car moves to SectionHeading. */
@Deprecated("Use SectionHeading", ReplaceWith("SectionHeading(text)"))
@Composable
internal fun Heading(text: String) {
    SectionHeading(text)
}
