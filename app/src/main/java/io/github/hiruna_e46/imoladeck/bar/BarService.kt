package io.github.hiruna_e46.imoladeck.bar

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Boot
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * The bar in other apps: Imola Deck's own flat bar, drawn over the unit's status bar while another
 * app is in front, with the clock, Wi-Fi and Bluetooth marks, and keys for Quick controls, Back
 * and Home. Off unless the driver switches it on in Settings › System.
 *
 * It is an Android accessibility service because that is the only kind of window Android 9 lets an
 * ordinary app keep above other apps and their status bar, and the only way to press Back and Home
 * for them. What it takes from Android is deliberately small:
 *
 * - It asks for one kind of event only ("a window came to the front") and for no window content
 *   (see res/xml/bar_service.xml), so it cannot read what is on the screen.
 * - From each event it reads two names, the app's package and the window's class, to decide
 *   whether to show or hide. Nothing else in the event is looked at.
 *
 * Android never hides an accessibility window by itself, so the bar takes itself off the screen
 * for the launcher (which has its own strip), the reverse camera apps it knows by name, the phone
 * app (CarPlay and Android Auto draw their own bars) and any app the driver adds in the Unit
 * check. When it is hidden its window is removed, so it can never swallow a touch meant for the
 * app below.
 *
 * It fails towards hidden: until it has been told which app is in front it stays away, and while
 * the unit says the car is reversing nothing brings it back. Which app draws the reverse camera on
 * a given unit is not known in advance, so every window the bar is told about is kept for the
 * Unit check, where the driver can hide the bar for it.
 */
class BarService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private var view: BarView? = null
    private var shown = false

    /** The app in front as far as the bar knows: a package name, or null before the first event. */
    private var front: String? = null

    /** "pkg/class" to whether it is an activity, so each window is asked about only once. */
    private val isActivity = HashMap<String, Boolean>()

    /** True between the unit's "reversing started" and "reversing ended" broadcasts, where it sends them. */
    private var reversing = false
    private var reverseRegistered = false

    private val reverse = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                REVERSE_STARTED -> {
                    reversing = true
                    if (!reverseSeen) HealthLog.add("BAR", "The unit sends a reverse signal: the bar hides on it")
                    reverseSeen = true
                    update("reversing")
                }

                REVERSE_FINISH -> {
                    reversing = false
                    update("reversing ended")
                }
            }
        }
    }

    /** Redraws the bar when something it shows has changed. Runs only while the bar is on screen. */
    private val watch = object : Runnable {
        private var last: Any? = null
        override fun run() {
            val v = view ?: return
            // Night is kept current for the whole process by NightWatch; looking again here means
            // the bar never waits for its 30 s tick to change its inks (sunset, headlights).
            NightWatch.refresh()
            val now = v.snapshot()
            if (now != last) {
                last = now
                v.invalidate()
            }
            main.postDelayed(this, 2_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = Boot.init(applicationContext)
        // The bar follows night while the launcher is hidden behind another app, or not running at all.
        NightWatch.start(applicationContext, prefs)
        instance = this
        running = true
        connectedAt = SystemClock.elapsedRealtime()
        // Switched on, here or straight on Android's page: the driver wants it, so it may put
        // itself back after the unit has closed the app (where that has been allowed).
        prefs.barWanted = true
        // Nothing is known yet about what is in front (it could be the reverse camera), so the
        // bar stays away until Android reports the next app that comes up.
        front = if (launcherVisible) packageName else null
        reversing = false
        HealthLog.add("BAR", "Switched on by Android" + if (launcherVisible) "" else ", waiting for the next app to come to the front")
        try {
            // Reported for this firmware family and not confirmed on this unit: where the unit
            // sends them, they are a second reason to hide. They can only ever hide the bar.
            val filter = IntentFilter().apply {
                addAction(REVERSE_STARTED)
                addAction(REVERSE_FINISH)
            }
            ContextCompat.registerReceiver(this, reverse, filter, ContextCompat.RECEIVER_EXPORTED)
            reverseRegistered = true
        } catch (e: Exception) {
            HealthLog.error("Bar: reverse signal", e)
        }
        if (AppRepo.last.isEmpty()) {
            // The launcher itself hasn't run in this process: the list is needed to know the phone app.
            val app = applicationContext
            Thread {
                try {
                    AppRepo.load(app)
                } catch (_: Exception) {
                }
                // The phone app may be known only now: look again at what is in front.
                main.post { if (instance === this) update("app list read") }
            }.start()
        }
        update("connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        // The only two things read from an event. Its text is never touched.
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString().orEmpty()
        try {
            onWindow(pkg, cls)
        } catch (e: Exception) {
            HealthLog.error("Bar: window event", e)
        }
    }

    private fun onWindow(pkg: String, cls: String) {
        // Imola Deck's own windows say nothing about which app is in front: the launcher reports
        // itself (onLauncher), and the bar's own window and its Quick controls sit over another
        // app. Android does send an event for the bar's own window each time it is put up.
        if (pkg == packageName) return
        val hides = hidesFor(pkg)
        val screen = activity(pkg, cls)
        // Every window is kept for the Unit check, so a camera that is drawn as a pop-up window
        // by an app nobody has listed can still be found there and hidden for.
        note(pkg, cls, hides, screen)
        Discover.onWindow(pkg, cls, screen, hides)
        // A window of an app the bar hides for always counts, whatever kind of window it is: a
        // camera picture is not always an ordinary screen. For every other app only a real screen
        // (an activity) changes what is in front; a pop-up, a menu or a volume panel does not.
        if (!hides && !screen) return
        front = pkg
        update(pkg)
    }

    private fun activity(pkg: String, cls: String): Boolean {
        if (cls.isEmpty()) return false
        val key = "$pkg/$cls"
        isActivity[key]?.let { return it }
        // Only the two certain answers are remembered; a passing error is asked about again next time.
        val known = try {
            packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            return false
        }
        if (isActivity.size > 400) isActivity.clear()
        isActivity[key] = known
        return known
    }

    private fun hidesFor(pkg: String): Boolean =
        pkg == packageName || pkg in ALWAYS_HIDE || pkg == prefs.carplayPkg || pkg == phoneGuess() || pkg in hideList(prefs)

    /** The phone app the Phone tile opens when none has been chosen (the same guess the launcher makes). */
    private fun phoneGuess(): String? {
        if (prefs.carplayPkg.isNotBlank() || prefs.phoneType == "android") return null
        return AppRepo.guess(AppRepo.last, "carplay")?.pkg
    }

    private fun update(why: String) {
        // Unknown means hidden: the bar shows only over an app it has been told is in front.
        val f = front
        val want = !launcherVisible && !reversing && f != null && !hidesFor(f)
        // Its Quick controls never stay open over something the bar hides for.
        if (!want) QuickActivity.close()
        if (want == shown) {
            view?.invalidate()
            return
        }
        if (want) show() else hide()
        if (shown != want) return
        HealthLog.add("BAR", if (want) "Shown" else "Hidden ($why)")
    }

    private fun show() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val v = view ?: BarView(this, prefs, ::onKey).also { view = it }
        if (v.isAttachedToWindow) {
            // Already up (a removal that failed earlier): nothing to add.
            shown = true
            main.removeCallbacks(watch)
            main.post(watch)
            return
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            barHeightPx(this),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Never takes the keyboard's focus, and sits over the status bar's own strip.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "Imola Deck bar"
        }
        try {
            wm.addView(v, lp)
            shown = true
            main.removeCallbacks(watch)
            main.post(watch)
        } catch (e: Exception) {
            HealthLog.error("Bar: show", e)
        }
    }

    private fun hide() {
        main.removeCallbacks(watch)
        val v = view
        if (v != null && (shown || v.isAttachedToWindow)) {
            try {
                (getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.removeViewImmediate(v)
            } catch (e: Exception) {
                HealthLog.error("Bar: hide", e)
            }
        }
        shown = false
    }

    private fun onKey(key: BarKey) {
        when (key) {
            BarKey.QUICK -> {
                if (QuickActivity.showing) {
                    QuickActivity.close()
                } else {
                    try {
                        startActivity(Intent(this, QuickActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) {
                        HealthLog.error("Bar: Quick controls", e)
                    }
                }
            }

            // With Quick controls open, Back closes it, like the unit's own Back would.
            BarKey.BACK -> if (QuickActivity.showing) QuickActivity.close() else performGlobalAction(GLOBAL_ACTION_BACK)

            BarKey.HOME -> {
                QuickActivity.close()
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
        view?.invalidate()
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        // Switched off here or on Android's Accessibility page (Android has already taken it off
        // its list by now): that is the driver's choice, so it is not switched back on at the next
        // start. When the unit kills the app instead, this is never called and the wish stays.
        val offList = !enabledInSettings(this)
        if (::prefs.isInitialized && offList) prefs.barWanted = false
        gone(if (offList) "Switched off: it will not switch itself back on" else "Unbound by Android, still on its list")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        gone("Stopped")
        super.onDestroy()
    }

    private fun gone(why: String) {
        if (instance !== this) return
        hide()
        QuickActivity.close()
        if (reverseRegistered) {
            reverseRegistered = false
            try {
                unregisterReceiver(reverse)
            } catch (_: Exception) {
            }
        }
        view = null
        instance = null
        running = false
        HealthLog.add("BAR", why)
    }

    private fun note(pkg: String, cls: String, hides: Boolean, screen: Boolean) {
        synchronized(recent) {
            val first = recent.firstOrNull()
            if (first != null && first.pkg == pkg && first.screen == screen) return
            recent.removeAll { it.pkg == pkg && it.screen == screen }
            recent.add(0, Seen(pkg, cls, hides, screen, System.currentTimeMillis()))
            while (recent.size > 40) recent.removeAt(recent.size - 1)
        }
    }

    /**
     * A window the bar has been told about, for the Unit check. [screen] is true for an ordinary
     * screen (an activity) and false for any other window: a pop-up, a panel, a picture drawn over
     * other apps.
     */
    class Seen(val pkg: String, val cls: String, val hidden: Boolean, val screen: Boolean, val at: Long)

    companion object {
        /** True while Android has the service switched on and connected. Read by Settings. */
        var running by mutableStateOf(false)
            private set

        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: BarService? = null

        @Volatile private var launcherVisible = false

        @Volatile private var connectedAt = 0L

        @Volatile private var reverseSeen = false
        private var warned = false
        private val recent = ArrayList<Seen>()

        /**
         * Sent by the stock car service of this firmware family when reverse is selected and
         * released, according to the LibreHU project's notes on its own unit. Not confirmed here.
         */
        private const val REVERSE_STARTED = "android.backcar.action.STARTED"
        private const val REVERSE_FINISH = "android.backcar.action.FINISH"

        /**
         * Apps the bar always hides for. The first two are the reverse and 360° camera apps that
         * community notes list for this firmware family (not yet confirmed on this unit); the
         * others are CarPlay and Android Auto apps, which draw their own bars.
         * com.google.android.projection.sink is the unit's own Android Auto receiver: a Discover
         * log of an AC8257 unit showed its AndroidAutoActivity in front.
         */
        val ALWAYS_HIDE = setOf(
            "com.jancar.hd2cam",
            "com.baony.avm360",
            "com.autochips.carplayapp",
            "com.zjinnova.zlink",
            "com.google.android.projection.sink",
        )

        fun hideList(prefs: Prefs): Set<String> = prefs.barHide.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

        /** Adds or removes an app on the driver's own hide list. */
        fun setHidden(prefs: Prefs, pkg: String, hidden: Boolean) {
            val list = hideList(prefs).toMutableSet()
            if (hidden) list.add(pkg) else list.remove(pkg)
            prefs.barHide = list.sorted().joinToString(",")
            instance?.let { s -> s.main.post { s.update("hide list changed") } }
        }

        fun recentApps(): List<Seen> = synchronized(recent) { recent.toList() }

        /** True for the apps the bar hides for by itself: the camera apps it knows and the phone app. */
        fun alwaysHides(prefs: Prefs, pkg: String): Boolean = pkg in ALWAYS_HIDE || pkg == prefs.carplayPkg || pkg == instance?.phoneGuess()

        /** The launcher tells the bar when it is on screen, so the bar is gone before the first frame. */
        fun onLauncher(visible: Boolean) {
            launcherVisible = visible
            val s = instance ?: return
            if (visible) {
                s.front = s.packageName
                // Home is on screen again: a "reversing ended" that never came must not hold the bar back.
                s.reversing = false
            }
            s.main.post { s.update(if (visible) "launcher" else "launcher left") }
        }

        /** Redraws the bar now (its Quick controls opened or closed, say). */
        fun refresh() {
            instance?.let { s -> s.main.post { s.view?.invalidate() } }
        }

        /**
         * The bar's height in pixels: the unit's own status bar height, so that over an ordinary
         * app it covers that strip exactly and nothing of the app below. If the unit reports no
         * sensible height, 48 px on a 1024 x 600 screen (scaled to others) is used. Over an app that
         * hides the status bar (full-screen video, say) the bar covers the top of the app itself.
         */
        // The unit's own status bar height is the point, and no public API gives it.
        @SuppressLint("DiscouragedApi", "InternalInsetResource")
        fun barHeightPx(context: Context): Int {
            val res = context.resources
            val m = res.displayMetrics
            val scale = minOf(m.widthPixels / 1024f, m.heightPixels / 600f).coerceAtLeast(0.1f)
            val id = res.getIdentifier("status_bar_height", "dimen", "android")
            val stock = if (id != 0) res.getDimensionPixelSize(id) else 0
            return if (stock >= 32 * scale && stock <= 80 * scale) stock else (48 * scale).toInt()
        }

        private fun component(context: Context) = ComponentName(context, BarService::class.java)

        /** True if Android's settings list the bar as switched on (it may still be starting). */
        fun enabledInSettings(context: Context): Boolean = try {
            val flat = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val me = component(context)
            flat.split(':').any { ComponentName.unflattenFromString(it) == me }
        } catch (_: Exception) {
            false
        }

        /** True once the one-time step from a computer has been done (see the Unit check). */
        fun canSwitchItself(context: Context): Boolean =
            context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

        /**
         * Switches the bar on without the trip to Android's Accessibility page. Only possible after
         * the one-time step from a computer; returns false otherwise, and changes nothing.
         */
        fun enableSelf(context: Context): Boolean {
            if (!canSwitchItself(context)) return false
            return try {
                val cr = context.contentResolver
                val me = component(context).flattenToString()
                val flat = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
                if (!enabledInSettings(context)) {
                    // Other services on the list (the unit has its own) are kept as they are.
                    Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, if (flat.isEmpty()) me else "$flat:$me")
                }
                HealthLog.add("BAR", "Imola Deck switched the bar on itself")
                true
            } catch (e: Exception) {
                HealthLog.error("Bar: switch on", e)
                false
            }
        }

        /**
         * Puts the bar back if the driver wants it and the unit switched it off. Called when the
         * app starts, a few seconds later (Android can take the bar off its list a moment after
         * the unit has closed the app) and each time Home comes to the front.
         */
        fun ensure(context: Context, prefs: Prefs) {
            if (!prefs.barWanted || enabledInSettings(context)) return
            if (!enableSelf(context) && !warned) {
                warned = true
                HealthLog.add("BAR", "Wanted, but Android has it switched off and Imola Deck may not switch it on")
            }
        }

        /** The driver switched the bar off in Settings. */
        fun switchOff() {
            val s = instance
            if (s != null) {
                try {
                    s.disableSelf()
                } catch (e: Exception) {
                    HealthLog.error("Bar: switch off", e)
                }
            }
        }

        fun openAccessibility(context: Context) {
            for (action in listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS, Settings.ACTION_SETTINGS)) {
                try {
                    context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    return
                } catch (_: Exception) {
                }
            }
            HealthLog.add("BAR", "This unit has no Accessibility page to open")
        }

        /** For the Unit check. */
        fun facts(context: Context, prefs: Prefs): List<Pair<String, String>> = buildList {
            add("Wanted in Settings" to yn(prefs.barWanted))
            add("Switched on in Android" to yn(enabledInSettings(context)))
            add("Running now" to if (running) "yes, for ${(SystemClock.elapsedRealtime() - connectedAt) / 1000} s" else "no")
            add("Can switch itself back on" to if (canSwitchItself(context)) "yes" else "no (needs the one-time step from a computer)")
            add("On screen now" to yn(instance?.shown == true))
            add("App in front, as the menu bar sees it" to (instance?.front ?: "not known yet"))
            val reverse = if (reverseSeen) "seen: the menu bar hides on it" else "not seen since Imola Deck started"
            add("Reverse signal from the unit" to reverse)
            add("Other accessibility services switched on" to otherServices(context))
            add("Bar height" to "${barHeightPx(context)} px")
            add("Always hides for" to ALWAYS_HIDE.joinToString(", "))
            add(
                "Phone app (hides for it)" to
                    prefs.carplayPkg.ifBlank { instance?.phoneGuess()?.let { "$it (not chosen: the launcher's guess)" } ?: "not chosen" },
            )
            add("Your hide list" to hideList(prefs).joinToString(", ").ifEmpty { "empty" })
        }

        /** Component names only, of the other services on Android's list. */
        private fun otherServices(context: Context): String = try {
            val me = component(context)
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
                .split(':').mapNotNull { ComponentName.unflattenFromString(it) }.filter { it != me }
                .joinToString(", ") { it.flattenToShortString() }.ifEmpty { "none" }
        } catch (_: Exception) {
            "not readable"
        }

        private fun yn(b: Boolean) = if (b) "yes" else "no"
    }
}

enum class BarKey { QUICK, BACK, HOME }

/**
 * Keeps [Night] current for the whole process. The launcher, the menu bar and its Quick controls
 * all read Night.on, and the bar has to turn to its night inks at sunset even while the launcher is
 * hidden behind another app or was never opened (audit Q16). Whichever of them starts first starts
 * it; from then on it looks again every 30 s on the main thread, for as long as the process lives.
 */
// TODO(WP4): move this into Night.kt and start it from Boot.init, so nothing in bar/ owns it.
object NightWatch {
    private const val TICK_MS = 30_000L
    private val main = Handler(Looper.getMainLooper())
    private var prefs: Prefs? = null

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            main.postDelayed(this, TICK_MS)
        }
    }

    /** Starts the 30 s look once per process (later calls do nothing). Call on the main thread. */
    fun start(context: Context, prefs: Prefs) {
        if (this.prefs != null) return
        this.prefs = prefs
        val app = context.applicationContext
        main.post(tick)
        // The sunset table is read off the main thread once; until it is in, Night uses its fallback.
        MainScope().launch {
            Night.load(app)
            refresh()
        }
    }

    /**
     * Works night out again now: the night setting or the headlights changed, the clock or the time
     * zone changed, or the screen came on. Cheap (sun maths only); call on the main thread.
     */
    fun refresh() {
        val p = prefs ?: return
        Night.update(p.nightMode, UnitData.headlights)
    }
}
