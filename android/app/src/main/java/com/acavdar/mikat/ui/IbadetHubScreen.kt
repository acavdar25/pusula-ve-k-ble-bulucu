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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

enum class IbadetSection(val label: String) {
    CEVSEN("Cevşen"),
    TESBIHAT("Tesbihat"),
    ZIKIR("Zikir & Kaza"),
    ESMA("99 İsim"),
    DUA_ILMIHAL("Dua & İlmihal"),
    IMSAKIYE("İmsakiye")
}

/**
 * İkra v3.0.0 — İbadet Merkezi:
 * - Cevşen-i Kebir (Büyük Cevşen 100 Bâb + Küçük Cevşen + İshak Danış Sesli Dinleme + Ayraç)
 * - Namaz Tesbihatı (Kısa & Uzun 5 Vakit + Entegre Dokunmatik Sayaç)
 * - Zikirmatik & Kaza Takibi
 * - Esmâü'l-Hüsnâ (99 İsim + Tek Dokunuşla Zikirmatik)
 * - Hisnü'l-Müslim Duaları & Pratik İlmihal
 * - Aylık İmsakiye & Ramazan / Sünnet Oruç Rehberi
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
                    defaultPrayer = currentPrayer,
                    mushafFont = mushafFont,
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
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val playback by StreamAudioPlayer.state.collectAsState()

    var allBabs by remember { mutableStateOf<List<CevsenBab>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var smallMode by remember { mutableStateOf(false) }
    var showMeal by remember { mutableStateOf(true) }
    var showArabic by remember { mutableStateOf(true) }
    var jumpInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        allBabs = withContext(Dispatchers.IO) {
            runCatching { QuranRepository.loadCevsen(context) }.getOrDefault(emptyList())
        }
        loading = false
    }

    val displayedBabs = remember(allBabs, smallMode) {
        if (smallMode) allBabs.filter { it.babNumber in QuranRepository.smallCevsenBabNumbers }
        else allBabs
    }

    fun playBabAt(index: Int) {
        if (index !in displayedBabs.indices) return
        val bab = displayedBabs[index]
        val key = "cevsen_${bab.babNumber}"
        val label = if (bab.babNumber == 101) "Cevşen Hatim Duası • İshak Danış" else "Cevşen ${bab.babNumber}. Bâb • İshak Danış"
        StreamAudioPlayer.playUrl(
            context = context,
            key = key,
            label = label,
            url = QuranRepository.cevsenAudioUrl(bab.babNumber),
            onCompleted = {
                if (index + 1 in displayedBabs.indices) {
                    scope.launch {
                        listState.animateScrollToItem(index + 1)
                        playBabAt(index + 1)
                    }
                }
            }
        )
    }

    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = cs.primary)
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Büyük Cevşen / Küçük Cevşen Geçişi
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { smallMode = false },
                shape = CircleShape,
                color = if (!smallMode) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (!smallMode) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                    Text(
                        "Büyük Cevşen (100 Bâb)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!smallMode) Color.White else cs.onSurface,
                        maxLines = 1
                    )
                }
            }
            Surface(
                onClick = { smallMode = true },
                shape = CircleShape,
                color = if (smallMode) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (smallMode) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                    Text(
                        "Küçük Cevşen (Seçme)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (smallMode) Color.White else cs.onSurface,
                        maxLines = 1
                    )
                }
            }
        }

        // Ayraç + Hızlı Bâb Atlama + Görünüm Çipleri
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = {
                    val idx = displayedBabs.indexOfFirst { it.babNumber == prefs.cevsenBookmarkBab }
                    if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.defaultMinSize(minHeight = 34.dp)
            ) {
                Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Ayraç: ${prefs.cevsenBookmarkBab}. Bâb", fontSize = 11.sp, maxLines = 1)
            }
            FilterChip(
                selected = showArabic,
                onClick = { showArabic = !showArabic },
                label = { Text("Arapça", fontSize = 11.sp) }
            )
            FilterChip(
                selected = showMeal,
                onClick = { showMeal = !showMeal },
                label = { Text("Meal", fontSize = 11.sp) }
            )
        }

        if (!smallMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { if (it.length <= 3) jumpInput = it.filter { ch -> ch.isDigit() } },
                    placeholder = { Text("Bâb no (1–101)", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val n = jumpInput.toIntOrNull()?.coerceIn(1, 101) ?: return@Button
                        val idx = displayedBabs.indexOfFirst { it.babNumber == n }
                        if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                ) {
                    Text("Git", fontSize = 12.sp)
                }
            }
        }

        // Aktif Cevşen Sesli Dinleme Barı (İshak Danış)
        if (playback.activeKey != null || playback.error != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = cs.primary, modifier = Modifier.fillMaxWidth()) {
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
                                Icon(
                                    if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Duraklat/Devam",
                                    tint = Color.White
                                )
                            }
                        }
                        IconButton(onClick = { StreamAudioPlayer.stop() }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Durdur", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Bâb Kartları
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(displayedBabs, key = { _, b -> b.babNumber }) { index, bab ->
                val isPlaying = playback.activeKey == "cevsen_${bab.babNumber}"
                val isBookmarked = prefs.cevsenBookmarkBab == bab.babNumber
                val babTitle = if (bab.babNumber == 101) "Cevşen-i Kebîr Hatim Duası" else "${bab.babNumber}. Bâb"

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isPlaying) cs.primary.copy(alpha = 0.11f) else cs.surface,
                    border = BorderStroke(
                        if (isPlaying || isBookmarked) 1.5.dp else 1.dp,
                        when {
                            isPlaying -> cs.primary
                            isBookmarked -> extras.brass
                            else -> extras.border
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = babTitle,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                color = cs.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(
                                    onClick = {
                                        onHapticTick(false)
                                        if (isPlaying) StreamAudioPlayer.stop()
                                        else playBabAt(index)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                        contentDescription = "Sesli Dinle",
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isPlaying) "Durdur" else "Dinle", fontSize = 11.sp)
                                }
                                IconButton(
                                    onClick = {
                                        onHapticTick(true)
                                        onUpdatePrefs(prefs.copy(cevsenBookmarkBab = bab.babNumber))
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Ayraç",
                                        tint = if (isBookmarked) extras.brass else cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (showArabic && bab.arabicLines.isNotEmpty()) {
                            Text(
                                text = bab.arabicLines.joinToString(" ٭ "),
                                fontFamily = mushafFont,
                                fontSize = 22.sp,
                                lineHeight = 40.sp,
                                color = cs.onSurface,
                                textAlign = TextAlign.End,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (bab.translitLines.isNotEmpty()) {
                            Text(
                                text = bab.translitLines.joinToString(" • "),
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = cs.onSurface,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        if (showMeal && bab.turkishLines.isNotEmpty()) {
                            Text(
                                text = bab.turkishLines.joinToString(" "),
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp,
                                color = cs.onSurfaceVariant
                            )
                        }

                        // Her Bâb Sonunda Okunan Mübarek Nakarat ("Sübhâneke yâ Allâh teâleyte yâ Rahmân...")
                        if (bab.babNumber <= 100) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = extras.brassSoft,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (showArabic) {
                                        Text(
                                            text = QuranRepository.SUBHANEKE_REFRAIN_AR,
                                            fontFamily = mushafFont,
                                            fontSize = 19.sp,
                                            lineHeight = 34.sp,
                                            color = cs.primary,
                                            textAlign = TextAlign.End,
                                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Text(
                                        text = QuranRepository.SUBHANEKE_REFRAIN_TR,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = extras.brass
                                    )
                                    if (showMeal) {
                                        Text(
                                            text = QuranRepository.SUBHANEKE_REFRAIN_MEAL,
                                            fontSize = 11.5.sp,
                                            color = cs.onSurfaceVariant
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
}

@Composable
private fun TesbihatSection(
    defaultPrayer: PrayerKey,
    mushafFont: FontFamily,
    onHapticTick: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current

    var longMode by remember { mutableStateOf(false) }
    val initialPrayer = if (defaultPrayer == PrayerKey.GUNES) PrayerKey.IMSAK else defaultPrayer
    var selectedPrayer by remember(initialPrayer) { mutableStateOf(initialPrayer) }
    val stepCounts = remember { mutableStateMapOf<String, Int>() }

    val steps = remember(longMode, selectedPrayer) {
        if (longMode) SpiritualLibrary.longTesbihatFor(selectedPrayer)
        else SpiritualLibrary.shortTesbihat
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Kısa / Uzun Tesbihat Seçici
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { longMode = false },
                shape = CircleShape,
                color = if (!longMode) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (!longMode) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                    Text(
                        "Kısa Tesbihat",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!longMode) Color.White else cs.onSurface
                    )
                }
            }
            Surface(
                onClick = { longMode = true },
                shape = CircleShape,
                color = if (longMode) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (longMode) cs.primary else extras.border),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                    Text(
                        "Uzun Tesbihat (5 Vakit)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (longMode) Color.White else cs.onSurface
                    )
                }
            }
        }

        if (longMode) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(PrayerKey.IMSAK, PrayerKey.OGLE, PrayerKey.IKINDI, PrayerKey.AKSAM, PrayerKey.YATSI).forEach { pk ->
                    val sel = selectedPrayer == pk
                    FilterChip(
                        selected = sel,
                        onClick = { selectedPrayer = pk },
                        label = { Text(pk.titleTr, fontSize = 11.5.sp) }
                    )
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(steps) { idx, step ->
                val countKey = "${longMode}_${selectedPrayer.name}_$idx"
                val curCount = stepCounts[countKey] ?: 0
                val isDone = step.targetCount > 1 && curCount >= step.targetCount

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isDone) cs.primary.copy(alpha = 0.08f) else cs.surface,
                    border = BorderStroke(1.dp, if (isDone) cs.primary else extras.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = step.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = cs.primary,
                                modifier = Modifier.weight(1f)
                            )
                            if (step.targetCount > 1) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isDone) cs.primary else extras.brassSoft
                                ) {
                                    Text(
                                        text = "$curCount / ${step.targetCount}",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = if (isDone) Color.White else extras.brass,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = step.arabic,
                            fontFamily = mushafFont,
                            fontSize = 22.sp,
                            lineHeight = 40.sp,
                            color = cs.onSurface,
                            textAlign = TextAlign.End,
                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = step.translit,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurface
                        )
                        Text(
                            text = step.meaning,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = cs.onSurfaceVariant
                        )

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
                                        if (isDone) "Tamamlandı ✓" else "+1 Çek ($curCount/${step.targetCount})",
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
                                textAlign = TextAlign.End,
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
