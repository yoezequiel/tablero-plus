package com.yoezequiel.moto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val START = 150f
private const val SPAN = 240f
private const val MAX_RPM = 12000f
private const val REDLINE = 10000f

/** Arco de revoluciones con velocidad y marcha al centro. */
@Composable
fun Tachometer(rpm: Int?, speed: Int?, gear: Int?) {
    val measurer = rememberTextMeasurer()
    val revs = rpm ?: 0
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f / 0.86f)) {
        val r = min(size.width / 2f, size.height / 1.6f) * 0.9f
        val u = r / 100f
        val center = Offset(size.width / 2f, r + 10 * u)

        fun arc(color: Color, radius: Float, start: Float, sweep: Float, width: Float, cap: StrokeCap) = drawArc(
            color, start, sweep, false, center - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(width, cap = cap),
        )

        /** Texto centrado en x, apoyado en la línea base y. */
        fun label(value: String, x: Float, y: Float, height: Float, color: Color, weight: FontWeight = FontWeight.Medium) {
            val layout = measurer.measure(value, TextStyle(color = color, fontSize = height.toSp(), fontWeight = weight))
            drawText(layout, topLeft = Offset(x - layout.size.width / 2f, y - layout.firstBaseline))
        }

        arc(Line, r, START, SPAN, 6 * u, StrokeCap.Round)
        val fraction = (revs / MAX_RPM).coerceIn(0f, 1f)
        if (fraction > 0) arc(if (revs >= REDLINE) Accent else TextColor, r, START, SPAN * fraction, 6 * u, StrokeCap.Round)
        // inicio de la zona roja
        arc(Accent, r - 8 * u, START + SPAN * REDLINE / MAX_RPM, SPAN * (1 - REDLINE / MAX_RPM), 2 * u, StrokeCap.Butt)

        for (i in 0..MAX_RPM.toInt() / 1000 step 2) {
            val a = Math.toRadians((START + SPAN * i * 1000 / MAX_RPM).toDouble())
            label("$i", center.x + r * 0.78f * cos(a).toFloat(), center.y + r * 0.78f * sin(a).toFloat() + 3 * u, 8 * u, Muted)
        }

        label(speed?.toString() ?: "–", center.x, center.y + 14 * u, 62 * u, TextColor, FontWeight.Light)
        label("km/h", center.x, center.y + 28 * u, 9 * u, Muted)
        label("$revs rpm", center.x, center.y - 46 * u, 9 * u, Muted)
        val shown = when (gear) { null -> "–"; 0 -> "N"; else -> "$gear" }
        label(shown, center.x, center.y + 66 * u, 24 * u, if (gear == 0) Ok else TextColor)
        label("MARCHA", center.x, center.y + 78 * u, 8 * u, Muted)
    }
}

/** Nivel de gasolina en segmentos. */
@Composable
fun FuelBar(bars: Int?, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val level = bars ?: 0
        val total = maxOf(6, level)
        val gap = size.height * 0.6f
        val width = (size.width - gap * (total - 1)) / total
        repeat(total) { i ->
            val color = when {
                i >= level -> Line
                level <= 1 -> Accent
                level <= 2 -> Warn
                else -> TextColor
            }
            drawRoundRect(color, Offset(i * (width + gap), 0f), Size(width, size.height), CornerRadius(size.height / 2f))
        }
    }
}
