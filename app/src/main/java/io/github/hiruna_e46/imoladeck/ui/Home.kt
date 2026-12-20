package io.github.hiruna_e46.imoladeck.ui

import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.SELF_SETTINGS
import io.github.hiruna_e46.imoladeck.UnitData

enum class Screen { HOME, APPS, SETTINGS, CAR, SETUP, NOW }

/** Sheets opened from Settings. */
enum class Sheet { DEFAULT_HOME, RESET, ABOUT, LICENCES, PICK_CARPLAY, PICK_RADIO, PICK_VEHICLE, BAR_SETUP, THIS_UNIT, UNIT_REPORT }

class LauncherState {
    var screen by mutableStateOf(Screen.HOME)
    var apps by mutableStateOf(emptyList<AppEntry>())

    /**
     * True until the first-run questions have been offered: once when the launcher starts and once
     * at the start of each drive, never again at every stop.
     */
    var setupDue = true

    /** True while the "Choose the CarPlay app" (or phone app) sheet is open: the app couldn't be found, or hasn't been chosen yet. */
    var choosingCarplay by mutableStateOf(false)

    /** Centre of the All apps ring on Home, in root pixels: where the List dial glides from and back to. */
    var ringOnHome: Offset? = null

    /**
     * Where Home's All apps ring is laid out. Read again when All apps opens: a position recorded
     * while Home was still scaling in (0.985 to 1) would land the dial a few pixels off the ring.
     */
    var ringCoords: LayoutCoordinates? = null

    /** The Home ⇄ List dial move: 0 = the dial sits on Home's All apps ring, 1 = settled in the List. */
    var listMotion by mutableFloatStateOf(1f)

    /** True while All apps (List) runs its own entrance or exit instead of the usual cross-fade. */
    var listMorph by mutableStateOf(false)

    /** Set to play the List's exit and then go Home. */
    var closingList by mutableStateOf(false)

    /** Home, by Back or the Home dial: the List plays its exit first when it can. */
    fun goHome(listLayout: Boolean) {
        if (screen == Screen.APPS && listLayout && ringOnHome != null && !closingList) {
            closingList = true
        } else {
            screen = Screen.HOME
        }
    }

    /** All apps from Home; the List layout plays the dial move. */
    fun openApps(listLayout: Boolean) {
        ringCoords?.takeIf { it.isAttached }?.let { ringOnHome = it.boundsInRoot().center }
        listMorph = listLayout && ringOnHome != null
        // Set before the first frame, so the List never shows settled for a frame before it moves.
        listMotion = if (listMorph) 0f else 1f
        screen = Screen.APPS
    }

    /** The Settings sheet or confirm that is open, if any (Back closes it first). */
    var sheet by mutableStateOf<Sheet?>(null)

    /** True while the Quick controls sheet is open over the launcher. */
    var quick by mutableStateOf(false)

    /** Set to open Settings on its Unit tab (the bar's Quick controls can ask for that). */
    var settingsUnitTab by mutableStateOf(false)
}

/** True while a text field has the keyboard up (MainActivity shows the navigation bar meanwhile). */
object Typing {
    var active by mutableStateOf(false)
}

val LocalLauncher = staticCompositionLocalOf<LauncherState> { error("LauncherState not provided") }

/** Opens the app chosen for a role, or the best guess; returns false if none is installed. */
fun openRole(context: Context, chosen: String, apps: List<AppEntry>, key: String): Boolean {
    val pkg = chosen.ifBlank { AppRepo.guess(apps, key)?.pkg ?: "" }
    return AppRepo.launch(context, pkg)
}

fun roleLabel(chosen: String, apps: List<AppEntry>, key: String): String? {
    val entry = if (chosen.isNotBlank()) apps.firstOrNull { it.pkg == chosen } else AppRepo.guess(apps, key)
    return entry?.label
}

/** Android's Bluetooth app, whose session carries the phone's music. It has no screen to open. */
const val BLUETOOTH_PKG = "com.android.bluetooth"

/**
 * Home: one page, nothing to swipe. Radio (or Music while music plays) and All apps in a
 * narrow column, with CarPlay and My car at equal widths. What is pressed most sits nearest the
 * driver: for right-hand drive the narrow column is on the right and My car, which is mostly looked
 * at, is on the left. Driver side › Left mirrors the row.
 */
@Composable
fun ColumnScope.HomeScreen() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val gap = 24.dp
    val music = UnitData.music.takeIf { p.musicCard }
    TopStrip(Screen.HOME)
    val column: @Composable () -> Unit = {
        Column(Modifier.width(214.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
            Crossfade(music != null, Modifier.weight(1f).fillMaxWidth(), animationSpec = tween(300), label = "music") { playing ->
                if (playing) {
                    // The card opens Imola Deck's own Now playing screen for every source; the app that
                    // is playing can be opened from there, if it has a screen of its own.
                    MusicTile { st.screen = Screen.NOW }
                } else {
                    Column { SmallTile("Radio", Glyphs.RADIO) { openRole(ctx, p.radioPkg, st.apps, "radio") } }
                }
            }
            SmallTile("All apps", Glyphs.APPS, ringAnchor = true) { st.openApps(p.appsLayout == "list") }
        }
    }
    val carplay: @Composable RowScope.() -> Unit = {
        Tile(phoneTitle(p), phoneGlyph(p), primary = true, modifier = Modifier.weight(1f).fillMaxHeight(), onOpen = {
            // The unit's CarPlay app is found by name. For Android, ask once which app it is (the
            // choice is kept), since units name their phone apps in many ways.
            val ask = p.phoneType == "android" && p.carplayPkg.isBlank()
            if (ask || !openRole(ctx, p.carplayPkg, st.apps, "carplay")) st.choosingCarplay = true
        }) {
            val line = 36.dp
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
            ) {
                val connected = UnitData.carplayConnected
                // A spacer as tall as the status line keeps the ring in the middle of the card.
                Spacer(Modifier.height(line))
                ChromeRing(phoneGlyph(p), 176.dp, 65.dp, lit = true)
                Box(Modifier.height(line), contentAlignment = Alignment.Center) {
                    BasicText(
                        // Only CarPlay reports its connection, so only an iPhone tile can say "Not connected",
                        // and only on a unit that has ever reported it: with no report the line stays empty.
                        if (connected) {
                            "Connected · ${UnitData.phoneName}"
                        } else if (p.phoneType == "iphone" &&
                            p.seenPhone
                        ) {
                            "Not connected"
                        } else {
                            ""
                        },
                        style = ts(
                            22,
                            if (connected) FontWeight.Medium else FontWeight.Normal,
                            if (connected) Ink.text else Ink.sec,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    val car: @Composable RowScope.() -> Unit = { MyCarTile() }
    Row(
        Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (p.driverRight) {
            car()
            carplay()
            column()
        } else {
            column()
            carplay()
            car()
        }
    }
}

@Composable
private fun ColumnScope.SmallTile(label: String, icon: String, ringAnchor: Boolean = false, onOpen: () -> Unit) {
    val st = LocalLauncher.current
    Tile(label, icon, primary = false, modifier = Modifier.weight(1f).fillMaxWidth(), kind = TitleKind.SMALL_TILE, onOpen = onOpen) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                // Recorded only while Home is on screen (a hidden page is parked off screen).
                if (ringAnchor) {
                    Modifier
                        // Kept, and read when All apps opens (see openApps). Never during the List's exit:
                        // Home is scaling in then, and the dial is still flying to the spot taken at opening.
                        .onGloballyPositioned {
                            if (st.screen == Screen.HOME && !st.closingList) {
                                st.ringCoords = it
                                st.ringOnHome = it.boundsInRoot().center
                            }
                        }
                        // Out of sight while the List's dial lands on it, then back in the same frame
                        // the dial goes: the two are drawn alike, so the swap does not show.
                        .graphicsLayer { if (st.closingList) alpha = 0f }
                } else {
                    Modifier
                },
            ) {
                ChromeRing(icon, 104.dp, 40.dp, lit = false)
            }
        }
    }
}

/**
 * Music in place of Radio: the cover fills the card under a dark fade, with the song,
 * the artist and three plain buttons. Tapping the song opens Now playing.
 */
@Composable
private fun MusicTile(onOpen: () -> Unit) {
    val m = UnitData.music ?: return
    val body: @Composable ColumnScope.() -> Unit = {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val art = m.art
            if (art != null) {
                val img = remember(art) { art.asImageBitmap() }
                Image(img, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.matchParentSize().background(Color(0xFF262930)), contentAlignment = Alignment.TopCenter) {
                    Glyph(Glyphs.NOTE, 64.dp, Ink.muted, modifier = Modifier.padding(top = 26.dp), stroke = 1.4f)
                }
            }
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0f to Color(0x1A000000), 0.45f to Color(0x8C000000), 1f to Color(0xE0000000)),
                ),
            )
            // Two kinds of target. The whole card above the keys opens Now playing, not
            // only the lines of text. The keys look 48 dp, but each one's touch area is a third of
            // the card wide and 76 dp tall; that row is drawn last, so it wins where the two meet.
            Column(
                Modifier.fillMaxSize().tap("Now playing: ${m.title}, ${m.artist}", onClick = onOpen)
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 64.dp),
                verticalArrangement = Arrangement.Bottom,
            ) {
                // Read at a glance while driving, so at least 20 px at every Text size.
                BasicText(
                    m.title,
                    style = ts(22, FontWeight.SemiBold, Ink.strong).copy(lineHeight = (TextScale.scaled(22) + 4f).sp),
                    // Two lines of title and the artist don't fit above the keys at Large.
                    maxLines = if (LocalPrefs.current.largeText && m.artist.isNotEmpty()) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (m.artist.isNotEmpty()) {
                    BasicText(
                        m.artist,
                        style = ts(20, color = Ink.soft),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(76.dp)) {
                MediaKey(Glyphs.PREV, "Previous track", Modifier.weight(1f).fillMaxHeight()) { UnitData.prev() }
                MediaKey(
                    if (m.playing) Glyphs.PAUSE else Glyphs.PLAY,
                    if (m.playing) "Pause" else "Play",
                    Modifier.weight(1f).fillMaxHeight(),
                ) {
                    UnitData.playPause()
                }
                MediaKey(Glyphs.NEXT, "Next track", Modifier.weight(1f).fillMaxHeight()) { UnitData.next() }
            }
        }
    }
    // The card itself isn't one big button: the song and the three keys are separate targets.
    TabbedPanel("Music", Glyphs.NOTE, primary = false, modifier = Modifier.fillMaxSize(), kind = TitleKind.SMALL_TILE, content = body)
}

@Composable
private fun MediaKey(icon: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    // The glyph stays where the 48 dp key drew it: centred 36 dp above the card's bottom edge.
    Box(modifier.tap(label, onClick = onClick), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.padding(bottom = 22.dp)) { Glyph(icon, 28.dp, Ink.bright, fill = true) }
    }
}

/**
 * Shown when the CarPlay tile can't find its app (not installed, or renamed by a firmware update):
 * pick the app once and it opens, instead of a silent jump to Settings.
 */
@Composable
fun CarplayChooser() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val apps = remember(st.apps) { st.apps.filter { it.pkg != SELF_SETTINGS } }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).tapGuard().tap("Close") { st.choosingCarplay = false },
        contentAlignment = Alignment.Center,
    ) {
        val iphone = p.phoneType == "iphone"
        TabbedPanel(
            if (iphone) "Choose the CarPlay app" else "Choose the phone app",
            phoneGlyph(p),
            primary = false,
            solid = true,
            modifier = Modifier.width(640.dp).height(470.dp).swallowTaps(),
        ) {
            BasicText(
                if (iphone) {
                    "The CarPlay app isn’t installed or was renamed. Pick the app that runs CarPlay on this unit."
                } else {
                    "Pick the app on this unit that connects your phone. It is asked once; change it in Settings › Apps."
                },
                style = ts(20, color = Ink.sec),
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 10.dp),
            )
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(apps, key = { it.key }) { app ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(76.dp)
                            .tap(app.label) {
                                p.carplayPkg = app.pkg
                                st.choosingCarplay = false
                                AppRepo.launch(ctx, app.pkg, app.cls)
                            }
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        AppFace(app, 52.dp)
                        BasicText(
                            app.label,
                            style = ts(24, FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Glyph(Glyphs.CHEVRON, 22.dp, Ink.muted, stroke = 2f)
                    }
                }
            }
        }
    }
}
