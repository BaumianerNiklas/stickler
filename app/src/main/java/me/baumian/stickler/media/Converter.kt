package me.baumian.stickler.media

import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.*

data class Output(val bytes: ByteArray, val preview: Bitmap, val frames: Int, val durationMs: Int)

internal fun fit(image: Bitmap): Bitmap {
    val result = createBitmap(512, 512)
    val scale = 512f / max(image.width, image.height)
    val x = (512 - image.width * scale) / 2
    val y = (512 - image.height * scale) / 2
    Canvas(result)
        .drawBitmap(image, null, RectF(x, y, 512 - x, 512 - y), Paint(Paint.FILTER_BITMAP_FLAG))
    return result
}

@Suppress("DEPRECATION")
private fun Bitmap.webp(quality: Int) =
    ByteArrayOutputStream()
        .also { check(compress(Bitmap.CompressFormat.WEBP, quality, it)) }
        .toByteArray()

fun still(bitmap: Bitmap): Output {
    val image = fit(bitmap)
    for (q in listOf(94, 80, 65, 45, 25, 10, 1)) {
        val bytes = image.webp(q)
        if (bytes.size <= limits.stillBytes) return Output(bytes, image, 1, 0)
    }
    error("Image exceeds 100 KB")
}

fun loop(images: List<Bitmap>, ms: Int): Output {
    for ((step, quality) in listOf(1 to 80, 1 to 50, 2 to 45, 3 to 35, 4 to 18, 6 to 10)) {
        val selected = images.indices.step(step).map { images[it] }
        if (selected.size < 2) break
        val frames = mutableListOf<ByteArray>()
        var size = 0
        for (frame in selected) {
            val bytes = frame.webp(quality)
            size += bytes.size
            if (size > limits.animationBytes) break
            frames.add(bytes)
        }
        if (frames.size == selected.size) {
            val result = animation(frames, ms)
            if (result.size <= limits.animationBytes)
                return Output(result, images.first(), frames.size, ms)
        }
    }
    error("Over 500 KB. Try a shorter selection.")
}

fun video(context: Context, uri: Uri, startMs: Long, lengthMs: Int): Output =
    videoFrames(context, uri, startMs, lengthMs).encode()

fun videoFrames(
    context: Context,
    uri: Uri,
    startMs: Long,
    lengthMs: Int,
    checkActive: () -> Unit = {},
): Frames {
    require(startMs >= 0 && lengthMs in 100..10000)
    val reader = MediaMetadataRetriever()
    try {
        reader.setDataSource(context, uri)
        val total = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        require(startMs <= total - 100) { "Start outside clip" }
        val ms = min(lengthMs.toLong(), total - startMs).toInt()
        val count = (ms * 10 / 1000).coerceIn(2, 48)
        val images =
            List(count) { i ->
                checkActive()
                val timeUs = startMs * 1000 + i * ms * 1000L / count
                val frame =
                    reader.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        512,
                        512,
                    ) ?: error("Cannot decode frame at ${timeUs / 1000} ms")
                fit(frame).also { frame.recycle() }
            }
        return Frames(images, ms)
    } finally {
        reader.release()
    }
}
