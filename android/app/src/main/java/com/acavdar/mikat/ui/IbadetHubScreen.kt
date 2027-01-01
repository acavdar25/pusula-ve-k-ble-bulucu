package com.acavdar.mikat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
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

enum class IbadetSection(val label: String) {
    CEVSEN("Cevşen"),
    TESBIHAT("Tesbihat"),
    ZIKIR("Zikir & Kaza"),
    ESMA("99 İsim"),
    DUA_ILMIHAL("Dua & İlmihal"),
    IMSAKIYE("İmsakiye")
}

private fun normalizeIbadetSearch(input: String): String {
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

private fun buildLafzatullahAnnotated(
    rawText: String,
    normalColor: Color,
    lafzatullahColor: Color
): AnnotatedString {
    val formatted = QuranRepository.formatTurkishMushafArabic(rawText)
    return buildAnnotatedString {
        val tokens = formatted.split(" ")
        tokens.forEachIndexed { idx, tok ->
            if (idx > 0) append(" ")
            if (QuranRepository.isLafzatullahWord(tok)) {
                withStyle(SpanStyle(color = lafzatullahColor)) { append(tok) }
            } else {
                withStyle(SpanStyle(color = normalColor)) { append(tok) }
            }
        }
    }
}

private fun startsWithBismillahText(arabic: String): Boolean {
    val tokens = arabic.trim().split(Regex("\\s+"))
    if (tokens.size < 4) return false
    val w0 = QuranRepository.normalizeArabicForMatch(tokens[0])
    val w1 = QuranRepository.normalizeArabicForMatch(tokens[1])
    val w2 = QuranRepository.normalizeArabicForMatch(tokens[2])
    val w3 = QuranRepository.normalizeArabicForMatch(tokens[3])
    return w0.contains("بسم") && w1 == "الله" && w2.contains("رحمن") && w3.contains("رحيم")
}

private data class BuyukCevsenSurahLink(
    val title: String,
    val subtitle: String,
    val surahNumber: Int,
    val ayahNumber: Int = 1
)

private val BUYUK_CEVSEN_SURAHS = listOf(
    BuyukCevsenSurahLink("Yâsîn Sûresi", "36. Sûre", 36, 1),
    BuyukCevsenSurahLink("Fetih Sûresi", "48. Sûre", 48, 1),
    BuyukCevsenSurahLink("Rahmân Sûresi", "55. Sûre", 55, 1),
    BuyukCevsenSurahLink("Haşir (Son 5 Âyet)", "59:20–24", 59, 20),
    BuyukCevsenSurahLink("Mülk (Tebâreke)", "67. Sûre", 67, 1),
    BuyukCevsenSurahLink("Nebe' (Amme)", "78. Sûre", 78, 1),
    BuyukCevsenSurahLink("Âmenerrasûlü", "Bakara 285–286", 2, 285)
)

/**
 * İkra Namaz — İbadet Merkezi:
 * - Cevşen-i Kebîr (Küçük Cevşen 100 Bâb + Hatim Duası) ve Risale-i Nur Büyük Cevşen (Hizbü'l-Envâri'l-Hakâiki'n-Nûriye)
 * - Risale-i Nur Namaz Tesbihatı (5 Vakit Tam Arapça Mushaf + İsteğe Bağlı Meal/Okunuş + Kısa Tesbihat)
 * - Zikirmatik & Kaza Takibi, 99 Esmâü'l-Hüsnâ, Dualar & Pratik İlmihal, Aylık İmsakiye
 */
@Composable
fun IbadetHubScreen(
    prefs: AppPreferences,
    currentPrayer: PrayerKey,
    initialSection: IbadetSection = IbadetSection.CEVSEN,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit,
    onOpenQuranSurah: (Int, Int) -> Unit = { _, _ -> }
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current

    val fontAbay = remember { FontFamily(Font(R.font.mushaf_diyanet_abay)) }
    val fontHamdullah = remember { FontFamily(Font(R.font.mushaf_hamdullah)) }
    val fontScheherazade = remember { FontFamily(Font(R.font.mushaf_scheherazade)) }
    val mushafFont = when (prefs.quranFontStyle) {
        QuranFontStyle.DIYANET_ABAY -> fontAbay
        QuranFontStyle.HAMDULLAH -> fontHamdullah
        QuranFontStyle.SCHEHERAZADE -> fontScheherazade
    }

    var section by remember(initialSection) { mutableStateOf(initialSection) }
    var readerFullScreen by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { StreamAudioPlayer.stop() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Tam ekran okuma modunda üst İbadet şeridi gizlenerek maksimum okuma alanı sağlanır
        if (!readerFullScreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                IbadetSection.entries.forEach { item ->
                    val sel = section == item
                    Surface(
                        onClick = {
                            if (section != item) {
                                StreamAudioPlayer.stop()
                                readerFullScreen = false
                                section = item
                            }
                        },
                        shape = CircleShape,
                        color = if (sel) cs.primary else cs.surface,
                        border = BorderStroke(1.dp, if (sel) cs.primary else extras.border),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)) {
                            Text(
                                text = item.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sel) Color.White else cs.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (section) {
                IbadetSection.CEVSEN -> CevsenSection(
                    prefs = prefs,
                    mushafFont = mushafFont,
                    isFullScreen = readerFullScreen,
                    onSetFullScreen = { readerFullScreen = it },
                    onUpdatePrefs = onUpdatePrefs,
                    onHapticTick = onHapticTick,
                    onOpenQuranSurah = { s, a ->
                        readerFullScreen = false
                        StreamAudioPlayer.stop()
                        onOpenQuranSurah(s, a)
                    }
                )
                IbadetSection.TESBIHAT -> TesbihatSection(
                    prefs = prefs,
                    defaultPrayer = currentPrayer,
                    mushafFont = mushafFont,
                    onUpdatePrefs = onUpdatePrefs,
                    onHapticTick = onHapticTick
                )
                IbadetSection.ZIKIR -> ZikirKazaTab(
                    prefs = prefs,
                    onUpdatePrefs = onUpdatePrefs,
                    onHapticTick = onHapticTick
                )
                IbadetSection.ESMA -> EsmaSection(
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
                IbadetSection.DUA_ILMIHAL -> DuaAndIlmihalSection(mushafFont = mushafFont)
                IbadetSection.IMSAKIYE -> ImsakiyeAndFastSection(
                    prefs = prefs,
                    onUpdatePrefs = onUpdatePrefs
                )
            }
        }
    }
}

private enum class CevsenTopTab { KUCUK_CEVSEN, BUYUK_CEVSEN }

@Composable
private fun CevsenSection(
    prefs: AppPreferences,
    mushafFont: FontFamily,
    isFullScreen: Boolean,
    onSetFullScreen: (Boolean) -> Unit,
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
    var buyukSections by remember { mutableStateOf<List<BuyukCevsenBookSection>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    var activeTab by remember { mutableStateOf(CevsenTopTab.KUCUK_CEVSEN) }
    var gridMode by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }

    // Açık okuyucu durumları
    var openCevsenStartBab by remember { mutableStateOf<Int?>(null) }
    var openBuyukSection by remember { mutableStateOf<Pair<BuyukCevsenBookSection, Int>?>(null) }

    LaunchedEffect(reloadKey) {
        loading = true
        loadError = null
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val babs = QuranRepository.loadCevsen(context)
                val buyuk = runCatching { QuranRepository.loadBuyukCevsen(context) }.getOrDefault(emptyList())
                babs to buyuk
            }
        }
        res.onSuccess { (babs, buyuk) ->
            allBabs = babs
            buyukSections = buyuk
            if (babs.isEmpty()) loadError = "Cevşen verisi boş yüklendi."
        }.onFailure { err ->
            loadError = "Cevşen yüklenemedi: ${err.localizedMessage ?: "Hata"}"
        }
        loading = false
    }

    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = cs.primary)
                Text("Cevşen-i Kebîr ve Büyük Cevşen hazırlanıyor…", fontSize = 13.sp, color = cs.onSurfaceVariant)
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

    // 1) Açık Cevşen-i Kebîr (100 Bâb + Hatim Duası) Sayfalı Mushaf Okuyucu
    openCevsenStartBab?.let { startBab ->
        CevsenPagerReaderView(
            allBabs = allBabs,
            initialBabNumber = startBab,
            mushafFont = mushafFont,
            prefs = prefs,
            playback = playback,
            isFullScreen = isFullScreen,
            onSetFullScreen = onSetFullScreen,
            onBack = {
                StreamAudioPlayer.stop()
                onSetFullScreen(false)
                openCevsenStartBab = null
            },
            onUpdatePrefs = onUpdatePrefs,
            onHapticTick = onHapticTick
        )
        return
    }

    // 2) Açık Risale-i Nur Büyük Cevşen Bölüm Sayfalı Mushaf Okuyucu
    openBuyukSection?.let { (bookSection, initialPage) ->
        BuyukCevsenSectionReaderView(
            section = bookSection,
            initialPageNumber = initialPage,
            mushafFont = mushafFont,
            prefs = prefs,
            isFullScreen = isFullScreen,
            onSetFullScreen = onSetFullScreen,
            onBack = {
                onSetFullScreen(false)
                openBuyukSection = null
            },
            onUpdatePrefs = onUpdatePrefs,
            onHapticTick = onHapticTick
        )
        return
    }

    // Ana Cevşen / Risale-i Nur Büyük Cevşen Dizin Ekranı
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Üst İki Ana Sekme: Cevşen-i Kebîr (Küçük Cevşen) | Büyük Cevşen (Risale-i Nur)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { activeTab = CevsenTopTab.KUCUK_CEVSEN },
                shape = CircleShape,
                color = if (activeTab == CevsenTopTab.KUCUK_CEVSEN) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (activeTab == CevsenTopTab.KUCUK_CEVSEN) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Text(
                        text = "Cevşen-i Kebîr (100 Bâb)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeTab == CevsenTopTab.KUCUK_CEVSEN) Color.White else cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                onClick = { activeTab = CevsenTopTab.BUYUK_CEVSEN },
                shape = CircleShape,
                color = if (activeTab == CevsenTopTab.BUYUK_CEVSEN) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (activeTab == CevsenTopTab.BUYUK_CEVSEN) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Text(
                        text = "Büyük Cevşen (Risale-i Nur)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeTab == CevsenTopTab.BUYUK_CEVSEN) Color.White else cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (activeTab == CevsenTopTab.KUCUK_CEVSEN) {
            // 1) Kaldırılabilir Ayraç Kartı
            val hasCevsenBm = prefs.cevsenBookmarkBab in 1..101
            if (hasCevsenBm) {
                val bmLabel = if (prefs.cevsenBookmarkBab == 101) "Cevşen Hatim Duası" else "${prefs.cevsenBookmarkBab}. Bâb"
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
                            Text("KALDIĞIM YER (AYRAÇ)", fontSize = 9.5.sp, letterSpacing = 0.7.sp, color = Color.White.copy(alpha = 0.8f))
                            Text(
                                text = "Cevşen-i Kebîr • $bmLabel",
                                fontFamily = FontFamily.Serif,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                            Text(
                                text = "Devam Et",
                                color = Color(0xFF1A221F),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            } else {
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
                            text = "Henüz ayraç eklenmedi. Okuma ekranındaki ayraç simgesine dokunarak kaldığınız bâbı işaretleyebilirsiniz.",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2) Sayfada Kaç Bâb Gösterilsin? (Hızlı Okuma Düzeni)
            val babsPerPage = prefs.cevsenBabsPerPage.let { if (it in listOf(1, 2, 3, 5)) it else 2 }
            val totalPagesPreview = (allBabs.size + babsPerPage - 1) / babsPerPage
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = extras.subtleSurface,
                border = BorderStroke(1.dp, extras.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sayfada Bâb Sayısı", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, color = cs.onSurface)
                        Text("$totalPagesPreview sayfa • Hızlı okuma düzeni", fontSize = 10.sp, color = cs.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1, 2, 3, 5).forEach { cnt ->
                            val sel = babsPerPage == cnt
                            Surface(
                                onClick = { onUpdatePrefs(prefs.copy(cevsenBabsPerPage = cnt)) },
                                shape = CircleShape,
                                color = if (sel) cs.primary else cs.surface,
                                border = BorderStroke(1.dp, if (sel) cs.primary else extras.border)
                            ) {
                                Text(
                                    text = "$cnt",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.White else cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3) Arama Kutusu
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Bâb ara (ör. 1, 36, 100, Rahmân, Hatim)…", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Temizle", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            val filteredBabs = remember(allBabs, searchQuery) {
                val raw = searchQuery.trim()
                if (raw.isEmpty()) allBabs
                else {
                    val normQ = normalizeIbadetSearch(raw)
                    val numQ = raw.toIntOrNull()
                    allBabs.filter { b ->
                        (numQ != null && b.babNumber == numQ) ||
                            b.babNumber.toString().startsWith(raw) ||
                            (b.babNumber == 101 && normalizeIbadetSearch("hatim duasi").contains(normQ)) ||
                            b.translitLines.any { normalizeIbadetSearch(it).contains(normQ) } ||
                            b.turkishLines.any { normalizeIbadetSearch(it).contains(normQ) } ||
                            b.arabicLines.any { it.contains(raw) }
                    }
                }
            }

            // 4) Döşeli / Sıralı Seçici
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${filteredBabs.size} bâb • Okumak istediğiniz bâba dokunun",
                    fontSize = 11.5.sp,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        onClick = { gridMode = true },
                        shape = RoundedCornerShape(10.dp),
                        color = if (gridMode) cs.primary else cs.surface,
                        border = BorderStroke(1.dp, if (gridMode) cs.primary else extras.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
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
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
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
                                val firstTr = bab.translitLines.firstOrNull() ?: "Cevşen-i Kebîr"
                                Surface(
                                    onClick = {
                                        keyboard?.hide()
                                        openCevsenStartBab = bab.babNumber
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isBm) cs.primary.copy(alpha = 0.08f) else cs.surface,
                                    border = BorderStroke(1.dp, if (isBm) extras.brass else extras.border),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 92.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isBm) extras.brass else cs.primary.copy(alpha = 0.12f),
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = if (bab.babNumber == 101) "★" else "${bab.babNumber}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.5.sp,
                                                        color = if (isBm) Color.White else cs.primary
                                                    )
                                                }
                                            }
                                            if (isBm) {
                                                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.brass, modifier = Modifier.size(16.dp))
                                            }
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
                                        Text(
                                            text = firstTr,
                                            fontSize = 10.5.sp,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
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
                        val firstTr = bab.translitLines.firstOrNull() ?: "Cevşen-i Kebîr"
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isBm) extras.brass else cs.primary.copy(alpha = 0.12f),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = if (bab.babNumber == 101) "★" else "${bab.babNumber}",
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = if (isBm) Color.White else cs.primary
                                            )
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
        } else {
            // =====================================================================
            // SEKME 2: RİSALE-İ NUR BÜYÜK CEVŞEN (Hizbü'l-Envâri'l-Hakâiki'n-Nûriye)
            // =====================================================================
            val bmSectionObj = remember(buyukSections, prefs.buyukCevsenBookmarkSection) {
                buyukSections.firstOrNull { it.id == prefs.buyukCevsenBookmarkSection }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 18.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Büyük Cevşen Ayraç Kartı
                item {
                    if (bmSectionObj != null) {
                        val bmPage = prefs.buyukCevsenBookmarkPage.coerceIn(1, bmSectionObj.pages.size.coerceAtLeast(1))
                        Surface(
                            onClick = {
                                onHapticTick(false)
                                openBuyukSection = bmSectionObj to bmPage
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
                                    Text("BÜYÜK CEVŞEN AYRACI", fontSize = 9.5.sp, letterSpacing = 0.7.sp, color = Color.White.copy(alpha = 0.8f))
                                    Text(
                                        text = "${bmSectionObj.title} • Sayfa $bmPage",
                                        fontFamily = FontFamily.Serif,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
                                    Text(
                                        text = "Devam Et",
                                        color = Color(0xFF1A221F),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(15.dp),
                            color = extras.brassSoft.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, extras.brass.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Hizbü'l-Envâri'l-Hakâiki'n-Nûriye",
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = cs.primary
                                )
                                Text(
                                    text = "Risale-i Nur Büyük Cevşen külliyatı: Faziletli Kur'an Sûreleri, Cevşenü'l-Kebîr (100 Bâb) ve Evrâd-ı Kudsiye'den Celcelûtiye'ye 10 tam evrâd bölümü.",
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Bölüm 1: Faziletli Kur'an Sûreleri (Doğrudan Kur'an Mushaf sayfasına gider)
                item {
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = cs.surface,
                        border = BorderStroke(1.dp, extras.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(9.dp), color = cs.primary.copy(alpha = 0.12f), modifier = Modifier.size(30.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("1", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = cs.primary)
                                    }
                                }
                                Column {
                                    Text("Faziletli Kur'an Sûreleri", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = cs.onSurface)
                                    Text("Büyük Cevşen başındaki sûreler — Kur'an Mushafında açılır", fontSize = 11.sp, color = cs.onSurfaceVariant)
                                }
                            }
                            // 2 sütunlu temiz sure butonları
                            val surahRows = BUYUK_CEVSEN_SURAHS.chunked(2)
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

                // Bölüm 2: Cevşenü'l-Kebîr (100 Bâb + Hatim Duası)
                item {
                    Surface(
                        onClick = {
                            onHapticTick(false)
                            openCevsenStartBab = prefs.cevsenBookmarkBab.takeIf { it in 1..101 } ?: 1
                        },
                        shape = RoundedCornerShape(15.dp),
                        color = cs.primary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(shape = RoundedCornerShape(10.dp), color = cs.primary, modifier = Modifier.size(34.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("2", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Cevşenü'l-Kebîr (100 Bâb + Hatim Duası)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = cs.primary)
                                Text("İshak Danış sesli takip • Sayfada ${prefs.cevsenBabsPerPage} bâb ayarı", fontSize = 11.sp, color = cs.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.primary)
                        }
                    }
                }

                // Bölüm 3–12: Risale-i Nur Büyük Cevşen Evrâd & Duaları (10 tam çevrimdışı bölüm)
                itemsIndexed(buyukSections, key = { _, sec -> sec.id }) { idx, sec ->
                    val isBm = prefs.buyukCevsenBookmarkSection == sec.id
                    Surface(
                        onClick = {
                            onHapticTick(false)
                            val targetPage = if (isBm) prefs.buyukCevsenBookmarkPage.coerceIn(1, sec.pages.size.coerceAtLeast(1)) else 1
                            openBuyukSection = sec to targetPage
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
                                    Text(
                                        text = "${idx + 3}",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = if (isBm) Color.White else cs.primary
                                    )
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
                                    if (isBm) {
                                        Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.brass, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Text(
                                    text = "${sec.subtitle} • ${sec.pages.size} sayfa",
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CevsenOpeningBismillah(
    mushafFont: FontFamily,
    fontSizeSp: Int,
    primaryText: Color,
    lafzatullahRed: Color,
    accentGold: Color
) {
    val bismSize = (fontSizeSp + 1).coerceIn(20, 34)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentGold.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accentGold.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = buildLafzatullahAnnotated(
                rawText = QuranRepository.BISMILLAH_DISPLAY,
                normalColor = primaryText,
                lafzatullahColor = lafzatullahRed
            ),
            fontFamily = mushafFont,
            fontSize = bismSize.sp,
            lineHeight = (bismSize * 1.85f).sp,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

/**
 * Kur'an Mushaf Okuyucusu kalitesinde Cevşen-i Kebîr (100 Bâb + Hatim Duası) Sayfalı Okuyucu:
 * - Sayfada 1 / 2 / 3 / 5 bâb ayarı (HorizontalPager ile pürüzsüz sayfa geçişi)
 * - Başta Besmele, Türkiye Mushaf Hattı, Kırmızı Lafzatullah
 * - Sahih Cevşen nakaratı: "Sübhâneke yâ lâ ilâhe illâ ente'l-emâne'l-emâne hallisnâ mine'n-nâr"
 * - Tam ekran modu, A-/A+ (Arapça + Meal birlikte ölçeklenir), Beyaz/Mushaf/Gece teması, kaldırılabilir ayraç
 * - İshak Danış sesli dinleme + otomatik sayfa çevirme + okunan satırı canlı takip eden yeşil takip ayracı
 */
@Composable
private fun CevsenPagerReaderView(
    allBabs: List<CevsenBab>,
    initialBabNumber: Int,
    mushafFont: FontFamily,
    prefs: AppPreferences,
    playback: com.acavdar.mikat.notifications.StreamPlaybackState,
    isFullScreen: Boolean,
    onSetFullScreen: (Boolean) -> Unit,
    onBack: () -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val scope = rememberCoroutineScope()

    val babsPerPage = prefs.cevsenBabsPerPage.let { if (it in listOf(1, 2, 3, 5)) it else 2 }
    val pages = remember(allBabs, babsPerPage) { allBabs.chunked(babsPerPage) }
    val initialPageIndex = remember(pages, initialBabNumber) {
        pages.indexOfFirst { pg -> pg.any { it.babNumber == initialBabNumber } }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPageIndex, pageCount = { pages.size })

    var showMeal by remember { mutableStateOf(false) }
    var showTranslit by remember { mutableStateOf(false) }
    var babsPerPageMenuOpen by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }

    // Sayfada kaç bâb değişince mevcut ilk bâbı koru
    val currentPageBabs = pages.getOrNull(pagerState.currentPage).orEmpty()
    val firstBabOnPage = currentPageBabs.firstOrNull()?.babNumber ?: 1
    val lastBabOnPage = currentPageBabs.lastOrNull()?.babNumber ?: firstBabOnPage

    val activeAudioBabNum = remember(playback.activeKey) {
        playback.activeKey?.removePrefix("cevsen_")?.toIntOrNull()
    }

    // Canlı sesli takip ayracı: çalan bâbın hangi satırında olunduğunu 90ms aralıkla hesaplar
    var activeTrackedLineIdx by remember { mutableIntStateOf(-1) }
    LaunchedEffect(playback.activeKey, playback.isPlaying, playback.durationMs) {
        val babNum = activeAudioBabNum
        if (babNum == null || (!playback.isPlaying && !playback.isLoading)) {
            activeTrackedLineIdx = -1
            return@LaunchedEffect
        }
        val babObj = allBabs.firstOrNull { it.babNumber == babNum }
        val totalSlots = if (babObj != null) {
            if (babObj.babNumber <= 100) (babObj.arabicLines.size + 1).coerceAtLeast(1)
            else babObj.arabicLines.size.coerceAtLeast(1)
        } else 1

        while (true) {
            val pos = StreamAudioPlayer.currentPositionMs()
            val dur = playback.durationMs.toLong()
            if (pos >= 0L && dur > 1500L) {
                // İlk %3 hafif nefes/giriş payı, son %16 nakarat payı (1..100. bâblarda)
                val ratio = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 0.999f)
                val idx = if (babNum <= 100 && totalSlots > 1) {
                    val lineCount = totalSlots - 1
                    if (ratio >= 0.84f) lineCount // Nakarat (Sübhâneke yâ lâ ilâhe...)
                    else ((ratio / 0.84f) * lineCount).toInt().coerceIn(0, lineCount - 1)
                } else {
                    (ratio * totalSlots).toInt().coerceIn(0, totalSlots - 1)
                }
                activeTrackedLineIdx = idx
            } else if (playback.isPlaying) {
                activeTrackedLineIdx = 0
            }
            delay(90L)
        }
    }

    fun playFromBab(bab: CevsenBab) {
        val targetPage = pages.indexOfFirst { pg -> pg.any { it.babNumber == bab.babNumber } }
        if (targetPage >= 0 && targetPage != pagerState.currentPage) {
            scope.launch { pagerState.animateScrollToPage(targetPage) }
        }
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

    // Tema renkleri (Kur'an okuyucu ile birebir aynı palet)
    val isNight = prefs.quranThemeMode == QuranThemeMode.NIGHT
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
    val lafzatullahRed = if (isNight) Color(0xFFEF6C6C) else Color(0xFFC62828)
    val trackHighlightBg = if (isNight) Color(0xFF26A66B).copy(alpha = 0.24f) else Color(0xFF1B7A4E).copy(alpha = 0.14f)
    val trackHighlightBorder = if (isNight) Color(0xFF4CD996) else Color(0xFF1B7A4E)

    val mealFontSp = ((prefs.quranFontSizeSp - 9).coerceIn(12, 24)).toFloat()
    val pageRangeTitle = when {
        firstBabOnPage == 101 -> "Cevşen Hatim Duası"
        firstBabOnPage == lastBabOnPage -> "Cevşen-i Kebîr • $firstBabOnPage. Bâb"
        lastBabOnPage == 101 -> "Cevşen-i Kebîr • $firstBabOnPage. Bâb – Hatim"
        else -> "Cevşen-i Kebîr • $firstBabOnPage–$lastBabOnPage. Bâb"
    }
    val isCurrentPageBookmarked = currentPageBabs.any { it.babNumber == prefs.cevsenBookmarkBab }
    val isAudioPlaying = playback.activeKey != null

    Column(modifier = Modifier.fillMaxSize().background(pageBg)) {
        // Üst Okuma Barı (Kur'an Mushaf Okuyucu düzeniyle uyumlu: tam genişlik başlık + solda Oynat/Meal, sağda A-/A+/Ayraç/Tam Ekran)
        Surface(color = cardBg, border = BorderStroke(1.dp, borderCol)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = if (isFullScreen) 4.dp else 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Satır 1: Geri + Bâb/Sayfa Başlığı (Tam ekranda bile tam okunur, küçülmez!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Geri", tint = primaryText, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = pageRangeTitle,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Sayfa ${pagerState.currentPage + 1}/${pages.size}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = extras.brass,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showJumpDialog = true }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }

                // Satır 2: Sol [Oynat + Meal] | Sağ [A- A+ + Ayraç + Tam Ekran]
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        // Oynat / Durdur
                        Surface(
                            onClick = {
                                if (isAudioPlaying) {
                                    StreamAudioPlayer.stop()
                                } else {
                                    val firstBab = currentPageBabs.firstOrNull() ?: allBabs.first()
                                    playFromBab(firstBab)
                                }
                            },
                            shape = CircleShape,
                            color = if (isAudioPlaying) extras.warn else cs.primary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (isAudioPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isAudioPlaying) "Durdur" else "Dinle",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isAudioPlaying) "Durdur" else "Dinle",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        // Meal Aç / Kapat
                        Surface(
                            onClick = { showMeal = !showMeal },
                            shape = CircleShape,
                            color = if (showMeal) cs.primary else pageBg,
                            border = BorderStroke(1.dp, if (showMeal) cs.primary else borderCol)
                        ) {
                            Text(
                                text = if (showMeal) "Meal ✓" else "Meal",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (showMeal) Color.White else primaryText,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        // A- / A+ (Arapça + Meal fontunu birlikte büyütüp küçültür)
                        Surface(
                            onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp - 2).coerceAtLeast(18))) },
                            shape = RoundedCornerShape(8.dp),
                            color = pageBg,
                            border = BorderStroke(1.dp, borderCol),
                            modifier = Modifier.defaultMinSize(minWidth = 32.dp, minHeight = 30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                Text("A-", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = primaryText)
                            }
                        }
                        Surface(
                            onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp + 2).coerceAtMost(38))) },
                            shape = RoundedCornerShape(8.dp),
                            color = pageBg,
                            border = BorderStroke(1.dp, borderCol),
                            modifier = Modifier.defaultMinSize(minWidth = 32.dp, minHeight = 30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                Text("A+", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = primaryText)
                            }
                        }

                        // Kaldırılabilir Ayraç
                        IconButton(
                            onClick = {
                                onHapticTick(true)
                                val nextBm = if (isCurrentPageBookmarked) 0 else firstBabOnPage
                                onUpdatePrefs(prefs.copy(cevsenBookmarkBab = nextBm))
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isCurrentPageBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = if (isCurrentPageBookmarked) "Ayracı Kaldır" else "Ayraç Ekle",
                                tint = if (isCurrentPageBookmarked) extras.brass else primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Tam Ekran Büyüt / Küçült
                        IconButton(
                            onClick = { onSetFullScreen(!isFullScreen) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isFullScreen) "Küçült" else "Tam Ekran",
                                tint = primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Satır 3 (Normal modda): Okunuş + Sayfada Bâb Seçici + Tema Noktaları (Beyaz / Mushaf / Gece)
                if (!isFullScreen) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Surface(
                                onClick = { showTranslit = !showTranslit },
                                shape = CircleShape,
                                color = if (showTranslit) extras.brass else pageBg,
                                border = BorderStroke(1.dp, if (showTranslit) extras.brass else borderCol)
                            ) {
                                Text(
                                    text = if (showTranslit) "Okunuş ✓" else "Okunuş",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (showTranslit) Color.White else primaryText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Box {
                                Surface(
                                    onClick = { babsPerPageMenuOpen = true },
                                    shape = CircleShape,
                                    color = pageBg,
                                    border = BorderStroke(1.dp, borderCol)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text("Sayfada: $babsPerPage Bâb", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = primaryText, modifier = Modifier.size(14.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = babsPerPageMenuOpen,
                                    onDismissRequest = { babsPerPageMenuOpen = false }
                                ) {
                                    listOf(1, 2, 3, 5).forEach { cnt ->
                                        val sel = babsPerPage == cnt
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Sayfada $cnt Bâb (${(allBabs.size + cnt - 1) / cnt} sayfa)",
                                                    fontSize = 12.sp,
                                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (sel) cs.primary else cs.onSurface
                                                )
                                            },
                                            onClick = {
                                                val keepBab = firstBabOnPage
                                                onUpdatePrefs(prefs.copy(cevsenBabsPerPage = cnt))
                                                babsPerPageMenuOpen = false
                                                val nextPages = allBabs.chunked(cnt)
                                                val targetIdx = nextPages.indexOfFirst { pg -> pg.any { it.babNumber == keepBab } }.coerceAtLeast(0)
                                                scope.launch { pagerState.scrollToPage(targetIdx) }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Beyaz / Mushaf / Gece tema simgeleri
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(
                                Triple(QuranThemeMode.PAPER, Color(0xFFFFFFFF), Icons.Rounded.LightMode),
                                Triple(QuranThemeMode.SEPIA, Color(0xFFF3E6C8), Icons.Rounded.MenuBook),
                                Triple(QuranThemeMode.NIGHT, Color(0xFF182422), Icons.Rounded.DarkMode)
                            ).forEach { (mode, swatch, icon) ->
                                val sel = prefs.quranThemeMode == mode
                                Surface(
                                    onClick = { onUpdatePrefs(prefs.copy(quranThemeMode = mode)) },
                                    shape = CircleShape,
                                    color = swatch,
                                    border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) cs.primary else borderCol),
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = mode.titleTr,
                                            tint = if (mode == QuranThemeMode.NIGHT) Color(0xFFECE6D8) else Color(0xFF3E3529),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Aktif Ses Şeridi
        if (playback.activeKey != null || playback.error != null) {
            Surface(color = cs.primary, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = playback.error ?: if (playback.isLoading) "Yükleniyor: ${playback.label}" else "▶ ${playback.label}",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (playback.activeKey != null) {
                            IconButton(onClick = { StreamAudioPlayer.togglePauseResume() }, modifier = Modifier.size(28.dp)) {
                                Icon(if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = { StreamAudioPlayer.stop() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Kaydırılabilir Sayfalı Cevşen Mushaf Alanı (HorizontalPager)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { pageIdx ->
            val pageBabs = pages.getOrNull(pageIdx).orEmpty()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isFullScreen) 8.dp else 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pageBabs.forEach { bab ->
                    val isThisBabPlaying = activeAudioBabNum == bab.babNumber
                    val isThisBabBookmarked = prefs.cevsenBookmarkBab == bab.babNumber
                    val babHeaderTitle = if (bab.babNumber == 101) "Cevşen-i Kebîr Hatim Duası" else "${bab.babNumber}. BÂB"

                    // 1. Bâb ve Hatim Duası başında tam Besmele-i Şerîfe
                    if (bab.babNumber == 1 || bab.babNumber == 101) {
                        CevsenOpeningBismillah(
                            mushafFont = mushafFont,
                            fontSizeSp = prefs.quranFontSizeSp,
                            primaryText = primaryText,
                            lafzatullahRed = lafzatullahRed,
                            accentGold = extras.brass
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBg,
                        border = BorderStroke(
                            width = if (isThisBabPlaying) 1.6.dp else 1.dp,
                            color = if (isThisBabPlaying) trackHighlightBorder else borderCol
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Bâb Başlık Şeridi (Doğrudan o bâbdan dinleme + bâb ayracı)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isThisBabPlaying) trackHighlightBorder else extras.brassSoft
                                    ) {
                                        Text(
                                            text = babHeaderTitle,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp,
                                            color = if (isThisBabPlaying) Color.White else extras.brass,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (isThisBabBookmarked) {
                                        Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.brass, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        onClick = {
                                            if (isThisBabPlaying) StreamAudioPlayer.stop()
                                            else playFromBab(bab)
                                        },
                                        shape = CircleShape,
                                        color = if (isThisBabPlaying) extras.warn.copy(alpha = 0.14f) else cs.primary.copy(alpha = 0.10f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isThisBabPlaying) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                                contentDescription = "Dinle",
                                                tint = if (isThisBabPlaying) extras.warn else cs.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isThisBabPlaying) "Çalıyor" else "Dinle",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isThisBabPlaying) extras.warn else cs.primary
                                            )
                                        }
                                    }
                                }
                            }

                            // 2..100. Bâbların başında kısa geleneksel Besmele hatırlatması (isteğe bağlı okuma akışı için 1. bâbda tam kart var; diğer bâblarda zarif süsleme)
                            if (bab.babNumber in 2..100) {
                                Text(
                                    text = buildLafzatullahAnnotated(
                                        rawText = QuranRepository.BISMILLAH_DISPLAY,
                                        normalColor = secondaryText,
                                        lafzatullahColor = lafzatullahRed
                                    ),
                                    fontFamily = mushafFont,
                                    fontSize = (prefs.quranFontSizeSp - 5).coerceAtLeast(16).sp,
                                    lineHeight = ((prefs.quranFontSizeSp - 5).coerceAtLeast(16) * 1.65f).sp,
                                    textAlign = TextAlign.Center,
                                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Satır satır Arapça metin (+ aktif sesli takip ayracı + isteğe bağlı Okunuş / Meal)
                            if (bab.arabicLines.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    bab.arabicLines.forEachIndexed { lineIdx, arLine ->
                                        val isTrackedLine = isThisBabPlaying && activeTrackedLineIdx == lineIdx
                                        val trLine = bab.translitLines.getOrNull(lineIdx).orEmpty()
                                        val meLine = bab.turkishLines.getOrNull(lineIdx).orEmpty()
                                        val lineBg = if (isTrackedLine) trackHighlightBg else Color.Transparent
                                        val lineBorder = if (isTrackedLine) BorderStroke(1.2.dp, trackHighlightBorder) else null

                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = lineBg,
                                            border = lineBorder,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    if (!isThisBabPlaying) playFromBab(bab)
                                                }
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = if (isTrackedLine) 8.dp else 2.dp, vertical = if (isTrackedLine) 6.dp else 2.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = buildLafzatullahAnnotated(
                                                        rawText = "$arLine ﴿${lineIdx + 1}﴾",
                                                        normalColor = primaryText,
                                                        lafzatullahColor = lafzatullahRed
                                                    ),
                                                    fontFamily = mushafFont,
                                                    fontSize = prefs.quranFontSizeSp.sp,
                                                    lineHeight = (prefs.quranFontSizeSp * 1.92f).sp,
                                                    textAlign = TextAlign.Right,
                                                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                if (showTranslit && trLine.isNotBlank()) {
                                                    Text(
                                                        text = trLine,
                                                        fontSize = (mealFontSp - 0.5f).coerceAtLeast(11.5f).sp,
                                                        lineHeight = (mealFontSp * 1.45f).sp,
                                                        color = extras.brass,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                                if (showMeal && meLine.isNotBlank()) {
                                                    Text(
                                                        text = meLine,
                                                        fontSize = mealFontSp.sp,
                                                        lineHeight = (mealFontSp * 1.5f).sp,
                                                        color = secondaryText
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (bab.duaArabic.isNotBlank()) {
                                // Hatim Duası (101. Bâb)
                                Text(
                                    text = buildLafzatullahAnnotated(
                                        rawText = bab.duaArabic,
                                        normalColor = primaryText,
                                        lafzatullahColor = lafzatullahRed
                                    ),
                                    fontFamily = mushafFont,
                                    fontSize = prefs.quranFontSizeSp.sp,
                                    lineHeight = (prefs.quranFontSizeSp * 1.92f).sp,
                                    textAlign = TextAlign.Right,
                                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (showTranslit && bab.duaTranslit.isNotBlank()) {
                                    Text(
                                        text = bab.duaTranslit,
                                        fontSize = mealFontSp.sp,
                                        lineHeight = (mealFontSp * 1.5f).sp,
                                        color = extras.brass
                                    )
                                }
                                if (showMeal && bab.duaTurkish.isNotBlank()) {
                                    Text(
                                        text = bab.duaTurkish,
                                        fontSize = mealFontSp.sp,
                                        lineHeight = (mealFontSp * 1.55f).sp,
                                        color = secondaryText
                                    )
                                }
                            }

                            // 1–100. Bâblar için SAHİH Cevşen Nakaratı ("Sübhâneke yâ lâ ilâhe illâ ente'l-emâne'l-emâne hallisnâ mine'n-nâr")
                            if (bab.babNumber <= 100) {
                                val refrainAr = bab.duaArabic.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_AR }
                                val refrainTr = bab.duaTranslit.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_TR }
                                val refrainMeal = bab.duaTurkish.ifBlank { QuranRepository.SUBHANEKE_REFRAIN_MEAL }
                                val isRefrainTracked = isThisBabPlaying && activeTrackedLineIdx >= bab.arabicLines.size

                                HorizontalDivider(color = borderCol)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isRefrainTracked) trackHighlightBg else extras.brassSoft.copy(alpha = if (isNight) 0.25f else 0.7f),
                                    border = BorderStroke(
                                        width = if (isRefrainTracked) 1.4.dp else 1.dp,
                                        color = if (isRefrainTracked) trackHighlightBorder else extras.brass.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(
                                            text = buildLafzatullahAnnotated(
                                                rawText = refrainAr,
                                                normalColor = if (isNight) Color(0xFF9BE6C2) else cs.primary,
                                                lafzatullahColor = lafzatullahRed
                                            ),
                                            fontFamily = mushafFont,
                                            fontSize = (prefs.quranFontSizeSp - 1).coerceAtLeast(18).sp,
                                            lineHeight = ((prefs.quranFontSizeSp - 1).coerceAtLeast(18) * 1.88f).sp,
                                            textAlign = TextAlign.Right,
                                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        if (showTranslit) {
                                            Text(
                                                text = refrainTr,
                                                fontSize = (mealFontSp - 0.5f).coerceAtLeast(11.5f).sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = extras.brass
                                            )
                                        }
                                        if (showMeal) {
                                            Text(
                                                text = refrainMeal,
                                                fontSize = mealFontSp.sp,
                                                lineHeight = (mealFontSp * 1.48f).sp,
                                                color = secondaryText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Alt Ortalanmış Sayfa Geçiş Çubuğu (Kur'an okuyucu ile aynı konforlu kontrol)
        Surface(color = cardBg, border = BorderStroke(1.dp, borderCol)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = {
                        if (pagerState.currentPage > 0) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }
                    },
                    enabled = pagerState.currentPage > 0,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                ) {
                    Text("← Önceki", fontSize = 11.5.sp)
                }

                Surface(
                    onClick = { showJumpDialog = true },
                    shape = CircleShape,
                    color = pageBg,
                    border = BorderStroke(1.dp, borderCol)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${pages.size}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = primaryText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Button(
                    onClick = {
                        if (pagerState.currentPage + 1 < pages.size) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    enabled = pagerState.currentPage + 1 < pages.size,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                ) {
                    Text("Sonraki →", fontSize = 11.5.sp)
                }
            }
        }
    }

    if (showJumpDialog) {
        var inputBab by remember { mutableStateOf(firstBabOnPage.toString()) }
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
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val bNum = inputBab.toIntOrNull()?.coerceIn(1, 101)
                    if (bNum != null) {
                        val targetIdx = pages.indexOfFirst { pg -> pg.any { it.babNumber == bNum } }.coerceAtLeast(0)
                        scope.launch { pagerState.scrollToPage(targetIdx) }
                    }
                    showJumpDialog = false
                }) { Text("Git") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("İptal") }
            }
        )
    }
}

/**
 * Risale-i Nur Büyük Cevşen (Evrâd-ı Kudsiye, Delâilü'n-Nûr, Sekîne, Tahmîdiye, Celcelûtiye vb.)
 * için Kur'an Mushaf standardında sayfalı okuyucu.
 */
@Composable
private fun BuyukCevsenSectionReaderView(
    section: BuyukCevsenBookSection,
    initialPageNumber: Int,
    mushafFont: FontFamily,
    prefs: AppPreferences,
    isFullScreen: Boolean,
    onSetFullScreen: (Boolean) -> Unit,
    onBack: () -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val scope = rememberCoroutineScope()

    val pages = section.pages
    val initialIdx = (initialPageNumber - 1).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = initialIdx, pageCount = { pages.size.coerceAtLeast(1) })

    var showMeal by remember { mutableStateOf(false) }
    var showTranslit by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }

    val isNight = prefs.quranThemeMode == QuranThemeMode.NIGHT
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
    val lafzatullahRed = if (isNight) Color(0xFFEF6C6C) else Color(0xFFC62828)
    val mealFontSp = ((prefs.quranFontSizeSp - 9).coerceIn(12, 24)).toFloat()
    val currentPageNum = pagerState.currentPage + 1
    val isBookmarkedHere = prefs.buyukCevsenBookmarkSection == section.id && prefs.buyukCevsenBookmarkPage == currentPageNum

    Column(modifier = Modifier.fillMaxSize().background(pageBg)) {
        // Üst Okuma Barı
        Surface(color = cardBg, border = BorderStroke(1.dp, borderCol)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = if (isFullScreen) 4.dp else 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Geri", tint = primaryText, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = section.title,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Sayfa $currentPageNum/${pages.size}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = extras.brass,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showJumpDialog = true }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }

                // Toolbar: Sol [Meal + Okunuş] | Sağ [A- A+ + Ayraç + Tam Ekran]
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Surface(
                            onClick = { showMeal = !showMeal },
                            shape = CircleShape,
                            color = if (showMeal) cs.primary else pageBg,
                            border = BorderStroke(1.dp, if (showMeal) cs.primary else borderCol)
                        ) {
                            Text(
                                text = if (showMeal) "Meal ✓" else "Meal",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (showMeal) Color.White else primaryText,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                        Surface(
                            onClick = { showTranslit = !showTranslit },
                            shape = CircleShape,
                            color = if (showTranslit) extras.brass else pageBg,
                            border = BorderStroke(1.dp, if (showTranslit) extras.brass else borderCol)
                        ) {
                            Text(
                                text = if (showTranslit) "Okunuş ✓" else "Okunuş",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (showTranslit) Color.White else primaryText,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp - 2).coerceAtLeast(18))) },
                            shape = RoundedCornerShape(8.dp),
                            color = pageBg,
                            border = BorderStroke(1.dp, borderCol),
                            modifier = Modifier.defaultMinSize(minWidth = 32.dp, minHeight = 30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                Text("A-", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = primaryText)
                            }
                        }
                        Surface(
                            onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp + 2).coerceAtMost(38))) },
                            shape = RoundedCornerShape(8.dp),
                            color = pageBg,
                            border = BorderStroke(1.dp, borderCol),
                            modifier = Modifier.defaultMinSize(minWidth = 32.dp, minHeight = 30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                Text("A+", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = primaryText)
                            }
                        }
                        IconButton(
                            onClick = {
                                onHapticTick(true)
                                if (isBookmarkedHere) {
                                    onUpdatePrefs(prefs.copy(buyukCevsenBookmarkSection = "", buyukCevsenBookmarkPage = 1))
                                } else {
                                    onUpdatePrefs(prefs.copy(buyukCevsenBookmarkSection = section.id, buyukCevsenBookmarkPage = currentPageNum))
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isBookmarkedHere) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = if (isBookmarkedHere) "Ayracı Kaldır" else "Ayraç Ekle",
                                tint = if (isBookmarkedHere) extras.brass else primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { onSetFullScreen(!isFullScreen) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isFullScreen) "Küçült" else "Tam Ekran",
                                tint = primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (!isFullScreen) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = section.subtitle,
                            fontSize = 11.sp,
                            color = secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(
                                Triple(QuranThemeMode.PAPER, Color(0xFFFFFFFF), Icons.Rounded.LightMode),
                                Triple(QuranThemeMode.SEPIA, Color(0xFFF3E6C8), Icons.Rounded.MenuBook),
                                Triple(QuranThemeMode.NIGHT, Color(0xFF182422), Icons.Rounded.DarkMode)
                            ).forEach { (mode, swatch, icon) ->
                                val sel = prefs.quranThemeMode == mode
                                Surface(
                                    onClick = { onUpdatePrefs(prefs.copy(quranThemeMode = mode)) },
                                    shape = CircleShape,
                                    color = swatch,
                                    border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) cs.primary else borderCol),
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = mode.titleTr,
                                            tint = if (mode == QuranThemeMode.NIGHT) Color(0xFFECE6D8) else Color(0xFF3E3529),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sayfalı Büyük Cevşen Okuma Alanı
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { pageIdx ->
            val page = pages.getOrNull(pageIdx)
            val rows = page?.rows.orEmpty()
            val firstArRow = rows.firstOrNull { it.arabic.isNotBlank() }?.arabic.orEmpty()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isFullScreen) 8.dp else 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. sayfa başında zaten Besmele yoksa Besmele-i Şerîfe ekle
                if (pageIdx == 0 && !startsWithBismillahText(firstArRow)) {
                    CevsenOpeningBismillah(
                        mushafFont = mushafFont,
                        fontSizeSp = prefs.quranFontSizeSp,
                        primaryText = primaryText,
                        lafzatullahRed = lafzatullahRed,
                        accentGold = extras.brass
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rows.forEach { row ->
                            if (row.isHeader) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = extras.brassSoft.copy(alpha = if (isNight) 0.25f else 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        if (row.arabic.isNotBlank()) {
                                            Text(
                                                text = buildLafzatullahAnnotated(
                                                    rawText = row.arabic,
                                                    normalColor = extras.brass,
                                                    lafzatullahColor = lafzatullahRed
                                                ),
                                                fontFamily = mushafFont,
                                                fontSize = (prefs.quranFontSizeSp - 2).coerceAtLeast(18).sp,
                                                lineHeight = ((prefs.quranFontSizeSp - 2).coerceAtLeast(18) * 1.75f).sp,
                                                textAlign = TextAlign.Center,
                                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (row.translit.isNotBlank()) {
                                            Text(
                                                text = row.translit,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = extras.brass,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (showMeal && row.meaning.isNotBlank()) {
                                            Text(
                                                text = row.meaning,
                                                fontSize = (mealFontSp - 0.5f).coerceAtLeast(11.5f).sp,
                                                color = secondaryText,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                    if (row.arabic.isNotBlank()) {
                                        Text(
                                            text = buildLafzatullahAnnotated(
                                                rawText = row.arabic,
                                                normalColor = primaryText,
                                                lafzatullahColor = lafzatullahRed
                                            ),
                                            fontFamily = mushafFont,
                                            fontSize = prefs.quranFontSizeSp.sp,
                                            lineHeight = (prefs.quranFontSizeSp * 1.92f).sp,
                                            textAlign = TextAlign.Right,
                                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (showTranslit && row.translit.isNotBlank()) {
                                        Text(
                                            text = row.translit,
                                            fontSize = (mealFontSp - 0.5f).coerceAtLeast(11.5f).sp,
                                            lineHeight = (mealFontSp * 1.48f).sp,
                                            color = extras.brass
                                        )
                                    }
                                    if (showMeal && row.meaning.isNotBlank()) {
                                        Text(
                                            text = row.meaning,
                                            fontSize = mealFontSp.sp,
                                            lineHeight = (mealFontSp * 1.52f).sp,
                                            color = secondaryText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Alt Ortalanmış Sayfa Geçiş Çubuğu
        Surface(color = cardBg, border = BorderStroke(1.dp, borderCol)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = {
                        if (pagerState.currentPage > 0) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }
                    },
                    enabled = pagerState.currentPage > 0,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                ) {
                    Text("← Önceki", fontSize = 11.5.sp)
                }

                Surface(
                    onClick = { showJumpDialog = true },
                    shape = CircleShape,
                    color = pageBg,
                    border = BorderStroke(1.dp, borderCol)
                ) {
                    Text(
                        text = "$currentPageNum / ${pages.size}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = primaryText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Button(
                    onClick = {
                        if (pagerState.currentPage + 1 < pages.size) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    enabled = pagerState.currentPage + 1 < pages.size,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                ) {
                    Text("Sonraki →", fontSize = 11.5.sp)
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
                    if (target != null) {
                        scope.launch { pagerState.scrollToPage(target - 1) }
                    }
                    showJumpDialog = false
                }) { Text("Git") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("İptal") }
            }
        )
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
