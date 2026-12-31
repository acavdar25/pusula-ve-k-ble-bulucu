package com.acavdar.mikat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private sealed class ReaderTarget {
    data class Surah(val surahNumber: Int, val jumpToAyah: Int = 1) : ReaderTarget()
    data class Juz(val juzNumber: Int, val hatimId: String? = null) : ReaderTarget()
    data class Page(val pageNumber: Int) : ReaderTarget()
}

private enum class QuranBrowseTab(val labelTr: String, val labelEn: String) {
    SURAHS("Sureler (114)", "Surahs (114)"),
    JUZ("Cüzler (30)", "Juz (30)"),
    HATIM("Hatim Takibi", "Khatm")
}

private data class MushafPageGroup(
    val pageNumber: Int,
    val juzNumber: Int,
    val ayahs: List<QuranAyah>
)

private data class SurahSegment(
    val surahNumber: Int,
    val surahNameTr: String,
    val surahNameAr: String,
    val ayahCount: Int,
    val startsSurah: Boolean,
    val ayahs: List<QuranAyah>
)

/**
 * Türkçe aksanlı harf (â/î/û/ş/ğ/ü/ö/ç/ı/İ) ve kesme işareti duyarsız arama normalleştirici.
 */
private fun normalizeTurkishSearch(input: String): String {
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
            '\'', '’', '‘', '-', ' ', 'ـ' -> { /* atla */ }
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

/**
 * İkra Namaz / Iqra Salah — Mealsiz (Mushaf Sayfası) & Mealli (3 Görünüm) Kur'an-ı Kerim Okuyucu,
 * Yan Yana Hafız & Meal Seçicileri ve Çoklu Hatim Takibi.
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
    val lang = prefs.appLanguage
    val keyboard = LocalSoftwareKeyboardController.current

    val mushafFont = remember { FontFamily(Font(R.font.amiri_quran)) }

    var surahs by remember { mutableStateOf<List<QuranSurah>>(emptyList()) }
    var juzList by remember { mutableStateOf<List<JuzInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    var browseTab by remember { mutableStateOf(QuranBrowseTab.SURAHS) }
    var searchQuery by remember { mutableStateOf("") }
    var juzGridMode by remember { mutableStateOf(true) }
    var activeTarget by remember { mutableStateOf<ReaderTarget?>(null) }

    // Sayfaya Git diyaloğu (1..604)
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var goToPageText by remember { mutableStateOf("") }

    // Çoklu Hatim / Mukabele durumu
    var selectedHatimId by remember { mutableStateOf<String?>(null) }
    var showCreateHatimDialog by remember { mutableStateOf(false) }
    var newHatimName by remember { mutableStateOf("") }
    var renamingHatim by remember { mutableStateOf<HatimList?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingHatim by remember { mutableStateOf<HatimList?>(null) }

    val hatimLists = remember(prefs.hatimLists) {
        prefs.hatimLists.ifEmpty {
            listOf(HatimList(id = "default", name = "Benim Hatmim", completedJuz = prefs.hatimCompletedJuz))
        }
    }

    fun updateHatimLists(updated: List<HatimList>) {
        val safe = updated.ifEmpty { listOf(HatimList(id = "default", name = "Benim Hatmim")) }
        onUpdatePrefs(
            prefs.copy(
                hatimLists = safe,
                hatimCompletedJuz = safe.first().completedJuz
            )
        )
    }

    LaunchedEffect(reloadKey) {
        loading = true
        loadError = null
        val result = withContext(Dispatchers.IO) {
            runCatching { QuranRepository.loadQuran(context) }
        }
        result.onSuccess { (s, j) ->
            surahs = s
            juzList = j
            if (s.isEmpty()) {
                loadError = "Kur'an verisi boş yüklendi. Lütfen tekrar deneyin."
            }
        }.onFailure { err ->
            loadError = "Kur'an verisi yüklenemedi: ${err.localizedMessage ?: "Bilinmeyen hata"}"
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
                Text(
                    IkraI18n.pick(lang, "Kur'an-ı Kerim hazırlanıyor…", "Loading Holy Qur'an…"),
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant
                )
            }
        }
        return
    }

    if (surahs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = cs.primary, modifier = Modifier.size(44.dp))
                Text(
                    text = loadError ?: "Kur'an verisi yüklenemedi.",
                    textAlign = TextAlign.Center,
                    color = cs.onSurface,
                    fontSize = 13.5.sp
                )
                Button(onClick = { reloadKey++ }) {
                    Text(IkraI18n.pick(lang, "Tekrar Dene", "Retry"))
                }
            }
        }
        return
    }

    val surahMap = remember(surahs) { surahs.associateBy { it.number } }

    val target = activeTarget
    if (target != null) {
        val title: String
        val subtitle: String
        val ayahs: List<QuranAyah>
        val jumpAyah: Int

        when (target) {
            is ReaderTarget.Surah -> {
                val s = surahMap[target.surahNumber] ?: surahs.firstOrNull()
                if (s == null) {
                    activeTarget = null
                    return
                }
                val firstPage = s.ayahs.firstOrNull()?.page ?: 1
                val lastPage = s.ayahs.lastOrNull()?.page ?: firstPage
                val pageSpan = if (firstPage == lastPage) "Sayfa $firstPage" else "Sayfa $firstPage–$lastPage"
                title = "${s.number}. ${s.nameTr} Suresi"
                subtitle = "${s.nameAr} • ${s.ayahCount} Ayet • $pageSpan"
                ayahs = s.ayahs
                jumpAyah = target.jumpToAyah.coerceIn(1, s.ayahs.size.coerceAtLeast(1))
            }
            is ReaderTarget.Juz -> {
                val jInfo = juzList.firstOrNull { it.juzNumber == target.juzNumber }
                title = "${target.juzNumber}. Cüz"
                subtitle = jInfo?.let { "${it.startSurahNameTr} ${it.startAyah}'ten • Sayfa ${it.startPage}" } ?: "Kur'an-ı Kerim"
                ayahs = remember(target.juzNumber, surahs) {
                    surahs.flatMap { it.ayahs }.filter { it.juz == target.juzNumber }
                }
                jumpAyah = 1
            }
            is ReaderTarget.Page -> {
                val safePage = target.pageNumber.coerceIn(1, 604)
                val pageAyahs = remember(safePage, surahs) {
                    QuranRepository.ayahsForPage(surahs, safePage)
                }
                val pageJuz = pageAyahs.firstOrNull()?.juz ?: 1
                val pageSurahs = pageAyahs.map { it.surahNameTr }.distinct().joinToString(" • ")
                title = "Mushaf • Sayfa $safePage"
                subtitle = "$pageJuz. Cüz • $pageSurahs"
                ayahs = pageAyahs
                jumpAyah = 1
            }
        }

        val targetHatim = (target as? ReaderTarget.Juz)?.hatimId?.let { id ->
            hatimLists.firstOrNull { it.id == id }
        } ?: hatimLists.first()

        QuranReaderView(
            title = title,
            subtitle = subtitle,
            ayahs = ayahs,
            surahMap = surahMap,
            initialAyahInSurah = jumpAyah,
            isJuzMode = target is ReaderTarget.Juz,
            juzNumber = (target as? ReaderTarget.Juz)?.juzNumber,
            isPageTarget = target is ReaderTarget.Page,
            currentPageTarget = (target as? ReaderTarget.Page)?.pageNumber,
            onNavigateToPage = { nextPage ->
                StreamAudioPlayer.stop()
                activeTarget = ReaderTarget.Page(nextPage.coerceIn(1, 604))
            },
            activeHatim = targetHatim,
            onToggleJuzInHatim = { juzNum ->
                val updated = hatimLists.map { h ->
                    if (h.id == targetHatim.id) {
                        val nextSet = if (juzNum in h.completedJuz) h.completedJuz - juzNum else h.completedJuz + juzNum
                        h.copy(completedJuz = nextSet)
                    } else h
                }
                updateHatimLists(updated)
            },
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

    // Dizin & Çoklu Hatim Görünümü
    val safeBookmarkSurahNum = prefs.quranBookmarkSurah.coerceIn(1, 114)
    val bookmarkedSurah = surahMap[safeBookmarkSurahNum] ?: surahs.first()
    val safeBookmarkAyah = prefs.quranBookmarkAyah.coerceIn(1, bookmarkedSurah.ayahCount.coerceAtLeast(1))
    val bookmarkedPage = bookmarkedSurah.ayahs.firstOrNull { it.numberInSurah == safeBookmarkAyah }?.page
        ?: bookmarkedSurah.ayahs.firstOrNull()?.page ?: 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // 1) MEALSİZ (MUSHAF) / MEALLİ KUR'AN ANA AYRIMI
        QuranReadModeSwitcher(
            selected = prefs.quranReadMode,
            lang = lang,
            onSelect = { mode ->
                onHapticTick(false)
                onUpdatePrefs(prefs.copy(quranReadMode = mode))
            }
        )

        // 2) Kaldığım Yer (Ayraç) + Mushaf Sayfasına Hızlı Geçiş Kartı
        Surface(
            onClick = {
                onHapticTick(false)
                if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
                    activeTarget = ReaderTarget.Surah(bookmarkedSurah.number, safeBookmarkAyah)
                } else {
                    activeTarget = ReaderTarget.Surah(bookmarkedSurah.number, safeBookmarkAyah)
                }
            },
            shape = RoundedCornerShape(16.dp),
            color = cs.primary,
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
                    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.18f), modifier = Modifier.size(36.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.heroAccent, modifier = Modifier.size(19.dp))
                        }
                    }
                    Column {
                        Text(
                            IkraI18n.pick(lang, "KALDIĞIM YER (AYRAÇ)", "BOOKMARK"),
                            fontSize = 9.5.sp,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = "${bookmarkedSurah.nameTr} • $safeBookmarkAyah. Ayet (S.$bookmarkedPage)",
                            fontFamily = FontFamily.Serif,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
                        Surface(
                            onClick = {
                                goToPageText = bookmarkedPage.toString()
                                showGoToPageDialog = true
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = IkraI18n.pick(lang, "Sayfa", "Page"),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Surface(shape = CircleShape, color = extras.heroAccent) {
                        Text(
                            text = IkraI18n.pick(lang, "Devam Et", "Resume"),
                            color = Color(0xFF1A221F),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 3) Sure / Cüz / Hatim Geçiş Çipleri
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuranBrowseTab.entries.forEach { tab ->
                val selected = browseTab == tab
                Surface(
                    onClick = {
                        browseTab = tab
                        if (tab != QuranBrowseTab.HATIM) selectedHatimId = null
                    },
                    shape = CircleShape,
                    color = if (selected) cs.primary else cs.surface,
                    border = BorderStroke(1.dp, if (selected) cs.primary else extras.border),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                        Text(
                            text = IkraI18n.pick(lang, tab.labelTr, tab.labelEn),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else cs.onSurface,
                            maxLines = 1,
                            softWrap = false,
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
                    placeholder = {
                        Text(
                            IkraI18n.pick(lang, "Sure ara (ör. Yasin, Fatiha, Kehf, 36)…", "Search Surah (e.g. Yasin, Kahf, 36)…"),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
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

                val filtered = remember(surahs, searchQuery) {
                    val raw = searchQuery.trim()
                    if (raw.isEmpty()) {
                        surahs
                    } else {
                        val normQ = normalizeTurkishSearch(raw)
                        val numQ = raw.toIntOrNull()
                        surahs.filter { s ->
                            (numQ != null && s.number == numQ) ||
                                s.number.toString().startsWith(raw) ||
                                normalizeTurkishSearch(s.nameTr).contains(normQ) ||
                                s.nameAr.contains(raw)
                        }
                    }
                }

                if (searchQuery.isNotBlank()) {
                    Text(
                        text = IkraI18n.pick(lang, "${filtered.size} sure bulundu", "${filtered.size} surahs found"),
                        fontSize = 11.5.sp,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                IkraI18n.pick(lang, "“$searchQuery” ile eşleşen sure bulunamadı.", "No surah matching \"$searchQuery\"."),
                                fontSize = 13.sp,
                                color = cs.onSurfaceVariant
                            )
                            TextButton(onClick = { searchQuery = "" }) {
                                Text(IkraI18n.pick(lang, "Aramayı Temizle", "Clear Search"))
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(filtered, key = { _, s -> s.number }) { _, surah ->
                            val startPage = surah.ayahs.firstOrNull()?.page ?: 1
                            Surface(
                                onClick = {
                                    keyboard?.hide()
                                    activeTarget = ReaderTarget.Surah(surah.number, 1)
                                },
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = surah.nameTr,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.5.sp,
                                                color = cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${surah.ayahCount} ayet • ${surah.startJuz}. Cüz • S.$startPage",
                                                fontSize = 11.sp,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = surah.nameAr,
                                        fontFamily = mushafFont,
                                        fontSize = 20.sp,
                                        color = extras.brass,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            QuranBrowseTab.JUZ -> {
                val primaryHatimDone = hatimLists.first().completedJuz
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = IkraI18n.pick(lang, "30 Cüz — Okumak istediğiniz cüze dokunun", "30 Juz — Tap any Juz to read"),
                        fontSize = 11.5.sp,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            onClick = { juzGridMode = true },
                            shape = RoundedCornerShape(10.dp),
                            color = if (juzGridMode) cs.primary else cs.surface,
                            border = BorderStroke(1.dp, if (juzGridMode) cs.primary else extras.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.GridView,
                                    contentDescription = "Döşeli",
                                    tint = if (juzGridMode) Color.White else cs.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    IkraI18n.pick(lang, "Döşeli", "Grid"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (juzGridMode) Color.White else cs.onSurface
                                )
                            }
                        }
                        Surface(
                            onClick = { juzGridMode = false },
                            shape = RoundedCornerShape(10.dp),
                            color = if (!juzGridMode) cs.primary else cs.surface,
                            border = BorderStroke(1.dp, if (!juzGridMode) cs.primary else extras.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.ViewList,
                                    contentDescription = "Sıralı",
                                    tint = if (!juzGridMode) Color.White else cs.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    IkraI18n.pick(lang, "Sıralı", "List"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!juzGridMode) Color.White else cs.onSurface
                                )
                            }
                        }
                    }
                }

                if (juzGridMode) {
                    val pairs = remember(juzList) { juzList.chunked(2) }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(pairs) { _, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (juz in rowItems) {
                                    val isDone = juz.juzNumber in primaryHatimDone
                                    Surface(
                                        onClick = { activeTarget = ReaderTarget.Juz(juz.juzNumber) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isDone) cs.primary.copy(alpha = 0.08f) else cs.surface,
                                        border = BorderStroke(1.dp, if (isDone) cs.primary.copy(alpha = 0.45f) else extras.border),
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 84.dp)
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
                                                    color = if (isDone) cs.primary else extras.brassSoft,
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = "${juz.juzNumber}",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp,
                                                            color = if (isDone) Color.White else extras.brass
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "S. ${juz.startPage}",
                                                    fontSize = 10.5.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = cs.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = "${juz.juzNumber}. Cüz",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = cs.onSurface
                                            )
                                            Text(
                                                text = "${juz.startSurahNameTr} ${juz.startAyah}",
                                                fontSize = 11.sp,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (rowItems.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(juzList, key = { _, j -> j.juzNumber }) { _, juz ->
                            val isDone = juz.juzNumber in primaryHatimDone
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
            }

            QuranBrowseTab.HATIM -> {
                val activeHatim = selectedHatimId?.let { id -> hatimLists.firstOrNull { it.id == id } }

                if (activeHatim == null) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = cs.surface,
                                border = BorderStroke(1.dp, extras.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            IkraI18n.pick(lang, "Hatim & Mukabele Listeleri", "Khatm & Mukabala Lists"),
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Text(
                                            IkraI18n.pick(
                                                lang,
                                                "Kişiye özel hatim listeleri ekleyin; cüz işaretlemek için listeye dokunun",
                                                "Create separate Khatm lists and tap a list to mark Juz progress"
                                            ),
                                            fontSize = 11.5.sp,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            newHatimName = ""
                                            showCreateHatimDialog = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 38.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(IkraI18n.pick(lang, "Yeni Hatim", "New"), fontSize = 12.sp, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }

                        items(hatimLists, key = { it.id }) { hatim ->
                            val doneCount = hatim.completedJuz.size
                            val pct = ((doneCount * 100) / 30).coerceIn(0, 100)
                            Surface(
                                onClick = {
                                    onHapticTick(false)
                                    selectedHatimId = hatim.id
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = cs.surface,
                                border = BorderStroke(
                                    if (doneCount == 30) 1.5.dp else 1.dp,
                                    if (doneCount == 30) cs.primary else extras.border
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (doneCount == 30) cs.primary else cs.primary.copy(alpha = 0.12f),
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = if (doneCount == 30) Icons.Rounded.Verified else Icons.Rounded.AutoStories,
                                                        contentDescription = null,
                                                        tint = if (doneCount == 30) Color.White else cs.primary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = hatim.name,
                                                    fontFamily = FontFamily.Serif,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (doneCount == 30) {
                                                        "Tamamlandı 🎉 (30 / 30 Cüz)"
                                                    } else {
                                                        "$doneCount / 30 Cüz • %$pct tamamlandı"
                                                    },
                                                    fontSize = 11.5.sp,
                                                    color = if (doneCount == 30) cs.primary else cs.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    renamingHatim = hatim
                                                    renameText = hatim.name
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Yeniden Adlandır", tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                            }
                                            if (hatimLists.size > 1) {
                                                IconButton(
                                                    onClick = { deletingHatim = hatim },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Sil", tint = cs.error, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant)
                                        }
                                    }

                                    LinearProgressIndicator(
                                        progress = { doneCount / 30f },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                        color = cs.primary,
                                        trackColor = cs.primary.copy(alpha = 0.14f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val doneCount = activeHatim.completedJuz.size
                    val ratio = doneCount / 30f

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = cs.surface,
                                border = BorderStroke(1.dp, extras.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            IconButton(
                                                onClick = { selectedHatimId = null },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Hatim Listeleri", tint = cs.primary)
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = activeHatim.name,
                                                    fontFamily = FontFamily.Serif,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = IkraI18n.pick(lang, "Cüz işaretlemek için kutuya dokunun", "Tap any Juz tile to toggle completed"),
                                                    fontSize = 11.sp,
                                                    color = cs.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = "$doneCount / 30",
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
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
                                            text = if (doneCount == 30) {
                                                "Maşallah! ${activeHatim.name} tamamlandı 🎉"
                                            } else {
                                                "Kalan: ${30 - doneCount} cüz (≈ ${(30 - doneCount) * 20} sayfa)"
                                            },
                                            fontSize = 11.5.sp,
                                            color = extras.brass,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (doneCount > 0) {
                                            TextButton(
                                                onClick = {
                                                    updateHatimLists(hatimLists.map {
                                                        if (it.id == activeHatim.id) it.copy(completedJuz = emptySet()) else it
                                                    })
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(IkraI18n.pick(lang, "Sıfırla", "Reset"), fontSize = 11.5.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val rows = (1..30).toList().chunked(3)
                        itemsIndexed(rows) { _, rowNums ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (juzNum in rowNums) {
                                    val done = juzNum in activeHatim.completedJuz
                                    val jInfo = juzList.firstOrNull { it.juzNumber == juzNum }
                                    Surface(
                                        onClick = {
                                            onHapticTick(false)
                                            val updated = hatimLists.map { h ->
                                                if (h.id == activeHatim.id) {
                                                    val nextSet = if (done) h.completedJuz - juzNum else h.completedJuz + juzNum
                                                    h.copy(completedJuz = nextSet)
                                                } else h
                                            }
                                            updateHatimLists(updated)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (done) cs.primary else cs.surface,
                                        border = BorderStroke(1.dp, if (done) cs.primary else extras.border),
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 82.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "$juzNum. Cüz",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (done) Color.White else cs.onSurface
                                            )
                                            Text(
                                                text = jInfo?.startSurahNameTr ?: "",
                                                fontSize = 10.sp,
                                                color = if (done) Color.White.copy(alpha = 0.85f) else cs.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = if (done) "Okundu ✓" else "İşaretle",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (done) extras.heroAccent else cs.primary
                                                )
                                                Surface(
                                                    onClick = {
                                                        activeTarget = ReaderTarget.Juz(juzNum, activeHatim.id)
                                                    },
                                                    shape = CircleShape,
                                                    color = if (done) Color.White.copy(alpha = 0.2f) else cs.primary.copy(alpha = 0.1f)
                                                ) {
                                                    Text(
                                                        text = "Oku",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (done) Color.White else cs.primary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
        }
    }

    // Sayfaya Git Diyaloğu (1..604)
    if (showGoToPageDialog) {
        GoToMushafPageDialog(
            initialText = goToPageText,
            lang = lang,
            onDismiss = { showGoToPageDialog = false },
            onConfirm = { p ->
                showGoToPageDialog = false
                activeTarget = ReaderTarget.Page(p)
            }
        )
    }

    // Yeni Hatim Listesi Ekleme Diyaloğu
    if (showCreateHatimDialog) {
        val suggestions = listOf("Ali'nin Hatimi", "Ahmet'in Hatimi", "Aile Hatmi", "Ramazan Mukabelesi")
        AlertDialog(
            onDismissRequest = { showCreateHatimDialog = false },
            title = {
                Text(
                    IkraI18n.pick(lang, "Yeni Hatim Listesi Oluştur", "Create New Khatm List"),
                    fontFamily = FontFamily.Serif,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newHatimName,
                        onValueChange = { newHatimName = it },
                        label = { Text(IkraI18n.pick(lang, "Hatim Adı", "List Name")) },
                        placeholder = { Text("Ör. Ali'nin Hatimi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        IkraI18n.pick(lang, "Hızlı öneriler:", "Quick presets:"),
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestions.forEach { preset ->
                            AssistChip(
                                onClick = { newHatimName = preset },
                                label = { Text(preset, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newHatimName.trim().ifBlank { "Hatim ${hatimLists.size + 1}" }
                        val created = HatimList(
                            id = "hatim_${UUID.randomUUID().toString().take(8)}",
                            name = trimmed,
                            completedJuz = emptySet()
                        )
                        updateHatimLists(hatimLists + created)
                        selectedHatimId = created.id
                        showCreateHatimDialog = false
                    }
                ) {
                    Text(IkraI18n.pick(lang, "Oluştur", "Create"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateHatimDialog = false }) {
                    Text(IkraI18n.pick(lang, "İptal", "Cancel"))
                }
            }
        )
    }

    renamingHatim?.let { targetHatim ->
        AlertDialog(
            onDismissRequest = { renamingHatim = null },
            title = { Text(IkraI18n.pick(lang, "Hatim Adını Düzenle", "Rename Khatm List"), fontFamily = FontFamily.Serif, fontSize = 17.sp) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotEmpty()) {
                            updateHatimLists(hatimLists.map {
                                if (it.id == targetHatim.id) it.copy(name = trimmed) else it
                            })
                        }
                        renamingHatim = null
                    }
                ) { Text(IkraI18n.pick(lang, "Kaydet", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = { renamingHatim = null }) { Text(IkraI18n.pick(lang, "İptal", "Cancel")) }
            }
        )
    }

    deletingHatim?.let { targetHatim ->
        AlertDialog(
            onDismissRequest = { deletingHatim = null },
            title = { Text(IkraI18n.pick(lang, "Hatim Listesini Sil", "Delete Khatm List"), fontFamily = FontFamily.Serif, fontSize = 17.sp) },
            text = {
                Text("“${targetHatim.name}” listesi ve içindeki cüz işaretleri silinsin mi?")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error),
                    onClick = {
                        val remaining = hatimLists.filterNot { it.id == targetHatim.id }
                        updateHatimLists(remaining)
                        if (selectedHatimId == targetHatim.id) selectedHatimId = null
                        deletingHatim = null
                    }
                ) { Text(IkraI18n.pick(lang, "Sil", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { deletingHatim = null }) { Text(IkraI18n.pick(lang, "Vazgeç", "Cancel")) }
            }
        )
    }
}

/**
 * Kur'an Ana Ekranı ve Okuyucu üstünde yer alan 2'li "Mealsiz (Mushaf) | Mealli Kur'an" seçici.
 */
@Composable
private fun QuranReadModeSwitcher(
    selected: QuranReadMode,
    lang: AppLanguage,
    compact: Boolean = false,
    onSelect: (QuranReadMode) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, extras.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            QuranReadMode.entries.forEach { mode ->
                val active = selected == mode
                Surface(
                    onClick = { onSelect(mode) },
                    shape = RoundedCornerShape(11.dp),
                    color = if (active) cs.primary else Color.Transparent,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = if (compact) 34.dp else 40.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (compact) 6.dp else 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (mode == QuranReadMode.MUSHAF) Icons.Rounded.MenuBook else Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = if (active) Color.White else cs.onSurfaceVariant,
                            modifier = Modifier.size(if (compact) 15.dp else 17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = IkraI18n.pick(lang, mode.titleTr, mode.titleEn),
                            fontSize = if (compact) 12.sp else 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) Color.White else cs.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Yan yana açılıp kapanan seçim kutusu (Hafız / Meal / Sayfa).
 */
@Composable
private fun CompactDropdownButton(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    expanded: Boolean,
    bgColor: Color,
    borderColor: Color,
    primaryText: Color,
    secondaryText: Color,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, if (expanded) accentColor else borderColor),
        modifier = modifier.defaultMinSize(minHeight = 40.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        fontSize = 9.5.sp,
                        color = secondaryText,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = value,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = secondaryText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun GoToMushafPageDialog(
    initialText: String,
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in 1..604

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                IkraI18n.pick(lang, "Mushaf Sayfasına Git", "Go to Mushaf Page"),
                fontFamily = FontFamily.Serif,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    IkraI18n.pick(lang, "1 ile 604 arasında bir sayfa numarası girin:", "Enter a Mushaf page number (1–604):"),
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { s -> text = s.filter { it.isDigit() }.take(3) },
                    placeholder = { Text("Ör. 440 (Yâsîn)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (valid && parsed != null) onConfirm(parsed) }),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("1 (Fâtiha)" to 1, "293 (Kehf)" to 293, "440 (Yâsîn)" to 440, "562 (Mülk)" to 562, "582 (Amme)" to 582).forEach { (lbl, pg) ->
                        AssistChip(onClick = { onConfirm(pg) }, label = { Text(lbl, fontSize = 11.sp) })
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = { parsed?.let(onConfirm) }) {
                Text(IkraI18n.pick(lang, "Aç", "Open"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(IkraI18n.pick(lang, "İptal", "Cancel"))
            }
        }
    )
}

@Composable
private fun QuranReaderView(
    title: String,
    subtitle: String,
    ayahs: List<QuranAyah>,
    surahMap: Map<Int, QuranSurah>,
    initialAyahInSurah: Int,
    isJuzMode: Boolean,
    juzNumber: Int?,
    isPageTarget: Boolean,
    currentPageTarget: Int?,
    onNavigateToPage: (Int) -> Unit,
    activeHatim: HatimList,
    onToggleJuzInHatim: (Int) -> Unit,
    mushafFont: FontFamily,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val lang = prefs.appLanguage
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val playback by StreamAudioPlayer.state.collectAsState()

    var showStyleControls by remember { mutableStateOf(false) }
    var reciterMenuExpanded by remember { mutableStateOf(false) }
    var mealMenuExpanded by remember { mutableStateOf(false) }
    var pageMenuExpanded by remember { mutableStateOf(false) }
    var showGoToPageDialog by remember { mutableStateOf(false) }

    // Mushaf veya Mushaf+Meal görünümünde dokunulan ayet
    var selectedAyahGlobal by remember { mutableStateOf<Int?>(null) }
    // Akıcı Meal görünümünde Arapçası açılan ayetler
    var expandedArabicGlobals by remember { mutableStateOf<Set<Int>>(emptySet()) }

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

    val mushafGold = if (prefs.quranThemeMode == QuranThemeMode.NIGHT) Color(0xFFD6B26E) else Color(0xFFA97C2E)
    val mushafFrameBg = when (prefs.quranThemeMode) {
        QuranThemeMode.PAPER -> Color(0xFFFFFFFF)
        QuranThemeMode.SEPIA -> Color(0xFFFFFAF0)
        QuranThemeMode.NIGHT -> Color(0xFF141D1B)
    }

    // Ayetleri gerçek Medine Mushaf sayfalarına göre grupla (1..604)
    val pageGroups = remember(ayahs) {
        val grouped = LinkedHashMap<Int, MutableList<QuranAyah>>()
        for (a in ayahs) {
            grouped.getOrPut(a.page) { ArrayList() }.add(a)
        }
        grouped.entries.map { (pg, list) ->
            MushafPageGroup(
                pageNumber = pg,
                juzNumber = list.first().juz,
                ayahs = list
            )
        }
    }

    val ayahIndexByGlobal = remember(ayahs) {
        ayahs.withIndex().associate { it.value.globalNumber to it.index }
    }

    val pageIndexByGlobal = remember(pageGroups) {
        val map = HashMap<Int, Int>()
        pageGroups.forEachIndexed { pIdx, pg ->
            pg.ayahs.forEach { a -> map[a.globalNumber] = pIdx }
        }
        map
    }

    val usesPageGroups = prefs.quranReadMode == QuranReadMode.MUSHAF ||
        (prefs.quranReadMode == QuranReadMode.MEALLI && prefs.quranMealLayout == MealLayoutMode.PAGE_SPLIT)

    LaunchedEffect(initialAyahInSurah, ayahs.size, usesPageGroups) {
        if (initialAyahInSurah > 1 && ayahs.isNotEmpty()) {
            val targetAyah = ayahs.firstOrNull { it.numberInSurah == initialAyahInSurah }
            if (targetAyah != null) {
                val targetScrollIdx = if (usesPageGroups) {
                    pageIndexByGlobal[targetAyah.globalNumber] ?: 0
                } else {
                    ayahIndexByGlobal[targetAyah.globalNumber] ?: 0
                }
                if (targetScrollIdx >= 0) {
                    runCatching { listState.scrollToItem(targetScrollIdx) }
                }
            }
        }
    }

    fun playFromIndex(index: Int, reciterOverride: QuranReciter? = null) {
        if (index !in ayahs.indices) return
        val reciter = reciterOverride ?: prefs.quranReciter
        val a = ayahs[index]
        val key = "quran_${a.globalNumber}"
        val url = QuranRepository.audioUrlForAyah(reciter, a.globalNumber)
        StreamAudioPlayer.playUrl(
            context = context,
            key = key,
            label = "${a.surahNameTr} ${a.numberInSurah}. Ayet • ${reciter.shortTr}",
            url = url,
            onCompleted = {
                if (index + 1 in ayahs.indices) {
                    scope.launch {
                        val nextAyah = ayahs[index + 1]
                        val scrollIdx = if (usesPageGroups) {
                            pageIndexByGlobal[nextAyah.globalNumber]
                        } else {
                            index + 1
                        }
                        if (scrollIdx != null) {
                            runCatching { listState.animateScrollToItem(scrollIdx) }
                        }
                        playFromIndex(index + 1, reciter)
                    }
                }
            }
        )
    }

    fun openExtraMeals(ayah: QuranAyah) {
        extraMealsTarget = ayah
        extraMealsLoading = true
        extraMealsList = emptyList()
        scope.launch {
            extraMealsList = withContext(Dispatchers.IO) {
                QuranRepository.fetchExtraMealsOnline(ayah.surahNumber, ayah.numberInSurah)
            }
            extraMealsLoading = false
        }
    }

    val selectedAyah = selectedAyahGlobal?.let { g -> ayahs.firstOrNull { it.globalNumber == g } }
    val activePlayingGlobal = playback.activeKey?.removePrefix("quran_")?.toIntOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        // ÜST OKUYUCU BARI
        Surface(color = cardBg, border = BorderStroke(1.dp, borderCol)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Satır 1: Geri • Başlık • Oynat • Yazı/Tema Ayarı
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Geri", tint = primaryText)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                fontSize = 10.5.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (playback.activeKey != null) StreamAudioPlayer.stop()
                                else {
                                    val startIdx = selectedAyahGlobal?.let { ayahIndexByGlobal[it] } ?: 0
                                    playFromIndex(startIdx)
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (playback.activeKey != null) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle,
                                contentDescription = "Sesli Dinle",
                                tint = cs.primary
                            )
                        }
                        IconButton(
                            onClick = { showStyleControls = !showStyleControls },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FormatSize,
                                contentDescription = "Yazı ve Tema Ayarları",
                                tint = if (showStyleControls) cs.primary else primaryText
                            )
                        }
                    }
                }

                // Satır 2: Mealsiz (Mushaf) / Mealli Kur'an Anlık Geçişi
                QuranReadModeSwitcher(
                    selected = prefs.quranReadMode,
                    lang = lang,
                    compact = true,
                    onSelect = { mode ->
                        onHapticTick(false)
                        selectedAyahGlobal = null
                        onUpdatePrefs(prefs.copy(quranReadMode = mode))
                    }
                )

                // Satır 3: YAN YANA AÇILIP KAPANAN SEÇİM KUTULARI
                // Mealli modda: [ Hafız ▾ ]  [ Meal ▾ ]
                // Mealsiz (Mushaf) modda: [ Hafız ▾ ]  [ Sayfa ▾ ] (Meal hiç gösterilmez!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Sol Kutu: Hafız Seçimi (Açılır/Kapanır Dropdown)
                    Box(modifier = Modifier.weight(1f)) {
                        CompactDropdownButton(
                            label = IkraI18n.pick(lang, "Hafız", "Reciter"),
                            value = prefs.quranReciter.shortTr,
                            icon = Icons.Rounded.RecordVoiceOver,
                            expanded = reciterMenuExpanded,
                            bgColor = pageBg,
                            borderColor = borderCol,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            accentColor = cs.primary,
                            onClick = { reciterMenuExpanded = !reciterMenuExpanded },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(
                            expanded = reciterMenuExpanded,
                            onDismissRequest = { reciterMenuExpanded = false }
                        ) {
                            QuranReciter.entries.forEach { rec ->
                                val isSel = prefs.quranReciter == rec
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = rec.titleTr,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSel) cs.primary else cs.onSurface,
                                            fontSize = 13.sp
                                        )
                                    },
                                    trailingIcon = {
                                        if (isSel) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                        }
                                    },
                                    onClick = {
                                        reciterMenuExpanded = false
                                        onHapticTick(false)
                                        onUpdatePrefs(prefs.copy(quranReciter = rec))
                                        val playingIdx = activePlayingGlobal?.let { ayahIndexByGlobal[it] }
                                        if (playingIdx != null) {
                                            playFromIndex(playingIdx, rec)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Sağ Kutu: Mealli modda "Meal Seçimi", Mealsiz Mushaf modda "Sayfa Seçimi"
                    if (prefs.quranReadMode == QuranReadMode.MEALLI) {
                        Box(modifier = Modifier.weight(1f)) {
                            CompactDropdownButton(
                                label = IkraI18n.pick(lang, "Meal", "Translation"),
                                value = prefs.quranMealSource.shortTr,
                                icon = Icons.Rounded.Translate,
                                expanded = mealMenuExpanded,
                                bgColor = pageBg,
                                borderColor = borderCol,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                accentColor = extras.brass,
                                onClick = { mealMenuExpanded = !mealMenuExpanded },
                                modifier = Modifier.fillMaxWidth()
                            )
                            DropdownMenu(
                                expanded = mealMenuExpanded,
                                onDismissRequest = { mealMenuExpanded = false }
                            ) {
                                MealSource.entries.forEach { ms ->
                                    val isSel = prefs.quranMealSource == ms
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = ms.titleTr,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSel) cs.primary else cs.onSurface,
                                                fontSize = 13.sp
                                            )
                                        },
                                        trailingIcon = {
                                            if (isSel) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                            }
                                        },
                                        onClick = {
                                            mealMenuExpanded = false
                                            onHapticTick(false)
                                            onUpdatePrefs(prefs.copy(quranMealSource = ms))
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        // Mealsiz (Mushaf) modunda sağ kutu: Sayfa Seçimi / Sayfaya Git
                        val firstVisiblePage = pageGroups.getOrNull(listState.firstVisibleItemIndex)?.pageNumber
                            ?: pageGroups.firstOrNull()?.pageNumber ?: 1
                        Box(modifier = Modifier.weight(1f)) {
                            CompactDropdownButton(
                                label = IkraI18n.pick(lang, "Mushaf Sayfası", "Mushaf Page"),
                                value = "Sayfa $firstVisiblePage / 604",
                                icon = Icons.Rounded.AutoStories,
                                expanded = pageMenuExpanded,
                                bgColor = pageBg,
                                borderColor = borderCol,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                accentColor = mushafGold,
                                onClick = { pageMenuExpanded = !pageMenuExpanded },
                                modifier = Modifier.fillMaxWidth()
                            )
                            DropdownMenu(
                                expanded = pageMenuExpanded,
                                onDismissRequest = { pageMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            IkraI18n.pick(lang, "Herhangi bir sayfaya git (1–604)…", "Jump to any page (1–604)…"),
                                            fontWeight = FontWeight.Bold,
                                            color = cs.primary,
                                            fontSize = 13.sp
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.Pin, contentDescription = null, tint = cs.primary, modifier = Modifier.size(17.dp)) },
                                    onClick = {
                                        pageMenuExpanded = false
                                        showGoToPageDialog = true
                                    }
                                )
                                if (pageGroups.size > 1) {
                                    HorizontalDivider()
                                    pageGroups.forEachIndexed { pIdx, pg ->
                                        val isCur = pg.pageNumber == firstVisiblePage
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Sayfa ${pg.pageNumber} • ${pg.ayahs.first().surahNameTr}",
                                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isCur) cs.primary else cs.onSurface,
                                                    fontSize = 12.5.sp
                                                )
                                            },
                                            onClick = {
                                                pageMenuExpanded = false
                                                scope.launch { listState.animateScrollToItem(pIdx) }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Satır 4 (Yalnızca MEALLİ Modda): Meal Görünüm Seçenekleri (Ayet Bazında | Mushaf + Meal | Akıcı Meal)
                if (prefs.quranReadMode == QuranReadMode.MEALLI) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        MealLayoutMode.entries.forEach { layout ->
                            val isSel = prefs.quranMealLayout == layout
                            Surface(
                                onClick = {
                                    onHapticTick(false)
                                    selectedAyahGlobal = null
                                    onUpdatePrefs(prefs.copy(quranMealLayout = layout))
                                },
                                shape = CircleShape,
                                color = if (isSel) cs.primary.copy(alpha = 0.14f) else pageBg,
                                border = BorderStroke(1.dp, if (isSel) cs.primary else borderCol),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 30.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = IkraI18n.pick(lang, layout.shortTr, layout.titleEn),
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) cs.primary else secondaryText,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Yazı Boyutu, Tema ve (Mealli modda) Latin Okunuş Ayar Paneli
                if (showStyleControls) {
                    HorizontalDivider(color = borderCol, modifier = Modifier.padding(top = 2.dp))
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
                            ) { Text("A-", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primaryText) }
                            Text("${prefs.quranFontSizeSp}", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, color = primaryText)
                            OutlinedIconButton(
                                onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp + 2).coerceAtMost(36))) },
                                modifier = Modifier.size(30.dp)
                            ) { Text("A+", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primaryText) }
                        }
                    }

                    if (prefs.quranReadMode == QuranReadMode.MEALLI) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                IkraI18n.pick(lang, "Latin Harfli Okunuş Göster", "Show Transliteration"),
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                            Switch(
                                checked = prefs.quranShowTranslit,
                                onCheckedChange = { onUpdatePrefs(prefs.copy(quranShowTranslit = it)) }
                            )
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

        // ANA OKUMA ALANI
        when {
            // =====================================================================
            // MOD 1: MEALSİZ (MUSHAF SAYFASI) — Sadece Kur'an Sayfası, Meal Yok!
            // =====================================================================
            prefs.quranReadMode == QuranReadMode.MUSHAF -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(pageGroups, key = { _, pg -> pg.pageNumber }) { _, pg ->
                        MushafPageFrame(
                            pageGroup = pg,
                            surahMap = surahMap,
                            mushafFont = mushafFont,
                            fontSizeSp = prefs.quranFontSizeSp,
                            frameBg = mushafFrameBg,
                            goldColor = mushafGold,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            highlightColor = cs.primary.copy(alpha = 0.22f),
                            selectedAyahGlobal = selectedAyahGlobal,
                            playingAyahGlobal = activePlayingGlobal,
                            bookmarkedSurah = prefs.quranBookmarkSurah,
                            bookmarkedAyah = prefs.quranBookmarkAyah,
                            onTapAyah = { globalNum ->
                                onHapticTick(false)
                                selectedAyahGlobal = if (selectedAyahGlobal == globalNum) null else globalNum
                            },
                            onBookmarkPage = { firstAyah ->
                                onHapticTick(true)
                                onUpdatePrefs(
                                    prefs.copy(
                                        quranBookmarkSurah = firstAyah.surahNumber,
                                        quranBookmarkAyah = firstAyah.numberInSurah
                                    )
                                )
                            }
                        )
                    }

                    if (isPageTarget && currentPageTarget != null) {
                        item {
                            MushafPageNavBar(
                                currentPage = currentPageTarget,
                                lang = lang,
                                onNavigate = onNavigateToPage
                            )
                        }
                    }

                    if (isJuzMode && juzNumber != null) {
                        item {
                            HatimMarkButton(
                                juzNumber = juzNumber,
                                activeHatim = activeHatim,
                                onToggle = {
                                    onHapticTick(true)
                                    onToggleJuzInHatim(juzNumber)
                                }
                            )
                        }
                    }
                }
            }

            // =====================================================================
            // MOD 2A: MEALLİ -> MUSHAF + MEAL (Üstte Kur'an Sayfası, Altta Sayfa Meali)
            // =====================================================================
            prefs.quranMealLayout == MealLayoutMode.PAGE_SPLIT -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(pageGroups, key = { _, pg -> pg.pageNumber }) { _, pg ->
                        MushafWithPageMealCard(
                            pageGroup = pg,
                            surahMap = surahMap,
                            mealSource = prefs.quranMealSource,
                            showTranslit = prefs.quranShowTranslit,
                            mushafFont = mushafFont,
                            fontSizeSp = prefs.quranFontSizeSp,
                            frameBg = mushafFrameBg,
                            cardBg = cardBg,
                            goldColor = mushafGold,
                            borderCol = borderCol,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            accentColor = cs.primary,
                            selectedAyahGlobal = selectedAyahGlobal,
                            playingAyahGlobal = activePlayingGlobal,
                            bookmarkedSurah = prefs.quranBookmarkSurah,
                            bookmarkedAyah = prefs.quranBookmarkAyah,
                            onTapAyah = { globalNum ->
                                onHapticTick(false)
                                selectedAyahGlobal = if (selectedAyahGlobal == globalNum) null else globalNum
                            },
                            onBookmarkAyah = { ayah ->
                                onHapticTick(true)
                                onUpdatePrefs(
                                    prefs.copy(
                                        quranBookmarkSurah = ayah.surahNumber,
                                        quranBookmarkAyah = ayah.numberInSurah
                                    )
                                )
                            },
                            onPlayAyah = { ayah ->
                                ayahIndexByGlobal[ayah.globalNumber]?.let { playFromIndex(it) }
                            },
                            onCompareMeals = { openExtraMeals(it) }
                        )
                    }

                    if (isPageTarget && currentPageTarget != null) {
                        item {
                            MushafPageNavBar(
                                currentPage = currentPageTarget,
                                lang = lang,
                                onNavigate = onNavigateToPage
                            )
                        }
                    }

                    if (isJuzMode && juzNumber != null) {
                        item {
                            HatimMarkButton(
                                juzNumber = juzNumber,
                                activeHatim = activeHatim,
                                onToggle = {
                                    onHapticTick(true)
                                    onToggleJuzInHatim(juzNumber)
                                }
                            )
                        }
                    }
                }
            }

            // =====================================================================
            // MOD 2B: MEALLİ -> AKICI MEAL (Kitap Gibi Sadece Türkçe Meal, Dokununca Arapça)
            // =====================================================================
            prefs.quranMealLayout == MealLayoutMode.MEAL_ONLY -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(ayahs, key = { _, a -> a.globalNumber }) { index, ayah ->
                        val isPlayingThis = playback.activeKey == "quran_${ayah.globalNumber}"
                        val isBookmarked = prefs.quranBookmarkSurah == ayah.surahNumber && prefs.quranBookmarkAyah == ayah.numberInSurah
                        val showArabic = ayah.globalNumber in expandedArabicGlobals

                        if (ayah.numberInSurah == 1) {
                            val sInfo = surahMap[ayah.surahNumber]
                            SurahBannerHeader(
                                surahNumber = ayah.surahNumber,
                                nameTr = ayah.surahNameTr,
                                nameAr = sInfo?.nameAr ?: "",
                                ayahCount = sInfo?.ayahCount ?: 0,
                                mushafFont = mushafFont,
                                goldColor = mushafGold,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        Surface(
                            onClick = {
                                onHapticTick(false)
                                expandedArabicGlobals = if (showArabic) {
                                    expandedArabicGlobals - ayah.globalNumber
                                } else {
                                    expandedArabicGlobals + ayah.globalNumber
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isPlayingThis) cs.primary.copy(alpha = 0.12f) else cardBg,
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
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isBookmarked) extras.brass else cs.primary.copy(alpha = 0.12f),
                                        modifier = Modifier.padding(top = 2.dp).defaultMinSize(minWidth = 28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                                            Text(
                                                text = "${ayah.numberInSurah}",
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isBookmarked) Color.White else cs.primary
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        SelectedMealContent(
                                            mealSource = prefs.quranMealSource,
                                            ayah = ayah,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            showSingleLabel = false
                                        )
                                        if (prefs.quranShowTranslit && ayah.transliteration.isNotBlank()) {
                                            Text(
                                                text = ayah.transliteration,
                                                fontSize = 12.sp,
                                                lineHeight = 17.sp,
                                                color = extras.brass
                                            )
                                        }
                                    }
                                }

                                if (showArabic) {
                                    HorizontalDivider(color = borderCol.copy(alpha = 0.7f))
                                    val (_, cleanArabic) = QuranRepository.stripLeadingBismillah(ayah.surahNumber, ayah.numberInSurah, ayah.arabic)
                                    Text(
                                        text = "$cleanArabic ﴿${toArabicDigits(ayah.numberInSurah)}﴾",
                                        fontFamily = mushafFont,
                                        fontSize = prefs.quranFontSizeSp.sp,
                                        lineHeight = (prefs.quranFontSizeSp * 1.9f).sp,
                                        color = primaryText,
                                        textAlign = TextAlign.End,
                                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            AssistChip(
                                                onClick = {
                                                    if (isPlayingThis) StreamAudioPlayer.stop()
                                                    else playFromIndex(index)
                                                },
                                                label = { Text(if (isPlayingThis) "Durdur" else "Dinle", fontSize = 11.sp) },
                                                leadingIcon = {
                                                    Icon(
                                                        if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            )
                                            AssistChip(
                                                onClick = {
                                                    onHapticTick(true)
                                                    onUpdatePrefs(
                                                        prefs.copy(
                                                            quranBookmarkSurah = ayah.surahNumber,
                                                            quranBookmarkAyah = ayah.numberInSurah
                                                        )
                                                    )
                                                },
                                                label = { Text(if (isBookmarked) "Ayraç ✓" else "Ayraç", fontSize = 11.sp) },
                                                leadingIcon = {
                                                    Icon(
                                                        if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            )
                                        }
                                        TextButton(
                                            onClick = { openExtraMeals(ayah) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                        ) {
                                            Text("Diğer Hocalar ▾", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isPageTarget && currentPageTarget != null) {
                        item {
                            MushafPageNavBar(
                                currentPage = currentPageTarget,
                                lang = lang,
                                onNavigate = onNavigateToPage
                            )
                        }
                    }

                    if (isJuzMode && juzNumber != null) {
                        item {
                            HatimMarkButton(
                                juzNumber = juzNumber,
                                activeHatim = activeHatim,
                                onToggle = {
                                    onHapticTick(true)
                                    onToggleJuzInHatim(juzNumber)
                                }
                            )
                        }
                    }
                }
            }

            // =====================================================================
            // MOD 2C: MEALLİ -> AYET BAZINDA (Her Ayet Altında Kendi Meali)
            // =====================================================================
            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(ayahs, key = { _, a -> a.globalNumber }) { index, ayah ->
                        val isPlayingThis = playback.activeKey == "quran_${ayah.globalNumber}"
                        val isBookmarked = prefs.quranBookmarkSurah == ayah.surahNumber && prefs.quranBookmarkAyah == ayah.numberInSurah
                        val (hasBism, cleanArabic) = QuranRepository.stripLeadingBismillah(ayah.surahNumber, ayah.numberInSurah, ayah.arabic)

                        if (ayah.numberInSurah == 1) {
                            val sInfo = surahMap[ayah.surahNumber]
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                                SurahBannerHeader(
                                    surahNumber = ayah.surahNumber,
                                    nameTr = ayah.surahNameTr,
                                    nameAr = sInfo?.nameAr ?: "",
                                    ayahCount = sInfo?.ayahCount ?: 0,
                                    mushafFont = mushafFont,
                                    goldColor = mushafGold,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                )
                                if (hasBism) {
                                    Text(
                                        text = QuranRepository.BISMILLAH_DISPLAY,
                                        fontFamily = mushafFont,
                                        fontSize = (prefs.quranFontSizeSp - 1).coerceAtLeast(18).sp,
                                        color = mushafGold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }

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

                                Text(
                                    text = "$cleanArabic ﴿${toArabicDigits(ayah.numberInSurah)}﴾",
                                    fontFamily = mushafFont,
                                    fontSize = prefs.quranFontSizeSp.sp,
                                    lineHeight = (prefs.quranFontSizeSp * 1.95f).sp,
                                    color = primaryText,
                                    textAlign = TextAlign.End,
                                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (prefs.quranShowTranslit && ayah.transliteration.isNotBlank()) {
                                    Text(
                                        text = ayah.transliteration,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        color = extras.brass
                                    )
                                }

                                HorizontalDivider(color = borderCol.copy(alpha = 0.7f))

                                SelectedMealContent(
                                    mealSource = prefs.quranMealSource,
                                    ayah = ayah,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    showSingleLabel = true
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { openExtraMeals(ayah) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 30.dp)
                                    ) {
                                        Text("Diğer Hocalardan Mealler ▾", fontSize = 11.sp, color = cs.primary)
                                    }
                                }
                            }
                        }
                    }

                    if (isPageTarget && currentPageTarget != null) {
                        item {
                            MushafPageNavBar(
                                currentPage = currentPageTarget,
                                lang = lang,
                                onNavigate = onNavigateToPage
                            )
                        }
                    }

                    if (isJuzMode && juzNumber != null) {
                        item {
                            HatimMarkButton(
                                juzNumber = juzNumber,
                                activeHatim = activeHatim,
                                onToggle = {
                                    onHapticTick(true)
                                    onToggleJuzInHatim(juzNumber)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Mushaf modunda bir ayete dokunulduğunda altta çıkan zarif eylem çubuğu (sayfa temiz kalır)
        if (prefs.quranReadMode == QuranReadMode.MUSHAF && selectedAyah != null) {
            val isBm = prefs.quranBookmarkSurah == selectedAyah.surahNumber && prefs.quranBookmarkAyah == selectedAyah.numberInSurah
            val isPlayingSel = playback.activeKey == "quran_${selectedAyah.globalNumber}"
            Surface(
                color = cardBg,
                border = BorderStroke(1.dp, mushafGold.copy(alpha = 0.55f)),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedAyah.surahNameTr} • ${selectedAyah.numberInSurah}. Ayet",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = primaryText
                        )
                        Text(
                            text = "${selectedAyah.juz}. Cüz • Sayfa ${selectedAyah.page}",
                            fontSize = 10.5.sp,
                            color = secondaryText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = {
                                onHapticTick(false)
                                if (isPlayingSel) StreamAudioPlayer.stop()
                                else ayahIndexByGlobal[selectedAyah.globalNumber]?.let { playFromIndex(it) }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 34.dp)
                        ) {
                            Icon(
                                if (isPlayingSel) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPlayingSel) "Durdur" else "Dinle", fontSize = 11.5.sp)
                        }
                        FilledTonalButton(
                            onClick = {
                                onHapticTick(true)
                                onUpdatePrefs(
                                    prefs.copy(
                                        quranBookmarkSurah = selectedAyah.surahNumber,
                                        quranBookmarkAyah = selectedAyah.numberInSurah
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 34.dp)
                        ) {
                            Icon(
                                if (isBm) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isBm) "Ayraç ✓" else "Ayraç", fontSize = 11.5.sp)
                        }
                        IconButton(
                            onClick = { selectedAyahGlobal = null },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Kapat", tint = secondaryText, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showGoToPageDialog) {
        GoToMushafPageDialog(
            initialText = (currentPageTarget ?: pageGroups.firstOrNull()?.pageNumber ?: 1).toString(),
            lang = lang,
            onDismiss = { showGoToPageDialog = false },
            onConfirm = { pg ->
                showGoToPageDialog = false
                onNavigateToPage(pg)
            }
        )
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

/**
 * Gerçek Medine Mushafı düzeninde çift çerçeveli, kesintisiz Arapça Kur'an Sayfası (Mealsiz).
 */
@Composable
private fun MushafPageFrame(
    pageGroup: MushafPageGroup,
    surahMap: Map<Int, QuranSurah>,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    frameBg: Color,
    goldColor: Color,
    primaryText: Color,
    secondaryText: Color,
    highlightColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    bookmarkedSurah: Int,
    bookmarkedAyah: Int,
    onTapAyah: (Int) -> Unit,
    onBookmarkPage: (QuranAyah) -> Unit
) {
    val segments = remember(pageGroup.ayahs) { buildSurahSegments(pageGroup.ayahs, surahMap) }
    val firstAyah = pageGroup.ayahs.first()
    val hasBookmarkOnPage = pageGroup.ayahs.any { it.surahNumber == bookmarkedSurah && it.numberInSurah == bookmarkedAyah }
    val pageSurahLabel = segments.map { it.surahNameTr }.distinct().joinToString(" • ")

    // Dış Altın Mushaf Çerçevesi
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = frameBg,
        border = BorderStroke(1.5.dp, goldColor.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        // İç Zarif Çerçeve
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            border = BorderStroke(0.75.dp, goldColor.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth().padding(5.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Mushaf Üst Başlığı: Cüz | Sayfa | Sure Adı + Ayraç
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${pageGroup.juzNumber}. Cüz",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = goldColor
                    )
                    Surface(
                        shape = CircleShape,
                        color = goldColor.copy(alpha = 0.13f),
                        border = BorderStroke(0.75.dp, goldColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "Sayfa ${pageGroup.pageNumber}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = goldColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = pageSurahLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 115.dp)
                        )
                        IconButton(
                            onClick = { onBookmarkPage(firstAyah) },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = if (hasBookmarkOnPage) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Sayfaya Ayraç Koy",
                                tint = if (hasBookmarkOnPage) goldColor else secondaryText.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = goldColor.copy(alpha = 0.28f))

                // Mushaf İçeriği (Sure başlıkları + Besmele + kesintisiz Arapça metin)
                MushafArabicSegmentsContent(
                    segments = segments,
                    mushafFont = mushafFont,
                    fontSizeSp = fontSizeSp,
                    goldColor = goldColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    highlightColor = highlightColor,
                    selectedAyahGlobal = selectedAyahGlobal,
                    playingAyahGlobal = playingAyahGlobal,
                    bookmarkedSurah = bookmarkedSurah,
                    bookmarkedAyah = bookmarkedAyah,
                    onTapAyah = onTapAyah
                )

                // Alt Sayfa Numarası Rozeti (Geleneksel Mushaf Alt Süsü)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "❁  ${toArabicDigits(pageGroup.pageNumber)}  ❁",
                        fontSize = 13.sp,
                        color = goldColor.copy(alpha = 0.85f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Mealli -> "Mushaf + Meal" (Üstte kesintisiz Kur'an Sayfası, Altta o sayfanın bütünlüklü meali).
 */
@Composable
private fun MushafWithPageMealCard(
    pageGroup: MushafPageGroup,
    surahMap: Map<Int, QuranSurah>,
    mealSource: MealSource,
    showTranslit: Boolean,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    frameBg: Color,
    cardBg: Color,
    goldColor: Color,
    borderCol: Color,
    primaryText: Color,
    secondaryText: Color,
    accentColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    bookmarkedSurah: Int,
    bookmarkedAyah: Int,
    onTapAyah: (Int) -> Unit,
    onBookmarkAyah: (QuranAyah) -> Unit,
    onPlayAyah: (QuranAyah) -> Unit,
    onCompareMeals: (QuranAyah) -> Unit
) {
    val segments = remember(pageGroup.ayahs) { buildSurahSegments(pageGroup.ayahs, surahMap) }
    val pageSurahLabel = segments.map { it.surahNameTr }.distinct().joinToString(" • ")

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = frameBg,
        border = BorderStroke(1.2.dp, goldColor.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1) ÜST BÖLÜM: MUSHAF SAYFASI
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${pageGroup.juzNumber}. Cüz • $pageSurahLabel",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = goldColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = goldColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "Sayfa ${pageGroup.pageNumber}",
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = goldColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                        )
                    }
                }

                MushafArabicSegmentsContent(
                    segments = segments,
                    mushafFont = mushafFont,
                    fontSizeSp = fontSizeSp,
                    goldColor = goldColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    highlightColor = accentColor.copy(alpha = 0.22f),
                    selectedAyahGlobal = selectedAyahGlobal,
                    playingAyahGlobal = playingAyahGlobal,
                    bookmarkedSurah = bookmarkedSurah,
                    bookmarkedAyah = bookmarkedAyah,
                    onTapAyah = onTapAyah
                )
            }

            // 2) ORTA AYIRICI ŞERİT
            Surface(
                color = goldColor.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "✦ Sayfa ${pageGroup.pageNumber} Meali • ${mealSource.shortTr}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = goldColor
                    )
                    Text(
                        text = "Ayete dokunun",
                        fontSize = 10.sp,
                        color = secondaryText
                    )
                }
            }

            // 3) ALT BÖLÜM: O SAYFANIN BÜTÜNLÜKLÜ MEALİ
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pageGroup.ayahs.forEach { ayah ->
                    val isSelected = selectedAyahGlobal == ayah.globalNumber
                    val isPlaying = playingAyahGlobal == ayah.globalNumber
                    val isBookmarked = bookmarkedSurah == ayah.surahNumber && bookmarkedAyah == ayah.numberInSurah

                    Surface(
                        onClick = { onTapAyah(ayah.globalNumber) },
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isPlaying -> accentColor.copy(alpha = 0.14f)
                            isSelected -> goldColor.copy(alpha = 0.12f)
                            else -> Color.Transparent
                        },
                        border = if (isSelected || isPlaying) BorderStroke(1.dp, if (isPlaying) accentColor else goldColor.copy(alpha = 0.6f)) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "${ayah.numberInSurah}.",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBookmarked) goldColor else accentColor,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    SelectedMealContent(
                                        mealSource = mealSource,
                                        ayah = ayah,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText,
                                        showSingleLabel = false
                                    )
                                    if (showTranslit && ayah.transliteration.isNotBlank()) {
                                        Text(
                                            text = ayah.transliteration,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                            color = goldColor
                                        )
                                    }
                                }
                            }

                            if (isSelected) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = { onPlayAyah(ayah) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 28.dp)
                                    ) {
                                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Dinle", fontSize = 11.sp)
                                    }
                                    TextButton(
                                        onClick = { onBookmarkAyah(ayah) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 28.dp)
                                    ) {
                                        Icon(
                                            if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(if (isBookmarked) "Ayraç ✓" else "Ayraç", fontSize = 11.sp)
                                    }
                                    TextButton(
                                        onClick = { onCompareMeals(ayah) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 28.dp)
                                    ) {
                                        Text("Diğer Hocalar ▾", fontSize = 11.sp)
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

/**
 * Bir Mushaf sayfası içindeki sure başlıklarını, ortalı Besmeleyi ve kesintisiz RTL Arapça paragrafları çizer.
 */
@Composable
private fun MushafArabicSegmentsContent(
    segments: List<SurahSegment>,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    goldColor: Color,
    primaryText: Color,
    secondaryText: Color,
    highlightColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    bookmarkedSurah: Int,
    bookmarkedAyah: Int,
    onTapAyah: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        segments.forEach { seg ->
            if (seg.startsSurah) {
                SurahBannerHeader(
                    surahNumber = seg.surahNumber,
                    nameTr = seg.surahNameTr,
                    nameAr = seg.surahNameAr,
                    ayahCount = seg.ayahCount,
                    mushafFont = mushafFont,
                    goldColor = goldColor,
                    primaryText = primaryText,
                    secondaryText = secondaryText
                )
                val firstAyah = seg.ayahs.firstOrNull()
                if (firstAyah != null) {
                    val (hasBism, _) = QuranRepository.stripLeadingBismillah(seg.surahNumber, firstAyah.numberInSurah, firstAyah.arabic)
                    if (hasBism) {
                        Text(
                            text = QuranRepository.BISMILLAH_DISPLAY,
                            fontFamily = mushafFont,
                            fontSize = (fontSizeSp - 1).coerceAtLeast(18).sp,
                            lineHeight = (fontSizeSp * 1.75f).sp,
                            color = goldColor,
                            textAlign = TextAlign.Center,
                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        )
                    }
                }
            }

            // Kesintisiz RTL Mushaf Paragrafı (dokunulabilir ayet span'ları ile)
            val annotated = remember(seg.ayahs, selectedAyahGlobal, playingAyahGlobal, bookmarkedSurah, bookmarkedAyah, primaryText, goldColor) {
                buildAnnotatedString {
                    seg.ayahs.forEachIndexed { idx, ayah ->
                        val (_, cleanText) = QuranRepository.stripLeadingBismillah(ayah.surahNumber, ayah.numberInSurah, ayah.arabic)
                        val isActive = ayah.globalNumber == playingAyahGlobal || ayah.globalNumber == selectedAyahGlobal
                        val isBm = ayah.surahNumber == bookmarkedSurah && ayah.numberInSurah == bookmarkedAyah

                        pushStringAnnotation(tag = "AYAH", annotation = ayah.globalNumber.toString())
                        withStyle(
                            SpanStyle(
                                color = primaryText,
                                background = when {
                                    isActive -> highlightColor
                                    isBm -> goldColor.copy(alpha = 0.16f)
                                    else -> Color.Unspecified
                                }
                            )
                        ) {
                            append(cleanText)
                            append(" ")
                        }
                        withStyle(
                            SpanStyle(
                                color = goldColor,
                                background = when {
                                    isActive -> highlightColor
                                    isBm -> goldColor.copy(alpha = 0.16f)
                                    else -> Color.Unspecified
                                }
                            )
                        ) {
                            append("﴿${toArabicDigits(ayah.numberInSurah)}﴾")
                        }
                        pop()
                        if (idx < seg.ayahs.lastIndex) {
                            append("  ")
                        }
                    }
                }
            }

            var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

            Text(
                text = annotated,
                fontFamily = mushafFont,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * 2.02f).sp,
                textAlign = TextAlign.Justify,
                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                onTextLayout = { layoutResult = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(annotated) {
                        detectTapGestures { pos ->
                            val lr = layoutResult ?: return@detectTapGestures
                            val offset = lr.getOffsetForPosition(pos)
                            val hit = annotated.getStringAnnotations("AYAH", offset, offset).firstOrNull()
                            hit?.item?.toIntOrNull()?.let { onTapAyah(it) }
                        }
                    }
            )
        }
    }
}

/**
 * Geleneksel Mushaf Sure Başlığı (Serlevha) Şeridi.
 */
@Composable
private fun SurahBannerHeader(
    surahNumber: Int,
    nameTr: String,
    nameAr: String,
    ayahCount: Int,
    mushafFont: FontFamily,
    goldColor: Color,
    primaryText: Color,
    secondaryText: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = goldColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, goldColor.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$surahNumber. $nameTr Suresi",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (ayahCount > 0) {
                    Text(
                        text = "$ayahCount Ayet",
                        fontSize = 10.5.sp,
                        color = secondaryText
                    )
                }
            }
            if (nameAr.isNotBlank()) {
                Text(
                    text = nameAr,
                    fontFamily = mushafFont,
                    fontSize = 21.sp,
                    color = goldColor
                )
            }
        }
    }
}

@Composable
private fun MushafPageNavBar(
    currentPage: Int,
    lang: AppLanguage,
    onNavigate: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            enabled = currentPage > 1,
            onClick = { onNavigate(currentPage - 1) },
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.ChevronLeft, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(IkraI18n.pick(lang, "Önceki (${currentPage - 1})", "Prev (${currentPage - 1})"), fontSize = 12.sp, maxLines = 1)
        }
        Button(
            enabled = currentPage < 604,
            onClick = { onNavigate(currentPage + 1) },
            modifier = Modifier.weight(1f)
        ) {
            Text(IkraI18n.pick(lang, "Sonraki (${currentPage + 1})", "Next (${currentPage + 1})"), fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun HatimMarkButton(
    juzNumber: Int,
    activeHatim: HatimList,
    onToggle: () -> Unit
) {
    val done = juzNumber in activeHatim.completedJuz
    Button(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Text(
            if (done) "$juzNumber. Cüz (${activeHatim.name}) Tamamlandı ✓"
            else "$juzNumber. Cüzü “${activeHatim.name}” İçin İşaretle"
        )
    }
}

@Composable
private fun SelectedMealContent(
    mealSource: MealSource,
    ayah: QuranAyah,
    primaryText: Color,
    secondaryText: Color,
    showSingleLabel: Boolean
) {
    when (mealSource) {
        MealSource.DIYANET -> {
            if (showSingleLabel) MealBlock("Diyanet İşleri", ayah.diyanet, primaryText, secondaryText)
            else Text(text = ayah.diyanet, fontSize = 13.5.sp, lineHeight = 21.sp, color = primaryText)
        }
        MealSource.YAZIR -> {
            if (showSingleLabel) MealBlock("Elmalılı Hamdi Yazır", ayah.yazir, primaryText, secondaryText)
            else Text(text = ayah.yazir, fontSize = 13.5.sp, lineHeight = 21.sp, color = primaryText)
        }
        MealSource.VAKFI -> {
            if (showSingleLabel) MealBlock("Türkiye Diyanet Vakfı", ayah.vakfi, primaryText, secondaryText)
            else Text(text = ayah.vakfi, fontSize = 13.5.sp, lineHeight = 21.sp, color = primaryText)
        }
        MealSource.ALL -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MealBlock("Diyanet İşleri", ayah.diyanet, primaryText, secondaryText)
                MealBlock("Elmalılı Hamdi Yazır", ayah.yazir, primaryText, secondaryText)
                MealBlock("Türkiye Diyanet Vakfı", ayah.vakfi, primaryText, secondaryText)
            }
        }
    }
}

private fun buildSurahSegments(ayahs: List<QuranAyah>, surahMap: Map<Int, QuranSurah>): List<SurahSegment> {
    val result = ArrayList<SurahSegment>()
    var currentSurah = -1
    var currentList = ArrayList<QuranAyah>()

    fun flush() {
        if (currentList.isEmpty()) return
        val first = currentList.first()
        val info = surahMap[first.surahNumber]
        result.add(
            SurahSegment(
                surahNumber = first.surahNumber,
                surahNameTr = first.surahNameTr,
                surahNameAr = info?.nameAr ?: "",
                ayahCount = info?.ayahCount ?: 0,
                startsSurah = first.numberInSurah == 1,
                ayahs = currentList
            )
        )
    }

    for (a in ayahs) {
        if (a.surahNumber != currentSurah) {
            flush()
            currentSurah = a.surahNumber
            currentList = ArrayList()
        }
        currentList.add(a)
    }
    flush()
    return result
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
