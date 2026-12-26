package com.acavdar.mikat.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.acavdar.mikat.ui.theme.LocalMikatColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * 60fps özel Canvas Horolojik Kıble & Pusula Kadranı:
 * - 360° derece çentikleri, 30° derece rakamları, Türkçe ana/ara yönler
 * - Kıble ibresi + Kâbe amblemi (veya Klasik Kuzey-Güney ibresi)
 * - Gündüz saatlerinde canlı Güneş azimut noktası
 * - Merkezde gerçek ivmeölçer/jiroskop verisiyle hareket eden Su Terazisi (Bubble Level)
 */
@Composable
fun HorologicalCompass(
    headingDeg: Float,
    qiblaBearingDeg: Float,
    isQiblaMode: Boolean,
    isAligned: Boolean,
    sunAzimuthDeg: Float?,
    pitchDeg: Float,
    rollDeg: Float,
    isLevel: Boolean,
    modifier: Modifier = Modifier
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.45f

        // Üst sabit hedef üçgeni (Lubber Line)
        val lubberPath = Path().apply {
            moveTo(cx, cy - r - r * 0.08f)
            lineTo(cx - r * 0.055f, cy - r + r * 0.015f)
            lineTo(cx + r * 0.055f, cy - r + r * 0.015f)
            close()
        }
        drawPath(lubberPath, color = if (isAligned && isQiblaMode) extras.aligned else extras.brass)

        // Dış çerçeve & hizalama halkası
        drawCircle(color = extras.dialBezel, radius = r, center = Offset(cx, cy))
        drawCircle(
            color = if (isAligned && isQiblaMode) extras.aligned else extras.border,
            radius = r - 2f,
            center = Offset(cx, cy),
            style = Stroke(width = if (isAligned && isQiblaMode) 7f else 3f)
        )

        // İç kadran zemini
        val faceR = r * 0.92f
        drawCircle(color = extras.dialFace, radius = faceR, center = Offset(cx, cy))
        drawCircle(
            color = extras.border,
            radius = faceR * 0.68f,
            center = Offset(cx, cy),
            style = Stroke(
                width = 1.6f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))
            )
        )

        // Dönen kadran grubu (-headingDeg kadar döner)
        rotate(degrees = -headingDeg, pivot = Offset(cx, cy)) {
            val tickOuter = faceR * 0.97f
            for (deg in 0 until 360 step 5) {
                val isMajor = deg % 30 == 0
                val isMid = deg % 15 == 0 && !isMajor
                val tickInner = when {
                    isMajor -> faceR * 0.87f
                    isMid -> faceR * 0.905f
                    else -> faceR * 0.93f
                }
                val rad = Math.toRadians((deg - 90).toDouble())
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                drawLine(
                    color = when {
                        deg == 0 -> extras.dialNorth
                        isMajor -> cs.onSurface.copy(alpha = 0.85f)
                        else -> cs.onSurfaceVariant.copy(alpha = 0.4f)
                    },
                    start = Offset(cx + tickOuter * cosA, cy + tickOuter * sinA),
                    end = Offset(cx + tickInner * cosA, cy + tickInner * sinA),
                    strokeWidth = if (isMajor) 3.2f else 1.7f,
                    cap = StrokeCap.Round
                )

                // 30° aralıklarla derece numaraları
                if (isMajor && deg % 90 != 0) {
                    val textR = faceR * 0.785f
                    val paint = Paint().apply {
                        isAntiAlias = true
                        color = cs.onSurfaceVariant.toArgb()
                        textSize = faceR * 0.082f
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.MONOSPACE
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        deg.toString(),
                        cx + textR * cosA,
                        cy + textR * sinA + paint.textSize * 0.35f,
                        paint
                    )
                }
            }

            // Ana ve Ara Yön Harfleri
            val cardinals = listOf(
                Triple(0, "K", extras.dialNorth),
                Triple(90, "D", cs.onSurface),
                Triple(180, "G", cs.onSurface),
                Triple(270, "B", cs.onSurface)
            )
            for ((deg, label, col) in cardinals) {
                val rad = Math.toRadians((deg - 90).toDouble())
                val lr = faceR * 0.77f
                val paint = Paint().apply {
                    isAntiAlias = true
                    color = col.toArgb()
                    textSize = faceR * 0.145f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    cx + lr * cos(rad).toFloat(),
                    cy + lr * sin(rad).toFloat() + paint.textSize * 0.36f,
                    paint
                )
            }

            val inters = listOf(45 to "KD", 135 to "GD", 225 to "GB", 315 to "KB")
            for ((deg, label) in inters) {
                val rad = Math.toRadians((deg - 90).toDouble())
                val lr = faceR * 0.63f
                val paint = Paint().apply {
                    isAntiAlias = true
                    color = cs.onSurfaceVariant.toArgb()
                    textSize = faceR * 0.095f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    cx + lr * cos(rad).toFloat(),
                    cy + lr * sin(rad).toFloat() + paint.textSize * 0.35f,
                    paint
                )
            }

            // İnce pusula yıldızı (arka plan derinliği)
            val starLen = faceR * 0.54f
            val starW = faceR * 0.055f
            val northStar = Path().apply {
                moveTo(cx, cy - starLen)
                lineTo(cx + starW, cy)
                lineTo(cx - starW, cy)
                close()
            }
            drawPath(northStar, color = extras.dialNorth.copy(alpha = 0.22f))
            val southStar = Path().apply {
                moveTo(cx, cy + starLen)
                lineTo(cx + starW, cy)
                lineTo(cx - starW, cy)
                close()
            }
            drawPath(southStar, color = cs.onSurface.copy(alpha = 0.14f))

            // Güneş Azimut Noktası (Gündüz saatlerinde)
            if (sunAzimuthDeg != null) {
                rotate(degrees = sunAzimuthDeg, pivot = Offset(cx, cy)) {
                    drawCircle(
                        color = extras.brass,
                        radius = faceR * 0.052f,
                        center = Offset(cx, cy - faceR * 0.94f)
                    )
                    drawCircle(
                        color = extras.dialFace,
                        radius = faceR * 0.052f,
                        center = Offset(cx, cy - faceR * 0.94f),
                        style = Stroke(width = 2.5f)
                    )
                }
            }

            if (isQiblaMode) {
                // Kıble İbresi + Kâbe Amblemi
                rotate(degrees = qiblaBearingDeg, pivot = Offset(cx, cy)) {
                    val needleColor = if (isAligned) extras.aligned else extras.brass
                    drawLine(
                        color = needleColor,
                        start = Offset(cx, cy),
                        end = Offset(cx, cy - faceR * 0.85f),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )
                    val tip = Path().apply {
                        moveTo(cx, cy - faceR * 0.95f)
                        lineTo(cx - faceR * 0.06f, cy - faceR * 0.80f)
                        lineTo(cx, cy - faceR * 0.84f)
                        lineTo(cx + faceR * 0.06f, cy - faceR * 0.80f)
                        close()
                    }
                    drawPath(tip, color = needleColor)

                    // Kâbe Rozeti (derece rakamlarıyla çakışmayacak şekilde iç halkada)
                    val badgeY = cy - faceR * 0.52f
                    val badgeR = faceR * 0.11f
                    drawCircle(color = cs.primary, radius = badgeR, center = Offset(cx, badgeY))
                    drawCircle(
                        color = needleColor,
                        radius = badgeR,
                        center = Offset(cx, badgeY),
                        style = Stroke(width = 3f)
                    )
                    val boxS = badgeR * 0.88f
                    drawRoundRect(
                        color = Color(0xFF181B1A),
                        topLeft = Offset(cx - boxS / 2f, badgeY - boxS / 2f),
                        size = Size(boxS, boxS),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                    drawLine(
                        color = Color(0xFFE8C36C),
                        start = Offset(cx - boxS / 2f, badgeY - boxS * 0.16f),
                        end = Offset(cx + boxS / 2f, badgeY - boxS * 0.16f),
                        strokeWidth = 2.6f
                    )
                }
            } else {
                // Klasik Pusula İbresi
                val nPath = Path().apply {
                    moveTo(cx, cy - faceR * 0.72f)
                    lineTo(cx + faceR * 0.065f, cy)
                    lineTo(cx - faceR * 0.065f, cy)
                    close()
                }
                val sPath = Path().apply {
                    moveTo(cx, cy + faceR * 0.72f)
                    lineTo(cx + faceR * 0.065f, cy)
                    lineTo(cx - faceR * 0.065f, cy)
                    close()
                }
                drawPath(nPath, color = extras.dialNorth)
                drawPath(sPath, color = cs.onSurfaceVariant.copy(alpha = 0.55f))
            }
        }

        // Merkez Canlı Su Terazisi (Gerçek Pitch & Roll)
        val levelR = faceR * 0.155f
        drawCircle(color = cs.surface.copy(alpha = 0.94f), radius = levelR, center = Offset(cx, cy))
        drawCircle(
            color = if (isLevel) extras.aligned else extras.border,
            radius = levelR,
            center = Offset(cx, cy),
            style = Stroke(width = 2.4f)
        )
        drawCircle(
            color = if (isLevel) extras.aligned else extras.brass,
            radius = levelR * 0.38f,
            center = Offset(cx, cy),
            style = Stroke(
                width = 1.6f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
            )
        )
        val maxOff = levelR * 0.62f
        val dx = ((rollDeg / 35f) * maxOff).coerceIn(-maxOff, maxOff)
        val dy = ((pitchDeg / 35f) * maxOff).coerceIn(-maxOff, maxOff)
        drawCircle(
            color = if (isLevel) extras.aligned else extras.warn,
            radius = levelR * 0.27f,
            center = Offset(cx + dx, cy + dy)
        )
    }
}
