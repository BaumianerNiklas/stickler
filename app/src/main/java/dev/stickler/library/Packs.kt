package dev.stickler.library

import android.content.Context
import android.graphics.*
import android.net.Uri
import dev.stickler.media.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.*

data class Pack(
    val id: String,
    val version: Long,
    val personal: List<String>,
    val animated: Boolean = id.startsWith("motion"),
    val name: String = packName(id),
) {
    val missing
        get() = (3 - personal.size).coerceAtLeast(0)

    val assets
        get() = personal + List(missing) { "temporary$it.webp" }

    val icon
        get() = personal.first().removeSuffix(".webp") + ".png"
}

fun sample(number: Int, animated: Boolean): Output {
    fun badge(offset: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val canvas = Canvas(bitmap)
        paint.color =
            Color.HSVToColor(floatArrayOf(((number * 83 % 360 + 360) % 360).toFloat(), .72f, .72f))
        canvas.drawCircle(256f, 256f + offset, 190f, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 120f
        canvas.drawText(if (number < 0) "T${-number}" else "$number", 256f, 295f + offset, paint)
        return bitmap
    }
    return if (animated) loop(listOf(badge(-32f), badge(32f)), 800) else still(badge(0f))
}

internal fun validLabId(id: String) =
    automaticNumber(id) != null || id.matches(Regex("test([1-9]|10|11)"))

class Packs(private val app: Context, database: Lazy<LibraryDatabase>) {
    private val db by database
    val authority = app.packageName + ".stickers"

    fun file(id: String, name: String) = File(File(app.filesDir, id), name)

    fun all() = db.library().read().map { it.snapshot() }

    fun get(id: String) = db.library().find(id)?.snapshot()

    val changes =
        flow { emitAll(db.library().observe()) }
            .map { rows -> rows.map { it.snapshot() } }
            .flowOn(kotlinx.coroutines.Dispatchers.IO)

    // One writer per application. Only complete files become visible to the provider.
    @Synchronized
    fun edit(
        id: String,
        add: Output? = null,
        removeAll: Boolean = false,
        consent: Boolean = false,
    ) {
        require(validLabId(id))
        val old = get(id) ?: Pack(id, 0, emptyList())
        change(old, listOfNotNull(add), removeAll, consent)
    }

    @Synchronized
    fun append(destination: Pack, outputs: List<Output>, consent: Boolean): Pack {
        require(outputs.isNotEmpty() && automaticNumber(destination.id) != null)
        val current = get(destination.id) ?: Pack(destination.id, 0, emptyList())
        check(current == destination) { "Pack changed. Reopen the preview to try again." }
        return change(current, outputs, false, consent)
    }

    private fun change(
        old: Pack,
        additions: List<Output>,
        removeAll: Boolean,
        consent: Boolean,
    ): Pack {
        val id = old.id
        val keys = additions.map { UUID.randomUUID().toString() }
        val names =
            when {
                removeAll -> emptyList()
                keys.isNotEmpty() -> old.personal + keys.map { "$it.webp" }
                else -> old.personal.dropLast(1)
            }
        val next =
            old.copy(version = maxOf(System.currentTimeMillis(), old.version + 1), personal = names)
        require(names.size <= 30)
        val previousFillers = if (old.personal.isEmpty()) 0 else old.missing
        require(names.isEmpty() || next.missing <= previousFillers || consent)
        val created = mutableListOf<File>()
        fun publish(name: String, bytes: ByteArray) {
            val target = file(id, name)
            val temp = File.createTempFile("pending", ".tmp", target.parentFile)
            try {
                temp.outputStream().use {
                    it.write(bytes)
                    it.fd.sync()
                }
                check(temp.renameTo(target))
                created.add(target)
            } finally {
                temp.delete()
            }
        }
        try {
            if (names.isNotEmpty()) {
                file(id, "").mkdirs()
                additions.forEachIndexed { index, add ->
                    val key = keys[index]
                    require((add.frames > 1) == next.animated)
                    add.validate()
                    publish("$key.webp", add.bytes)
                    val icon = java.io.ByteArrayOutputStream()
                    check(
                        Bitmap.createScaledBitmap(add.preview, 96, 96, true)
                            .compress(Bitmap.CompressFormat.PNG, 100, icon)
                    )
                    publish("$key.png", icon.toByteArray())
                }
                repeat(next.missing) {
                    val name = "temporary$it.webp"
                    if (!file(id, name).exists())
                        publish(name, sample(-1 - it, next.animated).bytes)
                }
            }
            db.library().replace(next)
        } catch (failure: Exception) {
            created.forEach { it.delete() }
            throw failure
        }
        for (i in 0..1) if (names.isEmpty() || i >= next.missing)
            file(id, "temporary$i.webp").delete()
        (old.personal - names.toSet()).forEach {
            file(id, it).delete()
            file(id, it.removeSuffix(".webp") + ".png").delete()
        }
        for (route in listOf("metadata", "metadata/$id", "stickers/$id")) {
            app.contentResolver.notifyChange(Uri.parse("content://$authority/$route"), null)
        }
        return next
    }

    fun fillTo(count: Int) {
        require(count in 10..11)
        val existing = all().map { it.id }
        for (i in 1..11) {
            if (all().size >= count) break
            if ("test$i" !in existing)
                repeat(3) { edit("test$i", sample(i * 3 + it, false), consent = true) }
        }
    }
}
