package me.baumian.stickler

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import me.baumian.stickler.library.LibraryDatabase
import org.junit.Assert.*
import org.junit.Test

class MigrationTest {
    @Test
    fun upgradeVersionOneWithExistingMembers() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.stickler
        check(app.packageName.endsWith(".checks"))
        val name = "upgrade-test.db"
        try {
            app.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                db.execSQL(
                    "CREATE TABLE packs (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, animated INTEGER NOT NULL, version INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE stickers (filename TEXT NOT NULL PRIMARY KEY, packId TEXT NOT NULL, position INTEGER NOT NULL, FOREIGN KEY(packId) REFERENCES packs(id) ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX index_stickers_packId_position ON stickers(packId,position)"
                )
                db.execSQL("INSERT INTO packs VALUES ('still','Original',0,7),('test1','Lab',0,8)")
                db.execSQL("INSERT INTO stickers VALUES ('b.webp','still',1),('a.webp','still',0)")
                db.version = 1
            }
            val migrated = LibraryDatabase.open(app, name)
            try {
                val rows = migrated.library().read().associate { it.pack.id to it.snapshot() }
                val original = rows.getValue("still")
                assertEquals("Original", original.name)
                assertEquals(listOf("a.webp", "b.webp"), original.personal)
                assertTrue(original.automatic && original.published)
                assertNull(original.cover)
                assertFalse(rows.getValue("test1").automatic)
            } finally {
                migrated.close()
            }
        } finally {
            app.deleteDatabase(name)
        }
    }
}
