package com.acavdar.mikat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acavdar.mikat.R
import com.acavdar.mikat.core.*
import com.acavdar.mikat.notifications.StreamAudioPlayer
import com.acavdar.mikat.ui.theme.LocalMikatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class IbadetSection(val label: String, val subtitle: String) {
    CEVSEN("Cevşen", "Cevşenü'l-Kebîr & Büyük Cevşen"),
    TESBIHAT("Tesbihat", "5 Vakit Namaz Tesbihatı"),
    ZIKIR("Zikir & Kaza", "Tesbih Zikirmatik & Kaza"),
    ESMA("99 İsim", "Esmâü'l-Hüsnâ & Faziletleri"),
    DUA_ILMIHAL("Dua & İlmihal", "Dualar & Pratik İlmihal"),
    IMSAKIYE("İmsakiye", "Aylık İmsakiye & Oruç")
}

/**
 * Dikey kaydırmayı bozmadan sağa kaydırma hareketiyle bir önceki menüye dönmeyi sağlayan yardımcı modifier.
 */
internal fun Modifier.swipeRightToGoBack(
    enabled: Boolean = true,
    onBack: () -> Unit
): Modifier {
    if (!enabled) return this
    return this.pointerInput(enabled, onBack) {
        val thresholdPx = 110.dp.toPx()
        val verticalCancelPx = 42.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var totalDx = 0f
            var totalDy = 0f
            var lastPos = down.position
            var cancelled = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val delta = change.position - lastPos
                lastPos = change.position
                totalDx += delta.x
                totalDy += delta.y
                if (abs(totalDy) > verticalCancelPx && abs(totalDy) > totalDx) {
                    cancelled = true
                    break
                }
                if (totalDx > thresholdPx && totalDx > abs(totalDy) * 1.7f) {
                    change.consume()
                    onBack()
                    break
                }
            }
            if (cancelled) return@awaitEachGesture
        }
    }
}

/**
 * İkra Namaz — İbadet Merkezi:
 * - İbadet sekmesine basınca 6 bölüm yaratıcı simgelerle döşeli kartlar halinde açılır (üstte kalabalık sekme çubuğu yok).
 * - Geri tuşu veya sağa kaydırma her zaman bir önceki menüye döner.
 */
@Composable
fun IbadetHubScreen(
    prefs: AppPreferences,
    currentPrayer: PrayerKey,
    initialSection: IbadetSection? = null,
    resetToGridNonce: Int = 0,
    isFullscreen: Boolean = false,
    onFullscreenChanged: (Boolean) -> Unit = {},
    onReaderActiveChanged: (Boolean) -> Unit = {},
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit,
    onOpenQuranSurah: (Int, Int) -> Unit = { _, _ -> }
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current

    val fontHamdullah = remember { FontFamily(Font(R.font.mushaf_hamdullah)) }
    val fontAbay = remember { FontFamily(Font(R.font.mushaf_diyanet_abay)) }
    val fontLatif = remember { FontFamily(Font(R.font.mushaf_diyanet_latif)) }
    val fontScheherazade = remember { FontFamily(Font(R.font.mushaf_scheherazade)) }
    val mushafFont = when (prefs.quranFontStyle) {
        QuranFontStyle.HAMDULLAH -> fontHamdullah
        QuranFontStyle.DIYANET_ABAY -> fontAbay
        QuranFontStyle.DIYANET_LATIF -> fontLatif
        QuranFontStyle.SCHEHERAZADE -> fontScheherazade
    }

    var section by remember(initialSection, resetToGridNonce) { mutableStateOf(initialSection) }
    var cevsenReaderActive by remember { mutableStateOf(false) }

    fun returnToGrid() {
        StreamAudioPlayer.stop()
        cevsenReaderActive = false
        onFullscreenChanged(false)
        onReaderActiveChanged(false)
        section = null
    }

    LaunchedEffect(section, cevsenReaderActive) {
        val active = section == IbadetSection.CEVSEN && cevsenReaderActive
        onReaderActiveChanged(active)
        if (!active && isFullscreen) {
            onFullscreenChanged(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            StreamAudioPlayer.stop()
            onReaderActiveChanged(false)
            onFullscreenChanged(false)
        }
    }

    // Alt bölümlerden (Cevşen dışındakiler) telefon geri tuşu ile döşeli İbadet ekranına dön
    BackHandler(enabled = section != null && section != IbadetSection.CEVSEN) {
        returnToGrid()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val activeSection = section) {
            null -> IbadetTileGridHome(
                prefs = prefs,
                mushafFont = mushafFont,
                onSelectSection = { chosen ->
                    onHapticTick(false)
                    section = chosen
                }
            )
            IbadetSection.CEVSEN -> CompositionLocalProvider(LocalQuranFontStyle provides prefs.quranFontStyle) {
                CevsenUnifiedScreen(
                    prefs = prefs,
                    mushafFont = mushafFont,
                    isFullscreen = isFullscreen,
                    onFullscreenChanged = onFullscreenChanged,
                    onReaderActiveChanged = { active ->
                        cevsenReaderActive = active
                        onReaderActiveChanged(active)
                        if (!active) onFullscreenChanged(false)
                    },
                    onExitToIbadetGrid = { returnToGrid() },
                    onUpdatePrefs = onUpdatePrefs,
                    onHapticTick = onHapticTick,
                    onOpenQuranSurah = { s, a ->
                        cevsenReaderActive = false
                        onFullscreenChanged(false)
                        onReaderActiveChanged(false)
                        StreamAudioPlayer.stop()
                        onOpenQuranSurah(s, a)
                    }
                )
            }
            IbadetSection.TESBIHAT -> Box(
                modifier = Modifier.fillMaxSize().swipeRightToGoBack { returnToGrid() }
            ) {
                TesbihatSection(
                    prefs = prefs,
                    defaultPrayer = currentPrayer,
                    mushafFont = mushafFont,
                    onUpdatePrefs = onUpdatePrefs,
                    onHapticTick = onHapticTick
                )
            }
            IbadetSection.ZIKIR -> Box(
                modifier = Modifier.fillMaxSize().swipeRightToGoBack { returnToGrid() }
            ) {
                ZikirKazaTab(
                    prefs = prefs,
                    onUpdatePrefs = onUpdatePrefs,
                    onHapticTick = onHapticTick
                )
            }
            IbadetSection.ESMA -> Box(
                modifier = Modifier.fillMaxSize().swipeRightToGoBack { returnToGrid() }
            ) {
                EsmaSection(
                    mushafFont = mushafFont,
                    onSendToZikir = { esma ->
                        onHapticTick(true)
                        onUpdatePrefs(
                            prefs.copy(
                                zikirCount = 0,
                                zikirTarget = esma.zikirCount,
                                tesbihatMode = false,
                                customZikirArabic = esma.arabic,
                                customZikirTitle = esma.nameTr,
                                customZikirMeaning = esma.meaningTr
                            )
                        )
                        section = IbadetSection.ZIKIR
                    }
                )
            }
            IbadetSection.DUA_ILMIHAL -> Box(
                modifier = Modifier.fillMaxSize().swipeRightToGoBack { returnToGrid() }
            ) {
                DuaAndIlmihalSection(mushafFont = mushafFont)
            }
            IbadetSection.IMSAKIYE -> Box(
                modifier = Modifier.fillMaxSize().swipeRightToGoBack { returnToGrid() }
            ) {
                ImsakiyeAndFastSection(
                    prefs = prefs,
                    onUpdatePrefs = onUpdatePrefs
                )
            }
        }
    }
}

@Composable
private fun IbadetTileGridHome(
    prefs: AppPreferences,
    mushafFont: FontFamily,
    onSelectSection: (IbadetSection) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val isDark = prefs.darkTheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Zarif Üst Başlık
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "İbadet Merkezi",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = cs.onBackground
            )
            Text(
                text = "Okumak veya takip etmek istediğiniz bölümü seçin",
                fontSize = 12.sp,
                color = cs.onSurfaceVariant
            )
        }

        // 2 Sütunlu Döşeli Kartlar (6 Bölüm — Her biri özel çizilmiş yaratıcı simgeyle)
        val rows = remember { IbadetSection.entries.chunked(2) }
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                pair.forEach { sec ->
                    IbadetCreativeTileCard(
                        section = sec,
                        isDark = isDark,
                        primaryColor = cs.primary,
                        goldColor = extras.brass,
                        surfaceColor = cs.surface,
                        borderColor = extras.border,
                        mushafFont = mushafFont,
                        onClick = { onSelectSection(sec) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun IbadetCreativeTileCard(
    section: IbadetSection,
    isDark: Boolean,
    primaryColor: Color,
    goldColor: Color,
    surfaceColor: Color,
    borderColor: Color,
    mushafFont: FontFamily,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val (accentA, accentB) = when (section) {
        IbadetSection.CEVSEN -> Color(0xFF0E6B4B) to Color(0xFFC59639)
        IbadetSection.TESBIHAT -> Color(0xFF1F5D7A) to Color(0xFFD1A44A)
        IbadetSection.ZIKIR -> Color(0xFF2E6F40) to Color(0xFFD4A244)
        IbadetSection.ESMA -> Color(0xFF7B4E1D) to Color(0xFFD4A43C)
        IbadetSection.DUA_ILMIHAL -> Color(0xFF4A3D7A) to Color(0xFFC99D4A)
        IbadetSection.IMSAKIYE -> Color(0xFF1B3B68) to Color(0xFFE0B354)
    }

    val badgeBg = if (isDark) accentA.copy(alpha = 0.24f) else accentA.copy(alpha = 0.10f)
    val cardBorder = if (isDark) accentB.copy(alpha = 0.34f) else borderColor

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = surfaceColor,
        border = BorderStroke(1.1.dp, cardBorder),
        shadowElevation = if (isDark) 0.dp else 1.5.dp,
        modifier = modifier.height(152.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentA.copy(alpha = if (isDark) 0.14f else 0.05f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Özel Çizilmiş Yaratıcı Simge Rozeti
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = badgeBg,
                border = BorderStroke(1.dp, accentB.copy(alpha = 0.42f)),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    when (section) {
                        IbadetSection.CEVSEN -> CevsenEmblemArt(primary = accentA, gold = accentB)
                        IbadetSection.TESBIHAT -> TesbihatEmblemArt(primary = accentA, gold = accentB)
                        IbadetSection.ZIKIR -> TesbihEmblemArt(primary = accentA, gold = accentB)
                        IbadetSection.ESMA -> EsmaEmblemArt(primary = accentA, gold = accentB, mushafFont = mushafFont)
                        IbadetSection.DUA_ILMIHAL -> DuaEmblemArt(primary = accentA, gold = accentB)
                        IbadetSection.IMSAKIYE -> ImsakiyeEmblemArt(primary = accentA, gold = accentB)
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = section.label,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = cs.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = section.subtitle,
                    fontSize = 10.5.sp,
                    lineHeight = 13.5.sp,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** 1) Cevşen: Tezhipli 8 köşeli Cevşen zırh madalyonu içinde açık altın kenarlı Cevşen Mushafı */
@Composable
private fun CevsenEmblemArt(primary: Color, gold: Color) {
    Canvas(modifier = Modifier.size(48.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.44f

        // 8 köşeli Selçuklu / Cevşen mühür yıldızı (iki iç içe kare)
        fun drawRotatedSquare(angleDeg: Float, radius: Float, fill: Color, stroke: Color) {
            val path = Path()
            for (i in 0 until 4) {
                val a = ((angleDeg + i * 90f) * PI / 180.0)
                val x = cx + (radius * cos(a)).toFloat()
                val y = cy + (radius * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color = fill)
            drawPath(path, color = stroke, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
        }
        drawRotatedSquare(0f, r, primary.copy(alpha = 0.16f), gold)
        drawRotatedSquare(45f, r, primary.copy(alpha = 0.22f), gold)

        // Merkezde açık Cevşen kitabı / Mushaf sayfaları
        val bw = size.width * 0.50f
        val bh = size.height * 0.34f
        val leftPage = Path().apply {
            moveTo(cx, cy - bh * 0.40f)
            lineTo(cx - bw * 0.50f, cy - bh * 0.54f)
            lineTo(cx - bw * 0.50f, cy + bh * 0.44f)
            lineTo(cx, cy + bh * 0.56f)
            close()
        }
        val rightPage = Path().apply {
            moveTo(cx, cy - bh * 0.40f)
            lineTo(cx + bw * 0.50f, cy - bh * 0.54f)
            lineTo(cx + bw * 0.50f, cy + bh * 0.44f)
            lineTo(cx, cy + bh * 0.56f)
            close()
        }
        drawPath(leftPage, color = Color(0xFFFFF8E8))
        drawPath(rightPage, color = Color(0xFFFDF2DA))
        drawPath(leftPage, color = primary, style = Stroke(width = 2.0f, join = StrokeJoin.Round))
        drawPath(rightPage, color = primary, style = Stroke(width = 2.0f, join = StrokeJoin.Round))

        // Minik satır çizgileri + altın taç noktası
        for (row in -1..1) {
            val y = cy + row * (bh * 0.24f)
            drawLine(primary.copy(alpha = 0.55f), Offset(cx - bw * 0.38f, y - 1f), Offset(cx - bw * 0.12f, y + 0.5f), strokeWidth = 1.6f, cap = StrokeCap.Round)
            drawLine(primary.copy(alpha = 0.55f), Offset(cx + bw * 0.12f, y + 0.5f), Offset(cx + bw * 0.38f, y - 1f), strokeWidth = 1.6f, cap = StrokeCap.Round)
        }
        drawCircle(color = gold, radius = 3.2f, center = Offset(cx, cy - bh * 0.68f))
    }
}

/** 2) Tesbihat: Osmanlı mihrap kemeri, hilal alemi ve namaz sonrası tesbih yayı */
@Composable
private fun TesbihatEmblemArt(primary: Color, gold: Color) {
    Canvas(modifier = Modifier.size(48.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Mihrap kemeri
        val arch = Path().apply {
            moveTo(w * 0.22f, h * 0.84f)
            lineTo(w * 0.22f, h * 0.46f)
            cubicTo(w * 0.22f, h * 0.24f, cx - w * 0.08f, h * 0.18f, cx, h * 0.10f)
            cubicTo(cx + w * 0.08f, h * 0.18f, w * 0.78f, h * 0.24f, w * 0.78f, h * 0.46f)
            lineTo(w * 0.78f, h * 0.84f)
            close()
        }
        drawPath(arch, color = primary.copy(alpha = 0.18f))
        drawPath(arch, color = primary, style = Stroke(width = 2.6f, join = StrokeJoin.Round))

        // İç altın kemer
        val innerArch = Path().apply {
            moveTo(w * 0.31f, h * 0.80f)
            lineTo(w * 0.31f, h * 0.49f)
            cubicTo(w * 0.31f, h * 0.32f, cx - w * 0.05f, h * 0.27f, cx, h * 0.21f)
            cubicTo(cx + w * 0.05f, h * 0.27f, w * 0.69f, h * 0.32f, w * 0.69f, h * 0.49f)
            lineTo(w * 0.69f, h * 0.80f)
        }
        drawPath(innerArch, color = gold, style = Stroke(width = 1.9f, cap = StrokeCap.Round))

        // Mihrap içinde asılı kandil ışığı
        drawLine(gold, Offset(cx, h * 0.22f), Offset(cx, h * 0.42f), strokeWidth = 1.7f)
        drawCircle(color = gold.copy(alpha = 0.32f), radius = w * 0.14f, center = Offset(cx, h * 0.52f))
        drawCircle(color = gold, radius = w * 0.08f, center = Offset(cx, h * 0.52f))

        // Altında 5 vakti simgeleyen 5 altın nokta
        for (i in -2..2) {
            drawCircle(
                color = if (i == 0) primary else gold,
                radius = if (i == 0) 2.8f else 2.2f,
                center = Offset(cx + i * (w * 0.095f), h * 0.74f)
            )
        }
    }
}

/** 3) Zikir & Kaza: Gerçekçi 33'lük Tesbih halkası, imame ve püskül */
@Composable
private fun TesbihEmblemArt(primary: Color, gold: Color) {
    Canvas(modifier = Modifier.size(48.dp)) {
        val w = size.width
        val h = size.height
        val cx = w * 0.48f
        val cy = h * 0.44f
        val rx = w * 0.31f
        val ry = h * 0.31f

        // İp halkası
        drawOval(
            color = gold.copy(alpha = 0.55f),
            topLeft = Offset(cx - rx, cy - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = 1.6f)
        )

        // 13 görünür iri tesbih tanesi (saat yönünde, alt-sağda imameye bağlanır)
        val beadCount = 13
        for (i in 0 until beadCount) {
            val angleDeg = -60f + i * (300f / (beadCount - 1))
            val rad = angleDeg * PI / 180.0
            val bx = cx + (rx * cos(rad)).toFloat()
            val by = cy + (ry * sin(rad)).toFloat()
            val isAccent = i == 0 || i == beadCount / 2 || i == beadCount - 1
            val beadColor = if (isAccent) gold else primary
            drawCircle(color = beadColor, radius = if (isAccent) 4.4f else 3.7f, center = Offset(bx, by))
            // İnci parıltısı
            drawCircle(color = Color.White.copy(alpha = 0.55f), radius = 1.2f, center = Offset(bx - 1.2f, by - 1.2f))
        }

        // İmame (alt-sağda uzanan başlık) + püskül
        val imameStart = Offset(cx + rx * 0.55f, cy + ry * 0.80f)
        val imameEnd = Offset(cx + rx * 0.86f, cy + ry * 1.28f)
        drawLine(color = gold, start = imameStart, end = imameEnd, strokeWidth = 5.2f, cap = StrokeCap.Round)
        drawLine(color = primary, start = imameEnd, end = Offset(imameEnd.x + 2.5f, imameEnd.y + 6.5f), strokeWidth = 2.0f, cap = StrokeCap.Round)
        drawLine(color = gold, start = imameEnd, end = Offset(imameEnd.x - 1.5f, imameEnd.y + 7.5f), strokeWidth = 2.0f, cap = StrokeCap.Round)
        drawLine(color = primary, start = imameEnd, end = Offset(imameEnd.x + 6.0f, imameEnd.y + 5.0f), strokeWidth = 1.8f, cap = StrokeCap.Round)
    }
}

/** 4) 99 İsim: 8 köşeli altın Rub el Hizb hat mührü içinde ٩٩ (99) */
@Composable
private fun EsmaEmblemArt(primary: Color, gold: Color, mushafFont: FontFamily) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.43f
            fun drawSquare(rot: Float, strokeCol: Color, fillCol: Color) {
                val p = Path()
                for (i in 0 until 4) {
                    val a = (rot + i * 90f) * PI / 180.0
                    val x = cx + (r * cos(a)).toFloat()
                    val y = cy + (r * sin(a)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, color = fillCol)
                drawPath(p, color = strokeCol, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
            }
            drawSquare(0f, gold, primary.copy(alpha = 0.14f))
            drawSquare(45f, primary, gold.copy(alpha = 0.15f))
            drawCircle(color = gold.copy(alpha = 0.45f), radius = r * 0.62f, center = Offset(cx, cy), style = Stroke(width = 1.4f))
        }
        Text(
            text = "٩٩",
            fontFamily = mushafFont,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = primary
        )
    }
}

/** 5) Dua & İlmihal: Rahle üzerinde açık kitap ve yükselen dua nuru */
@Composable
private fun DuaEmblemArt(primary: Color, gold: Color) {
    Canvas(modifier = Modifier.size(48.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Üstte yükselen nur ışınları
        for (deg in listOf(-42f, -20f, 0f, 20f, 42f)) {
            val a = ((deg - 90f) * PI / 180.0)
            val s = Offset(cx + (w * 0.10f * cos(a)).toFloat(), h * 0.36f + (h * 0.10f * sin(a)).toFloat())
            val e = Offset(cx + (w * 0.28f * cos(a)).toFloat(), h * 0.36f + (h * 0.26f * sin(a)).toFloat())
            drawLine(color = gold.copy(alpha = 0.85f), start = s, end = e, strokeWidth = 2.1f, cap = StrokeCap.Round)
        }
        drawCircle(color = gold.copy(alpha = 0.25f), radius = w * 0.12f, center = Offset(cx, h * 0.32f))

        // Açık kitap / dua avucu kavisi
        val bookPath = Path().apply {
            moveTo(w * 0.14f, h * 0.44f)
            quadraticTo(w * 0.32f, h * 0.38f, cx, h * 0.50f)
            quadraticTo(w * 0.68f, h * 0.38f, w * 0.86f, h * 0.44f)
            lineTo(w * 0.82f, h * 0.68f)
            quadraticTo(w * 0.64f, h * 0.64f, cx, h * 0.72f)
            quadraticTo(w * 0.36f, h * 0.64f, w * 0.18f, h * 0.68f)
            close()
        }
        drawPath(bookPath, color = primary.copy(alpha = 0.18f))
        drawPath(bookPath, color = primary, style = Stroke(width = 2.4f, join = StrokeJoin.Round))
        drawLine(gold, Offset(cx, h * 0.50f), Offset(cx, h * 0.72f), strokeWidth = 2.0f)

        // Rahle çapraz ayakları
        drawLine(gold, Offset(w * 0.28f, h * 0.70f), Offset(w * 0.64f, h * 0.88f), strokeWidth = 2.8f, cap = StrokeCap.Round)
        drawLine(gold, Offset(w * 0.72f, h * 0.70f), Offset(w * 0.36f, h * 0.88f), strokeWidth = 2.8f, cap = StrokeCap.Round)
    }
}

/** 6) İmsakiye: Ramazan kandili, hilal ve imsakiye vakit çizelgesi */
@Composable
private fun ImsakiyeEmblemArt(primary: Color, gold: Color) {
    Canvas(modifier = Modifier.size(48.dp)) {
        val w = size.width
        val h = size.height

        // Takvim / İmsakiye kartı
        drawRoundRect(
            color = primary.copy(alpha = 0.14f),
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.72f, h * 0.66f),
            cornerRadius = CornerRadius(8f, 8f)
        )
        drawRoundRect(
            color = primary,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.72f, h * 0.66f),
            cornerRadius = CornerRadius(8f, 8f),
            style = Stroke(width = 2.3f)
        )
        // Takvim üst bandı & halkaları
        drawLine(gold, Offset(w * 0.16f, h * 0.38f), Offset(w * 0.84f, h * 0.38f), strokeWidth = 2.0f)
        drawLine(gold, Offset(w * 0.32f, h * 0.14f), Offset(w * 0.32f, h * 0.27f), strokeWidth = 2.8f, cap = StrokeCap.Round)
        drawLine(gold, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f, h * 0.27f), strokeWidth = 2.8f, cap = StrokeCap.Round)

        // Merkezde zarif Hilal + yıldız (İmsak / İftar)
        val moonCenter = Offset(w * 0.44f, h * 0.63f)
        drawCircle(color = gold, radius = w * 0.14f, center = moonCenter)
        drawCircle(color = primary.copy(alpha = 0.20f), radius = w * 0.11f, center = Offset(moonCenter.x + w * 0.055f, moonCenter.y - h * 0.03f))
        drawCircle(color = Color.White.copy(alpha = 0.88f), radius = w * 0.105f, center = Offset(moonCenter.x + w * 0.06f, moonCenter.y - h * 0.03f))

        // Sağda vakit çizgileri
        drawLine(primary.copy(alpha = 0.75f), Offset(w * 0.62f, h * 0.54f), Offset(w * 0.76f, h * 0.54f), strokeWidth = 2.1f, cap = StrokeCap.Round)
        drawLine(gold, Offset(w * 0.62f, h * 0.64f), Offset(w * 0.76f, h * 0.64f), strokeWidth = 2.1f, cap = StrokeCap.Round)
        drawLine(primary.copy(alpha = 0.75f), Offset(w * 0.62f, h * 0.74f), Offset(w * 0.74f, h * 0.74f), strokeWidth = 2.1f, cap = StrokeCap.Round)
    }
}

@Composable
private fun TesbihatSection(
    prefs: AppPreferences,
    defaultPrayer: PrayerKey,
    mushafFont: FontFamily,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current

    // Varsayılan: Risale-i Nur Tam 5 Vakit Tesbihatı (Arapça Mushaf formatında!)
    var longMode by remember { mutableStateOf(true) }
    val initialPrayer = if (defaultPrayer == PrayerKey.GUNES) PrayerKey.IMSAK else defaultPrayer
    var selectedPrayer by remember(initialPrayer) { mutableStateOf(initialPrayer) }

    var showAllMeals by remember { mutableStateOf(false) }
    var showAllTranslit by remember { mutableStateOf(false) }
    var showStyleControls by remember { mutableStateOf(false) }
    val expandedMealIds = remember { mutableStateMapOf<String, Boolean>() }
    val stepCounts = remember { mutableStateMapOf<String, Int>() }

    val tesbihatKey = remember(longMode, selectedPrayer) {
        if (!longMode) "short"
        else when (selectedPrayer) {
            PrayerKey.IMSAK, PrayerKey.GUNES -> "sabah"
            PrayerKey.OGLE -> "ogle"
            PrayerKey.IKINDI -> "ikindi"
            PrayerKey.AKSAM -> "aksam"
            PrayerKey.YATSI -> "yatsi"
        }
    }

    var steps by remember { mutableStateOf<List<TesbihatEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(tesbihatKey) {
        loading = true
        steps = withContext(Dispatchers.IO) {
            runCatching { QuranRepository.loadTesbihat(context, tesbihatKey) }.getOrDefault(emptyList())
        }
        loading = false
    }

    val (pageBg, cardBg, primaryText, secondaryText, borderCol) = when (prefs.quranThemeMode) {
        QuranThemeMode.PAPER -> listOf(
            Color(0xFFFAFAFA), Color.White, Color(0xFF151A18), Color(0xFF4F5D57), Color(0xFFE0E4E1)
        )
        QuranThemeMode.SEPIA -> listOf(
            Color(0xFFF6EFE0), Color(0xFFFCF7EC), Color(0xFF231B12), Color(0xFF5D503E), Color(0xFFE4D5B7)
        )
        QuranThemeMode.NIGHT -> listOf(
            Color(0xFF101615), Color(0xFF17211F), Color(0xFFECE6D8), Color(0xFFA7B5AE), Color(0xFF2A3B37)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        // Üst Tesbihat Kontrol Paneli
        Surface(color = cardBg, border = BorderStroke(1.dp, borderCol)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Risale-i Nur (5 Vakit Tam) / Kısa Tesbihat Seçici
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { longMode = true },
                        shape = CircleShape,
                        color = if (longMode) cs.primary else pageBg,
                        border = BorderStroke(1.dp, if (longMode) cs.primary else borderCol),
                        modifier = Modifier.weight(1.35f).defaultMinSize(minHeight = 36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                "Risale-i Nur Tesbihatı (5 Vakit)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (longMode) Color.White else primaryText,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        onClick = { longMode = false },
                        shape = CircleShape,
                        color = if (!longMode) cs.primary else pageBg,
                        border = BorderStroke(1.dp, if (!longMode) cs.primary else borderCol),
                        modifier = Modifier.weight(0.75f).defaultMinSize(minHeight = 36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                "Kısa",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!longMode) Color.White else primaryText,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // 5 Vakit Seçimi
                if (longMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf(
                            PrayerKey.IMSAK to "Sabah",
                            PrayerKey.OGLE to "Öğle",
                            PrayerKey.IKINDI to "İkindi",
                            PrayerKey.AKSAM to "Akşam",
                            PrayerKey.YATSI to "Yatsı"
                        ).forEach { (pk, label) ->
                            val sel = selectedPrayer == pk
                            Surface(
                                onClick = { selectedPrayer = pk },
                                shape = CircleShape,
                                color = if (sel) cs.primary else pageBg,
                                border = BorderStroke(1.dp, if (sel) cs.primary else borderCol),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp)) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (sel) Color.White else primaryText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Meal / Okunuş / Mushaf Ayar Çubuğu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = showAllMeals,
                            onClick = { showAllMeals = !showAllMeals },
                            label = { Text("Mealleri Göster", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = showAllTranslit,
                            onClick = { showAllTranslit = !showAllTranslit },
                            label = { Text("Okunuş", fontSize = 11.sp) }
                        )
                    }
                    IconButton(onClick = { showStyleControls = !showStyleControls }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Yazı & Tema",
                            tint = if (showStyleControls) cs.primary else primaryText
                        )
                    }
                }

                if (showStyleControls) {
                    HorizontalDivider(color = borderCol)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            QuranThemeMode.entries.forEach { mode ->
                                val sel = prefs.quranThemeMode == mode
                                Surface(
                                    onClick = { onUpdatePrefs(prefs.copy(quranThemeMode = mode)) },
                                    shape = CircleShape,
                                    color = if (sel) cs.primary else pageBg,
                                    border = BorderStroke(1.dp, if (sel) cs.primary else borderCol)
                                ) {
                                    Text(
                                        text = mode.titleTr,
                                        fontSize = 11.sp,
                                        color = if (sel) Color.White else primaryText,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedIconButton(
                                onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp - 2).coerceAtLeast(18))) },
                                modifier = Modifier.size(30.dp)
                            ) { Text("A-", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            Text("${prefs.quranFontSizeSp}", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, color = primaryText)
                            OutlinedIconButton(
                                onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp + 2).coerceAtMost(36))) },
                                modifier = Modifier.size(30.dp)
                            ) { Text("A+", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        if (loading) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = cs.primary)
            }
        } else {
            // Mushaf Kitapçığı Formatında Arapça Tesbihat Sayfası
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(steps, key = { idx, s -> "${tesbihatKey}_${s.id}_$idx" }) { idx, step ->
                    val countKey = "${tesbihatKey}_${step.id}_$idx"
                    val curCount = stepCounts[countKey] ?: 0
                    val isDone = step.targetCount > 1 && curCount >= step.targetCount
                    val mealOpen = showAllMeals || (expandedMealIds[countKey] == true)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isDone) cs.primary.copy(alpha = 0.08f) else cardBg,
                        border = BorderStroke(1.dp, if (isDone) cs.primary else borderCol),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Bölüm Başlığı + Adet / Tekil Meal Butonu
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. ${step.title}",
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = cs.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (step.targetCount > 1) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isDone) cs.primary else extras.brassSoft
                                        ) {
                                            Text(
                                                text = "$curCount / ${step.targetCount}",
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = if (isDone) Color.White else extras.brass,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (!showAllMeals && step.meaning.isNotBlank()) {
                                        Surface(
                                            onClick = { expandedMealIds[countKey] = !mealOpen },
                                            shape = CircleShape,
                                            color = pageBg,
                                            border = BorderStroke(1.dp, borderCol)
                                        ) {
                                            Text(
                                                text = if (mealOpen) "Meal ▲" else "Meal ▾",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = secondaryText,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (step.note.isNotBlank()) {
                                Text(
                                    text = step.note,
                                    fontSize = 11.5.sp,
                                    color = extras.brass,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            // Tam Arapça Mushaf Hattı (Kur'an Okuyucu ile Birebir Aynı Hat & Satır Aralığı!)
                            Text(
                                text = step.arabic,
                                fontFamily = mushafFont,
                                fontSize = prefs.quranFontSizeSp.sp,
                                lineHeight = (prefs.quranFontSizeSp * 1.95f).sp,
                                color = primaryText,
                                textAlign = TextAlign.Right,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (showAllTranslit && step.translit.isNotBlank()) {
                                HorizontalDivider(color = borderCol.copy(alpha = 0.7f))
                                Text(
                                    text = step.translit,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = extras.brass
                                )
                            }

                            if (mealOpen && step.meaning.isNotBlank()) {
                                HorizontalDivider(color = borderCol.copy(alpha = 0.7f))
                                Text(
                                    text = step.meaning,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = secondaryText
                                )
                            }

                            // Tekrarlı Zikirler İçin Dokunmatik Sayaç (7x, 9x, 10x, 33x)
                            if (step.targetCount > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val next = (curCount + 1).coerceAtMost(step.targetCount)
                                            stepCounts[countKey] = next
                                            onHapticTick(next == step.targetCount)
                                        },
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp)
                                    ) {
                                        Text(
                                            if (isDone) "Tamamlandı ✓" else "+1 Çek ($curCount / ${step.targetCount})",
                                            fontSize = 12.5.sp
                                        )
                                    }
                                    if (curCount > 0) {
                                        OutlinedButton(
                                            onClick = { stepCounts[countKey] = 0 },
                                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                        ) {
                                            Text("Sıfırla", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EsmaSection(
    mushafFont: FontFamily,
    onSendToZikir: (EsmaItem) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    var query by remember { mutableStateOf("") }

    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) SpiritualLibrary.esmaulHusna
        else SpiritualLibrary.esmaulHusna.filter {
            it.nameTr.lowercase().contains(q) ||
                it.meaningTr.lowercase().contains(q) ||
                it.id.toString() == q
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Esmâü'l-Hüsnâ ara (ör. Rahmân, Rezzâk, Şâfî)…", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered, key = { it.id }) { esma ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, extras.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(shape = CircleShape, color = cs.primary.copy(alpha = 0.12f)) {
                                    Text(
                                        "${esma.id}",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.primary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(esma.nameTr, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = cs.onSurface)
                            }
                            Text(esma.meaningTr, fontSize = 12.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant)
                            TextButton(
                                onClick = { onSendToZikir(esma) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 28.dp)
                            ) {
                                Text("Zikirmatikte Çek (${esma.zikirCount}) →", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text(
                            text = esma.arabic,
                            fontFamily = mushafFont,
                            fontSize = 24.sp,
                            color = extras.brass
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DuaAndIlmihalSection(mushafFont: FontFamily) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    var showIlmihal by remember { mutableStateOf(false) }
    var expandedTopicId by remember { mutableStateOf<String?>(SpiritualLibrary.practicalIlmihal.first().id) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { showIlmihal = false },
                shape = CircleShape,
                color = if (!showIlmihal) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (!showIlmihal) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                    Text("Hisnü'l-Müslim Duaları", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (!showIlmihal) Color.White else cs.onSurface)
                }
            }
            Surface(
                onClick = { showIlmihal = true },
                shape = CircleShape,
                color = if (showIlmihal) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (showIlmihal) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                    Text("Pratik İlmihal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (showIlmihal) Color.White else cs.onSurface)
                }
            }
        }

        if (!showIlmihal) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(SpiritualLibrary.hisnulMuslimDuas, key = { it.id }) { dua ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surface,
                        border = BorderStroke(1.dp, extras.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(dua.category.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = extras.brass, letterSpacing = 0.7.sp)
                            Text(dua.title, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                text = dua.arabic,
                                fontFamily = mushafFont,
                                fontSize = 21.sp,
                                lineHeight = 38.sp,
                                textAlign = TextAlign.Right,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(dua.translit, fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                            Text(dua.meaning, fontSize = 12.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant)
                            Text("Kaynak: ${dua.source}", fontSize = 11.sp, color = cs.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(SpiritualLibrary.practicalIlmihal, key = { it.id }) { topic ->
                    val expanded = expandedTopicId == topic.id
                    Surface(
                        onClick = { expandedTopicId = if (expanded) null else topic.id },
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surface,
                        border = BorderStroke(1.dp, if (expanded) cs.primary else extras.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = topic.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = cs.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null
                                )
                            }
                            Text(topic.summary, fontSize = 12.sp, color = cs.onSurfaceVariant)
                            if (expanded) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                topic.points.forEach { pt ->
                                    Text("• $pt", fontSize = 12.5.sp, lineHeight = 19.sp, color = cs.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImsakiyeAndFastSection(
    prefs: AppPreferences,
    onUpdatePrefs: (AppPreferences) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val zoneId = remember(prefs.location.timeZoneId) {
        runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
    }
    val today = remember(zoneId) { LocalDate.now(zoneId) }
    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }

    val fastStatus = remember(today) { SpiritualLibrary.evaluateSunnahFast(today) }
    val monthSchedules = remember(currentMonth, prefs.location.lat, prefs.location.lng, prefs.method, prefs.asrSchool) {
        SpiritualLibrary.monthlyImsakiye(
            year = currentMonth.year,
            month = currentMonth.monthValue,
            lat = prefs.location.lat,
            lng = prefs.location.lng,
            zoneId = zoneId,
            method = prefs.method,
            asrSchool = prefs.asrSchool
        )
    }

    val monthsTr = listOf(
        "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
        "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Ramazan & Sünnet Oruç Kartı
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (fastStatus.isRamadan) cs.primary else extras.brassSoft,
            border = BorderStroke(1.dp, if (fastStatus.isRamadan) cs.primary else extras.brass.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = fastStatus.todayLabel ?: "Ramazan & Sünnet Oruç Takibi",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (fastStatus.isRamadan) Color.White else cs.onSurface
                )
                Text(
                    text = fastStatus.nextRecommendedText,
                    fontSize = 12.sp,
                    color = if (fastStatus.isRamadan) Color.White.copy(alpha = 0.88f) else cs.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pazartesi–Perşembe & Eyyâm-ı Bîd hatırlatıcısı",
                        fontSize = 11.5.sp,
                        color = if (fastStatus.isRamadan) Color.White else cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = prefs.sunnahFastReminder,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(sunnahFastReminder = it)) }
                    )
                }
            }
        }

        // Ay Seçici
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { currentMonth = currentMonth.minusMonths(1) }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Önceki Ay")
                }
                Text(
                    text = "${monthsTr[currentMonth.monthValue - 1]} ${currentMonth.year} İmsakiyesi • ${prefs.location.name}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                IconButton(onClick = { currentMonth = currentMonth.plusMonths(1) }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Sonraki Ay")
                }
            }
        }

        // Tablo Başlığı
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(cs.primary.copy(alpha = 0.12f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Gün", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
            Text("İmsak", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("Güneş", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("Öğle", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("İkindi", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("Akşam", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("Yatsı", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(monthSchedules, key = { it.date.toString() }) { daySch ->
                val isTodayRow = daySch.date == today
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isTodayRow) cs.primary.copy(alpha = 0.14f) else cs.surface,
                    border = if (isTodayRow) BorderStroke(1.dp, cs.primary) else null
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${daySch.date.dayOfMonth}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isTodayRow) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp,
                            color = if (isTodayRow) cs.primary else cs.onSurface,
                            modifier = Modifier.width(34.dp)
                        )
                        for (k in PrayerKey.entries) {
                            Text(
                                text = daySch.times[k]?.formatted ?: "--",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                fontWeight = if (isTodayRow) FontWeight.Bold else FontWeight.Normal,
                                color = if (k == PrayerKey.AKSAM && fastStatus.isRamadan) extras.brass else cs.onSurface,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
