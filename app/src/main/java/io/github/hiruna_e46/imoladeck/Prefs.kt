package io.github.hiruna_e46.imoladeck

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import io.github.hiruna_e46.imoladeck.ui.theme.ACCENTS
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Launcher settings, saved on the unit and observable by the UI. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("imola_deck", Context.MODE_PRIVATE)

    /**
     * The launch history ([appLaunches]) has a file of its own. It changes on every launch and is
     * the largest thing saved, so in the settings file it made every setting change and every launch
     * write the lot out again, and Android 9 waits for those writes as the launcher goes behind the
     * app just opened.
     */
    private val usage: SharedPreferences = context.getSharedPreferences(USAGE_FILE, Context.MODE_PRIVATE)

    // Before any setting is read, once per store version: settings that were taken out are removed,
    // and those that moved to the usage file are copied there first.
    init {
        val version = sp.getInt(PrefsCleanup.VERSION_KEY, 0)
        val keys = sp.all.keys
        val gone = PrefsCleanup.keysToRemove(version, keys)
        if (gone != null) {
            val moved = PrefsCleanup.keysToMove(version, keys)
            if (moved.isNotEmpty()) {
                val copy = usage.edit()
                moved.forEach { k -> if (!usage.contains(k)) (sp.all[k] as? String)?.let { copy.putString(k, it) } }
                // Written now, not later, so the history is never in neither file.
                copy.commit()
            }
            sp.edit().apply { (gone + moved).forEach { remove(it) } }.putInt(PrefsCleanup.VERSION_KEY, PrefsCleanup.VERSION).apply()
        }
    }

    /** Re-reads each setting after [resetAll]. Declared before the settings, which add to it. */
    private val resetters = mutableListOf<() -> Unit>()

    var accentArgb by intPref("accent", DEFAULT_ACCENT_ARGB)
    var lighting by boolPref("lighting", true)

    /** Open CarPlay at the start of each drive. Off unless the driver asks for it: the unit starts on Home. */
    var autostartCarplay by boolPref("autostart", false)

    /** 24-hour clock unless changed in Settings › Home screen › Clock. The menu bar shows it, in Imola Deck and over other apps. */
    var clock24 by boolPref("clock24h", true)

    /**
     * Right-hand drive: what is pressed sits on the right, nearest the driver (the menu bar's keys,
     * Home's Radio and All apps column, the All apps dial, the list of Settings sections). Left is
     * the mirror image.
     */
    var driverRight by boolPref("driver_right", true)

    /** "auto" (shown as Sunset: follows sunset and sunrise), "lights" (follows the headlights), "on" or "off". */
    var nightMode by stringPref("night_mode", "auto")

    /** Text size: "small", "medium" (default) or "large". Small also shrinks the title bars. */
    var cardTitle by stringPref("card_title", "medium")

    /** Turn the Radio tile into Music while music plays. */
    var musicCard by boolPref("music_card", true)

    /** Set once the first-run questions have been answered or skipped. */
    var firstRunDone by boolPref("first_run_done", false)

    /** The phone that gets plugged in: "iphone", "android" or "both" (also: not sure). It names the phone tile. */
    var phoneType by stringPref("phone_type", "both")

    /** Set once the driver side has been filled in from the unit's own right-hand-drive setting. */
    var driverSeeded by boolPref("driver_seeded", false)

    /**
     * Signals this unit has shown at least once since Imola Deck was installed: a speed reading, the
     * setting that says whether the phone is connected, the screen dimming for the headlights. Seen
     * with our own eyes, never taken from the make of the unit. See [Signals].
     */
    var seenSpeed by boolPref("seen_speed", false)
    var seenPhone by boolPref("seen_phone", false)
    var seenLights by boolPref("seen_lights", false)

    /** How many drives Imola Deck has seen begin on this install, counted up to 100. */
    var signalStarts by intPref("signal_starts", 0)

    /** The unit's normal (headlights off) screen brightness; it dims below this when the lights come on. */
    var dayBrightness by intPref("day_brightness", 255)
    var carplayPkg by stringPref("carplay_pkg", "")
    var radioPkg by stringPref("radio_pkg", "")
    var vehiclePkg by stringPref("vehicle_pkg", "")

    /**
     * Apps opened from Imola Deck, for "your 5 most used" in All apps: one line per launch, newest
     * last (see AppUsage), kept in the usage file, not with the settings. The driver's own usage, so
     * it is not logged (unlike the other settings, its setter writes no HealthLog line) and not
     * observed by the screens: All apps reads it once each time it is opened, so nothing reorders
     * while it is on screen.
     */
    var appLaunches: String
        get() = usage.getString(KEY_APP_LAUNCHES, "") ?: ""
        set(value) {
            // HealthLog.loggable also skips "app_launch…" keys, should this ever become an observed pref.
            usage.edit().putString(KEY_APP_LAUNCHES, value).apply()
        }

    // My car tile: two lines of the owner's own text and their own photo (see CarPhoto).
    var carLine1 by stringPref("car_line1", "")
    var carLine2 by stringPref("car_line2", "")

    /** Bumped whenever the photo file changes, so the tile reloads it. 0 = no photo yet. */
    var carPhotoRev by intPref("car_photo_rev", 0)

    /** True for a cut-out (transparent background) photo; false shows it in a frame. */
    var carCutout by boolPref("car_cutout", true)

    /** Photo position: zoom in thousandths (1000 = fit), offsets in thousandths of the frame. */
    var carZoom by intPref("car_zoom", 1000)
    var carDx by intPref("car_dx", 0)
    var carDy by intPref("car_dy", 0)

    /** 400 Regular, 500 Medium or 600 SemiBold. */
    var titleWeight by intPref("title_weight", 500)

    /**
     * The driver wants the menu bar in other apps (Settings › System). On by default: Imola
     * Deck switches it on itself where the unit allows that, and otherwise Settings and
     * the first run lead to Android's Accessibility page, which holds the real switch. False once the
     * driver switches it off, here or on Android's page. It also lets the bar be put back if the unit
     * switches it off (see bar/BarService).
     */
    var barWanted by boolPref("bar_wanted", true)

    /** Apps the bar hides for, added by the driver in the Unit check: package names separated by commas. */
    var barHide by stringPref("bar_hide", "")

    /** All apps layout: "list" (default), "cards" or "grid". */
    var appsLayout by stringPref("apps_layout", "list")
    var lastAutostartBoot by longPref("last_autostart_bootcount", -2L)
    var lastAutostartAt by longPref("last_autostart_elapsed", -1L)
    var lastAliveAt by longPref("last_alive_elapsed", -1L)
    var lastAliveUptime by longPref("last_alive_uptime", -1L)

    /** When the screen last went off (elapsed time), until the launcher sees it come back on. */
    var lastScreenOffAt by longPref("last_screen_off_elapsed", -1L)

    /**
     * The accent in use: the saved one while it is still offered, else Dash red (the first). Amber
     * and Silver were taken out on 20 Dec 2026, so a unit that had one of them gets Dash red.
     */
    val accent: Color get() = ACCENTS.firstOrNull { it.second.toArgb() == accentArgb }?.second ?: ACCENTS.first().second
    val smallTitles: Boolean get() = cardTitle == "small"
    val largeText: Boolean get() = cardTitle == "large"

    /**
     * Every setting back to its default, except the My car photo and text and the first-run answers.
     * The apps opened so far (the most used apps in All apps, like the photo, are the driver's own)
     * are in the usage file, which this leaves alone.
     */
    fun resetAll() {
        val keep = setOf(
            "car_line1", "car_line2", "car_photo_rev", "car_cutout", "car_zoom", "car_dx", "car_dy",
            "last_autostart_bootcount", "last_autostart_elapsed", "last_alive_elapsed", "last_alive_uptime",
            "last_screen_off_elapsed", "driver_seeded", "day_brightness", "driver_right", "phone_type", "first_run_done",
            "bar_wanted", "bar_hide", "seen_speed", "seen_phone", "seen_lights", "signal_starts",
            PrefsCleanup.VERSION_KEY,
        )
        sp.edit().apply { sp.all.keys.filter { it !in keep }.forEach { remove(it) } }.apply()
        resetters.forEach { it() }
    }

    companion object {
        /** The launch history's key. Starts with "app_launch", the prefix the health log is to leave out. */
        const val KEY_APP_LAUNCHES = "app_launches"

        /** The file the launch history is kept in, apart from the settings ("imola_deck"). */
        const val USAGE_FILE = "imola_deck_usage"

        @Volatile private var shared: Prefs? = null

        /** The one set of settings for the whole app: the launcher, the bar and its Quick controls all read it. */
        fun get(context: Context): Prefs = shared ?: synchronized(this) { shared ?: Prefs(context.applicationContext).also { shared = it } }
    }

    private fun boolPref(key: String, def: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        val state = mutableStateOf(sp.getBoolean(key, def)).also { st -> resetters.add { st.value = sp.getBoolean(key, def) } }
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            if (state.value != value) HealthLog.pref(key, value)
            state.value = value
            sp.edit().putBoolean(key, value).apply()
        }
    }

    private fun intPref(key: String, def: Int) = object : ReadWriteProperty<Any?, Int> {
        val state = mutableIntStateOf(sp.getInt(key, def)).also { st -> resetters.add { st.intValue = sp.getInt(key, def) } }
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state.intValue
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            if (state.intValue != value) HealthLog.pref(key, value)
            state.intValue = value
            sp.edit().putInt(key, value).apply()
        }
    }

    private fun longPref(key: String, def: Long) = object : ReadWriteProperty<Any?, Long> {
        val state = mutableLongStateOf(sp.getLong(key, def)).also { st -> resetters.add { st.longValue = sp.getLong(key, def) } }
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state.longValue
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Long) {
            if (state.longValue != value) HealthLog.pref(key, value)
            state.longValue = value
            sp.edit().putLong(key, value).apply()
        }
    }

    private fun stringPref(key: String, def: String) = object : ReadWriteProperty<Any?, String> {
        val state = mutableStateOf(sp.getString(key, def) ?: def).also { st -> resetters.add { st.value = sp.getString(key, def) ?: def } }
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
            if (state.value != value) HealthLog.pref(key, value)
            state.value = value
            sp.edit().putString(key, value).apply()
        }
    }
}

/** Dash red, the default accent, as the Int the setting stores: = Palette.accentDash.toArgb() (PrefsTest checks). */
internal val DEFAULT_ACCENT_ARGB: Int = 0xFFE8261C.toInt()

/**
 * Settings that were taken out stay in the store until removed. Each start, a store older than
 * [VERSION] loses the keys taken out since its version, once; the version is then saved. Plain
 * Kotlin, so it is tested on the JVM (PrefsTest).
 */
internal object PrefsCleanup {
    const val VERSION_KEY = "prefs_version"
    const val VERSION = 4

    /**
     * The keys each version took out. 2 (Dec 2026): the hidden title sheen switch (`gloss`) and the
     * All apps edits, which "your 5 most used" replaced (the Navigation app, pins, hidden apps and
     * the driver's own names). Old edits are ignored, not carried over. 4 (21 Dec 2026): the Clock
     * row's Off (`clock_bar`) and Full screen (`fullscreen`): the menu bar is on every screen now,
     * always shows the clock and takes the place of Android's bars, so Imola Deck is always full screen.
     */
    private val REMOVED = mapOf(
        2 to listOf("gloss", "nav_pkg", "app_pins", "app_hidden", "app_names"),
        4 to listOf("clock_bar", "fullscreen"),
    )

    /** The keys each version moved to the usage file ([Prefs.USAGE_FILE]). 3 (Dec 2026): the launch history. */
    private val MOVED = mapOf(
        3 to listOf(Prefs.KEY_APP_LAUNCHES),
    )

    /** The keys of [keys] to remove from a store at [version]; null when it is up to date. */
    fun keysToRemove(version: Int, keys: Set<String>): Set<String>? {
        if (version >= VERSION) return null
        return REMOVED.filterKeys { it > version }.values.flatten().filterTo(HashSet()) { it in keys }
    }

    /** The keys of [keys] to copy to the usage file, then remove, from a store at [version]. */
    fun keysToMove(version: Int, keys: Set<String>): Set<String> {
        if (version >= VERSION) return emptySet()
        return MOVED.filterKeys { it > version }.values.flatten().filterTo(HashSet()) { it in keys }
    }
}
