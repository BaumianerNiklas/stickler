package me.baumian.stickler

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.library.*
import me.baumian.stickler.media.validate
import me.baumian.stickler.media.video
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PrototypeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val packs = context.stickler.packs
    private val resolver = context.contentResolver

    private fun uri(path: String) = Uri.parse("content://${packs.authority}/$path")

    private fun count(path: String) =
        resolver.query(uri(path), null, null, null, null)!!.use { it.count }

    private fun isolated(test: () -> Unit) {
        check(packs.all().isEmpty()) { "Run on a clean emulator to protect existing packs" }
        try {
            test()
        } finally {
            packs.all().forEach { packs.edit(it.id, removeAll = true) }
        }
    }

    private fun verify(pack: Pack) {
        assertEquals(1, count("metadata/${pack.id}"))
        assertEquals(pack.assets.size, count("stickers/${pack.id}"))
        for (name in pack.assets + pack.icon) {
            val bytes =
                resolver.openInputStream(uri("stickers_asset/${pack.id}/$name"))!!.use {
                    it.readBytes()
                }
            val icon = name == pack.icon
            val limit = if (icon) 50_000 else if (pack.animated) 500_000 else 100_000
            assertTrue(bytes.size <= limit)
            val image =
                ImageDecoder.decodeDrawable(
                    ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
                )
            assertEquals(if (icon) 96 else 512, image.intrinsicWidth)
            assertEquals(image.intrinsicWidth, image.intrinsicHeight)
            assertEquals(pack.animated && !icon, image is AnimatedImageDrawable)
        }
    }

    @Test
    fun lifecycle() = isolated {
        for (id in listOf("still", "motion")) {
            val first = sample(1, id == "motion")
            assertTrue(runCatching { packs.edit(id, first) }.isFailure)
            assertEquals(0, count("metadata"))
            var version = 0L
            for (i in 1..4) {
                packs.edit(id, sample(i, id == "motion"), consent = i == 1)
                val pack = packs.all().single()
                assertEquals(maxOf(0, 3 - i), pack.missing)
                assertTrue(pack.version > version)
                version = pack.version
                verify(pack)
            }
            packs.edit(id)
            val three = packs.all().single()
            assertTrue(runCatching { packs.edit(id) }.isFailure)
            assertEquals(three, packs.all().single())
            packs.edit(id, consent = true)
            verify(packs.all().single())
            assertEquals(1, packs.all().single().missing)
            assertTrue(
                runCatching {
                        resolver
                            .openInputStream(uri("stickers_asset/$id/${three.personal.last()}"))
                            ?.close()
                    }
                    .isFailure
            )
            packs.edit(id, removeAll = true)
            assertEquals(0, count("metadata"))
        }
    }

    @Test
    fun discovery() = isolated {
        for (n in 10..11) {
            packs.fillTo(n)
            assertEquals(n, count("metadata"))
            packs.all().forEach { verify(it) }
        }
    }

    @Test
    fun fullPackAndProviderBoundaries() = isolated {
        val known = sample(5, false)
        repeat(30) { packs.edit("still", known, consent = it == 0) }
        val full = packs.all().single()
        assertEquals(30, count("stickers/still"))
        assertTrue(runCatching { packs.edit("still", known) }.isFailure)
        assertTrue(runCatching { packs.edit("motion", known, consent = true) }.isFailure)
        assertEquals(full, packs.all().single())
        for (path in
            listOf(
                "stickers_asset/still/%2E%2E%2Fsecret",
                "stickers_asset/still/temporary0.webp",
                "stickers_asset/motion/${full.icon}",
            )) {
            assertTrue(runCatching { resolver.openInputStream(uri(path))?.close() }.isFailure)
        }
    }

    @Test
    fun videos() {
        for (name in listOf("flower.mp4", "fast.mp4")) {
            val file = File(context.cacheDir, name)
            try {
                instrumentation.context.assets.open(name).use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
                val start = System.nanoTime()
                val output = video(context, Uri.fromFile(file), 0, 3000)
                val data = output.bytes
                Log.i(
                    "LabTest",
                    "$name ${data.size} bytes ${output.frames} frames ${output.durationMs} ms in ${(System.nanoTime()-start)/1000000} ms",
                )
                assertTrue(data.size <= 500000)
                val image =
                    ImageDecoder.decodeDrawable(
                        ImageDecoder.createSource(java.nio.ByteBuffer.wrap(data))
                    )
                assertTrue(image is AnimatedImageDrawable)
                assertEquals(512, image.intrinsicWidth)
                assertEquals(512, image.intrinsicHeight)
                var pos = 12
                var duration = 0
                var frames = 0
                fun read(at: Int, size: Int) =
                    (0 until size).sumOf { (data[at + it].toInt() and 255) shl (8 * it) }
                while (pos < data.size) {
                    if (String(data, pos, 4) == "ANMF") {
                        val ms = read(pos + 20, 3)
                        assertTrue(ms >= 8)
                        duration += ms
                        frames++
                    }
                    val size = read(pos + 4, 4)
                    pos += 8 + size + size % 2
                }
                assertEquals(data.size, pos)
                assertEquals(output.frames, frames)
                assertEquals(output.durationMs, duration)
                assertTrue(duration in 100..3000)
                output.validate()
            } finally {
                file.delete()
            }
        }
    }
}
