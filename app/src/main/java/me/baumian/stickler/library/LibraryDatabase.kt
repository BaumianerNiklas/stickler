package me.baumian.stickler.library

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "packs")
data class PackRow(
    @PrimaryKey val id: String,
    val name: String,
    val animated: Boolean,
    val version: Long,
    @ColumnInfo(defaultValue = "1") val automatic: Boolean,
    @ColumnInfo(defaultValue = "1") val published: Boolean,
    val cover: String?,
)

@Entity(
    tableName = "stickers",
    foreignKeys =
        [
            ForeignKey(
                entity = PackRow::class,
                parentColumns = ["id"],
                childColumns = ["packId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
    indices = [Index(value = ["packId", "position"], unique = true)],
)
data class StickerRow(@PrimaryKey val filename: String, val packId: String, val position: Int)

data class Contents(
    @Embedded val pack: PackRow,
    @Relation(parentColumn = "id", entityColumn = "packId") val stickers: List<StickerRow>,
) {
    fun snapshot() =
        Pack(
            pack.id,
            pack.version,
            stickers.sortedBy { it.position }.map { it.filename },
            pack.animated,
            pack.name,
            pack.automatic,
            pack.published,
            pack.cover,
        )
}

@Dao
interface LibraryDao {
    @Transaction @Query("SELECT * FROM packs ORDER BY id") fun read(): List<Contents>

    @Transaction @Query("SELECT * FROM packs ORDER BY id") fun observe(): Flow<List<Contents>>

    @Transaction @Query("SELECT * FROM packs WHERE id = :id") fun find(id: String): Contents?

    @Upsert fun save(row: PackRow)

    @Insert fun insert(stickers: List<StickerRow>)

    @Query("DELETE FROM stickers WHERE packId = :id") fun clearMembers(id: String)

    @Query("DELETE FROM packs WHERE id = :id") fun delete(id: String)

    @Transaction
    fun replace(pack: Pack) {

        save(
            PackRow(
                pack.id,
                pack.name,
                pack.animated,
                pack.version,
                pack.automatic,
                pack.published,
                pack.cover,
            )
        )
        clearMembers(pack.id)
        insert(pack.personal.mapIndexed { index, name -> StickerRow(name, pack.id, index) })
    }
}

@Database(entities = [PackRow::class, StickerRow::class], version = 2, exportSchema = true)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    companion object {
        fun open(context: Context, name: String = "library.db"): LibraryDatabase {
            val db =
                Room.databaseBuilder(context, LibraryDatabase::class.java, name)
                    .addMigrations(
                        object : Migration(1, 2) {
                            override fun migrate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    "ALTER TABLE packs ADD COLUMN automatic INTEGER NOT NULL DEFAULT 1"
                                )
                                db.execSQL(
                                    "ALTER TABLE packs ADD COLUMN published INTEGER NOT NULL DEFAULT 1"
                                )
                                db.execSQL("ALTER TABLE packs ADD COLUMN cover TEXT")
                                db.execSQL("UPDATE packs SET automatic=0 WHERE id LIKE 'test%'")
                            }
                        }
                    )
                    .build()
            // Import the original lab index in place. A retry after a crash is idempotent.
            val legacy = context.getSharedPreferences("lab", Context.MODE_PRIVATE)
            val rows = legacy.all
            if (rows.isNotEmpty()) {
                db.runInTransaction {
                    for ((id, value) in rows) {
                        val fields = (value as String).split(',')
                        require(validLabId(id) && fields.size > 1)
                        require(fields.drop(1).all { it.matches(Regex("[a-f0-9-]{36}\\.webp")) })
                        if (db.library().find(id) == null)
                            db.library().replace(Pack(id, fields.first().toLong(), fields.drop(1)))
                    }
                }
                // KTX edit discards the commit result. Fail if migration cleanup was not persisted.
                @Suppress("UseKtx")
                check(legacy.edit().clear().commit())
            }
            return db
        }
    }
}
