package me.baumian.stickler.library

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.widget.ImageView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import me.baumian.stickler.stickler
import kotlinx.coroutines.*

data class Sticker(val pack: Pack, val filename: String)

@Composable
fun Artwork(sticker: Sticker, modifier: Modifier, description: String, animate: Boolean = true) {
    val context = LocalContext.current
    val enabled =
        animate &&
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
    val image by
        produceState<Drawable?>(null, sticker, enabled) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                            val name =
                                if (!enabled && sticker.pack.animated)
                                    sticker.filename.removeSuffix(".webp") + ".png"
                                else sticker.filename
                            ImageDecoder.decodeDrawable(
                                ImageDecoder.createSource(
                                    context.stickler.packs.file(sticker.pack.id, name)
                                )
                            )
                        }
                        .getOrNull()
                }
        }
    AndroidView(
        factory = { ImageView(it) },
        modifier = modifier,
        onRelease = { (it.drawable as? AnimatedImageDrawable)?.stop() },
        update = {
            it.contentDescription = description
            if (it.drawable != image) {
                it.setImageDrawable(image)
                (image as? AnimatedImageDrawable)?.start()
            }
        },
    )
}
