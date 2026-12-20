package me.baumian.stickler

import android.graphics.*
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.editor.*
import me.baumian.stickler.media.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class CutoutTest {
    @Test
    fun brushes() {
        val src =
            Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val point = listOf(Offset(40f, 40f))
        val erased = brush(null, point, 40f, false)
        val restored = brush(erased, point, 20f, true)
        assertEquals(0, masked(src, erased).getPixel(40, 40))
        assertEquals(Color.RED, masked(src, restored).getPixel(40, 40))
        assertEquals(0, masked(src, restored).getPixel(55, 40))
    }

    @Test
    fun offlineInference() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.stickler
        val samples =
            instrumentation.context.assets.list("")!!.filter {
                it in setOf("dog.jpg", "astronaut.png", "chelsea.png")
            }
        val frame = File(app.cacheDir, "cutout-input")
        try {
            for (name in samples + "flower.mp4") {
                instrumentation.context.assets.open(name).use { stream ->
                    frame.outputStream().use { stream.copyTo(it) }
                }
                val input =
                    if (name.endsWith("mp4"))
                        videoFrames(app, android.net.Uri.fromFile(frame), 0, 100).images.first()
                    else imageFrames(app, android.net.Uri.fromFile(frame)).images.first()
                val mask =
                    if (name == "astronaut.png") app.cutout.mask(input, 220, 110)
                    else app.cutout.mask(input)
                val result = masked(input, mask)
                val pixels = IntArray(512 * 512)
                result.getPixels(pixels, 0, 512, 0, 0, 512, 512)
                val n = pixels.count { Color.alpha(it) > 127 }
                Log.i("Cutout", "$name foreground $n")
                if (name in samples)
                    File(app.cacheDir, "$name.png").outputStream().use {
                        result.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                assertTrue(n in 1 until pixels.size)
                still(result).validate()
            }
        } finally {
            frame.delete()
        }
    }
}
