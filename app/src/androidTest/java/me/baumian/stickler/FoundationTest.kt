package me.baumian.stickler

import android.net.Uri
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.library.*
import me.baumian.stickler.media.*
import me.baumian.stickler.settings.Theme
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FoundationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.stickler

    private fun fromImage(bytes: ByteArray): Output {
        val temp = File.createTempFile("source", ".img", app.cacheDir)
        try {
            temp.writeBytes(bytes)
            return photo(app, Uri.fromFile(temp))
        } finally {
            temp.delete()
        }
    }

    private fun fixture(name: String) =
        instrumentation.context.assets.open(name).use { it.readBytes() }

    @Test
    fun images() {
        for (name in
            listOf(
                "still.png",
                "still.jpg",
                "still.heic",
                "still.avif",
                "still.bmp",
                "wide.png",
                "motion.gif",
                "large.gif",
            )) {
            val result = fromImage(fixture(name))
            result.validate()
            Log.i(
                "Foundation",
                "$name ${result.bytes.size} B, ${result.frames} frames, ${result.durationMs} ms",
            )
            if (name.endsWith(".gif")) {
                assertTrue(result.frames > 1)
                assertEquals(800, result.durationMs)
            } else assertEquals(1, result.frames)
            if (name == "wide.png") {
                assertEquals(0, result.preview.getPixel(256, 0))
                assertEquals(android.graphics.Color.RED, result.preview.getPixel(256, 256))
            }
        }
    }

    @Test
    fun animatedPngAndCorruption() {
        val bytes = fixture("motion.png")
        val output = fromImage(bytes)
        output.validate()
        assertEquals(4, output.frames)
        assertEquals(800, output.durationMs)
        bytes[bytes.size / 2] = bytes[bytes.size / 2].inc()
        assertTrue(runCatching { fromImage(bytes) }.isFailure)
        assertTrue(runCatching { fromImage(byteArrayOf(1, 2, 3, 4)) }.isFailure)
    }

    @Test
    fun compatibleWebpAndCorruption() {
        for (animated in listOf(false, true)) {
            val result = sample(4, animated)
            val copy = fromImage(result.bytes)
            assertArrayEquals(result.bytes, copy.bytes)
            assertEquals(result.frames, copy.frames)
            assertTrue(
                runCatching {
                        result.copy(bytes = result.bytes.dropLast(1).toByteArray()).validate()
                    }
                    .isFailure
            )
            assertTrue(runCatching { result.copy(durationMs = 1).validate() }.isFailure)
        }
    }

    @Test
    fun cancelBetweenVideoFrames() {
        val file = File(app.cacheDir, "cancel.mov")
        try {
            file.writeBytes(fixture("sample.mov"))
            var calls = 0
            val result = runCatching {
                videoFrames(app, Uri.fromFile(file), 0, 600) {
                    if (++calls == 2) throw kotlinx.coroutines.CancellationException()
                }
            }
            assertTrue(result.exceptionOrNull() is kotlinx.coroutines.CancellationException)
            assertEquals(2, calls)
        } finally {
            file.delete()
        }
    }

    @Test
    fun videoContainers() {
        for (name in listOf("sample.mov", "sample.mkv", "sample.webm")) {
            val file = File(app.cacheDir, name)
            try {
                file.writeBytes(fixture(name))
                val output = video(app, Uri.fromFile(file), 100, 600)
                output.validate()
                assertEquals(600, output.durationMs)
                Log.i("Foundation", "$name ${output.bytes.size} B, ${output.frames} frames")
            } finally {
                file.delete()
            }
        }
    }

    @Test
    fun rollbackAndConcurrentWrites() {
        if (!app.packageName.endsWith(".checks")) return
        val store = app.packs
        check(store.all().isEmpty())
        try {
            val result = sample(1, false)
            assertTrue(
                runCatching {
                        store.edit("still", result.copy(bytes = byteArrayOf()), consent = true)
                    }
                    .isFailure
            )
            assertTrue(store.all().isEmpty())
            assertTrue(store.file("still", "").listFiles().isNullOrEmpty())
            runBlocking {
                kotlinx.coroutines.coroutineScope {
                    repeat(5) { number ->
                        launch(kotlinx.coroutines.Dispatchers.IO) {
                            store.edit("still", sample(number, false), consent = true)
                        }
                    }
                }
            }
            val pack = store.all().single()
            assertEquals(5, pack.personal.distinct().size)
            assertFalse(store.file("still", "temporary0.webp").exists())
            assertTrue(pack.personal.all { store.file(pack.id, it).isFile })
        } finally {
            store.edit("still", removeAll = true)
        }
    }

    // Invoked twice by the device script, with a process stop and cache clear between runs.
    @Test
    fun restart() {
        val phase = InstrumentationRegistry.getArguments().getString("phase") ?: return
        check(app.packageName.endsWith(".checks"))
        val store = app.packs
        if (phase == "seed") {
            // Recreate the milestone 0 index before the first database access.
            val names = List(3) { "${java.util.UUID.randomUUID()}.webp" }
            val legacy = app.getSharedPreferences("lab", android.content.Context.MODE_PRIVATE)
            store.file("still", "").mkdirs()
            names.forEachIndexed { index, name ->
                val result = sample(index, false)
                store.file("still", name).writeBytes(result.bytes)
                store.file("still", name.removeSuffix(".webp") + ".png").outputStream().use {
                    android.graphics.Bitmap.createScaledBitmap(result.preview, 96, 96, true)
                        .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            check(legacy.edit().putString("still", "1500," + names.joinToString(",")).commit())
            assertEquals(Pack("still", 1500, names), store.all().single())
            assertTrue(legacy.all.isEmpty())
            store.edit("motion", fromImage(fixture("motion.gif")), consent = true)
            runBlocking { app.settings.setTheme(Theme.DARK) }
            File(app.cacheDir, "sentinel").writeText("clear me")
        } else {
            check(phase == "verify")
            assertFalse(File(app.cacheDir, "sentinel").exists())
            assertEquals(Theme.DARK, runBlocking { app.settings.theme.first() })
        }
        assertEquals(2, store.all().size)
        val digest = MessageDigest.getInstance("SHA-256")
        for (pack in store.all()) {
            digest.update(pack.toString().toByteArray())
            for (name in pack.assets + pack.icon) {
                val uri = Uri.parse("content://${store.authority}/stickers_asset/${pack.id}/$name")
                val bytes = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                assertNotNull(android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                digest.update(bytes)
            }
        }
        val hash = digest.digest()
        val expected = File(app.filesDir, "restart.sha256")
        if (phase == "seed") expected.writeBytes(hash)
        else assertArrayEquals(expected.readBytes(), hash)
    }
}
