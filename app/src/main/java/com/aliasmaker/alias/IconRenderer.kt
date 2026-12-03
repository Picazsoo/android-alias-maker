package com.aliasmaker.alias

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import java.io.ByteArrayOutputStream

object IconRenderer {
    // Adaptive icon canvas: 108dp at xxxhdpi. The launcher masks the central 72dp.
    const val SIZE = 432

    /** Full-bleed artwork for the stub's adaptive-icon foreground layer. */
    fun render(source: Drawable, shortcutBadge: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (source is AdaptiveIconDrawable) {
            source.background?.let { it.setBounds(0, 0, SIZE, SIZE); it.draw(c) }
            source.foreground?.let { it.setBounds(0, 0, SIZE, SIZE); it.draw(c) }
        } else {
            c.drawColor(0xFFFFFFFF.toInt())
            val inset = (SIZE * 0.2f).toInt()
            source.setBounds(inset, inset, SIZE - inset, SIZE - inset)
            source.draw(c)
        }
        if (shortcutBadge) drawBadge(c)
        return bmp
    }

    /** Roughly what the user sees after the launcher masks the icon. */
    fun preview(source: Drawable, shortcutBadge: Boolean): Bitmap {
        val full = render(source, shortcutBadge)
        val crop = SIZE / 6
        return Bitmap.createBitmap(full, crop, crop, SIZE - 2 * crop, SIZE - 2 * crop)
    }

    private fun drawBadge(c: Canvas) {
        val s = SIZE.toFloat()
        val size = s * 0.2f
        val left = s * 0.26f
        val top = s * 0.54f
        val box = RectF(left, top, left + size, top + size)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF9E9E9E.toInt(); style = Paint.Style.STROKE; strokeWidth = s * 0.006f
        }
        val r = size * 0.2f
        c.drawRoundRect(box, r, r, fill)
        c.drawRoundRect(box, r, r, stroke)
        val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1565C0.toInt() }
        fun x(f: Float) = box.left + size * f
        fun y(f: Float) = box.top + size * f
        val p = Path().apply {
            moveTo(x(.22f), y(.78f))
            lineTo(x(.22f), y(.60f))
            quadTo(x(.22f), y(.42f), x(.46f), y(.42f))
            lineTo(x(.46f), y(.26f))
            lineTo(x(.80f), y(.50f))
            lineTo(x(.46f), y(.74f))
            lineTo(x(.46f), y(.58f))
            quadTo(x(.38f), y(.58f), x(.38f), y(.78f))
            close()
        }
        c.drawPath(p, arrow)
    }

    fun toPng(bmp: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}
