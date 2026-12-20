package me.baumian.stickler

import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.backup.*
import me.baumian.stickler.library.*
import me.baumian.stickler.settings.*
import java.io.*
import java.util.zip.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    @Test
    fun roundTripAndCorruption() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.stickler
        if (!app.packageName.endsWith(".checks")) return@runBlocking
        val store = app.packs
        val backup = Backup(app)
        check(store.all().isEmpty())
        val oldPrefs = app.settings.values.first()
        try {
            val prefs = PreferencesSnapshot(Theme.LIGHT, false, 7, true, "Studio")
            val one =
                store.append(Pack("still", 0, emptyList()), List(3) { sample(it, false) }, false)
            fun metadata(path: String, publisher: String): Long {
                val uri = android.net.Uri.parse("content://${store.authority}/metadata$path")
                return app.contentResolver.query(uri, null, null, null, null)!!.use {
                    assertTrue(it.moveToFirst())
                    assertEquals(publisher, it.getString(it.getColumnIndexOrThrow("sticker_pack_publisher")))
                    it.getLong(it.getColumnIndexOrThrow("image_data_version"))
                }
            }
            val version = metadata("", oldPrefs.publisher)
            app.settings.save(prefs)
            assertTrue(metadata("/${one.id}", prefs.publisher) > version)
            assertEquals(listOf(one), store.all())
            val two = customPack("Waves 👋", true)
            store.reconcile(
                listOf(one),
                listOf(one.copy(cover = one.personal[1], name = "Cats", automatic = false), two),
            )
            store.append(store.get(two.id)!!, listOf(sample(9, true)), true)
            val bytes = ByteArrayOutputStream().also { backup.write(it) }.toByteArray()
            val contents = mutableMapOf<String, ByteArray>()
            ZipInputStream(bytes.inputStream()).use { stream ->
                while (true) {
                    val entry = stream.nextEntry ?: break
                    contents[entry.name] = stream.readBytes()
                }
            }
            assertEquals(5, contents.size)
            assertFalse(contents.keys.any { it.contains("temporary") })
            fun tamper(update: (String, ByteArray) -> ByteArray): ByteArray {
                val out = ByteArrayOutputStream()
                ZipOutputStream(out).use { zip ->
                    for ((key, value) in contents) {
                        zip.putNextEntry(ZipEntry(key))
                        zip.write(update(key, value))
                        zip.closeEntry()
                    }
                }
                return out.toByteArray()
            }
            val before = store.all()
            val corrupt =
                listOf(
                    bytes.copyOf(bytes.size - 20),
                    tamper { key, data ->
                        if (key.endsWith(".json"))
                            String(data).replace("\"version\":1", "\"version\":9").toByteArray()
                        else data
                    },
                    tamper { key, data -> if (key.endsWith(".webp")) data.copyOf(14) else data },
                )
            for (bad in corrupt) {
                assertTrue(
                    runCatching { backup.restore(bad.inputStream(), RestoreMode.REPLACE) }.isFailure
                )
                assertEquals(before, store.all())
                assertEquals(prefs, app.settings.values.first())
            }
            assertEquals(0, backup.restore(bytes.inputStream(), RestoreMode.MERGE))
            assertEquals(before, store.all())
            store.edit("motion", sample(12, true), consent = true)
            app.settings.save(oldPrefs)
            assertEquals(4, backup.restore(bytes.inputStream(), RestoreMode.REPLACE))
            assertEquals(prefs, app.settings.values.first())
            val restored = store.get(one.id)!!
            assertFalse(restored.automatic)
            assertEquals("Cats", restored.name)
            assertEquals(restored.personal[1], restored.cover)
            restored.personal.forEachIndexed { index, name ->
                assertArrayEquals(
                    contents.getValue("stickers/" + one.personal[index]),
                    store.file(one.id, name).readBytes(),
                )
            }
            assertFalse(store.get(two.id)!!.published)
            assertNull(store.get("motion"))
            assertEquals(0, backup.restore(bytes.inputStream(), RestoreMode.MERGE))
            val current = store.all()
            store.reconcile(current, current.filter { it.id != two.id })
            assertEquals(1, backup.restore(bytes.inputStream(), RestoreMode.MERGE))
            assertEquals(2, store.all().size)
        } finally {
            store.reconcile(store.all(), emptyList())
            app.settings.save(oldPrefs)
        }
    }
}
