package com.dvlvnt.iz.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.sin

/**
 * İz'in maskotu: yuvarlak, yanakları pembe bir fasulye.
 * Hem Compose ekranlarında hem harita katmanında aynı çizim kullanılır.
 */
object BeanArt {
    const val HAPPY = 0
    const val SLEEPY = 1
    const val ALARM = 2
    const val LOVE = 3
    const val LOOK = 4

    private const val INK = 0xFF3A2346.toInt()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val path = Path()

    /** t: saniye cinsinden zaman (nefes ve göz kırpma için). */
    fun draw(c: Canvas, cx: Float, cy: Float, rad: Float, color: Int, t: Float, mood: Int, outline: Float = rad * 0.12f, squash: Float = 0f) {
        val breathe = if (mood == SLEEPY) 0.045f else 0.028f
        val sy = 1f + breathe * sin(t * (if (mood == SLEEPY) 1.6f else 2.4f)) - squash
        val sx = 1f - breathe * 0.7f * sin(t * (if (mood == SLEEPY) 1.6f else 2.4f)) + squash * 0.8f
        val w = rad * sx
        val h = rad * 1.04f * sy
        val bottom = cy + rad
        val top = bottom - 2 * h
        val ccy = (top + bottom) / 2

        // gölge
        p.style = Paint.Style.FILL
        p.color = 0x223A2346
        r.set(cx - w * 0.8f, bottom - rad * 0.06f, cx + w * 0.8f, bottom + rad * 0.16f)
        c.drawOval(r, p)

        // beyaz çerçeve (çıkartma hissi)
        if (outline > 0f) {
            p.color = 0xFFFFFFFF.toInt()
            r.set(cx - w - outline, top - outline, cx + w + outline, bottom + outline)
            c.drawOval(r, p)
        }

        // gövde
        p.color = color
        r.set(cx - w, top, cx + w, bottom)
        c.drawOval(r, p)

        // parıltı
        p.color = 0x55FFFFFF
        r.set(cx - w * 0.62f, top + h * 0.16f, cx - w * 0.22f, top + h * 0.42f)
        c.drawOval(r, p)

        val ex = w * 0.34f
        val ey = ccy - h * 0.06f

        // yanaklar
        p.color = 0x66FF4F8B
        r.set(cx - w * 0.78f, ey + h * 0.16f, cx - w * 0.44f, ey + h * 0.34f); c.drawOval(r, p)
        r.set(cx + w * 0.44f, ey + h * 0.16f, cx + w * 0.78f, ey + h * 0.34f); c.drawOval(r, p)

        // gözler
        val blink = (t % 4.3f) < 0.13f
        p.color = INK
        when (mood) {
            SLEEPY -> arcs(c, cx, ey, ex, rad, down = true)
            LOVE -> hearts(c, cx, ey, ex, rad)
            else -> {
                if (blink && mood != ALARM) {
                    arcs(c, cx, ey, ex, rad, down = false)
                } else {
                    val ew = rad * (if (mood == ALARM) 0.16f else 0.125f)
                    val eh = rad * (if (mood == ALARM) 0.21f else 0.19f)
                    val look = if (mood == LOOK) rad * 0.07f * sin(t * 0.9f) else 0f
                    r.set(cx - ex - ew + look, ey - eh, cx - ex + ew + look, ey + eh); c.drawOval(r, p)
                    r.set(cx + ex - ew + look, ey - eh, cx + ex + ew + look, ey + eh); c.drawOval(r, p)
                    p.color = 0xFFFFFFFF.toInt()
                    val g = ew * 0.5f
                    c.drawCircle(cx - ex + look + ew * 0.35f, ey - eh * 0.4f, g, p)
                    c.drawCircle(cx + ex + look + ew * 0.35f, ey - eh * 0.4f, g, p)
                    p.color = INK
                }
            }
        }

        // ağız
        val my = ey + h * 0.3f
        when (mood) {
            ALARM -> {
                r.set(cx - rad * 0.1f, my - rad * 0.06f, cx + rad * 0.1f, my + rad * 0.16f); c.drawOval(r, p)
            }
            SLEEPY -> {
                r.set(cx - rad * 0.06f, my, cx + rad * 0.06f, my + rad * 0.1f); c.drawOval(r, p)
            }
            else -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = max(1.5f, rad * 0.075f)
                p.strokeCap = Paint.Cap.ROUND
                path.reset()
                val mw = rad * (if (mood == LOVE) 0.2f else 0.15f)
                path.moveTo(cx - mw, my)
                path.quadTo(cx, my + rad * (if (mood == LOVE) 0.2f else 0.14f), cx + mw, my)
                c.drawPath(path, p)
                p.style = Paint.Style.FILL
            }
        }
    }

    private fun arcs(c: Canvas, cx: Float, ey: Float, ex: Float, rad: Float, down: Boolean) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1.5f, rad * 0.075f)
        p.strokeCap = Paint.Cap.ROUND
        val ew = rad * 0.14f
        for (s in listOf(-1f, 1f)) {
            path.reset()
            val x = cx + s * ex
            path.moveTo(x - ew, ey)
            path.quadTo(x, ey + (if (down) rad * 0.12f else -rad * 0.1f), x + ew, ey)
            c.drawPath(path, p)
        }
        p.style = Paint.Style.FILL
    }

    private fun hearts(c: Canvas, cx: Float, ey: Float, ex: Float, rad: Float) {
        p.color = 0xFFFF3D7F.toInt()
        for (s in listOf(-1f, 1f)) heart(c, cx + s * ex, ey, rad * 0.17f)
        p.color = INK
    }

    fun heart(c: Canvas, x: Float, y: Float, s: Float, paint: Paint = p) {
        path.reset()
        path.moveTo(x, y + s * 0.9f)
        path.cubicTo(x - s * 1.4f, y - s * 0.1f, x - s * 0.6f, y - s * 1.2f, x, y - s * 0.4f)
        path.cubicTo(x + s * 0.6f, y - s * 1.2f, x + s * 1.4f, y - s * 0.1f, x, y + s * 0.9f)
        c.drawPath(path, paint)
    }
}
