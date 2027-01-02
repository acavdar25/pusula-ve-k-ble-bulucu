package com.acavdar.mikat.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class CelestialTick(
    val phase: Float, // 0..1 gündüz (Güneş->Akşam), 1..2 gece (Akşam->Güneş)
    val label: String
)

/**
 * Sade, yazısız 24 Saatlik Gündüz & Yıldızlı Gece Gök Kubbesi:
 * - Üst kubbe: Gündüz yayı (Güneş -> Öğle -> İkindi -> Akşam)
 * - Alt kubbe: Yıldızlı Gece yayı (Akşam -> Yatsı -> Gece Yarısı -> İmsak -> Güneş)
 * - Şu anki gök cismi: Gündüz ışınlı Güneş, gece parlayan Hilâl
 * - Sıradaki vakit: Kesikli hedef Güneş/Hilâl + iki konum arasında parlayan ilerleme yayı
 */
@Composable
fun SolarArcCanvas(
    nowFraction: Float,
    nextFraction: Float,
    isDayNow: Boolean,
    isDayNext: Boolean,
    nowLabel: String = "",
    nextLabel: String = "",
    sunriseLabel: String = "",
    sunsetLabel: String = "",
    dayWatermark: String = "",
    nightWatermark: String = "",
    prayerTicks: List<CelestialTick> = emptyList(),
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(88.dp)
    ) {
        val density = this.density
        val padX = 18f * density / 2f + 14f
        val cx = size.width / 2f
        val horizonY = size.height * 0.50f
        val rx = (size.width / 2f - padX).coerceAtLeast(40f)
        val ryDay = (horizonY - 12f * density / 1.5f).coerceAtLeast(20f)
        val ryNight = (size.height - horizonY - 12f * density / 1.5f).coerceAtLeast(20f)

        fun orbitPhase(frac: Float, isDay: Boolean): Float =
            if (isDay) frac.coerceIn(0f, 1f) else 1f + frac.coerceIn(0f, 1f)

        fun pointOnOrbit(phase: Float): Offset {
            val norm = ((phase % 2f) + 2f) % 2f
            val theta = PI * (1.0 - norm)
            val cosT = cos(theta).toFloat()
            val sinT = sin(theta).toFloat()
            val ry = if (sinT >= 0f) ryDay else ryNight
            return Offset(cx + rx * cosT, horizonY - ry * sinT)
        }

        // 1) Üst Gündüz Kubbesi atmosfer ışığı
        val dayDomePath = Path().apply {
            for (i in 0..40) {
                val pt = pointOnOrbit(i / 40f)
                if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
            }
            close()
        }
        drawPath(
            path = dayDomePath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = if (isDayNow) 0.24f else 0.10f),
                    Color.White.copy(alpha = 0.03f)
                ),
                startY = horizonY - ryDay,
                endY = horizonY
            )
        )

        // 2) Alt Gece Yıldızlı Kubbesi derin lacivert dolgu
        val nightDomePath = Path().apply {
            for (i in 0..40) {
                val pt = pointOnOrbit(1f + i / 40f)
                if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
            }
            close()
        }
        drawPath(
            path = nightDomePath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF071324).copy(alpha = if (!isDayNow) 0.45f else 0.30f),
                    Color(0xFF0C2240).copy(alpha = if (!isDayNow) 0.70f else 0.46f)
                ),
                startY = horizonY,
                endY = horizonY + ryNight
            )
        )

        // 3) Gece kubbesinde zarif yıldızlar
        val stars = listOf(
            Triple(-0.64f, 0.32f, 1.5f),
            Triple(-0.44f, 0.62f, 2.0f),
            Triple(-0.22f, 0.42f, 1.4f),
            Triple(-0.04f, 0.76f, 2.2f),
            Triple(0.16f, 0.54f, 1.5f),
            Triple(0.36f, 0.70f, 1.9f),
            Triple(0.50f, 0.36f, 1.5f),
            Triple(0.68f, 0.26f, 1.3f),
            Triple(-0.52f, 0.16f, 1.2f),
            Triple(0.24f, 0.20f, 1.3f)
        )
        for ((sx, sy, sr) in stars) {
            val px = cx + sx * rx
            val py = horizonY + sy * ryNight
            val alpha = if (!isDayNow) 0.88f else 0.55f
            drawCircle(
                color = Color(0xFFFFF3C7).copy(alpha = alpha),
                radius = sr * (density / 2f).coerceAtLeast(1f),
                center = Offset(px, py)
            )
        }

        // 4) İnce Ufuk Çizgisi (Gündüz / Gece ayrımı)
        drawLine(
            color = Color.White.copy(alpha = 0.30f),
            start = Offset(cx - rx - 8f, horizonY),
            end = Offset(cx + rx + 8f, horizonY),
            strokeWidth = 1.6f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        )

        // 5) 24 Saatlik Yörünge Çizgisi
        val dayArcStroke = Path().apply {
            for (i in 0..40) {
                val pt = pointOnOrbit(i / 40f)
                if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
            }
        }
        drawPath(
            path = dayArcStroke,
            color = accentColor.copy(alpha = if (isDayNow) 0.45f else 0.24f),
            style = Stroke(width = 2.6f)
        )

        val nightArcStroke = Path().apply {
            for (i in 0..40) {
                val pt = pointOnOrbit(1f + i / 40f)
                if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
            }
        }
        drawPath(
            path = nightArcStroke,
            color = Color(0xFF9AC5FF).copy(alpha = if (!isDayNow) 0.52f else 0.30f),
            style = Stroke(width = 2.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
        )

        // 6) Ara namaz vakti işaret noktaları
        for (tick in prayerTicks) {
            val pt = pointOnOrbit(tick.phase)
            val tickIsDay = tick.phase <= 1f
            drawCircle(
                color = (if (tickIsDay) accentColor else Color(0xFF9AC5FF)).copy(alpha = 0.65f),
                radius = 3.2f * (density / 2f).coerceAtLeast(1f),
                center = pt
            )
        }

        // 7) Şu An -> Sıradaki Vakit parlak ilerleme yayı
        val pNowPhase = orbitPhase(nowFraction, isDayNow)
        val pNextPhase = orbitPhase(nextFraction, isDayNext)
        val deltaPhase = ((pNextPhase - pNowPhase) % 2f + 2f) % 2f
        if (deltaPhase in 0.005f..1.45f) {
            val segPath = Path()
            val steps = 32
            for (i in 0..steps) {
                val pt = pointOnOrbit(pNowPhase + deltaPhase * (i.toFloat() / steps))
                if (i == 0) segPath.moveTo(pt.x, pt.y) else segPath.lineTo(pt.x, pt.y)
            }
            val segColor = when {
                isDayNow && isDayNext -> accentColor
                !isDayNow && !isDayNext -> Color(0xFF8CC5FF)
                else -> Color(0xFFF6C270)
            }
            drawPath(
                path = segPath,
                color = segColor,
                style = Stroke(width = 4.8f, cap = StrokeCap.Round)
            )
        }

        val pNow = pointOnOrbit(pNowPhase)
        val pNext = pointOnOrbit(pNextPhase)
        val bodyScale = (density / 2.55f).coerceAtLeast(0.86f)

        // 8) Sıradaki Vakit Gök Cismi (Kesikli halka + mini güneş/hilâl)
        val nextTint = if (isDayNext) accentColor else Color(0xFF9ED0FF)
        drawCircle(color = nextTint.copy(alpha = 0.18f), radius = 14.5f * bodyScale, center = pNext)
        drawCircle(
            color = nextTint,
            radius = 12.2f * bodyScale,
            center = pNext,
            style = Stroke(width = 2.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.5f, 4f)))
        )
        if (isDayNext) {
            drawCircle(color = nextTint.copy(alpha = 0.94f), radius = 5.4f * bodyScale, center = pNext)
        } else {
            drawCrescentIcon(center = pNext, radius = 6.8f * bodyScale, color = nextTint, cutoutColor = Color(0xFF10243B))
        }

        // 9) Şu Anki Canlı Gök Cismi (Gündüz ışınlı Güneş, gece parlayan Hilâl)
        if (isDayNow) {
            drawSunIcon(center = pNow, radius = 10.6f * bodyScale, coreColor = Color(0xFFFFF5C8), glowColor = accentColor)
        } else {
            drawCircle(color = Color(0xFF9AC5FF).copy(alpha = 0.34f), radius = 21.5f * bodyScale, center = pNow)
            drawCrescentIcon(center = pNow, radius = 11.6f * bodyScale, color = Color(0xFFFFF3C7), cutoutColor = Color(0xFF0E2138))
        }
    }
}

private fun DrawScope.drawSunIcon(center: Offset, radius: Float, coreColor: Color, glowColor: Color) {
    drawCircle(color = glowColor.copy(alpha = 0.32f), radius = radius * 2.10f, center = center)
    for (i in 0 until 8) {
        val a = (i * 45.0) * PI / 180.0
        val inner = radius * 1.24f
        val outer = radius * 1.66f
        drawLine(
            color = glowColor.copy(alpha = 0.94f),
            start = Offset(center.x + (cos(a) * inner).toFloat(), center.y + (sin(a) * inner).toFloat()),
            end = Offset(center.x + (cos(a) * outer).toFloat(), center.y + (sin(a) * outer).toFloat()),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
    }
    drawCircle(color = coreColor, radius = radius, center = center)
    drawCircle(color = glowColor, radius = radius, center = center, style = Stroke(width = 2.0f))
}

private fun DrawScope.drawCrescentIcon(center: Offset, radius: Float, color: Color, cutoutColor: Color) {
    drawCircle(color = color, radius = radius, center = center)
    drawCircle(
        color = cutoutColor,
        radius = radius * 0.82f,
        center = Offset(center.x + radius * 0.38f, center.y - radius * 0.22f)
    )
    drawCircle(
        color = color.copy(alpha = 0.92f),
        radius = (radius * 0.18f).coerceAtLeast(1.6f),
        center = Offset(center.x + radius * 0.52f, center.y - radius * 0.32f)
    )
}
