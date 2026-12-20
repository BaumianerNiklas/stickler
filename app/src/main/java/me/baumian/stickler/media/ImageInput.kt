package me.baumian.stickler.media

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.graphics.createBitmap
import java.io.DataInputStream
import java.nio.ByteBuffer
import kotlin.math.max

// PNG animation control must precede the first image data chunk. Avoid silently
// importing just the poster frame on decoders that do not support APNG.
private fun animated(stream: DataInputStream): Boolean {
    stream.readLong()
    while (true) {
        val length = stream.readInt()
        require(length >= 0)
        when (stream.readInt()) {
            0x49444154 -> return false // IDAT
            0x6163544c -> return true
        }
        var left = length.toLong() + 4
        while (left > 0) {
            val n = stream.skip(left)
            require(n > 0)
            left -= n
        }
    }
}

private fun compatibleWebP(stream: DataInputStream): Output? {
    val data = ByteArray(limits.animationBytes + 1)
    var used = 0
    while (used < data.size) {
        val n = stream.read(data, used, data.size - used)
        if (n <= 0) break
        used += n
    }
    if (used > limits.animationBytes) return null
    val bytes = data.copyOf(used)
    val (count, duration) = runCatching { inspect(bytes) }.getOrNull() ?: return null
    val first =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { d, _, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    return Output(bytes, first, count, duration)
}

@Suppress("DEPRECATION")
private fun gif(stream: DataInputStream): Frames {
    val movie = Movie.decodeStream(stream) ?: error("Cannot decode GIF")
    val duration = movie.duration()
    require(duration in 16..limits.maximumDurationMs) { "Select a GIF up to ten seconds long" }
    val count = (duration / 100).coerceIn(2, 48)
    val scale = 512f / max(movie.width(), movie.height())
    return Frames(
        List(count) { index ->
            movie.setTime(duration * index / count)
            createBitmap(512, 512).also { frame ->
                val canvas = Canvas(frame)
                canvas.translate(
                    (512 - movie.width() * scale) / 2,
                    (512 - movie.height() * scale) / 2,
                )
                canvas.scale(scale, scale)
                movie.draw(canvas, 0f, 0f)
            }
        },
        duration,
    )
}

fun photo(context: Context, uri: Uri): Output {
    DataInputStream(requireNotNull(context.contentResolver.openInputStream(uri)).buffered()).use {
        stream ->
        stream.mark(12)
        if (stream.readInt() == 0x52494646) {
            stream.reset()
            compatibleWebP(stream)?.let {
                return it
            }
        }
    }
    return imageFrames(context, uri).encode()
}

fun imageFrames(context: Context, uri: Uri): Frames {
    val resolver = context.contentResolver
    DataInputStream(requireNotNull(resolver.openInputStream(uri)).buffered()).use { stream ->
        stream.mark(12)
        val magic = stream.readInt()
        stream.reset()
        when (magic) {
            0x52494646 -> {
                val buffer = java.io.ByteArrayOutputStream()
                val block = ByteArray(8192)
                while (true) {
                    val n = stream.read(block)
                    if (n < 0) break
                    require(buffer.size() + n <= 32 * 1024 * 1024) { "WebP exceeds 32 MB" }
                    buffer.write(block, 0, n)
                }
                return webpFrames(buffer.toByteArray())
            }
            0x89504e47.toInt() ->
                if (animated(stream)) {
                    return DataInputStream(requireNotNull(resolver.openInputStream(uri)).buffered())
                        .use(::animatedPng)
                }
            0x47494638 -> return gif(stream)
        }
    }
    val bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            require(!info.isAnimated) { "Animated format unavailable" }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(max(1, max(info.size.width, info.size.height) / 512))
        }
    return Frames(listOf(fit(bitmap)))
}
