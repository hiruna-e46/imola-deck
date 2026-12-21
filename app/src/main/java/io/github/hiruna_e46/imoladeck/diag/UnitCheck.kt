package io.github.hiruna_e46.imoladeck.diag

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.Radios
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.UnitPage
import io.github.hiruna_e46.imoladeck.UnitPages
import io.github.hiruna_e46.imoladeck.bar.BarService
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Unit check (Settings › System › Diagnostics › Unit check): reads the facts about this head
 * unit that the newer features depend on, and writes them to a file for a report.
 *
 * - What kind of firmware build this is and which key signed it (decides what a later, deeper
 *   reskin could or could not do).
 * - Whether the unit keeps a list of apps to spare at ignition-off, and how often Imola Deck has
 *   been restarted (decides whether the bar in other apps survives a drive).
 * - Which of the unit's own pages can be opened, what its radios and music sources report, and
 *   what the bar has seen.
 *
 * It only reads. It changes no setting and sends nothing anywhere; serial numbers, the Android ID
 * and hardware addresses are hidden the same way as in Discover (see Redact).
 */
object UnitCheck {
    var open by mutableStateOf(false)

    class Group(val title: String, val rows: List<Pair<String, String>>)

    var groups by mutableStateOf<List<Group>>(emptyList())
        private set
    var running by mutableStateOf(false)
        private set
    var status by mutableStateOf("Not run yet")
        private set
    private var ranAt = 0L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * SHA-256 of the platform certificate in the Android Open Source Project's own tree
     * (build/target/product/security/platform.x509.pem, the same in the Android 9 release and
     * today). Its private key is public, so firmware signed with it is "test-keys" firmware.
     */
    private const val AOSP_TEST_PLATFORM =
        "C8:A2:E9:BC:CF:59:7C:2F:B6:DC:66:BE:E2:93:FC:13:F2:FC:47:EC:77:BC:6B:2B:0D:52:C1:1F:51:19:2A:B8"

    private val BUILD_PROPS = listOf(
        "ro.build.type", "ro.build.tags", "ro.build.display.id", "ro.build.fingerprint", "ro.build.date",
        "ro.build.version.release", "ro.build.version.sdk", "ro.build.version.security_patch",
        "ro.product.model", "ro.product.device", "ro.product.board", "ro.board.platform", "ro.hardware",
        "ro.debuggable", "ro.secure", "ro.adb.secure", "persist.sys.usb.config",
        "ro.treble.enabled", "ro.vndk.version", "ro.build.ab_update", "ro.boot.slot_suffix",
        "ro.boot.verifiedbootstate", "ro.boot.flash.locked", "ro.boot.selinux", "ro.build.selinux",
    )

    /** Unit makers' own properties are listed too; any whose name suggests an identifier is hidden. */
    private val MAKER_PROP = Regex("^(ro|persist|sys|vendor)\\.(jancar|autochips|atc|fota|ujc)[a-z0-9_.]*", RegexOption.IGNORE_CASE)

    private val MAKER_PKG = listOf("com.jancar.", "com.autochips.", "com.baony.", "com.zjinnova.", "com.autoai.")
    private val PAGE_WORDS = listOf("setting", "eq", "sound", "audio", "dsp", "cam", "avm", "bt", "bluetooth")

    fun run(context: Context, apps: List<AppEntry>, prefs: Prefs) {
        if (running) return
        running = true
        status = "Reading…"
        val app = context.applicationContext
        // Read here, on the main thread: these belong to it.
        val radios = safe("Radios") { Radios.facts() }
        val music = safe("Music") { UnitData.musicFacts() }
        val signals = safe("Signals") { UnitData.signalFacts() }
        val bar = safe("Bar") { BarService.facts(app, prefs) }
        val seen = BarService.recentApps()
        val pages = safe("Unit pages") { pageRows(app, apps, prefs) }
        scope.launch {
            val out = try {
                withContext(Dispatchers.IO) { collect(app, radios, music, signals, bar, seen, pages) }
            } catch (e: Exception) {
                listOf(Group("The check stopped", listOf(e.javaClass.simpleName to (e.message ?: ""))))
            }
            groups = out
            ranAt = System.currentTimeMillis()
            running = false
            status = "Read at " + SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ranAt))
        }
    }

    private fun safe(what: String, read: () -> List<Pair<String, String>>): List<Pair<String, String>> = try {
        read()
    } catch (e: Exception) {
        listOf(what to "could not be read (${e.javaClass.simpleName})")
    }

    private fun pageRows(c: Context, apps: List<AppEntry>, prefs: Prefs): List<Pair<String, String>> = buildList {
        UnitPage.values().forEach { add(it.title to UnitPages.describe(c, UnitPages.intent(c, it, apps, prefs))) }
        add("Accessibility (for the bar)" to UnitPages.describe(c, resolved(c, Settings.ACTION_ACCESSIBILITY_SETTINGS)))
        add("Notification access (for music)" to UnitPages.describe(c, resolved(c, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
    }

    private fun resolved(c: Context, action: String): Intent? = Intent(action).takeIf {
        try {
            it.resolveActivity(c.packageManager) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun collect(
        c: Context,
        radios: List<Pair<String, String>>,
        music: List<Pair<String, String>>,
        signals: List<Pair<String, String>>,
        bar: List<Pair<String, String>>,
        seen: List<BarService.Seen>,
        pages: List<Pair<String, String>>,
    ): List<Group> {
        val props = Discover.readProps()
        Redact.learnFrom(props)
        val signing = signing(c)
        val su = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/vendor/bin/su", "/su/bin/su", "/system/app/Superuser.apk")
            .filter { exists(it) }
        val qb = quickBoot(c)
        val starts = starts()
        val type = props["ro.build.type"].orEmpty().ifEmpty { "?" }
        val tags = props["ro.build.tags"].orEmpty().ifEmpty { "?" }

        val short = listOf(
            "Firmware build" to "$type, $tags",
            "System signing key" to signing.first,
            "Root (su) on the unit" to if (su.isEmpty()) "not found" else "found: " + su.joinToString(", "),
            "List of apps the unit spares at ignition-off" to qb.first,
            "Imola Deck starts in the log" to starts.first,
            "SELinux" to selinux(props),
        )
        val build = BUILD_PROPS.map { it to (Redact.value(it, props[it]) ?: "not set") } +
            props.keys.filter { MAKER_PROP.containsMatchIn(it) && it !in BUILD_PROPS }.sorted().take(80).map { k ->
                k to if (Redact.isRiskyKey(k)) Redact.HIDDEN else (Redact.value(k, props[k]) ?: "")
            }
        val seenRows = seen.map { s ->
            s.pkg to (if (s.screen) "screen" else "other window") + ", " +
                (
                    if (s.hidden) {
                        "bar hides for it"
                    } else if (s.screen) {
                        "bar shows over it"
                    } else {
                        "bar takes no notice"
                    }
                    ) +
                ", " + s.cls.substringAfterLast('.').ifEmpty { "no name" } +
                ", " + SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(s.at))
        }
        val camera = safe("camera") { camera(c, props) }
        return listOf(
            Group("In short", short),
            Group("Quick controls: what the unit reports", radios),
            Group("This unit: where each signal stands", signals),
            Group("Now playing: what each music source sends", music),
            Group("Bar in other apps", bar),
            Group("Reverse camera: what the unit says", camera),
            Group(
                "Windows the bar has been told about (newest first)",
                seenRows.ifEmpty {
                    listOf("None yet" to "the bar has not run, or no app has come to the front since")
                },
            ),
            Group("The unit's own pages (Settings › Unit, Quick controls)", pages),
            Group("Imola Deck's permissions", permissions(c)),
            Group("Starts and restarts (from the health log)", starts.second),
            Group("Apps spared at ignition-off", qb.second),
            Group("Signing", signing.second),
            Group("Screen", screen(c)),
            Group("The unit maker's apps", makerApps(c)),
            Group("Overlay folders", overlays()),
            Group("Build", build),
            Group("Kernel", listOf("Version" to (firstLine("/proc/version") ?: "not readable"))),
        )
    }

    /**
     * Which app draws the reverse camera is the one thing the bar has to get right. The setting
     * and property names are the ones the LibreHU project reports for this firmware family; they
     * are read here so a saved check shows what this unit really has.
     */
    private fun camera(c: Context, props: Map<String, String>): List<Pair<String, String>> = buildList {
        fun installed(pkg: String) = try {
            c.packageManager.getApplicationInfo(pkg, 0)
            "installed"
        } catch (_: Exception) {
            "not installed"
        }
        add("com.jancar.hd2cam (bar hides for it)" to installed("com.jancar.hd2cam"))
        add("com.baony.avm360 (bar hides for it)" to installed("com.baony.avm360"))
        val avm = try {
            android.provider.Settings.Global.getString(c.contentResolver, "avm_hd2cam")
        } catch (_: Exception) {
            null
        }
        add("Setting avm_hd2cam" to (avm ?: "not set"))
        listOf("persist.action.fastreverse.state", "sys.jancar.ccd").forEach { add(it to (props[it] ?: "not set")) }
        props.keys.filter { k ->
            listOf("reverse", "backcar", "ccd", "avm").any { k.contains(it, ignoreCase = true) } &&
                !Redact.isRiskyKey(k)
        }
            .sorted().take(20).forEach { k -> if (none { it.first == k }) add(k to (Redact.value(k, props[k]) ?: "")) }
    }

    private fun exists(path: String): Boolean = try {
        File(path).exists()
    } catch (_: Exception) {
        false
    }

    private fun firstLine(path: String): String? = try {
        File(path).bufferedReader().use { it.readLine() }?.take(300)
    } catch (_: Exception) {
        null
    }

    private fun selinux(props: Map<String, String>): String {
        val asked = try {
            val p = Runtime.getRuntime().exec("getenforce")
            val out = p.inputStream.bufferedReader().use { it.readText() }.trim()
            p.waitFor()
            out
        } catch (_: Exception) {
            ""
        }
        val file = firstLine("/sys/fs/selinux/enforce")
        return when {
            asked.isNotEmpty() -> asked
            file == "1" -> "Enforcing"
            file == "0" -> "Permissive"
            else -> "not readable by an app" + (props["ro.boot.selinux"]?.let { " (boot setting: $it)" } ?: "")
        }
    }

    /** Who signed the system itself: the publicly known test key, or the maker's own. */
    @SuppressLint("PackageManagerGetSignatures")
    private fun signing(c: Context): Pair<String, List<Pair<String, String>>> {
        val rows = ArrayList<Pair<String, String>>()
        var verdict = "could not be read"
        try {
            @Suppress("DEPRECATION")
            val sigs = c.packageManager.getPackageInfo("android", PackageManager.GET_SIGNATURES).signatures.orEmpty()
            val digests = sigs.map { s ->
                MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString(":") { "%02X".format(it) }
            }
            digests.forEach { rows += "System certificate (SHA-256)" to it }
            verdict = when {
                digests.isEmpty() -> "none reported"
                digests.any { it == AOSP_TEST_PLATFORM } -> "the public Android test key"
                else -> "the maker's own key (not the public test key)"
            }
        } catch (e: Exception) {
            rows += "System certificate" to "not readable (${e.javaClass.simpleName})"
        }
        rows += "Public Android test key (SHA-256)" to AOSP_TEST_PLATFORM
        rows += "Result" to verdict
        return verdict to rows
    }

    /**
     * Some firmware of this family closes every app that is not on a list when the screen goes
     * off. The file's own text is not copied: only whether it exists and whether Imola Deck is in it.
     */
    private fun quickBoot(c: Context): Pair<String, List<Pair<String, String>>> {
        val rows = ArrayList<Pair<String, String>>()
        var verdict = "no such list found"
        val named = listOf("/vendor/etc/qb_list.xml", "/system/etc/qb_list.xml", "/system/vendor/etc/qb_list.xml")
        for (path in named) {
            val f = File(path)
            val there = exists(path)
            if (!there) {
                rows += path to "not there"
                continue
            }
            val text = try {
                if (f.length() <= 512 * 1024) f.readText() else null
            } catch (_: Exception) {
                null
            }
            if (text == null) {
                rows += path to "there, but an app may not read it"
                verdict = "a list exists, but an app may not read it"
            } else {
                val names = Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+){1,}").findAll(text).map { it.value }.toSet()
                val listed = c.packageName in names
                rows +=
                    path to
                    "there, ${f.length()} bytes, about ${names.size} names, Imola Deck " + if (listed) "is listed" else "is not listed"
                verdict = "a list exists and Imola Deck " + if (listed) "is on it" else "is not on it"
            }
        }
        for (dir in listOf("/vendor/etc", "/system/etc")) {
            val hits = try {
                File(dir).list()?.filter { it.contains("qb", true) || it.contains("quickboot", true) }.orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            rows += "Files named like it in $dir" to hits.sorted().joinToString(", ").ifEmpty { "none seen" }
        }
        return verdict to rows
    }

    /**
     * How often Imola Deck's process has started, and how often its home screen was opened again
     * while the process kept running. A unit that closes apps at every ignition-off shows about
     * one process start per drive. "First since boot" means the first start since the unit came
     * on, which can be long after the boot (the app may be installed or opened later).
     */
    private fun starts(): Pair<String, List<Pair<String, String>>> {
        val lines = HealthLog.lines()
        val starts = lines.filter { kind(it) == "START" }
        val life = lines.filter { kind(it) == "LIFE" && it.contains("Start with the screen") }
        val firstSinceBoot = life.count { it.contains("first since boot") }
        val crashes = lines.count { kind(it) == "CRASH" }
        val barLines = lines.filter { kind(it) == "BAR" }
        // The first home screen after each process start is part of that start; any later one was
        // opened again by the unit or by Android while the process kept running.
        var reopened = 0
        var freshProcess = false
        for (line in lines) {
            when {
                kind(line) == "START" -> freshProcess = true

                kind(line) == "LIFE" && line.contains("Start with the screen") ->
                    if (freshProcess) freshProcess = false else reopened++
            }
        }
        val verdict = "${starts.size}, of which $firstSinceBoot the first since the unit came on"
        val rows = ArrayList<Pair<String, String>>()
        rows += "Starts kept in the log" to starts.size.toString()
        rows += "First start since the unit came on" to firstSinceBoot.toString()
        rows += "Home screen opened again, app still running" to reopened.toString()
        rows += "Crashes kept in the log" to crashes.toString()
        rows += "Log covers" to (lines.firstOrNull()?.take(14)?.trim().orEmpty() + " to " + lines.lastOrNull()?.take(14)?.trim().orEmpty())
        life.takeLast(12).forEach { rows += it.take(18).trim() to it.drop(20).substringAfter("LIFE").trim().substringBefore(" (now=") }
        barLines.takeLast(12).forEach { rows += it.take(18).trim() to "Bar: " + it.substringAfter("BAR").trim() }
        return verdict to rows
    }

    /** The kind column of a health log line ("MM-dd HH:mm:ss.SSS  KIND   text"). */
    private fun kind(line: String): String = line.drop(20).trimStart().substringBefore(' ')

    private fun permissions(c: Context): List<Pair<String, String>> {
        fun has(p: String) = if (c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) "given" else "not given"
        val listeners = try {
            Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty()
        } catch (_: Exception) {
            ""
        }
        return listOf(
            "Switch Wi-Fi (CHANGE_WIFI_STATE)" to has(android.Manifest.permission.CHANGE_WIFI_STATE),
            "Bluetooth (BLUETOOTH)" to has(android.Manifest.permission.BLUETOOTH),
            "Switch Bluetooth (BLUETOOTH_ADMIN)" to has(android.Manifest.permission.BLUETOOTH_ADMIN),
            "Internet" to has(android.Manifest.permission.INTERNET) + " (Imola Deck never asks for it)",
            "Switch the bar back on (WRITE_SECURE_SETTINGS)" to has(android.Manifest.permission.WRITE_SECURE_SETTINGS),
            "Notification access" to if (listeners.contains(c.packageName)) "given" else "not given",
            "Bar switched on in Android" to if (BarService.enabledInSettings(c)) "yes" else "no",
        )
    }

    // The check reports the unit's own sizes by name, and no public API gives them.
    @SuppressLint("DiscouragedApi")
    private fun screen(c: Context): List<Pair<String, String>> {
        val res = c.resources
        val m = res.displayMetrics
        fun dimen(name: String): String {
            val id = res.getIdentifier(name, "dimen", "android")
            return if (id != 0) "${res.getDimensionPixelSize(id)} px" else "not defined"
        }
        return listOf(
            "Screen" to "${m.widthPixels} x ${m.heightPixels} px, ${m.densityDpi} dpi",
            "The unit's status bar height" to dimen("status_bar_height"),
            "The unit's navigation bar height" to dimen("navigation_bar_height"),
            "Imola Deck's bar height" to "${BarService.barHeightPx(c)} px",
        )
    }

    /** The maker's apps by name, and for the ones that sound like settings or cameras, the screens they offer other apps. */
    private fun makerApps(c: Context): List<Pair<String, String>> {
        val pm = c.packageManager
        val rows = ArrayList<Pair<String, String>>()
        BarService.ALWAYS_HIDE.forEach { p ->
            val there = try {
                pm.getPackageInfo(p, 0)
                true
            } catch (_: Exception) {
                false
            }
            rows += "Bar hides for $p" to if (there) "installed on this unit" else "not installed on this unit"
        }
        val all = try {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        } catch (_: Exception) {
            emptyList()
        }
        val maker = all.map { it.packageName }.filter { n -> MAKER_PKG.any { n.startsWith(it) } }.sorted()
        rows += "Maker apps found" to maker.size.toString()
        var screens = 0
        for (name in maker) {
            val wanted = PAGE_WORDS.any { name.substringAfterLast('.').contains(it, true) }
            if (!wanted) {
                rows += name to "installed"
                continue
            }
            val acts = try {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(name, PackageManager.GET_ACTIVITIES).activities.orEmpty().filter {
                    it.exported
                }.map { it.name.removePrefix(name) }
            } catch (_: Exception) {
                emptyList()
            }
            val room = (120 - screens).coerceAtLeast(0)
            screens += acts.size.coerceAtMost(room)
            rows +=
                name to
                if (acts.isEmpty()) {
                    "installed, offers no screens to other apps"
                } else {
                    "screens: " + acts.take(room).joinToString(", ") +
                        if (acts.size > room) " …" else ""
                }
        }
        return rows
    }

    private fun overlays(): List<Pair<String, String>> =
        listOf("/vendor/overlay", "/system/vendor/overlay", "/product/overlay", "/system/overlay", "/oem/overlay").map { dir ->
            dir to try {
                val names = File(dir).list()
                when {
                    names == null -> if (exists(dir)) "there, but an app may not list it" else "not there"
                    names.isEmpty() -> "empty"
                    else -> "${names.size}: " + names.sorted().take(40).joinToString(", ")
                }
            } catch (_: Exception) {
                "not readable"
            }
        }

    // ---------------------------------------------------------------------------------------------
    // Report

    /** The report as text, with identifiers hidden. Empty until the check has run. */
    fun text(): String {
        val g = groups
        if (g.isEmpty()) return ""
        val sb = StringBuilder()
        sb.appendLine("Imola Deck unit check · " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ranAt)))
        sb.appendLine("Serial number, Android ID and Bluetooth/Wi-Fi addresses are hidden. Nothing here was changed on the unit.")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        g.forEach { group ->
            sb.appendLine()
            sb.appendLine("== ${group.title} ==")
            group.rows.forEach { (k, v) -> sb.appendLine("$k: $v") }
        }
        return sb.lineSequence().joinToString("\n") { Redact.text(it) }
    }

    fun fileName(): String = "imoladeck-unitcheck-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt"

    /** True while a report is being written, so a second tap cannot write a second file. */
    var saving by mutableStateOf(false)
        private set

    /** How the last save ended, until the screen has shown it in the message band. */
    var saveNote by mutableStateOf<SaveNote?>(null)

    /** True when there is a report to save and nothing is reading or writing it. */
    val canSave: Boolean get() = !running && !saving && groups.isNotEmpty()

    private fun save(write: (String) -> String) {
        if (!canSave) return
        saving = true
        status = "Saving…"
        scope.launch {
            val note = try {
                SaveNote(true, withContext(Dispatchers.IO) { write(text()) })
            } catch (e: Exception) {
                SaveNote(false, "Couldn't save: ${e.message}")
            } finally {
                saving = false
            }
            status = note.text
            saveNote = note
        }
    }

    /** Writes to a place the person picked (a USB stick, say). */
    fun saveTo(context: Context, uri: Uri) {
        val resolver = context.applicationContext.contentResolver
        save { text ->
            (resolver.openOutputStream(uri) ?: error("can't open that file")).use { it.write(text.toByteArray()) }
            "Saved as ${pickedName(resolver, uri)}"
        }
    }

    /** The file picker was closed without a file. */
    fun notSaved() {
        if (saving) return
        status = "Not saved"
        saveNote = SaveNote(false, "Not saved")
    }

    /**
     * Writes next to the Discover logs on the unit's own storage. [noPicker] is true when this stands
     * in for Save to USB on a unit that has no file picker, and the result says so.
     */
    fun saveOnUnit(context: Context, noPicker: Boolean = false) {
        val app = context.applicationContext
        val name = fileName()
        save { text ->
            writeOnUnit(app, name, text)
            onUnitResult(app, name, noPicker)
        }
    }

    /** The one-time step that lets the bar switch itself back on, as typed on a computer. */
    fun grantCommand(context: Context): String = "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
}
