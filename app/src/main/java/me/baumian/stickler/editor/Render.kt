package me.baumian.stickler.editor

import android.graphics.*
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import me.baumian.stickler.media.*
import kotlin.math.*

data class Caption(
    val text: String = "",
    val x: Float = 256f,
    val y: Float = 256f,
    val size: Float = 52f,
    val angle: Float = 0f,
    val color: Int = Color.WHITE,
    val font: String = "sans-serif",
    val stroke: Float = 5f,
)

data class Framing(
    val x: Float = 0f,
    val y: Float = 0f,
    val zoom: Float = 1f,
    val angle: Float = 0f,
    val horizontal: Boolean = false,
    val vertical: Boolean = false,
)

data class Edit(
    val mask: Bitmap? = null,
    val automaticCutout: Boolean = false,
    val frame: Framing = Framing(),
    val outline: Int = 0,
    val color: Int = Color.WHITE,
    val captions: List<Caption> = emptyList(),
    val start: Int = 0,
    val end: Int = Int.MAX_VALUE,
    val reverse: Boolean = false,
    val bounce: Boolean = false,
    val speed: Float = 1f,
    val extract: Int? = null,
) {
    fun order(count: Int): List<Int> {
        extract?.let {
            return listOf(it.coerceIn(0, count - 1))
        }
        val range = (start.coerceIn(0, count - 1)..end.coerceAtMost(count - 1)).toList()
        val sequence = if (reverse) range.reversed() else range
        return if (bounce && sequence.size > 2) sequence + sequence.reversed().drop(1).dropLast(1)
        else sequence
    }

    fun render(input: Bitmap): Bitmap {
        val target = createBitmap(512, 512)
        val canvas = Canvas(target)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.withTranslation(256f + frame.x, 256f + frame.y) {
            rotate(frame.angle)
            scale(
                if (frame.horizontal) -frame.zoom else frame.zoom,
                if (frame.vertical) -frame.zoom else frame.zoom,
            )
            drawBitmap(mask?.let { masked(input, it) } ?: input, -256f, -256f, paint)
        }
        if (outline > 0) {
            val mask = target.extractAlpha()
            val original = target.copy(Bitmap.Config.ARGB_8888, false)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            paint.color = color
            for (i in 0..35) {
                val rad = i * PI / 18
                canvas.drawBitmap(
                    mask,
                    (cos(rad) * outline).toFloat(),
                    (sin(rad) * outline).toFloat(),
                    paint,
                )
            }
            canvas.drawBitmap(original, 0f, 0f, null)
            mask.recycle()
            original.recycle()
        }
        for (c in captions) {
            canvas.withTranslation(c.x, c.y) {
                rotate(c.angle)
                paint.typeface = Typeface.create(c.font, Typeface.BOLD)
                paint.textSize = c.size
                paint.textAlign = Paint.Align.CENTER
                paint.strokeJoin = Paint.Join.ROUND
                val lines = c.text.lines()
                for ((i, line) in lines.withIndex()) {
                    val y =
                        (i - (lines.size - 1) / 2f) * c.size - (paint.ascent() + paint.descent()) / 2
                    if (c.stroke > 0f) {
                        paint.color = if (c.color == Color.BLACK) Color.WHITE else Color.BLACK
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = c.stroke
                        drawText(line, 0f, y, paint)
                    }
                    paint.style = Paint.Style.FILL
                    paint.color = c.color
                    drawText(line, 0f, y, paint)
                }
            }
        }
        return target
    }

    fun encode(source: Frames): Output {
        val indices = order(source.images.size)
        if (indices.size == 1) return still(render(source.images[indices.first()]))
        val duration =
            (source.ms.toFloat() * indices.size / source.images.size / speed).roundToInt()
        require(duration in 16..10000) {
            "Trim the animation or increase playback speed to fit 10 seconds."
        }
        val n = minOf(48, indices.size, duration / 8)
        return loop(List(n) { render(source.images[indices[it * indices.size / n]]) }, duration)
    }
}
