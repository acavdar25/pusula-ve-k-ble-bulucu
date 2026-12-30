package com.acavdar.mikat.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/**
 * Çift Güneşli Gökyüzü Yayı:
 * - Parlayan güneş: Şu anki saatteki gökyüzü konumu
 * - Kesikli halka güneş: Bir sonraki namaz vaktindeki hedef konum
 * - Altın yay: Şu anki güneşten sıradaki vaktin güneşine ilerleme çizgisi
 */
@Composable
fun SolarArcCanvas(
    nowFraction: Float,
    nextFraction: Float,
    isDayNow: Boolean,
    isDayNext: Boolean,
    nowLabel: String,
    nextLabel: String,
    sunriseLabel: String,
    sunsetLabel: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        val padX = 22f
        val baseY = size.height - 22f
        val midX = size.width / 2f
        val ctrlY = 6f
        val rightX = size.width - padX

        fun pointOnDayArc(t: Float): Offset {
            val u = t.coerceIn(0f, 1f)
            val mu = 1f - u
            val x = mu * mu * padX + 2f * mu * u * midX + u * u * rightX
            val y = mu * mu * baseY + 2f * mu * u * ctrlY + u * u * baseY
            return Offset(x, y)
        }

        fun pointOnSky(frac: Float, isDay: Boolean): Offset {
            val u = frac.coerceIn(0f, 1f)
            return if (isDay) {
                pointOnDayArc(u)
            } else {
                val x = padX + u * (rightX - padX)
                val y = baseY + (sin(u * Math.PI).toFloat() * 11f)
                Offset(x, y)
            }
        }

        // Ufuk çizgisi (kesikli)
        drawLine(
            color = Color.White.copy(alpha = 0.25f),
            start = Offset(padX - 10f, baseY),
            end = Offset(rightX + 10f, baseY),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        )

        // Tam gün yayı (silik)
        val fullPath = Path().apply {
            moveTo(padX, baseY)
            quadraticTo(midX, ctrlY, rightX, baseY)
        }
        drawPath(
            path = fullPath,
            color = Color.White.copy(alpha = 0.22f),
            style = Stroke(width = 3f)
        )

        // Şu anki güneş ile sıradaki namaz vaktindeki güneş arasındaki parlak altın yay
        if (isDayNow && isDayNext && nextFraction >= nowFraction) {
            val segPath = Path()
            val steps = 20
            for (i in 0..steps) {
                val tt = nowFraction + (nextFraction - nowFraction) * (i.toFloat() / steps)
                val pt = pointOnDayArc(tt)
                if (i == 0) segPath.moveTo(pt.x, pt.y) else segPath.lineTo(pt.x, pt.y)
            }
            drawPath(
                path = segPath,
                color = accentColor,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )
        }

        val pNow = pointOnSky(nowFraction, isDayNow)
        val pNext = pointOnSky(nextFraction, isDayNext)

        // 2. Güneş: Bir sonraki vakitteki hedef konum (kesikli halka)
        drawCircle(
            color = accentColor.copy(alpha = 0.16f),
            radius = 12f,
            center = pNext
        )
        drawCircle(
            color = accentColor,
            radius = 11f,
            center = pNext,
            style = Stroke(
                width = 2.4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
            )
        )

        // 1. Güneş: Şu anki canlı konum (parlayan küre)
        val nowCoreColor = if (isDayNow) Color(0xFFFFF4C2) else Color(0xFFDCEBFF)
        val nowGlowColor = if (isDayNow) accentColor else Color(0xFF9AC5FF)
        drawCircle(color = nowGlowColor.copy(alpha = 0.32f), radius = 19f, center = pNow)
        drawCircle(color = nowCoreColor, radius = 9.5f, center = pNow)
        drawCircle(color = nowGlowColor, radius = 9.5f, center = pNow, style = Stroke(width = 2f))

        // Metin etiketleri (Android Canvas native text — keskin ve çakışmasız)
        val density = this.density
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(235, 255, 255, 255)
            textSize = 10.5f * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val nextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(235, 245, 220, 155)
            textSize = 10f * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val horizonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(175, 247, 244, 236)
            textSize = 9.5f * density
        }

        val minX = 48f * density / 2f
        val maxX = size.width - minX

        val nowLabelX = pNow.x.coerceIn(minX, maxX)
        val nowLabelY = (pNow.y - 16f * density / 2f).coerceAtLeast(12f * density)
        drawContext.canvas.nativeCanvas.drawText(nowLabel, nowLabelX, nowLabelY, labelPaint)

        val nextLabelX = pNext.x.coerceIn(minX, maxX)
        var nextLabelY = (pNext.y - 15f * density / 2f).coerceAtLeast(12f * density)
        if (abs(nextLabelX - nowLabelX) < 70f * density && abs(nextLabelY - nowLabelY) < 16f * density) {
            nextLabelY = (pNext.y + 20f * density / 2f).coerceAtMost(baseY - 4f)
        }
        drawContext.canvas.nativeCanvas.drawText(nextLabel, nextLabelX, nextLabelY, nextPaint)

        // Ufuk altı Güneş / Akşam saat etiketleri
        horizonPaint.textAlign = Paint.Align.LEFT
        drawContext.canvas.nativeCanvas.drawText(sunriseLabel, padX - 8f, size.height - 3f, horizonPaint)
        horizonPaint.textAlign = Paint.Align.RIGHT
        drawContext.canvas.nativeCanvas.drawText(sunsetLabel, rightX + 8f, size.height - 3f, horizonPaint)
    }
}
