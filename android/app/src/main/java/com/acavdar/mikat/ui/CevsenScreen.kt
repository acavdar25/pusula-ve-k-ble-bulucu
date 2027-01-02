package com.acavdar.mikat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acavdar.mikat.core.*
import com.acavdar.mikat.notifications.StreamAudioPlayer
import com.acavdar.mikat.ui.theme.LocalMikatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private fun normalizeCevsenSearch(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input.lowercase(Locale("tr", "TR"))) {
        when (ch) {
            'â', 'á', 'à', 'ä' -> sb.append('a')
            'î', 'í', 'ì', 'ï', 'ı', 'i' -> sb.append('i')
            'û', 'ú', 'ù', 'ü' -> sb.append('u')
            'ö', 'ô', 'ó' -> sb.append('o')
            'ş' -> sb.append('s')
            'ğ' -> sb.append('g')
            'ç' -> sb.append('c')
            '\'', '’', '‘', '-', ' ' -> {}
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

private fun toArabicDigitsCevsen(n: Int): String {
    val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return n.toString().map { ch ->
        if (ch in '0'..'9') digits[ch - '0'] else ch
    }.joinToString("")
}

private val ORNATE_MARKER_REGEX = Regex("﴿[٠-٩0-9]+﴾|٭")

/**
 * Kur'an Mushaf sayfasındaki gibi:
 * - Lafzatullah (الله / لله / اللهم ...) kelimelerini kırmızıya boyar,
 * - Durak yıldızı (٭) ve ayet/fıkra numaralarını (﴿١﴾) altın renge boyar,
 * - Türkiye Mushaf fontlarında kutu/bozuk glif oluşumunu önler.
 */
private fun AnnotatedString.Builder.appendMushafStyledSegment(
    rawText: String,
    normalColor: Color,
    allahRed: Color,
    goldColor: Color,
    highlightBg: Color = Color.Transparent,
    fontStyle: QuranFontStyle = QuranFontStyle.HAMDULLAH
) {
    val formatted = QuranRepository.formatTurkishMushafArabic(rawText, fontStyle)
    val tokens = formatted.split(" ")
    tokens.forEachIndexed { idx, tok ->
        if (idx > 0) {
            if (highlightBg != Color.Transparent) {
                withStyle(SpanStyle(background = highlightBg)) { append(" ") }
            } else {
                append(" ")
            }
        }
        val cleanTok = tok.trim()
        val isMarker = cleanTok == "٭" || (cleanTok.startsWith("﴿") && cleanTok.endsWith("﴾"))
        if (isMarker) {
            withStyle(SpanStyle(color = goldColor, background = highlightBg)) { append(tok) }
        } else if (ORNATE_MARKER_REGEX.containsMatchIn(tok)) {
            // Kelimeye bitişik durak işareti varsa (ör. قُدُّوسٌ﴿١﴾) parçalayarak boya
            var cursor = 0
            for (m in ORNATE_MARKER_REGEX.findAll(tok)) {
                if (m.range.first > cursor) {
                    val part = tok.substring(cursor, m.range.first)
                    val col = if (QuranRepository.isLafzatullahWord(part)) allahRed else normalColor
                    withStyle(SpanStyle(color = col, background = highlightBg)) { append(part) }
                }
                withStyle(SpanStyle(color = goldColor, background = highlightBg)) { append(" ${m.value}") }
                cursor = m.range.last + 1
            }
            if (cursor < tok.length) {
                val tail = tok.substring(cursor)
                val col = if (QuranRepository.isLafzatullahWord(tail)) allahRed else normalColor
                withStyle(SpanStyle(color = col, background = highlightBg)) { append(tail) }
            }
        } else {
            val col = if (QuranRepository.isLafzatullahWord(tok)) allahRed else normalColor
            withStyle(SpanStyle(color = col, background = highlightBg)) { append(tok) }
        }
    }
}

private fun buildMushafSingleText(
    rawText: String,
    normalColor: Color,
    allahRed: Color,
    goldColor: Color,
    highlightBg: Color = Color.Transparent,
    fontStyle: QuranFontStyle = QuranFontStyle.HAMDULLAH
): AnnotatedString = buildAnnotatedString {
    appendMushafStyledSegment(rawText, normalColor, allahRed, goldColor, highlightBg, fontStyle)
}

/**
 * Cevşenü'l-Kebîr yeşil nakaratında bâbdan bâba değişen kelimeyi
 * (خَلِّصْنَا / اَجِرْنَا / نَجِّنَا) belirgin kırmızı renkle vurgular.
 */
private fun buildCevsenRefrainAnnotated(
    rawText: String,
    greenColor: Color,
    diffRedColor: Color,
    goldColor: Color,
    fontStyle: QuranFontStyle = QuranFontStyle.HAMDULLAH
): AnnotatedString {
    val formatted = QuranRepository.formatTurkishMushafArabic(rawText, fontStyle)
    return buildAnnotatedString {
        val tokens = formatted.split(" ")
        tokens.forEachIndexed { idx, tok ->
            if (idx > 0) append(" ")
            when {
                QuranRepository.isCevsenRefrainDiffWord(tok) -> {
                    withStyle(SpanStyle(color = diffRedColor, fontWeight = FontWeight.Bold)) {
                        append(tok)
                    }
                }
                ORNATE_MARKER_REGEX.containsMatchIn(tok) -> {
                    withStyle(SpanStyle(color = goldColor)) { append(tok) }
                }
                else -> {
                    withStyle(SpanStyle(color = greenColor)) { append(tok) }
                }
            }
        }
    }
}

private data class CevsenJustifiedSegment(
    val segmentId: Int,
    val rawArabic: String,
    val trailingRosette: String? = null
)

/**
 * Kur'an Mushaf sayfasıyla birebir aynı Knuth–Plass dengeli RTL iki yana yaslama motorunu
 * Cevşen-i Kebîr bâbları, Hatim Duası ve Büyük Cevşen duaları için uygular.
 * - Büyütme / küçültmede (18sp..40sp) kelime aralıkları ve satır yüksekliği her zaman dengeli kalır.
 * - Durak gülleri (﴿١﴾..﴿١٠﴾) ve yıldızlar (٭) asla tek başına yeni satıra düşmez.
 * - Sesli takipte aktif fıkra kesintisiz yumuşak bantla vurgulanır; dokununca meal açılır.
 */
@Composable
private fun CevsenKnuthPlassMushafBlock(
    segments: List<CevsenJustifiedSegment>,
    mushafFont: FontFamily,
    fontStyle: QuranFontStyle,
    fontSizeSp: Int,
    pal: CevsenMushafPalette,
    activeSegmentId: Int? = null,
    justifyFinalLineWhenFull: Boolean = false,
    onTapSegment: ((Int) -> Unit)? = null
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 256)
    val density = LocalDensity.current

    val normalStyle = remember(mushafFont, fontSizeSp, pal.primaryText) {
        TextStyle(
            fontFamily = mushafFont,
            fontSize = fontSizeSp.sp,
            color = pal.primaryText,
            textDirection = TextDirection.Rtl
        )
    }
    val allahStyle = remember(mushafFont, fontSizeSp, pal.allahRed) {
        TextStyle(
            fontFamily = mushafFont,
            fontSize = fontSizeSp.sp,
            color = pal.allahRed,
            textDirection = TextDirection.Rtl
        )
    }
    val rosetteStyle = remember(mushafFont, fontSizeSp, pal.goldColor) {
        TextStyle(
            fontFamily = mushafFont,
            fontSize = fontSizeSp.sp,
            color = pal.goldColor,
            textDirection = TextDirection.Rtl
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth.toFloat()
        if (maxWidthPx <= 1f) return@BoxWithConstraints

        val fontSizePx = with(density) { fontSizeSp.sp.toPx() }
        val minLineHeightPx = fontSizePx * 1.84f

        val layoutData = remember(
            segments,
            fontStyle,
            justifyFinalLineWhenFull,
            maxWidthPx,
            normalStyle,
            allahStyle,
            rosetteStyle
        ) {
            val baseSpacePx = run {
                val measured = textMeasurer.measure(AnnotatedString(" "), style = normalStyle).size.width.toFloat()
                maxOf(measured, fontSizePx * 0.24f)
            }
            val measureTokens = ArrayList<MushafMeasureToken>(segments.size * 8)
            val measuredLayouts = ArrayList<TextLayoutResult>(segments.size * 8)

            fun addToken(
                text: String,
                segId: Int,
                isAllah: Boolean,
                isRosette: Boolean,
                attachToPrev: Boolean,
                keepWithPrev: Boolean = false
            ) {
                val style = when {
                    isAllah -> allahStyle
                    isRosette -> rosetteStyle
                    else -> normalStyle
                }
                val lr = textMeasurer.measure(AnnotatedString(text), style = style, softWrap = false, maxLines = 1)
                measuredLayouts.add(lr)
                measureTokens.add(
                    MushafMeasureToken(
                        text = text,
                        ayahGlobalNumber = segId,
                        word1Based = null,
                        isAllah = isAllah,
                        isRosette = isRosette,
                        attachToPrevious = attachToPrev,
                        widthPx = lr.size.width.toFloat(),
                        heightPx = lr.size.height.toFloat(),
                        baselinePx = lr.firstBaseline,
                        keepWithPrevious = keepWithPrev
                    )
                )
            }

            for (seg in segments) {
                val formatted = QuranRepository.formatTurkishMushafArabic(seg.rawArabic, fontStyle).trim()
                if (formatted.isEmpty()) continue
                val rawWords = formatted.split(Regex("\\s+")).filter { it.isNotEmpty() }
                var bindNext = false
                var boundChain = 0
                for (tok in rawWords) {
                    val isPureMarker = tok == "٭" || (tok.startsWith("﴿") && tok.endsWith("﴾")) || QuranRepository.isStandaloneWaqfToken(tok)
                    if (isPureMarker) {
                        addToken(tok, seg.segmentId, isAllah = false, isRosette = true, attachToPrev = true)
                        bindNext = false
                        boundChain = 0
                    } else if (ORNATE_MARKER_REGEX.containsMatchIn(tok)) {
                        var cursor = 0
                        for (m in ORNATE_MARKER_REGEX.findAll(tok)) {
                            if (m.range.first > cursor) {
                                val part = tok.substring(cursor, m.range.first)
                                addToken(part, seg.segmentId, QuranRepository.isLafzatullahWord(part), isRosette = false, attachToPrev = false, keepWithPrev = bindNext)
                                bindNext = false
                                boundChain = 0
                            }
                            addToken(m.value, seg.segmentId, isAllah = false, isRosette = true, attachToPrev = true)
                            cursor = m.range.last + 1
                        }
                        if (cursor < tok.length) {
                            val tail = tok.substring(cursor)
                            addToken(tail, seg.segmentId, QuranRepository.isLafzatullahWord(tail), isRosette = false, attachToPrev = false, keepWithPrev = bindNext)
                            if (boundChain < 2 && QuranRepository.shouldBindToNextWord(tail)) {
                                bindNext = true
                                boundChain++
                            } else {
                                bindNext = false
                                boundChain = 0
                            }
                        }
                    } else {
                        addToken(tok, seg.segmentId, QuranRepository.isLafzatullahWord(tok), isRosette = false, attachToPrev = false, keepWithPrev = bindNext)
                        if (boundChain < 2 && QuranRepository.shouldBindToNextWord(tok)) {
                            bindNext = true
                            boundChain++
                        } else {
                            bindNext = false
                            boundChain = 0
                        }
                    }
                }
                val rosette = seg.trailingRosette
                if (!rosette.isNullOrBlank()) {
                    addToken(rosette, seg.segmentId, isAllah = false, isRosette = true, attachToPrev = true)
                }
            }

            val paragraph = MushafJustifiedLayout.packJustifiedRtlLines(
                tokens = measureTokens,
                maxWidthPx = maxWidthPx,
                baseSpacePx = baseSpacePx,
                minLineHeightPx = minLineHeightPx,
                justifyFinalLineWhenFull = justifyFinalLineWhenFull
            )
            paragraph to measuredLayouts
        }

        val paragraph = layoutData.first
        val measuredLayouts = layoutData.second
        val totalHeightDp = with(density) { paragraph.totalHeightPx.toDp() } + 4.dp

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp)
                .then(
                    if (onTapSegment != null) {
                        Modifier.pointerInput(paragraph, onTapSegment) {
                            detectTapGestures { pos ->
                                MushafJustifiedLayout.findTappedAyahGlobal(paragraph, pos.x, pos.y)?.let(onTapSegment)
                            }
                        }
                    } else Modifier
                )
        ) {
            val bgPadX = 3.dp.toPx()
            val extraBottomPx = 3.dp.toPx()
            val sharedCorner = CornerRadius(7.dp.toPx(), 7.dp.toPx())

            if (activeSegmentId != null) {
                for (line in paragraph.lines) {
                    val lineH = (line.bottomPx - line.topPx).coerceAtLeast(18f)
                    val bandTop = (line.topPx + lineH * 0.08f).coerceAtLeast(0f)
                    val maxTokBottom = line.tokens.maxOfOrNull { it.bottomPx } ?: line.bottomPx
                    val bandBottom = (maxOf(line.bottomPx, maxTokBottom) + extraBottomPx).coerceAtLeast(bandTop + 18f)
                    val bandHeight = (bandBottom - bandTop).coerceAtMost((size.height - bandTop).coerceAtLeast(16f))

                    var i = 0
                    while (i < line.tokens.size) {
                        val segId = line.tokens[i].ayahGlobalNumber
                        var j = i
                        while (j + 1 < line.tokens.size && line.tokens[j + 1].ayahGlobalNumber == segId) {
                            j++
                        }
                        if (segId == activeSegmentId) {
                            val runLeft = (line.tokens[j].leftPx - bgPadX).coerceAtLeast(0f)
                            val runRight = (line.tokens[i].rightPx + bgPadX).coerceAtMost(size.width)
                            drawRoundRect(
                                color = pal.cursorBg,
                                topLeft = Offset(runLeft, bandTop),
                                size = Size((runRight - runLeft).coerceAtLeast(8f), bandHeight),
                                cornerRadius = sharedCorner
                            )
                            drawRoundRect(
                                color = pal.cursorAccent.copy(alpha = 0.45f),
                                topLeft = Offset(runLeft, bandTop),
                                size = Size((runRight - runLeft).coerceAtLeast(8f), bandHeight),
                                cornerRadius = sharedCorner,
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        i = j + 1
                    }
                }
            }

            for (line in paragraph.lines) {
                for (tok in line.tokens) {
                    val lr = measuredLayouts.getOrNull(tok.tokenIndex) ?: continue
                    drawText(
                        textLayoutResult = lr,
                        topLeft = Offset(tok.leftPx, tok.topPx)
                    )
                }
            }
        }
    }
}

private val CEVSEN_TRANSLIT_DIFF_REGEX = Regex("(hallisn[âa]|ecirn[âa]|neccin[âa])", RegexOption.IGNORE_CASE)

private fun buildCevsenRefrainTranslitAnnotated(
    rawText: String,
    normalColor: Color,
    diffRedColor: Color
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (m in CEVSEN_TRANSLIT_DIFF_REGEX.findAll(rawText)) {
        if (m.range.first > cursor) {
            withStyle(SpanStyle(color = normalColor)) { append(rawText.substring(cursor, m.range.first)) }
        }
        withStyle(SpanStyle(color = diffRedColor, fontWeight = FontWeight.ExtraBold)) { append(m.value) }
        cursor = m.range.last + 1
    }
    if (cursor < rawText.length) {
        withStyle(SpanStyle(color = normalColor)) { append(rawText.substring(cursor)) }
    }
}

private fun isPureBismillahRow(arabic: String): Boolean {
    val tokens = arabic.trim().split(Regex("\\s+"))
    if (tokens.size !in 4..5) return false
    val w0 = QuranRepository.normalizeArabicForMatch(tokens[0])
    val w1 = QuranRepository.normalizeArabicForMatch(tokens[1])
    val w2 = QuranRepository.normalizeArabicForMatch(tokens[2])
    val w3 = QuranRepository.normalizeArabicForMatch(tokens[3])
    return w0.contains("بسم") && w1 == "الله" && w2.contains("رحمن") && w3.contains("رحيم")
}

private data class CevsenSurahShortcut(
    val title: String,
    val subtitle: String,
    val surahNumber: Int,
    val ayahNumber: Int = 1
)

private val CEVSEN_SURAH_SHORTCUTS = listOf(
    CevsenSurahShortcut("Yâsîn Sûresi", "36. Sûre", 36, 1),
    CevsenSurahShortcut("Fetih Sûresi", "48. Sûre", 48, 1),
    CevsenSurahShortcut("Rahmân Sûresi", "55. Sûre", 55, 1),
    CevsenSurahShortcut("Haşir (Son 5 Âyet)", "59:20–24", 59, 20),
    CevsenSurahShortcut("Mülk (Tebâreke)", "67. Sûre", 67, 1),
    CevsenSurahShortcut("Nebe' (Amme)", "78. Sûre", 78, 1),
    CevsenSurahShortcut("Âmenerrasûlü", "Bakara 285–286", 2, 285)
)

private data class CevsenMushafPalette(
    val pageBg: Color,
    val cardBg: Color,
    val frameBg: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val borderCol: Color,
    val goldColor: Color,
    val allahRed: Color,
    val cursorBg: Color,
    val cursorAccent: Color,
    val isNight: Boolean
)

private fun cevsenPaletteFor(mode: QuranThemeMode): CevsenMushafPalette = when (mode) {
    QuranThemeMode.PAPER -> CevsenMushafPalette(
        pageBg = Color(0xFFFAFAFA),
        cardBg = Color.White,
        frameBg = Color.White,
        primaryText = Color(0xFF141917),
        secondaryText = Color(0xFF4F5D57),
        borderCol = Color(0xFFE0E4E1),
        goldColor = Color(0xFF9C7434),
        allahRed = Color(0xFFC62828),
        cursorBg = Color(0xFF1B7A4E).copy(alpha = 0.16f),
        cursorAccent = Color(0xFF1B7A4E),
        isNight = false
    )
    QuranThemeMode.SEPIA -> CevsenMushafPalette(
        pageBg = Color(0xFFEFE5CC),
        cardBg = Color(0xFFFBF4E1),
        frameBg = Color(0xFFFBF4E1),
        primaryText = Color(0xFF21180E),
        secondaryText = Color(0xFF5D503E),
        borderCol = Color(0xFFE0CFAF),
        goldColor = Color(0xFF9B7432),
        allahRed = Color(0xFFB71C1C),
        cursorBg = Color(0xFF1B7A4E).copy(alpha = 0.17f),
        cursorAccent = Color(0xFF1B7A4E),
        isNight = false
    )
    QuranThemeMode.NIGHT -> CevsenMushafPalette(
        pageBg = Color(0xFF0F1514),
        cardBg = Color(0xFF16201E),
        frameBg = Color(0xFF16201E),
        primaryText = Color(0xFFECE6D8),
        secondaryText = Color(0xFFA7B5AE),
        borderCol = Color(0xFF2A3B37),
        goldColor = Color(0xFFD9B66D),
        allahRed = Color(0xFFEF6C6C),
        cursorBg = Color(0xFF34C77B).copy(alpha = 0.24f),
        cursorAccent = Color(0xFF4CD996),
        isNight = true
    )
}

/**
 * Tek Birleşik Cevşen Ekranı (Büyük Cevşen külliyatı + içinde Cevşenü'l-Kebîr 100 Bâb + Faziletli Sûreler + 10 Evrâd Bölümü).
 * Herhangi bir bâb veya bölüm açıldığında üst menüler gizlenir ve Kur'an Mushaf okuyucu düzeni birebir uygulanır.
 */
@Composable
fun CevsenUnifiedScreen(
    prefs: AppPreferences,
    mushafFont: FontFamily,
    isFullscreen: Boolean,
    onFullscreenChanged: (Boolean) -> Unit,
    onReaderActiveChanged: (Boolean) -> Unit,
    onExitToIbadetGrid: () -> Unit = {},
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit,
    onOpenQuranSurah: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val keyboard = LocalSoftwareKeyboardController.current
    val playback by StreamAudioPlayer.state.collectAsState()

    var allBabs by remember { mutableStateOf<List<CevsenBab>>(emptyList()) }
    var bookSections by remember { mutableStateOf<List<BuyukCevsenBookSection>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    // Navigasyon durumları: İbadet Döşeli -> Cevşen Fihristi -> (100 Bâb Dizini) -> Okuyucu
    var showKebirIndex by remember { mutableStateOf(false) }
    var openCevsenStartBab by remember { mutableStateOf<Int?>(null) }
    var openBookSection by remember { mutableStateOf<Pair<BuyukCevsenBookSection, Int>?>(null) }

    var gridMode by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }

    val isReaderOpen = openCevsenStartBab != null || openBookSection != null
    LaunchedEffect(isReaderOpen) {
        onReaderActiveChanged(isReaderOpen)
        if (!isReaderOpen) onFullscreenChanged(false)
    }

    // Telefondaki geri tuşu her zaman bir önceki menüye döner
    BackHandler {
        when {
            openCevsenStartBab != null -> {
                StreamAudioPlayer.stop()
                onFullscreenChanged(false)
                openCevsenStartBab = null
            }
            openBookSection != null -> {
                onFullscreenChanged(false)
                openBookSection = null
            }
            showKebirIndex -> {
                showKebirIndex = false
            }
            else -> {
                onExitToIbadetGrid()
            }
        }
    }

    LaunchedEffect(reloadKey) {
        loading = true
        loadError = null
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val babs = QuranRepository.loadCevsen(context)
                val sections = runCatching { QuranRepository.loadBuyukCevsen(context) }.getOrDefault(emptyList())
                babs to sections
            }
        }
        res.onSuccess { (babs, sections) ->
            allBabs = babs
            bookSections = sections
            if (babs.isEmpty()) loadError = "Cevşen verisi yüklenemedi."
        }.onFailure { err ->
            loadError = "Cevşen yüklenemedi: ${err.localizedMessage ?: "Hata"}"
        }
        loading = false
    }

    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = cs.primary)
                Text("Cevşen hazırlanıyor…", fontSize = 13.sp, color = cs.onSurfaceVariant)
            }
        }
        return
    }

    if (allBabs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(loadError ?: "Cevşen verisi yüklenemedi.", textAlign = TextAlign.Center, fontSize = 13.5.sp)
                Button(onClick = { reloadKey++ }) { Text("Tekrar Dene") }
            }
        }
        return
    }

    // 1) AÇIK CEVŞENÜ'L-KEBÎR MUSHAF OKUYUCU (Kur'an Mushaf Sayfası ile birebir aynı!)
    openCevsenStartBab?.let { startBab ->
        CevsenKebirMushafReader(
            allBabs = allBabs,
            initialBabNumber = startBab,
            mushafFont = mushafFont,
            prefs = prefs,
            playback = playback,
            isFullscreen = isFullscreen,
            onToggleFullscreen = { onFullscreenChanged(!isFullscreen) },
            onBack = {
                StreamAudioPlayer.stop()
                onFullscreenChanged(false)
                openCevsenStartBab = null
            },
            onUpdatePrefs = onUpdatePrefs,
            onHapticTick = onHapticTick
        )
        return
    }

    // 2) AÇIK BÜYÜK CEVŞEN BÖLÜM MUSHAF OKUYUCU (Kur'an Mushaf Sayfası ile birebir aynı!)
    openBookSection?.let { (sec, initialPage) ->
        CevsenBookSectionMushafReader(
            section = sec,
            initialPageNumber = initialPage,
            mushafFont = mushafFont,
            prefs = prefs,
            isFullscreen = isFullscreen,
            onToggleFullscreen = { onFullscreenChanged(!isFullscreen) },
            onBack = {
                onFullscreenChanged(false)
                openBookSection = null
            },
            onUpdatePrefs = onUpdatePrefs,
            onHapticTick = onHapticTick
        )
        return
    }

    // 3) CEVŞENÜ'L-KEBÎR 100 BÂB DİZİNİ (Sağa kaydırma veya geri tuşu ile Cevşen fihristine döner)
    if (showKebirIndex) {
        val hasCevsenBm = prefs.cevsenBookmarkBab in 1..101

        Column(
            modifier = Modifier
                .fillMaxSize()
                .swipeRightToGoBack { showKebirIndex = false }
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Cevşenü'l-Kebîr (100 Bâb)",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (hasCevsenBm) {
                val bmLabel = if (prefs.cevsenBookmarkBab == 101) "Hatim Duası" else "${prefs.cevsenBookmarkBab}. Bâb"
                Surface(
                    onClick = {
                        onHapticTick(false)
                        openCevsenStartBab = prefs.cevsenBookmarkBab
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.heroAccent, modifier = Modifier.size(19.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("KALDIĞIM YER", fontSize = 9.sp, letterSpacing = 0.7.sp, color = Color.White.copy(alpha = 0.8f))
                            Text("Cevşenü'l-Kebîr • $bmLabel", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color.White)
                        }
                        IconButton(
                            onClick = {
                                onHapticTick(false)
                                onUpdatePrefs(prefs.copy(cevsenBookmarkBab = 0))
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkRemove, contentDescription = "Ayracı Kaldır", tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                        Surface(shape = CircleShape, color = extras.heroAccent) {
                            Text(
                                text = "Devam Et",
                                color = Color(0xFF1A221F),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Standart, Kompakt Bâb Arama Kutusu
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surface,
                border = BorderStroke(1.dp, extras.border),
                modifier = Modifier.fillMaxWidth().height(42.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Bâb ara (ör. 1, 36, 100, Rahmân, Hatim)…",
                                fontSize = 12.5.sp,
                                color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(color = cs.onSurface, fontSize = 13.sp),
                            cursorBrush = SolidColor(cs.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Temizle", tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            val filteredBabs = remember(allBabs, searchQuery) {
                val raw = searchQuery.trim()
                if (raw.isEmpty()) allBabs
                else {
                    val normQ = normalizeCevsenSearch(raw)
                    val numQ = raw.toIntOrNull()
                    allBabs.filter { b ->
                        (numQ != null && b.babNumber == numQ) ||
                            b.babNumber.toString().startsWith(raw) ||
                            (b.babNumber == 101 && normalizeCevsenSearch("hatim duasi").contains(normQ)) ||
                            b.translitLines.any { normalizeCevsenSearch(it).contains(normQ) } ||
                            b.turkishLines.any { normalizeCevsenSearch(it).contains(normQ) } ||
                            b.arabicLines.any { it.contains(raw) }
                    }
                }
            }

            // Döşeli / Sıralı Seçici
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${filteredBabs.size} bâb • Okumak istediğiniz bâba dokunun", fontSize = 11.5.sp, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        onClick = { gridMode = true },
                        shape = RoundedCornerShape(10.dp),
                        color = if (gridMode) cs.primary else cs.surface,
                        border = BorderStroke(1.dp, if (gridMode) cs.primary else extras.border)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Rounded.GridView, contentDescription = null, tint = if (gridMode) Color.White else cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            Text("Döşeli", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (gridMode) Color.White else cs.onSurface)
                        }
                    }
                    Surface(
                        onClick = { gridMode = false },
                        shape = RoundedCornerShape(10.dp),
                        color = if (!gridMode) cs.primary else cs.surface,
                        border = BorderStroke(1.dp, if (!gridMode) cs.primary else extras.border)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Rounded.ViewList, contentDescription = null, tint = if (!gridMode) Color.White else cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            Text("Sıralı", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (!gridMode) Color.White else cs.onSurface)
                        }
                    }
                }
            }

            if (filteredBabs.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("“$searchQuery” ile eşleşen bâb bulunamadı.", fontSize = 13.sp, color = cs.onSurfaceVariant)
                        TextButton(onClick = { searchQuery = "" }) { Text("Aramayı Temizle") }
                    }
                }
            } else if (gridMode) {
                val pairs = remember(filteredBabs) { filteredBabs.chunked(2) }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(pairs) { _, rowItems ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (bab in rowItems) {
                                val isBm = prefs.cevsenBookmarkBab == bab.babNumber
                                val babTitle = if (bab.babNumber == 101) "Hatim Duası" else "${bab.babNumber}. Bâb"
                                val firstAr = bab.arabicLines.firstOrNull() ?: bab.duaArabic
                                val firstTr = bab.translitLines.firstOrNull() ?: "Cevşenü'l-Kebîr"
                                Surface(
                                    onClick = {
                                        keyboard?.hide()
                                        openCevsenStartBab = bab.babNumber
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isBm) cs.primary.copy(alpha = 0.08f) else cs.surface,
                                    border = BorderStroke(1.dp, if (isBm) extras.brass else extras.border),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 90.dp)
                                ) {
                                    Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Surface(shape = CircleShape, color = if (isBm) extras.brass else cs.primary.copy(alpha = 0.12f), modifier = Modifier.size(28.dp)) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(if (bab.babNumber == 101) "★" else "${bab.babNumber}", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = if (isBm) Color.White else cs.primary)
                                                }
                                            }
                                            if (isBm) Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.brass, modifier = Modifier.size(16.dp))
                                        }
                                        Text(babTitle, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = cs.onSurface)
                                        Text(
                                            text = QuranRepository.formatTurkishMushafArabic(firstAr),
                                            fontFamily = mushafFont,
                                            fontSize = 15.sp,
                                            color = extras.brass,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.End,
                                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(firstTr, fontSize = 10.5.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(filteredBabs, key = { _, b -> b.babNumber }) { _, bab ->
                        val isBm = prefs.cevsenBookmarkBab == bab.babNumber
                        val babTitle = if (bab.babNumber == 101) "Cevşen Hatim Duası" else "${bab.babNumber}. Bâb"
                        val firstAr = bab.arabicLines.firstOrNull() ?: bab.duaArabic
                        val firstTr = bab.translitLines.firstOrNull() ?: "Cevşenü'l-Kebîr"
                        Surface(
                            onClick = {
                                keyboard?.hide()
                                openCevsenStartBab = bab.babNumber
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isBm) cs.primary.copy(alpha = 0.08f) else cs.surface,
                            border = BorderStroke(1.dp, if (isBm) extras.brass else extras.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                    Surface(shape = RoundedCornerShape(10.dp), color = if (isBm) extras.brass else cs.primary.copy(alpha = 0.12f), modifier = Modifier.size(36.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(if (bab.babNumber == 101) "★" else "${bab.babNumber}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = if (isBm) Color.White else cs.primary)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(babTitle, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = cs.onSurface)
                                        Text(firstTr, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Text(
                                    text = QuranRepository.formatTurkishMushafArabic(firstAr),
                                    fontFamily = mushafFont,
                                    fontSize = 16.sp,
                                    color = extras.brass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                    modifier = Modifier.widthIn(max = 120.dp).padding(start = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // =========================================================================
    // 4) TEK BİRLEŞİK CEVŞEN FİHRİSTİ (Cevşenü'l-Kebîr + Sûreler + 10 Evrâd)
    // =========================================================================
    val hasCevsenBm = prefs.cevsenBookmarkBab in 1..101
    val bmBookSection = remember(bookSections, prefs.buyukCevsenBookmarkSection) {
        bookSections.firstOrNull { it.id == prefs.buyukCevsenBookmarkSection }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(9.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        modifier = Modifier
            .fillMaxSize()
            .swipeRightToGoBack { onExitToIbadetGrid() }
    ) {
        // Kaldığım Yer (Ayraç) Kartı — Varsa tek dokunuşla aç & kaldır
        item {
            when {
                hasCevsenBm -> {
                    val bmLabel = if (prefs.cevsenBookmarkBab == 101) "Hatim Duası" else "${prefs.cevsenBookmarkBab}. Bâb"
                    Surface(
                        onClick = {
                            onHapticTick(false)
                            openCevsenStartBab = prefs.cevsenBookmarkBab
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = cs.primary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.18f), modifier = Modifier.size(34.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.heroAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("KALDIĞIM YER (AYRAÇ)", fontSize = 9.5.sp, letterSpacing = 0.7.sp, color = Color.White.copy(alpha = 0.82f))
                                Text("Cevşenü'l-Kebîr • $bmLabel", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = {
                                    onHapticTick(false)
                                    onUpdatePrefs(prefs.copy(cevsenBookmarkBab = 0))
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.BookmarkRemove, contentDescription = "Ayracı Kaldır", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(18.dp))
                            }
                            Surface(shape = CircleShape, color = extras.heroAccent) {
                                Text("Devam Et", color = Color(0xFF1A221F), fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
                bmBookSection != null -> {
                    val bmPage = prefs.buyukCevsenBookmarkPage.coerceIn(1, bmBookSection.pages.size.coerceAtLeast(1))
                    Surface(
                        onClick = {
                            onHapticTick(false)
                            openBookSection = bmBookSection to bmPage
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = cs.primary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.18f), modifier = Modifier.size(34.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.heroAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("KALDIĞIM YER (AYRAÇ)", fontSize = 9.5.sp, letterSpacing = 0.7.sp, color = Color.White.copy(alpha = 0.82f))
                                Text("${bmBookSection.title} • Sayfa $bmPage", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = {
                                    onHapticTick(false)
                                    onUpdatePrefs(prefs.copy(buyukCevsenBookmarkSection = "", buyukCevsenBookmarkPage = 1))
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.BookmarkRemove, contentDescription = "Ayracı Kaldır", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(18.dp))
                            }
                            Surface(shape = CircleShape, color = extras.heroAccent) {
                                Text("Devam Et", color = Color(0xFF1A221F), fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
                else -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.primary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Henüz ayraç eklenmedi. Okuma sayfasındaki ayraç (🔖) simgesine dokunarak kaldığınız yeri kaydedebilirsiniz.",
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 1) Cevşenü'l-Kebîr (100 Bâb + Hatim Duası) — Doğrudan Oku veya 100 Bâb Dizini
        item {
            Surface(
                onClick = {
                    onHapticTick(false)
                    showKebirIndex = true
                },
                shape = RoundedCornerShape(16.dp),
                color = cs.primary.copy(alpha = 0.09f),
                border = BorderStroke(1.2.dp, cs.primary.copy(alpha = 0.38f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(shape = RoundedCornerShape(11.dp), color = cs.primary, modifier = Modifier.size(38.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("1", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cevşenü'l-Kebîr", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = cs.primary)
                            Text("100 Bâb + Hatim Duası • İshak Danış sesli takip", fontSize = 11.5.sp, color = cs.onSurfaceVariant)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onHapticTick(false)
                                openCevsenStartBab = prefs.cevsenBookmarkBab.takeIf { it in 1..101 } ?: 1
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                        ) {
                            Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (hasCevsenBm) "${prefs.cevsenBookmarkBab}. Bâbdan Oku" else "1. Bâbdan Oku", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                onHapticTick(false)
                                showKebirIndex = true
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("100 Bâb Listesi", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 2) Faziletli Kur'an Sûreleri (Kur'an Mushafında açılır)
        item {
            Surface(
                shape = RoundedCornerShape(15.dp),
                color = cs.surface,
                border = BorderStroke(1.dp, extras.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Surface(shape = RoundedCornerShape(10.dp), color = cs.primary.copy(alpha = 0.12f), modifier = Modifier.size(32.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("2", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = cs.primary)
                            }
                        }
                        Column {
                            Text("Faziletli Kur'an Sûreleri", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = cs.onSurface)
                            Text("Kur'an Mushafında açılır", fontSize = 11.sp, color = cs.onSurfaceVariant)
                        }
                    }
                    val surahRows = CEVSEN_SURAH_SHORTCUTS.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        surahRows.forEach { rowItems ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowItems.forEach { item ->
                                    Surface(
                                        onClick = {
                                            onHapticTick(false)
                                            onOpenQuranSurah(item.surahNumber, item.ayahNumber)
                                        },
                                        shape = RoundedCornerShape(11.dp),
                                        color = extras.subtleSurface,
                                        border = BorderStroke(1.dp, extras.border),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(item.subtitle, fontSize = 10.sp, color = cs.onSurfaceVariant, maxLines = 1)
                                            }
                                            Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = cs.primary, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 3–12) Evrâd & Dualar (Evrâd-ı Kudsiye, Delâilü'n-Nûr, Sekîne, Tahmîdiye, Celcelûtiye vb.)
        itemsIndexed(bookSections, key = { _, sec -> sec.id }) { idx, sec ->
            val isBm = prefs.buyukCevsenBookmarkSection == sec.id
            Surface(
                onClick = {
                    onHapticTick(false)
                    val targetPage = if (isBm) prefs.buyukCevsenBookmarkPage.coerceIn(1, sec.pages.size.coerceAtLeast(1)) else 1
                    openBookSection = sec to targetPage
                },
                shape = RoundedCornerShape(14.dp),
                color = if (isBm) cs.primary.copy(alpha = 0.08f) else cs.surface,
                border = BorderStroke(1.dp, if (isBm) extras.brass else extras.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isBm) extras.brass else cs.primary.copy(alpha = 0.12f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("${idx + 3}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = if (isBm) Color.White else cs.primary)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = sec.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isBm) Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.brass, modifier = Modifier.size(15.dp))
                        }
                        Text("${sec.subtitle} • ${sec.pages.size} sayfa", fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CevsenThemeStrip(
    current: QuranThemeMode,
    accentColor: Color,
    onSelect: (QuranThemeMode) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(
            Triple(QuranThemeMode.PAPER, Color(0xFFFFFFFF), Icons.Rounded.LightMode),
            Triple(QuranThemeMode.SEPIA, Color(0xFFF3E6C8), Icons.Rounded.MenuBook),
            Triple(QuranThemeMode.NIGHT, Color(0xFF182422), Icons.Rounded.DarkMode)
        ).forEach { (mode, swatch, icon) ->
            val sel = current == mode
            Surface(
                onClick = { onSelect(mode) },
                shape = CircleShape,
                color = swatch,
                border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) accentColor else Color(0xFFB5A992)),
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = mode.titleTr,
                        tint = if (mode == QuranThemeMode.NIGHT) Color(0xFFECE6D8) else Color(0xFF3E3529),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CevsenOrnamentalHeader(
    title: String,
    arabicBadge: String = "",
    goldColor: Color,
    primaryText: Color,
    mushafFont: FontFamily,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = goldColor.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, goldColor.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = goldColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (arabicBadge.isNotBlank()) {
                Text(
                    text = arabicBadge,
                    fontFamily = mushafFont,
                    fontSize = 16.sp,
                    color = primaryText,
                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
            trailingAction?.invoke()
        }
    }
}

@Composable
private fun CevsenBismillahLine(
    mushafFont: FontFamily,
    fontSizeSp: Int,
    pal: CevsenMushafPalette,
    isHighlighted: Boolean = false
) {
    val size = (fontSizeSp + 1).coerceIn(20, 34)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isHighlighted) pal.cursorBg else Color.Transparent,
        border = if (isHighlighted) BorderStroke(1.2.dp, pal.cursorAccent) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = buildMushafSingleText(
                rawText = QuranRepository.BISMILLAH_DISPLAY,
                normalColor = pal.primaryText,
                allahRed = pal.allahRed,
                goldColor = pal.goldColor,
                fontStyle = LocalQuranFontStyle.current
            ),
            fontFamily = mushafFont,
            fontSize = size.sp,
            lineHeight = (size * 1.85f).sp,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

/**
 * Kur'an Mushaf Sayfası (`SingleScreenMushafPage`) ile birebir aynı çift altın çerçeve + sayfa içi üst araç şeridi.
 */
@Composable
private fun MushafFramedPageContainer(
    pal: CevsenMushafPalette,
    headerLeft: String,
    headerRightPage: String,
    isFullscreen: Boolean,
    showMeal: Boolean,
    hasAudio: Boolean,
    isAudioPlaying: Boolean,
    isBookmarked: Boolean,
    fontSizeSp: Int,
    accentColor: Color,
    scrollState: ScrollState = rememberScrollState(),
    onTogglePlayback: () -> Unit,
    onToggleMeal: () -> Unit,
    onFontChange: (Int) -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleFullscreen: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (isFullscreen) 4.dp else 7.dp, vertical = if (isFullscreen) 4.dp else 5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(if (isFullscreen) 12.dp else 16.dp),
            color = pal.frameBg,
            border = BorderStroke(1.4.dp, pal.goldColor.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                shape = RoundedCornerShape(if (isFullscreen) 9.dp else 12.dp),
                color = Color.Transparent,
                border = BorderStroke(0.7.dp, pal.goldColor.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxSize().padding(4.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    val btnSize = if (isFullscreen) 38.dp else 32.dp
                    if (isFullscreen) {
                        // Tam Ekran Üst Şerit: Kur'an'dakiyle birebir aynı 2 satır (başlık küçülmez, solda Oynat+Meal, sağda A-/A+/Ayraç/Küçült)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = headerLeft,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pal.goldColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(
                                    text = headerRightPage,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pal.secondaryText,
                                    maxLines = 1
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (hasAudio) {
                                        Surface(
                                            onClick = onTogglePlayback,
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isAudioPlaying) Color(0xFFC62828) else pal.cursorAccent,
                                            modifier = Modifier.size(btnSize)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isAudioPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (isAudioPlaying) "Durdur" else "Dinle",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(23.dp)
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        onClick = onToggleMeal,
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (showMeal) accentColor else accentColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.1.dp, accentColor.copy(alpha = if (showMeal) 1f else 0.55f)),
                                        modifier = Modifier.height(btnSize).widthIn(min = 54.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
                                            Text(
                                                text = if (showMeal) "Meal ✕" else "Meal",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (showMeal) Color.White else accentColor,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Surface(
                                        onClick = { onFontChange((fontSizeSp - 2).coerceAtLeast(18)) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = pal.goldColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.1.dp, pal.goldColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(btnSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("A-", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = pal.primaryText)
                                        }
                                    }
                                    Surface(
                                        onClick = { onFontChange((fontSizeSp + 2).coerceAtMost(38)) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = pal.goldColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.1.dp, pal.goldColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(btnSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("A+", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = pal.primaryText)
                                        }
                                    }
                                    Spacer(Modifier.width(3.dp))
                                    Surface(
                                        onClick = onToggleBookmark,
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isBookmarked) pal.goldColor else pal.goldColor.copy(alpha = 0.12f),
                                        border = BorderStroke(1.1.dp, if (isBookmarked) pal.goldColor else pal.goldColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(btnSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                contentDescription = "Ayraç",
                                                tint = if (isBookmarked) Color.White else pal.goldColor,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = onToggleFullscreen,
                                        shape = RoundedCornerShape(10.dp),
                                        color = pal.goldColor.copy(alpha = 0.12f),
                                        border = BorderStroke(1.1.dp, pal.goldColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(btnSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.FullscreenExit, contentDescription = "Küçült", tint = pal.primaryText, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Normal Modda Sayfa İçi Üst Şerit (Kur'an'dakiyle birebir aynı: Solda bilgi, sağda [A-][A+] [Ayraç][Tam Ekran])
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = headerLeft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = pal.goldColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    onClick = { onFontChange((fontSizeSp - 2).coerceAtLeast(18)) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = pal.goldColor.copy(alpha = 0.13f),
                                    border = BorderStroke(1.dp, pal.goldColor.copy(alpha = 0.4f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("A-", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = pal.primaryText)
                                    }
                                }
                                Surface(
                                    onClick = { onFontChange((fontSizeSp + 2).coerceAtMost(38)) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = pal.goldColor.copy(alpha = 0.13f),
                                    border = BorderStroke(1.dp, pal.goldColor.copy(alpha = 0.4f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("A+", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = pal.primaryText)
                                    }
                                }
                                Spacer(Modifier.width(4.dp))
                                Surface(
                                    onClick = onToggleBookmark,
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isBookmarked) pal.goldColor else pal.goldColor.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, if (isBookmarked) pal.goldColor else pal.goldColor.copy(alpha = 0.38f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = "Ayraç",
                                            tint = if (isBookmarked) Color.White else pal.goldColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onToggleFullscreen,
                                    shape = RoundedCornerShape(8.dp),
                                    color = pal.goldColor.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, pal.goldColor.copy(alpha = 0.38f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Fullscreen, contentDescription = "Tam Ekran", tint = pal.primaryText, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = pal.goldColor.copy(alpha = 0.25f), thickness = 0.8.dp)

                    // İçerik Alanı
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(horizontal = if (isFullscreen) 11.dp else 13.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content
                    )
                }
            }
        }
    }
}

/**
 * Kur'an Mushaf Sayfası ile birebir aynı Cevşenü'l-Kebîr (100 Bâb + Hatim Duası) Okuyucu:
 * - Mushaf modunda: İki yana yaslı (TextAlign.Justify) kesintisiz Arapça metin, altın ﴿١﴾..﴿١٠﴾ durakları, kırmızı Lafzatullah,
 *   üstte tek satır Besmele, altta yeşil nakaratta değişen kelime (خَلِّصْنَا / اَجِرْنَا / نَجِّنَا) kırmızı, canlı sesli takip vurgusu!
 * - Meal modunda: Fıkra fıkra Arapça + isteğe bağlı Okunuş + Türkçe Meal.
 */
@Composable
private fun CevsenKebirMushafReader(
    allBabs: List<CevsenBab>,
    initialBabNumber: Int,
    mushafFont: FontFamily,
    prefs: AppPreferences,
    playback: com.acavdar.mikat.notifications.StreamPlaybackState,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onBack: () -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val scope = rememberCoroutineScope()

    val pal = remember(prefs.quranThemeMode) { cevsenPaletteFor(prefs.quranThemeMode) }
    val babsPerPage = prefs.cevsenBabsPerPage.coerceIn(1, 10)
    val pages = remember(allBabs, babsPerPage) { allBabs.chunked(babsPerPage) }
    val initialPageIndex = remember(pages, initialBabNumber) {
        pages.indexOfFirst { pg -> pg.any { it.babNumber == initialBabNumber } }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPageIndex, pageCount = { pages.size })

    var showMeal by remember { mutableStateOf(false) }
    var showTranslit by remember { mutableStateOf(false) }
    var styleMenuExpanded by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    // Dokunulan satırın/fıkranın mealini sesi başlatmadan veya kesmeden göstermek için
    var inspectedLine by remember { mutableStateOf<Pair<CevsenBab, Int>?>(null) }

    // Sayfada kaç bâb olursa olsun hedef bâbın tam başlangıcına (sayfa + dikey konum) gitmek için
    var pendingJumpBab by remember { mutableStateOf<Int?>(initialBabNumber) }
    var pendingJumpNonce by remember { mutableIntStateOf(1) }

    fun jumpToBab(targetBab: Int) {
        val safeBab = targetBab.coerceIn(1, allBabs.size.coerceAtLeast(1))
        pendingJumpBab = safeBab
        pendingJumpNonce++
    }

    LaunchedEffect(pages, pendingJumpNonce) {
        val targetBab = pendingJumpBab ?: return@LaunchedEffect
        val targetIdx = pages.indexOfFirst { pg -> pg.any { it.babNumber == targetBab } }
        if (targetIdx >= 0 && targetIdx != pagerState.currentPage) {
            pagerState.scrollToPage(targetIdx)
        }
    }

    val currentPageBabs = pages.getOrNull(pagerState.currentPage).orEmpty()
    val firstBabOnPage = currentPageBabs.firstOrNull()?.babNumber ?: 1
    val lastBabOnPage = currentPageBabs.lastOrNull()?.babNumber ?: firstBabOnPage

    val activeAudioBabNum = remember(playback.activeKey) {
        playback.activeKey?.removePrefix("cevsen_")?.toIntOrNull()
    }

    // -2: 1. Bâb Besmele, 0..N-1: fıkra/satır, N: Sübhâneke nakaratı
    var activeTrackedLineIdx by remember { mutableIntStateOf(-1) }
    LaunchedEffect(playback.activeKey, playback.isPlaying, playback.isLoading, playback.durationMs) {
        val babNum = activeAudioBabNum
        if (babNum == null || (!playback.isPlaying && !playback.isLoading)) {
            activeTrackedLineIdx = -1
            return@LaunchedEffect
        }
        val babObj = allBabs.firstOrNull { it.babNumber == babNum }
        if (babObj == null) {
            activeTrackedLineIdx = -1
            return@LaunchedEffect
        }
        // Yüklenme veya 0. saniye anında: 1. Bâb'da Besmeleden, diğerlerinde 1. fıkradan başlat
        if (playback.isLoading) {
            activeTrackedLineIdx = if (babNum == 1) -2 else 0
            return@LaunchedEffect
        }

        while (true) {
            val pos = StreamAudioPlayer.currentPositionMs()
            val dur = playback.durationMs.toLong()
            if (pos >= 0L && dur > 1500L) {
                activeTrackedLineIdx = QuranRepository.computeCevsenTrackedSlot(babObj, pos, dur)
            } else if (playback.isPlaying) {
                activeTrackedLineIdx = if (babNum == 1) -2 else 0
            }
            delay(80L)
        }
    }

    fun playFromBab(bab: CevsenBab) {
        jumpToBab(bab.babNumber)
        val key = "cevsen_${bab.babNumber}"
        val label = if (bab.babNumber == 101) "Cevşen Hatim Duası • İshak Danış" else "Cevşen ${bab.babNumber}. Bâb • İshak Danış"
        StreamAudioPlayer.playUrl(
            context = context,
            key = key,
            label = label,
            url = QuranRepository.cevsenAudioUrl(bab.babNumber),
            onCompleted = {
                val curIdx = allBabs.indexOfFirst { it.babNumber == bab.babNumber }
                if (curIdx >= 0 && curIdx + 1 in allBabs.indices) {
                    playFromBab(allBabs[curIdx + 1])
                }
            }
        )
    }

    val mealFontSp = ((prefs.quranFontSizeSp - 9).coerceIn(12, 24)).toFloat()
    val pageRangeTitle = when {
        firstBabOnPage == 101 -> "Cevşen Hatim Duası"
        firstBabOnPage == lastBabOnPage -> "Cevşenü'l-Kebîr • $firstBabOnPage. Bâb"
        lastBabOnPage == 101 -> "Cevşenü'l-Kebîr • $firstBabOnPage. Bâb – Hatim"
        else -> "Cevşenü'l-Kebîr • $firstBabOnPage–$lastBabOnPage. Bâb"
    }
    val isCurrentPageBookmarked = currentPageBabs.any { it.babNumber == prefs.cevsenBookmarkBab }
    val isAudioActive = playback.activeKey != null

    Column(modifier = Modifier.fillMaxSize().background(pal.pageBg)) {
        // Kur'an Okuyucu ile BİREBİR aynı 2 satırlık üst bar (Tam ekranda GİZLENİR!)
        if (!isFullscreen) {
            Surface(color = pal.cardBg, border = BorderStroke(1.dp, pal.borderCol)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Satır 1: Geri + Başlık/Alt başlık + ☀️📜🌙 Tema Şeridi
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Geri", tint = pal.primaryText, modifier = Modifier.size(22.dp))
                            }
                            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                                Text(
                                    text = pageRangeTitle,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = pal.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Sayfa ${pagerState.currentPage + 1} / ${pages.size} • Sayfada $babsPerPage Bâb",
                                    fontSize = 10.5.sp,
                                    color = pal.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        CevsenThemeStrip(
                            current = prefs.quranThemeMode,
                            accentColor = cs.primary,
                            onSelect = { mode ->
                                onHapticTick(false)
                                onUpdatePrefs(prefs.copy(quranThemeMode = mode))
                            }
                        )
                    }

                    // Satır 2: [ ▶ | İshak Danış ] + [ Hat & Bâb ▾ ] + [ Meali Göster / Kapat ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Sesli Takip Kutusu (Kur'an Hafız kutusuyla aynı tasarım)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isAudioActive) cs.primary.copy(alpha = 0.10f) else pal.pageBg,
                            border = BorderStroke(1.2.dp, if (isAudioActive) cs.primary else pal.borderCol),
                            modifier = Modifier.weight(1.05f).height(40.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    onClick = {
                                        onHapticTick(false)
                                        if (isAudioActive) StreamAudioPlayer.stop()
                                        else playFromBab(currentPageBabs.firstOrNull() ?: allBabs.first())
                                    },
                                    color = if (isAudioActive) Color(0xFFC62828) else cs.primary,
                                    shape = RoundedCornerShape(topStart = 11.dp, bottomStart = 11.dp),
                                    modifier = Modifier.fillMaxHeight().width(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (playback.isLoading) {
                                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                        } else {
                                            Icon(
                                                imageVector = if (isAudioActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                contentDescription = if (isAudioActive) "Durdur" else "Dinle",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (isAudioActive) (activeAudioBabNum?.let { if (it == 101) "Hatim • Çalıyor" else "$it. Bâb • Çalıyor" } ?: "İshak Danış") else "İshak Danış",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAudioActive) cs.primary else pal.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            if (isAudioActive) StreamAudioPlayer.togglePauseResume()
                                            else playFromBab(currentPageBabs.firstOrNull() ?: allBabs.first())
                                        }
                                        .padding(horizontal = 8.dp)
                                )
                            }
                        }

                        // Hat & Okunuş Menüsü (Kur'an'daki Hat seçicisi ile aynı düzen)
                        Box(modifier = Modifier.weight(0.95f)) {
                            Surface(
                                onClick = { styleMenuExpanded = !styleMenuExpanded },
                                shape = RoundedCornerShape(10.dp),
                                color = pal.pageBg,
                                border = BorderStroke(1.dp, if (styleMenuExpanded) cs.primary else pal.borderCol),
                                modifier = Modifier.fillMaxWidth().height(40.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Hat: ${prefs.quranFontStyle.shortTr}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pal.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (styleMenuExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Hat Seç",
                                        tint = pal.secondaryText,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = styleMenuExpanded,
                                onDismissRequest = { styleMenuExpanded = false },
                                modifier = Modifier.widthIn(min = 210.dp)
                            ) {
                                QuranFontStyle.entries.forEach { fs ->
                                    val sel = prefs.quranFontStyle == fs
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Hat: ${fs.titleTr}",
                                                fontSize = 12.5.sp,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sel) pal.goldColor else cs.onSurface
                                            )
                                        },
                                        trailingIcon = if (sel) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = pal.goldColor, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            styleMenuExpanded = false
                                            onHapticTick(false)
                                            onUpdatePrefs(prefs.copy(quranFontStyle = fs))
                                        }
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (showTranslit) "Okunuşu Gizle ✓" else "Latin Okunuşu Göster",
                                            fontSize = 12.5.sp,
                                            fontWeight = if (showTranslit) FontWeight.Bold else FontWeight.Normal,
                                            color = if (showTranslit) cs.primary else cs.onSurface
                                        )
                                    },
                                    onClick = {
                                        showTranslit = !showTranslit
                                        if (showTranslit) showMeal = true
                                        styleMenuExpanded = false
                                    }
                                )
                            }
                        }

                        // Meali Göster / Meali Kapat (Kur'an'dakiyle birebir aynı buton!)
                        Surface(
                            onClick = {
                                onHapticTick(false)
                                showMeal = !showMeal
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (showMeal) cs.primary else cs.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.2.dp, cs.primary.copy(alpha = if (showMeal) 1f else 0.50f)),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 9.dp)
                            ) {
                                Icon(
                                    imageVector = if (showMeal) Icons.Rounded.MenuBook else Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = if (showMeal) Color.White else cs.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (showMeal) "Meali Kapat" else "Meali Göster",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showMeal) Color.White else cs.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        if (playback.error != null) {
            Surface(color = cs.error, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(playback.error ?: "", color = Color.White, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = { StreamAudioPlayer.stop() }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Kapat", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Sayfalı Kur'an Mushaf Görünümlü Cevşenü'l-Kebîr Alanı
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { pageIdx ->
            val pageBabs = pages.getOrNull(pageIdx).orEmpty()
            val pFirst = pageBabs.firstOrNull()?.babNumber ?: 1
            val pLast = pageBabs.lastOrNull()?.babNumber ?: pFirst
            val hdrLeft = when {
                pFirst == 101 -> "Cevşen Hatim Duası"
                pFirst == pLast -> "$pFirst. Bâb • Cevşenü'l-Kebîr"
                else -> "$pFirst–$pLast. Bâb • Cevşenü'l-Kebîr"
            }
            val pageBookmarked = pageBabs.any { it.babNumber == prefs.cevsenBookmarkBab }

            val pageScrollState = rememberScrollState()
            val babYOffsets = remember(pageBabs) { mutableStateMapOf<Int, Int>() }

            // Hedef bâba gidildiğinde (sayfada birden fazla bâb olsa bile!) doğrudan o bâbın başına kaydır
            LaunchedEffect(pagerState.currentPage, pendingJumpBab, pendingJumpNonce, pageBabs, babYOffsets.size) {
                if (pagerState.currentPage != pageIdx) return@LaunchedEffect
                val target = pendingJumpBab ?: return@LaunchedEffect
                if (pageBabs.any { it.babNumber == target }) {
                    val y = if (target == pFirst) 0 else babYOffsets[target]
                    if (y != null) {
                        pageScrollState.scrollTo(y.coerceAtLeast(0))
                        pendingJumpBab = null
                    }
                }
            }

            // Sesli takip bir sonraki bâba geçtiğinde o bâb aynı sayfadaysa görünür alana kaydır
            LaunchedEffect(activeAudioBabNum, pageBabs) {
                val aBab = activeAudioBabNum ?: return@LaunchedEffect
                if (pageBabs.any { it.babNumber == aBab }) {
                    val y = if (aBab == pFirst) 0 else babYOffsets[aBab]
                    if (y != null) {
                        pageScrollState.animateScrollTo(y.coerceAtLeast(0))
                    }
                }
            }

            MushafFramedPageContainer(
                pal = pal,
                headerLeft = hdrLeft,
                headerRightPage = "Sayfa ${pageIdx + 1}/${pages.size}",
                isFullscreen = isFullscreen,
                showMeal = showMeal,
                hasAudio = true,
                isAudioPlaying = isAudioActive,
                isBookmarked = pageBookmarked,
                fontSizeSp = prefs.quranFontSizeSp,
                accentColor = cs.primary,
                scrollState = pageScrollState,
                onTogglePlayback = {
                    onHapticTick(false)
                    if (isAudioActive) StreamAudioPlayer.stop()
                    else playFromBab(pageBabs.firstOrNull() ?: allBabs.first())
                },
                onToggleMeal = {
                    onHapticTick(false)
                    showMeal = !showMeal
                },
                onFontChange = { nextSize ->
                    onHapticTick(false)
                    onUpdatePrefs(prefs.copy(quranFontSizeSp = nextSize))
                },
                onToggleBookmark = {
                    onHapticTick(true)
                    val nextBm = if (pageBookmarked) 0 else pFirst
                    onUpdatePrefs(prefs.copy(cevsenBookmarkBab = nextBm))
                },
                onToggleFullscreen = onToggleFullscreen
            ) {
                pageBabs.forEach { bab ->
                    val isThisBabPlaying = activeAudioBabNum == bab.babNumber
                    val babTitle = if (bab.babNumber == 101) "Cevşen Hatim Duası" else "${bab.babNumber}. Bâb"
                    val arBadge = if (bab.babNumber == 101) "دُعَاءُ الْخَتْمِ" else "اَلْبَابُ ${toArabicDigitsCevsen(bab.babNumber)}"
                    val refrainGreen = if (pal.isNight) Color(0xFF9BE6C2) else cs.primary

                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                babYOffsets[bab.babNumber] = coords.positionInParent().y.toInt()
                            }
                    ) {
                        // 1) Altın Tezhipli Bâb Başlık Şeridi (Sure başlığı gibi)
                        CevsenOrnamentalHeader(
                            title = babTitle,
                            arabicBadge = arBadge,
                            goldColor = pal.goldColor,
                            primaryText = pal.primaryText,
                            mushafFont = mushafFont,
                            trailingAction = {
                                IconButton(
                                    onClick = {
                                        onHapticTick(false)
                                        if (isThisBabPlaying) StreamAudioPlayer.stop()
                                        else playFromBab(bab)
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isThisBabPlaying) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                        contentDescription = "Bâbı Dinle",
                                        tint = if (isThisBabPlaying) Color(0xFFC62828) else cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        )

                        // 2) 1. Bâb ve Hatim Duası başında ortalanmış Besmele-i Şerîfe (1. Bâb'da sesli takip Besmeleden başlar!)
                        if (bab.babNumber == 1 || bab.babNumber == 101) {
                            CevsenBismillahLine(
                                mushafFont = mushafFont,
                                fontSizeSp = prefs.quranFontSizeSp,
                                pal = pal,
                                isHighlighted = isThisBabPlaying && activeTrackedLineIdx == -2
                            )
                        }

                        if (!showMeal) {
                            // =========================================================
                            // MUSHAF MODU: KNUTH–PLASS DENGELİ İKİ YANA YASLI KUR'AN DÜZENİ!
                            // =========================================================
                            if (bab.arabicLines.isNotEmpty()) {
                                val babSegments = remember(bab.babNumber, bab.arabicLines) {
                                    bab.arabicLines.mapIndexed { idx, line ->
                                        CevsenJustifiedSegment(
                                            segmentId = idx,
                                            rawArabic = line,
                                            trailingRosette = "﴿${toArabicDigitsCevsen(idx + 1)}﴾"
                                        )
                                    }
                                }
                                CevsenKnuthPlassMushafBlock(
                                    segments = babSegments,
                                    mushafFont = mushafFont,
                                    fontStyle = prefs.quranFontStyle,
                                    fontSizeSp = prefs.quranFontSizeSp,
                                    pal = pal,
                                    activeSegmentId = if (isThisBabPlaying) activeTrackedLineIdx else null,
                                    justifyFinalLineWhenFull = false,
                                    onTapSegment = { hitIdx ->
                                        if (hitIdx in bab.arabicLines.indices) {
                                            onHapticTick(false)
                                            inspectedLine = bab to hitIdx
                                        }
                                    }
                                )
                            } else if (bab.duaArabic.isNotBlank()) {
                                val duaSegments = remember(bab.babNumber, bab.duaArabic) {
                                    listOf(CevsenJustifiedSegment(segmentId = 0, rawArabic = bab.duaArabic))
                                }
                                CevsenKnuthPlassMushafBlock(
                                    segments = duaSegments,
                                    mushafFont = mushafFont,
                                    fontStyle = prefs.quranFontStyle,
                                    fontSizeSp = prefs.quranFontSizeSp,
                                    pal = pal,
                                    justifyFinalLineWhenFull = false
                                )
                            }

                            // Sahih Cevşen Nakaratı — Bâblara göre değişen kelime (خَلِّصْنَا / اَجِرْنَا / نَجِّنَا) KIRMIZI!
                            if (bab.babNumber <= 100) {
                                val refrainAr = bab.duaArabic.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_AR }
                                val isRefrainTracked = isThisBabPlaying && activeTrackedLineIdx >= bab.arabicLines.size
                                Surface(
                                    onClick = {
                                        onHapticTick(false)
                                        inspectedLine = bab to bab.arabicLines.size
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isRefrainTracked) pal.cursorBg else pal.goldColor.copy(alpha = 0.09f),
                                    border = BorderStroke(
                                        width = if (isRefrainTracked) 1.3.dp else 0.9.dp,
                                        color = if (isRefrainTracked) pal.cursorAccent else pal.goldColor.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = buildCevsenRefrainAnnotated(
                                            rawText = refrainAr,
                                            greenColor = refrainGreen,
                                            diffRedColor = pal.allahRed,
                                            goldColor = pal.goldColor,
                                            fontStyle = prefs.quranFontStyle
                                        ),
                                        fontFamily = mushafFont,
                                        fontSize = (prefs.quranFontSizeSp - 1).coerceAtLeast(18).sp,
                                        lineHeight = ((prefs.quranFontSizeSp - 1).coerceAtLeast(18) * 1.92f).sp,
                                        textAlign = TextAlign.Center,
                                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        } else {
                            // =========================================================
                            // MEAL MODU: FIKRA BAZINDA ARAPÇA + OKUNUŞ + MEAL
                            // =========================================================
                            if (bab.arabicLines.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    bab.arabicLines.forEachIndexed { idx, arLine ->
                                        val isTracked = isThisBabPlaying && activeTrackedLineIdx == idx
                                        val trLine = bab.translitLines.getOrNull(idx).orEmpty()
                                        val meLine = bab.turkishLines.getOrNull(idx).orEmpty()
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isTracked) pal.cursorBg else pal.pageBg.copy(alpha = 0.55f),
                                            border = BorderStroke(
                                                if (isTracked) 1.3.dp else 0.8.dp,
                                                if (isTracked) pal.cursorAccent else pal.borderCol
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = buildAnnotatedString {
                                                        appendMushafStyledSegment(arLine, pal.primaryText, pal.allahRed, pal.goldColor)
                                                        withStyle(SpanStyle(color = pal.goldColor)) {
                                                            append(" ﴿${toArabicDigitsCevsen(idx + 1)}﴾")
                                                        }
                                                    },
                                                    fontFamily = mushafFont,
                                                    fontSize = prefs.quranFontSizeSp.sp,
                                                    lineHeight = (prefs.quranFontSizeSp * 1.90f).sp,
                                                    textAlign = TextAlign.Right,
                                                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                if (showTranslit && trLine.isNotBlank()) {
                                                    Text(trLine, fontSize = (mealFontSp - 0.5f).coerceAtLeast(11.5f).sp, lineHeight = (mealFontSp * 1.45f).sp, color = pal.goldColor, fontWeight = FontWeight.Medium)
                                                }
                                                if (meLine.isNotBlank()) {
                                                    Text(meLine, fontSize = mealFontSp.sp, lineHeight = (mealFontSp * 1.52f).sp, color = pal.secondaryText)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (bab.duaArabic.isNotBlank()) {
                                val mealDuaSegments = remember(bab.babNumber, bab.duaArabic) {
                                    listOf(CevsenJustifiedSegment(segmentId = 0, rawArabic = bab.duaArabic))
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CevsenKnuthPlassMushafBlock(
                                        segments = mealDuaSegments,
                                        mushafFont = mushafFont,
                                        fontStyle = prefs.quranFontStyle,
                                        fontSizeSp = prefs.quranFontSizeSp,
                                        pal = pal,
                                        justifyFinalLineWhenFull = false
                                    )
                                    if (showTranslit && bab.duaTranslit.isNotBlank()) {
                                        Text(bab.duaTranslit, fontSize = mealFontSp.sp, lineHeight = (mealFontSp * 1.5f).sp, color = pal.goldColor)
                                    }
                                    if (bab.duaTurkish.isNotBlank()) {
                                        Text(bab.duaTurkish, fontSize = mealFontSp.sp, lineHeight = (mealFontSp * 1.55f).sp, color = pal.secondaryText)
                                    }
                                }
                            }

                            if (bab.babNumber <= 100) {
                                val refrainAr = bab.duaArabic.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_AR }
                                val refrainTr = bab.duaTranslit.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_TR }
                                val refrainMeal = bab.duaTurkish.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_MEAL }
                                val isRefrainTracked = isThisBabPlaying && activeTrackedLineIdx >= bab.arabicLines.size
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isRefrainTracked) pal.cursorBg else pal.goldColor.copy(alpha = 0.09f),
                                    border = BorderStroke(if (isRefrainTracked) 1.3.dp else 1.dp, if (isRefrainTracked) pal.cursorAccent else pal.goldColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = buildCevsenRefrainAnnotated(refrainAr, refrainGreen, pal.allahRed, pal.goldColor),
                                            fontFamily = mushafFont,
                                            fontSize = (prefs.quranFontSizeSp - 1).coerceAtLeast(18).sp,
                                            lineHeight = ((prefs.quranFontSizeSp - 1).coerceAtLeast(18) * 1.88f).sp,
                                            textAlign = TextAlign.Right,
                                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        if (showTranslit) {
                                            Text(
                                                text = buildCevsenRefrainTranslitAnnotated(refrainTr, pal.goldColor, pal.allahRed),
                                                fontSize = (mealFontSp - 0.5f).coerceAtLeast(11.5f).sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Text(refrainMeal, fontSize = mealFontSp.sp, lineHeight = (mealFontSp * 1.5f).sp, color = pal.secondaryText)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Alt Ortalanmış Sayfa Geçiş Çubuğu: [ X. Bâb ▾ ]  [ ◀ S.x/y ▶ ]  [ − 1 Bâb + ]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(pal.pageBg)
                .padding(horizontal = 8.dp, vertical = if (isFullscreen) 4.dp else 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1) Bâba Git butonu
            Surface(
                onClick = { showJumpDialog = true },
                shape = CircleShape,
                color = cs.primary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.40f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (firstBabOnPage == 101) "Hatim" else "$firstBabOnPage. Bâb",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Bâba Git", tint = cs.primary, modifier = Modifier.size(14.dp))
                }
            }

            Spacer(Modifier.width(6.dp))

            // 2) Sayfa Geçiş Hapı
            Surface(
                shape = CircleShape,
                color = pal.cardBg,
                border = BorderStroke(1.dp, pal.goldColor.copy(alpha = 0.48f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        enabled = pagerState.currentPage > 0,
                        onClick = {
                            onHapticTick(false)
                            scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) }
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ChevronLeft,
                            contentDescription = "Önceki",
                            tint = if (pagerState.currentPage > 0) pal.goldColor else pal.secondaryText.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "${pagerState.currentPage + 1}/${pages.size}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = pal.primaryText,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable { showJumpDialog = true }.padding(horizontal = 5.dp, vertical = 3.dp)
                    )
                    IconButton(
                        enabled = pagerState.currentPage + 1 < pages.size,
                        onClick = {
                            onHapticTick(false)
                            scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pages.size - 1)) }
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = "Sonraki",
                            tint = if (pagerState.currentPage + 1 < pages.size) pal.goldColor else pal.secondaryText.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(6.dp))

            // 3) Sayfada Bâb Sayısı Artır/Azalt Hapı (Varsayılan: 1 Bâb, sonraki girişte hatırlanır)
            Surface(
                shape = CircleShape,
                color = pal.cardBg,
                border = BorderStroke(1.dp, pal.goldColor.copy(alpha = 0.48f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        enabled = babsPerPage > 1,
                        onClick = {
                            onHapticTick(false)
                            val keepBab = firstBabOnPage
                            val nextCnt = (babsPerPage - 1).coerceAtLeast(1)
                            onUpdatePrefs(prefs.copy(cevsenBabsPerPage = nextCnt))
                            jumpToBab(keepBab)
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Remove,
                            contentDescription = "Sayfadaki Bâb Sayısını Azalt",
                            tint = if (babsPerPage > 1) pal.goldColor else pal.secondaryText.copy(alpha = 0.35f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = "$babsPerPage Bâb",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = pal.primaryText,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 3.dp)
                    )
                    IconButton(
                        enabled = babsPerPage < 10,
                        onClick = {
                            onHapticTick(false)
                            val keepBab = firstBabOnPage
                            val nextCnt = (babsPerPage + 1).coerceAtMost(10)
                            onUpdatePrefs(prefs.copy(cevsenBabsPerPage = nextCnt))
                            jumpToBab(keepBab)
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Sayfadaki Bâb Sayısını Artır",
                            tint = if (babsPerPage < 10) pal.goldColor else pal.secondaryText.copy(alpha = 0.35f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        var inputBab by remember { mutableStateOf("") }
        fun commitJump() {
            val bNum = inputBab.toIntOrNull()?.coerceIn(1, 101)
            if (bNum != null) {
                onHapticTick(false)
                jumpToBab(bNum)
            }
            showJumpDialog = false
        }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Bâba Git (1 – 101)", fontFamily = FontFamily.Serif) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Gitmek istediğiniz bâb numarasını yazın (101 = Hatim Duası):", fontSize = 12.5.sp, color = cs.onSurfaceVariant)
                    OutlinedTextField(
                        value = inputBab,
                        onValueChange = { inputBab = it.filter { ch -> ch.isDigit() }.take(3) },
                        singleLine = true,
                        label = { Text("Bâb No") },
                        placeholder = { Text("1 – 101 (Şu an: $firstBabOnPage)") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(onGo = { commitJump() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = inputBab.toIntOrNull() != null,
                    onClick = { commitJump() }
                ) { Text("Git") }
            },
            dismissButton = { TextButton(onClick = { showJumpDialog = false }) { Text("İptal") } }
        )
    }

    // Dokunulan fıkranın/nakaratın meali — sesli okumayı başlatmaz ve çalan sesi asla kesmez!
    inspectedLine?.let { (bab, lineIdx) ->
        val maxIdx = if (bab.babNumber <= 100) bab.arabicLines.size else bab.arabicLines.lastIndex.coerceAtLeast(0)
        val safeIdx = lineIdx.coerceIn(0, maxIdx)
        val isRefrain = bab.babNumber <= 100 && safeIdx == bab.arabicLines.size
        val headerTitle = when {
            bab.babNumber == 101 -> "Hatim Duası • ${safeIdx + 1}. Bölüm"
            isRefrain -> "${bab.babNumber}. Bâb • Nakarat"
            else -> "${bab.babNumber}. Bâb • ${safeIdx + 1}. Fıkra"
        }
        val arText = if (isRefrain) {
            bab.duaArabic.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_AR }
        } else {
            bab.arabicLines.getOrNull(safeIdx).orEmpty()
        }
        val trText = if (isRefrain) {
            bab.duaTranslit.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_TR }
        } else {
            bab.translitLines.getOrNull(safeIdx).orEmpty()
        }
        val mealText = if (isRefrain) {
            bab.duaTurkish.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_MEAL }
        } else {
            bab.turkishLines.getOrNull(safeIdx).orEmpty()
        }
        val refrainGreen = if (pal.isNight) Color(0xFF9BE6C2) else cs.primary

        AlertDialog(
            onDismissRequest = { inspectedLine = null },
            containerColor = pal.cardBg,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = headerTitle,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = pal.primaryText,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            enabled = safeIdx > 0,
                            onClick = {
                                onHapticTick(false)
                                inspectedLine = bab to (safeIdx - 1)
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = "Önceki Fıkra",
                                tint = if (safeIdx > 0) pal.goldColor else pal.secondaryText.copy(alpha = 0.35f)
                            )
                        }
                        IconButton(
                            enabled = safeIdx < maxIdx,
                            onClick = {
                                onHapticTick(false)
                                inspectedLine = bab to (safeIdx + 1)
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Sonraki Fıkra",
                                tint = if (safeIdx < maxIdx) pal.goldColor else pal.secondaryText.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (arText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = pal.frameBg,
                            border = BorderStroke(1.dp, pal.goldColor.copy(alpha = 0.42f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isRefrain) {
                                    buildCevsenRefrainAnnotated(arText, refrainGreen, pal.allahRed, pal.goldColor)
                                } else {
                                    buildMushafSingleText(arText, pal.primaryText, pal.allahRed, pal.goldColor)
                                },
                                fontFamily = mushafFont,
                                fontSize = (prefs.quranFontSizeSp).coerceIn(20, 30).sp,
                                lineHeight = ((prefs.quranFontSizeSp).coerceIn(20, 30) * 1.85f).sp,
                                textAlign = TextAlign.Center,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                    if (trText.isNotBlank()) {
                        if (isRefrain) {
                            Text(
                                text = buildCevsenRefrainTranslitAnnotated(trText, pal.goldColor, pal.allahRed),
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                text = trText,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pal.goldColor
                            )
                        }
                    }
                    if (mealText.isNotBlank()) {
                        Text(
                            text = mealText,
                            fontSize = 14.5.sp,
                            lineHeight = 22.sp,
                            color = pal.primaryText
                        )
                    } else {
                        Text(
                            text = "Bu satır için Türkçe meal bulunamadı.",
                            fontSize = 13.sp,
                            color = pal.secondaryText
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedLine = null }) {
                    Text("Kapat", fontWeight = FontWeight.Bold, color = cs.primary)
                }
            }
        )
    }
}

private sealed class MushafFlowBlock {
    data class Header(val row: BuyukCevsenRow) : MushafFlowBlock()
    data class Bismillah(val row: BuyukCevsenRow) : MushafFlowBlock()
    data class Couplet(val row: BuyukCevsenRow) : MushafFlowBlock()
    data class ProseParagraph(val rows: List<BuyukCevsenRow>) : MushafFlowBlock()
}

/**
 * Bir sayfadaki ardışık Arapça dua satırlarını basılı Büyük Cevşen / Kur'an Mushaf düzenine dönüştürür:
 * - Besmele ayrı üst satırda ortalanır,
 * - Bölüm başlıkları tezhipli altın şeritte durur,
 * - Celcelûtiye gibi 2 mısralı beyitler (\n içerenler) beyit estetiğini korur,
 * - Geri kalan bütün ardışık satırlar (Tahmîdiye, Sekîne, Veysel Karânî, İsm-i A'zam, Münâcât, Evrâd vb.)
 *   TEK BİR AKIŞKAN, İKİ YANA YASLI (Justify) MUSHAF PARAGRAFI olarak birleştirilir ve aralarına altın ٭ durakları eklenir!
 */
private fun groupRowsIntoMushafBlocks(rows: List<BuyukCevsenRow>, isFirstPage: Boolean): List<MushafFlowBlock> {
    val out = ArrayList<MushafFlowBlock>()
    val proseBuf = ArrayList<BuyukCevsenRow>()

    fun flushProse() {
        if (proseBuf.isNotEmpty()) {
            out.add(MushafFlowBlock.ProseParagraph(proseBuf.toList()))
            proseBuf.clear()
        }
    }

    var hasBismillah = false
    for (row in rows) {
        val ar = row.arabic.trim()
        if (ar.isBlank()) continue
        when {
            row.isHeader -> {
                flushProse()
                out.add(MushafFlowBlock.Header(row))
            }
            isPureBismillahRow(ar) -> {
                flushProse()
                hasBismillah = true
                out.add(MushafFlowBlock.Bismillah(row))
            }
            ar.contains("\n") -> {
                flushProse()
                out.add(MushafFlowBlock.Couplet(row))
            }
            else -> proseBuf.add(row)
        }
    }
    flushProse()

    if (isFirstPage && !hasBismillah) {
        // 1. sayfa başında Besmele yoksa başlığın hemen altına (veya en üste) Besmele ekle
        val insertIdx = if (out.firstOrNull() is MushafFlowBlock.Header) 1 else 0
        out.add(insertIdx, MushafFlowBlock.Bismillah(BuyukCevsenRow(arabic = QuranRepository.BISMILLAH_DISPLAY, translit = "", meaning = "")))
    }
    return out
}

/**
 * Kur'an Mushaf Sayfası ile birebir aynı Büyük Cevşen Bölüm Okuyucusu
 * (Evrâd-ı Kudsiye, Delâilü'n-Nûr, Sekîne, Veysel Karânî, Tercümân-ı İsm-i A'zam, İsm-i A'zam, Münâcâtü'l-Kur'ân, Tahmîdiye, Hulâsatü'l-Hulâsa, Celcelûtiye).
 */
@Composable
private fun CevsenBookSectionMushafReader(
    section: BuyukCevsenBookSection,
    initialPageNumber: Int,
    mushafFont: FontFamily,
    prefs: AppPreferences,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onBack: () -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    val pal = remember(prefs.quranThemeMode) { cevsenPaletteFor(prefs.quranThemeMode) }
    val pages = section.pages
    val initialIdx = (initialPageNumber - 1).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = initialIdx, pageCount = { pages.size.coerceAtLeast(1) })

    var showMeal by remember { mutableStateOf(false) }
    var showTranslit by remember { mutableStateOf(false) }
    var fontMenuExpanded by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var inspectedBookRow by remember { mutableStateOf<BuyukCevsenRow?>(null) }

    val mealFontSp = ((prefs.quranFontSizeSp - 9).coerceIn(12, 24)).toFloat()
    val currentPageNum = pagerState.currentPage + 1

    Column(modifier = Modifier.fillMaxSize().background(pal.pageBg)) {
        // Kur'an Okuyucu ile BİREBİR aynı 2 satırlık üst bar (Tam ekranda GİZLENİR!)
        if (!isFullscreen) {
            Surface(color = pal.cardBg, border = BorderStroke(1.dp, pal.borderCol)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Geri", tint = pal.primaryText, modifier = Modifier.size(22.dp))
                            }
                            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                                Text(
                                    text = section.title,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = pal.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${section.subtitle} • Sayfa $currentPageNum / ${pages.size}",
                                    fontSize = 10.5.sp,
                                    color = pal.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        CevsenThemeStrip(
                            current = prefs.quranThemeMode,
                            accentColor = cs.primary,
                            onSelect = { mode ->
                                onHapticTick(false)
                                onUpdatePrefs(prefs.copy(quranThemeMode = mode))
                            }
                        )
                    }

                    // Satır 2: [ Hat ▾ ] + [ Okunuş ] + [ Meali Göster / Meali Kapat ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.weight(1.1f)) {
                            Surface(
                                onClick = { fontMenuExpanded = !fontMenuExpanded },
                                shape = RoundedCornerShape(10.dp),
                                color = pal.pageBg,
                                border = BorderStroke(1.dp, if (fontMenuExpanded) cs.primary else pal.borderCol),
                                modifier = Modifier.fillMaxWidth().height(40.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Hat: ${prefs.quranFontStyle.shortTr}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pal.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (fontMenuExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Hat Seç",
                                        tint = pal.secondaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = fontMenuExpanded,
                                onDismissRequest = { fontMenuExpanded = false },
                                modifier = Modifier.widthIn(min = 225.dp)
                            ) {
                                QuranFontStyle.entries.forEach { fs ->
                                    val sel = prefs.quranFontStyle == fs
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Hat: ${fs.titleTr}",
                                                fontSize = 12.5.sp,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sel) pal.goldColor else cs.onSurface
                                            )
                                        },
                                        trailingIcon = if (sel) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, tint = pal.goldColor, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            fontMenuExpanded = false
                                            onHapticTick(false)
                                            onUpdatePrefs(prefs.copy(quranFontStyle = fs))
                                        }
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                onHapticTick(false)
                                showTranslit = !showTranslit
                                if (showTranslit) showMeal = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (showTranslit) pal.goldColor else pal.pageBg,
                            border = BorderStroke(1.dp, if (showTranslit) pal.goldColor else pal.borderCol),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(
                                    text = if (showTranslit) "Okunuş ✓" else "Okunuş",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (showTranslit) Color.White else pal.primaryText,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                onHapticTick(false)
                                showMeal = !showMeal
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (showMeal) cs.primary else cs.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.2.dp, cs.primary.copy(alpha = if (showMeal) 1f else 0.50f)),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 9.dp)
                            ) {
                                Icon(
                                    imageVector = if (showMeal) Icons.Rounded.MenuBook else Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = if (showMeal) Color.White else cs.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (showMeal) "Meali Kapat" else "Meali Göster",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showMeal) Color.White else cs.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sayfalı Kur'an Mushaf Düzenli Okuma Alanı
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { pageIdx ->
            val page = pages.getOrNull(pageIdx)
            val rows = page?.rows.orEmpty()
            val pgNum = pageIdx + 1
            val isBookmarkedHere = prefs.buyukCevsenBookmarkSection == section.id && prefs.buyukCevsenBookmarkPage == pgNum
            val blocks = remember(rows, pageIdx) { groupRowsIntoMushafBlocks(rows, pageIdx == 0) }

            MushafFramedPageContainer(
                pal = pal,
                headerLeft = "${section.title} • S.$pgNum",
                headerRightPage = "Sayfa $pgNum/${pages.size}",
                isFullscreen = isFullscreen,
                showMeal = showMeal,
                hasAudio = false,
                isAudioPlaying = false,
                isBookmarked = isBookmarkedHere,
                fontSizeSp = prefs.quranFontSizeSp,
                accentColor = cs.primary,
                onTogglePlayback = {},
                onToggleMeal = {
                    onHapticTick(false)
                    showMeal = !showMeal
                },
                onFontChange = { nextSize ->
                    onHapticTick(false)
                    onUpdatePrefs(prefs.copy(quranFontSizeSp = nextSize))
                },
                onToggleBookmark = {
                    onHapticTick(true)
                    if (isBookmarkedHere) {
                        onUpdatePrefs(prefs.copy(buyukCevsenBookmarkSection = "", buyukCevsenBookmarkPage = 1))
                    } else {
                        onUpdatePrefs(prefs.copy(buyukCevsenBookmarkSection = section.id, buyukCevsenBookmarkPage = pgNum))
                    }
                },
                onToggleFullscreen = onToggleFullscreen
            ) {
                if (!showMeal) {
                    // =============================================================
                    // MUSHAF MODU: İKİ YANA YASLI KUR'AN DÜZENİ + ALTIN ٭ DURAKLAR!
                    // =============================================================
                    blocks.forEach { block ->
                        when (block) {
                            is MushafFlowBlock.Header -> {
                                CevsenOrnamentalHeader(
                                    title = block.row.translit.ifBlank { section.title },
                                    arabicBadge = QuranRepository.formatTurkishMushafArabic(block.row.arabic),
                                    goldColor = pal.goldColor,
                                    primaryText = pal.primaryText,
                                    mushafFont = mushafFont
                                )
                            }
                            is MushafFlowBlock.Bismillah -> {
                                CevsenBismillahLine(mushafFont = mushafFont, fontSizeSp = prefs.quranFontSizeSp, pal = pal)
                            }
                            is MushafFlowBlock.Couplet -> {
                                // Kasîde-i Celcelûtiye gibi manzum beyitler: 1. mısra ٭ 2. mısra zarif beyit görünümü
                                val parts = block.row.arabic.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                                Surface(
                                    onClick = {
                                        if (block.row.meaning.isNotBlank() || block.row.translit.isNotBlank()) {
                                            onHapticTick(false)
                                            inspectedBookRow = block.row
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = pal.goldColor.copy(alpha = 0.05f),
                                    border = BorderStroke(0.6.dp, pal.goldColor.copy(alpha = 0.22f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        parts.forEachIndexed { mIdx, misra ->
                                            Text(
                                                text = buildMushafSingleText(misra, pal.primaryText, pal.allahRed, pal.goldColor),
                                                fontFamily = mushafFont,
                                                fontSize = prefs.quranFontSizeSp.sp,
                                                lineHeight = (prefs.quranFontSizeSp * 1.85f).sp,
                                                textAlign = if (mIdx == 0) TextAlign.Right else TextAlign.Left,
                                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                            is MushafFlowBlock.ProseParagraph -> {
                                // Tüm ardışık cümleler Knuth–Plass dengeli, iki yana yaslı Kur'an paragrafı olarak çizilir!
                                val proseSegments = remember(block.rows) {
                                    block.rows.mapIndexed { idx, r ->
                                        val seg = r.arabic.trim()
                                        val alreadyHasStop = seg.endsWith("﴾") || seg.endsWith("٭")
                                        val trailing = if (!alreadyHasStop && (idx < block.rows.lastIndex || block.rows.size > 1)) "٭" else null
                                        CevsenJustifiedSegment(
                                            segmentId = idx,
                                            rawArabic = seg,
                                            trailingRosette = trailing
                                        )
                                    }
                                }
                                CevsenKnuthPlassMushafBlock(
                                    segments = proseSegments,
                                    mushafFont = mushafFont,
                                    fontStyle = prefs.quranFontStyle,
                                    fontSizeSp = prefs.quranFontSizeSp,
                                    pal = pal,
                                    justifyFinalLineWhenFull = false,
                                    onTapSegment = { hitIdx ->
                                        val row = block.rows.getOrNull(hitIdx)
                                        if (row != null && (row.meaning.isNotBlank() || row.translit.isNotBlank())) {
                                            onHapticTick(false)
                                            inspectedBookRow = row
                                        }
                                    }
                                )
                            }
                        }
                    }
                } else {
                    // =============================================================
                    // MEAL MODU: SATIR / FIKRA BAZINDA ARAPÇA + OKUNUŞ + MEAL
                    // =============================================================
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { row ->
                            if (row.isHeader) {
                                CevsenOrnamentalHeader(
                                    title = row.translit.ifBlank { section.title },
                                    arabicBadge = QuranRepository.formatTurkishMushafArabic(row.arabic),
                                    goldColor = pal.goldColor,
                                    primaryText = pal.primaryText,
                                    mushafFont = mushafFont
                                )
                            } else if (isPureBismillahRow(row.arabic)) {
                                CevsenBismillahLine(mushafFont = mushafFont, fontSizeSp = prefs.quranFontSizeSp, pal = pal)
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = pal.pageBg.copy(alpha = 0.55f),
                                    border = BorderStroke(0.8.dp, pal.borderCol),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (row.arabic.isNotBlank()) {
                                            Text(
                                                text = buildMushafSingleText(row.arabic, pal.primaryText, pal.allahRed, pal.goldColor),
                                                fontFamily = mushafFont,
                                                fontSize = prefs.quranFontSizeSp.sp,
                                                lineHeight = (prefs.quranFontSizeSp * 1.90f).sp,
                                                textAlign = TextAlign.Right,
                                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (showTranslit && row.translit.isNotBlank()) {
                                            Text(row.translit, fontSize = (mealFontSp - 0.5f).coerceAtLeast(11.5f).sp, lineHeight = (mealFontSp * 1.48f).sp, color = pal.goldColor, fontWeight = FontWeight.Medium)
                                        }
                                        if (row.meaning.isNotBlank()) {
                                            Text(row.meaning, fontSize = mealFontSp.sp, lineHeight = (mealFontSp * 1.54f).sp, color = pal.secondaryText)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Alt Ortalanmış Sayfa Geçiş Çubuğu (Kur'an okuyucu ile birebir aynı!)
        Row(
            modifier = Modifier.fillMaxWidth().background(pal.pageBg).padding(horizontal = 10.dp, vertical = if (isFullscreen) 4.dp else 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = pal.cardBg,
                border = BorderStroke(1.dp, pal.goldColor.copy(alpha = 0.48f))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                    IconButton(
                        enabled = pagerState.currentPage > 0,
                        onClick = {
                            onHapticTick(false)
                            scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) }
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Önceki", tint = if (pagerState.currentPage > 0) pal.goldColor else pal.secondaryText.copy(alpha = 0.35f), modifier = Modifier.size(19.dp))
                    }
                    Text(
                        text = "S.$currentPageNum / ${pages.size}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = pal.primaryText,
                        modifier = Modifier.clickable { showJumpDialog = true }.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                    IconButton(
                        enabled = pagerState.currentPage + 1 < pages.size,
                        onClick = {
                            onHapticTick(false)
                            scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pages.size - 1)) }
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Sonraki", tint = if (pagerState.currentPage + 1 < pages.size) pal.goldColor else pal.secondaryText.copy(alpha = 0.35f), modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        var inputPage by remember { mutableStateOf(currentPageNum.toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Sayfaya Git (1 – ${pages.size})", fontFamily = FontFamily.Serif) },
            text = {
                OutlinedTextField(
                    value = inputPage,
                    onValueChange = { inputPage = it.filter { ch -> ch.isDigit() }.take(3) },
                    singleLine = true,
                    label = { Text("Sayfa No") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = inputPage.toIntOrNull()?.coerceIn(1, pages.size.coerceAtLeast(1))
                    if (target != null) scope.launch { pagerState.scrollToPage(target - 1) }
                    showJumpDialog = false
                }) { Text("Git") }
            },
            dismissButton = { TextButton(onClick = { showJumpDialog = false }) { Text("İptal") } }
        )
    }

    inspectedBookRow?.let { row ->
        AlertDialog(
            onDismissRequest = { inspectedBookRow = null },
            containerColor = pal.cardBg,
            title = {
                Text(
                    text = "${section.title} • Anlam",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = pal.primaryText
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (row.arabic.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = pal.frameBg,
                            border = BorderStroke(1.dp, pal.goldColor.copy(alpha = 0.42f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = buildMushafSingleText(row.arabic, pal.primaryText, pal.allahRed, pal.goldColor),
                                fontFamily = mushafFont,
                                fontSize = prefs.quranFontSizeSp.coerceIn(20, 30).sp,
                                lineHeight = (prefs.quranFontSizeSp.coerceIn(20, 30) * 1.85f).sp,
                                textAlign = TextAlign.Center,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                    if (row.translit.isNotBlank()) {
                        Text(row.translit, fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = pal.goldColor)
                    }
                    if (row.meaning.isNotBlank()) {
                        Text(row.meaning, fontSize = 14.5.sp, lineHeight = 22.sp, color = pal.primaryText)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedBookRow = null }) {
                    Text("Kapat", fontWeight = FontWeight.Bold, color = cs.primary)
                }
            }
        )
    }
}
