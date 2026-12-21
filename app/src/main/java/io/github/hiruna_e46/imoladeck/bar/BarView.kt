package io.github.hiruna_e46.imoladeck.bar

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.R
import io.github.hiruna_e46.imoladeck.Radios
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.ui.DATE_PATTERN
import io.github.hiruna_e46.imoladeck.ui.Glyphs
import io.github.hiruna_e46.imoladeck.ui.PathCache
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The bar itself: one flat strip, drawn by hand so that it costs almost nothing while another app
 * is running. Sizes are given for a 1024 x 600 screen and scaled to others, like the launcher.
 *
 * The clock, the date and the two status marks sit on the far side; Quick controls, Back and Home
 * sit on the driver's side. A key lights its whole 112 px width when pressed, and Quick controls
 * keeps an accent underline while its sheet is open. Its inks follow night like the launcher's (see
 * NightWatch), also while the launcher is hidden. The launcher draws the same bar at the top of its
 * own screens (ui/MenuBar.kt, in Compose); the key order, glyphs and names below are shared with it.
 */
@SuppressLint("ViewConstructor")
internal class BarView(context: Context, private val prefs: Prefs, private val onKey: (BarKey) -> Unit) : View(context) {
    private val main = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val now = Date()
    private val clock24 = SimpleDateFormat("HH:mm", Locale.ENGLISH)
    private val clock12 = SimpleDateFormat("h:mm", Locale.ENGLISH)

    /** The same wording as the date in the launcher's menu bar ("December 20, 2026"; see ui/dateText). */
    private val dateFormat = SimpleDateFormat(DATE_PATTERN, Locale.ENGLISH)
    private var dividerFade: Shader? = null
    private var dividerFor = 0f
    private var dividerInk = 0
    private val medium: Typeface? = font(context, R.font.barlow_medium)
    private val regular: Typeface? = font(context, R.font.barlow_regular)
    private val scaled = Path()
    private val matrix = android.graphics.Matrix()
    private var pressed: BarKey? = null

    /** The clock and date as last drawn, made again only when the minute (or the 12/24 h choice) changes. */
    private var textMinute = -1L
    private var text24 = false
    private var timeText = ""
    private var dateLine = ""

    init {
        // The bar is not something a screen reader should be told about, and Android then sends
        // the bar no "window came to the front" event for its own window either.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    private val tick = object : Runnable {
        override fun run() {
            // A formatter keeps the zone it was made in, so it is given the current one each minute.
            val zone = TimeZone.getDefault()
            clock24.timeZone = zone
            clock12.timeZone = zone
            dateFormat.timeZone = zone
            textMinute = -1L
            invalidate()
            main.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }

    /** What the bar shows that can change without a touch; the service redraws when this differs. */
    fun snapshot(): Any = listOf(
        Radios.wifiOn,
        Radios.bluetoothOn,
        QuickActivity.showing,
        prefs.accent.toArgb(),
        prefs.clock24,
        prefs.driverRight,
        Night.on,
        Discover.recording,
        // The minute on the clock, so a wake or a corrected clock shows within two seconds.
        System.currentTimeMillis() / 60_000L,
    )

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        main.removeCallbacks(tick)
        main.post(tick)
    }

    override fun onDetachedFromWindow() {
        main.removeCallbacks(tick)
        pressed = null
        super.onDetachedFromWindow()
    }

    /** The same parsed glyphs the launcher draws (always on the main thread, as here). */
    private fun path(d: String): Path = PathCache[d].asAndroidPath()

    /** The keys in the order they are drawn from the left. */
    private fun keys(): List<BarKey> = barKeys(prefs.driverRight)

    private fun keyW(): Float = Dims.overlayBarKeyW.value * width / 1024f
    private fun keysLeft(): Float = if (prefs.driverRight) width - keyW() * 3 else 0f

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        // Sizes are given for a 48 px bar and scaled to whatever height the unit's own status bar has.
        val s = h / 48f
        val right = prefs.driverRight

        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Palette.barBg.toArgb()
        c.drawRect(0f, 0f, w, h, paint)
        paint.color = Palette.barLine.toArgb()
        c.drawRect(0f, h - 1f, w, h, paint)

        // Keys.
        val kw = keyW()
        val x0 = keysLeft()
        val keyInk = Palette.barKey.toArgb()
        keys().forEachIndexed { i, key ->
            val left = x0 + kw * i
            if (pressed == key) {
                paint.color = Palette.barPressed.toArgb()
                c.drawRect(left, 0f, left + kw, h - 1f, paint)
            }
            if (key == BarKey.QUICK && QuickActivity.showing) {
                paint.color = prefs.accent.toArgb()
                c.drawRect(left, h - Dims.overlayBarUnderlineH.value * s, left + kw, h, paint)
            }
            glyph(c, key.glyph, left + kw / 2f, h / 2f, Dims.space28.value * s, keyInk, 2f, fill = key == BarKey.HOME)
        }

        // Clock, date, divider, status marks: out from the left edge for right-hand drive, mirrored
        // for left (the clock always nearest the edge).
        val nowMs = System.currentTimeMillis()
        val minute = nowMs / 60_000L
        if (minute != textMinute || prefs.clock24 != text24) {
            now.time = nowMs
            timeText = (if (prefs.clock24) clock24 else clock12).format(now)
            dateLine = dateFormat.format(now)
            textMinute = minute
            text24 = prefs.clock24
        }
        val dir = if (right) 1f else -1f
        // The clock, the date and the marks keep their design sizes on a taller bar (the unit's own
        // status bar can be 66 px): only the keys grow with it. Clock and date are both body (24).
        // The launcher's own scale (DesignScale): the smaller of width / 1024 and height / 600.
        val z = minOf(w / 1024f, resources.displayMetrics.heightPixels / 600f)
        val gap = Dims.space16.value * z
        // Starts at the outer edge of the first item; each item is drawn from its own near edge.
        var x = if (right) Dims.space24.value * z else w - Dims.space24.value * z
        x = drawText(c, timeText, x, dir, h, TypeScale.body.size * z, medium, Palette.barClock.toArgb(), tabular = true)
        x += dir * gap
        x = drawText(c, dateLine, x, dir, h, TypeScale.body.size * z, regular, Palette.barDate.toArgb(), tabular = false)
        if (Discover.recording) {
            // The same amber dot as in the launcher's bar while Discover records.
            x += dir * gap
            val r = Dims.space12.value / 2f * z
            paint.style = Paint.Style.FILL
            paint.color = Palette.statusWait.toArgb()
            c.drawCircle(x + dir * r, h / 2f, r, paint)
            x += dir * r * 2f
        }
        val marks = buildList {
            if (Radios.wifiOn == true) add(Glyphs.WIFI)
            if (Radios.bluetoothOn == true) add(Glyphs.BLUETOOTH)
        }
        if (marks.isNotEmpty()) {
            x += dir * gap
            val half = Dims.overlayBarDividerH.value / 2f * z
            paint.shader = divider(h, half)
            c.drawRect(x - 0.5f, h / 2f - half, x + 0.5f, h / 2f + half, paint)
            paint.shader = null
            x += dir * gap
            val size = Dims.space22.value * z
            val ink = Palette.barMark.toArgb()
            // Wi-Fi before Bluetooth, reading from the left, on either side.
            for (m in if (right) marks else marks.reversed()) {
                glyph(c, m, x + dir * size / 2f, h / 2f, size, ink, 1.8f, fill = false)
                x += dir * (size + Dims.space14.value * z)
            }
        }
    }

    /**
     * Draws [text] centred on the bar's height, from [from] outwards in direction [dir] (1 to the
     * right, -1 to the left). Returns where the text ends.
     */
    private fun drawText(
        c: Canvas,
        text: String,
        from: Float,
        dir: Float,
        h: Float,
        size: Float,
        face: Typeface?,
        ink: Int,
        tabular: Boolean,
    ): Float {
        paint.typeface = face
        paint.textSize = size
        paint.color = ink
        paint.fontFeatureSettings = if (tabular) "tnum" else null
        val tw = paint.measureText(text)
        val baseline = h / 2f - (paint.ascent() + paint.descent()) / 2f
        c.drawText(text, if (dir > 0f) from else from - tw, baseline, paint)
        return from + dir * tw
    }

    /** The divider's fade, made again only when the bar's height or the night look changes. */
    private fun divider(h: Float, half: Float): Shader {
        val peak = Palette.barDivider.toArgb()
        dividerFade?.takeIf { dividerFor == h && dividerInk == peak }?.let { return it }
        val clear = Color.Transparent.toArgb()
        val colors = intArrayOf(clear, peak, clear)
        val fade = LinearGradient(0f, h / 2f - half, 0f, h / 2f + half, colors, null, Shader.TileMode.CLAMP)
        dividerFade = fade
        dividerFor = h
        dividerInk = peak
        return fade
    }

    /** Draws a 24-grid glyph [size] px wide, centred on ([cx], [cy]). */
    private fun glyph(c: Canvas, d: String, cx: Float, cy: Float, size: Float, color: Int, stroke: Float, fill: Boolean) {
        val k = size / 24f
        matrix.reset()
        matrix.setScale(k, k)
        matrix.postTranslate(cx - size / 2f, cy - size / 2f)
        scaled.rewind()
        path(d).transform(matrix, scaled)
        paint.shader = null
        paint.color = color
        if (fill) {
            paint.style = Paint.Style.FILL
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke * k
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
        }
        c.drawPath(scaled, paint)
        paint.style = Paint.Style.FILL
    }

    private fun keyAt(x: Float): BarKey? {
        val i = ((x - keysLeft()) / keyW()).let { if (it < 0f) -1 else it.toInt() }
        return keys().getOrNull(i)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = keyAt(e.x)
                invalidate()
            }

            MotionEvent.ACTION_MOVE -> {
                // Sliding off the key lets go of it.
                if (pressed != null && keyAt(e.x) != pressed) {
                    pressed = null
                    invalidate()
                }
            }

            MotionEvent.ACTION_UP -> {
                val key = pressed
                pressed = null
                invalidate()
                if (key != null && keyAt(e.x) == key) onKey(key)
            }

            MotionEvent.ACTION_CANCEL -> {
                pressed = null
                invalidate()
            }
        }
        // The bar takes every touch on its strip, so none falls through to the status bar under it.
        return true
    }
}

/** The bar's keys in the order they are drawn from the left: Home outermost on the driver's side. */
private val KEYS_RIGHT = listOf(BarKey.QUICK, BarKey.BACK, BarKey.HOME)
private val KEYS_LEFT = listOf(BarKey.HOME, BarKey.BACK, BarKey.QUICK)

/** The keys from the left for right-hand ([driverRight]) or left-hand drive. Also used by the launcher's MenuBar. */
internal fun barKeys(driverRight: Boolean): List<BarKey> = if (driverRight) KEYS_RIGHT else KEYS_LEFT

/** The glyph each key shows (Home filled, the others drawn as lines). */
internal val BarKey.glyph: String
    get() = when (this) {
        BarKey.QUICK -> Glyphs.QUICK
        BarKey.BACK -> Glyphs.RETURN
        BarKey.HOME -> Glyphs.HOME
    }

/** What a screen reader says for each key in the launcher's MenuBar (the overlay bar is hidden from it). */
internal val BarKey.label: String
    get() = when (this) {
        BarKey.QUICK -> "Quick controls"
        BarKey.BACK -> "Back"
        BarKey.HOME -> "Home"
    }

/** One of the app's fonts, or the system's if it can't be read. */
private fun font(context: Context, id: Int): Typeface? = try {
    ResourcesCompat.getFont(context, id)
} catch (_: Exception) {
    null
}
