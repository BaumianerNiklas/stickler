package me.baumian.stickler

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.library.*
import me.baumian.stickler.media.*
import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    @Test
    fun failedWriteLeavesLibraryIntact() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.stickler
        check(app.packageName.endsWith(".checks"))
        val store = app.packs
        check(store.all().isEmpty())
        try {
            val pack =
                store.append(Pack("still", 0, emptyList()), List(3) { sample(it, false) }, false)
            val added = List(2) { java.util.UUID.randomUUID().toString() + ".webp" }
            val failure = runCatching {
                store.reconcile(
                    listOf(pack),
                    listOf(pack.copy(personal = pack.personal + added)),
                    load = { name ->
                        if (name == added.last())
                            throw java.io.IOException("No space left on device")
                        sample(7, false).bytes
                    },
                )
            }
            assertTrue(failure.exceptionOrNull() is java.io.IOException)
            assertEquals(listOf(pack), store.all())
            assertFalse(store.file(pack.id, added.first()).exists())
            assertFalse(store.file(pack.id, added.first().replace(".webp", ".png")).exists())
            assertTrue(pack.personal.all { store.file(pack.id, it).isFile })
        } finally {
            store.reconcile(store.all(), emptyList())
        }
    }

    @Test
    fun mascotVariants() {
        for (animated in listOf(false, true)) {
            val a = sample(-1, animated)
            val b = sample(-2, animated)
            a.validate()
            b.validate()
            assertEquals(animated, a.frames > 1)
            assertFalse(a.bytes.contentEquals(b.bytes))
        }
    }

    @Test
    fun organize() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.stickler
        check(app.packageName.endsWith(".checks"))
        val store = app.packs
        check(store.all().isEmpty())
        fun exposed() =
            app.contentResolver
                .query(Uri.parse("content://${store.authority}/metadata"), null, null, null, null)!!
                .use { it.count }
        try {
            val first =
                store.append(Pack("still", 0, emptyList()), List(3) { sample(it, false) }, false)
            val draft = customPack("Cats", false)
            store.reconcile(store.all(), listOf(first, draft))
            assertEquals(1, exposed())
            val names = setOf(first.personal.first())
            val moved = store.all().move(names, draft)
            assertTrue(
                runCatching { store.reconcile(store.all(), moved) }.exceptionOrNull()
                    is TemporaryNeeded
            )
            assertEquals(first, store.get("still"))
            store.reconcile(store.all(), moved, true)
            assertEquals(1, exposed())
            val actual = store.get(draft.id)!!
            assertTrue(store.file(draft.id, actual.personal.first()).exists())
            val base = store.get("still")!!
            store.reconcile(
                store.all(),
                listOf(
                    base.copy(
                        cover = base.personal.last(),
                        automatic = false,
                        personal = base.personal.reversed(),
                    ),
                    actual.copy(published = true),
                ),
                true,
            )
            assertEquals(2, exposed())
            assertEquals("still2", destinations(store.all(), mapOf(0 to false)).single().pack.id)
            assertEquals(base.personal.reversed(), store.get("still")!!.personal)
            store.reconcile(store.all(), store.all().redistribute(store.get(draft.id)!!))
            assertEquals(first.personal.toSet(), store.all().flatMap { it.personal }.toSet())
        } finally {
            store.reconcile(store.all(), emptyList())
        }
    }
}
