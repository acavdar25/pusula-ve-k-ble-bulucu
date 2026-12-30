package com.acavdar.mikat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

private sealed class ReaderTarget {
    data class Surah(val surahNumber: Int, val jumpToAyah: Int = 1) : ReaderTarget()
    data class Juz(val juzNumber: Int) : ReaderTarget()
}

private enum class QuranBrowseTab(val label: String) {
    SURAHS("Sureler (114)"),
    JUZ("Cüzler (30)"),
    HATIM("Hatim Takibi")
}

/**
 * İkra v3.0.0 — Tam Kur'an-ı Kerim Okuyucu, Sesli Dinleme ve 30 Cüz Hatim Takibi.
 * - Amiri Quran Mushaf hattı (çevrimdışı R.font.amiri_quran)
 * - 114 Sure & 30 Cüz seçimi + arama
 * - Beyaz / Mushaf Sepya / Gece okuma modu + yazı boyutu ayarı
 * - Kaldığım Yer Ayracı (Bookmark)
 * - 3 Çevrimdışı Meal (Diyanet, Elmalılı, Diyanet Vakfı) + Çevrimiçi Diğer Hocalar
 * - Ayet ayet sesli dinleme (Mişari, Südeys, Muaykli, Husarî) + otomatik sonraki ayet
 */
@Composable
fun QuranTabScreen(
    prefs: AppPreferences,
    initialJumpSurah: Int? = null,
    initialJumpAyah: Int? = null,
    onConsumeInitialJump: () -> Unit = {},
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val scope = rememberCoroutineScope()

    val mushafFont = remember { FontFamily(Font(R.font.amiri_quran)) }

    var surahs by remember { mutableStateOf<List<QuranSurah>>(emptyList()) }
    var juzList by remember { mutableStateOf<List<JuzInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    var browseTab by remember { mutableStateOf(QuranBrowseTab.SURAHS) }
    var searchQuery by remember { mutableStateOf("") }
    var activeTarget by remember { mutableStateOf<ReaderTarget?>(null) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { QuranRepository.loadQuran(context) }.getOrNull()
        }
        if (loaded != null) {
            surahs = loaded.first
            juzList = loaded.second
        }
        loading = false
    }

    LaunchedEffect(initialJumpSurah, initialJumpAyah, surahs.size) {
        if (initialJumpSurah != null && surahs.isNotEmpty()) {
            activeTarget = ReaderTarget.Surah(initialJumpSurah, initialJumpAyah ?: 1)
            onConsumeInitialJump()
        }
    }

    DisposableEffect(Unit) {
        onDispose { StreamAudioPlayer.stop() }
    }

    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = cs.primary)
                Text("Kur'an-ı Kerim hazırlanıyor…", fontSize = 13.sp, color = cs.onSurfaceVariant)
            }
        }
        return
    }

    val target = activeTarget
    if (target != null) {
        val title: String
        val subtitle: String
        val ayahs: List<QuranAyah>
        val jumpAyah: Int

        when (target) {
            is ReaderTarget.Surah -> {
                val s = surahs.firstOrNull { it.number == target.surahNumber } ?: surahs.first()
                title = "${s.number}. ${s.nameTr} Suresi"
                subtitle = "${s.nameAr} • ${s.ayahCount} Ayet • ${s.revelationType}"
                ayahs = s.ayahs
                jumpAyah = target.jumpToAyah
            }
            is ReaderTarget.Juz -> {
                val jInfo = juzList.firstOrNull { it.juzNumber == target.juzNumber }
                title = "${target.juzNumber}. Cüz"
                subtitle = jInfo?.let { "${it.startSurahNameTr} ${it.startAyah}'ten başlar • Sayfa ${it.startPage}" } ?: "Kur'an-ı Kerim"
                ayahs = remember(target.juzNumber, surahs) {
                    surahs.flatMap { it.ayahs }.filter { it.juz == target.juzNumber }
                }
                jumpAyah = 1
            }
        }

        QuranReaderView(
            title = title,
            subtitle = subtitle,
            ayahs = ayahs,
            initialAyahInSurah = jumpAyah,
            isJuzMode = target is ReaderTarget.Juz,
            juzNumber = (target as? ReaderTarget.Juz)?.juzNumber,
            mushafFont = mushafFont,
            prefs = prefs,
            onBack = {
                StreamAudioPlayer.stop()
                activeTarget = null
            },
            onUpdatePrefs = onUpdatePrefs,
            onHapticTick = onHapticTick
        )
        return
    }

    // Dizin & Hatim Görünümü
    val bookmarkedSurah = surahs.firstOrNull { it.number == prefs.quranBookmarkSurah }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Kaldığım Yerden Devam Et (Ayraç Kartı)
        Surface(
            onClick = {
                activeTarget = ReaderTarget.Surah(prefs.quranBookmarkSurah, prefs.quranBookmarkAyah)
            },
            shape = RoundedCornerShape(16.dp),
            color = cs.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.18f), modifier = Modifier.size(38.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.heroAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column {
                        Text("KALDIĞIM YER (AYRAÇ)", fontSize = 10.sp, letterSpacing = 0.8.sp, color = Color.White.copy(alpha = 0.8f))
                        Text(
                            text = "${bookmarkedSurah?.nameTr ?: "Fâtiha"} Suresi • ${prefs.quranBookmarkAyah}. Ayet",
                            fontFamily = FontFamily.Serif,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(shape = CircleShape, color = extras.heroAccent) {
                    Text(
                        text = "Devam Et",
                        color = Color(0xFF1A221F),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Sure / Cüz / Hatim Geçiş Çipleri
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuranBrowseTab.entries.forEach { tab ->
                val selected = browseTab == tab
                Surface(
                    onClick = { browseTab = tab },
                    shape = CircleShape,
                    color = if (selected) cs.primary else cs.surface,
                    border = BorderStroke(1.dp, if (selected) cs.primary else extras.border),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp)) {
                        Text(
                            text = tab.label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        when (browseTab) {
            QuranBrowseTab.SURAHS -> {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Sure ara (ör. Yâsîn, Kehf, Mülk, 36)…", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Temizle", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                val filtered = remember(surahs, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    if (q.isEmpty()) surahs
                    else surahs.filter {
                        it.nameTr.lowercase().contains(q) ||
                            it.number.toString() == q ||
                            it.nameAr.contains(q)
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(filtered, key = { _, s -> s.number }) { _, surah ->
                        Surface(
                            onClick = { activeTarget = ReaderTarget.Surah(surah.number, 1) },
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surface,
                            border = BorderStroke(1.dp, extras.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                        color = cs.primary.copy(alpha = 0.12f),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = surah.number.toString(),
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = cs.primary
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = surah.nameTr,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.5.sp,
                                            color = cs.onSurface
                                        )
                                        Text(
                                            text = "${surah.ayahCount} ayet • ${surah.startJuz}. Cüz • ${surah.revelationType}",
                                            fontSize = 11.sp,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = surah.nameAr,
                                    fontFamily = mushafFont,
                                    fontSize = 20.sp,
                                    color = extras.brass
                                )
                            }
                        }
                    }
                }
            }

            QuranBrowseTab.JUZ -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(juzList, key = { _, j -> j.juzNumber }) { _, juz ->
                        val isDone = juz.juzNumber in prefs.hatimCompletedJuz
                        Surface(
                            onClick = { activeTarget = ReaderTarget.Juz(juz.juzNumber) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDone) cs.primary.copy(alpha = 0.08f) else cs.surface,
                            border = BorderStroke(1.dp, if (isDone) cs.primary.copy(alpha = 0.45f) else extras.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isDone) cs.primary else extras.brassSoft,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${juz.juzNumber}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = if (isDone) Color.White else extras.brass
                                            )
                                        }
                                    }
                                    Column {
                                        Text("${juz.juzNumber}. Cüz", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                        Text(
                                            text = "${juz.startSurahNameTr} ${juz.startAyah}. ayetten • Sayfa ${juz.startPage}",
                                            fontSize = 11.5.sp,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = if (isDone) cs.primary else cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            QuranBrowseTab.HATIM -> {
                val doneCount = prefs.hatimCompletedJuz.size
                val ratio = doneCount / 30f
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surface,
                            border = BorderStroke(1.dp, extras.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Kişisel Hatim & Mukabele", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text("Her cüz tamamlandığında kutucuğa dokunun", fontSize = 11.5.sp, color = cs.onSurfaceVariant)
                                    }
                                    Text(
                                        text = "$doneCount / 30",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = cs.primary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape),
                                    color = cs.primary,
                                    trackColor = cs.primary.copy(alpha = 0.14f)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (doneCount == 30) "Maşallah! Hatim tamamlandı 🎉" else "Kalan: ${30 - doneCount} cüz (≈ ${(30 - doneCount) * 20} sayfa)",
                                        fontSize = 11.5.sp,
                                        color = extras.brass,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (doneCount > 0) {
                                        TextButton(
                                            onClick = { onUpdatePrefs(prefs.copy(hatimCompletedJuz = emptySet())) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Yeni Hatim", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 30 Cüz 5x6 interaktif grid
                    val rows = (1..30).toList().chunked(5)
                    itemsIndexed(rows) { _, rowNums ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (juzNum in rowNums) {
                                val done = juzNum in prefs.hatimCompletedJuz
                                Surface(
                                    onClick = {
                                        onHapticTick(false)
                                        val next = if (done) prefs.hatimCompletedJuz - juzNum else prefs.hatimCompletedJuz + juzNum
                                        onUpdatePrefs(prefs.copy(hatimCompletedJuz = next))
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (done) cs.primary else cs.surface,
                                    border = BorderStroke(1.dp, if (done) cs.primary else extras.border),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = "$juzNum. Cüz",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (done) Color.White else cs.onSurface
                                        )
                                        Text(
                                            text = if (done) "Okundu ✓" else "Bekliyor",
                                            fontSize = 9.5.sp,
                                            color = if (done) extras.heroAccent else cs.onSurfaceVariant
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
private fun QuranReaderView(
    title: String,
    subtitle: String,
    ayahs: List<QuranAyah>,
    initialAyahInSurah: Int,
    isJuzMode: Boolean,
    juzNumber: Int?,
    mushafFont: FontFamily,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val playback by StreamAudioPlayer.state.collectAsState()

    var showStyleControls by remember { mutableStateOf(false) }
    var extraMealsTarget by remember { mutableStateOf<QuranAyah?>(null) }
    var extraMealsLoading by remember { mutableStateOf(false) }
    var extraMealsList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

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

    LaunchedEffect(initialAyahInSurah, ayahs.size) {
        if (initialAyahInSurah > 1 && ayahs.isNotEmpty()) {
            val idx = ayahs.indexOfFirst { it.numberInSurah == initialAyahInSurah }
            if (idx > 0) listState.scrollToItem(idx)
        }
    }

    fun playFromIndex(index: Int) {
        if (index !in ayahs.indices) return
        val a = ayahs[index]
        val key = "quran_${a.globalNumber}"
        val url = QuranRepository.audioUrlForAyah(prefs.quranReciter, a.globalNumber)
        StreamAudioPlayer.playUrl(
            context = context,
            key = key,
            label = "${a.surahNameTr} ${a.numberInSurah}. Ayet • ${prefs.quranReciter.shortTr}",
            url = url,
            onCompleted = {
                if (index + 1 in ayahs.indices) {
                    scope.launch {
                        listState.animateScrollToItem(index + 1)
                        playFromIndex(index + 1)
                    }
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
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
                                text = title,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                fontSize = 11.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (playback.activeKey != null) StreamAudioPlayer.stop()
                                else playFromIndex(0)
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (playback.activeKey != null) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle,
                                contentDescription = "Sesli Dinle",
                                tint = cs.primary
                            )
                        }
                        IconButton(
                            onClick = { showStyleControls = !showStyleControls },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Okuma Ayarları",
                                tint = if (showStyleControls) cs.primary else primaryText
                            )
                        }
                    }
                }

                if (showStyleControls) {
                    HorizontalDivider(color = borderCol, modifier = Modifier.padding(vertical = 6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                        // Tema + Yazı Boyutu
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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

                        // Meal Seçici
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Meal:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = secondaryText)
                            MealSource.entries.forEach { ms ->
                                val sel = prefs.quranMealSource == ms
                                FilterChip(
                                    selected = sel,
                                    onClick = { onUpdatePrefs(prefs.copy(quranMealSource = ms)) },
                                    label = { Text(ms.shortTr, fontSize = 11.sp) }
                                )
                            }
                            FilterChip(
                                selected = prefs.quranShowTranslit,
                                onClick = { onUpdatePrefs(prefs.copy(quranShowTranslit = !prefs.quranShowTranslit)) },
                                label = { Text("Okunuş", fontSize = 11.sp) }
                            )
                        }

                        // Hafız Seçici
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Hafız:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = secondaryText)
                            QuranReciter.entries.forEach { rec ->
                                val sel = prefs.quranReciter == rec
                                FilterChip(
                                    selected = sel,
                                    onClick = { onUpdatePrefs(prefs.copy(quranReciter = rec)) },
                                    label = { Text(rec.shortTr, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Aktif Sesli Tilavet Şeridi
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
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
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

        // Ayet Listesi
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(ayahs, key = { _, a -> a.globalNumber }) { index, ayah ->
                val isPlayingThis = playback.activeKey == "quran_${ayah.globalNumber}"
                val isBookmarked = prefs.quranBookmarkSurah == ayah.surahNumber && prefs.quranBookmarkAyah == ayah.numberInSurah

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isPlayingThis) cs.primary.copy(alpha = 0.14f) else cardBg,
                    border = BorderStroke(
                        if (isPlayingThis || isBookmarked) 1.5.dp else 1.dp,
                        when {
                            isPlayingThis -> cs.primary
                            isBookmarked -> extras.brass
                            else -> borderCol
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Üst Ayet Başlık Satırı
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isBookmarked) extras.brass else cs.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "${ayah.surahNameTr} • ${ayah.numberInSurah}  (Cüz ${ayah.juz} • S.${ayah.page})",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isBookmarked) Color.White else cs.primary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        onHapticTick(false)
                                        if (isPlayingThis) StreamAudioPlayer.stop()
                                        else playFromIndex(index)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                        contentDescription = "Dinle",
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onHapticTick(true)
                                        onUpdatePrefs(
                                            prefs.copy(
                                                quranBookmarkSurah = ayah.surahNumber,
                                                quranBookmarkAyah = ayah.numberInSurah
                                            )
                                        )
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Ayraç",
                                        tint = if (isBookmarked) extras.brass else secondaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Arapça Mushaf Metni (Amiri Quran)
                        Text(
                            text = "${ayah.arabic} ﴿${toArabicDigits(ayah.numberInSurah)}﴾",
                            fontFamily = mushafFont,
                            fontSize = prefs.quranFontSizeSp.sp,
                            lineHeight = (prefs.quranFontSizeSp * 1.95f).sp,
                            color = primaryText,
                            textAlign = TextAlign.End,
                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // İsteğe Bağlı Latin Okunuş
                        if (prefs.quranShowTranslit && ayah.transliteration.isNotBlank()) {
                            Text(
                                text = ayah.transliteration,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = extras.brass
                            )
                        }

                        HorizontalDivider(color = borderCol.copy(alpha = 0.7f))

                        // Seçili Meal(ler)
                        when (prefs.quranMealSource) {
                            MealSource.DIYANET -> MealBlock("Diyanet İşleri", ayah.diyanet, primaryText, secondaryText)
                            MealSource.YAZIR -> MealBlock("Elmalılı Hamdi Yazır", ayah.yazir, primaryText, secondaryText)
                            MealSource.VAKFI -> MealBlock("Türkiye Diyanet Vakfı", ayah.vakfi, primaryText, secondaryText)
                            MealSource.ALL -> {
                                MealBlock("Diyanet İşleri", ayah.diyanet, primaryText, secondaryText)
                                MealBlock("Elmalılı Hamdi Yazır", ayah.yazir, primaryText, secondaryText)
                                MealBlock("Türkiye Diyanet Vakfı", ayah.vakfi, primaryText, secondaryText)
                            }
                        }

                        // Diğer Hocalar (Çevrimiçi Karşılaştırma)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    extraMealsTarget = ayah
                                    extraMealsLoading = true
                                    extraMealsList = emptyList()
                                    scope.launch {
                                        extraMealsList = withContext(Dispatchers.IO) {
                                            QuranRepository.fetchExtraMealsOnline(ayah.surahNumber, ayah.numberInSurah)
                                        }
                                        extraMealsLoading = false
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 30.dp)
                            ) {
                                Text("Diğer Hocalardan Mealler ▾", fontSize = 11.sp, color = cs.primary)
                            }
                        }
                    }
                }
            }

            if (isJuzMode && juzNumber != null) {
                item {
                    val done = juzNumber in prefs.hatimCompletedJuz
                    Button(
                        onClick = {
                            onHapticTick(true)
                            val next = if (done) prefs.hatimCompletedJuz - juzNumber else prefs.hatimCompletedJuz + juzNumber
                            onUpdatePrefs(prefs.copy(hatimCompletedJuz = next))
                        },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        Text(if (done) "$juzNumber. Cüz Hatimde Tamamlandı ✓" else "$juzNumber. Cüzü Okundu Olarak İşaretle")
                    }
                }
            }
        }
    }

    // Çevrimiçi Diğer Hocalar Meal Diyaloğu
    extraMealsTarget?.let { targetAyah ->
        AlertDialog(
            onDismissRequest = { extraMealsTarget = null },
            title = { Text("${targetAyah.surahNameTr} ${targetAyah.numberInSurah}. Ayet — Mealler", fontFamily = FontFamily.Serif, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MealBlock("Diyanet İşleri Başkanlığı", targetAyah.diyanet, cs.onSurface, cs.onSurfaceVariant)
                    MealBlock("Elmalılı Hamdi Yazır", targetAyah.yazir, cs.onSurface, cs.onSurfaceVariant)
                    MealBlock("Türkiye Diyanet Vakfı", targetAyah.vakfi, cs.onSurface, cs.onSurfaceVariant)
                    HorizontalDivider()
                    if (extraMealsLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Çevrimiçi mealler getiriliyor…", fontSize = 12.sp)
                        }
                    } else if (extraMealsList.isEmpty()) {
                        Text("Çevrimiçi ek mealler için internet bağlantısı gerekir.", fontSize = 11.5.sp, color = cs.onSurfaceVariant)
                    } else {
                        for ((author, txt) in extraMealsList) {
                            MealBlock(author, txt, cs.onSurface, cs.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { extraMealsTarget = null }) { Text("Kapat") }
            }
        )
    }
}

@Composable
private fun MealBlock(author: String, text: String, textColor: Color, subColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = author, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = subColor)
        Text(text = text, fontSize = 13.5.sp, lineHeight = 20.sp, color = textColor)
    }
}

private fun toArabicDigits(n: Int): String {
    val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return n.toString().map { c -> if (c in '0'..'9') digits[c - '0'] else c }.joinToString("")
}
