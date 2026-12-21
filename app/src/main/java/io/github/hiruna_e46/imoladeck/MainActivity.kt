package io.github.hiruna_e46.imoladeck

import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserHandle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import io.github.hiruna_e46.imoladeck.bar.BarKey
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.diag.Bench
import io.github.hiruna_e46.imoladeck.diag.Diag
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import io.github.hiruna_e46.imoladeck.diag.UnitCheck
import io.github.hiruna_e46.imoladeck.ui.AppsScreen
import io.github.hiruna_e46.imoladeck.ui.Backdrop
import io.github.hiruna_e46.imoladeck.ui.BenchScrim
import io.github.hiruna_e46.imoladeck.ui.CarEditor
import io.github.hiruna_e46.imoladeck.ui.DesignScale
import io.github.hiruna_e46.imoladeck.ui.DiscoverOverlay
import io.github.hiruna_e46.imoladeck.ui.FirstRunScreen
import io.github.hiruna_e46.imoladeck.ui.HomeScreen
import io.github.hiruna_e46.imoladeck.ui.LauncherState
import io.github.hiruna_e46.imoladeck.ui.LocalLauncher
import io.github.hiruna_e46.imoladeck.ui.LocalPrefs
import io.github.hiruna_e46.imoladeck.ui.MenuBar
import io.github.hiruna_e46.imoladeck.ui.MessageBandHost
import io.github.hiruna_e46.imoladeck.ui.NowPlayingScreen
import io.github.hiruna_e46.imoladeck.ui.PAGE_BAR
import io.github.hiruna_e46.imoladeck.ui.PAGE_HOME
import io.github.hiruna_e46.imoladeck.ui.PAGE_MUSIC
import io.github.hiruna_e46.imoladeck.ui.QuickControls
import io.github.hiruna_e46.imoladeck.ui.RoleChooser
import io.github.hiruna_e46.imoladeck.ui.Screen
import io.github.hiruna_e46.imoladeck.ui.SettingsScreen
import io.github.hiruna_e46.imoladeck.ui.Sheet
import io.github.hiruna_e46.imoladeck.ui.ThisUnitSheet
import io.github.hiruna_e46.imoladeck.ui.Typing
import io.github.hiruna_e46.imoladeck.ui.UnitCheckOverlay
import io.github.hiruna_e46.imoladeck.ui.UnitReportSheet
import io.github.hiruna_e46.imoladeck.ui.WallClock
import io.github.hiruna_e46.imoladeck.ui.swallowTaps
import io.github.hiruna_e46.imoladeck.ui.tapGuard
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
import io.github.hiruna_e46.imoladeck.ui.theme.Easings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var prefs: Prefs
    private val state = LauncherState()
    private var loadJob: Job? = null
    private var screenOffAt = -1L
    private var screenOnAt = -1L

    /** The launcher started with the screen off and a new drive was already due (see onCreate). */
    private var pendingNewDrive = false

    /** True between onStart and onStop: the launcher is what's on screen. */
    private var visible = false

    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }

    /** Keeps the app list current when apps are installed, updated or removed. */
    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = reloadApps()
        override fun onPackageRemoved(packageName: String, user: UserHandle) = reloadApps()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reloadApps()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reloadApps()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reloadApps()
    }

    /** These units sleep when the ignition goes off; a screen-on after a long screen-off counts as a new drive. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = SystemClock.elapsedRealtime()
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOffAt = now
                    screenOnAt = -1L
                    // The screen has been on since the launcher started: from here the usual rule decides.
                    pendingNewDrive = false
                    prefs.lastScreenOffAt = now
                    alive(now)
                }

                Intent.ACTION_SCREEN_ON -> {
                    screenOnAt = now
                    prefs.lastScreenOffAt = -1L
                    // Stamp both clocks now: the next heartbeat can be a minute away, and a launcher
                    // closed before it would otherwise look as if it had slept through this wake.
                    alive(now)
                    // The clock and night may be out of date after a sleep.
                    WallClock.changed()
                    NightWatch.refresh()
                    handleWake()
                }

                // Set by hand, by the network or by a new time zone: the clock, the date and sunset move with it.
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                    WallClock.changed()
                    NightWatch.refresh()
                }
            }
        }
    }

    private val heartbeat = Handler(Looper.getMainLooper())
    private val beat = object : Runnable {
        override fun run() {
            alive(SystemClock.elapsedRealtime())
            heartbeat.postDelayed(this, 60_000L)
        }
    }

    /** Notes that the launcher is running, on both clocks (see DrivePolicy.coldStart). */
    private fun alive(elapsed: Long) {
        prefs.lastAliveAt = elapsed
        prefs.lastAliveUptime = SystemClock.uptimeMillis()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Boot.init(applicationContext)
        state.screen = homeOrSetup()
        openAsked(intent)
        setContent {
            LaunchedEffect(Typing.active) { applyBars(Typing.active) }
            LaunchedEffect(state.screen) {
                HealthLog.add("SCREEN", state.screen.name.lowercase())
                state.sheet = null
                state.quick = false
                Diag.onScreen(state.screen)
            }
            // Nothing here locks or closes while the car moves: the driver decides what is safe to touch.
            // The first-run questions go once they have been answered (Done, or Skip).
            LaunchedEffect(prefs.firstRunDone, state.screen) {
                if (state.screen == Screen.SETUP && prefs.firstRunDone) state.screen = Screen.HOME
            }
            // An app was tapped: say "Opening…" if it is slow to come up, and give up after a while.
            // Imola Deck leaving the screen (onPause) ends it before either.
            LaunchedEffect(state.opening, state.openingSerial) {
                if (state.opening == null) return@LaunchedEffect
                delay(Durations.durationOpeningShow.toLong())
                state.openingShown = true
                delay((Durations.durationOpeningGiveUp - Durations.durationOpeningShow).toLong())
                state.say("${state.openingLabel} didn’t open. Try again.")
                state.opening = null
                state.openingShown = false
            }
            LaunchedEffect(state.reloadAsked) { if (state.reloadAsked > 0) reloadApps(debounce = false) }
            // NightWatch looks every 30 s; a change of setting or headlights shows at once.
            LaunchedEffect(prefs.nightMode, UnitData.headlights) { NightWatch.refresh() }
            CompositionLocalProvider(LocalPrefs provides prefs, LocalLauncher provides state) {
                BackHandler(enabled = true) {
                    when {
                        UnitCheck.open -> UnitCheck.open = false
                        state.quick -> state.quick = false
                        state.sheet != null -> state.sheet = null
                        state.choosingRole != null -> state.choosingRole = null
                        state.screen == Screen.APPS -> state.goHome(prefs.appsLayout == "list")
                        else -> state.screen = Screen.HOME
                    }
                }
                DesignScale {
                    // The menu bar on every screen, Home included, and
                    // under it everything else: screens, sheets, overlays and the message band.
                    Column(Modifier.fillMaxSize()) {
                        LauncherBar()
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            Backdrop(prefs.lighting) {
                                // Every screen stays built once it has been opened (except the car editor), so
                                // switching never has to build a screen on its first frame. Switching is one
                                // short cross-fade: the screen leaving fades out while the new one fades in and
                                // settles from 12 dp lower (Home from a touch smaller). All of it runs in the
                                // graphics layer: nothing recomposes while it plays.
                                Box(Modifier.fillMaxSize()) {
                                    ScreenLayer(Screen.HOME) { HomeScreen() }
                                    ScreenLayer(Screen.APPS) { AppsScreen() }
                                    ScreenLayer(Screen.SETTINGS) { SettingsScreen(onRequestHome = ::requestHomeRole) }
                                    ScreenLayer(Screen.CAR, keep = false) { CarEditor() }
                                    ScreenLayer(Screen.SETUP, keep = false) {
                                        FirstRunScreen(openPages = { pages ->
                                            state.setupPages.clear()
                                            state.setupPages.addAll(pages)
                                            state.setupPagesAt = SystemClock.elapsedRealtime()
                                            nextSetupPage()
                                        })
                                    }
                                    ScreenLayer(Screen.NOW, keep = false) { NowPlayingScreen() }
                                    // Settings › Unit › This unit, over the whole screen under the menu bar (Settings closes it when it is left).
                                    if (state.sheet == Sheet.THIS_UNIT && state.screen == Screen.SETTINGS) ThisUnitSheet()
                                    // Settings › System › Unit report, the same way and for the same reason.
                                    if (state.sheet == Sheet.UNIT_REPORT && state.screen == Screen.SETTINGS) UnitReportSheet()
                                    if (UnitCheck.open) UnitCheckOverlay(apps = state.apps, onDismiss = { UnitCheck.open = false })
                                    if (Discover.open) DiscoverOverlay(onDismiss = { Discover.open = false })
                                    // While the frame test runs: a tap anywhere stops it.
                                    if (Bench.running) BenchScrim()
                                    state.choosingRole?.let { RoleChooser(it) }
                                    // Quick controls over everything but the message band, whatever else is open.
                                    // Its Back handler is registered last, so Back closes it first.
                                    if (state.quick) {
                                        BackHandler { state.quick = false }
                                        QuickControls(
                                            apps = state.apps,
                                            // Just under the menu bar, where it opens over other apps too.
                                            top = Dims.space14,
                                            onClose = { state.quick = false },
                                            onSettings = {
                                                state.quick = false
                                                state.settingsUnitTab = false
                                                state.screen = Screen.SETTINGS
                                            },
                                        )
                                    }
                                    // The one message band, on the bottom edge over every screen and sheet.
                                    MessageBandHost(state.messages, Modifier.align(Alignment.BottomCenter))
                                }
                            }
                        }
                    }
                }
            }
        }
        Diag.attach(this, state)
        launcherApps.registerCallback(packageCallback, Handler(Looper.getMainLooper()))
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // The launcher's process has just started: with the unit after a reboot or a sleep (a new
        // drive), or because Android had closed it to free memory in the middle of one (not a new drive).
        val now = SystemClock.elapsedRealtime()
        val boot = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
        val newBoot = boot >= 0 && boot != prefs.lastAutostartBoot
        val uptime = SystemClock.uptimeMillis()
        val screenOn = getSystemService(PowerManager::class.java)?.isInteractive != false
        val clocks = "now=$now uptime=$uptime screenOff=${prefs.lastScreenOffAt} alive=${prefs.lastAliveAt}/${prefs.lastAliveUptime}"
        prefs.lastAutostartBoot = boot
        // Times saved before a reboot mean nothing on the new boot's clock.
        if (newBoot) prefs.lastAutostartAt = -1L
        reloadApps(debounce = false)
        if (screenOn) {
            val newDrive = DrivePolicy.coldStart(newBoot, now, uptime, prefs.lastScreenOffAt, prefs.lastAliveAt, prefs.lastAliveUptime)
            HealthLog.add(
                "LIFE",
                "Start with the screen on: " + (if (newDrive) "new drive" else "same drive") + (if (newBoot) ", first since boot" else "") +
                    " ($clocks)",
            )
            prefs.lastScreenOffAt = -1L
            if (newDrive) onNewDrive()
        } else {
            // Started while the screen is off (some units restart the Home app as they go to sleep):
            // nothing to show yet. Remember when the screen went off and let the wake decide.
            screenOffAt = prefs.lastScreenOffAt.takeIf { !newBoot && it in 0..now } ?: now
            prefs.lastScreenOffAt = screenOffAt
            // A reboot, or a sleep the launcher wasn't running for: the screen-off seen from here
            // may be short, so note now that the next wake starts a drive.
            pendingNewDrive = DrivePolicy.coldStart(newBoot, now, uptime, -1L, prefs.lastAliveAt, prefs.lastAliveUptime)
            HealthLog.add(
                "LIFE",
                "Start with the screen off: waiting for it to come on" + (if (pendingNewDrive) ", new drive due" else "") + " ($clocks)",
            )
        }
        heartbeat.post(beat)
    }

    override fun onDestroy() {
        Diag.detach()
        heartbeat.removeCallbacks(beat)
        launcherApps.unregisterCallback(packageCallback)
        unregisterReceiver(screenReceiver)
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        visible = true
        BarService.onLauncher(true)
        BarService.ensure(applicationContext, prefs)
        alive(SystemClock.elapsedRealtime())
        // Whichever comes first on waking, this or the screen-on broadcast, starts the new drive.
        handleWake()
    }

    override fun onStop() {
        // The frame test measures this screen: it stops when the launcher leaves the front.
        Bench.stop()
        visible = false
        BarService.onLauncher(false)
        alive(SystemClock.elapsedRealtime())
        super.onStop()
    }

    /**
     * The screen is back on: a new drive after a long sleep, otherwise just carry on. If another
     * app is in front, this waits until the launcher is shown, and by then it only still counts if
     * that is within a few seconds of the screen coming on (see DrivePolicy.wake).
     */
    private fun handleWake() {
        if (screenOffAt < 0 || !visible) return
        // Shown while the screen is still off (the unit brought Home up as it went to sleep): that
        // isn't the wake. Keep waiting for the screen to come on.
        if (getSystemService(PowerManager::class.java)?.isInteractive == false) return
        val newDrive = DrivePolicy.wake(screenOffAt, screenOnAt, SystemClock.elapsedRealtime(), pendingNewDrive)
        pendingNewDrive = false
        screenOffAt = -1L
        screenOnAt = -1L
        prefs.lastScreenOffAt = -1L
        if (newDrive) onNewDrive()
    }

    override fun onPause() {
        // Something else came to the front: what was being opened has opened.
        state.opening = null
        state.openingShown = false
        setupJob?.cancel()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        applyBars()
        state.resumes++
        // Back from one of Android's pages after the first run: open the next one, after a moment on Home.
        // Not if the first run was minutes ago (the driver left the pages).
        if (state.setupPages.isNotEmpty()) {
            if (SystemClock.elapsedRealtime() - state.setupPagesAt > SETUP_PAGES_MAX_MS) {
                state.setupPages.clear()
            } else {
                setupJob?.cancel()
                setupJob = lifecycleScope.launch {
                    delay(600)
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) nextSetupPage()
                }
            }
        }
        // Notification access may have just been granted: pick up the media sessions.
        UnitData.refresh()
        // If the launcher was only paused while the screen was off, there is no onStart on waking.
        handleWake()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyBars()
            // A last chance to notice the wake if the screen-on broadcast is slow.
            handleWake()
        }
    }

    /** Keys nothing on screen used (steering wheel and unit keys): Discover logs them while recording. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        Discover.onKey(event)
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) goHome()
        openAsked(intent)
    }

    /**
     * The unit's Home key and the menu bar's Home key over another app (both arrive as a Home
     * intent): back to Home, closing Quick controls and the role chooser. Unit check and Discover
     * stay open, so their log is still there when the driver comes back to Imola Deck.
     */
    private fun goHome() {
        state.screen = Screen.HOME
        state.choosingRole = null
        state.quick = false
    }

    /**
     * The menu bar's Home key here in Imola Deck: back to Home as [goHome], and Unit check,
     * Discover and Diagnostics close as well.
     */
    private fun barHome() {
        goHome()
        UnitCheck.open = false
        Discover.open = false
        Diag.open = false
    }

    /**
     * The menu bar at the top of every screen. Its own composable, so Quick controls' underline
     * (while its sheet is open), the page's name and the recording dot recompose the bar alone,
     * not the whole launcher.
     */
    @Composable
    private fun LauncherBar() {
        val focus = LocalFocusManager.current
        MenuBar(quickOpen = state.quick, title = barTitle(), recording = Discover.recording) { key ->
            // The display test stops at any touch, the bar's keys too.
            if (Bench.running) Bench.stop()
            when (key) {
                BarKey.QUICK -> state.quick = !state.quick

                // The same as Android's Back: while a field is being typed in, the keyboard goes
                // first; then whatever is open closes, else back towards Home.
                BarKey.BACK -> if (Typing.active) focus.clearFocus() else onBackPressedDispatcher.onBackPressed()

                BarKey.HOME -> barHome()
            }
        }
    }

    /** The name the menu bar shows in the date's place: what fills the screen under it; none on Home and in the first run. */
    private fun barTitle(): String? = when {
        // Discover is drawn over Unit check when opened from it.
        Discover.open -> "Discover"

        UnitCheck.open -> "Unit check"

        state.screen == Screen.SETTINGS && Diag.open -> "Diagnostics"

        state.screen == Screen.SETTINGS && state.sheet == Sheet.THIS_UNIT -> "This unit"

        state.screen == Screen.SETTINGS && state.sheet == Sheet.UNIT_REPORT -> "Unit report"

        else -> screenTitle(state.screen)
    }

    private fun screenTitle(screen: Screen): String? = when (screen) {
        Screen.APPS -> "All apps"
        Screen.SETTINGS -> "Settings"
        Screen.CAR -> "My car"
        Screen.NOW -> "Now playing"
        Screen.HOME, Screen.SETUP -> null
    }

    /** The bar's Quick controls can ask for Settings. */
    private fun openAsked(intent: Intent?) {
        if (intent?.getStringExtra(EXTRA_OPEN) != OPEN_SETTINGS) return
        intent.removeExtra(EXTRA_OPEN)
        state.quick = false
        state.choosingRole = null
        state.settingsUnitTab = false
        state.screen = Screen.SETTINGS
    }

    companion object {
        const val EXTRA_OPEN = "io.github.hiruna_e46.imoladeck.open"
        const val OPEN_SETTINGS = "settings"
    }

    private fun reloadApps(debounce: Boolean = true) {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            // Installs and updates arrive as bursts of callbacks: wait for the burst to end.
            if (debounce) delay(400)
            state.apps = withContext(Dispatchers.IO) { AppRepo.load(applicationContext) }
        }
    }

    /**
     * Screens opened so far; their layers stay composed (hidden) after they are left. A plain set on
     * purpose: it is only added to during composition of the screen being opened, which recomposes
     * anyway, and nothing has to recompose when it changes.
     */
    private val opened = hashSetOf(Screen.HOME)

    @Composable
    private fun ScreenLayer(screen: Screen, keep: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
        val on = state.screen == screen
        if (on && screen !in opened) opened.add(screen)
        val t by animateFloatAsState(
            targetValue = if (on) 1f else 0f,
            animationSpec = tween(
                if (on) Durations.durationMedium else Durations.durationShort,
                easing = if (on) Easings.easingEnter else Easings.easingExit,
            ),
            label = "screen",
        )
        // All apps stays in place through the List's exit, after Home has become the screen: the
        // dial is still landing on Home's ring.
        val hidden by remember { derivedStateOf { state.screen != screen && t == 0f && !(screen == Screen.APPS && state.closingList) } }
        if (screen !in opened || (!keep && hidden)) return
        val home = screen == Screen.HOME
        Column(
            Modifier
                .fillMaxSize()
                // Fully hidden: moved off screen, so it neither draws nor takes taps.
                .layout { m, c ->
                    val pl = m.measure(c)
                    layout(pl.width, pl.height) { if (hidden) pl.place(-pl.width * 4, 0) else pl.place(0, 0) }
                }
                .graphicsLayer {
                    // All apps (List) opened from Home moves its own parts in and out (see AppsList),
                    // to the end of its exit, also once Home has become the screen.
                    val own = screen == Screen.APPS && (state.listMorph || state.closingList)
                    alpha = if (own) 1f else t
                    if (!own) {
                        if (home) {
                            val k = 0.985f + 0.015f * t
                            scaleX = k
                            scaleY = k
                        } else {
                            translationY = (1f - t) * Dims.space12.toPx()
                        }
                    }
                }
                // A screen that has just been switched to ignores touches for a moment (see tapGuard).
                .then(if (on) Modifier.tapGuard() else Modifier)
                .then(if (!home && on) Modifier.swallowTaps() else Modifier)
                .padding(start = Dims.sizeMargin, end = Dims.sizeMargin, bottom = Dims.sizeMargin),
            content = content,
        )
    }

    /**
     * Imola Deck is always full screen: its own menu bar takes the place of Android's status and
     * navigation bars. While a text field is being typed in, the navigation bar comes back, so the
     * unit's keyboard sits above it instead of running off the bottom of the screen. The layout
     * doesn't move: the bar is drawn over it.
     */
    private fun applyBars(typing: Boolean = Typing.active) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
        if (typing) {
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    /** The wait before the next of the first run's pages opens; cancelled if Imola Deck leaves again. */
    private var setupJob: Job? = null

    /** Opens the next of Android's pages the first run asked for (see FirstRunScreen). */
    private fun nextSetupPage() {
        val page = state.setupPages.removeFirstOrNull() ?: return
        when (page) {
            PAGE_HOME -> requestHomeRole()
            PAGE_MUSIC -> if (!Discover.openNotificationAccess(this)) nextSetupPage()
            PAGE_BAR -> BarService.openAccessibility(this)
        }
    }

    /** Asks Android to make this the Home app (Android 10+), falling back to the system Home-app screen. */
    private fun requestHomeRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 1)
                    return
                } catch (_: Exception) {
                }
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    /**
     * Runs once per drive (see DrivePolicy for what counts as one). The drive starts on Home; CarPlay
     * then opens if "Open CarPlay at start-up" is on, which it isn't unless the driver chose it.
     * CarPlay can only be opened while the launcher is on screen, as Android allows for the Home app.
     */
    private fun onNewDrive() {
        val now = SystemClock.elapsedRealtime()
        if (prefs.lastAutostartAt in 0..now && now - prefs.lastAutostartAt < DrivePolicy.WAKE_GAP_MS) return
        prefs.lastAutostartAt = now
        HealthLog.add("LIFE", "New drive" + if (prefs.autostartCarplay) ", CarPlay to open" else "")
        UnitData.onNewDrive()
        state.sheet = null
        state.quick = false
        state.choosingRole = null
        state.setupPages.clear()
        // CarPlay is about to open over the launcher: the questions can wait for another start.
        state.setupDue = !prefs.autostartCarplay
        state.screen = homeOrSetup()
        if (prefs.autostartCarplay) {
            lifecycleScope.launch {
                // Gives the unit a moment to settle; openCarplay does nothing if the launcher has left the screen by then.
                delay(2500L)
                openCarplay()
            }
        }
    }

    /** Home, or the first-run questions if they are still to be offered. */
    private fun homeOrSetup(): Screen {
        if (!state.setupDue || prefs.firstRunDone) return Screen.HOME
        state.setupDue = false
        return Screen.SETUP
    }

    private suspend fun openCarplay() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val apps = state.apps.ifEmpty { withContext(Dispatchers.IO) { AppRepo.load(applicationContext) } }
        // The guess only knows CarPlay apps by name; for Android the app has to have been chosen.
        val pkg = prefs.carplayPkg.ifBlank { if (prefs.phoneType == "android") "" else AppRepo.guess(apps, "carplay")?.pkg ?: "" }
        // Not launchApp: opening by itself is not the driver's choice, so it does not count toward
        // "your 5 most used" in All apps (it would put the phone app first for everyone who has it on).
        AppRepo.launch(this@MainActivity, pkg)
    }
}

/** A first-run page queue older than this is dropped rather than opened unasked. */
private const val SETUP_PAGES_MAX_MS = 3 * 60_000L
