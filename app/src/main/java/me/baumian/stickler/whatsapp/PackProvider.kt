package me.baumian.stickler.whatsapp

import android.content.*
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import me.baumian.stickler.library.Packs
import me.baumian.stickler.stickler
import java.io.FileNotFoundException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class PackProvider : ContentProvider() {
    private lateinit var packs: Packs

    override fun onCreate(): Boolean {
        packs = requireNotNull(context).stickler.packs
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): MatrixCursor {
        val path = uri.pathSegments
        val rows =
            if (path.size == 1) packs.all().filter { it.published }
            else listOfNotNull(path.getOrNull(1)?.let(packs::get)?.takeIf { it.published })
        val cursor =
            when {
                path.size in 1..2 && path[0] == "metadata" ->
                    MatrixCursor(
                            arrayOf(
                                "sticker_pack_identifier",
                                "sticker_pack_name",
                                "sticker_pack_publisher",
                                "sticker_pack_icon",
                                "android_play_store_link",
                                "ios_app_download_link",
                                "sticker_pack_publisher_email",
                                "sticker_pack_publisher_website",
                                "sticker_pack_privacy_policy_website",
                                "sticker_pack_license_agreement_website",
                                "image_data_version",
                                "whatsapp_will_not_cache_stickers",
                                "animated_sticker_pack",
                            )
                        )
                        .apply {
                            val (publisher, revision) = runBlocking {
                                requireNotNull(context).stickler.settings.publisherMetadata.first()
                            }
                            for (p in rows) addRow(
                                arrayOf<Any>(
                                    p.id,
                                    p.name,
                                    publisher,
                                    p.icon,
                                    "",
                                    "",
                                    "",
                                    "",
                                    "",
                                    "",
                                    maxOf(p.version, revision).toString(),
                                    0,
                                    if (p.animated) 1 else 0,
                                )
                            )
                        }
                path.size == 2 && path[0] == "stickers" ->
                    MatrixCursor(
                            arrayOf(
                                "sticker_file_name",
                                "sticker_emoji",
                                "sticker_accessibility_text",
                                "sticker_sound_file_name",
                            )
                        )
                        .apply {
                            rows.singleOrNull()?.assets?.forEach { addRow(arrayOf(it, "", "", "")) }
                        }
                else -> throw IllegalArgumentException("Invalid route")
            }
        cursor.setNotificationUri(requireNotNull(context).contentResolver, uri)
        return cursor
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val path = uri.pathSegments
        if (mode != "r" || path.size != 3 || path[0] != "stickers_asset")
            throw FileNotFoundException()
        val pack = packs.get(path[1])?.takeIf { it.published } ?: throw FileNotFoundException()
        if (path[2] != pack.icon && path[2] !in pack.assets) throw FileNotFoundException()
        return ParcelFileDescriptor.open(
            packs.file(pack.id, path[2]),
            ParcelFileDescriptor.MODE_READ_ONLY,
        )
    }

    override fun getType(uri: Uri): String? {
        val path = uri.pathSegments
        val kind = if (path.size == 2 && path.first() == "metadata") "item" else "dir"
        return when (path.firstOrNull()) {
            "metadata",
            "stickers" -> "vnd.android.cursor.$kind/vnd.${packs.authority}.${path.first()}"
            "stickers_asset" -> if (path.last().endsWith(".png")) "image/png" else "image/webp"
            else -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Nothing =
        throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Nothing =
        throw UnsupportedOperationException()

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        args: Array<out String>?,
    ): Nothing = throw UnsupportedOperationException()
}
