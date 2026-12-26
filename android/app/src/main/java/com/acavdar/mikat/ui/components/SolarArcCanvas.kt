package com.acavdar.mikat.ui.components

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
import androidx.compose.ui.unit.dp

/**
 * Günün güneş yayını ve anlık güneş konumunu gösteren minimalist yay bileşeni.
 */
@Composable
fun SolarArcCanvas(
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        val padX = 14f
        val baseY = size.height - 10f
        val midX = size.width / 2f
        val ctrlY = -size.height * 0.35f

        // Ufuk çizgisi
        drawLine(
            color = Color.White.copy(alpha = 0.25f),
            start = Offset(padX - 6f, baseY),
            end = Offset(size.width - padX + 6f, baseY),
            strokeWidth = 2f
        )

        // Kesikli tam güneş yayı
        val fullPath = Path().apply {
            moveTo(padX, baseY)
            quadraticBezierTo(midX, ctrlY, size.width - padX, baseY)
        }
        drawPath(
            path = fullPath,
            color = Color.White.copy(alpha = 0.24f),
            style = Stroke(
                width = 3.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
            )
        )

        // İlerlenen bölüm (altın yay)
        val t = progress.coerceIn(0f, 1f)
        val steps = 32
        val progPath = Path().apply {
            moveTo(padX, baseY)
            for (i in 1..steps) {
                val u = t * (i.toFloat() / steps)
                val mu = 1f - u
                val x = mu * mu * padX + 2f * mu * u * midX + u * u * (size.width - padX)
                val y = mu * mu * baseY + 2f * mu * u * ctrlY + u * u * baseY
                lineTo(x, y)
            }
        }
        drawPath(
            path = progPath,
            color = accentColor,
            style = Stroke(width = 5f, cap = StrokeCap.Round)
        )

        // Güneş küresi
        val mt = 1f - t
        val orbX = mt * mt * padX + 2f * mt * t * midX + t * t * (size.width - padX)
        val orbY = mt * mt * baseY + 2f * mt * t * ctrlY + t * t * baseY
        drawCircle(color = accentColor.copy(alpha = 0.32f), radius = 15f, center = Offset(orbX, orbY))
        drawCircle(color = accentColor, radius = 8.5f, center = Offset(orbX, orbY))
    }
}
