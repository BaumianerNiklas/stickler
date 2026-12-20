package me.baumian.stickler.whatsapp

import android.content.Intent
import me.baumian.stickler.library.Pack

fun installIntent(authority: String, pack: Pack) =
    Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
        .setPackage("com.whatsapp")
        .putExtra("sticker_pack_id", pack.id)
        .putExtra("sticker_pack_authority", authority)
        .putExtra("sticker_pack_name", pack.name)
