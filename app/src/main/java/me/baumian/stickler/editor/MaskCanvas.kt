package me.baumian.stickler.editor

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.*

@Composable
fun MaskCanvas(
    original: Bitmap,
    edit: Edit,
    tool: String,
    width: Float,
    busy: Boolean,
    select: (Int, Int) -> Unit,
    update: (Edit) -> Unit,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var live by remember(edit) { mutableStateOf<Bitmap?>(null) }
    val mask = live ?: edit.mask
    val image by
        produceState(original, mask) {
            value =
                if (mask == null) original
                else withContext(Dispatchers.Default) { masked(original, mask) }
        }
    Box(
        Modifier.aspectRatio(1f)
            .clipToBounds()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(tool, width, edit, busy) {
                if (busy) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    fun position(point: Offset) =
                        ((point - center - pan) / zoom + center) * (512f / size.width)
                    val first = position(down.position)
                    var last = first
                    var transform = false
                    var moved = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || tool == "Pan") {
                            transform = true
                            live = null
                            zoom = (zoom * event.calculateZoom()).coerceIn(1f, 6f)
                            val delta = pan + event.calculatePan()
                            val extent = size.width * (zoom - 1) / 2f
                            pan =
                                Offset(
                                    delta.x.coerceIn(-extent, extent),
                                    delta.y.coerceIn(-extent, extent),
                                )
                        } else if (!transform && tool != "Select") {
                            val point = position(event.changes.first().position)
                            live =
                                brush(
                                    live ?: edit.mask,
                                    listOf(last, point),
                                    width,
                                    tool == "Restore",
                                )
                            moved = true
                            last = point
                        }
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    if (!transform && tool == "Select")
                        select(first.x.toInt().coerceIn(0, 511), first.y.toInt().coerceIn(0, 511))
                    if (!transform && moved) live?.let { update(edit.copy(mask = it)) }
                }
            }
    ) {
        Image(
            image.asImageBitmap(),
            "Cutout preview",
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = pan.x
                translationY = pan.y
            },
        )
    }
}
