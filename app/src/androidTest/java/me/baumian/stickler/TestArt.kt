package me.baumian.stickler

import android.graphics.*
import me.baumian.stickler.library.*
import me.baumian.stickler.media.*

fun sample(number: Int, animated: Boolean): Output {
    if (number < 0) return mascot(number == -2, animated)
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
        canvas.drawText(number.toString(), 256f, 295f + offset, paint)
        return bitmap
    }
    return if (animated) loop(listOf(badge(-32f), badge(32f)), 800) else still(badge(0f))
}

fun Packs.fillTo(count: Int) {
    require(count in 10..11)
    val existing = all().map { it.id }
    for (i in 1..11) {
        if (all().size >= count) break
        if ("test$i" !in existing)
            repeat(3) { edit("test$i", sample(i * 3 + it, false), consent = true) }
    }
}
