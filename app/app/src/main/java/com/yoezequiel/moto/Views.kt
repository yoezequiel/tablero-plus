package com.yoezequiel.moto

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

val BG = Color.parseColor("#0F1113")
val SURFACE = Color.parseColor("#181B1F")
val LINE = Color.parseColor("#2A2E35")
val TEXT = Color.parseColor("#F1F2F4")
val SECOND = Color.parseColor("#969DA8")
val ACCENT = Color.parseColor("#D2372F")
val OK = Color.parseColor("#4CC38A")
val WARN = Color.parseColor("#E5A23D")

val LIGHT: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

/** Arco de revoluciones con velocidad y marcha al centro. */
class Gauge(context: Context) : View(context) {
    private var rpm = 0
    private var speed: Int? = null
    private var gear: Int? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    fun show(newRpm: Int?, newSpeed: Int?, newGear: Int?) {
        rpm = newRpm ?: 0
        speed = newSpeed
        gear = newGear
        invalidate()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        setMeasuredDimension(width, (width * 0.78f).toInt())
    }

    override fun onDraw(c: Canvas) {
        val r = min(width / 2f, height / 1.6f) * 0.9f
        val u = r / 100f
        val cx = width / 2f
        val cy = r + 10 * u
        box.set(cx - r, cy - r, cx + r, cy + r)

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 6 * u
        paint.color = LINE
        c.drawArc(box, START, SPAN, false, paint)
        val fraction = (rpm / MAX).coerceIn(0f, 1f)
        if (fraction > 0) {
            paint.color = if (rpm >= REDLINE) ACCENT else TEXT
            c.drawArc(box, START, SPAN * fraction, false, paint)
        }
        // inicio de la zona roja
        paint.strokeCap = Paint.Cap.BUTT
        paint.color = ACCENT
        paint.strokeWidth = 2 * u
        box.inset(8 * u, 8 * u)
        c.drawArc(box, START + SPAN * REDLINE / MAX, SPAN * (1 - REDLINE / MAX), false, paint)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = MEDIUM
        paint.textSize = 8 * u
        paint.color = SECOND
        for (i in 0..MAX.toInt() / 1000 step 2) {
            val a = Math.toRadians((START + SPAN * i * 1000 / MAX).toDouble())
            c.drawText("$i", cx + r * 0.78f * cos(a).toFloat(), cy + r * 0.78f * sin(a).toFloat() + 3 * u, paint)
        }

        paint.color = TEXT
        paint.typeface = LIGHT
        paint.textSize = 62 * u
        c.drawText(speed?.toString() ?: "–", cx, cy + 14 * u, paint)
        paint.typeface = MEDIUM
        paint.color = SECOND
        paint.textSize = 9 * u
        c.drawText("km/h", cx, cy + 28 * u, paint)
        c.drawText("$rpm rpm", cx, cy - 46 * u, paint)

        val g = gear
        paint.color = if (g == 0) OK else TEXT
        paint.textSize = 24 * u
        c.drawText(if (g == null) "–" else if (g == 0) "N" else "$g", cx, cy + 66 * u, paint)
        paint.color = SECOND
        paint.textSize = 8 * u
        c.drawText("MARCHA", cx, cy + 78 * u, paint)
    }

    private companion object {
        const val START = 150f
        const val SPAN = 240f
        const val MAX = 12000f
        const val REDLINE = 10000f
    }
}

/** Nivel de gasolina en segmentos. */
class FuelBar(context: Context) : View(context) {
    var bars: Int? = null
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    override fun onMeasure(widthSpec: Int, heightSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), (8 * resources.displayMetrics.density).toInt())

    override fun onDraw(c: Canvas) {
        val level = bars ?: 0
        val total = maxOf(6, level)
        val gap = height * 0.6f
        val w = (width - gap * (total - 1)) / total
        for (i in 0 until total) {
            paint.color = when {
                i >= level -> LINE
                level <= 1 -> ACCENT
                level <= 2 -> WARN
                else -> TEXT
            }
            box.set(i * (w + gap), 0f, i * (w + gap) + w, height.toFloat())
            c.drawRoundRect(box, height / 2f, height / 2f, paint)
        }
    }
}
