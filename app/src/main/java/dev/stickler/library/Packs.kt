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
    val automatic: Boolean = automaticNumber(id) != null,
    val published: Boolean = personal.isNotEmpty(),
    val cover: String? = null,
) {
    val missing
        get() = (3 - personal.size).coerceAtLeast(0)

    val assets
        get() = personal + List(missing) { "temporary$it.webp" }

    val icon
        get() =
            (cover?.takeIf { it in personal } ?: personal.first()).removeSuffix(".webp") + ".png"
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
    automaticNumber(id) != null || id.matches(Regex("test([1-9]|10|11)|custom[a-f0-9]{32}"))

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
    fun append(
        destination: Pack,
        outputs: List<Output>,
        consent: Boolean,
        localOnly: Boolean = false,
    ): Pack {
        require(outputs.isNotEmpty() && validLabId(destination.id))
        val current = get(destination.id) ?: Pack(destination.id, 0, emptyList())
        check(current == destination) { "Pack changed. Reopen the preview to try again." }
        return change(current, outputs, false, consent, localOnly)
    }

    private fun change(
        old: Pack,
        additions: List<Output>,
        removeAll: Boolean,
        consent: Boolean,
        localOnly: Boolean = false,
    ): Pack {
        val before = all()
        val inputs =
            additions.associate { output ->
                require((output.frames > 1) == old.animated)
                output.validate()
                "${UUID.randomUUID()}.webp" to output.bytes
            }
        val names =
            when {
                removeAll -> emptyList()
                inputs.isNotEmpty() -> old.personal + inputs.keys
                else -> old.personal.dropLast(1)
            }
        val next = old.copy(personal = names, published = old.published || !localOnly)
        val after =
            before.filterNot { it.id == old.id } + listOfNotNull(next.takeIf { names.isNotEmpty() })
        reconcile(before, after, consent, inputs)
        return get(old.id) ?: next
    }

    @Synchronized
    fun replaceSticker(sticker: Sticker, output: Output) {
        val before = all()
        check(sticker.pack in before && sticker.filename in sticker.pack.personal) {
            "Pack changed. Reopen this sticker."
        }
        require(sticker.pack.animated == (output.frames > 1))
        output.validate()
        val key = "${UUID.randomUUID()}.webp"
        val updated =
            sticker.pack.copy(
                personal = sticker.pack.personal.map { if (it == sticker.filename) key else it },
                cover = if (sticker.pack.cover == sticker.filename) key else sticker.pack.cover,
            )
        reconcile(before, before.updated(updated), supplied = mapOf(key to output.bytes))
    }

    // Stage new immutable assets before committing the new memberships together. Old
    // files stay readable until the transaction has committed.
    @Synchronized
    fun reconcile(
        before: List<Pack>,
        after: List<Pack>,
        consent: Boolean = false,
        supplied: Map<String, ByteArray> = emptyMap(),
        load: (String) -> ByteArray = { supplied.getValue(it) },
        timestamps: Map<String, Long> = emptyMap(),
    ) {
        val existing = all()
        check(existing.toSet() == before.toSet()) { "Library changed. Please try again." }
        val original = existing.associateBy { it.id }
        val locations = existing.flatMap { p -> p.personal.map { it to p.id } }.toMap()
        require(after.distinctBy { it.id }.size == after.size)
        val members = after.flatMap { it.personal }
        require(members.distinct().size == members.size)
        val created = mutableListOf<File>()
        val next =
            after.map { p ->
                val old = original[p.id]
                if (p == old) return@map p
                require(validLabId(p.id) && p.name.isNotBlank() && p.name.length <= 100)
                require(p.personal.size <= 30) { "A pack can hold at most 30 stickers." }
                require(p.personal.all { name -> name.matches(Regex("[a-f0-9-]{36}\\.webp")) })
                if (
                    p.published &&
                        p.personal.isNotEmpty() &&
                        p.missing > (old?.takeIf { it.published }?.missing ?: 0) &&
                        !consent
                )
                    throw TemporaryNeeded()
                p.copy(
                    version = maxOf(System.currentTimeMillis(), (old?.version ?: 0) + 1),
                    published = p.published && p.personal.isNotEmpty(),
                    cover = p.cover?.takeIf { it in p.personal },
                )
            }
        val changed = next.filter { it != original[it.id] }
        val ids = next.map { it.id }.toSet()
        val removed = existing.filter { it.id !in ids }
        fun stage(p: Pack, name: String, bytes: ByteArray) {
            val target = file(p.id, name)
            target.parentFile!!.mkdirs()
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
            for (p in changed) {
                for (name in p.personal) {
                    val source = locations[name]
                    if (source != null) require(original.getValue(source).animated == p.animated)
                    if (source == p.id) continue
                    val bytes = if (source == null) load(name) else file(source, name).readBytes()
                    val (frames, _) = inspect(bytes)
                    require((frames > 1) == p.animated)
                    val icon =
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            ?: error("Unreadable sticker")
                    val png = java.io.ByteArrayOutputStream()
                    check(
                        Bitmap.createScaledBitmap(icon, 96, 96, true)
                            .compress(Bitmap.CompressFormat.PNG, 100, png)
                    )
                    stage(p, name, bytes)
                    timestamps[name]?.let { file(p.id, name).setLastModified(it) }
                    stage(p, name.removeSuffix(".webp") + ".png", png.toByteArray())
                    if (source != null)
                        file(p.id, name).setLastModified(file(source, name).lastModified())
                }
                if (p.published)
                    repeat(p.missing) {
                        val name = "temporary$it.webp"
                        if (!file(p.id, name).exists())
                            stage(p, name, sample(-1 - it, p.animated).bytes)
                    }
            }
            db.runInTransaction {
                removed.forEach { db.library().delete(it.id) }
                changed.forEach { db.library().clearMembers(it.id) }
                changed.forEach { db.library().replace(it) }
            }
        } catch (e: Exception) {
            created.forEach { it.delete() }
            throw e
        }
        val updated = next.associateBy { it.id }
        for (old in existing) {
            val p = updated[old.id]
            if (p == old) continue
            for (name in old.personal - p?.personal.orEmpty().toSet()) {
                file(old.id, name).delete()
                file(old.id, name.removeSuffix(".webp") + ".png").delete()
            }
            for (i in 0..1) if (p == null || !p.published || i >= p.missing)
                file(old.id, "temporary$i.webp").delete()
        }
        for (pack in changed + removed) {
            for (route in listOf("metadata", "metadata/${pack.id}", "stickers/${pack.id}")) {
                app.contentResolver.notifyChange(Uri.parse("content://$authority/$route"), null)
            }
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
