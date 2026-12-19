package dev.stickler.library

import android.graphics.*
import dev.stickler.media.*

// The same peeled corner as the launcher icon, with two distinct expressions.
internal fun mascot(wink: Boolean, animated: Boolean): Output {
    fun pose(lift: Float, blink: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.translate(256f, 256f - lift)
        canvas.rotate(if (wink) 9f - lift / 3 else -9f + lift / 3)
        val ink = Color.rgb(53, 19, 52)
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
        paint.color = if (wink) Color.rgb(255, 215, 97) else Color.rgb(255, 249, 242)
        canvas.drawPath(face, paint)
        val fold =
            Path().apply {
                moveTo(51f, 191f)
                quadTo(17f, 17f, 191f, 51f)
                close()
            }
        paint.color = Color.rgb(255, 151, 177)
        canvas.drawPath(fold, paint)
        for (x in listOf(-92f, 92f)) canvas.drawOval(x - 31, 0f, x + 31, 29f, paint)
        paint.color = ink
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
                quadTo(-26f, if (wink) 98f else 73f, 19f, 28f)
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
