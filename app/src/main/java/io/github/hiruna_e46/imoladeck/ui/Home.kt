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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.launchApp
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale

enum class Screen { HOME, APPS, SETTINGS, CAR, SETUP, NOW }

/** Sheets opened from Settings. */
enum class Sheet {
    DEFAULT_HOME,
    RESET,
    ABOUT,
    PICK_CARPLAY,
    PICK_RADIO,
    PICK_VEHICLE,
    BAR_SETUP,
    THIS_UNIT,
    UNIT_REPORT,
}

class LauncherState {
    private var shown by mutableStateOf(Screen.HOME)

    /** The screen showing. Coming to All apps from any other screen starts a new [appsVisit]. */
    var screen: Screen
        get() = shown
        set(value) {
            if (value == Screen.APPS && shown != Screen.APPS) appsVisit++
            shown = value
        }

    /**
     * Bumped as All apps comes on screen, in the same change as [screen], so All apps reads the
     * launch history again before its first frame (and not while it is being looked at).
     */
    var appsVisit by mutableIntStateOf(0)
        private set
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
     * than [Durations.durationOpeningShow], so a fast app never flashes "Opening…".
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

    /**
     * The message band on the bottom edge of the screen: the one place the launcher, Settings and
     * My car show a short message ("Video didn't open…"). MainActivity hosts it once.
     */
    val messages = MessageBandState()

    /** Shows [text] in the message band for 5 s (a touch closes it sooner). Every message uses INFO. */
    fun say(text: String, glyph: String = Glyphs.INFO) = messages.say(text, glyph)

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

    /** True once the List's dial knows its own place, so it is drawn on Home's ring as the entrance starts. */
    var listDialPlaced by mutableStateOf(false)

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

    /**
     * True while Settings shows its Unit tab, so Settings comes back on the tab it was left on (Back
     * leaves it as it is). Its own tab switch sets it; the Settings key in Quick controls, the
     * launcher's or the bar's, clears it.
     */
    var settingsUnitTab by mutableStateOf(false)
}

/** True while a text field has the keyboard up (MainActivity shows the navigation bar meanwhile). */
object Typing {
    var active by mutableStateOf(false)
}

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

/** Home's narrow column (Radio or Music above All apps). Layout geometry, no token. */
private val HOME_COLUMN_W = 214.dp

/** The 1024 x 600 canvas every screen is laid out on (see DesignScale). Layout geometry, no token. */
private val DESIGN_W = 1024.dp
private val DESIGN_H = 600.dp

/**
 * The size of Home's two wide tiles, CarPlay and My car: the screen under the menu bar less Home's
 * margins, then the width less the narrow column and the two gaps, shared by the two. The My car
 * editor lays its preview out at this size, so the photo is cropped there as it is on Home.
 */
@Composable
internal fun homeTileSize(): DpSize {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    // The menu bar's height, worked out as MenuBar does.
    val bar = remember(density) { with(density) { BarService.barHeightPx(ctx).toDp() } }
    return DpSize(
        width = (DESIGN_W - Dims.sizeMargin * 2 - HOME_COLUMN_W - Dims.space24 * 2) / 2,
        height = DESIGN_H - bar - Dims.sizeMargin * 2,
    )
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
    // The gap between the tiles; homeTileSize counts it too.
    val gap = Dims.space24
    val music = UnitData.music.takeIf { p.musicCard }
    val column: @Composable () -> Unit = {
        Column(Modifier.width(HOME_COLUMN_W).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
            Crossfade(
                music != null,
                Modifier.weight(1f).fillMaxWidth(),
                animationSpec = tween(Durations.durationMedium2),
                label = "music",
            ) { playing ->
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
            val line = Dims.phoneTileStatusH
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(Dims.space20),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dims.space22, Alignment.CenterVertically),
            ) {
                val connected = UnitData.carplayConnected
                // A spacer as tall as the status line keeps the ring in the middle of the card.
                Spacer(Modifier.height(line))
                ChromeRing(phoneGlyph(p), Dims.sizeRingHero, Dims.ringGlyphHero, lit = true)
                Box(Modifier.heightIn(min = line), contentAlignment = Alignment.Center) {
                    if (st.showsOpening("carplay")) {
                        OpeningIndicator(spinner = false)
                    } else {
                        // Only CarPlay reports its connection, so only an iPhone tile can say "Not connected",
                        // and only on a unit that has ever reported it: with no report the line stays empty.
                        val status = when {
                            connected -> "Connected · ${UnitData.phoneName}"
                            p.phoneType == "iphone" && p.seenPhone -> "Not connected"
                            else -> ""
                        }
                        BasicText(
                            status,
                            style = text(
                                TypeScale.body,
                                if (connected) Palette.inkText else Palette.inkSec,
                                if (connected) FontWeight.Medium else FontWeight.Normal,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
    val car: @Composable RowScope.() -> Unit = { MyCarTile() }
    // No strip on Home: the menu bar above has the clock and the keys, and the tiles start a margin under it.
    Row(
        Modifier.weight(1f).fillMaxWidth().padding(top = Dims.sizeMargin),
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
                        // Out of sight while the List's dial is on screen, in the entrance and the exit:
                        // the two are drawn alike, so the swap does not show, and Home fading out under
                        // the dial would otherwise show a second ring as the dial lifts off.
                        .graphicsLayer {
                            val entering = st.screen == Screen.APPS && st.listMorph && st.listDialPlaced
                            if (st.closingList || entering) alpha = 0f
                        }
                } else {
                    Modifier
                },
            ) {
                // Opening: the ring's arc lights up and a line says so, until the app is in front.
                ChromeRing(icon, Dims.sizeRingTile, Dims.ringGlyphTile, lit = opening)
            }
            if (opening) {
                // In the room left under the centred ring, so the ring never moves (the word may
                // touch the bezel at 24: an open item in the design system).
                OpeningIndicator(Modifier.align(Alignment.BottomCenter).padding(bottom = Dims.space2), spinner = false)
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
                Box(Modifier.matchParentSize().background(Palette.surfaceMusicPlaceholder), contentAlignment = Alignment.TopCenter) {
                    Glyph(Glyphs.NOTE, Dims.musicTileNote, Palette.inkMuted, modifier = Modifier.padding(top = Dims.space26), stroke = 1.4f)
                }
            }
            Box(Modifier.matchParentSize().background(MusicFade))
            // Two kinds of target. The whole card above the keys opens Now playing, not
            // only the lines of text. The keys look 48 dp, but each one's touch area is a third of
            // the card wide and 76 dp tall; that row is drawn last, so it wins where the two meet.
            Column(
                Modifier.fillMaxSize().tap("Now playing: ${m.title}, ${m.artist}", onClick = onOpen)
                    .padding(start = Dims.space12, end = Dims.space12, top = Dims.space12, bottom = Dims.space64),
                verticalArrangement = Arrangement.Bottom,
            ) {
                // Primary text, read at a glance while driving: one line, so the artist fits above the keys at Large.
                BasicText(
                    m.title,
                    style = text(TypeScale.title, Palette.inkStrong, FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (m.artist.isNotEmpty()) {
                    BasicText(
                        m.artist,
                        style = text(TypeScale.body, Palette.inkSoft),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = Dims.space2),
                    )
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(Dims.sizeTouch)) {
                CardKey(Glyphs.PREV, "Previous track") { UnitData.prev() }
                CardKey(if (m.playing) Glyphs.PAUSE else Glyphs.PLAY, if (m.playing) "Pause" else "Play") { UnitData.playPause() }
                CardKey(Glyphs.NEXT, "Next track") { UnitData.next() }
            }
        }
    }
    // The card itself isn't one big button: the song and the three keys are separate targets.
    TabbedPanel("Music", Glyphs.NOTE, primary = false, modifier = Modifier.fillMaxSize(), kind = TitleKind.SMALL_TILE, content = body)
}

/** The fade over the Music card's cover, so its text and keys read on any picture. */
private val MusicFade = Brush.verticalGradient(0f to Palette.scrimMusic0, 0.45f to Palette.scrimMusic1, 1f to Palette.scrimMusic2)

/** One of the Music card's three keys: a third of the card wide, 76 tall, its glyph 22 above the bottom edge. */
@Composable
private fun RowScope.CardKey(icon: String, label: String, onClick: () -> Unit) {
    MediaKey(icon, label, Modifier.weight(1f).fillMaxHeight(), Dims.mediaKeysGlyphCard, Palette.inkBright, onCard = true, onClick = onClick)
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
    val iphone = p.phoneType == "iphone"
    val radio = role == "radio"
    AppChooser(
        title = when {
            radio -> "Radio didn’t open"
            iphone -> "Choose the CarPlay app"
            else -> "Choose the phone app"
        },
        glyph = if (radio) Glyphs.RADIO else phoneGlyph(p),
        apps = st.apps,
        kind = ChooserKind.Role,
        intro = when {
            radio -> "The radio app isn’t on this unit any more, or was renamed. Pick the app the Radio tile opens."
            iphone -> "The CarPlay app isn’t installed or was renamed. Pick the app that runs CarPlay on this unit."
            else -> "Pick the app on this unit that connects your phone. It is asked once; change it in Settings › Apps."
        },
        onDismiss = { st.choosingRole = null },
    ) { app ->
        if (radio) p.radioPkg = app.pkg else p.carplayPkg = app.pkg
        st.choosingRole = null
        if (launchApp(ctx, p, app)) st.startOpening(role, app.label)
    }
}
