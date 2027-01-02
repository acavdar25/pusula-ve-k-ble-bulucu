package com.acavdar.mikat.core

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.acavdar.mikat.R
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class ShareCardTheme(
    val titleTr: String,
    val titleEn: String,
    val bgCenter: Int,
    val bgEdge: Int,
    val borderPrimary: Int,
    val borderInner: Int,
    val textPrimary: Int,
    val textArabic: Int,
    val textMuted: Int,
    val badgeBg: Int,
    val badgeText: Int
) {
    EMERALD_GOLD(
        titleTr = "Zümrüt & Altın",
        titleEn = "Emerald & Gold",
        bgCenter = 0xFF1A4336.toInt(),
        bgEdge = 0xFF0A2019.toInt(),
        borderPrimary = 0xFFD9B266.toInt(),
        borderInner = 0x80D9B266.toInt(),
        textPrimary = 0xFFFBF7EE.toInt(),
        textArabic = 0xFFF7E4B6.toInt(),
        textMuted = 0xFFD8C294.toInt(),
        badgeBg = 0x26D9B266.toInt(),
        badgeText = 0xFFEAC87A.toInt()
    ),
    MUSHAF_CREAM(
        titleTr = "Mushaf Krem",
        titleEn = "Mushaf Cream",
        bgCenter = 0xFFFDF8EC.toInt(),
        bgEdge = 0xFFEDE0C4.toInt(),
        borderPrimary = 0xFF9C7230.toInt(),
        borderInner = 0x739C7230.toInt(),
        textPrimary = 0xFF2B2012.toInt(),
        textArabic = 0xFF5A3B12.toInt(),
        textMuted = 0xFF7D5D2E.toInt(),
        badgeBg = 0x1F9C7230.toInt(),
        badgeText = 0xFF7D5314.toInt()
    ),
    NIGHT_NAVY(
        titleTr = "Gece Lacivert",
        titleEn = "Night Navy",
        bgCenter = 0xFF162945.toInt(),
        bgEdge = 0xFF081222.toInt(),
        borderPrimary = 0xFFE2BE73.toInt(),
        borderInner = 0x789CC4F5.toInt(),
        textPrimary = 0xFFF2F6FC.toInt(),
        textArabic = 0xFFF5DFAA.toInt(),
        textMuted = 0xFFAEC8E8.toInt(),
        badgeBg = 0x249CC4F5.toInt(),
        badgeText = 0xFFE7C87E.toInt()
    )
}

/**
 * Günün Ayeti, Hadisi veya Vaktin Duası için yüksek çözünürlüklü (1080×1350)
 * tezhip çift çerçeveli, köşe süslemeli ve 8 köşeli yıldızlı görsel PNG paylaşım kartı üretici.
 */
object ShareCardGenerator {

    fun renderCardBitmap(
        context: Context,
        theme: ShareCardTheme,
        badge: String,
        arabic: String?,
        quote: String,
        source: String,
        footerBrand: String = "İKRA NAMAZ"
    ): Bitmap {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // 1) Radyal zengin arka plan
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.36f, h * 0.78f,
                theme.bgCenter, theme.bgEdge,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // 2) Arka planda çok hafif geometrik Selçuklu yıldız filigranı
        drawWatermarkStar(canvas, w * 0.5f, h * 0.50f, 340f, theme.borderPrimary, alpha = 18)

        // 3) Dış ve iç çift tezhip çerçevesi
        val outerMargin = 46f
        val innerMargin = 68f
        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.borderPrimary
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
        }
        canvas.drawRoundRect(
            RectF(outerMargin, outerMargin, w - outerMargin, h - outerMargin),
            34f, 34f, outerBorderPaint
        )

        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.borderInner
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        canvas.drawRoundRect(
            RectF(innerMargin, innerMargin, w - innerMargin, h - innerMargin),
            22f, 22f, innerBorderPaint
        )

        // 4) Dört köşe Osmanlı/Selçuklu kemer süslemeleri
        val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.borderPrimary
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
        }
        val cornerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.borderPrimary
            style = Paint.Style.FILL
        }
        drawCornerOrnament(canvas, innerMargin + 6f, innerMargin + 6f, 1f, 1f, cornerPaint, cornerDotPaint)
        drawCornerOrnament(canvas, w - innerMargin - 6f, innerMargin + 6f, -1f, 1f, cornerPaint, cornerDotPaint)
        drawCornerOrnament(canvas, innerMargin + 6f, h - innerMargin - 6f, 1f, -1f, cornerPaint, cornerDotPaint)
        drawCornerOrnament(canvas, w - innerMargin - 6f, h - innerMargin - 6f, -1f, -1f, cornerPaint, cornerDotPaint)

        // 5) Üst ve alt orta 8 köşeli tezhip yıldızı
        drawSmallEightStar(canvas, w * 0.5f, outerMargin, 19f, theme.borderPrimary, theme.bgEdge)
        drawSmallEightStar(canvas, w * 0.5f, h - outerMargin, 19f, theme.borderPrimary, theme.bgEdge)

        // 6) Üst rozet ("GÜNÜN AYETİ" / "GÜNÜN HADİSİ" / "VAKTİN DUASI")
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.badgeText
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
            textAlign = Paint.Align.CENTER
        }
        val badgeLabel = badge.uppercase()
        val badgeW = (badgeTextPaint.measureText(badgeLabel) + 74f).coerceAtMost(w - 220f)
        val badgeTop = 132f
        val badgeH = 56f
        val badgeRect = RectF(w * 0.5f - badgeW * 0.5f, badgeTop, w * 0.5f + badgeW * 0.5f, badgeTop + badgeH)
        canvas.drawRoundRect(
            badgeRect, 28f, 28f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.badgeBg; style = Paint.Style.FILL }
        )
        canvas.drawRoundRect(
            badgeRect, 28f, 28f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.borderInner
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
        )
        val badgeBaseline = badgeRect.centerY() - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
        canvas.drawText(badgeLabel, w * 0.5f, badgeBaseline, badgeTextPaint)

        // 7) İçerik bloğunu dikeyde tam ortalayarak çiz (Arapça + Ayırıcı + Türkçe Metin + Kaynak)
        val contentWidth = (w - 220).coerceAtLeast(500)
        val cleanArabic = arabic?.takeIf { it.isNotBlank() }?.let { QuranRepository.formatTurkishMushafArabic(it) }

        val arabicTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.mushaf_hamdullah)
        }.getOrNull() ?: Typeface.SERIF

        val arabicSize = when {
            cleanArabic == null -> 0f
            cleanArabic.length > 180 -> 40f
            cleanArabic.length > 110 -> 46f
            else -> 54f
        }
        val arabicLayout = cleanArabic?.let { ar ->
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textArabic
                textSize = arabicSize
                typeface = arabicTypeface
            }
            StaticLayout.Builder.obtain(ar, 0, ar.length, tp, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(10f, 1.28f)
                .build()
        }

        val quoteDisplay = "“${quote.trim().trim('“', '”', '"')}”"
        val quoteSize = when {
            quoteDisplay.length > 260 -> 34f
            quoteDisplay.length > 170 -> 39f
            quoteDisplay.length > 110 -> 44f
            else -> 48f
        }
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = quoteSize
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val quoteLayout = StaticLayout.Builder.obtain(quoteDisplay, 0, quoteDisplay.length, quotePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(8f, 1.25f)
            .build()

        val sourcePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textMuted
            textSize = 29f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sourceLayout = StaticLayout.Builder.obtain("— $source", 0, source.length + 2, sourcePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(4f, 1.15f)
            .build()

        val arabicGap = if (arabicLayout != null) 46f else 0f
        val dividerHeight = if (arabicLayout != null) 34f else 0f
        val sourceGap = 44f
        val totalContentH = (arabicLayout?.height?.toFloat() ?: 0f) +
            arabicGap + dividerHeight +
            quoteLayout.height.toFloat() +
            sourceGap + sourceLayout.height.toFloat()

        val availableTop = badgeRect.bottom + 36f
        val availableBottom = h - 188f
        var y = (availableTop + ((availableBottom - availableTop) - totalContentH) * 0.5f)
            .coerceAtLeast(availableTop)

        if (arabicLayout != null) {
            canvas.save()
            canvas.translate((w - contentWidth) * 0.5f, y)
            arabicLayout.draw(canvas)
            canvas.restore()
            y += arabicLayout.height + 24f

            // Zarif yatay altın ayırıcı
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.borderInner
                strokeWidth = 2.2f
            }
            val midY = y + dividerHeight * 0.5f
            canvas.drawLine(w * 0.5f - 140f, midY, w * 0.5f - 26f, midY, divPaint)
            canvas.drawLine(w * 0.5f + 26f, midY, w * 0.5f + 140f, midY, divPaint)
            canvas.drawCircle(w * 0.5f, midY, 5.5f, cornerDotPaint)
            y += dividerHeight + 22f
        }

        canvas.save()
        canvas.translate((w - contentWidth) * 0.5f, y)
        quoteLayout.draw(canvas)
        canvas.restore()
        y += quoteLayout.height + sourceGap

        canvas.save()
        canvas.translate((w - contentWidth) * 0.5f, y)
        sourceLayout.draw(canvas)
        canvas.restore()

        // 8) Alt imza şeridi ("☽ İKRA NAMAZ ☾")
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textMuted
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.22f
            textAlign = Paint.Align.CENTER
            alpha = 210
        }
        canvas.drawText("✦  $footerBrand  ✦", w * 0.5f, h - 108f, footerPaint)

        return bmp
    }

    fun renderAndShareCard(
        context: Context,
        theme: ShareCardTheme,
        badge: String,
        arabic: String?,
        quote: String,
        source: String,
        footerBrand: String = "İKRA NAMAZ"
    ): Boolean = runCatching {
        val bitmap = renderCardBitmap(context, theme, badge, arabic, quote, source, footerBrand)
        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        val outFile = File(dir, "ikra_paylasim_karti.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 96, fos)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "$quote\n— $source ($footerBrand)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Paylaş").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    fun sharePlainText(
        context: Context,
        badge: String,
        arabic: String?,
        quote: String,
        source: String,
        footerBrand: String = "İkra Namaz"
    ) {
        val body = buildString {
            append("✦ $badge ✦\n\n")
            if (!arabic.isNullOrBlank()) {
                append(QuranRepository.formatTurkishMushafArabic(arabic, QuranFontStyle.SCHEHERAZADE))
                append("\n\n")
            }
            append("“${quote.trim()}”\n— $source\n\n$footerBrand")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(
            Intent.createChooser(intent, "Paylaş").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    private fun drawCornerOrnament(
        canvas: Canvas,
        ox: Float,
        oy: Float,
        dx: Float,
        dy: Float,
        strokePaint: Paint,
        dotPaint: Paint
    ) {
        val arm = 54f
        val path = Path().apply {
            moveTo(ox, oy + dy * arm)
            lineTo(ox, oy + dy * 14f)
            quadTo(ox, oy, ox + dx * 14f, oy)
            lineTo(ox + dx * arm, oy)
        }
        canvas.drawPath(path, strokePaint)
        canvas.drawCircle(ox + dx * 20f, oy + dy * 20f, 5.5f, dotPaint)
    }

    private fun drawSmallEightStar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        strokeColor: Int,
        fillColor: Int
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val path = buildStarPath(cx, cy, radius, radius * 0.56f, 8)
        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, strokePaint)
        canvas.drawCircle(cx, cy, 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = strokeColor })
    }

    private fun drawWatermarkStar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        alpha: Int
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.alpha = alpha
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
        }
        canvas.drawPath(buildStarPath(cx, cy, radius, radius * 0.66f, 8), p)
        canvas.drawCircle(cx, cy, radius * 0.44f, p)
    }

    private fun buildStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float, points: Int): Path {
        val path = Path()
        val total = points * 2
        for (i in 0 until total) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = (i * PI / points) - PI / 2.0
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}
