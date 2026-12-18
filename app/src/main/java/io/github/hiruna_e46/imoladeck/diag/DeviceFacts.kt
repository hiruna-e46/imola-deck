package io.github.hiruna_e46.imoladeck.diag

import android.app.Activity
import android.app.ActivityManager
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.Display
import androidx.profileinstaller.ProfileVerifier
import androidx.profileinstaller.ProfileVerifier.CompilationStatus as CS
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DeviceFacts {
    class Group(val title: String, val rows: List<Pair<String, String>>)

    /** Display facts are read on the caller's (main) thread, everything else on IO. */
    suspend fun collect(a: Activity): List<Group> {
        val display = displayGroup(a)
        val hwAccel = a.window.decorView.isHardwareAccelerated
        return withContext(Dispatchers.IO) {
            listOf(display, systemGroup(a), memoryGroup(a), cpuGroup(), gpuGroup(a), appGroup(a, hwAccel))
        }
    }

    // ---- Display ----------------------------------------------------------------------------

    private fun displayGroup(a: Activity): Group {
        val rows = mutableListOf<Pair<String, String>>()
        val d = currentDisplay(a)
        if (d != null) {
            val m = d.mode
            rows += "Mode" to "${m.physicalWidth}×${m.physicalHeight} @ ${f1(m.refreshRate)} Hz"
            val all = d.supportedModes
            if (all.size >
                1
            ) {
                rows += "Modes" to all.joinToString(" ") { "${it.physicalWidth}×${it.physicalHeight}@${it.refreshRate.roundToInt()}" }
            }
        }
        val dm = a.resources.displayMetrics
        val (w, h) = windowSize(a)
        rows += "Window" to "$w×$h px · ${dm.densityDpi} dpi"
        rows += "Design scale" to f2(min(w / 1024f, h / 600f)) + "× of 1024×600"
        return Group("Display", rows)
    }

    private fun currentDisplay(a: Activity): Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) a.display else legacyDisplay(a)

    @Suppress("DEPRECATION")
    private fun legacyDisplay(a: Activity): Display? = a.windowManager.defaultDisplay

    private fun windowSize(a: Activity): Pair<Int, Int> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val b = a.windowManager.currentWindowMetrics.bounds
        b.width() to b.height()
    } else {
        val dm = a.resources.displayMetrics
        dm.widthPixels to dm.heightPixels
    }

    // ---- System / thermal ---------------------------------------------------------------------

    private fun systemGroup(a: Activity): Group {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.DISPLAY}"
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE
        rows += "SoC / model" to "$soc · ${Build.MANUFACTURER} ${Build.MODEL}"
        rows += "ABI" to "${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"} · process ${if (Process.is64Bit()) "64" else "32"}-bit"
        val pm = a.getSystemService(PowerManager::class.java)
        if (pm != null) {
            val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) thermalName(pm.currentThermalStatus) else "n/a (<API 29)"
            val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val hr = pm.getThermalHeadroom(0) // NaN if unsupported or polled faster than ~1/s
                if (hr.isNaN()) "n/a" else f2(hr)
            } else {
                "n/a"
            }
            rows += "Thermal" to "$thermal · headroom $headroom · saver ${yn(pm.isPowerSaveMode)}"
        }
        val anim = Settings.Global.getFloat(a.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        rows += "Animator scale" to f2(anim)
        return Group("System", rows)
    }

    private fun thermalName(s: Int) = when (s) {
        PowerManager.THERMAL_STATUS_NONE -> "NONE"
        PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
        PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
        PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
        PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
        else -> "?$s"
    }

    // ---- Memory -------------------------------------------------------------------------------

    private fun memoryGroup(a: Activity): Group {
        val rows = mutableListOf<Pair<String, String>>()
        val am = a.getSystemService(ActivityManager::class.java)
        if (am != null) {
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            var total = "RAM ${mb(mi.totalMem)}"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) total += " (advertised ${mb(mi.advertisedMem)})"
            rows += "RAM" to "$total · free ${mb(mi.availMem)} · low at ${mb(mi.threshold)}${if (mi.lowMemory) " · LOW NOW" else ""}"
            rows += "Class" to "low-RAM ${yn(am.isLowRamDevice)} · heap ${am.memoryClass}/${am.largeMemoryClass} MB"
        }
        val d = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        fun stat(k: String) = d.getMemoryStat(k)?.toIntOrNull()?.let { (it / 1024).toString() } ?: "?"
        rows +=
            "App PSS" to
            "${d.totalPss / 1024} MB · Java ${stat(
                "summary.java-heap",
            )} · native ${stat("summary.native-heap")} · gfx ${stat("summary.graphics")} · code ${stat("summary.code")}"
        val rt = Runtime.getRuntime()
        rows += "Java heap" to "${mb(rt.totalMemory() - rt.freeMemory())} used of ${mb(rt.maxMemory())}"
        return Group("Memory", rows)
    }

    // ---- CPU ----------------------------------------------------------------------------------

    private fun cpuGroup(): Group {
        val rows = mutableListOf<Pair<String, String>>()
        val possible = line("/sys/devices/system/cpu/possible")
        rows += "Cores" to "${Runtime.getRuntime().availableProcessors()} online · possible ${possible ?: "denied"}"
        val count = possible?.substringAfter('-', "")?.toIntOrNull()?.plus(1) ?: Runtime.getRuntime().availableProcessors()
        // Group cores by max frequency (= cluster). Values in kHz.
        val clusters = LinkedHashMap<Long, MutableList<String>>()
        var denied = 0
        for (i in 0 until count.coerceAtMost(16)) {
            val base = "/sys/devices/system/cpu/cpu$i/cpufreq/"
            val max = line(base + "cpuinfo_max_freq")?.toLongOrNull()
            if (max == null) {
                denied++
                continue
            }
            val cur = line(base + "scaling_cur_freq")?.toLongOrNull()
            clusters.getOrPut(max) { mutableListOf() }.add("$i:${cur?.div(1000) ?: "?"}")
        }
        clusters.forEach { (max, cores) -> rows += "${max / 1000} MHz max" to "now ${cores.joinToString(" ")} MHz" }
        if (denied > 0) rows += "cpufreq" to "$denied core(s) offline or denied"
        line("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor")?.let { rows += "Governor" to it }
        cpuParts()?.let { rows += "Core types" to it }
        return Group("CPU", rows)
    }

    /** "4× A53" style summary from /proc/cpuinfo CPU part ids (Linux cputype.h table, partial). */
    private fun cpuParts(): String? = try {
        val parts = File("/proc/cpuinfo").readLines()
            .filter { it.startsWith("CPU part") }
            .map { it.substringAfter(':').trim().lowercase(Locale.US) }
        if (parts.isEmpty()) {
            null
        } else {
            parts.groupingBy { it }.eachCount().entries.joinToString(" + ") { (id, n) ->
                val name = when (id) {
                    "0xd03" -> "A53"
                    "0xd04" -> "A35"
                    "0xd05" -> "A55"
                    "0xd07" -> "A57"
                    "0xd08" -> "A72"
                    "0xd09" -> "A73"
                    "0xd0a" -> "A75"
                    "0xd0b" -> "A76"
                    "0xc07" -> "A7"
                    "0xc09" -> "A9"
                    "0xc0f" -> "A15"
                    else -> id
                }
                "$n× $name"
            }
        }
    } catch (_: Exception) {
        null
    }

    // ---- GPU ----------------------------------------------------------------------------------

    private fun gpuGroup(a: Activity): Group {
        val rows = mutableListOf<Pair<String, String>>()
        val gl = GpuInfo.query()
        if (gl != null) {
            rows += "Renderer" to gl.renderer
            rows += "Vendor" to gl.vendor
            rows += "GL" to gl.version
        } else {
            val es = a.getSystemService(ActivityManager::class.java)?.deviceConfigurationInfo?.glEsVersion ?: "?"
            rows += "GL" to "renderer unavailable · GLES $es"
        }
        return Group("GPU", rows)
    }

    // ---- This app -----------------------------------------------------------------------------

    private fun appGroup(a: Activity, hwAccel: Boolean): Group {
        val rows = mutableListOf<Pair<String, String>>()
        val debuggable = (a.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        rows += "Build" to "debuggable ${yn(debuggable)} · HW accel ${yn(hwAccel)}"
        rows += "Baseline profile" to compilation()
        return Group("Imola Deck", rows)
    }

    private fun compilation(): String = try {
        val s = ProfileVerifier.getCompilationStatusAsync().get(4, TimeUnit.SECONDS)
        val code = s.profileInstallResultCode
        "${codeName(
            code,
        )} ($code) · embedded ${yn(
            s.appApkHasEmbeddedProfile(),
        )} · compiled ${yn(s.isCompiledWithProfile)} · queued ${yn(s.hasProfileEnqueuedForCompilation())}"
    } catch (_: TimeoutException) {
        "not ready yet, tap Refresh"
    } catch (e: Exception) {
        "error: ${e.javaClass.simpleName}"
    }

    private fun codeName(c: Int) = when (c) {
        CS.RESULT_CODE_NO_PROFILE_INSTALLED -> "not installed"
        CS.RESULT_CODE_COMPILED_WITH_PROFILE -> "COMPILED"
        CS.RESULT_CODE_PROFILE_ENQUEUED_FOR_COMPILATION -> "queued, not compiled"
        CS.RESULT_CODE_COMPILED_WITH_PROFILE_NON_MATCHING -> "compiled (partial)"
        CS.RESULT_CODE_ERROR_PACKAGE_NAME_DOES_NOT_EXIST -> "error: package"
        CS.RESULT_CODE_ERROR_CACHE_FILE_EXISTS_BUT_CANNOT_BE_READ -> "error: cache read"
        CS.RESULT_CODE_ERROR_CANT_WRITE_PROFILE_VERIFICATION_RESULT_CACHE_FILE -> "error: cache write"
        CS.RESULT_CODE_ERROR_UNSUPPORTED_API_VERSION -> "unsupported API"
        CS.RESULT_CODE_ERROR_NO_PROFILE_EMBEDDED -> "NO PROFILE IN APK"
        else -> "code"
    }

    // ---- helpers ------------------------------------------------------------------------------

    /** First line of a sysfs/proc file, or null if missing or SELinux-denied (no crash, at most an avc log line). */
    private fun line(path: String): String? = try {
        File(path).bufferedReader().use { it.readLine()?.trim() }
    } catch (_: Exception) {
        null
    }

    private fun mb(bytes: Long) = "${bytes / (1024 * 1024)} MB"
    private fun f1(v: Float) = String.format(Locale.US, "%.1f", v)
    private fun f2(v: Float) = String.format(Locale.US, "%.2f", v)
    private fun yn(b: Boolean) = if (b) "yes" else "no"
}
