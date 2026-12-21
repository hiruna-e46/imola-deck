package io.github.hiruna_e46.imoladeck.diag

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import io.github.hiruna_e46.imoladeck.CrashLog
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock

// TODO(WP4): drop the DRIVE line below together with UnitData.noteMoving, the last thing that writes it.

/**
 * Imola Deck's own health log: everything that happens inside the launcher, always on, kept on disk so
 * it survives a crash and a restart. Discover shows it live while recording and adds it to its
 * saved report; Diagnostics shows the last crash.
 *
 * What it records:
 * - START: each time the launcher's process starts (so a restart after a crash shows up).
 * - CRASH: any uncaught exception on any thread, with its stack trace.
 * - STALL: the main thread blocked for 2 s or more (the screen froze), with where it was stuck.
 * - ERROR: problems Imola Deck caught and survived (a setting it couldn't read, say).
 * - LOG:   warnings and errors Android itself wrote for Imola Deck's process (its own logcat).
 * - LIFE:  the launcher's screen being created, shown, hidden; Android running short of memory.
 * - DRIVE: the car starting to move and coming to rest, as the Settings lock sees it (the two
 *          words only: no speed, no place).
 * - SCREEN, PREF: which Imola Deck screen is showing and which setting changed, for context.
 *
 * Android 9 doesn't let an app read other apps' crashes (that needs adb), so this covers Imola Deck
 * only; Discover still logs which app is in front.
 *
 * Identifiers are hidden before anything is written (see Redact).
 */
object HealthLog {
    private const val MAX_LINES = 3000
    private val NOISE = listOf("Accessing hidden method", "Accessing hidden field", "Unknown chunk type")

    /** The file is cut back to its last [MAX_LINES] lines when it passes this size, at start and while running. */
    private const val MAX_BYTES = 512 * 1024L
    private const val STALL_MS = 2000L

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "imoladeck-health").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    /** SimpleDateFormat isn't thread-safe and lines are added from several threads: use [stamp]. */
    private val clock = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Volatile private var file: File? = null
    private var started = false

    /** Bytes written since the size was last checked. Only touched on the writer thread. */
    private var written = 0L

    private fun stamp(): String = synchronized(clock) { clock.format(Date()) }

    /** Held while the file is rewritten, so a crash arriving at that moment isn't written to the copy being replaced. */
    private val rewriting = ReentrantLock()

    /** Recent lines, newest last (also on disk). Guarded by `this`. */
    private val recent = ArrayDeque<String>()

    // The Android ID is read only so that it can be removed from anything written to a log.
    @SuppressLint("HardwareIds")
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        try {
            Redact.learn(android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ANDROID_ID))
        } catch (_: Exception) {
        }
        val f = File(app.filesDir, "health.log")
        file = f
        // Off the main thread, and ahead of every write (one writer thread, in order): trim the file
        // if it has grown too big, then load the last lines from earlier sessions.
        io.execute {
            try {
                if (f.exists()) {
                    val keep = trim(f)
                    synchronized(this) {
                        val now = recent.toList()
                        recent.clear()
                        recent.addAll((keep.takeLast(500) + now).takeLast(500))
                    }
                }
            } catch (_: Exception) {
            }
        }
        add("START", "Imola Deck ${versionOf(app)} started (process ${Process.myPid()})")
        installCrashHandler()
        watchMainThread()
        watchOwnLogcat()
        watchLifecycle(app)
    }

    /** Adds a line. Safe from any thread. */
    fun add(kind: String, text: String) {
        val line = stamp() + "  " + kind.padEnd(7) + Redact.text(text)
        synchronized(this) {
            recent.addLast(line)
            while (recent.size > 500) recent.removeFirst()
        }
        val f = file
        if (f != null) {
            io.execute {
                try {
                    f.appendText(line + "\n")
                    written += line.length + 1
                    if (written > 64 * 1024) {
                        written = 0
                        if (f.length() > MAX_BYTES) trim(f)
                    }
                } catch (_: Exception) {
                }
            }
        }
        // Live in Discover while it records. Its log lives on the main thread.
        if (Looper.myLooper() == Looper.getMainLooper()) forward(kind, text) else main.post { forward(kind, text) }
    }

    private fun forward(kind: String, text: String) {
        if (Discover.recording) Discover.add(kind, text)
    }

    /** A problem Imola Deck caught and carried on from. */
    fun error(where: String, e: Throwable) = add("ERROR", "$where: ${e.javaClass.simpleName}: ${e.message}")

    /** A changed setting. Personal text is left out. */
    fun pref(key: String, value: Any?) {
        if (!loggable(key)) return
        add("PREF", "$key = $value")
    }

    /** Cuts [f] back to its last [MAX_LINES] lines if it is over [MAX_BYTES]. Returns the lines kept. Writer thread only. */
    private fun trim(f: File): List<String> {
        rewriting.lock()
        try {
            val lines = f.readLines()
            if (f.length() <= MAX_BYTES && lines.size <= MAX_LINES) return lines
            var keep = lines.takeLast(MAX_LINES)
            // A few very long lines (stack traces) can still be too much: halve until it fits.
            while (keep.size > 100 && keep.sumOf { it.length + 1L } > MAX_BYTES) keep = keep.takeLast(keep.size / 2)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(keep.joinToString("\n", postfix = "\n"))
            if (!tmp.renameTo(f)) {
                f.writeText(keep.joinToString("\n", postfix = "\n"))
                tmp.delete()
            }
            return keep
        } finally {
            rewriting.unlock()
        }
    }

    /**
     * Everything kept, oldest first: this session and earlier ones. Reads the file, so call it off
     * the main thread.
     */
    fun lines(): List<String> {
        val f = file
        return try {
            if (f != null && f.exists()) f.readLines() else synchronized(this) { recent.toList() }
        } catch (_: Exception) {
            synchronized(this) { recent.toList() }
        }
    }

    // --- Crashes -----------------------------------------------------------------------------

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val trace = Redact.text(sw.toString()).take(12_000)
                val line = stamp() + "  " + "CRASH".padEnd(7) + "on thread ${thread.name}: " +
                    trace.lines().joinToString("\n                            ")
                // Written here and now: the process is about to end, so the background writer may not
                // get to run. Wait briefly if the file is being rewritten this instant, then write anyway.
                val got = try {
                    rewriting.tryLock(500, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    false
                }
                try {
                    file?.appendText(line + "\n")
                } finally {
                    if (got) rewriting.unlock()
                }
                CrashLog.record(thread.name, trace)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    // --- Freezes -----------------------------------------------------------------------------

    /** A watchdog thread pings the main thread every second; a ping left waiting 2 s means a freeze. */
    private fun watchMainThread() {
        val t = Thread({
            var lastReported = 0L
            while (true) {
                val posted = SystemClock.uptimeMillis()
                val done = AtomicBoolean(false)
                main.post { done.set(true) }
                try {
                    Thread.sleep(STALL_MS)
                } catch (_: InterruptedException) {
                    return@Thread
                }
                if (!done.get() && posted - lastReported > 10_000) {
                    lastReported = posted
                    val where = Looper.getMainLooper().thread.stackTrace.take(12).joinToString(" < ") {
                        "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
                    }
                    add("STALL", "Main thread blocked ${STALL_MS / 1000}+ s at $where")
                }
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }, "imoladeck-watchdog")
        t.isDaemon = true
        t.priority = Thread.MIN_PRIORITY
        t.start()
    }

    // --- Android's own messages about Imola Deck -------------------------------------------------------

    /**
     * Imola Deck's process may read its own logcat (no permission needed for its own lines). Warnings and
     * errors only, from now on, at most 20 a second so a noisy loop can't flood the log.
     */
    private fun watchOwnLogcat() {
        val t = Thread({
            try {
                val p = ProcessBuilder("logcat", "-v", "tag", "-T", "1", "--pid=${Process.myPid()}", "*:W")
                    .redirectErrorStream(true).start()
                var windowStart = SystemClock.uptimeMillis()
                var inWindow = 0
                var skipped = 0
                p.inputStream.bufferedReader().useLines { seq ->
                    for (raw in seq) {
                        val now = SystemClock.uptimeMillis()
                        if (now - windowStart > 1000) {
                            if (skipped > 0) add("LOG", "($skipped more lines skipped)")
                            windowStart = now
                            inWindow = 0
                            skipped = 0
                        }
                        if (raw.isBlank() || raw.startsWith("--------- beginning")) continue
                        // ART's hidden-API warnings ("Accessing hidden method/field") and "Unknown chunk type":
                        // dozens at every start, none of them a fault. Dropped so they don't use up the
                        // 20 lines a second.
                        if (NOISE.any { raw.contains(it) }) continue
                        if (++inWindow > 20) {
                            skipped++
                            continue
                        }
                        add("LOG", raw.take(300))
                    }
                }
            } catch (e: Exception) {
                add("ERROR", "Can't read Imola Deck's own log: ${e.message}")
            }
        }, "imoladeck-logcat")
        t.isDaemon = true
        t.priority = Thread.MIN_PRIORITY
        t.start()
    }

    // --- Lifecycle -----------------------------------------------------------------------------

    private fun watchLifecycle(app: Context) {
        val a = app as? Application ?: return
        a.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) =
                add("LIFE", "${activity.javaClass.simpleName} created" + if (savedInstanceState != null) " (restored)" else "")
            override fun onActivityStarted(activity: Activity) = add("LIFE", "${activity.javaClass.simpleName} visible")
            override fun onActivityResumed(activity: Activity) = add("LIFE", "${activity.javaClass.simpleName} in front")
            override fun onActivityPaused(activity: Activity) = add("LIFE", "${activity.javaClass.simpleName} left the front")
            override fun onActivityStopped(activity: Activity) = add("LIFE", "${activity.javaClass.simpleName} hidden")
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) = add(
                "LIFE",
                "${activity.javaClass.simpleName} destroyed" + if (activity.isChangingConfigurations) " (configuration change)" else "",
            )
        })
        a.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                trimNote(level)?.let { add("LIFE", it) }
            }
            override fun onConfigurationChanged(newConfig: Configuration) = add(
                "LIFE",
                "Configuration changed: fontScale=${newConfig.fontScale} ${newConfig.screenWidthDp}x${newConfig.screenHeightDp}dp",
            )

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = add("LIFE", "Low memory")
        })
    }

    private fun versionOf(c: Context): String = try {
        @Suppress("DEPRECATION")
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }
}

/**
 * Whether a changed setting goes into the log as a PREF line. Left out: personal text (My car's
 * lines), the app's own notes of times and of what the unit has shown, and the record of which
 * apps were opened from Imola Deck (the "app_launch…" keys behind All apps' most used): that is
 * the driver's own use of the unit, and the log ends up in saved reports.
 */
internal fun loggable(key: String): Boolean = when {
    key.startsWith("car_") || key.startsWith("last_") -> false

    key == "day_brightness" || key == "driver_seeded" -> false

    // Notes of what the unit has shown, not settings the driver changed.
    key.startsWith("seen_") || key == "signal_starts" -> false

    // Which apps were opened, and when (All apps' most used).
    key.startsWith("app_launch") -> false

    else -> true
}

/**
 * The health log's words for Android's onTrimMemory [level], or null for a level that says nothing
 * about memory. TRIM_MEMORY_UI_HIDDEN (20) only means the launcher went behind another app, which
 * happens at every app opened from it (LIFE already logs "hidden"), so it is not logged. 5, 10 and
 * 15 arrive while Imola Deck is running and Android is short of memory; 40, 60 and 80 while it is
 * in the background, the last being the one before Android closes it.
 */
internal fun trimNote(level: Int): String? = when {
    level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> null
    level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> "Android asked Imola Deck to free memory in the background (level $level)"
    level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "Android is short of memory while Imola Deck runs (level $level)"
    else -> null
}
