package io.github.hiruna_e46.imoladeck

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The last crash's stack trace, kept in the app's private files so Settings › System › Diagnostics
 * can show it (there's no other way to read it on the unit without adb). The health log
 * (diag/HealthLog) catches the crash and calls [record]; this keeps just the latest one.
 */
object CrashLog {
    private var file: File? = null
    private var version = "?"

    fun init(context: Context) {
        file = File(context.filesDir, "last-crash.txt")
        version = try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
        } catch (_: Exception) {
            "?"
        }
    }

    /** Called from the crash handler with an already redacted trace. */
    fun record(thread: String, trace: String) {
        val stamp = SimpleDateFormat("d MMM yyyy HH:mm:ss", Locale.ENGLISH).format(Date())
        file?.writeText("$stamp · $version · thread $thread\n$trace")
    }

    /** The last crash, or null if there hasn't been one since it was cleared. */
    fun last(): String? = file?.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun clear() {
        file?.delete()
    }
}
