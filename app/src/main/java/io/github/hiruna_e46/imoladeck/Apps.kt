package io.github.hiruna_e46.imoladeck

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import io.github.hiruna_e46.imoladeck.ui.Glyphs
import io.github.hiruna_e46.imoladeck.ui.RING_ICON_SCALE
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import java.text.Collator
import kotlin.math.roundToInt

/** The glyph drawn for one of the unit's main apps in place of its own icon. */
@Immutable
data class Face(val glyph: String)

@Immutable
class AppEntry(
    val label: String,
    val pkg: String,
    val cls: String,
    val icon: ImageBitmap?,
    val face: Face?,
    val role: String?,
    val rank: Int,
) {
    /** "package/class": names the app in the launch history (AppUsage) and in the lists. */
    val key: String get() = "$pkg/$cls"
}

/**
 * The unit's "main apps", drawn with custom faces.
 * Known package names are matched first (community-sourced for this Jancar/AC8257 firmware family and
 * still to be confirmed on the unit), then whole words in the app's label. Labels containing an
 * excluded word never match.
 */
private data class MainApp(
    val key: String,
    val face: Face,
    val pkgs: List<String>,
    val words: List<String>,
    val exclude: List<String> = emptyList(),
)

private val MAIN_APPS = listOf(
    MainApp(
        "carplay",
        Face(Glyphs.CARPLAY),
        listOf("com.autochips.carplayapp"),
        listOf("cplink", "carplay", "zlink", "tlink", "autokit", "carlink"),
    ),
    MainApp(
        "radio",
        Face(Glyphs.RADIO),
        listOf("com.jancar.radio"),
        listOf("radio", "fm"),
        listOf("transmitter", "podcast", "internet radio"),
    ),
    MainApp("bluetooth", Face(Glyphs.BLUETOOTH), emptyList(), listOf("bluetooth", "bt", "dialer")),
    MainApp("music", Face(Glyphs.NOTE), emptyList(), listOf("music", "audio player")),
    MainApp("video", Face(Glyphs.VIDEO), emptyList(), listOf("video", "movie")),
    MainApp("eq", Face(Glyphs.EQ), emptyList(), listOf("eq", "equalizer", "equaliser", "dsp")),
    MainApp("files", Face(Glyphs.FILES), emptyList(), listOf("file manager", "files", "file explorer")),
    MainApp(
        "gallery",
        Face(Glyphs.GALLERY),
        emptyList(),
        listOf("gallery", "photo", "photos", "picture", "pictures"),
    ),
    MainApp(
        "vehicle",
        Face(Glyphs.CAR),
        emptyList(),
        listOf("car settings", "car setting", "car info", "vehicle", "canbus"),
    ),
    MainApp("steering", Face(Glyphs.WHEEL), emptyList(), listOf("steering", "swc", "steering wheel")),
    // A maps app on the unit itself: one of the driving apps that fill "your 5 most used" in All apps
    // until enough apps have been opened. Known packages first; the words are the ones these apps go
    // by on head units.
    MainApp(
        "nav",
        Face(Glyphs.MAP),
        listOf(
            "com.google.android.apps.maps",
            "com.waze",
            "com.sygic.aura",
            "com.here.app.maps",
            "net.osmand",
            "net.osmand.plus",
            "app.organicmaps",
        ),
        listOf("navigation", "navi", "sat nav", "maps"),
    ),
    MainApp("store", Face(Glyphs.STORE), listOf("com.android.vending"), listOf("play store", "app store")),
    MainApp("settings", Face(Glyphs.GEAR), listOf("com.android.settings"), emptyList()),
)

/**
 * Imola Deck's own Settings, as an app entry. All apps no longer lists it (Settings opens from Quick
 * controls), but the pickers still leave it out by this name.
 */
// TODO(WP4): dead (audit Q23): no AppEntry.pkg can equal it (the load skips Imola Deck itself). Delete it
//  with its checks in Home.kt (RoleChooser), SettingsScreen.kt (app picker) and UnitPages.kt.
const val SELF_SETTINGS = "io.github.hiruna_e46.imoladeck/settings"

private data class Match(val main: MainApp, val score: Int)

object AppRepo {

    /** The list as last loaded, for parts of the app that start without the launcher (the bar's Quick controls). */
    @Volatile var last: List<AppEntry> = emptyList()
        private set

    /**
     * Icon cache keyed by component, last update time and size, so reloads are cheap. Each load keeps
     * only the icons it used: an updated or removed app's old icon is let go.
     */
    private val iconCache = HashMap<String, ImageBitmap?>()

    /**
     * The largest an app's own icon is drawn, in dp: on the tall Cards ring (ring glyph x
     * [RING_ICON_SCALE]); the AppFace draws it smaller ([Dims.appfaceIcon]). Decoded at this size,
     * so it is never drawn larger than decoded.
     */
    private val ICON_DP = maxOf(Dims.appfaceIcon.value, Dims.ringGlyphCard.value * RING_ICON_SCALE)

    fun load(context: Context): List<AppEntry> {
        val la = context.getSystemService(LauncherApps::class.java)
        val pm = context.packageManager
        val metrics = context.resources.displayMetrics
        val scale = minOf(metrics.widthPixels / 1024f, metrics.heightPixels / 600f).coerceAtLeast(1f)
        val iconPx = (ICON_DP * scale).roundToInt()
        val used = HashSet<String>()
        val activities = la.getActivityList(null, Process.myUserHandle())
        val seen = HashSet<String>()
        val list = ArrayList<AppEntry>()
        for (info in activities) {
            val pkg = info.componentName.packageName
            val cls = info.componentName.className
            if (pkg == context.packageName || !seen.add("$pkg/$cls")) continue
            val label = info.label?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            val match = matchMain(label, pkg)
            val updated = try {
                pm.getPackageInfo(pkg, 0).lastUpdateTime
            } catch (e: Exception) {
                0L
            }
            val cacheKey = "$pkg/$cls@$updated@$iconPx"
            used += cacheKey
            val icon = synchronized(iconCache) {
                iconCache.getOrPut(cacheKey) {
                    try {
                        info.getIcon(0).toBitmap(iconPx, iconPx).asImageBitmap()
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            list += AppEntry(
                label = label,
                pkg = pkg,
                cls = cls,
                icon = icon,
                face = match?.main?.face,
                role = match?.main?.key,
                rank = match?.let { MAIN_APPS.indexOf(it.main) * 100 + it.score } ?: Int.MAX_VALUE,
            )
        }
        synchronized(iconCache) { iconCache.keys.retainAll(used) }
        // By role, then by name in the unit's own alphabet (accents and case do not split the order).
        val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
        return list.sortedWith(compareBy<AppEntry> { it.rank }.then(compareBy<AppEntry, String>(collator) { it.label })).also { last = it }
    }

    /** Lower score = better match: 0 for a known package, then by the position of the matching word. */
    private fun matchMain(label: String, pkg: String): Match? {
        val l = label.lowercase()
        for (main in MAIN_APPS) {
            if (pkg in main.pkgs) return Match(main, 0)
        }
        for (main in MAIN_APPS) {
            if (main.exclude.any { hasWord(l, it) }) continue
            val i = main.words.indexOfFirst { hasWord(l, it) }
            if (i >= 0) return Match(main, 1 + i)
        }
        return null
    }

    /** Whole-word match, allowing a plural "s": "file" does not match "Profile", "fm" does not match "Fmod". */
    private fun hasWord(text: String, word: String): Boolean =
        wordRegex.getOrPut(word) { Regex("(^|[^a-z0-9])" + Regex.escape(word) + "s?([^a-z0-9]|$)") }.containsMatchIn(text)

    /** Compiled once per word, not once per app on every reload. */
    private val wordRegex = java.util.concurrent.ConcurrentHashMap<String, Regex>()

    /** Best installed app for a role ("carplay", "radio"…), used when the user has not picked one. */
    fun guess(apps: List<AppEntry>, role: String): AppEntry? = guessRole(apps, role)

    /** True if the unit's Home key opens Imola Deck (it is the default Home app). */
    fun isDefaultHome(context: Context): Boolean = try {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == context.packageName
    } catch (e: Exception) {
        false
    }

    fun launch(context: Context, pkg: String, cls: String? = null): Boolean {
        if (pkg.isBlank() || pkg == SELF_SETTINGS) return false
        val intent = if (!cls.isNullOrBlank()) {
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName(pkg, cls))
        } else {
            context.packageManager.getLaunchIntentForPackage(pkg)
        } ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            // Why it didn't open (not found, not allowed) is what a unit report needs. Package names only.
            HealthLog.error("Open $pkg", e)
            false
        }
    }
}

/**
 * Opens [app] and, if Android took it, counts the launch for "your 5 most used" in All apps
 * (AppUsage). Every app the driver opens from Imola Deck goes through here: All apps, the Home
 * tiles (through openRole), the role chooser, Now playing's Open app. CarPlay opening by itself
 * at the start of a drive does not (MainActivity.openCarplay): the driver didn't choose it, and
 * counting it would put the phone app first for everyone who has it on. [byPackage] opens the
 * package's own start screen, as the Home tiles and Now playing always have, instead of the
 * entry's activity.
 */
fun launchApp(context: Context, prefs: Prefs, app: AppEntry, byPackage: Boolean = false): Boolean {
    val ok = AppRepo.launch(context, app.pkg, if (byPackage) null else app.cls)
    if (ok) prefs.appLaunches = AppUsage.record(prefs.appLaunches, app.key, System.currentTimeMillis())
    return ok
}
