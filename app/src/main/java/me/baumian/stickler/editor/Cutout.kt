package me.baumian.stickler.editor

import android.content.Context
import android.graphics.*
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import org.tensorflow.lite.Interpreter

/** MagicTouch v1 expects normalized RGB and a fourth channel marking the selected point. */
class Cutout(private val context: Context) {
    private val interpreter by lazy {
        val bytes = context.assets.open("magic_touch.tflite").use { it.readBytes() }
        val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        model.put(bytes)
        model.rewind()
        Interpreter(model, Interpreter.Options().setNumThreads(2))
    }

    @Synchronized
    fun mask(bitmap: Bitmap, x: Int = 256, y: Int = 256): Bitmap {
        require(bitmap.width == 512 && bitmap.height == 512)
        val pixels = IntArray(512 * 512)
        bitmap.getPixels(pixels, 0, 512, 0, 0, 512, 512)
        val input = ByteBuffer.allocateDirect(pixels.size * 16).order(ByteOrder.nativeOrder())
        val result = ByteBuffer.allocateDirect(pixels.size * 4).order(ByteOrder.nativeOrder())
        for ((i, pixel) in pixels.withIndex()) {
            input.putFloat(Color.red(pixel) / 255f)
            input.putFloat(Color.green(pixel) / 255f)
            input.putFloat(Color.blue(pixel) / 255f)
            input.putFloat(if (abs(i % 512 - x) <= 1 && abs(i / 512 - y) <= 1) 1f else 0f)
        }
        input.rewind()
        interpreter.run(input, result)
        result.rewind()
        val alpha = ByteArray(pixels.size)
        for (i in alpha.indices) {
            val score = result.float
            alpha[i] = (((score - .25f) * 510f).coerceIn(0f, 255f)).toInt().toByte()
        }
        return createBitmap(512, 512, Bitmap.Config.ALPHA_8).apply {
            copyPixelsFromBuffer(ByteBuffer.wrap(alpha))
        }
    }
}

fun masked(original: Bitmap, mask: Bitmap): Bitmap {
    val alpha = ByteArray(mask.byteCount)
    mask.copyPixelsToBuffer(ByteBuffer.wrap(alpha))
    val pixels = IntArray(512 * 512)
    original.getPixels(pixels, 0, 512, 0, 0, 512, 512)
    for (i in pixels.indices) {
        val a = Color.alpha(pixels[i]) * (alpha[i].toInt() and 255) / 255
        pixels[i] = (pixels[i] and 0xffffff) or (a shl 24)
    }
    return Bitmap.createBitmap(pixels, 512, 512, Bitmap.Config.ARGB_8888)
}

fun brush(
    mask: Bitmap?,
    points: List<androidx.compose.ui.geometry.Offset>,
    width: Float,
    restore: Boolean,
): Bitmap {
    val result =
        mask?.copy(Bitmap.Config.ALPHA_8, true)
            ?: createBitmap(512, 512, Bitmap.Config.ALPHA_8).apply {
                eraseColor(Color.WHITE)
            }
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            if (!restore) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
    val canvas = Canvas(result)
    val first = points.first()
    canvas.drawCircle(first.x, first.y, width / 2, paint)
    points.zipWithNext().forEach { (a, b) -> canvas.drawLine(a.x, a.y, b.x, b.y, paint) }
    return result
}
