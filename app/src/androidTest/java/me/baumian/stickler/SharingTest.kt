package me.baumian.stickler

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.library.*
import me.baumian.stickler.sharing.*
import org.junit.Assert.*
import org.junit.Test

class SharingTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.stickler

    @Test
    fun resolvesImageVideoAndMixedShares() {
        for (action in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) {
            for (type in listOf("image/jpeg", "image/gif", "video/mp4", "*/*")) {
                val intent = Intent(action).setType(type).setPackage(app.packageName)
                assertEquals(
                    ShareActivity::class.java.name,
                    intent.resolveActivity(app.packageManager)?.className,
                )
            }
        }
        assertNull(
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .setPackage(app.packageName)
                .resolveActivity(app.packageManager)
        )
    }

    @Test
    fun streamAndClipData() {
        val a = Uri.parse("content://demo/a")
        val b = Uri.parse("content://demo/b")
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE)
        intent.clipData = ClipData.newRawUri("a", a).apply { addItem(ClipData.Item(b)) }
        assertEquals(listOf(a, b), streams(intent))
        intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(b, a, b))
        assertEquals(listOf(b, a), streams(intent))
        assertEquals(
            listOf(a),
            streams(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, a)),
        )
    }

    @Test
    fun placementAndOverflow() {
        val packs =
            listOf(
                Pack("still", 1, List(29) { "a$it" }),
                Pack("still2", 2, List(30) { "b$it" }),
                Pack("test3", 3, listOf("c")),
            )
        val plan = destinations(packs, (0..32).associateWith { it == 1 })
        assertEquals(listOf("still", "still3", "still4", "motion"), plan.map { it.pack.id })
        assertEquals(listOf(1, 30, 1, 1), plan.map { it.items.size })
        assertEquals(listOf(0, 0, 2, 2), plan.map { it.fillers })
        assertEquals("Stickler 3", plan[1].pack.name)
        assertEquals("Stickler Animated", plan.last().pack.name)
        assertEquals((0..32).toList(), plan.flatMap { it.items }.sorted())
        val newest = Pack("motion10", 3, listOf("z"))
        assertEquals(
            newest,
            destinations(listOf(newest, Pack("motion2", 1, listOf("a"))), mapOf(0 to true))
                .single()
                .pack,
        )
    }

    @Test
    fun customOverflowUsesNewDraft() {
        check(app.packageName.endsWith(".checks"))
        val store = app.packs
        check(store.all().isEmpty())
        try {
            val first = customPack("Cats", false)
            val second = customPack("Cats 2", false)
            val next = listOf(first, second).continuation(second)
            assertEquals("Cats 3", next.name)
            val stored = store.append(next, listOf(sample(1, false)), false, localOnly = true)
            assertFalse(stored.published)
            assertFalse(stored.automatic)
            assertEquals(next.name, stored.name)
        } finally {
            store.reconcile(store.all(), emptyList())
        }
    }

    @Test
    fun atomicBatch() {
        if (!app.packageName.endsWith(".checks")) return
        val store = app.packs
        check(store.all().isEmpty())
        val target = Pack("still", 0, emptyList())
        val outputs = (1..3).map { sample(it, false) }
        try {
            assertTrue(runCatching { store.append(target, outputs.take(2), false) }.isFailure)
            assertTrue(
                runCatching { store.append(target, outputs + sample(1, true), false) }.isFailure
            )
            assertTrue(store.all().isEmpty())
            assertTrue(store.file("still", "").listFiles().isNullOrEmpty())
            val stored = store.append(target, outputs, false)
            assertEquals(3, stored.personal.size)
            assertEquals(0, stored.missing)
            assertTrue(runCatching { store.append(target, outputs, true) }.isFailure)
            assertEquals(stored, store.get("still"))
        } finally {
            store.edit("still", removeAll = true)
        }
    }
}
