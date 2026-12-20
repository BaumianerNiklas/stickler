package me.baumian.stickler.media

import java.io.ByteArrayOutputStream

// WebP extended container. Each frame replaces the entire transparent canvas.
// Only accept still frames produced by our own Bitmap encoder.
internal fun ByteArrayOutputStream.little(value: Int, bytes: Int) {
    repeat(bytes) { write(value ushr (8 * it)) }
}

internal fun ByteArrayOutputStream.chunk(name: String, data: ByteArray) {
    write(name.toByteArray())
    little(data.size, 4)
    write(data)
    if (data.size % 2 != 0) write(0)
}

internal fun animation(frames: List<ByteArray>, duration: Int): ByteArray {
    require(frames.size >= 2 && duration in frames.size * 8..10_000)
    val body = ByteArrayOutputStream()
    body.write("WEBP".toByteArray())
    body.chunk("VP8X", byteArrayOf(18, 0, 0, 0, -1, 1, 0, -1, 1, 0))
    body.chunk("ANIM", ByteArray(6))
    frames.forEachIndexed { index, image ->
        val frame = ByteArrayOutputStream()
        frame.write(ByteArray(6))
        frame.little(511, 3)
        frame.little(511, 3)
        frame.little((index + 1) * duration / frames.size - index * duration / frames.size, 3)
        frame.write(2)
        var offset = 12
        while (offset + 8 <= image.size) {
            val name = String(image, offset, 4, Charsets.US_ASCII)
            val size = (0..3).sumOf { (image[offset + 4 + it].toInt() and 255) shl (8 * it) }
            val padded = size + size % 2
            if (name in listOf("VP8 ", "VP8L", "ALPH")) frame.write(image, offset, 8 + padded)
            offset += 8 + padded
        }
        check(frame.size() > 16)
        body.chunk("ANMF", frame.toByteArray())
    }
    return ByteArrayOutputStream().apply { chunk("RIFF", body.toByteArray()) }.toByteArray()
}
