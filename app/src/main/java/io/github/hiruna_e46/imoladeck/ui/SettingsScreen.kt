package io.github.hiruna_e46.imoladeck.ui

import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.R
import io.github.hiruna_e46.imoladeck.SELF_SETTINGS
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.UnitPage
import io.github.hiruna_e46.imoladeck.UnitPages
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.diag.Diag
import io.github.hiruna_e46.imoladeck.diag.Discover
import kotlinx.coroutines.delay

/**
 * Settings: five sections, one decision per row. Controls are 60 dp tall, titles 28 sp, hints
 * 22 sp. While the car is moving only Night mode can be changed; the rest
 * dims and says why when touched.
 */
private enum class Section(val label: String, val icon: String) {
    DISPLAY("Display", Glyphs.DISPLAY),
    HOME("Home screen", Glyphs.HOME_OUTLINE),
    APPS("Apps", Glyphs.APPS),
    STARTUP("Start-up", Glyphs.POWER),
    SYSTEM("System", Glyphs.SLIDERS),
}

/** Rows lock while driving; a touch on one shows this. */
private class SettingsToast {
    var text by mutableStateOf<String?>(null)
    var serial by mutableIntStateOf(0)
    fun show(t: String) {
        text = t
        serial++
    }
}

private val LocalToast = staticCompositionLocalOf { SettingsToast() }
private val LocalLocked = compositionLocalOf { false }

@Composable
fun ColumnScope.SettingsScreen(onRequestHome: () -> Unit) {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    var section by remember { mutableStateOf(if (Diag.open) Section.SYSTEM else Section.DISPLAY) }
    val toast = remember { SettingsToast() }
    val driving = UnitData.moving
    // Settings stays built after it is left: close its sheets when another screen takes over.
    LaunchedEffect(st.screen) { if (st.screen != Screen.SETTINGS) st.sheet = null }
    // The car started moving: close a sheet you could be typing in (what's typed so far is kept).
    LaunchedEffect(driving) {
        if (driving && st.sheet != null && st.sheet != Sheet.ABOUT && st.sheet != Sheet.LICENCES) {
            val typing = st.sheet != Sheet.BAR_SETUP && st.sheet != Sheet.THIS_UNIT && st.sheet != Sheet.UNIT_REPORT
            st.sheet = null
            toast.show(if (typing) "Closed while driving. What you typed is kept." else "Closed while driving")
        }
    }
    val unitTab = st.settingsUnitTab
    LaunchedEffect(toast.serial) {
        if (toast.text != null) {
            delay(2600)
            toast.text = null
        }
    }
    BackHandler(enabled = Diag.open) { Diag.open = false }

    TopStrip(
        Screen.SETTINGS,
        title = "Settings",
        titleSize = 28,
        afterTitle = {
            // Two tabs: Imola Deck's own settings, and the way to the unit's pages.
            Spacer(Modifier.width(28.dp))
            Segmented(listOf("Imola Deck", "Unit"), if (unitTab) 1 else 0, controlHeight = 56.dp, minWidth = 150.dp, fontSize = 24) {
                st.settingsUnitTab = it == 1
            }
            if (driving) {
                Spacer(Modifier.width(20.dp))
                DrivingChip(
                    when {
                        unitTab -> "Driving · opens when parked"

                        // The long line doesn't fit beside the tabs at Text size › Large.
                        p.largeText -> "Driving · Night mode only"

                        else -> "Driving · only Night mode can be changed"
                    },
                )
            }
        },
    )
    CompositionLocalProvider(LocalToast provides toast) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp)) {
            if (unitTab) {
                UnitGrid(locked = driving)
            } else {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    val sections: @Composable () -> Unit = {
                        FramedPanel(Modifier.width(260.dp).fillMaxHeight().tapGuard()) {
                            Column(
                                Modifier.fillMaxSize().verticalScroll(
                                    rememberScrollState(),
                                ).padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Section.values().forEach { sec -> NavRow(sec.label, sec.icon, sec == section) { section = sec } }
                            }
                        }
                    }
                    val options: @Composable RowScope.() -> Unit = {
                        FramedPanel(Modifier.weight(1f).fillMaxHeight().tapGuard()) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                                when (section) {
                                    Section.DISPLAY -> DisplaySection(driving)
                                    Section.HOME -> CompositionLocalProvider(LocalLocked provides driving) { HomeSection() }
                                    Section.APPS -> CompositionLocalProvider(LocalLocked provides driving) { AppsSection() }
                                    Section.STARTUP -> CompositionLocalProvider(LocalLocked provides driving) { StartupSection() }
                                    Section.SYSTEM -> CompositionLocalProvider(LocalLocked provides driving) { SystemSection(ctx) }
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
                        toast.show("Settings reset")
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
            Toast(toast.text, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sections

@Composable
private fun DisplaySection(driving: Boolean) {
    val p = LocalPrefs.current
    // Night mode stays changeable while driving: it's a safety setting.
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
        val modes = listOf("auto", "lights", "on", "off")
        Segmented(listOf("Sunset", "Headlights", "On", "Off"), modes.indexOf(p.nightMode).coerceAtLeast(0)) { p.nightMode = modes[it] }
    }
    CompositionLocalProvider(LocalLocked provides driving) {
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
            Segmented(
                listOf("Regular", "Medium", "Bold"),
                weights.indexOf(p.titleWeight).let {
                    if (it <
                        0
                    ) {
                        1
                    } else {
                        it
                    }
                },
            ) { p.titleWeight = weights[it] }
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
    val toast = LocalToast.current
    val needsAccess = p.musicCard && !UnitData.musicAccess
    SettingRow(
        "Music card",
        when {
            !needsAccess -> "Replaces Radio while music plays"
            UnitData.musicPossible -> "Needs notification access"
            else -> "This unit gives no notification access"
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (needsAccess &&
                UnitData.musicPossible
            ) {
                AllowKey { if (!Discover.openNotificationAccess(ctx)) toast.show("This unit didn’t open it") }
            }
            Toggle(p.musicCard) { p.musicCard = it }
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
    SettingRow("Background glow", "A dim red dash light along the bottom", last = true) { Toggle(p.lighting) { p.lighting = it } }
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
private fun phoneAppName(p: io.github.hiruna_e46.imoladeck.Prefs): String = when (p.phoneType) {
    "iphone" -> "CarPlay app"
    "android" -> "Android Auto app"
    else -> "Phone app"
}

@Composable
private fun StartupSection() {
    val p = LocalPrefs.current
    SettingRow("Open ${phoneShort(p)} at start-up", "On: each drive starts in ${phoneShort(p)}", last = true) {
        Toggle(p.autostartCarplay) { p.autostartCarplay = it }
    }
}

@Composable
private fun SystemSection(ctx: Context) {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    SettingRow("Full screen", "Hides Android’s status and navigation bars") { Toggle(p.fullscreen) { p.fullscreen = it } }
    // Read again each time Imola Deck comes back from Android's page.
    val isHome = remember(st.resumes) { AppRepo.isDefaultHome(ctx) }
    SettingRow("Default home app", if (isHome) "Yes: the Home key opens Imola Deck" else "Not yet: the Home key opens another app") {
        ValueButton(if (isHome) "Change" else "Make default") { st.sheet = Sheet.DEFAULT_HOME }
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
        Toggle(barOn) { want ->
            if (want) {
                st.sheet = Sheet.BAR_SETUP
            } else {
                p.barWanted = false
                BarService.switchOff()
            }
        }
    }
    SettingRow("Diagnostics", "Frame timing, device facts, Discover logger") { ValueButton("Open") { Diag.open = true } }
    SettingRow("Unit report", "Details for the My unit form on GitHub") { ValueButton("Open") { st.sheet = Sheet.UNIT_REPORT } }
    SettingRow("About Imola Deck", "v${versionName(ctx)} · ${socName()} · Android ${androidVersion()}") {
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

internal fun versionName(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
} catch (e: Exception) {
    "?"
}

// ---------------------------------------------------------------------------------------------
// Parts

@Composable
private fun DrivingChip(text: String) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .height(44.dp)
            .background(Color.White.copy(alpha = 0.07f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Glyph(Glyphs.STEER, 22.dp, Ink.text)
        BasicText(text, style = ts(20, color = Ink.text), maxLines = 1)
    }
}

/** A short note in a pill: Settings' own, and the launcher's (LauncherState.say). */
@Composable
internal fun Toast(text: String?, modifier: Modifier) {
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    AnimatedVisibility(text != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier
                .shadow(12.dp, shape)
                .background(Color(0xFF26292E), shape)
                .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
                .padding(horizontal = 24.dp, vertical = 14.dp),
        ) {
            BasicText(last, style = ts(22, FontWeight.Medium, Ink.strong))
        }
    }
}

@Composable
private fun NavRow(label: String, icon: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPrefs.current
    val accent = p.accent
    Row(
        Modifier
            .fillMaxWidth()
            // Inset rows with tight corners. The selected row is a lighter neutral band with an
            // accent bar on its leading edge: accent fills are kept for a screen's one main action.
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(3.dp))
            .height(76.dp)
            .drawBehind {
                if (selected) {
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.06f))))
                    drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, 0.5f), Offset(size.width, 0.5f), 1.dp.toPx())
                    // The bar keeps the full accent at night too: it is small, and it has to stay
                    // 3:1 against the band to be found at a glance.
                    drawRect(accent, size = Size(4.dp.toPx(), size.height))
                }
            }
            .tap(label, onClick = onClick)
            .padding(start = 20.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val onSelected = Ink.strong
        Glyph(icon, 24.dp, if (selected) onSelected else Ink.sec)
        BasicText(
            label,
            style = ts(24, if (selected) FontWeight.SemiBold else FontWeight.Medium, if (selected) onSelected else Ink.text),
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
    }
}

/** All apps layout: the three pictures, under the title. */
@Composable
private fun LayoutRow() {
    val p = LocalPrefs.current
    val locked = LocalLocked.current
    val toast = LocalToast.current
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(Color.White.copy(alpha = 0.07f), Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
            }
            .padding(top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RowText("All apps layout", "How the All apps screen shows your apps", locked)
        LockGate(locked, toast) {
            Box(Modifier.padding(start = 8.dp, top = 8.dp)) {
                LayoutThumbs(AppsLayout.of(p.appsLayout), w = 112.dp, h = 64.dp) { p.appsLayout = it.key }
            }
        }
    }
}

@Composable
private fun RowText(title: String, sub: String?, locked: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.alpha(if (locked) 0.42f else 1f)) {
        BasicText(title, style = ts(28, FontWeight.Medium).copy(lineHeight = 34.sp), maxLines = 2)
        if (sub != null) {
            BasicText(
                sub,
                style = ts(22, color = Ink.hint).copy(lineHeight = 28.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** While driving: dims [content], shows a lock, and answers a touch with a short note instead. */
@Composable
private fun LockGate(locked: Boolean, toast: SettingsToast, content: @Composable () -> Unit) {
    if (!locked) return content()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Glyph(Glyphs.LOCK, 22.dp, Ink.hint, modifier = Modifier.semantics { contentDescription = "Locked while driving" })
        Box {
            Box(Modifier.alpha(0.42f)) { content() }
            Box(Modifier.matchParentSize().tap("Locked while driving") { toast.show("Stop the car to change this") })
        }
    }
}

@Composable
private fun SettingRow(title: String, sub: String?, last: Boolean = false, control: @Composable () -> Unit) {
    val locked = LocalLocked.current
    val toast = LocalToast.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 89.dp)
            .drawBehind {
                if (!last) {
                    drawLine(
                        Color.White.copy(alpha = 0.07f),
                        Offset(0f, size.height - 0.5f),
                        Offset(size.width, size.height - 0.5f),
                        1f,
                    )
                }
            }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RowText(title, sub, locked, Modifier.weight(1f))
        LockGate(locked, toast, control)
    }
}

/**
 * A switch that also says On or Off, so its state isn't colour alone. The track stays neutral;
 * when on, the knob moves across and takes the accent.
 */
@Composable
internal fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPrefs.current
    val accent = p.accent
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.height(76.dp).tap(if (on) "On" else "Off", role = Role.Switch) { onChange(!on) }.padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(if (on) "On" else "Off", style = ts(22))
        Box(
            Modifier
                .size(72.dp, 40.dp)
                .background(if (on) Color.White.copy(alpha = 0.10f) else Color(0xFF1A1C20), shape)
                .border(1.dp, if (on) Color.White.copy(alpha = 0.30f) else Color(0xFF6E737B), shape)
                .padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .shadow(2.dp, CircleShape)
                    .drawBehind {
                        drawCircle(
                            if (on) {
                                // Lit from the upper left, like the other round controls.
                                Brush.radialGradient(
                                    0f to accent.mix(Color.White, 0.30f),
                                    0.55f to accent,
                                    1f to accent.mix(Color.Black, 0.28f),
                                    center = Offset(size.width * 0.35f, size.height * 0.30f),
                                    radius = size.width * 0.955f,
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color(0xFFF4F5F7), Color(0xFFB4BAC2)))
                            },
                        )
                    },
            )
        }
    }
}

/** Controls look 48 dp tall; their touch area stays the full 76 dp row height (in-car target size). */
internal val CONTROL_H = 48.dp
internal val TOUCH_H = 76.dp

@Composable
internal fun Segmented(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    /** How tall the buttons are drawn; the touch area is always the full 76 dp. */
    controlHeight: Dp = CONTROL_H,
    /** True shares [modifier]'s width equally between the options. */
    fill: Boolean = false,
    minWidth: Dp = 72.dp,
    fontSize: Int = 22,
    onSelect: (Int) -> Unit,
) {
    val p = LocalPrefs.current
    val accent = p.accent
    val r = 4.dp
    Row(
        modifier
            .height(TOUCH_H)
            .drawBehind {
                // The group's outline and fill, drawn around the band in the middle.
                val band = controlHeight.toPx()
                val top = (size.height - band) / 2f
                val cr = CornerRadius(r.toPx())
                drawRoundRect(Color.White.copy(alpha = 0.035f), Offset(0f, top), Size(size.width, band), cr)
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    Color.White.copy(alpha = 0.12f),
                    Offset(stroke / 2, top + stroke / 2),
                    Size(size.width - stroke, band - stroke),
                    cr,
                    style = Stroke(stroke),
                )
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
                        .drawBehind {
                            if (on) {
                                // The chosen one: a lighter neutral face with an accent bar along the bottom.
                                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.09f))))
                                drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, 0.5f), Offset(size.width, 0.5f), 1.dp.toPx())
                                val bar = 3.dp.toPx()
                                drawRect(accent, Offset(0f, size.height - bar), Size(size.width, bar))
                            }
                            if (!last) {
                                drawLine(
                                    Color.White.copy(alpha = 0.08f),
                                    Offset(size.width - 0.5f, 0f),
                                    Offset(size.width - 0.5f, size.height),
                                    1.dp.toPx(),
                                )
                            }
                        }
                        .padding(horizontal = if (fill) 4.dp else 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val color = if (on) Ink.strong else Ink.text
                    BasicText(label, style = ts(fontSize, if (on) FontWeight.SemiBold else FontWeight.Normal, color), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Swatches() {
    val p = LocalPrefs.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ACCENTS.forEach { (name, color) ->
            val on = p.accent.toArgb() == color.toArgb()
            Column(
                Modifier.size(84.dp, 76.dp).tap(if (on) "$name, selected" else name, role = Role.RadioButton) {
                    p.accentArgb =
                        color.toArgb()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .drawBehind {
                            val r = size.minDimension / 2f
                            if (on) {
                                drawCircle(Color(0xFFE6E8EB), radius = r + 4.dp.toPx())
                                drawCircle(Color(0xFF08090B), radius = r + 2.dp.toPx())
                            } else {
                                drawCircle(Color.White.copy(alpha = 0.30f), radius = r + 1.dp.toPx())
                            }
                            drawCircle(
                                Brush.radialGradient(
                                    0f to AccentFill.swatchLit(color),
                                    0.55f to color,
                                    1f to AccentFill.swatchShaded(color),
                                    center = Offset(size.width * 0.35f, size.height * 0.30f),
                                    radius = r * 1.5f,
                                ),
                                radius = r,
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) Glyph(Glyphs.CHECK, 24.dp, AccentFill.swatchInk(color), stroke = 3f)
                }
                BasicText(name, style = ts(16, if (on) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun ValueButton(label: String, muted: Boolean = false, icon: String = Glyphs.CHEVRON, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    // The touch area is the full row height; the button itself is drawn 48 dp tall.
    Box(Modifier.height(TOUCH_H).tap(label, onClick = onClick), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .height(CONTROL_H)
                .widthIn(min = 72.dp, max = 280.dp)
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.03f))), shape)
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                .padding(start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                label,
                style = ts(22, FontWeight.Medium, if (muted) Ink.hint else Ink.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Glyph(icon, 20.dp, if (muted) Ink.hint else Ink.soft, stroke = 2.2f)
        }
    }
}

/**
 * The one accent key on a row or sheet line: opens Android's page where Imola Deck is given the
 * access that line needs. It leaves Imola Deck, so it carries the "open" arrow. Drawn [drawn] tall;
 * its touch area is the full 76 dp.
 */
@Composable
internal fun AllowKey(drawn: Dp = CONTROL_H, onClick: () -> Unit) {
    val p = LocalPrefs.current
    val accent = p.accent
    val night = Night.on
    val shape = RoundedCornerShape(4.dp)
    val band = AccentFill.sheetButton(accent, night)
    val ink = AccentFill.label(accent, night, if (night) Ink.strong else Color.White)
    Box(Modifier.height(TOUCH_H).tap("Allow notification access", onClick = onClick), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .height(drawn)
                .background(Brush.verticalGradient(listOf(band.top, band.bottom)), shape)
                .border(1.dp, accent.mix(Color.White, 0.3f).copy(alpha = 0.6f), shape)
                .padding(start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText("Allow", style = ts(22, FontWeight.SemiBold, ink), maxLines = 1)
            Glyph(Glyphs.OPEN, 20.dp, ink, stroke = 2.2f)
        }
    }
}

/** A dimmed backdrop and a centred sheet; tapping outside closes it. */
@Composable
internal fun SheetFrame(
    title: String,
    icon: String,
    width: Int,
    /** A share of the screen's height, for a sheet with a list in it. Left out, the sheet is as tall as what is in it. */
    height: Float? = null,
    /** Room kept clear above and below, for a sheet drawn over the whole screen. */
    margin: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val st = LocalLauncher.current
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).tapGuard().tap("Close") { st.sheet = null }.padding(vertical = margin),
        contentAlignment = Alignment.Center,
    ) {
        TabbedPanel(
            title,
            icon,
            primary = false,
            solid = true,
            modifier = Modifier.width(width.dp)
                .then(if (height != null) Modifier.fillMaxHeight(height) else Modifier.height(IntrinsicSize.Min))
                .swallowTaps(),
            panelModifier = if (height == null) Modifier.wrapContentHeight() else Modifier,
            onTitleClick = { st.sheet = null },
            content = content,
        )
    }
}

@Composable
internal fun SheetButton(label: String, primary: Boolean, modifier: Modifier = Modifier, icon: String? = null, onClick: () -> Unit) {
    val p = LocalPrefs.current
    val accent = p.accent
    val shape = RoundedCornerShape(6.dp)
    val night = Night.on
    val band = AccentFill.sheetButton(accent, night)
    val text = if (primary) AccentFill.label(accent, night, if (night) Ink.strong else Color.White) else Ink.text
    Box(
        modifier
            .height(60.dp)
            .widthIn(min = 140.dp)
            .background(
                if (primary) {
                    Brush.verticalGradient(listOf(band.top, band.bottom))
                } else {
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.04f)))
                },
                shape,
            )
            .border(1.dp, if (primary) accent.mix(Color.White, 0.3f).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.16f), shape)
            .tap(label, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicText(label, style = ts(22, if (primary) FontWeight.SemiBold else FontWeight.Medium, text), maxLines = 1)
            if (icon != null) Glyph(icon, 20.dp, text, stroke = 2.2f)
        }
    }
}

@Composable
private fun Confirm(title: String, body: String, action: String, onConfirm: () -> Unit) {
    val st = LocalLauncher.current
    SheetFrame(title, Glyphs.SLIDERS, 600) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            BasicText(body, style = ts(22, color = Ink.text).copy(lineHeight = 30.sp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End)) {
                SheetButton("Cancel", primary = false) { st.sheet = null }
                SheetButton(action, primary = true, onClick = onConfirm)
            }
        }
    }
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
    SheetFrame("Menu bar in other apps", Glyphs.CARD, 820) {
        Column(
            Modifier.fillMaxWidth().padding(
                start = 26.dp,
                end = 26.dp,
                top = if (tight) 14.dp else 20.dp,
                bottom = if (tight) 16.dp else 22.dp,
            ),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (tight) 10.dp else 16.dp),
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
                Modifier.fillMaxWidth().padding(top = if (tight) 16.dp else 28.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
            ) {
                SheetButton("Not now", primary = false) {
                    p.barWanted = false
                    onDone()
                }
                SheetButton("Open Accessibility", primary = true, icon = Glyphs.OPEN) {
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
private fun BarPoint(icon: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Glyph(icon, 26.dp, Ink.sec, modifier = Modifier.padding(top = 2.dp))
        BasicText(text, style = ts(22).copy(lineHeight = (TextScale.scaled(22) * 1.32f).sp), modifier = Modifier.weight(1f))
    }
}

/**
 * Settings › Unit: a tile for each of the unit's own pages that this unit really has, and This unit,
 * which opens the sheet of what Imola Deck reads from it (see ThisUnit.kt). Leaving Imola Deck is marked with the "open" arrow.
 * The whole tab waits while the car moves: every one of these pages is a long look away.
 */
@Composable
private fun UnitGrid(locked: Boolean) {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val toast = LocalToast.current
    val pages = remember(st.apps, p.vehiclePkg) { UnitPage.values().filter { UnitPages.intent(ctx, it, st.apps, p) != null } }
    // null stands for This unit, which is always first.
    val cells: List<UnitPage?> = listOf<UnitPage?>(null) + pages
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (r in 0 until 3) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
                        locked = locked,
                    ) {
                        when {
                            locked -> toast.show("Stop the car to open this")
                            page == null -> st.sheet = Sheet.THIS_UNIT
                            !UnitPages.open(ctx, page, st.apps, p) -> toast.show("This unit didn’t open it")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.UnitTile(title: String, sub: String, icon: String, leaves: Boolean, locked: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    val quiet = Ink.sec
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.025f))), shape)
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .tap(if (locked) "$title, locked while driving" else title, onClick = onClick),
    ) {
        Column(
            Modifier.fillMaxSize().alpha(if (locked) 0.42f else 1f).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Glyph(icon, 34.dp, Ink.strong, stroke = 1.7f)
            BasicText(title, style = ts(28, FontWeight.Medium).copy(lineHeight = 32.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(sub, style = ts(20, color = quiet).copy(lineHeight = 24.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Glyph(
            when {
                locked -> Glyphs.LOCK
                leaves -> Glyphs.OPEN
                else -> Glyphs.CHEVRON
            },
            22.dp,
            quiet,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp),
            stroke = if (leaves && !locked) 2f else 2.2f,
        )
    }
}

@Composable
private fun About(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val texts = remember {
        fun raw(id: Int) = ctx.resources.openRawResource(id).bufferedReader().use { it.readText() }
        listOf(
            "Imola Deck" to "Copyright 2026 hiruna-e46. Licensed under the Apache License, Version 2.0 (below).",
            "Barlow typeface" to raw(R.raw.ofl_barlow),
            "AndroidX, Jetpack Compose, Kotlin and kotlinx.coroutines" to
                "Copyright The Android Open Source Project, JetBrains s.r.o. and contributors. " +
                "Licensed under the Apache License, Version 2.0:\n\n" + raw(R.raw.apache_2_0),
        )
    }
    // Read once as the sheet opens, not on every speed reading while it is showing.
    val signals = remember { UnitData.detected() }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).tapGuard().tap("Close", onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        TabbedPanel(
            "About Imola Deck",
            Glyphs.FILES,
            primary = false,
            solid = true,
            modifier = Modifier.width(760.dp).fillMaxHeight(0.96f).swallowTaps(),
            onTitleClick = onDismiss,
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp)) {
                Fact("Version", versionName(ctx))
                Fact("Head unit", "${socName()} · Android ${androidVersion()} (API ${Build.VERSION.SDK_INT})")
                Fact("Car signals", signals)
                BasicText(
                    DISCLAIMER,
                    style = ts(17, color = Ink.sec).copy(lineHeight = 24.sp),
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
                BasicText(
                    "Open-source licences",
                    style = ts(24, FontWeight.SemiBold),
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                texts.forEach { (title, body) ->
                    BasicText(title, style = ts(21, FontWeight.SemiBold), modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                    BasicText(body.trim(), style = ts(15, color = Ink.soft))
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BasicText(label, style = ts(22, color = Ink.hint), modifier = Modifier.width(170.dp))
        BasicText(value, style = ts(22, FontWeight.Medium), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AppPicker(title: String, apps: List<AppEntry>, onDismiss: () -> Unit, onPick: (AppEntry) -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .tapGuard()
            .tap("Close", onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        TabbedPanel(
            title,
            Glyphs.APPS,
            primary = false,
            solid = true,
            modifier = Modifier.width(560.dp).fillMaxHeight(0.96f).swallowTaps(),
        ) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                items(apps, key = { it.key }) { app ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(76.dp)
                            .drawBehind {
                                drawLine(Ink.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                            }
                            .tap(app.label) { onPick(app) }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val icon = app.icon
                        if (icon != null) {
                            Image(icon, contentDescription = null, modifier = Modifier.size(44.dp))
                        } else {
                            Spacer(Modifier.size(44.dp))
                        }
                        BasicText(app.label, style = ts(22), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private const val DISCLAIMER =
    "Imola Deck is an independent, unofficial, non-commercial project. It is not affiliated with, endorsed by, " +
        "sponsored by or approved by BMW AG, any BMW Group company, Apple or Google. BMW, iDrive and related names " +
        "are trademarks of BMW AG and are used only to describe compatibility and design inspiration. " +
        "Apple CarPlay is a trademark of Apple Inc. Android and Android Auto are trademarks of Google LLC. " +
        "Bluetooth is a trademark of Bluetooth SIG, Inc. Wi-Fi is a trademark of Wi-Fi Alliance. " +
        "Imola Deck contains no BMW software, logos, icons or fonts."

@Composable
internal fun Heading(text: String) {
    BasicText(
        text.uppercase(),
        style = ts(16, FontWeight.SemiBold, Ink.sec).copy(letterSpacing = 0.06.em),
        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
    )
}
