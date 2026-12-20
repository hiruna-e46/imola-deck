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
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.SELF_SETTINGS
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.launchApp

enum class Screen { HOME, APPS, SETTINGS, CAR, SETUP, NOW }

/** Sheets opened from Settings. */
enum class Sheet {
    DEFAULT_HOME,
    RESET,
    ABOUT,
    LICENCES,
    PICK_CARPLAY,
    PICK_RADIO,
    PICK_VEHICLE,
    BAR_SETUP,
    THIS_UNIT,
    UNIT_REPORT,
}

class LauncherState {
    var screen by mutableStateOf(Screen.HOME)
    var apps by mutableStateOf(emptyList<AppEntry>())

    /**
     * True until the first-run questions have been offered: once when the launcher starts and once
     * at the start of each drive, never again at every stop.
     */
    var setupDue = true

    /**
     * The role whose app chooser is open ("carplay" or "radio"): its app couldn't be opened, or
     * (Android phones) hasn't been chosen yet. Null when none is open.
     */
    var choosingRole by mutableStateOf<String?>(null)

    /**
     * What is being opened: a Home tile's role or an All apps row's key, from the tap until Imola
     * Deck leaves the screen (MainActivity.onPause). [openingShown] turns on if that takes longer
     * than [OPENING_SHOW_MS], so a fast app never flashes "Opening…".
     */
    var opening by mutableStateOf<String?>(null)
    var openingLabel = ""
    var openingShown by mutableStateOf(false)

    /** Bumped by every tap that opens something, so a second tap on the same tile starts the timing again. */
    var openingSerial by mutableIntStateOf(0)

    fun startOpening(key: String, label: String) {
        openingLabel = label
        openingShown = false
        opening = key
        openingSerial++
    }

    /** True while [key] has been opening for long enough to say so. */
    fun showsOpening(key: String): Boolean = opening == key && openingShown

    /** A short note at the bottom of the launcher ("Video didn't open…"). [noteSerial] restarts its timer. */
    var note by mutableStateOf<String?>(null)
    var noteSerial by mutableIntStateOf(0)

    fun say(text: String) {
        note = text
        noteSerial++
    }

    /** Android pages still to open after the first run's Done, one each time Imola Deck is back in front. */
    val setupPages = mutableListOf<String>()

    /** When the first run asked for [setupPages] (elapsedRealtime). A queue older than a few minutes is dropped. */
    var setupPagesAt = 0L

    /** Bumped each time the launcher comes back to the front, so states read from Android are read again. */
    var resumes by mutableIntStateOf(0)

    /** Bumped to ask MainActivity for a fresh app list (an app that wouldn't open may have been removed). */
    var reloadAsked by mutableIntStateOf(0)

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

/** How long an app may take to come up before its tile or row says "Opening…" (see LauncherState.opening). */
const val OPENING_SHOW_MS = 700L

/** How long after the tap an app counts as not having opened at all. */
const val OPENING_GIVE_UP_MS = 10_000L

val LocalLauncher = staticCompositionLocalOf<LauncherState> { error("LauncherState not provided") }

/**
 * Opens the app chosen for a role, or the best guess; returns false if it didn't open (a chosen app
 * that has gone is not swapped for the guess: the tile offers the chooser instead). A launch counts
 * toward "your 5 most used" in All apps, for the app's entry in the list.
 */
fun openRole(context: Context, chosen: String, apps: List<AppEntry>, key: String): Boolean {
    val pkg = chosen.ifBlank { AppRepo.guess(apps, key)?.pkg ?: "" }
    val entry = apps.firstOrNull { it.pkg == pkg } ?: return AppRepo.launch(context, pkg)
    return launchApp(context, Prefs.get(context), entry, byPackage = true)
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
                    Column {
                        SmallTile("Radio", Glyphs.RADIO, opening = st.showsOpening("radio")) {
                            // Not installed any more, or renamed: pick its app, instead of a tap that does nothing.
                            if (openRole(ctx, p.radioPkg, st.apps, "radio")) {
                                st.startOpening("radio", "Radio")
                            } else {
                                st.choosingRole = "radio"
                            }
                        }
                    }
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
            if (ask || !openRole(ctx, p.carplayPkg, st.apps, "carplay")) {
                st.choosingRole = "carplay"
            } else {
                st.startOpening("carplay", phoneShort(p))
            }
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
                        if (st.showsOpening("carplay")) {
                            "Opening…"
                        } else if (connected) {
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
private fun ColumnScope.SmallTile(label: String, icon: String, ringAnchor: Boolean = false, opening: Boolean = false, onOpen: () -> Unit) {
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
                // Opening: the ring's arc lights up and a line says so, until the app is in front.
                ChromeRing(icon, 104.dp, 40.dp, lit = opening)
            }
            if (opening) {
                // In the 30 dp left under the centred ring, so the ring never moves.
                BasicText(
                    "Opening…",
                    style = ts(20, FontWeight.Medium, Ink.strong),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
                )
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
 * Shown when a Home tile can't open its app (not installed, or renamed by a firmware update): pick
 * the app once and it opens, instead of a tap that does nothing. [role] is "carplay" (the phone
 * tile) or "radio"; the pick is kept, as in Settings › Apps.
 */
@Composable
fun RoleChooser(role: String) {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val apps = remember(st.apps) { st.apps.filter { it.pkg != SELF_SETTINGS } }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).tapGuard().tap("Close") { st.choosingRole = null },
        contentAlignment = Alignment.Center,
    ) {
        val iphone = p.phoneType == "iphone"
        val radio = role == "radio"
        TabbedPanel(
            when {
                radio -> "Radio didn’t open"
                iphone -> "Choose the CarPlay app"
                else -> "Choose the phone app"
            },
            if (radio) Glyphs.RADIO else phoneGlyph(p),
            primary = false,
            solid = true,
            modifier = Modifier.width(640.dp).height(470.dp).swallowTaps(),
        ) {
            BasicText(
                when {
                    radio -> "The radio app isn’t on this unit any more, or was renamed. Pick the app the Radio tile opens."
                    iphone -> "The CarPlay app isn’t installed or was renamed. Pick the app that runs CarPlay on this unit."
                    else -> "Pick the app on this unit that connects your phone. It is asked once; change it in Settings › Apps."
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
                                if (radio) p.radioPkg = app.pkg else p.carplayPkg = app.pkg
                                st.choosingRole = null
                                if (launchApp(ctx, p, app)) st.startOpening(role, app.label)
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
