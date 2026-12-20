package me.baumian.stickler.media

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class StickerLimits(
    val side: Int = 512,
    val stillBytes: Int = 100_000,
    val animationBytes: Int = 500_000,
    val minimumFrameMs: Int = 8,
    val maximumDurationMs: Int = 10_000,
)

internal val limits = StickerLimits()

// Inspect the exact bytes that will be served, independently of encoder bookkeeping.
internal fun inspect(bytes: ByteArray, policy: StickerLimits = limits): Pair<Int, Int> {
    require(bytes.size in 20..policy.animationBytes)
    val input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    fun tag() = String(ByteArray(4).also { input.get(it) }, Charsets.US_ASCII)
    require(tag() == "RIFF" && input.int == bytes.size - 8 && tag() == "WEBP")
    var frames = 0
    var duration = 0
    while (input.hasRemaining()) {
        require(input.remaining() >= 8)
        val type = tag()
        val size = input.int
        require(size in 0..input.remaining())
        val start = input.position()
        if (type == "ANMF") {
            require(size >= 16)
            val ms = input.getInt(start + 12) and 0xffffff
            require(ms in policy.minimumFrameMs..(policy.maximumDurationMs - duration))
            duration += ms
            frames++
        }
        input.position(start + size + size % 2)
    }
    require(frames != 1)
    if (frames == 0) require(bytes.size <= policy.stillBytes)
    val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
    require(info.outWidth == policy.side && info.outHeight == policy.side)
    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
    require((drawable is AnimatedImageDrawable) == (frames > 0))
    return maxOf(frames, 1) to duration
}

fun Output.validate() {
    require(inspect(bytes) == (frames to durationMs)) { "Invalid WebP timing" }
}
