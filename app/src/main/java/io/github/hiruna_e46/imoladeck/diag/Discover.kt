package io.github.hiruna_e46.imoladeck.diag

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.hardware.camera2.CameraManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.CrashLog
import io.github.hiruna_e46.imoladeck.NotificationAccess
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.bar.BarService
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Discover: finds out what this head unit's own software tells other apps, so Imola Deck can use it.
 *
 * 1. Scan: reads the unit's own apps (not Android's or Google's) and pulls out every name that
 *    looks like a broadcast ("com.vendor.radio.FREQ_CHANGED") or a system property.
 * 2. Record: listens for all of those broadcasts, watches the Settings tables and system
 *    properties for changes, logs media sessions (with notification access), notifications by app,
 *    keys pressed while Imola Deck is in front, each window the bar in other apps is told about
 *    (only while that bar is switched on), and each of the unit's cameras being taken into use
 *    or let go (Android tells any app that; no picture is read and no camera is opened).
 * 3. The driver does things in the car (tune the radio, select reverse, lights on) and taps a mark
 *    for each, so the log shows what changed when.
 * 4. Save: writes everything to a text file, on a USB stick or in Downloads.
 *
 * It only listens and reads: it never sends a broadcast or changes a setting.
 */
object Discover {
    var open by mutableStateOf(false)
    var recording by mutableStateOf(false)
        private set
    var scanning by mutableStateOf(false)
        private set
    var status by mutableStateOf("Not scanned yet")
        private set

    /** True while [status] holds how a save ended, which the screen then shows on its own. */
    var statusIsSave by mutableStateOf(false)
        private set

    /** True once the unit's apps have been scanned. */
    var scanned by mutableStateOf(false)
        private set

    /** True while a Start waits for the scan it asked for. */
    var startPending by mutableStateOf(false)
        private set

    /** When the recording started (elapsedRealtime), for the time on screen. */
    var recordingSince = 0L
        private set

    /** How the last save ended, until the screen has shown it in the message band. */
    var saveNote by mutableStateOf<SaveNote?>(null)

    /** Bumps whenever [log] changes, so the screen can follow along cheaply. */
    var rev by mutableIntStateOf(0)
        private set

    /** One log line. [seq] runs up through the whole process and is never reused, so the screen can key rows by it. */
    class Entry(val seq: Long, val t: Long, val kind: String, val text: String, count: Int = 1) {
        /** How many times in a row it came. Observable, so only its own row redraws when it counts up. */
        var count by mutableIntStateOf(count)

        fun copy() = Entry(seq, t, kind, text, count)
    }

    private var nextSeq = 0L

    val log = mutableStateListOf<Entry>()
    private const val MAX_LOG = 4000

    // What the scan found.
    private val pkgs = mutableListOf<String>()
    private val providers = mutableListOf<String>()
    private var actions: List<String> = emptyList()
    private var propKeys: List<String> = emptyList()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pollJob: Job? = null
    private var autoJob: Job? = null
    private var receivers = mutableListOf<BroadcastReceiver>()
    private var observers = mutableListOf<ContentObserver>()
    private var props: Map<String, String> = emptyMap()
    private val settingsNow = HashMap<String, String?>()
    private val lastExtras = HashMap<String, String>()
    private var sessions: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val controllers = mutableListOf<Pair<MediaController, MediaController.Callback>>()
    private var cameras: CameraManager.AvailabilityCallback? = null

    // The application context, which lives as long as the process does.
    @SuppressLint("StaticFieldLeak")
    private var appCtx: Context? = null

    fun add(kind: String, raw: String) {
        // Identifiers never reach the screen or a saved log (see Redact).
        val text = Redact.text(raw)
        val now = System.currentTimeMillis()
        val last = log.lastOrNull()
        if (last != null && last.kind == kind && last.text == text) {
            last.count++
        } else {
            log.add(Entry(nextSeq++, now, kind, text))
            if (log.size > MAX_LOG) log.subList(0, log.size - MAX_LOG).clear()
        }
        // While recording, the status line goes back to counting lines after a save's result.
        if (recording) statusIsSave = false
        rev++
    }

    fun mark(label: String) = add("MARK", "—— $label ——")

    /**
     * Empties the log. Not while recording or saving. The [device N] labels stay as they are, so a
     * phone keeps its label in the logs saved before and after.
     */
    fun clear() {
        if (recording || saving) return
        log.clear()
        lastExtras.clear()
        show("Log cleared")
        rev++
    }

    /** Sets [status]; [save] true for how a save ended. */
    private fun show(text: String, save: Boolean = false) {
        status = text
        statusIsSave = save
    }

    // ---------------------------------------------------------------------------------------------
    // Scan

    /** Packages that are Android's or Google's own: not the unit maker's, so not scanned. */
    private val COMMON = listOf(
        "android", "com.android.", "com.google.", "androidx.", "org.chromium.", "com.qualcomm.",
        "io.github.hiruna_e46.", "com.svox.", "jp.co.omronsoft.",
    )

    fun scan(ctx: Context) {
        if (scanning) return
        scanning = true
        show("Scanning the unit's apps…")
        val app = ctx.applicationContext
        scope.launch {
            val found = withContext(Dispatchers.IO) { doScan(app) }
            actions = found.first
            propKeys = found.second
            scanned = true
            scanning = false
            show("Found ${pkgs.size} unit apps, ${actions.size} broadcast names, ${propKeys.size} property names")
            add("SCAN", status)
            if (startPending) {
                startPending = false
                start(app)
            }
        }
    }

    private fun doScan(ctx: Context): Pair<List<String>, List<String>> {
        pkgs.clear()
        providers.clear()
        val pm = ctx.packageManager
        val all = try {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_PROVIDERS)
        } catch (_: Exception) {
            emptyList()
        }
        val acts = sortedSetOf<String>()
        val keys = sortedSetOf<String>()
        for (pi in all) {
            val name = pi.packageName
            val ai = pi.applicationInfo ?: continue
            val system = ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            if (COMMON.any { name == it || name.startsWith(it) }) continue
            // Unit apps are system apps; also include the CarPlay app, which the user installed.
            if (!system && !name.contains("carplay", true) && !name.contains("cplink", true) && !name.contains("zlink", true)) continue
            pkgs.add("$name ${pi.versionName ?: ""}".trim())
            pi.providers?.forEach { p -> p.authority?.let { providers.add("$name: $it") } }
            val apks = listOfNotNull(ai.sourceDir) + (ai.splitSourceDirs?.toList() ?: emptyList())
            for (apk in apks) {
                try {
                    ZipFile(apk).use { zip ->
                        zip.entries().asSequence().forEach { e ->
                            val n = e.name
                            val strings = when {
                                n.endsWith(".dex") && e.size in 1..64_000_000 -> zip.getInputStream(e).use { dexStrings(readAll(it)) }
                                n == "AndroidManifest.xml" -> zip.getInputStream(e).use { axmlStrings(readAll(it)) }
                                else -> null
                            }
                            strings?.forEach { s ->
                                if (looksLikeAction(s)) acts.add(s)
                                if (looksLikeProp(s)) keys.add(s)
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Unreadable APK: skip it.
                }
            }
        }
        return acts.toList().take(3000) to keys.toList().take(800)
    }

    private val ACTION_SHAPE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+){2,}$")
    private val PROP_SHAPE = Regex("^(persist|sys|ro|vendor|debug|ctl|hw)\\.[a-zA-Z0-9_.]+$")

    private fun looksLikeAction(s: String): Boolean {
        if (s.length !in 10..120 || !ACTION_SHAPE.matches(s)) return false
        if (s.startsWith("android.permission.") || s.endsWith(".permission") || ".permission." in s) return false
        val last = s.substringAfterLast('.')
        val shouted = last.all { it.isUpperCase() || it.isDigit() || it == '_' } && last.any { it.isLetter() }
        return shouted || ".action." in s || ".ACTION" in s || ".intent." in s
    }

    private fun looksLikeProp(s: String) = s.length in 5..90 && PROP_SHAPE.matches(s)

    private fun readAll(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        input.copyTo(out, 64 * 1024)
        return out.toByteArray()
    }

    private fun u32(b: ByteArray, o: Int) =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun u16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    /** Every string in a .dex file's string table. */
    private fun dexStrings(b: ByteArray): List<String> {
        if (b.size < 0x70) return emptyList()
        val count = u32(b, 0x38)
        val off = u32(b, 0x3C)
        if (count <= 0 || off <= 0 || off + count * 4 > b.size) return emptyList()
        val out = ArrayList<String>(count)
        for (i in 0 until count) {
            var p = u32(b, off + i * 4)
            if (p <= 0 || p >= b.size) continue
            // ULEB128 length (in UTF-16 units), then MUTF-8 bytes ending in 0.
            var shift = 0
            while (p < b.size) {
                val v = b[p++].toInt() and 0xFF
                if (v and 0x80 == 0) break
                shift += 7
                if (shift > 28) break
            }
            var end = p
            while (end < b.size && b[end].toInt() != 0) end++
            val len = end - p
            if (len in 5..160) out.add(String(b, p, len, Charsets.UTF_8))
        }
        return out
    }

    /** Every string in a compiled AndroidManifest.xml's string pool. */
    private fun axmlStrings(b: ByteArray): List<String> {
        if (b.size < 36 || u16(b, 8) != 0x0001) return emptyList()
        val base = 8
        val count = u32(b, base + 8)
        val flags = u32(b, base + 16)
        val start = u32(b, base + 20)
        val utf8 = flags and 0x100 != 0
        val out = ArrayList<String>()
        for (i in 0 until count) {
            val o = base + start + u32(b, base + 28 + i * 4)
            if (o !in b.indices) continue
            try {
                if (utf8) {
                    var p = o
                    if (b[p].toInt() and 0x80 != 0) p += 2 else p += 1
                    var n = b[p].toInt() and 0xFF
                    if (n and 0x80 != 0) {
                        n = ((n and 0x7F) shl 8) or (b[p + 1].toInt() and 0xFF)
                        p += 2
                    } else {
                        p += 1
                    }
                    if (p + n <= b.size) out.add(String(b, p, n, Charsets.UTF_8))
                } else {
                    val n = u16(b, o)
                    if (o + 2 + n * 2 <= b.size) out.add(String(b, o + 2, n * 2, Charsets.UTF_16LE))
                }
            } catch (_: Exception) {
            }
        }
        return out
    }

    // ---------------------------------------------------------------------------------------------
    // Record

    private val STANDARD = listOf(
        // Reported for this firmware family as the unit's reverse signal; listed so a log shows whether it arrives.
        "android.backcar.action.STARTED", "android.backcar.action.FINISH",
        "android.media.VOLUME_CHANGED_ACTION", "android.media.STREAM_MUTE_CHANGED_ACTION",
        "android.media.AUDIO_BECOMING_NOISY", Intent.ACTION_HEADSET_PLUG,
        Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_BATTERY_CHANGED,
        Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT, Intent.ACTION_SHUTDOWN,
        Intent.ACTION_CONFIGURATION_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_MEDIA_BUTTON, "android.intent.action.PHONE_STATE",
        "android.bluetooth.adapter.action.STATE_CHANGED", "android.bluetooth.device.action.ACL_CONNECTED",
        "android.bluetooth.device.action.ACL_DISCONNECTED", "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED",
        "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED",
        "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED",
        "android.bluetooth.a2dp.profile.action.PLAYING_STATE_CHANGED",
        "android.net.conn.CONNECTIVITY_CHANGE", "android.net.wifi.STATE_CHANGE", "android.net.wifi.WIFI_STATE_CHANGED",
        "android.location.PROVIDERS_CHANGED", "android.hardware.usb.action.USB_DEVICE_ATTACHED",
        "android.hardware.usb.action.USB_DEVICE_DETACHED", "android.hardware.usb.action.USB_STATE",
        "com.android.music.metachanged", "com.android.music.playstatechanged",
    )

    /** Starts recording; scans the unit's apps first when that has not been done yet, or waits for the scan running. */
    fun start(ctx: Context) {
        if (recording || startPending) return
        if (!scanned || scanning) {
            startPending = true
            scan(ctx)
            return
        }
        val app = ctx.applicationContext
        appCtx = app
        recording = true
        recordingSince = SystemClock.elapsedRealtime()
        show("Recording")
        Redact.learn(readSetting(app, "secure", Settings.Secure.ANDROID_ID))
        add("START", "Recording. Unit apps: ${pkgs.size}, broadcast names: ${actions.size}")
        // Imola Deck's own crashes, freezes and errors are logged here too while recording (see HealthLog),
        // and the whole health history goes into the saved file.
        CrashLog.last()?.let { add("CRASH", "Last crash before this recording: " + it.lineSequence().take(3).joinToString(" · ")) }
        scope.launch {
            props = withContext(Dispatchers.IO) { readProps() }
            Redact.learnFrom(props)
            add("PROPS", "${props.size} readable system properties (changes are logged below)")
            snapshotSettings(app)
        }
        // Broadcasts: in chunks, so one bad name can't stop the rest.
        val names = (STANDARD + actions).distinct()
        names.chunked(400).forEach { chunk ->
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) = onBroadcast(i)
            }
            val f = IntentFilter().apply { chunk.forEach { addAction(it) } }
            try {
                ContextCompat.registerReceiver(app, r, f, ContextCompat.RECEIVER_EXPORTED)?.let { sticky ->
                    add("STICKY", describe(sticky))
                }
                receivers.add(r)
            } catch (e: Exception) {
                add("ERROR", "listen: ${e.javaClass.simpleName} ${e.message}")
            }
        }
        // USB sticks and SD cards: needs a "file" data scheme.
        val media = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = add("STORAGE", "${short(i.action)} ${i.data}")
        }
        val mf = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(app, media, mf, ContextCompat.RECEIVER_EXPORTED)
        receivers.add(media)
        // Settings tables.
        val h = Handler(Looper.getMainLooper())
        for ((table, uri) in listOf(
            "system" to Settings.System.CONTENT_URI,
            "global" to Settings.Global.CONTENT_URI,
            "secure" to Settings.Secure.CONTENT_URI,
        )) {
            val o = object : ContentObserver(h) {
                override fun onChange(selfChange: Boolean, u: Uri?) {
                    val key = u?.lastPathSegment ?: return
                    val v = readSetting(app, table, key)
                    val k = "$table/$key"
                    if (settingsNow[k] != v) {
                        add("SETTING", "$k = ${Redact.value(k, v) ?: "(unreadable)"}   (was ${Redact.value(k, settingsNow[k]) ?: "unset"})")
                        settingsNow[k] = v
                    }
                }
            }
            try {
                app.contentResolver.registerContentObserver(uri, true, o)
                observers.add(o)
            } catch (e: Exception) {
                add("ERROR", "watch $table: ${e.message}")
            }
        }
        // System properties: read again every 2 s and log what changed.
        pollJob = scope.launch {
            while (isActive) {
                delay(2000)
                val now = withContext(Dispatchers.IO) { readProps() }
                Redact.learnFrom(now)
                for ((k, v) in now) {
                    val old = props[k]
                    if (old != v) add("PROP", "$k = ${Redact.value(k, v)}   (was ${Redact.value(k, old) ?: "unset"})")
                }
                for (k in props.keys) if (k !in now) add("PROP", "$k removed")
                props = now
            }
        }
        startSessions(app)
        startCameras(app)
        // A copy on the unit every few minutes, so a drive's log survives the unit switching off.
        autoJob = scope.launch {
            while (isActive) {
                delay(AUTOSAVE_MS)
                autosave()
            }
        }
        add(
            "WINDOW",
            if (BarService.running) {
                "Windows are logged: the bar in other apps is switched on"
            } else {
                "Windows are not logged: that needs the bar in other apps switched on (Settings › System)"
            },
        )
    }

    /**
     * A window the bar in other apps was told about, while recording. [screen] is false for
     * anything that is not an ordinary screen: a pop-up, a panel, a picture drawn over other apps.
     */
    fun onWindow(pkg: String, cls: String, screen: Boolean, hides: Boolean) {
        if (!recording) return
        add(
            "WINDOW",
            "$pkg/$cls · " + (if (screen) "screen" else "other window") + " · " +
                (if (hides) "the bar hides for it" else "the bar shows over it"),
        )
    }

    /**
     * Logs each camera of the unit being taken into use or let go. Android tells every app this
     * and asks no permission for it; Imola Deck opens no camera and sees no picture. A reverse
     * camera that the unit draws below Android never shows up here, which is an answer too.
     */
    private fun startCameras(ctx: Context) {
        try {
            val cm = ctx.getSystemService(CameraManager::class.java) ?: return
            add("CAMERA", "Cameras Android knows: " + cm.cameraIdList.joinToString(", ").ifEmpty { "none" })
            val cb = object : CameraManager.AvailabilityCallback() {
                override fun onCameraAvailable(id: String) = add("CAMERA", "Camera $id is free")
                override fun onCameraUnavailable(id: String) = add("CAMERA", "Camera $id is in use")
            }
            cm.registerAvailabilityCallback(cb, Handler(Looper.getMainLooper()))
            cameras = cb
        } catch (e: Exception) {
            add("ERROR", "cameras: ${e.javaClass.simpleName} ${e.message}")
        }
    }

    private fun stopCameras(ctx: Context) {
        val cb = cameras ?: return
        cameras = null
        try {
            ctx.getSystemService(CameraManager::class.java)?.unregisterAvailabilityCallback(cb)
        } catch (_: Exception) {
        }
    }

    fun stop() {
        if (!recording) return
        val app = appCtx ?: return
        receivers.forEach {
            try {
                app.unregisterReceiver(it)
            } catch (_: Exception) {}
        }
        receivers.clear()
        observers.forEach { app.contentResolver.unregisterContentObserver(it) }
        observers.clear()
        pollJob?.cancel()
        autoJob?.cancel()
        stopSessions(app)
        stopCameras(app)
        // A copy on the unit too, in case the log is never saved by hand.
        autosave()
        recording = false
        show("Stopped. Save the log to keep it")
        add("STOP", "Recording stopped")
    }

    private fun onBroadcast(i: Intent) {
        val action = i.action ?: return
        // The unit may be switching off: keep what has been recorded so far.
        if (action == Intent.ACTION_SCREEN_OFF || action == Intent.ACTION_SHUTDOWN) autosave()
        val text = describe(i)
        // Repeats with the same extras just count up, so chatty broadcasts don't flood the log.
        if (lastExtras[action] == text) {
            val last = log.lastOrNull { it.kind == "BCAST" && it.text == text }
            if (last != null) {
                last.count++
                rev++
                return
            }
        }
        lastExtras[action] = text
        add("BCAST", text)
    }

    private fun describe(i: Intent): String {
        val sb = StringBuilder(i.action ?: "?")
        i.`package`?.let { sb.append(" pkg=").append(it) }
        i.data?.let { sb.append(" data=").append(it) }
        sb.append(bundle(i.extras))
        return Redact.text(sb.toString()).take(600)
    }

    /** A bundle's extras, each hidden or cleaned by its key; a bundle inside one is written the same way. */
    private fun bundle(b: Bundle?): String {
        if (b == null || b.isEmpty) return ""
        return b.keySet().sorted().joinToString(", ", " {", "}") { k ->
            if (Redact.isSecretKey(k) || Redact.isPersonExtra(k)) return@joinToString "$k=${Redact.HIDDEN}"
            val v = try {
                @Suppress("DEPRECATION")
                b.get(k)
            } catch (_: Exception) {
                "?"
            }
            "$k=" + when (v) {
                is IntArray -> v.joinToString(",", "[", "]")
                is ByteArray -> v.take(32).joinToString(",", "[", "]")
                is Bundle -> bundle(v)
                is Array<*> -> v.joinToString(",", "[", "]") { (it as? Bundle)?.let(::bundle) ?: it.toString() }
                else -> (Redact.extra(k, v.toString()) ?: "null").take(120)
            }
        }
    }

    private fun short(a: String?) = a?.substringAfterLast('.') ?: "?"

    internal fun readProps(): Map<String, String> {
        val out = HashMap<String, String>()
        try {
            val p = Runtime.getRuntime().exec("getprop")
            p.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    // [key]: [value]
                    val k = line.substringAfter('[').substringBefore(']')
                    val v = line.substringAfter("]: [").substringBeforeLast(']')
                    if (k.isNotEmpty()) out[k] = v
                }
            }
            p.waitFor()
        } catch (_: Exception) {
        }
        return out
    }

    private fun snapshotSettings(ctx: Context) {
        var n = 0
        for ((table, uri) in listOf(
            "system" to Settings.System.CONTENT_URI,
            "global" to Settings.Global.CONTENT_URI,
            "secure" to Settings.Secure.CONTENT_URI,
        )) {
            try {
                ctx.contentResolver.query(uri, arrayOf("name", "value"), null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        settingsNow["$table/${c.getString(0)}"] = c.getString(1)
                        n++
                    }
                }
            } catch (e: Exception) {
                add("NOTE", "Can't list Settings.$table (${e.javaClass.simpleName}); changes are still logged")
            }
        }
        Redact.learnFrom(settingsNow)
        add("SETTINGS", "$n settings read")
    }

    private fun readSetting(ctx: Context, table: String, key: String): String? = try {
        when (table) {
            "system" -> Settings.System.getString(ctx.contentResolver, key)
            "global" -> Settings.Global.getString(ctx.contentResolver, key)
            else -> Settings.Secure.getString(ctx.contentResolver, key)
        }
    } catch (_: Exception) {
        null
    }

    // Media sessions: needs notification access for Imola Deck.

    fun hasNotificationAccess(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(ctx.packageName)
    }

    /** Opens Android's notification access page (or its Settings, as a last resort). False if nothing opened. */
    fun openNotificationAccess(ctx: Context): Boolean {
        val cn = ComponentName(ctx, NotificationAccess::class.java)
        val tries = buildList {
            if (Build.VERSION.SDK_INT >= 30) {
                add(
                    Intent(
                        Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS,
                    ).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString()),
                )
            }
            add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (i in tries) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    private fun startSessions(ctx: Context) {
        if (!hasNotificationAccess(ctx)) {
            add("NOTE", "No notification access: media sessions and notifications aren't logged")
            return
        }
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return
        val cn = ComponentName(ctx, NotificationAccess::class.java)
        val l = MediaSessionManager.OnActiveSessionsChangedListener { list -> watch(list ?: emptyList()) }
        try {
            msm.addOnActiveSessionsChangedListener(l, cn)
            sessions = l
            watch(msm.getActiveSessions(cn))
        } catch (e: Exception) {
            add("ERROR", "media sessions: ${e.message}")
        }
    }

    private fun watch(list: List<MediaController>) {
        controllers.forEach { (c, cb) -> c.unregisterCallback(cb) }
        controllers.clear()
        add("MEDIA", "Active sessions: " + list.joinToString { it.packageName }.ifEmpty { "none" })
        for (c in list) {
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(m: MediaMetadata?) = add("MEDIA", "${c.packageName} now: ${meta(m)}")
                override fun onPlaybackStateChanged(s: PlaybackState?) =
                    add("MEDIA", "${c.packageName} state=${s?.state} pos=${s?.position} actions=${s?.actions}")
            }
            c.registerCallback(cb, Handler(Looper.getMainLooper()))
            controllers.add(c to cb)
            add("MEDIA", "${c.packageName}: ${meta(c.metadata)} state=${c.playbackState?.state}")
        }
    }

    private val META_NUMBERS =
        setOf("DURATION", "YEAR", "TRACK_NUMBER", "NUM_TRACKS", "DISC_NUMBER", "BT_FOLDER_TYPE", "ADVERTISEMENT", "DOWNLOAD_STATUS")
    private val META_PICTURES = setOf("ART", "ALBUM_ART", "DISPLAY_ICON")
    private val META_RATINGS = setOf("USER_RATING", "RATING")

    private fun meta(m: MediaMetadata?): String {
        if (m == null) return "(no metadata)"
        val keys = m.keySet().sorted()
        return keys.joinToString(", ") { k ->
            // Each kind is read as what it is: asking a number for its text makes Android log a warning.
            val name = k.substringAfterLast('.')
            val v = try {
                when {
                    name in META_NUMBERS -> m.getLong(k).toString()
                    name in META_PICTURES -> if (m.getBitmap(k) != null) "<image>" else "none"
                    name in META_RATINGS -> if (m.getRating(k) != null) "<rating>" else "none"
                    else -> m.getText(k)?.toString() ?: "none"
                }
            } catch (_: Exception) {
                "?"
            }
            "$name=${Redact.text(v).take(80)}"
        }
    }

    private fun stopSessions(ctx: Context) {
        controllers.forEach { (c, cb) -> c.unregisterCallback(cb) }
        controllers.clear()
        sessions?.let { ctx.getSystemService(MediaSessionManager::class.java)?.removeOnActiveSessionsChangedListener(it) }
        sessions = null
    }

    /** Keys pressed while Imola Deck is in front (steering wheel buttons, the unit's own keys). */
    fun onKey(e: KeyEvent) {
        if (!recording || e.action != KeyEvent.ACTION_DOWN || e.repeatCount > 0) return
        add(
            "KEY",
            "${KeyEvent.keyCodeToString(
                e.keyCode,
            )} code=${e.keyCode} scan=${e.scanCode} source=0x${Integer.toHexString(e.source)} device=${e.device?.name}",
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Save

    /** What a report is built from, copied on the main thread so the slow part can run off it. */
    private class Snapshot(
        val pkgs: List<String>,
        val providers: List<String>,
        val log: List<Entry>,
        val actions: List<String>,
        val props: Map<String, String>,
        val settings: Map<String, String?>,
    )

    private fun snapshot() = Snapshot(pkgs.toList(), providers.toList(), log.map { it.copy() }, actions, props, HashMap(settingsNow))

    /** Builds the report text. Reads the health log and runs the redaction over everything: keep it off the main thread. */
    private fun render(s: Snapshot): String {
        val sb = StringBuilder()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val time = SimpleDateFormat("HH:mm:ss", Locale.US)
        sb.appendLine("Imola Deck Discover log · $stamp")
        sb.appendLine(
            "Serial number, Android ID and Bluetooth/Wi-Fi addresses are hidden; the same address keeps the same [device N] label.",
        )
        sb.appendLine(
            "Device: ${Build.MANUFACTURER} ${Build.MODEL} · ${Build.DEVICE} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
        )
        sb.appendLine("Build: ${Build.DISPLAY} · ${Build.FINGERPRINT}")
        sb.appendLine()
        sb.appendLine("== Unit apps (${s.pkgs.size}) ==")
        s.pkgs.forEach { sb.appendLine(it) }
        sb.appendLine()
        sb.appendLine("== Content providers (${s.providers.size}) ==")
        s.providers.forEach { sb.appendLine(it) }
        sb.appendLine()
        sb.appendLine("== Log (${s.log.size}) ==")
        s.log.forEach { e ->
            sb.append(time.format(Date(e.t))).append("  ").append(e.kind.padEnd(8)).append(e.text)
            if (e.count > 1) sb.append("  ×").append(e.count)
            sb.appendLine()
        }
        sb.appendLine()
        sb.appendLine("== Broadcast names listened for (${s.actions.size}) ==")
        s.actions.forEach { sb.appendLine(it) }
        sb.appendLine()
        sb.appendLine("== System properties at the end (${s.props.size}) ==")
        s.props.toSortedMap().forEach { (k, v) -> sb.appendLine("${Redact.text(k)} = ${Redact.value(k, v)}") }
        sb.appendLine()
        sb.appendLine("== Settings (${s.settings.size}) ==")
        s.settings.toSortedMap().forEach { (k, v) -> sb.appendLine("${Redact.text(k)} = ${Redact.value(k, v)}") }
        sb.appendLine()
        val health = HealthLog.lines()
        sb.appendLine(
            "== Imola Deck health: starts, crashes, freezes, errors, Android's warnings (${health.size}, oldest first, earlier sessions included) ==",
        )
        health.forEach { sb.appendLine(it) }
        CrashLog.last()?.let {
            sb.appendLine()
            sb.appendLine("== Last crash ==")
            sb.appendLine(it)
        }
        sb.appendLine()
        sb.appendLine("== Unit check ==")
        sb.appendLine(
            UnitCheck.text().ifEmpty {
                "Could not be read for this save (Settings › System › Diagnostics › Unit check shows it)."
            },
        )
        // Last pass over everything, in case an identifier turned up somewhere unexpected. Line by
        // line: Redact is shared with the health log, and one pass over the whole text would hold
        // it (and with it the main thread's next log line) for as long as the pass takes.
        return sb.lineSequence().joinToString("\n") { Redact.text(it) }
    }

    fun fileName(): String = "imoladeck-discover-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt"

    /** True while a report is being built and written. */
    var saving by mutableStateOf(false)
        private set

    /**
     * Builds the report and hands it to [write] on a background thread: a big log takes long enough
     * on these units to freeze the screen otherwise. [write] returns the line to show in [status].
     */
    private fun save(ctx: Context, write: (String) -> String) {
        // Not during a scan: it fills the app and provider lists on another thread.
        if (saving || scanning || log.isEmpty()) return
        saving = true
        show("Saving…")
        val snap = snapshot()
        val app = ctx.applicationContext
        scope.launch {
            val note = try {
                // The Unit check in the file is read now, not the one last looked at: the bar's
                // window list and the signals are only worth having as they stand at the save.
                try {
                    UnitCheck.run(app, AppRepo.last, Prefs.get(app))
                    withTimeoutOrNull(20_000L) { while (UnitCheck.running) delay(100) }
                } catch (e: Exception) {
                    HealthLog.error("Discover: unit check for the save", e)
                }
                SaveNote(true, withContext(Dispatchers.IO) { write(render(snap)) })
            } catch (e: Exception) {
                SaveNote(false, "Couldn't save: ${e.message}")
            } finally {
                saving = false
            }
            show(note.text, save = true)
            saveNote = note
        }
    }

    /** Writes to a place the person picked (a USB stick, say). */
    fun saveTo(ctx: Context, uri: Uri) {
        val resolver = ctx.applicationContext.contentResolver
        save(ctx) { text ->
            (resolver.openOutputStream(uri) ?: error("can't open that file")).use { it.write(text.toByteArray()) }
            "Saved as ${pickedName(resolver, uri)}"
        }
    }

    /** The file picker was closed without a file. */
    fun notSaved() {
        if (saving) return
        show("Not saved", save = true)
        saveNote = SaveNote(false, "Not saved")
    }

    /**
     * Saves on the unit's own storage (see [unitFolder]). [noPicker] is true when this stands in for
     * Save to USB on a unit that has no file picker, and the result says so.
     */
    fun saveToDownloads(ctx: Context, noPicker: Boolean = false) {
        val app = ctx.applicationContext
        val name = fileName()
        save(app) { text ->
            writeOnUnit(app, name, text)
            onUnitResult(app, name, noPicker)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Autosave

    /** How often a recording is copied to the unit. */
    private const val AUTOSAVE_MS = 5 * 60_000L

    /** The one autosave file, written over each time. */
    private const val AUTOSAVE_NAME = "imoladeck-discover-autosave.txt"

    private var autosaving = false

    /**
     * Copies the recording so far to [AUTOSAVE_NAME] in Imola Deck's own folder on the unit, built
     * and redacted the same way as Save on unit, but without reading the Unit check again. Skipped
     * while a copy or a save is already being written.
     */
    private fun autosave() {
        val app = appCtx ?: return
        if (!recording || autosaving || saving || log.isEmpty()) return
        autosaving = true
        val snap = snapshot()
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val dir = java.io.File(app.getExternalFilesDir(null) ?: error("no storage"), "ImolaDeck").apply { mkdirs() }
                    // Written beside it first, so a power cut in the middle leaves the last whole copy.
                    val part = java.io.File(dir, "$AUTOSAVE_NAME.part")
                    part.writeText(render(snap))
                    if (!part.renameTo(java.io.File(dir, AUTOSAVE_NAME))) error("can't replace $AUTOSAVE_NAME")
                }
            } catch (e: Exception) {
                HealthLog.error("Discover: autosave", e)
            } finally {
                autosaving = false
            }
        }
    }
}

/** How a save ended, for the message band: [ok] false when it failed or did not happen. */
class SaveNote(val ok: Boolean, val text: String)

/** Where Save on unit puts its files, as a person finds them on the unit. */
fun unitFolder(ctx: Context): String =
    if (Build.VERSION.SDK_INT >= 29) "Download/ImolaDeck" else "Android/data/${ctx.packageName}/files/ImolaDeck"

/** Writes [text] as [name] in [unitFolder]. Blocking: call it off the main thread. */
internal fun writeOnUnit(app: Context, name: String, text: String) {
    if (Build.VERSION.SDK_INT >= 29) {
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ImolaDeck")
        }
        val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: error("no uri")
        (app.contentResolver.openOutputStream(uri) ?: error("can't open the file")).use { it.write(text.toByteArray()) }
    } else {
        // Android 9 (this unit): no MediaStore Downloads. Imola Deck's own folder needs no permission.
        val dir = java.io.File(app.getExternalFilesDir(null) ?: error("no storage"), "ImolaDeck").apply { mkdirs() }
        java.io.File(dir, name).writeText(text)
    }
}

/** The line for a save on the unit: the file name first, so a narrow line cuts the folder, not the name. */
internal fun onUnitResult(ctx: Context, name: String, noPicker: Boolean): String =
    if (noPicker) "No file picker on this unit: saved on the unit as $name" else "Saved on the unit as $name, in ${unitFolder(ctx)}"

/** The name of the file the picker made, or the last part of its address when the picker gives none. */
internal fun pickedName(resolver: ContentResolver, uri: Uri): String {
    val shown = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }
    return shown?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "the file"
}
