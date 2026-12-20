package me.baumian.stickler.library

import android.graphics.*
import androidx.core.graphics.createBitmap
import me.baumian.stickler.media.*

// The same peeled corner as the launcher icon, with two distinct expressions.
internal fun mascot(wink: Boolean, animated: Boolean): Output {
    fun pose(lift: Float, blink: Boolean): Bitmap {
        val bitmap = createBitmap(512, 512)
        val canvas = Canvas(bitmap)
        canvas.translate(256f, 256f - lift)
        canvas.rotate(if (wink) 9f - lift / 3 else -9f + lift / 3)
        val blue = Color.rgb(9, 44, 222)
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
        val face =
            Path().apply {
                arcTo(RectF(-198f, -198f, 198f, 198f), 75f, 300f, true)
                close()
            }
        paint.color = Color.WHITE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 34f
        canvas.drawPath(face, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (wink) Color.rgb(255, 232, 153) else blue
        canvas.drawPath(face, paint)
        val fold =
            Path().apply {
                moveTo(51f, 191f)
                quadTo(17f, 17f, 191f, 51f)
                close()
            }
        paint.color = Color.rgb(211, 221, 255)
        canvas.drawPath(fold, paint)
        paint.color = if (wink) blue else Color.WHITE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        canvas.drawPath(face, paint)
        canvas.drawPath(fold, paint)
        paint.strokeWidth = 16f
        for (x in listOf(-68f, 68f)) {
            if (blink || wink && x > 0)
                canvas.drawPath(
                    Path().apply {
                        moveTo(x - 23, -48f)
                        quadTo(x, -73f, x + 23, -48f)
                    },
                    paint,
                )
            else canvas.drawLine(x, -66f, x, -43f, paint.apply { strokeWidth = 35f })
            paint.strokeWidth = 16f
        }
        canvas.drawPath(
            Path().apply {
                moveTo(-63f, 23f)
                quadTo(-14f, if (wink) 109f else 94f, 52f, 18f)
            },
            paint,
        )
        return bitmap
    }
    if (!animated) return still(pose(0f, false))
    val rest = pose(0f, false)
    val rising = pose(15f, false)
    return loop(listOf(rest, rising, pose(29f, true), rising, rest, rest), 900)
}
