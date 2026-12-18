package io.github.hiruna_e46.imoladeck

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The owner's own car photo for the My car tile.
 *
 * Everything costly happens once, when a photo is chosen: it is decoded at a small size, a cut-out
 * (transparent PNG) is trimmed and gets its shadows drawn into the image, and the result is saved in
 * the app's private storage. The tile then only draws one small saved image, so it adds no lag.
 */
object CarPhoto {
    /** The photo as it is drawn, about 600 px wide. */
    fun file(context: Context): File = File(dir(context), "tile.png")

    /** A copy taken when the editor opens, so "Undo changes" can bring the old photo back. */
    private fun undoFile(context: Context): File = File(dir(context), "undo.png")

    private fun dir(context: Context): File = File(context.filesDir, "car").apply { mkdirs() }

    class Imported(val cutout: Boolean)

    /** Decodes, prepares and saves the photo at [uri]. Returns null if it can't be read as an image. */
    suspend fun import(context: Context, uri: Uri): Imported? = withContext(Dispatchers.Default) {
        val src = runCatching { decode(context, uri, 1400) }.getOrNull() ?: return@withContext null
        val cutout = isCutout(src)
        val out = if (cutout) prepareCutout(src) else scaleToFit(src, 900)
        val tmp = File(dir(context), "tile.tmp")
        tmp.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!tmp.renameTo(file(context))) {
            tmp.copyTo(file(context), overwrite = true)
            tmp.delete()
        }
        Imported(cutout)
    }

    /** Loads the saved photo for drawing, or null if there isn't one. */
    suspend fun load(context: Context): Bitmap? = withContext(Dispatchers.IO) {
        val f = file(context)
        if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }

    fun remove(context: Context) {
        file(context).delete()
    }

    fun snapshotForUndo(context: Context) {
        val f = file(context)
        val u = undoFile(context)
        if (f.exists()) f.copyTo(u, overwrite = true) else u.delete()
    }

    /** Puts back the photo saved by [snapshotForUndo]. */
    fun restoreUndo(context: Context) {
        val u = undoFile(context)
        if (u.exists()) u.copyTo(file(context), overwrite = true) else file(context).delete()
    }

    private fun decode(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder also applies the photo's rotation (EXIF), so phone photos come out upright.
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val k = min(1f, maxEdge.toFloat() / max(w, h))
                if (k < 1f) decoder.setTargetSize((w * k).roundToInt().coerceAtLeast(1), (h * k).roundToInt().coerceAtLeast(1))
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        return scaleToFit(bmp, maxEdge)
    }

    /** A cut-out has a transparent background: most corners clear and a fair share of clear pixels. */
    private fun isCutout(b: Bitmap): Boolean {
        if (!b.hasAlpha()) return false
        val w = b.width
        val h = b.height
        val corners = listOf(b.getPixel(0, 0), b.getPixel(w - 1, 0), b.getPixel(0, h - 1), b.getPixel(w - 1, h - 1))
        if (corners.count { Color.alpha(it) < 16 } < 3) return false
        var clear = 0
        var total = 0
        val step = max(1, min(w, h) / 60)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                if (Color.alpha(b.getPixel(x, y)) < 16) clear++
                total++
                x += step
            }
            y += step
        }
        return clear >= total * 0.08f
    }

    private fun scaleToFit(b: Bitmap, maxEdge: Int): Bitmap {
        val k = maxEdge.toFloat() / max(b.width, b.height)
        if (k >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * k).roundToInt().coerceAtLeast(1), (b.height * k).roundToInt().coerceAtLeast(1), true)
    }

    /**
     * Trims a cut-out to the car, sizes it to 600 px wide and draws in the shadows (a tight contact
     * shadow, a soft drop shadow and an oval floor shadow under the wheels).
     */
    private fun prepareCutout(src: Bitmap): Bitmap {
        val box = opaqueBounds(src) ?: Rect(0, 0, src.width, src.height)
        val trimmed = Bitmap.createBitmap(src, box.left, box.top, box.width(), box.height())
        val car = scaleToFit(trimmed, 600).let {
            // Small cut-outs are scaled up to the same width, so every photo sits the same way.
            if (it.width < 600 &&
                it.width >= it.height
            ) {
                Bitmap.createScaledBitmap(it, 600, (it.height * 600f / it.width).roundToInt(), true)
            } else {
                it
            }
        }
        // The tile shows the car about 300 dp wide, so 1 dp here is about 2 px.
        val dp = car.width / 300f
        val pad = (40 * dp).roundToInt()
        val out = Bitmap.createBitmap(car.width + pad * 2, car.height + pad * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val alpha = car.extractAlpha()

        // Floor shadow: an oval under the wheels, 68 % of the car's width.
        val fw = car.width * 0.68f
        val fh = 22 * dp
        val cx = pad + car.width / 2f
        val cy = pad + car.height - 2 * dp
        val floor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                fw / 2f,
                intArrayOf(Color.argb(191, 0, 0, 0), Color.argb(89, 0, 0, 0), Color.argb(0, 0, 0, 0)),
                floatArrayOf(0f, 0.45f, 0.72f),
                Shader.TileMode.CLAMP,
            )
        }
        c.save()
        c.scale(1f, fh / fw, cx, cy)
        c.drawCircle(cx, cy, fw / 2f, floor)
        c.restore()

        fun shadow(dy: Float, blur: Float, a: Int) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(a, 0, 0, 0)
                // BlurMaskFilter's radius is about sigma / 0.577; [blur] is given as 2 x sigma.
                if (blur > 0f) maskFilter = BlurMaskFilter(blur * dp / 2f / 0.577f, BlurMaskFilter.Blur.NORMAL)
            }
            c.drawBitmap(alpha, pad.toFloat(), pad + dy * dp, paint)
        }
        shadow(16f, 18f, 191)
        shadow(3f, 2f, 230)
        c.drawBitmap(car, pad.toFloat(), pad.toFloat(), null)

        val tight = opaqueBounds(out, 3) ?: return out
        return Bitmap.createBitmap(out, tight.left, tight.top, tight.width(), tight.height())
    }

    /** The smallest box holding every pixel more opaque than [min]. */
    private fun opaqueBounds(b: Bitmap, min: Int = 8): Rect? {
        val w = b.width
        val h = b.height
        val row = IntArray(w)
        var top = -1
        var bottom = -1
        var left = w
        var right = -1
        for (y in 0 until h) {
            b.getPixels(row, 0, w, 0, y, w, 1)
            var any = false
            for (x in 0 until w) {
                if ((row[x] ushr 24) > min) {
                    any = true
                    if (x < left) left = x
                    if (x > right) right = x
                }
            }
            if (any) {
                if (top < 0) top = y
                bottom = y
            }
        }
        if (top < 0) return null
        return Rect(left, top, right + 1, bottom + 1)
    }
}
