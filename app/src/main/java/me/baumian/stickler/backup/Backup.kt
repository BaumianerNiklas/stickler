package me.baumian.stickler.backup

import me.baumian.stickler.Stickler
import me.baumian.stickler.library.*
import me.baumian.stickler.media.inspect
import me.baumian.stickler.settings.*
import java.io.*
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.*
import kotlinx.coroutines.flow.first
import org.json.*

private fun digest(data: ByteArray) =
    android.util.Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(data),
        android.util.Base64.NO_WRAP,
    )

private const val manifest = "manifest.json"
private const val maxManifest = 8_000_000

enum class RestoreMode {
    MERGE,
    REPLACE,
}

class Backup(private val app: Stickler) {
    private val store = app.packs

    suspend fun write(output: OutputStream) {
        val prefs = app.settings.values.first()
        val root =
            JSONObject()
                .put("version", 1)
                .put(
                    "settings",
                    JSONObject()
                        .put("theme", prefs.theme.name)
                        .put("publisher", prefs.publisher)
                        .put("dynamic", prefs.dynamic)
                        .put("outline", prefs.outline)
                        .put("autoCutout", prefs.autoCutout),
                )
        val packs = JSONArray()
        root.put("packs", packs)
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            fun entry(path: String, data: ByteArray) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(data)
                zip.closeEntry()
            }
            synchronized(store) {
                for (p in store.all()) {
                    val stickers = JSONArray()
                    packs.put(
                        JSONObject()
                            .put("id", p.id)
                            .put("name", p.name)
                            .put("animated", p.animated)
                            .put("automatic", p.automatic)
                            .put("published", p.published)
                            .put("cover", p.cover ?: "")
                            .put("stickers", stickers)
                    )
                    for (name in p.personal) {
                        val file = store.file(p.id, name)
                        val bytes = file.readBytes()
                        stickers.put(
                            JSONObject()
                                .put("file", name)
                                .put("sha256", digest(bytes))
                                .put("created", file.lastModified())
                        )
                        entry("stickers/$name", bytes)
                    }
                }
            }
            val json = root.toString().toByteArray()
            require(json.size <= maxManifest) { "Library exceeds the supported backup size." }
            entry(manifest, json)
        }
    }

    // Treat names as lookup keys only. Never extract paths supplied by the archive.
    suspend fun restore(input: InputStream, mode: RestoreMode): Int {
        val temp = File.createTempFile("restore", ".zip", app.cacheDir)
        try {
            temp.outputStream().use { out -> input.copyTo(out) }
            ZipFile(temp).use { zip ->
                val paths = mutableSetOf<String>()
                val pattern = Regex("stickers/[a-f0-9-]{36}\\.webp")
                for (e in zip.entries()) {
                    require(e.name == manifest || e.name.matches(pattern))
                    require(paths.add(e.name))
                }
                fun read(path: String, max: Int = 500000): ByteArray {
                    val entry = requireNotNull(zip.getEntry(path))
                    require(entry.size in 1..max.toLong())
                    val data = ByteArray(entry.size.toInt())
                    DataInputStream(zip.getInputStream(entry)).use {
                        it.readFully(data)
                        require(it.read() == -1)
                    }
                    require(CRC32().apply { update(data) }.value == entry.crc)
                    return data
                }
                val root = JSONObject(String(read(manifest, maxManifest), Charsets.UTF_8))
                require(root.getInt("version") == 1) { "Unsupported Stickler backup version." }
                val prefs = root.getJSONObject("settings")
                val settings =
                    PreferencesSnapshot(
                        Theme.valueOf(prefs.getString("theme")),
                        prefs.getBoolean("dynamic"),
                        prefs.getInt("outline"),
                        prefs.getBoolean("autoCutout"),
                        prefs.optString("publisher", DEFAULT_PUBLISHER),
                    )
                require(settings.outline in 0..24)
                val before = store.all()
                val merge = mode == RestoreMode.MERGE
                val result = if (merge) before.toMutableList() else mutableListOf()
                val hashes = mutableSetOf<String>()
                if (merge)
                    for (pack in before) for (name in pack.personal) hashes.add(
                        digest(store.file(pack.id, name).readBytes())
                    )
                val sources = mutableMapOf<String, String>()
                val times = mutableMapOf<String, Long>()
                val ids = mutableSetOf<String>()
                val array = root.getJSONArray("packs")
                paths.remove(manifest)
                for (i in 0 until array.length()) {
                    val p = array.getJSONObject(i)
                    val id = p.getString("id")
                    require(validLabId(id) && ids.add(id))
                    val animated = p.getBoolean("animated")
                    val automatic = p.getBoolean("automatic")
                    if (automaticNumber(id) != null) require(animated == id.startsWith("motion"))
                    else require(!automatic)
                    val name = p.getString("name")
                    require(name.isNotBlank() && name.length <= 100)
                    val files = p.getJSONArray("stickers")
                    require(files.length() <= 30)
                    val mapped = linkedMapOf<String, String>()
                    val originals = mutableSetOf<String>()
                    val published = p.getBoolean("published")
                    require(!published || files.length() > 0)
                    for (j in 0 until files.length()) {
                        val item = files.getJSONObject(j)
                        val original = item.getString("file")
                        val path = "stickers/$original"
                        require(paths.remove(path))
                        originals.add(original)
                        val bytes = read(path)
                        val hash = digest(bytes)
                        require(
                            hash == item.getString("sha256") &&
                                (inspect(bytes).first > 1) == animated
                        )
                        val time = item.getLong("created")
                        require(time >= 0)
                        if (merge && !hashes.add(hash)) continue
                        val file = "${UUID.randomUUID()}.webp"
                        mapped[original] = file
                        sources[file] = path
                        times[file] = time
                    }
                    val cover = p.getString("cover")
                    require(cover.isEmpty() || cover in originals)
                    val same = result.find { it.id == id }
                    if (merge && mapped.isEmpty() && (same != null || files.length() > 0)) continue
                    val names = mapped.values.toList()
                    if (
                        same != null &&
                            same.name == name &&
                            same.animated == animated &&
                            same.personal.size + names.size <= 30
                    ) {
                        result[result.indexOf(same)] = same.copy(personal = same.personal + names)
                    } else {
                        val newId = if (same == null) id else customPack(name, animated).id
                        result.add(
                            Pack(
                                newId,
                                0,
                                names,
                                animated,
                                name,
                                automatic && same == null,
                                published && names.size >= 3,
                                mapped[cover],
                            )
                        )
                    }
                }
                require(paths.isEmpty())
                store.reconcile(
                    before,
                    result,
                    load = { read(sources.getValue(it)) },
                    timestamps = times,
                )
                if (!merge || before.isEmpty()) app.settings.save(settings)
                return sources.size
            }
        } finally {
            temp.delete()
        }
    }
}
