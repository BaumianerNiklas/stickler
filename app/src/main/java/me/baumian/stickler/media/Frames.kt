package me.baumian.stickler.media

import android.graphics.*
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream

data class Frames(val images: List<Bitmap>, val ms: Int = 0) {
    fun encode(): Output = if (images.size == 1) still(images.first()) else loop(images, ms)
}

// ANMF stores a sub-rectangle with its own VP8/VP8L payload. Decode each patch with
// the platform codec, composite it at its offset, then apply disposal for the next frame.
fun webpFrames(bytes: ByteArray): Frames {
    fun read(at: Int, n: Int = 3) =
        (0 until n).sumOf { (bytes[at + it].toInt() and 255) shl (8 * it) }
    fun tag(at: Int) = String(bytes, at, 4, Charsets.US_ASCII)
    require(bytes.size >= 20 && tag(0) == "RIFF" && tag(8) == "WEBP")
    var pos = 12
    var duration = 0
    var w = 0
    var h = 0
    val offsets = mutableListOf<Int>()
    while (pos < bytes.size) {
        require(bytes.size - pos >= 8)
        val len = read(pos + 4, 4)
        require(len in 0..(bytes.size - pos - 8))
        when (tag(pos)) {
            "VP8X" -> {
                require(len >= 10)
                w = read(pos + 12) + 1
                h = read(pos + 15) + 1
            }
            "ANMF" -> {
                require(len >= 24 && offsets.size < 1200)
                duration += read(pos + 20).coerceAtLeast(8)
                require(duration <= 10000) { "Trim this animation to ten seconds or less." }
                offsets.add(pos)
            }
        }
        pos += 8 + len + len % 2
    }
    if (offsets.isEmpty())
        return Frames(
            listOf(fit(requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))))
        )
    require(w in 1..8192 && h in 1..8192 && w.toLong() * h <= 16_777_216)
    val canvasImage = createBitmap(512, 512)
    val canvas = Canvas(canvasImage)
    val scale = 512f / maxOf(w, h)
    canvas.translate((512 - w * scale) / 2, (512 - h * scale) / 2)
    canvas.scale(scale, scale)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    val clear = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    val count = offsets.size.coerceAtMost(48)
    val frames = mutableListOf<Bitmap>()
    var end = 0
    for (offset in offsets) {
        val x = read(offset + 8) * 2
        val y = read(offset + 11) * 2
        val width = read(offset + 14) + 1
        val height = read(offset + 17) + 1
        require(x + width <= w && y + height <= h)
        val flags = read(offset + 23, 1)
        val size = read(offset + 4, 4) - 16
        val payload =
            ByteArrayOutputStream().apply {
                write("WEBP".toByteArray())
                if (tag(offset + 24) == "ALPH") {
                    val header =
                        ByteArrayOutputStream().apply {
                            little(16, 4)
                            little(width - 1, 3)
                            little(height - 1, 3)
                        }
                    chunk("VP8X", header.toByteArray())
                }
                write(bytes, offset + 24, size)
            }
        val data =
            ByteArrayOutputStream().apply { chunk("RIFF", payload.toByteArray()) }.toByteArray()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        require(bounds.outWidth == width && bounds.outHeight == height)
        val patch = requireNotNull(BitmapFactory.decodeByteArray(data, 0, data.size))
        val rect = RectF(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat())
        if (flags and 2 != 0) canvas.drawRect(rect, clear)
        canvas.drawBitmap(patch, null, rect, paint)
        patch.recycle()
        end += read(offset + 20).coerceAtLeast(8)
        while (frames.size < count && frames.size * duration / count < end) frames.add(
            canvasImage.copy(Bitmap.Config.ARGB_8888, false)
        )
        if (flags and 1 != 0) canvas.drawRect(rect, clear)
    }
    return Frames(frames, duration)
}
