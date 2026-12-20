package me.baumian.stickler.media

import android.graphics.*
import androidx.core.graphics.createBitmap
import java.io.*
import java.nio.ByteBuffer
import java.util.zip.CRC32

private val signature = 0x89504e470d0a1a0aUL.toLong()

private fun crc(tag: String, data: ByteArray) =
    CRC32()
        .apply {
            update(tag.toByteArray(Charsets.US_ASCII))
            update(data)
        }
        .value
        .toInt()

private fun DataOutputStream.pngChunk(tag: String, data: ByteArray) {
    writeInt(data.size)
    writeBytes(tag)
    write(data)
    writeInt(crc(tag, data))
}

private class Patch(val rect: Rect, val ms: Int, val dispose: Int, val blend: Int) {
    val blocks = mutableListOf<ByteArray>()
}

// The platform PNG decoder handles the pixel format and filtering. Supply one
// PNG per patch, then apply APNG offsets, blending and disposal on our canvas.
internal fun animatedPng(input: DataInputStream): Frames {
    require(input.readLong() == signature)
    var budget = 32 * 1024 * 1024
    var sequence = 0
    var expected = 0
    var width = 0
    var height = 0
    lateinit var header: ByteArray
    val palette = mutableMapOf<String, ByteArray>()
    val patches = mutableListOf<Patch>()
    var seenImage = false
    var poster = false
    var duration = 0
    while (true) {
        val size = input.readInt()
        budget -= 12
        require(size in 0..budget) { "Invalid PNG or larger than 32 MB." }
        budget -= size
        val tag = String(ByteArray(4).also { input.readFully(it) }, Charsets.US_ASCII)
        val data = ByteArray(size).also { input.readFully(it) }
        require(input.readInt() == crc(tag, data)) { "Damaged animated PNG." }
        val fields = ByteBuffer.wrap(data)
        require(width > 0 || tag == "IHDR")
        when (tag) {
            "IHDR" -> {
                require(width == 0 && size == 13)
                header = data
                width = fields.int
                height = fields.int
                require(
                    width in 1..8192 && height in 1..8192 && width.toLong() * height <= 16777216
                )
            }
            "acTL" -> {
                require(!seenImage && size == 8 && expected == 0)
                expected = fields.int
                require(expected in 1..1200)
            }
            "PLTE",
            "tRNS" -> {
                require(!seenImage && size <= 768)
                palette[tag] = data
            }
            "fcTL" -> {
                require(size == 26 && patches.size < expected && fields.int == sequence++)
                val w = fields.int
                val h = fields.int
                val x = fields.int
                val y = fields.int
                require(w in 1..width && h in 1..height && x in 0..width - w && y in 0..height - h)
                val numerator = fields.short.toInt() and 65535
                val denominator = (fields.short.toInt() and 65535).let { if (it == 0) 100 else it }
                val ms = ((1000 * numerator + denominator / 2) / denominator).coerceAtLeast(8)
                require(ms <= 10000 - duration) { "Trim this animation to ten seconds or less." }
                duration += ms
                val disposal = fields.get().toInt()
                val blend = fields.get().toInt()
                require(disposal in 0..2 && blend in 0..1)
                patches.add(Patch(Rect(x, y, x + w, y + h), ms, disposal, blend))
            }
            "IDAT" -> {
                if (!seenImage) poster = patches.isEmpty()
                seenImage = true
                if (!poster) patches.single().blocks.add(data) else require(patches.isEmpty())
            }
            "fdAT" -> {
                require(
                    seenImage &&
                        size > 4 &&
                        fields.int == sequence++ &&
                        (poster || patches.size > 1)
                )
                patches.last().blocks.add(data.copyOfRange(4, size))
            }
            "IEND" -> {
                require(size == 0)
                break
            }
            else -> require(tag.first().isLowerCase())
        }
    }
    require(patches.isNotEmpty() && patches.size == expected)
    val count = minOf(expected, 48)
    val frames = mutableListOf<Bitmap>()
    val image = createBitmap(512, 512)
    val canvas = Canvas(image)
    val scale = 512f / maxOf(width, height)
    val dx = (512 - width * scale) / 2
    val dy = (512 - height * scale) / 2
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    val clear = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    var end = 0
    for (patch in patches) {
        val r = patch.rect
        val dest =
            RectF(
                dx + r.left * scale,
                dy + r.top * scale,
                dx + r.right * scale,
                dy + r.bottom * scale,
            )
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { png ->
            png.writeLong(signature)
            ByteBuffer.wrap(header).putInt(r.width()).putInt(r.height())
            png.pngChunk("IHDR", header)
            palette.forEach { (tag, data) -> png.pngChunk(tag, data) }
            patch.blocks.forEach { png.pngChunk("IDAT", it) }
            png.pngChunk("IEND", ByteArray(0))
        }
        val bytes = out.toByteArray()
        val options =
            BitmapFactory.Options().apply {
                inSampleSize = maxOf(1, maxOf(r.width(), r.height()) / 512)
            }
        val pixels = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
        val previous = if (patch.dispose == 2) image.copy(Bitmap.Config.ARGB_8888, false) else null
        if (patch.blend == 0) canvas.drawRect(dest, clear)
        canvas.drawBitmap(pixels, null, dest, paint)
        pixels.recycle()
        end += patch.ms
        while (frames.size < count && frames.size * duration / count < end) frames.add(
            image.copy(Bitmap.Config.ARGB_8888, false)
        )
        if (patch.dispose == 1) canvas.drawRect(dest, clear)
        if (previous != null) {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            canvas.drawBitmap(previous, 0f, 0f, null)
            previous.recycle()
        }
    }
    return Frames(frames, if (count == 1) 0 else duration)
}
