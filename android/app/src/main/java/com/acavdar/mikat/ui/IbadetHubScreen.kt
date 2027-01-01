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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acavdar.mikat.R
import com.acavdar.mikat.core.*
import com.acavdar.mikat.notifications.StreamAudioPlayer
import com.acavdar.mikat.ui.theme.LocalMikatColors
import kotlinx.coroutines.Dispatchers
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

/**
 * İkra Namaz / Iqra Salah — İbadet Merkezi:
 * - Cevşen-i Kebir (Büyük 100 Bâb + Küçük Cevşen, Döşeli/Sıralı, Arama, Ayraç, Mushaf Okuyucu & İshak Danış Sesli Dinleme)
 * - Risale-i Nur Namaz Tesbihatı (5 Vakit Tam Arapça Mushaf + İsteğe Bağlı Meal/Okunuş + Kısa Tesbihat)
 * - Zikirmatik & Kaza Takibi, 99 Esmâü'l-Hüsnâ, Dualar & Pratik İlmihal, Aylık İmsakiye
 */
@Composable
fun IbadetHubScreen(
    prefs: AppPreferences,
    currentPrayer: PrayerKey,
    initialSection: IbadetSection = IbadetSection.CEVSEN,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val mushafFont = remember { FontFamily(Font(R.font.amiri_quran)) }

    var section by remember(initialSection) { mutableStateOf(initialSection) }

    DisposableEffect(Unit) {
        onDispose { StreamAudioPlayer.stop() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Üst Yatay Kaydırılabilir İbadet Bölümleri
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

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (section) {
                IbadetSection.CEVSEN -> CevsenSection(
                    prefs = prefs,
                    mushafFont = mushafFont,
                    onUpdatePrefs = onUpdatePrefs,
                    onHapticTick = onHapticTick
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

@Composable
private fun CevsenSection(
    prefs: AppPreferences,
    mushafFont: FontFamily,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val lang = prefs.appLanguage
    val keyboard = LocalSoftwareKeyboardController.current
    val playback by StreamAudioPlayer.state.collectAsState()

    var allBabs by remember { mutableStateOf<List<CevsenBab>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    var smallMode by remember { mutableStateOf(false) }
    var gridMode by remember { mutableStateOf(true) } // Döşeli (2 sütun) / Sıralı (Liste)
    var searchQuery by remember { mutableStateOf("") }
    var activeBabNumber by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(reloadKey) {
        loading = true
        loadError = null
        val res = withContext(Dispatchers.IO) {
            runCatching { QuranRepository.loadCevsen(context) }
        }
        res.onSuccess { list ->
            allBabs = list
            if (list.isEmpty()) loadError = "Cevşen verisi boş yüklendi."
        }.onFailure { err ->
            loadError = "Cevşen yüklenemedi: ${err.localizedMessage ?: "Hata"}"
        }
        loading = false
    }

    val displayedBabs = remember(allBabs, smallMode) {
        if (smallMode) allBabs.filter { it.babNumber in QuranRepository.smallCevsenBabNumbers }
        else allBabs
    }

    fun playBab(bab: CevsenBab, listForAdvance: List<CevsenBab>) {
        val key = "cevsen_${bab.babNumber}"
        val label = if (bab.babNumber == 101) "Cevşen Hatim Duası • İshak Danış" else "Cevşen ${bab.babNumber}. Bâb • İshak Danış"
        StreamAudioPlayer.playUrl(
            context = context,
            key = key,
            label = label,
            url = QuranRepository.cevsenAudioUrl(bab.babNumber),
            onCompleted = {
                val curIdx = listForAdvance.indexOfFirst { it.babNumber == bab.babNumber }
                if (curIdx >= 0 && curIdx + 1 in listForAdvance.indices) {
                    val nextBab = listForAdvance[curIdx + 1]
                    activeBabNumber = nextBab.babNumber
                    playBab(nextBab, listForAdvance)
                }
            }
        )
    }

    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = cs.primary)
                Text("Cevşen-i Kebîr hazırlanıyor…", fontSize = 13.sp, color = cs.onSurfaceVariant)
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

    // Tam Ekran Cevşen Mushaf Okuyucu (Kur'an okuyucu ile aynı konforlu tasarım)
    val openBabNum = activeBabNumber
    if (openBabNum != null) {
        val activeList = displayedBabs.ifEmpty { allBabs }
        val activeIndex = activeList.indexOfFirst { it.babNumber == openBabNum }.takeIf { it >= 0 } ?: 0
        val bab = activeList.getOrNull(activeIndex)
        if (bab == null) {
            activeBabNumber = null
            return
        }

        CevsenReaderView(
            bab = bab,
            hasPrev = activeIndex > 0,
            hasNext = activeIndex + 1 < activeList.size,
            mushafFont = mushafFont,
            prefs = prefs,
            playback = playback,
            onBack = {
                StreamAudioPlayer.stop()
                activeBabNumber = null
            },
            onPrev = {
                if (activeIndex > 0) activeBabNumber = activeList[activeIndex - 1].babNumber
            },
            onNext = {
                if (activeIndex + 1 < activeList.size) activeBabNumber = activeList[activeIndex + 1].babNumber
            },
            onTogglePlay = {
                val isPlayingThis = playback.activeKey == "cevsen_${bab.babNumber}"
                if (isPlayingThis) StreamAudioPlayer.stop()
                else playBab(bab, activeList)
            },
            onUpdatePrefs = onUpdatePrefs,
            onHapticTick = onHapticTick
        )
        return
    }

    // Cevşen Dizin Ekranı (Kur'an Sure/Cüz ekranıyla aynı düzenli akış)
    val safeBookmarkBab = prefs.cevsenBookmarkBab.coerceIn(1, 101)
    val bookmarkLabel = if (safeBookmarkBab == 101) "Cevşen Hatim Duası" else "$safeBookmarkBab. Bâb"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Kaldığım Yer (Ayraç) Kartı — Crash-Safe
        Surface(
            onClick = {
                onHapticTick(false)
                if (smallMode && safeBookmarkBab !in QuranRepository.smallCevsenBabNumbers) {
                    smallMode = false
                }
                activeBabNumber = safeBookmarkBab
            },
            shape = RoundedCornerShape(16.dp),
            color = cs.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.18f), modifier = Modifier.size(36.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.heroAccent, modifier = Modifier.size(19.dp))
                        }
                    }
                    Column {
                        Text(
                            IkraI18n.pick(lang, "KALDIĞIM YER (AYRAÇ)", "BOOKMARK"),
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = "Cevşen-i Kebîr • $bookmarkLabel",
                            fontFamily = FontFamily.Serif,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(shape = CircleShape, color = extras.heroAccent) {
                    Text(
                        text = IkraI18n.pick(lang, "Devam Et", "Resume"),
                        color = Color(0xFF1A221F),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Büyük Cevşen / Küçük Cevşen Geçişi
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { smallMode = false },
                shape = CircleShape,
                color = if (!smallMode) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (!smallMode) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 38.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Text(
                        "Büyük Cevşen (100 Bâb)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!smallMode) Color.White else cs.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                onClick = { smallMode = true },
                shape = CircleShape,
                color = if (smallMode) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (smallMode) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 38.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Text(
                        "Küçük Cevşen (${QuranRepository.smallCevsenBabNumbers.size} Bâb)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (smallMode) Color.White else cs.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Arama Kutusu (Bâb no veya Esma/Kelime)
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Bâb ara (ör. 1, 36, 100, Rahmân, Hatim)…", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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

        val filteredBabs = remember(displayedBabs, searchQuery) {
            val raw = searchQuery.trim()
            if (raw.isEmpty()) displayedBabs
            else {
                val normQ = normalizeIbadetSearch(raw)
                val numQ = raw.toIntOrNull()
                displayedBabs.filter { b ->
                    (numQ != null && b.babNumber == numQ) ||
                        b.babNumber.toString().startsWith(raw) ||
                        (b.babNumber == 101 && normalizeIbadetSearch("hatim duasi").contains(normQ)) ||
                        b.translitLines.any { normalizeIbadetSearch(it).contains(normQ) } ||
                        b.turkishLines.any { normalizeIbadetSearch(it).contains(normQ) } ||
                        b.arabicLines.any { it.contains(raw) }
                }
            }
        }

        // Döşeli / Sıralı Görünüm Seçici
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
                                    activeBabNumber = bab.babNumber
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
                                        text = firstAr,
                                        fontFamily = mushafFont,
                                        fontSize = 15.sp,
                                        color = extras.brass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.End,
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
                            activeBabNumber = bab.babNumber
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
                                text = firstAr,
                                fontFamily = mushafFont,
                                fontSize = 16.sp,
                                color = extras.brass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 120.dp).padding(start = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CevsenReaderView(
    bab: CevsenBab,
    hasPrev: Boolean,
    hasNext: Boolean,
    mushafFont: FontFamily,
    prefs: AppPreferences,
    playback: com.acavdar.mikat.notifications.StreamPlaybackState,
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTogglePlay: () -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    var showStyleControls by remember { mutableStateOf(false) }
    var showMeal by remember { mutableStateOf(false) }
    var showTranslit by remember { mutableStateOf(false) }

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

    val babTitle = if (bab.babNumber == 101) "Cevşen-i Kebîr Hatim Duası" else "Cevşen-i Kebîr • ${bab.babNumber}. Bâb"
    val isPlaying = playback.activeKey == "cevsen_${bab.babNumber}"
    val isBookmarked = prefs.cevsenBookmarkBab == bab.babNumber

    Column(modifier = Modifier.fillMaxSize().background(pageBg)) {
        // Üst Okuma Barı
        Surface(color = cardBg, border = BorderStroke(1.dp, borderCol)) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Geri", tint = primaryText)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = babTitle,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("İshak Danış sesli takip • Mushaf hattı", fontSize = 11.sp, color = secondaryText, maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onTogglePlay, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle,
                                contentDescription = "Dinle",
                                tint = cs.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                onHapticTick(true)
                                onUpdatePrefs(prefs.copy(cevsenBookmarkBab = bab.babNumber))
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Ayraç",
                                tint = if (isBookmarked) extras.brass else primaryText
                            )
                        }
                        IconButton(onClick = { showStyleControls = !showStyleControls }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Ayarlar", tint = if (showStyleControls) cs.primary else primaryText)
                        }
                    }
                }

                // Hızlı Meal / Okunuş Geçiş Çipleri
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(selected = showMeal, onClick = { showMeal = !showMeal }, label = { Text("Meal Göster", fontSize = 11.sp) })
                    FilterChip(selected = showTranslit, onClick = { showTranslit = !showTranslit }, label = { Text("Okunuş", fontSize = 11.sp) })
                }

                if (showStyleControls) {
                    HorizontalDivider(color = borderCol, modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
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

        // Aktif Ses Şeridi
        if (playback.activeKey != null || playback.error != null) {
            Surface(color = cs.primary, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = playback.error ?: if (playback.isLoading) "Yükleniyor: ${playback.label}" else "▶ ${playback.label}",
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (playback.activeKey != null) {
                            IconButton(onClick = { StreamAudioPlayer.togglePauseResume() }, modifier = Modifier.size(30.dp)) {
                                Icon(if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                            }
                        }
                        IconButton(onClick = { StreamAudioPlayer.stop() }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White)
                        }
                    }
                }
            }
        }

        // Mushaf Görünümlü Cevşen Sayfası
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (bab.arabicLines.isNotEmpty()) {
                            Text(
                                text = bab.arabicLines.joinToString("  ٭  "),
                                fontFamily = mushafFont,
                                fontSize = prefs.quranFontSizeSp.sp,
                                lineHeight = (prefs.quranFontSizeSp * 1.95f).sp,
                                color = primaryText,
                                textAlign = TextAlign.Right,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else if (bab.duaArabic.isNotBlank()) {
                            Text(
                                text = bab.duaArabic,
                                fontFamily = mushafFont,
                                fontSize = prefs.quranFontSizeSp.sp,
                                lineHeight = (prefs.quranFontSizeSp * 1.95f).sp,
                                color = primaryText,
                                textAlign = TextAlign.Right,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (bab.babNumber <= 100) {
                            HorizontalDivider(color = borderCol)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = extras.brassSoft,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = QuranRepository.SUBHANEKE_REFRAIN_AR,
                                        fontFamily = mushafFont,
                                        fontSize = (prefs.quranFontSizeSp - 2).coerceAtLeast(18).sp,
                                        lineHeight = ((prefs.quranFontSizeSp - 2).coerceAtLeast(18) * 1.9f).sp,
                                        color = cs.primary,
                                        textAlign = TextAlign.Right,
                                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (showTranslit) {
                                        Text(QuranRepository.SUBHANEKE_REFRAIN_TR, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = extras.brass)
                                    }
                                    if (showMeal) {
                                        Text(QuranRepository.SUBHANEKE_REFRAIN_MEAL, fontSize = 12.5.sp, color = secondaryText)
                                    }
                                }
                            }
                        }

                        if (showTranslit && (bab.translitLines.isNotEmpty() || bab.duaTranslit.isNotBlank())) {
                            HorizontalDivider(color = borderCol)
                            Text("OKUNUŞ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = extras.brass, letterSpacing = 0.8.sp)
                            Text(
                                text = if (bab.translitLines.isNotEmpty()) bab.translitLines.joinToString("\n") else bab.duaTranslit,
                                fontSize = 13.5.sp,
                                lineHeight = 21.sp,
                                color = primaryText
                            )
                        }

                        if (showMeal && (bab.turkishLines.isNotEmpty() || bab.duaTurkish.isNotBlank())) {
                            HorizontalDivider(color = borderCol)
                            Text("TÜRKÇE MEALİ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = cs.primary, letterSpacing = 0.8.sp)
                            Text(
                                text = if (bab.turkishLines.isNotEmpty()) bab.turkishLines.joinToString("\n") else bab.duaTurkish,
                                fontSize = 13.5.sp,
                                lineHeight = 21.sp,
                                color = secondaryText
                            )
                        }
                    }
                }
            }

            // Önceki / Sonraki Bâb Gezinme
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onPrev,
                        enabled = hasPrev,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("← Önceki Bâb", fontSize = 12.5.sp)
                    }
                    Button(
                        onClick = onNext,
                        enabled = hasNext,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Sonraki Bâb →", fontSize = 12.5.sp)
                    }
                }
            }
        }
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
