package io.github.hiruna_e46.imoladeck

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import io.github.hiruna_e46.imoladeck.ui.ACCENTS
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Launcher settings, saved on the unit and observable by the UI. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("imola_deck", Context.MODE_PRIVATE)

    /** Re-reads each setting after [resetAll]. Declared before the settings, which add to it. */
    private val resetters = mutableListOf<() -> Unit>()

    var accentArgb by intPref("accent", 0xFFE8261C.toInt())
    var lighting by boolPref("lighting", true)
    var gloss by boolPref("gloss", true)
    var fullscreen by boolPref("fullscreen", true)

    /** Open CarPlay at the start of each drive. Off unless the driver asks for it: the unit starts on Home. */
    var autostartCarplay by boolPref("autostart", false)

    /** 24-hour clock unless changed in Settings › Home screen › Clock. */
    var clock24 by boolPref("clock24h", true)

    /**
     * Right-hand drive: what is pressed sits on the right, nearest the driver (the top strip's keys,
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
    var clockInBar by boolPref("clock_bar", true)
    var carplayPkg by stringPref("carplay_pkg", "")
    var radioPkg by stringPref("radio_pkg", "")
    var vehiclePkg by stringPref("vehicle_pkg", "")

    /** The maps app listed after the phone app in All apps; blank = the best guess, if any (Settings › Apps). */
    var navPkg by stringPref("nav_pkg", "")

    // All apps edits, made while parked (see AppEdits): pinned and hidden apps as "package/class"
    // keys, one per line, and the driver's own names as key, tab, name, one per line.
    var appPins by stringPref("app_pins", "")
    var appHidden by stringPref("app_hidden", "")
    var appNames by stringPref("app_names", "")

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
     * The driver asked for the bar in other apps (Settings › System). Android's Accessibility page
     * holds the real switch; this remembers the wish, so the bar can be put back if the unit
     * switches it off (see bar/BarService).
     */
    var barWanted by boolPref("bar_wanted", false)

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
     * Every setting back to its default, except the My car photo and text, the first-run answers and
     * the All apps edits (pins, hidden apps and names are the driver's own work, like the photo).
     */
    fun resetAll() {
        val keep = setOf(
            "car_line1", "car_line2", "car_photo_rev", "car_cutout", "car_zoom", "car_dx", "car_dy",
            "last_autostart_bootcount", "last_autostart_elapsed", "last_alive_elapsed", "last_alive_uptime",
            "last_screen_off_elapsed", "driver_seeded", "day_brightness", "driver_right", "phone_type", "first_run_done",
            "bar_wanted", "bar_hide", "seen_speed", "seen_phone", "seen_lights", "signal_starts",
            "app_pins", "app_hidden", "app_names",
        )
        sp.edit().apply { sp.all.keys.filter { it !in keep }.forEach { remove(it) } }.apply()
        resetters.forEach { it() }
    }

    companion object {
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
