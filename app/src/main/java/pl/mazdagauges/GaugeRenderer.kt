package pl.mazdagauges

import android.graphics.*
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Rysuje na wirtualnym płótnie 800x480, skalowanym do ekranu auta. */
class GaugeRenderer {
    private val red = Color.rgb(214, 20, 52)
    private val grey = Color.rgb(145, 148, 158)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var maxKw = 0.0

    private class Dial(
        val x: Float, val y: Float, val r: Float,
        val min: Float, val max: Float,
        val major: Int, val minor: Int,
        val unit: String, val redFrom: Float? = null, val labelDiv: Int = 1,
    )

    private val speed = Dial(176f, 208f, 160f, 0f, 240f, 12, 2, "km/h")
    private val rpm = Dial(624f, 208f, 160f, 0f, 8f, 8, 5, "x1000 obr/min", redFrom = 6f)
    private val power = Dial(400f, 140f, 72f, 0f, 150f, 3, 5, "kW")
    private val volts = Dial(318f, 376f, 67f, 10f, 16f, 3, 4, "V")
    private val fuel = Dial(482f, 376f, 67f, 0f, 20f, 4, 5, "l/100")

    fun reset() { maxKw = 0.0 }

    private fun fill(shader: Shader? = null, color: Int = Color.WHITE) {
        p.style = Paint.Style.FILL
        p.shader = shader
        p.color = color
    }

    private fun stroke(width: Float, color: Int, shader: Shader? = null) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = width
        p.strokeCap = Paint.Cap.BUTT
        p.shader = shader
        p.color = color
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false) {
        fill(color = color)
        p.textSize = size
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif-condensed", if (bold) Typeface.BOLD else Typeface.NORMAL)
        c.drawText(s, x, y, p)
    }

    private fun arc(c: Canvas, x: Float, y: Float, r: Float, start: Float, sweep: Float) =
        c.drawArc(RectF(x - r, y - r, x + r, y + r), start, sweep, false, p)

    private fun line(c: Canvas, d: Dial, angle: Float, from: Float, to: Float) {
        val a = Math.toRadians(angle.toDouble())
        val cs = cos(a).toFloat()
        val sn = sin(a).toFloat()
        c.drawLine(d.x + cs * from, d.y + sn * from, d.x + cs * to, d.y + sn * to, p)
    }

    private fun dial(c: Canvas, d: Dial, value: Float?, shown: String, name: String = "") {
        val (x, y, r) = Triple(d.x, d.y, d.r)
        val big = r > 100
        // cień, metaliczna obręcz, tarcza
        fill(RadialGradient(x, y + r * 0.08f, r * 1.14f,
            intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT), floatArrayOf(0f, 0.86f, 1f), Shader.TileMode.CLAMP))
        c.drawCircle(x, y + r * 0.08f, r * 1.14f, p)
        fill(SweepGradient(x, y, intArrayOf(
            Color.rgb(70, 72, 80), Color.rgb(25, 26, 30), Color.rgb(120, 124, 134), Color.rgb(35, 36, 42),
            Color.rgb(215, 220, 230), Color.rgb(45, 46, 54), Color.rgb(70, 72, 80)), null))
        c.drawCircle(x, y, r, p)
        fill(color = Color.BLACK)
        c.drawCircle(x, y, r * 0.945f, p)
        fill(RadialGradient(x, y - r * 0.25f, r * 1.2f,
            Color.rgb(42, 44, 54), Color.rgb(7, 7, 10), Shader.TileMode.CLAMP))
        c.drawCircle(x, y, r * 0.915f, p)

        val frac = value?.let { ((it - d.min) / (d.max - d.min)).coerceIn(0f, 1f) }
        // łuk wartości z poświatą
        if (frac != null && frac > 0f) {
            for ((w, alpha) in listOf(0.17f to 25, 0.11f to 55, 0.045f to 255)) {
                stroke(r * w, Color.argb(alpha, 214, 20, 52))
                arc(c, x, y, r * 0.84f, 135f, 270f * frac)
            }
        }
        d.redFrom?.let {
            val f = (it - d.min) / (d.max - d.min)
            stroke(r * 0.025f, red)
            arc(c, x, y, r * 0.90f, 135f + 270f * f, 270f * (1 - f))
        }
        // podziałka i liczby
        val steps = d.major * d.minor
        for (i in 0..steps) {
            val major = i % d.minor == 0
            val v = d.min + (d.max - d.min) * i / steps
            val color = if (d.redFrom != null && v >= d.redFrom) red
                else if (major) Color.WHITE else Color.rgb(95, 98, 110)
            stroke(r * if (major) 0.018f else 0.008f, color)
            val angle = 135f + 270f * i / steps
            line(c, d, angle, r * if (major) 0.72f else 0.77f, r * 0.81f)
            if (major) {
                val a = Math.toRadians(angle.toDouble())
                val size = r * if (big) 0.095f else 0.15f
                text(c, (v / d.labelDiv).toInt().toString(),
                    x + cos(a).toFloat() * r * 0.59f, y + sin(a).toFloat() * r * 0.59f + size * 0.35f,
                    size, color)
            }
        }
        text(c, d.unit, x, y - r * 0.22f, r * if (big) 0.085f else 0.14f, grey)
        if (name.isNotEmpty()) text(c, name, x, y + r * 0.83f, r * 0.12f, grey)

        // wskazówka z cieniem i piasta
        if (frac != null) {
            val needle = Path().apply {
                moveTo(-r * 0.16f, -r * 0.028f)
                lineTo(r * 0.82f, -r * 0.005f)
                lineTo(r * 0.82f, r * 0.005f)
                lineTo(-r * 0.16f, r * 0.028f)
                close()
            }
            for (shadow in listOf(true, false)) {
                c.save()
                c.translate(x, if (shadow) y + r * 0.035f else y)
                c.rotate(135f + 270f * frac)
                fill(color = if (shadow) Color.argb(120, 0, 0, 0) else Color.rgb(255, 45, 70))
                c.drawPath(needle, p)
                c.restore()
            }
        }
        fill(RadialGradient(x - r * 0.04f, y - r * 0.05f, r * 0.16f,
            Color.rgb(150, 154, 166), Color.rgb(14, 14, 18), Shader.TileMode.CLAMP))
        c.drawCircle(x, y, r * 0.12f, p)

        text(c, shown, x, y + r * if (big) 0.50f else 0.66f, r * if (big) 0.28f else 0.27f, Color.WHITE, true)
        // odblask szkła
        stroke(r * 0.02f, Color.argb(45, 255, 255, 255))
        arc(c, x, y, r * 0.895f, 215f, 110f)
    }

    private fun f(v: Double) = String.format(Locale.forLanguageTag("pl"), "%.1f", v)

    fun draw(c: Canvas, a: Rect, d: CarData) {
        c.drawColor(Color.rgb(5, 5, 7))
        val s = minOf(a.width() / 800f, a.height() / 480f)
        c.save()
        c.translate(a.left + (a.width() - 800 * s) / 2, a.top + (a.height() - 480 * s) / 2)
        c.scale(s, s)

        d.powerKw?.let { maxKw = maxOf(maxKw, it) }
        val v = d.speed ?: 0
        val per100 = v > 5
        val cons = d.fuelLh?.let { if (per100) it / v * 100 else it }
        fuelUnit = if (per100) "l/100" else "l/h"

        dial(c, speed, d.speed?.toFloat(), d.speed?.toString() ?: "—")
        dial(c, rpm, d.rpm?.let { it / 1000f }, d.rpm?.toString() ?: "—")
        dial(c, power, d.powerKw?.toFloat(),
            d.powerKw?.let { (if (d.powerEstimated) "~" else "") + it.toInt() } ?: "—", "MAX ${maxKw.toInt()}")
        dial(c, volts, d.volts?.toFloat(), d.volts?.let { f(it) } ?: "—", "AKU")
        dial(c, Dial(fuel.x, fuel.y, fuel.r, 0f, 20f, 4, 5, fuelUnit),
            cons?.toFloat(), cons?.let { f(it) } ?: "—", "PALIWO")
        text(c, d.status, 400f, 40f, 16f, grey)
        c.restore()
    }

    private var fuelUnit = "l/100"
}
