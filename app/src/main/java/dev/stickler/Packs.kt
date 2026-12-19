package dev.stickler

import android.content.Context
import android.graphics.*
import android.net.Uri
import dev.stickler.media.*
import java.io.File
import java.util.UUID

data class Pack(val id: String, val version: Long, val personal: List<String>) {
    val animated
        get() = id == "motion"

    val name
        get() = "Stickler • $id"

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

class Packs(private val app: Context) {
    private val prefs = app.getSharedPreferences("lab", Context.MODE_PRIVATE)
    val authority = app.packageName + ".stickers"

    fun file(id: String, name: String) = File(File(app.filesDir, id), name)

    fun all() =
        prefs.all
            .map { (id, value) ->
                val fields = (value as String).split(',')
                Pack(id, fields.first().toLong(), fields.drop(1))
            }
            .sortedBy { it.id }

    // Only the lab screen writes. Publish metadata after all referenced files exist.
    fun edit(
        id: String,
        add: Output? = null,
        removeAll: Boolean = false,
        consent: Boolean = false,
    ) {
        require(id in listOf("still", "motion") || id.matches(Regex("test([1-9]|10|11)")))
        val old = all().find { it.id == id } ?: Pack(id, 0, emptyList())
        val key = UUID.randomUUID().toString()
        val names =
            when {
                removeAll -> emptyList()
                add != null -> old.personal + "$key.webp"
                else -> old.personal.dropLast(1)
            }
        val next = Pack(id, maxOf(System.currentTimeMillis(), old.version + 1), names)
        require(names.size <= 30)
        val previousFillers = if (old.personal.isEmpty()) 0 else old.missing
        require(names.isEmpty() || next.missing <= previousFillers || consent)
        val edit = prefs.edit()
        if (names.isEmpty()) edit.remove(id)
        else {
            file(id, "").mkdirs()
            if (add != null) {
                require((add.frames > 1) == next.animated)
                file(id, "$key.webp").writeBytes(add.bytes)
                file(id, "$key.png").outputStream().use {
                    check(
                        Bitmap.createScaledBitmap(add.preview, 96, 96, true)
                            .compress(Bitmap.CompressFormat.PNG, 100, it)
                    )
                }
            }
            repeat(next.missing) {
                val temp = file(id, "temporary$it.webp")
                if (!temp.exists()) temp.writeBytes(sample(-1 - it, next.animated).bytes)
            }
            edit.putString(id, (listOf(next.version.toString()) + names).joinToString(","))
        }
        check(edit.commit())
        (old.personal - names.toSet()).forEach {
            file(id, it).delete()
            file(id, it.removeSuffix(".webp") + ".png").delete()
        }
        for (route in listOf("metadata", "metadata/$id", "stickers/$id")) {
            app.contentResolver.notifyChange(Uri.parse("content://$authority/$route"), null)
        }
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
