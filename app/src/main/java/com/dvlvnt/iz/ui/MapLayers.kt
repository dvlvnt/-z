package com.dvlvnt.iz.ui

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import com.dvlvnt.iz.data.Pt
import com.dvlvnt.iz.data.Zone
import org.osmdroid.tileprovider.tilesource.XYZTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** CARTO Voyager: yumuşak renkli, sade harita karoları. */
val Voyager = XYZTileSource(
    "Voyager", 1, 20, 256, "@2x.png",
    arrayOf(
        "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
        "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
        "https://c.basemaps.cartocdn.com/rastertiles/voyager/",
        "https://d.basemaps.cartocdn.com/rastertiles/voyager/",
    ),
    "© OpenStreetMap katkıcıları © CARTO",
)

private fun metersToPx(map: MapView, lat: Double, lng: Double, m: Double): Float {
    val a = Point(); val b = Point()
    map.projection.toPixels(GeoPoint(lat, lng), a)
    map.projection.toPixels(GeoPoint(lat + m / 111_320.0, lng), b)
    return hypot((a.x - b.x).toFloat(), (a.y - b.y).toFloat())
}

/** Takip edilen kişinin fasulyesi: yumuşakça kayar, nabız atar. */
class BeanOverlay(private val density: Float) : Overlay() {
    var color = 0xFFFF6FA3.toInt()
    var name = ""
    var mood = BeanArt.HAPPY
    var acc = 0f
    var bearing = Float.NaN
    var live = false
    private var from: GeoPoint? = null
    private var to: GeoPoint? = null
    private var t0 = 0L
    private var dur = 1L
    private val start = SystemClock.uptimeMillis()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * density; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER
    }
    private val pt = Point()
    private val rr = RectF()
    private val arrow = Path()

    fun setTarget(lat: Double, lng: Double, glideMs: Long) {
        val n = GeoPoint(lat, lng)
        val cur = position()
        if (cur == null) { from = n; to = n; t0 = 0; return }
        from = cur; to = n; t0 = SystemClock.uptimeMillis(); dur = glideMs.coerceIn(300, 2000)
    }

    fun clear() { from = null; to = null }

    fun position(): GeoPoint? {
        val f = from ?: return null
        val t = to ?: return null
        val k = ((SystemClock.uptimeMillis() - t0).toFloat() / dur).coerceIn(0f, 1f)
        val e = if (k < 0.5f) 2 * k * k else 1 - (-2 * k + 2) * (-2 * k + 2) / 2
        return GeoPoint(f.latitude + (t.latitude - f.latitude) * e, f.longitude + (t.longitude - f.longitude) * e)
    }

    override fun draw(c: Canvas, map: MapView, shadow: Boolean) {
        if (shadow) return
        val g = position() ?: return
        map.projection.toPixels(g, pt)
        val x = pt.x.toFloat(); val y = pt.y.toFloat()
        val t = (SystemClock.uptimeMillis() - start) / 1000f
        val d = density
        val rad = 20f * d

        // doğruluk alanı
        if (acc > 25) {
            val ar = metersToPx(map, g.latitude, g.longitude, acc.toDouble())
            if (ar > rad * 1.3f) {
                p.style = Paint.Style.FILL; p.color = (color and 0x00FFFFFF) or 0x1A000000
                c.drawCircle(x, y, ar, p)
            }
        }

        // nabız halkaları
        if (live && mood != BeanArt.SLEEPY) {
            for (i in 0..1) {
                val ph = ((t * 0.6f) + i * 0.5f) % 1f
                p.style = Paint.Style.FILL
                val alpha = ((1f - ph) * (if (mood == BeanArt.ALARM) 0.55f else 0.35f) * 255).toInt()
                val base = if (mood == BeanArt.ALARM) 0xFF5A5F else (color and 0x00FFFFFF)
                p.color = (alpha shl 24) or base
                c.drawCircle(x, y, rad * (1f + ph * 1.6f), p)
            }
        }

        // yön oku
        if (!bearing.isNaN() && mood == BeanArt.HAPPY) {
            c.save()
            c.rotate(bearing - map.mapOrientation, x, y)
            arrow.reset()
            val tip = rad * 1.75f
            arrow.moveTo(x, y - tip)
            arrow.lineTo(x - rad * 0.42f, y - rad * 1.12f)
            arrow.quadTo(x, y - rad * 1.28f, x + rad * 0.42f, y - rad * 1.12f)
            arrow.close()
            p.style = Paint.Style.FILL; p.color = 0xFFFFFFFF.toInt()
            p.setShadowLayer(3f * d, 0f, d, 0x40000000)
            c.drawPath(arrow, p)
            p.clearShadowLayer()
            p.color = color
            c.save(); c.scale(0.72f, 0.72f, x, y - rad * 1.3f); c.drawPath(arrow, p); c.restore()
            c.restore()
        }

        BeanArt.draw(c, x, y - rad * 0.05f, rad, color, t, mood, outline = 3f * d)

        if (mood == BeanArt.SLEEPY) {
            tp.color = 0xFF85739A.toInt()
            for (i in 0..1) {
                val ph = (t * 0.5f + i * 0.5f) % 1f
                tp.alpha = ((1f - ph) * 255).toInt()
                tp.textSize = (11f + ph * 6f) * d
                c.drawText("z", x + rad * (0.9f + ph * 0.5f), y - rad * (1.0f + ph * 1.1f), tp)
            }
            tp.alpha = 255
        }

        // isim etiketi
        if (name.isNotBlank()) {
            tp.textSize = 13f * d
            val w = tp.measureText(name) + 20f * d
            val top = y + rad * 1.25f
            rr.set(x - w / 2, top, x + w / 2, top + 24f * d)
            p.style = Paint.Style.FILL
            p.color = 0xFFFFFFFF.toInt()
            p.setShadowLayer(4f * d, 0f, 2f * d, 0x30000000)
            c.drawRoundRect(rr, 12f * d, 12f * d, p)
            p.clearShadowLayer()
            tp.color = 0xFF3A2346.toInt()
            c.drawText(name, x, top + 17f * d, tp)
        }
    }
}

/** Bugünkü yol: küçük ayak izleriyle. */
class TrailOverlay(private val density: Float) : Overlay() {
    var pts: List<Pt> = emptyList()
    var show = true
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val pt = Point()
    private val path = Path()

    override fun draw(c: Canvas, map: MapView, shadow: Boolean) {
        if (shadow || !show || pts.size < 2) return
        val d = density
        val xs = FloatArray(pts.size); val ys = FloatArray(pts.size)
        var n = 0
        for (q in pts) {
            map.projection.toPixels(GeoPoint(q.lat, q.lng), pt)
            val x = pt.x.toFloat(); val y = pt.y.toFloat()
            if (n > 0 && hypot(x - xs[n - 1], y - ys[n - 1]) < 3f * d) continue
            xs[n] = x; ys[n] = y; n++
        }
        if (n < 2) return

        path.reset(); path.moveTo(xs[0], ys[0])
        for (i in 1 until n) path.lineTo(xs[i], ys[i])
        line.strokeWidth = 7f * d; line.color = 0x33FF6FA3
        c.drawPath(path, line)

        var total = 0f
        for (i in 1 until n) total += hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        var step = 17f * d
        if (total / step > 2500) step = total / 2500
        val w = c.width.toFloat(); val h = c.height.toFloat()

        var carry = 0f
        var k = 0
        var walked = 0f
        for (i in 1 until n) {
            val ax = xs[i - 1]; val ay = ys[i - 1]
            val dx = xs[i] - ax; val dy = ys[i] - ay
            val len = hypot(dx, dy)
            if (len <= 0f) continue
            val ang = atan2(dy, dx)
            var s = carry
            while (s < len) {
                val fx = ax + dx * (s / len); val fy = ay + dy * (s / len)
                val side = if (k % 2 == 0) -1f else 1f
                val ox = -sin(ang) * side * 4f * d; val oy = cos(ang) * side * 4f * d
                val px = fx + ox; val py = fy + oy
                if (px > -20 && py > -20 && px < w + 20 && py < h + 20) {
                    val prog = (walked + s) / total
                    val alpha = (60 + 160 * prog).toInt().coerceIn(0, 255)
                    p.color = (alpha shl 24) or 0x3A2346
                    c.save()
                    c.translate(px, py)
                    c.rotate(Math.toDegrees(ang.toDouble()).toFloat() + 90f)
                    c.drawOval(-2.4f * d, -2.6f * d, 2.4f * d, 3.6f * d, p)
                    c.drawCircle(0f, -4.6f * d, 1.5f * d, p)
                    c.restore()
                }
                k++
                s += step
            }
            carry = s - len
            walked += len
        }
    }
}

/** Kayıtlı yerler: nane yeşili daireler. */
class ZoneOverlay(private val density: Float) : Overlay() {
    var zones: List<Zone> = emptyList()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0x2E2FC49A }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xCC1E9A78.toInt()
        strokeWidth = 2.5f * density
        pathEffect = DashPathEffect(floatArrayOf(8f * density, 6f * density), 0f)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E9A78.toInt() }
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textSize = 12f * density; textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val pt = Point()
    private val rr = RectF()

    override fun draw(c: Canvas, map: MapView, shadow: Boolean) {
        if (shadow) return
        val d = density
        for (z in zones) {
            map.projection.toPixels(GeoPoint(z.lat, z.lng), pt)
            val r = max(metersToPx(map, z.lat, z.lng, z.r.toDouble()), 10f * d)
            val x = pt.x.toFloat(); val y = pt.y.toFloat()
            c.drawCircle(x, y, r, fill)
            c.drawCircle(x, y, r, stroke)
            val w = tp.measureText(z.name) + 18f * d
            val top = y - r - 12f * d
            rr.set(x - w / 2, top, x + w / 2, top + 22f * d)
            c.drawRoundRect(rr, 11f * d, 11f * d, label)
            c.drawText(z.name, x, top + 15.5f * d, tp)
        }
    }
}

fun ease(a: Float, b: Float, k: Float) = a + (b - a) * min(1f, max(0f, k))
