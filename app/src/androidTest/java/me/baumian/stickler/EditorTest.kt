package me.baumian.stickler

import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.editor.*
import me.baumian.stickler.library.*
import me.baumian.stickler.media.*
import org.junit.Assert.*
import org.junit.Test

class EditorTest {
    @Test
    fun motion() {
        val source =
            webpFrames(
                InstrumentationRegistry.getInstrumentation()
                    .context
                    .assets
                    .open("motion.webp")
                    .use { it.readBytes() }
            )
        assertEquals(4, source.images.size)
        assertEquals(800, source.ms)
        assertFalse(source.images.first().sameAs(source.images.last()))
        val edit = Edit(bounce = true, reverse = true, speed = 2f)
        assertEquals(listOf(3, 2, 1, 0, 1, 2), edit.order(4))
        val encoded = edit.encode(source)
        encoded.validate()
        assertEquals(600, encoded.durationMs)
        assertEquals(6, webpFrames(encoded.bytes).images.size)
        assertEquals(1, edit.copy(extract = 1).encode(source).frames)
        val again = webpFrames(sample(1, true).bytes)
        assertEquals(2, again.images.size)
    }

    @Test
    fun edits() {
        val source = sample(2, false).preview
        val before = source.copy(source.config!!, false)
        val change =
            Edit(
                frame = Framing(x = 20f, zoom = .75f, angle = 90f, vertical = true),
                outline = 8,
                color = Color.RED,
                captions = listOf(Caption("Sticker"), Caption("Test", angle = 30f)),
            )
        val result = change.encode(Frames(listOf(source)))
        result.validate()
        assertFalse(result.preview.sameAs(source))
        assertTrue(source.sameAs(before))
    }

    @Test
    fun replacePreservesOrderAndIcon() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.stickler
        if (!app.packageName.endsWith(".checks")) return
        val store = app.packs
        check(store.all().isEmpty())
        try {
            val p =
                store.append(Pack("still", 0, emptyList()), List(3) { sample(it, false) }, false)
            store.reconcile(listOf(p), listOf(p.copy(cover = p.personal[1])))
            val old = store.get(p.id)!!
            val update = sample(8, false)
            store.replaceSticker(Sticker(old, old.personal[1]), update)
            val changed = store.get(p.id)!!
            assertEquals(changed.cover, changed.personal[1])
            assertEquals(old.personal[0], changed.personal[0])
            assertArrayEquals(update.bytes, store.file(p.id, changed.personal[1]).readBytes())
            assertFalse(store.file(p.id, old.personal[1]).exists())
            store.append(changed, listOf(sample(7, false)), false)
            assertEquals(4, store.get(p.id)!!.personal.size)
        } finally {
            store.reconcile(store.all(), emptyList())
        }
    }
}
