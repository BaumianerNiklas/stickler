package me.baumian.stickler.sharing

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import me.baumian.stickler.editor.Edit
import me.baumian.stickler.library.*
import me.baumian.stickler.media.*
import me.baumian.stickler.stickler
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

@Suppress("DEPRECATION")
fun streams(intent: Intent): List<Uri> {
    if (intent.action !in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE))
        return emptyList()
    val extra = intent.extras?.get(Intent.EXTRA_STREAM)
    val uris =
        when (extra) {
            is Uri -> listOf(extra)
            is List<*> -> extra.filterIsInstance<Uri>()
            else -> emptyList()
        }
    val clip = intent.clipData
    return uris
        .ifEmpty {
            if (clip == null) emptyList()
            else List(clip.itemCount) { clip.getItemAt(it).uri }.filterNotNull()
        }
        .distinct()
}

data class Selection(val start: Long, val length: Int)

data class Item(
    val index: Int,
    val uri: Uri,
    val source: Bitmap? = null,
    val duration: Long? = null,
    val selection: Selection? = null,
    val result: Output? = null,
    val problem: String? = null,
    val fingerprint: String? = null,
    val edit: Edit = Edit(),
)

private fun ByteArray.digest() = MessageDigest.getInstance("SHA-256").digest(this).contentToString()

class ShareSession(app: Application) : AndroidViewModel(app) {
    private val store = app.stickler.packs
    private val resolver = app.contentResolver
    private var started = false
    private var mime: String? = null
    private var library by mutableStateOf(emptyList<Pack>())
    private var known = emptyMap<String, Sticker>()

    fun original(item: Item) = item.fingerprint?.let { known[it] }

    val items = mutableStateListOf<Item>()
    val saved = mutableStateMapOf<String, Pack>()
    val completed = mutableStateListOf<String>()
    var sending by mutableStateOf<String?>(null)
    var working by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var groups by mutableStateOf(emptyList<Destination>())
        private set

    fun start(intent: Intent) {
        if (started) return
        started = true
        mime = intent.type
        val uris = runCatching { streams(intent) }.getOrDefault(emptyList())
        if (uris.isEmpty()) {
            message = "Share an image or video file to get started."
            return
        }
        items.addAll(uris.mapIndexed { i, uri -> Item(i, uri) })
        working = true
        viewModelScope.launch {
            try {
                val originals = mutableMapOf<String, Sticker>()
                library =
                    withContext(Dispatchers.IO) {
                        store.all().also { packs ->
                            for (pack in packs) for (name in pack.personal) {
                                val file = store.file(pack.id, name)
                                if (file.isFile)
                                    originals[file.readBytes().digest()] = Sticker(pack, name)
                            }
                        }
                    }
                known = originals
                for (index in items.indices) convert(index)
                plan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Could not read the library. Reopen Stickler to try again."
            } finally {
                working = false
            }
        }
    }

    private suspend fun convert(i: Int) {
        val uri = items[i].uri
        try {
            require(
                uri.scheme == "content" && uri.authority?.substringAfterLast('@') != store.authority
            ) {
                "Share a readable media file."
            }
            val video =
                withContext(Dispatchers.IO) {
                    val type = resolver.getType(uri) ?: mime
                    type?.startsWith("video/") == true ||
                        (type?.startsWith("image/") != true &&
                            uri.lastPathSegment?.substringAfterLast('.')?.lowercase() in
                                listOf("mp4", "webm", "mkv", "mov"))
                }
            if (items[i].source == null) {
                val thumb =
                    withContext(Dispatchers.IO) {
                        runCatching { resolver.loadThumbnail(uri, Size(256, 256), null) }
                            .getOrNull()
                    }
                items[i] = items[i].copy(source = thumb)
            }
            if (video && items[i].duration == null) {
                val total =
                    withContext(Dispatchers.IO) {
                        val reader = MediaMetadataRetriever()
                        try {
                            reader.setDataSource(getApplication(), uri)
                            reader
                                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                ?.toLongOrNull() ?: error("Cannot read video duration")
                        } finally {
                            reader.release()
                        }
                    }
                require(total >= 100) { "Video must be at least 0.1 seconds long." }
                items[i] =
                    items[i].copy(
                        duration = total,
                        selection = Selection(0, if (total > 10000) 3000 else total.toInt()),
                    )
            }
            val current = items[i]
            val range = current.selection
            items[i] =
                withContext(Dispatchers.IO) {
                    val settings = getApplication<Application>().stickler.settings.values.first()
                    var edit = current.edit
                    val defaults = edit == Edit() && (settings.outline > 0 || settings.autoCutout)
                    val output =
                        if (defaults || edit != Edit()) {
                            val source = frames(current) { ensureActive() }
                            if (defaults) {
                                edit = edit.copy(outline = settings.outline)
                                if (settings.autoCutout && source.images.size == 1)
                                    edit =
                                        edit.copy(
                                            automaticCutout = true,
                                            mask =
                                                getApplication<Application>()
                                                    .stickler
                                                    .cutout
                                                    .mask(source.images.first()),
                                        )
                            }
                            edit.encode(source)
                        } else if (range == null) photo(getApplication(), uri)
                        else frames(current) { ensureActive() }.encode()
                    output.validate()
                    val compact =
                        output.copy(
                            preview = Bitmap.createScaledBitmap(output.preview, 96, 96, true)
                        )
                    current.copy(
                        result = compact,
                        edit = edit,
                        fingerprint = output.bytes.digest(),
                        source = null,
                        problem = null,
                    )
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason =
                when (e) {
                    is SecurityException -> "Access expired. Share the file again."
                    is IllegalArgumentException,
                    is IllegalStateException ->
                        e.message?.takeUnless { it.startsWith("Failed requirement") }
                    else -> null
                }
            items[i] =
                items[i].copy(problem = reason ?: "Cannot read this file. Try another format.")
        }
    }

    private fun plan() {
        val unique = items.filter { it.result != null }.distinctBy { it.fingerprint }
        val existing =
            unique
                .filter { it.fingerprint in known }
                .groupBy { known.getValue(it.fingerprint!!).pack }
        val fresh = unique.filterNot { it.fingerprint in known }
        val planned =
            destinations(library, fresh.associate { it.index to (it.result!!.frames > 1) })
        groups =
            planned +
                existing
                    .filterKeys { pack -> planned.none { it.pack.id == pack.id } }
                    .map { (pack, duplicates) -> Destination(pack, duplicates.map { it.index }) }
    }

    fun options(group: Destination) =
        library.filter { option ->
            option.animated == group.pack.animated &&
                (option.personal.size + group.items.size <= 30 || option.id.startsWith("custom")) &&
                groups.none { it.pack.id == option.id }
        }

    fun choose(group: Destination, pack: Pack?) {
        if (pack == null) plan()
        else {
            val destination =
                if (pack.personal.size + group.items.size > 30)
                    (library + groups.map { it.pack }).continuation(pack)
                else pack
            groups = groups.map { if (it == group) group.copy(pack = destination) else it }
        }
    }

    fun duplicate(item: Item) =
        item.fingerprint != null &&
            (item.fingerprint in known ||
                items.any { it.index < item.index && it.fingerprint == item.fingerprint })

    fun existing(group: Destination) =
        items.first { it.index == group.items.first() }.fingerprint in known

    fun remove(item: Item) {
        items.remove(item)
        plan()
    }

    fun frames(item: Item, checkActive: () -> Unit = {}): Frames {
        val clip = item.selection
        return if (clip == null) imageFrames(getApplication(), item.uri)
        else videoFrames(getApplication(), item.uri, clip.start, clip.length, checkActive)
    }

    suspend fun apply(item: Item, edit: Edit, output: Output, batch: Boolean) {
        val snapshot = items.toList()
        val edits =
            withContext(Dispatchers.IO) {
                snapshot
                    .filter { it == item || batch && it.result != null }
                    .map { current ->
                        var change =
                            if (current == item) edit
                            else
                                current.edit.copy(
                                    frame = edit.frame,
                                    outline = edit.outline,
                                    color = edit.color,
                                )
                        val result =
                            if (current == item) output
                            else {
                                val source = frames(current) { ensureActive() }
                                if (edit.automaticCutout && source.images.size == 1)
                                    change =
                                        change.copy(
                                            mask =
                                                getApplication<Application>()
                                                    .stickler
                                                    .cutout
                                                    .mask(source.images.first()),
                                            automaticCutout = true,
                                        )
                                change.encode(source)
                            }
                        result.validate()
                        current.copy(
                            edit = change,
                            result =
                                result.copy(
                                    preview =
                                        Bitmap.createScaledBitmap(result.preview, 96, 96, true)
                                ),
                            fingerprint = result.bytes.digest(),
                        )
                    }
            }
        edits.forEach { replacement ->
            items[items.indexOfFirst { it.index == replacement.index }] = replacement
        }
        plan()
    }

    fun retry(item: Item, selection: Selection? = item.selection) {
        if (working || saved.isNotEmpty()) return
        val i = items.indexOf(item)
        if (i < 0) return
        items[i] =
            item.copy(result = null, selection = selection, fingerprint = null, problem = null)
        working = true
        viewModelScope.launch {
            try {
                convert(i)
                plan()
            } finally {
                working = false
            }
        }
    }

    fun submit(group: Destination, consent: Boolean, localOnly: Boolean = false) {
        if (working || sending != null) return
        working = true
        message = null
        viewModelScope.launch {
            try {
                val id = group.pack.id
                val result =
                    saved[id]
                        ?: when {
                            existing(group) ->
                                withContext(Dispatchers.IO) {
                                    val before = store.all()
                                    check(group.pack in before) {
                                        "Pack changed. Please share again."
                                    }
                                    if (!group.pack.published && !localOnly)
                                        store.reconcile(
                                            before,
                                            before.updated(group.pack.copy(published = true)),
                                            consent,
                                        )
                                    store.get(id) ?: error("Pack no longer available")
                                }
                            else -> {
                                val outputs =
                                    group.items.map { index ->
                                        items.first { it.index == index }.result!!
                                    }
                                withContext(Dispatchers.IO) {
                                    store.append(group.pack, outputs, consent, localOnly)
                                }
                            }
                        }
                saved[id] = result
                if (localOnly) {
                    completed.add(id)
                    message = "Saved to ${result.name}"
                } else sending = id
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message =
                    if (
                        e is java.io.IOException || e is android.database.sqlite.SQLiteFullException
                    )
                        "Could not save. Check free space and try again."
                    else e.message ?: "Could not save this pack."
            } finally {
                working = false
            }
        }
    }
}
