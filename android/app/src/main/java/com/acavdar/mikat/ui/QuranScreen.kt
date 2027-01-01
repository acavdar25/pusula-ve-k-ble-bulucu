package com.acavdar.mikat.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private sealed class ReaderTarget {
    data class Surah(val surahNumber: Int, val jumpToAyah: Int = 1) : ReaderTarget()
    data class Juz(val juzNumber: Int, val hatimId: String? = null) : ReaderTarget()
    data class Page(val pageNumber: Int, val highlightSurah: Int = 0, val highlightAyah: Int = 0) : ReaderTarget()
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
 * İkra Namaz / Iqra Salah — Kur'an-ı Kerim Okuyucu:
 * - Gerçek 604 sayfalık Medine Mushafı (1 sayfa = 1 ekran, tam ekran büyütme/küçültme)
 * - Besmele her surede üstte ayrı ve ortalı; Lafzatullah (اللّٰه) kırmızı vurgu
 * - Birleşik [▶ | Hafız ▾] yaşlı dostu dinleme çubuğu & kelime kelime canlı takip imleci (▼)
 * - Sürekli erişilebilir tema simgeleri (☀️/📜/🌙) ve A- / A+ yazı büyütme
 * - Kaldırılabilir, tam isabetli Ayraç sistemi ve 3 farklı Meal görünümü
 */
@Composable
fun QuranTabScreen(
    prefs: AppPreferences,
    initialJumpSurah: Int? = null,
    initialJumpAyah: Int? = null,
    onConsumeInitialJump: () -> Unit = {},
    isFullscreen: Boolean = false,
    onFullscreenChanged: (Boolean) -> Unit = {},
    onReaderActiveChanged: (Boolean) -> Unit = {},
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val lang = prefs.appLanguage
    val keyboard = LocalSoftwareKeyboardController.current

    val fontAbay = remember { FontFamily(Font(R.font.mushaf_diyanet_abay)) }
    val fontHamdullah = remember { FontFamily(Font(R.font.mushaf_hamdullah)) }
    val fontScheherazade = remember { FontFamily(Font(R.font.mushaf_scheherazade)) }
    val mushafFont = when (prefs.quranFontStyle) {
        QuranFontStyle.DIYANET_ABAY -> fontAbay
        QuranFontStyle.HAMDULLAH -> fontHamdullah
        QuranFontStyle.SCHEHERAZADE -> fontScheherazade
    }

    var surahs by remember { mutableStateOf<List<QuranSurah>>(emptyList()) }
    var juzList by remember { mutableStateOf<List<JuzInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    var browseTab by remember { mutableStateOf(QuranBrowseTab.SURAHS) }
    var searchQuery by remember { mutableStateOf("") }
    var juzGridMode by remember { mutableStateOf(true) }
    var activeTarget by remember { mutableStateOf<ReaderTarget?>(null) }
    var readerSessionId by remember { mutableIntStateOf(0) }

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

    fun openReader(target: ReaderTarget) {
        readerSessionId++
        activeTarget = target
    }

    LaunchedEffect(activeTarget != null) {
        onReaderActiveChanged(activeTarget != null)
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
            openReader(ReaderTarget.Surah(initialJumpSurah, initialJumpAyah ?: 1))
            onConsumeInitialJump()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            StreamAudioPlayer.stop()
            onReaderActiveChanged(false)
            onFullscreenChanged(false)
        }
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
    // Tüm 604 Medine Mushafı sayfasını bir kez indeksle (1..604 anlık geçiş için)
    val allPagesMap = remember(surahs) {
        val grouped = HashMap<Int, MutableList<QuranAyah>>(604)
        for (s in surahs) {
            for (a in s.ayahs) {
                grouped.getOrPut(a.page) { ArrayList(18) }.add(a)
            }
        }
        grouped.mapValues { (pg, list) ->
            MushafPageGroup(pageNumber = pg, juzNumber = list.first().juz, ayahs = list)
        }
    }

    val target = activeTarget
    if (target != null) {
        val title: String
        val subtitle: String
        val ayahs: List<QuranAyah>
        val jumpSurah: Int
        val jumpAyah: Int
        val initialMushafPage: Int

        when (target) {
            is ReaderTarget.Surah -> {
                val s = surahMap[target.surahNumber] ?: surahs.firstOrNull()
                if (s == null) {
                    activeTarget = null
                    return
                }
                val safeAyah = target.jumpToAyah.coerceIn(1, s.ayahs.size.coerceAtLeast(1))
                val targetAyahObj = s.ayahs.firstOrNull { it.numberInSurah == safeAyah } ?: s.ayahs.first()
                title = "${s.number}. ${s.nameTr}"
                subtitle = "${s.ayahCount} Ayet • ${targetAyahObj.juz}. Cüz"
                ayahs = s.ayahs
                jumpSurah = s.number
                jumpAyah = safeAyah
                initialMushafPage = targetAyahObj.page.coerceIn(1, 604)
            }
            is ReaderTarget.Juz -> {
                val jInfo = juzList.firstOrNull { it.juzNumber == target.juzNumber }
                title = "${target.juzNumber}. Cüz"
                subtitle = jInfo?.let { "${it.startSurahNameTr} • S.${it.startPage}" } ?: "Kur'an-ı Kerim"
                ayahs = remember(target.juzNumber, surahs) {
                    surahs.flatMap { it.ayahs }.filter { it.juz == target.juzNumber }
                }
                jumpSurah = jInfo?.startSurah ?: (ayahs.firstOrNull()?.surahNumber ?: 1)
                jumpAyah = jInfo?.startAyah ?: 1
                initialMushafPage = (jInfo?.startPage ?: ayahs.firstOrNull()?.page ?: 1).coerceIn(1, 604)
            }
            is ReaderTarget.Page -> {
                val safePage = target.pageNumber.coerceIn(1, 604)
                val pgGroup = allPagesMap[safePage]
                val pageAyahs = pgGroup?.ayahs ?: emptyList()
                val pageJuz = pageAyahs.firstOrNull()?.juz ?: 1
                val pageSurahs = pageAyahs.map { it.surahNameTr }.distinct().joinToString(" • ")
                title = pageSurahs.ifBlank { "Sayfa $safePage" }
                subtitle = "$pageJuz. Cüz • S.$safePage"
                ayahs = pageAyahs
                jumpSurah = target.highlightSurah.takeIf { it > 0 } ?: (pageAyahs.firstOrNull()?.surahNumber ?: 1)
                jumpAyah = target.highlightAyah.takeIf { it > 0 } ?: (pageAyahs.firstOrNull()?.numberInSurah ?: 1)
                initialMushafPage = safePage
            }
        }

        val targetHatim = (target as? ReaderTarget.Juz)?.hatimId?.let { id ->
            hatimLists.firstOrNull { it.id == id }
        } ?: hatimLists.first()

        QuranReaderView(
            sessionKey = readerSessionId,
            title = title,
            subtitle = subtitle,
            ayahs = ayahs,
            surahMap = surahMap,
            allPagesMap = allPagesMap,
            initialMushafPage = initialMushafPage,
            jumpSurah = jumpSurah,
            jumpAyah = jumpAyah,
            isJuzMode = target is ReaderTarget.Juz,
            juzNumber = (target as? ReaderTarget.Juz)?.juzNumber,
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
            isFullscreen = isFullscreen,
            onToggleFullscreen = { onFullscreenChanged(!isFullscreen) },
            onBack = {
                StreamAudioPlayer.stop()
                onFullscreenChanged(false)
                activeTarget = null
            },
            onUpdatePrefs = onUpdatePrefs,
            onHapticTick = onHapticTick
        )
        return
    }

    // DİZİN & ÇOKLU HATİM GÖRÜNÜMÜ
    val hasBookmark = prefs.quranBookmarkSurah in 1..114 && prefs.quranBookmarkAyah >= 1
    val bookmarkedSurah = if (hasBookmark) surahMap[prefs.quranBookmarkSurah] else null
    val safeBookmarkAyah = if (bookmarkedSurah != null) {
        prefs.quranBookmarkAyah.coerceIn(1, bookmarkedSurah.ayahCount.coerceAtLeast(1))
    } else 0
    val bookmarkedPage = if (bookmarkedSurah != null) {
        bookmarkedSurah.ayahs.firstOrNull { it.numberInSurah == safeBookmarkAyah }?.page
            ?: bookmarkedSurah.ayahs.firstOrNull()?.page ?: 1
    } else 1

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

        // 2) Kaldığım Yer (Ayraç — Tam İsabetli Açma + Tek Tıkla Kaldırma)
        if (hasBookmark && bookmarkedSurah != null) {
            Surface(
                onClick = {
                    onHapticTick(false)
                    openReader(ReaderTarget.Surah(bookmarkedSurah.number, safeBookmarkAyah))
                },
                shape = RoundedCornerShape(16.dp),
                color = cs.primary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.18f), modifier = Modifier.size(34.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = extras.heroAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                IkraI18n.pick(lang, "KALDIĞIM YER (AYRAÇ)", "BOOKMARK"),
                                fontSize = 9.5.sp,
                                letterSpacing = 0.7.sp,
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
                        Surface(
                            onClick = {
                                onHapticTick(false)
                                onUpdatePrefs(prefs.copy(quranBookmarkSurah = 0, quranBookmarkAyah = 0))
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.20f)
                        ) {
                            Text(
                                text = IkraI18n.pick(lang, "Kaldır", "Clear"),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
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
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surface,
                border = BorderStroke(1.dp, extras.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.BookmarkBorder, contentDescription = null, tint = extras.brass, modifier = Modifier.size(18.dp))
                        Text(
                            text = IkraI18n.pick(lang, "Ayraç için okurken sayfa köşesindeki Ayraç simgesine dokunun", "Tap the bookmark icon in the page corner while reading"),
                            fontSize = 11.5.sp,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
                        Surface(
                            onClick = {
                                goToPageText = "1"
                                showGoToPageDialog = true
                            },
                            shape = CircleShape,
                            color = cs.primary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "Sayfa (1–604)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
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
                            val isBookmarkedSurah = hasBookmark && surah.number == prefs.quranBookmarkSurah
                            Surface(
                                onClick = {
                                    keyboard?.hide()
                                    // Sureye dokununca her zaman 1. ayetten (Baştan) açılır!
                                    openReader(ReaderTarget.Surah(surah.number, 1))
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isBookmarkedSurah) cs.primary.copy(alpha = 0.06f) else cs.surface,
                                border = BorderStroke(
                                    if (isBookmarkedSurah) 1.3.dp else 1.dp,
                                    if (isBookmarkedSurah) extras.brass else extras.border
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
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
                                            color = if (isBookmarkedSurah) extras.brass else cs.primary.copy(alpha = 0.12f),
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = surah.number.toString(),
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isBookmarkedSurah) Color.White else cs.primary
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = surah.nameTr,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.5.sp,
                                                    color = cs.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (isBookmarkedSurah) {
                                                    Surface(
                                                        onClick = {
                                                            keyboard?.hide()
                                                            openReader(ReaderTarget.Surah(surah.number, safeBookmarkAyah))
                                                        },
                                                        shape = CircleShape,
                                                        color = extras.brass.copy(alpha = 0.18f)
                                                    ) {
                                                        Text(
                                                            text = "Ayraç: $safeBookmarkAyah. ayet",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = extras.brass,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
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
                                        text = QuranRepository.formatTurkishMushafArabic(surah.nameAr),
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
                                        onClick = { openReader(ReaderTarget.Juz(juz.juzNumber)) },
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
                                onClick = { openReader(ReaderTarget.Juz(juz.juzNumber)) },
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
                                                        openReader(ReaderTarget.Juz(juzNum, activeHatim.id))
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

    if (showGoToPageDialog) {
        GoToMushafPageDialog(
            initialText = goToPageText,
            lang = lang,
            onDismiss = { showGoToPageDialog = false },
            onConfirm = { p ->
                showGoToPageDialog = false
                openReader(ReaderTarget.Page(p))
            }
        )
    }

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
 * Kur'an Ana Ekranı için 2'li "Mealsiz (Mushaf) | Mealli Kur'an" seçici.
 */
@Composable
private fun QuranReadModeSwitcher(
    selected: QuranReadMode,
    lang: AppLanguage,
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
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 38.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (mode == QuranReadMode.MUSHAF) Icons.Rounded.MenuBook else Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = if (active) Color.White else cs.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = IkraI18n.pick(lang, mode.titleTr, mode.titleEn),
                            fontSize = 12.5.sp,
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
 * Telefon ekranı için optimum, sıkı ve temiz açılır menü satırı (fazla boşluk bırakmaz).
 */
@Composable
private fun CompactMenuOption(
    text: String,
    selected: Boolean,
    accentColor: Color,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (selected) accentColor.copy(alpha = 0.10f) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.Check, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * 3 anlaşılır tema simgesi: ☀️ Beyaz • 📜 Mushaf • 🌙 Gece (sürekli erişilebilir).
 */
@Composable
private fun ThemeSymbolStrip(
    current: QuranThemeMode,
    accentColor: Color,
    onSelect: (QuranThemeMode) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        val items = listOf(
            Triple(QuranThemeMode.PAPER, Icons.Rounded.LightMode, Color(0xFFFFFFFF) to Color(0xFF424242)),
            Triple(QuranThemeMode.SEPIA, Icons.Rounded.AutoStories, Color(0xFFF3E4C4) to Color(0xFF7A5518)),
            Triple(QuranThemeMode.NIGHT, Icons.Rounded.DarkMode, Color(0xFF192421) to Color(0xFFE7C87D))
        )
        items.forEach { (mode, icon, colors) ->
            val sel = current == mode
            Surface(
                onClick = { onSelect(mode) },
                shape = CircleShape,
                color = colors.first,
                border = BorderStroke(
                    width = if (sel) 2.dp else 1.dp,
                    color = if (sel) accentColor else Color(0xFFB5A992).copy(alpha = 0.65f)
                ),
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = mode.titleTr,
                        tint = colors.second,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

/**
 * Yaşlı dostu, her an ulaşılabilir A- / A+ yazı boyutu butonları.
 */
@Composable
private fun FontSizeQuickButtons(
    fontSizeSp: Int,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    onChange: (Int) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = { onChange((fontSizeSp - 2).coerceAtLeast(16)) },
            shape = RoundedCornerShape(10.dp),
            color = bgColor,
            border = BorderStroke(1.2.dp, borderColor),
            modifier = Modifier.height(40.dp).widthIn(min = 42.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("A-", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = textColor)
            }
        }
        Surface(
            onClick = { onChange((fontSizeSp + 2).coerceAtMost(40)) },
            shape = RoundedCornerShape(10.dp),
            color = bgColor,
            border = BorderStroke(1.2.dp, borderColor),
            modifier = Modifier.height(40.dp).widthIn(min = 42.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("A+", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = textColor)
            }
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
                IkraI18n.pick(lang, "Sayfaya Git (1–604)", "Go to Page (1–604)"),
                fontFamily = FontFamily.Serif,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    sessionKey: Int,
    title: String,
    subtitle: String,
    ayahs: List<QuranAyah>,
    surahMap: Map<Int, QuranSurah>,
    allPagesMap: Map<Int, MushafPageGroup>,
    initialMushafPage: Int,
    jumpSurah: Int,
    jumpAyah: Int,
    isJuzMode: Boolean,
    juzNumber: Int?,
    activeHatim: HatimList,
    onToggleJuzInHatim: (Int) -> Unit,
    mushafFont: FontFamily,
    prefs: AppPreferences,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onBack: () -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val lang = prefs.appLanguage
    val scope = rememberCoroutineScope()
    val playback by StreamAudioPlayer.state.collectAsState()

    var reciterMenuExpanded by remember { mutableStateOf(false) }
    var mealMenuExpanded by remember { mutableStateOf(false) }
    var fontMenuExpanded by remember { mutableStateOf(false) }
    var pageMenuExpanded by remember { mutableStateOf(false) }
    var showGoToPageDialog by remember { mutableStateOf(false) }

    // A- / A+ büyütme-küçültme işlemi Türkçe mealleri ve okunuşu da orantılı büyütüp küçültür!
    val mealFontSizeSp = (prefs.quranFontSizeSp * 0.58f).coerceIn(12f, 24f)
    val translitFontSizeSp = (prefs.quranFontSizeSp * 0.52f).coerceIn(11f, 21f)

    // Dokunulan ayet & Akıcı Meal'de Arapçası açılan ayetler
    var selectedAyahGlobal by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var expandedArabicGlobals by remember(sessionKey) { mutableStateOf<Set<Int>>(emptySet()) }

    var extraMealsTarget by remember { mutableStateOf<QuranAyah?>(null) }
    var extraMealsLoading by remember { mutableStateOf(false) }
    var extraMealsList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    // Gerçek milisaniye bazlı kelime-kelime ses senkronizasyon durumu (Quran.com QDC)
    var activeChapterTiming by remember { mutableStateOf<ChapterAudioTiming?>(null) }
    var activeChapterKey by remember { mutableStateOf<String?>(null) }
    var liveSyncedAyahGlobal by remember { mutableStateOf<Int?>(null) }
    var liveSyncedWord1Based by remember { mutableStateOf<Int?>(null) }
    var timingLoading by remember { mutableStateOf(false) }
    var playRequestSeq by remember { mutableIntStateOf(0) }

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
    val allahRed = if (prefs.quranThemeMode == QuranThemeMode.NIGHT) Color(0xFFEF5350) else Color(0xFFB71C1C)
    val cursorAccent = if (prefs.quranThemeMode == QuranThemeMode.NIGHT) Color(0xFF5AD8A6) else cs.primary
    val mushafFrameBg = when (prefs.quranThemeMode) {
        QuranThemeMode.PAPER -> Color(0xFFFFFFFF)
        QuranThemeMode.SEPIA -> Color(0xFFFFFAF0)
        QuranThemeMode.NIGHT -> Color(0xFF141D1B)
    }

    // 604 Sayfalık Medine Mushafı Pager Durumu (Mealsiz Modda 1 Sayfa = 1 Ekran!)
    val mushafPagerState = rememberPagerState(
        initialPage = (initialMushafPage - 1).coerceIn(0, 603),
        pageCount = { 604 }
    )
    val currentMushafPageNum = mushafPagerState.currentPage + 1
    val currentMushafPageGroup = allPagesMap[currentMushafPageNum]

    // Mealli Mod için sayfa grupları ve kesin başlangıç indeksi
    val mealliPageGroups = remember(ayahs) {
        val grouped = LinkedHashMap<Int, MutableList<QuranAyah>>()
        for (a in ayahs) {
            grouped.getOrPut(a.page) { ArrayList() }.add(a)
        }
        grouped.entries.map { (pg, list) ->
            MushafPageGroup(pageNumber = pg, juzNumber = list.first().juz, ayahs = list)
        }
    }

    val initialMealliScrollIndex = remember(sessionKey, ayahs, prefs.quranMealLayout, jumpSurah, jumpAyah) {
        if (ayahs.isEmpty()) 0
        else if (prefs.quranMealLayout == MealLayoutMode.PAGE_SPLIT) {
            val idx = mealliPageGroups.indexOfFirst { pg ->
                pg.ayahs.any { it.surahNumber == jumpSurah && it.numberInSurah == jumpAyah }
            }
            if (idx >= 0) idx else 0
        } else {
            val idx = ayahs.indexOfFirst { it.surahNumber == jumpSurah && it.numberInSurah == jumpAyah }
            if (idx >= 0) idx else 0
        }
    }

    val mealliListState = rememberLazyListState(initialFirstVisibleItemIndex = initialMealliScrollIndex)

    // Mod veya görünüm değiştiğinde kesin hedefe kaydır
    LaunchedEffect(sessionKey, prefs.quranMealLayout, prefs.quranReadMode) {
        if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
            val targetPg = (initialMushafPage - 1).coerceIn(0, 603)
            if (mushafPagerState.currentPage != targetPg) {
                runCatching { mushafPagerState.scrollToPage(targetPg) }
            }
        } else {
            runCatching { mealliListState.scrollToItem(initialMealliScrollIndex) }
        }
    }

    // Tüm Kur'an ayetlerini global sıraya göre tek seferde tut (Mushaf sayfalar arası kesintisiz dinleme için)
    val allAyahsOrdered = remember(allPagesMap) {
        (1..604).flatMap { pg -> allPagesMap[pg]?.ayahs ?: emptyList() }
    }
    val allAyahIndexByGlobal = remember(allAyahsOrdered) {
        allAyahsOrdered.withIndex().associate { it.value.globalNumber to it.index }
    }
    val ayahBySurahAndNum = remember(allAyahsOrdered) {
        allAyahsOrdered.associateBy { it.surahNumber to it.numberInSurah }
    }
    val localAyahIndexByGlobal = remember(ayahs) {
        ayahs.withIndex().associate { it.value.globalNumber to it.index }
    }
    val mealliPageIndexByGlobal = remember(mealliPageGroups) {
        val m = HashMap<Int, Int>()
        mealliPageGroups.forEachIndexed { idx, pg -> pg.ayahs.forEach { a -> m[a.globalNumber] = idx } }
        m
    }

    // 35ms gerçek milisaniye takip döngüsü: MediaPlayer.currentPosition -> tam ayet ve tam kelime!
    LaunchedEffect(activeChapterTiming, activeChapterKey, playback.activeKey, playback.isPlaying) {
        val timing = activeChapterTiming
        val chKey = activeChapterKey
        if (playback.activeKey == null && !timingLoading) {
            liveSyncedAyahGlobal = null
            liveSyncedWord1Based = null
            activeChapterTiming = null
            activeChapterKey = null
            return@LaunchedEffect
        }
        if (timing == null || chKey == null || playback.activeKey != chKey || !playback.isPlaying) {
            return@LaunchedEffect
        }
        while (true) {
            val posMs = StreamAudioPlayer.currentPositionMs()
            if (posMs >= 0L) {
                val match = QuranRepository.findActiveVerseAndWord(timing, posMs)
                if (match != null) {
                    val (ayahNum, word1) = match
                    val ayahObj = ayahBySurahAndNum[timing.surahNumber to ayahNum]
                    if (ayahObj != null) {
                        if (liveSyncedAyahGlobal != ayahObj.globalNumber) {
                            if (prefs.quranReadMode == QuranReadMode.MEALLI && ayahObj.globalNumber !in localAyahIndexByGlobal) {
                                StreamAudioPlayer.stop()
                                break
                            }
                            liveSyncedAyahGlobal = ayahObj.globalNumber
                            StreamAudioPlayer.updateLabel("${ayahObj.surahNameTr} ${ayahObj.numberInSurah}. Ayet • ${prefs.quranReciter.shortTr}")
                            if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
                                val targetPageIdx = (ayahObj.page - 1).coerceIn(0, 603)
                                if (mushafPagerState.currentPage != targetPageIdx) {
                                    runCatching { mushafPagerState.animateScrollToPage(targetPageIdx) }
                                }
                            } else {
                                val scrollIdx = if (prefs.quranMealLayout == MealLayoutMode.PAGE_SPLIT) {
                                    mealliPageIndexByGlobal[ayahObj.globalNumber]
                                } else {
                                    localAyahIndexByGlobal[ayahObj.globalNumber]
                                }
                                if (scrollIdx != null) {
                                    runCatching { mealliListState.animateScrollToItem(scrollIdx) }
                                }
                            }
                        }
                        liveSyncedWord1Based = word1
                    }
                }
            }
            delay(35L)
        }
    }

    fun toggleBookmark(surahNum: Int, ayahNum: Int) {
        onHapticTick(true)
        val alreadyHere = prefs.quranBookmarkSurah == surahNum && prefs.quranBookmarkAyah == ayahNum
        onUpdatePrefs(
            prefs.copy(
                quranBookmarkSurah = if (alreadyHere) 0 else surahNum,
                quranBookmarkAyah = if (alreadyHere) 0 else ayahNum
            )
        )
    }

    fun togglePageBookmark(pg: MushafPageGroup) {
        onHapticTick(true)
        val isOnThisPage = pg.ayahs.any {
            it.surahNumber == prefs.quranBookmarkSurah && it.numberInSurah == prefs.quranBookmarkAyah
        }
        if (isOnThisPage) {
            onUpdatePrefs(prefs.copy(quranBookmarkSurah = 0, quranBookmarkAyah = 0))
        } else {
            val first = pg.ayahs.firstOrNull() ?: return
            onUpdatePrefs(prefs.copy(quranBookmarkSurah = first.surahNumber, quranBookmarkAyah = first.numberInSurah))
        }
    }

    fun playPerAyahMushafFallback(globalNumber: Int, reciter: QuranReciter) {
        val idx = allAyahIndexByGlobal[globalNumber] ?: return
        val a = allAyahsOrdered[idx]
        activeChapterTiming = null
        activeChapterKey = null
        liveSyncedAyahGlobal = null
        liveSyncedWord1Based = null
        val key = "quran_${a.globalNumber}"
        val url = QuranRepository.audioUrlForAyah(reciter, a.globalNumber)
        StreamAudioPlayer.playUrl(
            context = context,
            key = key,
            label = "${a.surahNameTr} ${a.numberInSurah}. Ayet • ${reciter.shortTr}",
            url = url,
            onCompleted = {
                if (idx + 1 in allAyahsOrdered.indices) {
                    val nextA = allAyahsOrdered[idx + 1]
                    scope.launch {
                        val nextPageIdx = (nextA.page - 1).coerceIn(0, 603)
                        if (mushafPagerState.currentPage != nextPageIdx) {
                            runCatching { mushafPagerState.animateScrollToPage(nextPageIdx) }
                        }
                        playPerAyahMushafFallback(nextA.globalNumber, reciter)
                    }
                }
            }
        )
    }

    fun playPerAyahMealliFallback(index: Int, reciter: QuranReciter) {
        if (index !in ayahs.indices) return
        val a = ayahs[index]
        activeChapterTiming = null
        activeChapterKey = null
        liveSyncedAyahGlobal = null
        liveSyncedWord1Based = null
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
                        val scrollIdx = if (prefs.quranMealLayout == MealLayoutMode.PAGE_SPLIT) {
                            mealliPageIndexByGlobal[nextAyah.globalNumber]
                        } else {
                            index + 1
                        }
                        if (scrollIdx != null) {
                            runCatching { mealliListState.animateScrollToItem(scrollIdx) }
                        }
                        playPerAyahMealliFallback(index + 1, reciter)
                    }
                }
            }
        )
    }

    fun playMushafFromGlobal(globalNumber: Int, reciterOverride: QuranReciter? = null) {
        val idx = allAyahIndexByGlobal[globalNumber] ?: return
        val a = allAyahsOrdered[idx]
        val reciter = reciterOverride ?: prefs.quranReciter
        val reqId = ++playRequestSeq

        if (reciter.qdcReciterId == null) {
            timingLoading = false
            playPerAyahMushafFallback(globalNumber, reciter)
            return
        }

        timingLoading = true
        scope.launch {
            val timing = withContext(Dispatchers.IO) {
                QuranRepository.fetchChapterAudioTiming(reciter, a.surahNumber)
            }
            if (reqId != playRequestSeq) return@launch
            timingLoading = false
            val vTiming = timing?.verses?.firstOrNull { it.ayahNumber == a.numberInSurah }
            if (timing != null && vTiming != null) {
                val chKey = "quran_ch_${timing.reciterId}_${timing.surahNumber}"
                activeChapterTiming = timing
                activeChapterKey = chKey
                liveSyncedAyahGlobal = a.globalNumber
                liveSyncedWord1Based = null
                StreamAudioPlayer.playChapterUrl(
                    context = context,
                    key = chKey,
                    label = "${a.surahNameTr} ${a.numberInSurah}. Ayet • ${reciter.shortTr}",
                    url = timing.audioUrl,
                    seekToMs = vTiming.timestampFromMs,
                    onCompleted = {
                        val nextSurahFirst = ayahBySurahAndNum[(a.surahNumber + 1) to 1]
                        if (nextSurahFirst != null) {
                            scope.launch {
                                val nextPageIdx = (nextSurahFirst.page - 1).coerceIn(0, 603)
                                if (mushafPagerState.currentPage != nextPageIdx) {
                                    runCatching { mushafPagerState.animateScrollToPage(nextPageIdx) }
                                }
                                playMushafFromGlobal(nextSurahFirst.globalNumber, reciter)
                            }
                        }
                    }
                )
            } else {
                playPerAyahMushafFallback(globalNumber, reciter)
            }
        }
    }

    fun playMealliFromIndex(index: Int, reciterOverride: QuranReciter? = null) {
        if (index !in ayahs.indices) return
        val a = ayahs[index]
        val reciter = reciterOverride ?: prefs.quranReciter
        val reqId = ++playRequestSeq

        if (reciter.qdcReciterId == null) {
            timingLoading = false
            playPerAyahMealliFallback(index, reciter)
            return
        }

        timingLoading = true
        scope.launch {
            val timing = withContext(Dispatchers.IO) {
                QuranRepository.fetchChapterAudioTiming(reciter, a.surahNumber)
            }
            if (reqId != playRequestSeq) return@launch
            timingLoading = false
            val vTiming = timing?.verses?.firstOrNull { it.ayahNumber == a.numberInSurah }
            if (timing != null && vTiming != null) {
                val chKey = "quran_ch_${timing.reciterId}_${timing.surahNumber}"
                activeChapterTiming = timing
                activeChapterKey = chKey
                liveSyncedAyahGlobal = a.globalNumber
                liveSyncedWord1Based = null
                StreamAudioPlayer.playChapterUrl(
                    context = context,
                    key = chKey,
                    label = "${a.surahNameTr} ${a.numberInSurah}. Ayet • ${reciter.shortTr}",
                    url = timing.audioUrl,
                    seekToMs = vTiming.timestampFromMs,
                    onCompleted = {
                        val nextSurahFirst = ayahBySurahAndNum[(a.surahNumber + 1) to 1]
                        val nextLocalIdx = nextSurahFirst?.let { localAyahIndexByGlobal[it.globalNumber] }
                        if (nextLocalIdx != null) {
                            scope.launch {
                                val scrollIdx = if (prefs.quranMealLayout == MealLayoutMode.PAGE_SPLIT) {
                                    mealliPageIndexByGlobal[nextSurahFirst.globalNumber]
                                } else {
                                    nextLocalIdx
                                }
                                if (scrollIdx != null) {
                                    runCatching { mealliListState.animateScrollToItem(scrollIdx) }
                                }
                                playMealliFromIndex(nextLocalIdx, reciter)
                            }
                        }
                    }
                )
            } else {
                playPerAyahMealliFallback(index, reciter)
            }
        }
    }

    fun startOrStopPlayback() {
        if (playback.activeKey != null || timingLoading) {
            playRequestSeq++
            timingLoading = false
            activeChapterTiming = null
            activeChapterKey = null
            liveSyncedAyahGlobal = null
            liveSyncedWord1Based = null
            StreamAudioPlayer.stop()
            return
        }
        if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
            val startGlobal = selectedAyahGlobal
                ?: currentMushafPageGroup?.ayahs?.firstOrNull()?.globalNumber
                ?: return
            playMushafFromGlobal(startGlobal)
        } else {
            val startIdx = selectedAyahGlobal?.let { localAyahIndexByGlobal[it] } ?: 0
            playMealliFromIndex(startIdx)
        }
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

    val activePlayingGlobal: Int? = when {
        playback.activeKey == null && !timingLoading -> null
        playback.activeKey?.startsWith("quran_ch_") == true || timingLoading -> liveSyncedAyahGlobal
        else -> playback.activeKey?.removePrefix("quran_")?.toIntOrNull()
    }
    val activeWord1Based: Int? = if (
        playback.activeKey != null &&
        playback.activeKey == activeChapterKey &&
        activeChapterTiming != null
    ) liveSyncedWord1Based else null

    val selectedAyah = selectedAyahGlobal?.let { g ->
        if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
            allAyahIndexByGlobal[g]?.let { allAyahsOrdered[it] }
        } else {
            ayahs.firstOrNull { it.globalNumber == g }
        }
    }

    // Üst başlık: Mushaf modunda canlı olarak geçerli sayfanın suresini gösterir
    val liveHeaderTitle = if (prefs.quranReadMode == QuranReadMode.MUSHAF && currentMushafPageGroup != null) {
        currentMushafPageGroup.ayahs.map { it.surahNameTr }.distinct().joinToString(" • ")
    } else title

    val liveHeaderSub = if (prefs.quranReadMode == QuranReadMode.MUSHAF && currentMushafPageGroup != null) {
        "${currentMushafPageGroup.juzNumber}. Cüz • S.$currentMushafPageNum"
    } else subtitle

    fun restartSurahFromBeginning() {
        onHapticTick(false)
        selectedAyahGlobal = null
        val curSurahNum = if (prefs.quranReadMode == QuranReadMode.MUSHAF && currentMushafPageGroup != null) {
            currentMushafPageGroup.ayahs.firstOrNull()?.surahNumber ?: jumpSurah
        } else {
            ayahs.firstOrNull()?.surahNumber ?: jumpSurah
        }
        val targetSurah = surahMap[curSurahNum] ?: return
        val firstAyah = targetSurah.ayahs.firstOrNull() ?: return
        if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
            scope.launch {
                mushafPagerState.animateScrollToPage((firstAyah.page - 1).coerceIn(0, 603))
            }
            if (playback.activeKey != null) {
                playMushafFromGlobal(firstAyah.globalNumber)
            }
        } else {
            scope.launch {
                mealliListState.animateScrollToItem(0)
            }
            if (playback.activeKey != null) {
                playMealliFromIndex(0)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        // =========================================================================
        // KOMPAKT ÜST KONTROL ÇUBUĞU (Tam Ekran Modunda Tamamen Gizlenir!)
        // =========================================================================
        if (!isFullscreen) {
            Surface(color = cardBg, border = BorderStroke(0.75.dp, borderCol)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // SATIR 1: Geri • Başlık • Başa Dön • Mealsiz/Mealli • ☀️ 📜 🌙 Tema Simgeleri
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Geri", tint = primaryText, modifier = Modifier.size(22.dp))
                            }
                            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                                Text(
                                    text = liveHeaderTitle,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = liveHeaderSub,
                                    fontSize = 10.5.sp,
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            // Sureyi Tek Tıkla Baştan Başlat (1. Ayet)
                            Surface(
                                onClick = { restartSurahFromBeginning() },
                                shape = CircleShape,
                                color = cs.primary.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.40f)),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Replay,
                                        contentDescription = "Sureyi Baştan Başlat",
                                        tint = cs.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Kompakt Mealsiz / Mealli Geçiş Çipi
                            Surface(
                                onClick = {
                                    onHapticTick(false)
                                    selectedAyahGlobal = null
                                    val next = if (prefs.quranReadMode == QuranReadMode.MUSHAF) QuranReadMode.MEALLI else QuranReadMode.MUSHAF
                                    onUpdatePrefs(prefs.copy(quranReadMode = next))
                                },
                                shape = CircleShape,
                                color = cs.primary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = if (prefs.quranReadMode == QuranReadMode.MUSHAF) "Mealli" else "Mushaf",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.primary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }

                            // ☀️ Beyaz • 📜 Mushaf • 🌙 Gece (Anında Tanınan Semboller)
                            ThemeSymbolStrip(
                                current = prefs.quranThemeMode,
                                accentColor = cs.primary,
                                onSelect = { mode ->
                                    onHapticTick(false)
                                    onUpdatePrefs(prefs.copy(quranThemeMode = mode))
                                }
                            )
                        }
                    }

                    // SATIR 2: TEK VE ŞIK [ ▶ | Hafız ▾ ] + [ Hat / Meal ▾ ] + BÜYÜK [ A- ][ A+ ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // TEKİL YAŞLI DOSTU DİNLEME + HAFIZ SEÇİM KUTUSU (40dp ferah yükseklik)
                        Box(modifier = Modifier.weight(1.1f)) {
                            val isActiveAudio = playback.activeKey != null || timingLoading
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActiveAudio) cs.primary.copy(alpha = 0.10f) else pageBg,
                                border = BorderStroke(1.3.dp, if (reciterMenuExpanded || isActiveAudio) cs.primary else borderCol),
                                modifier = Modifier.fillMaxWidth().height(40.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // TEK Oynat / Durdur Butonu — Büyük, Net ve Şık!
                                    Surface(
                                        onClick = {
                                            onHapticTick(false)
                                            startOrStopPlayback()
                                        },
                                        color = if (isActiveAudio) Color(0xFFC62828) else cs.primary,
                                        shape = RoundedCornerShape(topStart = 11.dp, bottomStart = 11.dp),
                                        modifier = Modifier.fillMaxHeight().width(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (playback.isLoading || timingLoading) {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = if (isActiveAudio) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (isActiveAudio) "Durdur" else "Dinle",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(25.dp)
                                                )
                                            }
                                        }
                                    }

                                    // Hafız Açılır Seçicisi (çalarken canlı ayet bilgisini gösterir)
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clickable { reciterMenuExpanded = !reciterMenuExpanded }
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = prefs.quranReciter.shortTr,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isActiveAudio) cs.primary else primaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isActiveAudio && playback.label.isNotBlank()) {
                                                Text(
                                                    text = playback.label.substringBefore(" •"),
                                                    fontSize = 9.5.sp,
                                                    color = secondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = if (reciterMenuExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Hafız Seç",
                                            tint = secondaryText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // Sıkı, Optimum Satır Boşluklu Hafız Menüsü
                            DropdownMenu(
                                expanded = reciterMenuExpanded,
                                onDismissRequest = { reciterMenuExpanded = false },
                                modifier = Modifier.widthIn(min = 215.dp)
                            ) {
                                QuranReciter.entries.forEach { rec ->
                                    CompactMenuOption(
                                        text = rec.titleTr,
                                        selected = prefs.quranReciter == rec,
                                        accentColor = cs.primary,
                                        onClick = {
                                            reciterMenuExpanded = false
                                            onHapticTick(false)
                                            onUpdatePrefs(prefs.copy(quranReciter = rec))
                                            val curGlobal = activePlayingGlobal
                                            if (curGlobal != null) {
                                                if (prefs.quranReadMode == QuranReadMode.MUSHAF) {
                                                    playMushafFromGlobal(curGlobal, rec)
                                                } else {
                                                    localAyahIndexByGlobal[curGlobal]?.let { playMealliFromIndex(it, rec) }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Mealli Modda: Meal Seçicisi (+ Hat) | Mealsiz Modda: Türkiye Hat Seçicisi (40dp yükseklik)
                        if (prefs.quranReadMode == QuranReadMode.MEALLI) {
                            Box(modifier = Modifier.weight(0.9f)) {
                                Surface(
                                    onClick = { mealMenuExpanded = !mealMenuExpanded },
                                    shape = RoundedCornerShape(10.dp),
                                    color = pageBg,
                                    border = BorderStroke(1.2.dp, if (mealMenuExpanded) extras.brass else borderCol),
                                    modifier = Modifier.fillMaxWidth().height(40.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = prefs.quranMealSource.shortTr,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = if (mealMenuExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Meal Seç",
                                            tint = secondaryText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = mealMenuExpanded,
                                    onDismissRequest = { mealMenuExpanded = false },
                                    modifier = Modifier.widthIn(min = 215.dp)
                                ) {
                                    MealSource.entries.forEach { ms ->
                                        CompactMenuOption(
                                            text = ms.titleTr,
                                            selected = prefs.quranMealSource == ms,
                                            accentColor = cs.primary,
                                            onClick = {
                                                mealMenuExpanded = false
                                                onHapticTick(false)
                                                onUpdatePrefs(prefs.copy(quranMealSource = ms))
                                            }
                                        )
                                    }
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                    CompactMenuOption(
                                        text = if (prefs.quranShowTranslit) "Okunuş: Açık" else "Okunuş: Kapalı",
                                        selected = prefs.quranShowTranslit,
                                        accentColor = extras.brass,
                                        onClick = {
                                            mealMenuExpanded = false
                                            onUpdatePrefs(prefs.copy(quranShowTranslit = !prefs.quranShowTranslit))
                                        }
                                    )
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                    QuranFontStyle.entries.forEach { fs ->
                                        CompactMenuOption(
                                            text = "Hat: ${fs.shortTr}",
                                            selected = prefs.quranFontStyle == fs,
                                            accentColor = mushafGold,
                                            onClick = {
                                                mealMenuExpanded = false
                                                onHapticTick(false)
                                                onUpdatePrefs(prefs.copy(quranFontStyle = fs))
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Box(modifier = Modifier.weight(0.78f)) {
                                Surface(
                                    onClick = { fontMenuExpanded = !fontMenuExpanded },
                                    shape = RoundedCornerShape(10.dp),
                                    color = pageBg,
                                    border = BorderStroke(1.2.dp, if (fontMenuExpanded) mushafGold else borderCol),
                                    modifier = Modifier.fillMaxWidth().height(40.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = prefs.quranFontStyle.shortTr,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = if (fontMenuExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Hat Seç",
                                            tint = secondaryText,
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
                                        CompactMenuOption(
                                            text = fs.titleTr,
                                            selected = prefs.quranFontStyle == fs,
                                            accentColor = cs.primary,
                                            onClick = {
                                                fontMenuExpanded = false
                                                onHapticTick(false)
                                                onUpdatePrefs(prefs.copy(quranFontStyle = fs))
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // BÜYÜK VE SÜREKLİ GÖRÜNÜR A- / A+ FONT BÜYÜTME/KÜÇÜLTME
                        FontSizeQuickButtons(
                            fontSizeSp = prefs.quranFontSizeSp,
                            bgColor = pageBg,
                            borderColor = borderCol,
                            textColor = primaryText,
                            onChange = { nextSize ->
                                onHapticTick(false)
                                onUpdatePrefs(prefs.copy(quranFontSizeSp = nextSize))
                            }
                        )
                    }

                    // SATIR 3 (Sadece MEALLİ Modda): 3 Farklı Meal Görünümü + Büyük Tam Ekran İkonu
                    if (prefs.quranReadMode == QuranReadMode.MEALLI) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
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
                                    modifier = Modifier.weight(1f).height(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                        Text(
                                            text = IkraI18n.pick(lang, layout.shortTr, layout.titleEn),
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) cs.primary else secondaryText,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = onToggleFullscreen,
                                shape = RoundedCornerShape(10.dp),
                                color = pageBg,
                                border = BorderStroke(1.2.dp, borderCol),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = "Tam Ekran",
                                        tint = primaryText,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Yalnızca hata oluşursa ince uyarı şeridi göster (çift oynatma çubuğu kaldırıldı!)
        if (playback.error != null) {
            Surface(color = cs.error, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = playback.error ?: "",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { StreamAudioPlayer.stop() }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Kapat", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // =========================================================================
        // ANA KUR'AN OKUMA ALANI
        // =========================================================================
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                // =================================================================
                // MOD 1: MEALSİZ (MUSHAF) — 1 SAYFA = 1 EKRAN (604 SAYFALIK PAGER!)
                // =================================================================
                prefs.quranReadMode == QuranReadMode.MUSHAF -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = mushafPagerState,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) { pageIdx ->
                            val pgNum = pageIdx + 1
                            val pgGroup = allPagesMap[pgNum]
                            if (pgGroup != null) {
                                SingleScreenMushafPage(
                                    pageGroup = pgGroup,
                                    surahMap = surahMap,
                                    mushafFont = mushafFont,
                                    fontSizeSp = prefs.quranFontSizeSp,
                                    isFullscreen = isFullscreen,
                                    isAudioActive = playback.activeKey != null,
                                    frameBg = mushafFrameBg,
                                    goldColor = mushafGold,
                                    allahRed = allahRed,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    highlightColor = cursorAccent.copy(alpha = 0.16f),
                                    cursorColor = cursorAccent,
                                    selectedAyahGlobal = selectedAyahGlobal,
                                    playingAyahGlobal = activePlayingGlobal,
                                    activeWord1Based = activeWord1Based,
                                    bookmarkedSurah = prefs.quranBookmarkSurah,
                                    bookmarkedAyah = prefs.quranBookmarkAyah,
                                    onTapAyah = { globalNum ->
                                        onHapticTick(false)
                                        if (playback.activeKey != null) {
                                            // Dinleme açıkken bir ayete dokununca tilavet anında o ayetten devam eder!
                                            selectedAyahGlobal = null
                                            playMushafFromGlobal(globalNum)
                                        } else {
                                            selectedAyahGlobal = if (selectedAyahGlobal == globalNum) null else globalNum
                                        }
                                    },
                                    onSingleBookmarkAction = {
                                        val selOnThisPage = selectedAyah?.takeIf { it.page == pgGroup.pageNumber }
                                        if (selOnThisPage != null) {
                                            toggleBookmark(selOnThisPage.surahNumber, selOnThisPage.numberInSurah)
                                            selectedAyahGlobal = null
                                        } else {
                                            togglePageBookmark(pgGroup)
                                        }
                                    },
                                    onTogglePlayback = {
                                        onHapticTick(false)
                                        startOrStopPlayback()
                                    },
                                    onToggleFullscreen = onToggleFullscreen,
                                    onFontChange = { nextSize ->
                                        onHapticTick(false)
                                        onUpdatePrefs(prefs.copy(quranFontSizeSp = nextSize))
                                    }
                                )
                            }
                        }

                        // Seçili ayet varsa sadece sade 1 satır bilgi şeridi (çift Dinle / çift Ayraç butonu YOK!)
                        if (selectedAyah != null && playback.activeKey == null) {
                            Surface(
                                color = cardBg,
                                border = BorderStroke(1.dp, mushafGold.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${selectedAyah.surahNameTr} • ${selectedAyah.numberInSurah}. Ayet seçildi (▶ ile dinleyin veya Ayraç'a basın)",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { selectedAyahGlobal = null }, modifier = Modifier.size(26.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Seçimi Kaldır", tint = secondaryText, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        // EN ALTTA ORTALANMIŞ KOMPAKT SAYFA KUTUCUĞU: [ ◀ ] [ 440 / 604 ▾ ] [ ▶ ]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(pageBg)
                                .padding(horizontal = 10.dp, vertical = if (isFullscreen) 4.dp else 5.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = cardBg,
                                border = BorderStroke(1.dp, mushafGold.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    IconButton(
                                        enabled = currentMushafPageNum > 1,
                                        onClick = {
                                            scope.launch { mushafPagerState.animateScrollToPage((mushafPagerState.currentPage - 1).coerceAtLeast(0)) }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.ChevronLeft,
                                            contentDescription = "Önceki Sayfa",
                                            tint = if (currentMushafPageNum > 1) mushafGold else secondaryText.copy(alpha = 0.35f),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }

                                    Box {
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { pageMenuExpanded = !pageMenuExpanded }
                                                .padding(horizontal = 10.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "$currentMushafPageNum / 604",
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = primaryText
                                            )
                                            Icon(
                                                imageVector = if (pageMenuExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = "Sayfa Seç",
                                                tint = mushafGold,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }

                                        DropdownMenu(
                                            expanded = pageMenuExpanded,
                                            onDismissRequest = { pageMenuExpanded = false },
                                            modifier = Modifier.widthIn(min = 215.dp)
                                        ) {
                                            CompactMenuOption(
                                                text = "Sayfa Numarası Gir (1–604)…",
                                                selected = false,
                                                accentColor = cs.primary,
                                                leadingIcon = Icons.Rounded.Pin,
                                                onClick = {
                                                    pageMenuExpanded = false
                                                    showGoToPageDialog = true
                                                }
                                            )
                                            CompactMenuOption(
                                                text = "Sureyi Baştan Başlat (1. Ayet)",
                                                selected = false,
                                                accentColor = cs.primary,
                                                leadingIcon = Icons.Rounded.Replay,
                                                onClick = {
                                                    pageMenuExpanded = false
                                                    restartSurahFromBeginning()
                                                }
                                            )
                                            if (prefs.quranBookmarkSurah in 1..114 && prefs.quranBookmarkAyah >= 1) {
                                                val bmSurahName = surahMap[prefs.quranBookmarkSurah]?.nameTr ?: ""
                                                CompactMenuOption(
                                                    text = "Ayracı Kaldır ($bmSurahName ${prefs.quranBookmarkAyah})",
                                                    selected = false,
                                                    accentColor = Color(0xFFC62828),
                                                    leadingIcon = Icons.Rounded.BookmarkRemove,
                                                    onClick = {
                                                        pageMenuExpanded = false
                                                        onHapticTick(true)
                                                        onUpdatePrefs(prefs.copy(quranBookmarkSurah = 0, quranBookmarkAyah = 0))
                                                    }
                                                )
                                            }
                                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                            // Yakın sayfalar + hızlı erişim (kompakt satır aralığı)
                                            val quickPages = buildList {
                                                val start = (currentMushafPageNum - 2).coerceAtLeast(1)
                                                val end = (currentMushafPageNum + 4).coerceAtMost(604)
                                                for (p in start..end) add(p)
                                            }
                                            quickPages.forEach { p ->
                                                val sName = allPagesMap[p]?.ayahs?.firstOrNull()?.surahNameTr ?: ""
                                                CompactMenuOption(
                                                    text = "S.$p • $sName",
                                                    selected = p == currentMushafPageNum,
                                                    accentColor = cs.primary,
                                                    onClick = {
                                                        pageMenuExpanded = false
                                                        scope.launch { mushafPagerState.scrollToPage(p - 1) }
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        enabled = currentMushafPageNum < 604,
                                        onClick = {
                                            scope.launch { mushafPagerState.animateScrollToPage((mushafPagerState.currentPage + 1).coerceAtMost(603)) }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.ChevronRight,
                                            contentDescription = "Sonraki Sayfa",
                                            tint = if (currentMushafPageNum < 604) mushafGold else secondaryText.copy(alpha = 0.35f),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }

                            // Cüz modundaysa cüzü hızlıca işaretleme rozeti
                            if (isJuzMode && juzNumber != null && !isFullscreen) {
                                Spacer(Modifier.width(8.dp))
                                val done = juzNumber in activeHatim.completedJuz
                                Surface(
                                    onClick = {
                                        onHapticTick(true)
                                        onToggleJuzInHatim(juzNumber)
                                    },
                                    shape = CircleShape,
                                    color = if (done) cs.primary else cs.primary.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = if (done) "$juzNumber. Cüz ✓" else "Cüzü İşaretle",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (done) Color.White else cs.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // =================================================================
                // MOD 2A: MEALLİ -> MUSHAF + MEAL (Üstte Mushaf, Altta Sayfa Meali)
                // =================================================================
                prefs.quranMealLayout == MealLayoutMode.PAGE_SPLIT -> {
                    LazyColumn(
                        state = mealliListState,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(mealliPageGroups, key = { _, pg -> pg.pageNumber }) { _, pg ->
                            MushafWithPageMealCard(
                                pageGroup = pg,
                                surahMap = surahMap,
                                mealSource = prefs.quranMealSource,
                                showTranslit = prefs.quranShowTranslit,
                                mushafFont = mushafFont,
                                fontSizeSp = prefs.quranFontSizeSp,
                                mealFontSizeSp = mealFontSizeSp,
                                translitFontSizeSp = translitFontSizeSp,
                                frameBg = mushafFrameBg,
                                cardBg = cardBg,
                                goldColor = mushafGold,
                                allahRed = allahRed,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                accentColor = cs.primary,
                                cursorColor = cursorAccent,
                                selectedAyahGlobal = selectedAyahGlobal,
                                playingAyahGlobal = activePlayingGlobal,
                                activeWord1Based = activeWord1Based,
                                bookmarkedSurah = prefs.quranBookmarkSurah,
                                bookmarkedAyah = prefs.quranBookmarkAyah,
                                onTapAyah = { globalNum ->
                                    onHapticTick(false)
                                    selectedAyahGlobal = if (selectedAyahGlobal == globalNum) null else globalNum
                                },
                                onBookmarkAyah = { ayah -> toggleBookmark(ayah.surahNumber, ayah.numberInSurah) },
                                onPlayAyah = { ayah ->
                                    localAyahIndexByGlobal[ayah.globalNumber]?.let { playMealliFromIndex(it) }
                                },
                                onCompareMeals = { openExtraMeals(it) }
                            )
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

                // =================================================================
                // MOD 2B: MEALLİ -> AKICI MEAL
                // =================================================================
                prefs.quranMealLayout == MealLayoutMode.MEAL_ONLY -> {
                    LazyColumn(
                        state = mealliListState,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(ayahs, key = { _, a -> a.globalNumber }) { index, ayah ->
                            val isPlayingThis = activePlayingGlobal == ayah.globalNumber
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
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isBookmarked) extras.brass else cs.primary.copy(alpha = 0.12f),
                                            modifier = Modifier.padding(top = 2.dp).defaultMinSize(minWidth = 26.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                                                Text(
                                                    text = "${ayah.numberInSurah}",
                                                    fontSize = (mealFontSizeSp * 0.78f).coerceIn(10.5f, 16f).sp,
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
                                                mealFontSizeSp = mealFontSizeSp,
                                                showSingleLabel = false
                                            )
                                            if (prefs.quranShowTranslit && ayah.transliteration.isNotBlank()) {
                                                Text(
                                                    text = ayah.transliteration,
                                                    fontSize = translitFontSizeSp.sp,
                                                    lineHeight = (translitFontSizeSp * 1.42f).sp,
                                                    color = extras.brass
                                                )
                                            }
                                        }
                                    }

                                    if (showArabic) {
                                        HorizontalDivider(color = borderCol.copy(alpha = 0.7f))
                                        val (_, cleanArabic) = QuranRepository.stripLeadingBismillah(ayah.surahNumber, ayah.numberInSurah, ayah.arabic)
                                        SingleAyahTrackedArabicText(
                                            cleanArabic = cleanArabic,
                                            ayahNumberInSurah = ayah.numberInSurah,
                                            mushafFont = mushafFont,
                                            fontSizeSp = prefs.quranFontSizeSp,
                                            primaryText = primaryText,
                                            goldColor = mushafGold,
                                            allahRed = allahRed,
                                            isPlaying = isPlayingThis,
                                            activeWord1Based = activeWord1Based,
                                            cursorColor = cursorAccent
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
                                                        else playMealliFromIndex(index)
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
                                                    onClick = { toggleBookmark(ayah.surahNumber, ayah.numberInSurah) },
                                                    label = { Text(if (isBookmarked) "Ayracı Kaldır" else "Ayraç", fontSize = 11.sp) },
                                                    leadingIcon = {
                                                        Icon(
                                                            if (isBookmarked) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd,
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

                // =================================================================
                // MOD 2C: MEALLİ -> AYET BAZINDA
                // =================================================================
                else -> {
                    LazyColumn(
                        state = mealliListState,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(ayahs, key = { _, a -> a.globalNumber }) { index, ayah ->
                            val isPlayingThis = activePlayingGlobal == ayah.globalNumber
                            val isBookmarked = prefs.quranBookmarkSurah == ayah.surahNumber && prefs.quranBookmarkAyah == ayah.numberInSurah
                            val (hasBism, cleanArabic) = QuranRepository.stripLeadingBismillah(ayah.surahNumber, ayah.numberInSurah, ayah.arabic)

                            if (ayah.numberInSurah == 1) {
                                val sInfo = surahMap[ayah.surahNumber]
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(bottom = 4.dp)) {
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
                                    if (hasBism && ayah.surahNumber != 1) {
                                        StandaloneBismillahLine(
                                            mushafFont = mushafFont,
                                            fontSizeSp = prefs.quranFontSizeSp,
                                            primaryText = primaryText,
                                            allahRed = allahRed,
                                            goldColor = mushafGold,
                                            ayahNumberSuffix = null
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(15.dp),
                                color = if (isPlayingThis) cs.primary.copy(alpha = 0.09f) else cardBg,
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
                                    modifier = Modifier.fillMaxWidth().padding(13.dp),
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
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    onHapticTick(false)
                                                    if (isPlayingThis) StreamAudioPlayer.stop()
                                                    else playMealliFromIndex(index)
                                                },
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                                    contentDescription = if (isPlayingThis) "Durdur" else "Dinle",
                                                    tint = if (isPlayingThis) Color(0xFFC62828) else cs.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { toggleBookmark(ayah.surahNumber, ayah.numberInSurah) },
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                    contentDescription = if (isBookmarked) "Ayracı Kaldır" else "Ayraç Koy",
                                                    tint = if (isBookmarked) extras.brass else secondaryText,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }

                                    SingleAyahTrackedArabicText(
                                        cleanArabic = cleanArabic,
                                        ayahNumberInSurah = ayah.numberInSurah,
                                        mushafFont = mushafFont,
                                        fontSizeSp = prefs.quranFontSizeSp,
                                        primaryText = primaryText,
                                        goldColor = mushafGold,
                                        allahRed = allahRed,
                                        isPlaying = isPlayingThis,
                                        activeWord1Based = activeWord1Based,
                                        cursorColor = cursorAccent,
                                        centered = (ayah.surahNumber == 1 && ayah.numberInSurah == 1)
                                    )

                                    if (prefs.quranShowTranslit && ayah.transliteration.isNotBlank()) {
                                        Text(
                                            text = ayah.transliteration,
                                            fontSize = translitFontSizeSp.sp,
                                            lineHeight = (translitFontSizeSp * 1.44f).sp,
                                            color = extras.brass
                                        )
                                    }

                                    HorizontalDivider(color = borderCol.copy(alpha = 0.7f))

                                    SelectedMealContent(
                                        mealSource = prefs.quranMealSource,
                                        ayah = ayah,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText,
                                        mealFontSizeSp = mealFontSizeSp,
                                        showSingleLabel = true
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = { openExtraMeals(ayah) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 28.dp)
                                        ) {
                                            Text("Diğer Hocalardan Mealler ▾", fontSize = 11.sp, color = cs.primary)
                                        }
                                    }
                                }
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

            // Mealli Modda Tam Ekrandayken Sağ Üst Köşede Büyük A-/A+, Tek ▶/⏹ ve Küçült Yüzen Kontrolü
            if (isFullscreen && prefs.quranReadMode == QuranReadMode.MEALLI) {
                val isAudioNow = playback.activeKey != null
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cardBg.copy(alpha = 0.96f),
                    border = BorderStroke(1.2.dp, borderCol),
                    shadowElevation = 4.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                    ) {
                        Surface(
                            onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp - 2).coerceAtLeast(16))) },
                            shape = RoundedCornerShape(10.dp),
                            color = pageBg,
                            border = BorderStroke(1.1.dp, borderCol),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("A-", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                            }
                        }
                        Surface(
                            onClick = { onUpdatePrefs(prefs.copy(quranFontSizeSp = (prefs.quranFontSizeSp + 2).coerceAtMost(40))) },
                            shape = RoundedCornerShape(10.dp),
                            color = pageBg,
                            border = BorderStroke(1.1.dp, borderCol),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("A+", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                            }
                        }
                        Surface(
                            onClick = {
                                onHapticTick(false)
                                startOrStopPlayback()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isAudioNow) Color(0xFFC62828) else cs.primary,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isAudioNow) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isAudioNow) "Durdur" else "Dinle",
                                    tint = Color.White,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = onToggleFullscreen,
                            shape = RoundedCornerShape(10.dp),
                            color = cs.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.1.dp, cs.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.FullscreenExit,
                                    contentDescription = "Küçült",
                                    tint = cs.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGoToPageDialog) {
        GoToMushafPageDialog(
            initialText = currentMushafPageNum.toString(),
            lang = lang,
            onDismiss = { showGoToPageDialog = false },
            onConfirm = { pg ->
                showGoToPageDialog = false
                scope.launch { mushafPagerState.scrollToPage((pg - 1).coerceIn(0, 603)) }
            }
        )
    }

    extraMealsTarget?.let { targetAyah ->
        AlertDialog(
            onDismissRequest = { extraMealsTarget = null },
            title = { Text("${targetAyah.surahNameTr} ${targetAyah.numberInSurah}. Ayet — Mealler", fontFamily = FontFamily.Serif, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MealBlock("Diyanet İşleri Başkanlığı", targetAyah.diyanet, cs.onSurface, cs.onSurfaceVariant, mealFontSizeSp)
                    MealBlock("Elmalılı Hamdi Yazır", targetAyah.yazir, cs.onSurface, cs.onSurfaceVariant, mealFontSizeSp)
                    MealBlock("Türkiye Diyanet Vakfı", targetAyah.vakfi, cs.onSurface, cs.onSurfaceVariant, mealFontSizeSp)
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
                            MealBlock(author, txt, cs.onSurface, cs.onSurfaceVariant, mealFontSizeSp)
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
 * 1 SAYFA = 1 EKRAN Gerçek Medine Mushafı Sayfası (Çift Altın Çerçeveli,
 * Köşede Büyüt/Küçült İkonlu, Lafzatullah Kırmızılı, Canlı Kelime İmleçli).
 */
@Composable
private fun SingleScreenMushafPage(
    pageGroup: MushafPageGroup,
    surahMap: Map<Int, QuranSurah>,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    isFullscreen: Boolean,
    isAudioActive: Boolean,
    frameBg: Color,
    goldColor: Color,
    allahRed: Color,
    primaryText: Color,
    secondaryText: Color,
    highlightColor: Color,
    cursorColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    activeWord1Based: Int?,
    bookmarkedSurah: Int,
    bookmarkedAyah: Int,
    onTapAyah: (Int) -> Unit,
    onSingleBookmarkAction: () -> Unit,
    onTogglePlayback: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onFontChange: (Int) -> Unit
) {
    val segments = remember(pageGroup.ayahs) { buildSurahSegments(pageGroup.ayahs, surahMap) }
    val hasBookmarkOnPage = pageGroup.ayahs.any { it.surahNumber == bookmarkedSurah && it.numberInSurah == bookmarkedAyah }
    val pageSurahLabel = segments.map { it.surahNameTr }.distinct().joinToString(" • ")

    val scrollState = rememberScrollState()
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var activeCursorYInContent by remember(pageGroup.pageNumber) { mutableFloatStateOf(-1f) }

    // Sayfa değiştiğinde en üste sıfırla; hafız okudukça imleçle beraber sayfayı yumuşakça kaydır!
    LaunchedEffect(activeCursorYInContent, playingAyahGlobal, viewportHeightPx) {
        if (playingAyahGlobal != null && activeCursorYInContent >= 0f && viewportHeightPx > 0 && scrollState.maxValue > 0) {
            val topMargin = viewportHeightPx * 0.25f
            val bottomMargin = viewportHeightPx * 0.65f
            val relY = activeCursorYInContent - scrollState.value
            if (relY < topMargin || relY > bottomMargin) {
                val targetScroll = (activeCursorYInContent - viewportHeightPx * 0.38f)
                    .toInt()
                    .coerceIn(0, scrollState.maxValue)
                if (kotlin.math.abs(targetScroll - scrollState.value) > 16) {
                    runCatching { scrollState.animateScrollTo(targetScroll) }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (isFullscreen) 4.dp else 7.dp, vertical = if (isFullscreen) 4.dp else 5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(if (isFullscreen) 12.dp else 16.dp),
            color = frameBg,
            border = BorderStroke(1.4.dp, goldColor.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                shape = RoundedCornerShape(if (isFullscreen) 9.dp else 12.dp),
                color = Color.Transparent,
                border = BorderStroke(0.7.dp, goldColor.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxSize().padding(4.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Sayfa İçi Üst Şerit: Cüz & Sure • BÜYÜK Tek Ayraç • BÜYÜK Tam Ekran (Tam Ekranda Büyük A-/A+ & ▶/⏹)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = if (isFullscreen) 6.dp else 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${pageGroup.juzNumber}. Cüz • $pageSurahLabel",
                            fontSize = if (isFullscreen) 12.sp else 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = goldColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        )
                        val btnSize = if (isFullscreen) 42.dp else 40.dp
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isFullscreen) {
                                Surface(
                                    onClick = { onFontChange((fontSizeSp - 2).coerceAtLeast(16)) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = goldColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("A-", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                                    }
                                }
                                Surface(
                                    onClick = { onFontChange((fontSizeSp + 2).coerceAtMost(40)) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = goldColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("A+", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                                    }
                                }
                                // Tam ekranda tekil Dinle / Durdur butonu
                                Surface(
                                    onClick = onTogglePlayback,
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isAudioActive) Color(0xFFC62828) else cursorColor,
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isAudioActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isAudioActive) "Durdur" else "Dinle",
                                            tint = Color.White,
                                            modifier = Modifier.size(25.dp)
                                        )
                                    }
                                }
                            }
                            // TEKİL BÜYÜK AYRAÇ SİMGESİ (Koy / Tek Tıkla Kaldır)
                            Surface(
                                onClick = onSingleBookmarkAction,
                                shape = RoundedCornerShape(10.dp),
                                color = if (hasBookmarkOnPage) goldColor else goldColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.1.dp, if (hasBookmarkOnPage) goldColor else goldColor.copy(alpha = 0.45f)),
                                modifier = Modifier.size(btnSize)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (hasBookmarkOnPage) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = if (hasBookmarkOnPage) "Ayracı Kaldır" else "Ayraç Koy",
                                        tint = if (hasBookmarkOnPage) Color.White else goldColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            // BÜYÜK TAM EKRAN / KÜÇÜLT SİMGESİ
                            Surface(
                                onClick = onToggleFullscreen,
                                shape = RoundedCornerShape(10.dp),
                                color = goldColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                modifier = Modifier.size(btnSize)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                        contentDescription = if (isFullscreen) "Sayfayı Küçült" else "Sayfayı Büyüt (Tam Ekran)",
                                        tint = goldColor,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = goldColor.copy(alpha = 0.25f))

                    // Mushaf Sayfa Gövdesi (Hafız okurken şeffaf imleçle birlikte otomatik kayar!)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onGloballyPositioned { coords -> viewportHeightPx = coords.size.height }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            MushafArabicSegmentsContent(
                                segments = segments,
                                mushafFont = mushafFont,
                                fontSizeSp = fontSizeSp,
                                goldColor = goldColor,
                                allahRed = allahRed,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                highlightColor = highlightColor,
                                cursorColor = cursorColor,
                                selectedAyahGlobal = selectedAyahGlobal,
                                playingAyahGlobal = playingAyahGlobal,
                                activeWord1Based = activeWord1Based,
                                bookmarkedSurah = bookmarkedSurah,
                                bookmarkedAyah = bookmarkedAyah,
                                onTapAyah = onTapAyah,
                                onActiveCursorY = { yInScrollContent ->
                                    activeCursorYInContent = yInScrollContent
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Mealli -> "Mushaf + Meal" (Üstte kesintisiz Mushaf sayfası, altta sayfanın bütünlüklü meali).
 */
@Composable
private fun MushafWithPageMealCard(
    pageGroup: MushafPageGroup,
    surahMap: Map<Int, QuranSurah>,
    mealSource: MealSource,
    showTranslit: Boolean,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    mealFontSizeSp: Float,
    translitFontSizeSp: Float,
    frameBg: Color,
    cardBg: Color,
    goldColor: Color,
    allahRed: Color,
    primaryText: Color,
    secondaryText: Color,
    accentColor: Color,
    cursorColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    activeWord1Based: Int?,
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
        shape = RoundedCornerShape(16.dp),
        color = frameBg,
        border = BorderStroke(1.2.dp, goldColor.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Surface(shape = CircleShape, color = goldColor.copy(alpha = 0.14f)) {
                        Text(
                            text = "S.${pageGroup.pageNumber}",
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = goldColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                MushafArabicSegmentsContent(
                    segments = segments,
                    mushafFont = mushafFont,
                    fontSizeSp = fontSizeSp,
                    goldColor = goldColor,
                    allahRed = allahRed,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    highlightColor = accentColor.copy(alpha = 0.16f),
                    cursorColor = cursorColor,
                    selectedAyahGlobal = selectedAyahGlobal,
                    playingAyahGlobal = playingAyahGlobal,
                    activeWord1Based = activeWord1Based,
                    bookmarkedSurah = bookmarkedSurah,
                    bookmarkedAyah = bookmarkedAyah,
                    onTapAyah = onTapAyah
                )
            }

            Surface(color = goldColor.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "✦ Sayfa ${pageGroup.pageNumber} Meali • ${mealSource.shortTr}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = goldColor
                    )
                    Text(text = "Ayete dokunun", fontSize = 10.sp, color = secondaryText)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBg)
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                pageGroup.ayahs.forEach { ayah ->
                    val isSelected = selectedAyahGlobal == ayah.globalNumber
                    val isPlaying = playingAyahGlobal == ayah.globalNumber
                    val isBookmarked = bookmarkedSurah == ayah.surahNumber && bookmarkedAyah == ayah.numberInSurah

                    Surface(
                        onClick = { onTapAyah(ayah.globalNumber) },
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isPlaying -> accentColor.copy(alpha = 0.12f)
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
                                    fontSize = (mealFontSizeSp * 0.85f).coerceIn(11f, 18f).sp,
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
                                        mealFontSizeSp = mealFontSizeSp,
                                        showSingleLabel = false
                                    )
                                    if (showTranslit && ayah.transliteration.isNotBlank()) {
                                        Text(
                                            text = ayah.transliteration,
                                            fontSize = translitFontSizeSp.sp,
                                            lineHeight = (translitFontSizeSp * 1.42f).sp,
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
                                            if (isBookmarked) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(if (isBookmarked) "Ayracı Kaldır" else "Ayraç", fontSize = 11.sp)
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
 * Her surenin üstünde ayrı ve ortalı Besmele (Lafzatullah kırmızı vurgulu).
 * Yanında asla başka ayet yer almaz!
 */
@Composable
private fun StandaloneBismillahLine(
    mushafFont: FontFamily,
    fontSizeSp: Int,
    primaryText: Color,
    allahRed: Color,
    goldColor: Color,
    ayahNumberSuffix: Int? = null,
    isPlaying: Boolean = false,
    activeWord1Based: Int? = null,
    cursorColor: Color = Color.Transparent,
    isSelectedOrBookmarkedBg: Color = Color.Transparent,
    onClick: (() -> Unit)? = null,
    onActiveCursorLocalY: ((Float) -> Unit)? = null
) {
    val words = remember { QuranRepository.BISMILLAH_DISPLAY.split(" ") }
    val targetWordIdx = if (isPlaying && activeWord1Based != null) activeWord1Based - 1 else -1

    val (annotated, activeWordRange) = remember(targetWordIdx, primaryText, allahRed, goldColor, ayahNumberSuffix, isSelectedOrBookmarkedBg) {
        var range: IntRange? = null
        val str = buildAnnotatedString {
            words.forEachIndexed { idx, w ->
                val isAllah = QuranRepository.isLafzatullahWord(w)
                val isWordActive = idx == targetWordIdx
                val start = length
                withStyle(
                    SpanStyle(
                        color = if (isAllah) allahRed else primaryText,
                        background = isSelectedOrBookmarkedBg
                    )
                ) {
                    append(w)
                }
                if (isWordActive && length > start) range = start until length
                if (idx < words.lastIndex) append(" ")
            }
            if (ayahNumberSuffix != null) {
                append(" ")
                withStyle(SpanStyle(color = goldColor, background = isSelectedOrBookmarkedBg)) {
                    append("﴿${toArabicDigits(ayahNumberSuffix)}﴾")
                }
            }
        }
        str to range
    }

    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        fontFamily = mushafFont,
        fontSize = (fontSizeSp - 1).coerceAtLeast(18).sp,
        lineHeight = (fontSizeSp * 1.72f).sp,
        textAlign = TextAlign.Center,
        style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
        onTextLayout = { layoutResult = it },
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 2.dp)
            .glidingTranslucentWordCursor(layoutResult, activeWordRange, cursorColor, onActiveCursorLocalY)
    )
}

/**
 * Hafız okurken gerçek milisaniye zamanlamasıyla kelimeden kelimeye kayan YARI SAYDAM (ŞEFFAF) takip imleci.
 * Arapça sağdan sola (RTL) hareke ve harf birleşimlerini eksiksiz tarayarak doğru kelime kutusunu bulur;
 * aynı zamanda aktif kelimenin Y konumunu bildirerek sayfanın imleçle birlikte kaymasını sağlar.
 */
private fun Modifier.glidingTranslucentWordCursor(
    layoutResult: TextLayoutResult?,
    activeWordRange: IntRange?,
    cursorColor: Color,
    onActiveCursorLocalY: ((Float) -> Unit)? = null
): Modifier = composed {
    val targetRect = remember(layoutResult, activeWordRange) {
        val lr = layoutResult ?: return@remember null
        val range = activeWordRange ?: return@remember null
        val textLen = lr.layoutInput.text.length
        if (range.first < 0 || range.last >= textLen) return@remember null

        val line = runCatching { lr.getLineForOffset(range.first) }.getOrNull() ?: return@remember null
        val lineEnd = runCatching { lr.getLineEnd(line, visibleEnd = true) }.getOrDefault(textLen)
        val safeLast = range.last.coerceAtMost((lineEnd - 1).coerceAtLeast(range.first))

        var minLeft = Float.POSITIVE_INFINITY
        var maxRight = Float.NEGATIVE_INFINITY
        for (i in range.first..safeLast) {
            val charLine = runCatching { lr.getLineForOffset(i) }.getOrDefault(-1)
            if (charLine != line) continue
            val b = runCatching { lr.getBoundingBox(i) }.getOrNull()
            if (b != null && b.width > 0.5f) {
                if (b.left < minLeft) minLeft = b.left
                if (b.right > maxRight) maxRight = b.right
            }
        }

        if (!minLeft.isFinite() || !maxRight.isFinite() || (maxRight - minLeft) < 4f) {
            val x1 = runCatching { lr.getHorizontalPosition(range.first, usePrimaryDirection = true) }.getOrNull()
            val endOffset = (safeLast + 1).coerceAtMost(lineEnd)
            val x2 = runCatching { lr.getHorizontalPosition(endOffset, usePrimaryDirection = true) }.getOrNull()
            if (x1 != null && x2 != null) {
                val lineLeft = runCatching { lr.getLineLeft(line) }.getOrDefault(0f)
                val lineRight = runCatching { lr.getLineRight(line) }.getOrDefault(lr.size.width.toFloat())
                minLeft = minOf(x1, x2).coerceIn(lineLeft, lineRight)
                maxRight = maxOf(x1, x2).coerceIn(lineLeft, lineRight)
            }
        }

        if (!minLeft.isFinite() || !maxRight.isFinite()) return@remember null
        val lineTop = lr.getLineTop(line)
        val lineBottom = lr.getLineBottom(line)
        val vTrim = (lineBottom - lineTop) * 0.08f
        androidx.compose.ui.geometry.Rect(
            left = minLeft,
            top = lineTop + vTrim,
            right = maxRight.coerceAtLeast(minLeft + 18f),
            bottom = (lineBottom - vTrim).coerceAtLeast(lineTop + 20f)
        )
    }

    LaunchedEffect(targetRect?.top) {
        val top = targetRect?.top ?: return@LaunchedEffect
        onActiveCursorLocalY?.invoke(top)
    }

    var lastRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    if (targetRect != null) lastRect = targetRect
    val ref = targetRect ?: lastRect

    val animSpec = tween<Float>(durationMillis = 110, easing = FastOutSlowInEasing)
    val animLeft by animateFloatAsState(targetValue = ref?.left ?: 0f, animationSpec = animSpec, label = "cLeft")
    val animTop by animateFloatAsState(targetValue = ref?.top ?: 0f, animationSpec = animSpec, label = "cTop")
    val animWidth by animateFloatAsState(targetValue = (ref?.width ?: 0f).coerceAtLeast(22f), animationSpec = animSpec, label = "cW")
    val animHeight by animateFloatAsState(targetValue = (ref?.height ?: 0f).coerceAtLeast(24f), animationSpec = animSpec, label = "cH")
    val animAlpha by animateFloatAsState(
        targetValue = if (targetRect != null) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "cAlpha"
    )

    this.drawWithContent {
        drawContent()
        if (animAlpha > 0.01f && ref != null) {
            val padX = 5.dp.toPx()
            val padY = 1.5.dp.toPx()
            val corner = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            val topLeft = Offset((animLeft - padX).coerceAtLeast(0f), (animTop - padY).coerceAtLeast(0f))
            val boxSize = Size(
                width = (animWidth + padX * 2f).coerceAtMost((size.width - topLeft.x).coerceAtLeast(16f)),
                height = (animHeight + padY * 2f).coerceAtMost((size.height - topLeft.y).coerceAtLeast(18f))
            )
            // Yarı saydam yumuşak dolgu (harfleri kapatmadan takip eden şeffaf imleç)
            drawRoundRect(
                color = cursorColor.copy(alpha = 0.25f * animAlpha),
                topLeft = topLeft,
                size = boxSize,
                cornerRadius = corner
            )
            // Net ve zarif yarı saydam çerçeve
            drawRoundRect(
                color = cursorColor.copy(alpha = 0.78f * animAlpha),
                topLeft = topLeft,
                size = boxSize,
                cornerRadius = corner,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
}

/**
 * Tek ayetlik Arapça metin (Ayet Bazında ve Akıcı Meal için — Türkiye imlâsı + Lafzatullah kırmızılı + gerçek senkron imleç).
 */
@Composable
private fun SingleAyahTrackedArabicText(
    cleanArabic: String,
    ayahNumberInSurah: Int,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    primaryText: Color,
    goldColor: Color,
    allahRed: Color,
    isPlaying: Boolean,
    activeWord1Based: Int?,
    cursorColor: Color,
    centered: Boolean = false
) {
    val formatted = remember(cleanArabic) { QuranRepository.formatTurkishMushafArabic(cleanArabic) }
    val words = remember(formatted) { formatted.trim().split(Regex("\\s+")).filter { it.isNotEmpty() } }
    val targetWord1 = if (isPlaying) activeWord1Based else null

    val (annotated, activeWordRange) = remember(words, targetWord1, primaryText, goldColor, allahRed) {
        var range: IntRange? = null
        var realWordCounter = 0
        val str = buildAnnotatedString {
            words.forEach { w ->
                val isWaqf = QuranRepository.isStandaloneWaqfToken(w)
                if (!isWaqf) realWordCounter++
                val isAllah = QuranRepository.isLafzatullahWord(w)
                val isWordActive = !isWaqf && targetWord1 != null && realWordCounter == targetWord1
                val start = length
                withStyle(SpanStyle(color = if (isAllah) allahRed else primaryText)) {
                    append(w)
                }
                if (isWordActive && length > start) range = start until length
                append(" ")
            }
            withStyle(SpanStyle(color = goldColor)) {
                append("﴿${toArabicDigits(ayahNumberInSurah)}﴾")
            }
        }
        str to range
    }

    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        fontFamily = mushafFont,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.92f).sp,
        textAlign = if (centered) TextAlign.Center else TextAlign.End,
        style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
        onTextLayout = { layoutResult = it },
        modifier = Modifier
            .fillMaxWidth()
            .glidingTranslucentWordCursor(layoutResult, activeWordRange, cursorColor)
    )
}

/**
 * Mushaf sayfası içindeki sure başlıklarını, ÜSTTE TEK SATIR Besmeleyi, Türkiye imlâsını,
 * Lafzatullah kırmızı vurgusunu ve gerçek zamanlamalı şeffaf takip imlecini çizer.
 */
@Composable
private fun MushafArabicSegmentsContent(
    segments: List<SurahSegment>,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    goldColor: Color,
    allahRed: Color,
    primaryText: Color,
    secondaryText: Color,
    highlightColor: Color,
    cursorColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    activeWord1Based: Int?,
    bookmarkedSurah: Int,
    bookmarkedAyah: Int,
    onTapAyah: (Int) -> Unit,
    onActiveCursorY: ((Float) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
        segments.forEach { seg ->
            var bodyAyahs = seg.ayahs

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
                        if (seg.surahNumber == 1) {
                            val isPlayingBism = firstAyah.globalNumber == playingAyahGlobal
                            val isSelBism = firstAyah.globalNumber == selectedAyahGlobal
                            val isBmBism = bookmarkedSurah == 1 && bookmarkedAyah == 1
                            var bismOffsetY by remember { mutableFloatStateOf(0f) }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { bismOffsetY = it.positionInParent().y }
                            ) {
                                StandaloneBismillahLine(
                                    mushafFont = mushafFont,
                                    fontSizeSp = fontSizeSp,
                                    primaryText = primaryText,
                                    allahRed = allahRed,
                                    goldColor = goldColor,
                                    ayahNumberSuffix = 1,
                                    isPlaying = isPlayingBism,
                                    activeWord1Based = if (isPlayingBism) activeWord1Based else null,
                                    cursorColor = cursorColor,
                                    isSelectedOrBookmarkedBg = when {
                                        isPlayingBism || isSelBism -> highlightColor
                                        isBmBism -> goldColor.copy(alpha = 0.16f)
                                        else -> Color.Unspecified
                                    },
                                    onClick = { onTapAyah(firstAyah.globalNumber) },
                                    onActiveCursorLocalY = { localY ->
                                        onActiveCursorY?.invoke(bismOffsetY + localY)
                                    }
                                )
                            }
                            bodyAyahs = seg.ayahs.drop(1)
                        } else {
                            StandaloneBismillahLine(
                                mushafFont = mushafFont,
                                fontSizeSp = fontSizeSp,
                                primaryText = primaryText,
                                allahRed = allahRed,
                                goldColor = goldColor,
                                ayahNumberSuffix = null
                            )
                        }
                    }
                }
            }

            if (bodyAyahs.isEmpty()) return@forEach

            val playingThisSegment = bodyAyahs.any { it.globalNumber == playingAyahGlobal }
            val effectiveWord1 = if (playingThisSegment) activeWord1Based else null

            val (annotated, activeWordRange) = remember(
                bodyAyahs,
                selectedAyahGlobal,
                playingAyahGlobal,
                effectiveWord1,
                bookmarkedSurah,
                bookmarkedAyah,
                primaryText,
                goldColor,
                allahRed,
                highlightColor
            ) {
                var range: IntRange? = null
                val str = buildAnnotatedString {
                    bodyAyahs.forEachIndexed { idx, ayah ->
                        val (_, cleanText) = QuranRepository.stripLeadingBismillah(ayah.surahNumber, ayah.numberInSurah, ayah.arabic)
                        val turkishText = QuranRepository.formatTurkishMushafArabic(cleanText)
                        val isPlayingThis = ayah.globalNumber == playingAyahGlobal
                        val isSelected = ayah.globalNumber == selectedAyahGlobal
                        val isBm = ayah.surahNumber == bookmarkedSurah && ayah.numberInSurah == bookmarkedAyah
                        val ayahBg = when {
                            isPlayingThis -> highlightColor
                            isSelected -> goldColor.copy(alpha = 0.16f)
                            isBm -> goldColor.copy(alpha = 0.20f)
                            else -> Color.Unspecified
                        }

                        val words = turkishText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                        var realWordCounter = 0

                        pushStringAnnotation(tag = "AYAH", annotation = ayah.globalNumber.toString())
                        words.forEach { w ->
                            val isWaqf = QuranRepository.isStandaloneWaqfToken(w)
                            if (!isWaqf) realWordCounter++
                            val isAllah = QuranRepository.isLafzatullahWord(w)
                            val isWordActive = isPlayingThis && !isWaqf && effectiveWord1 != null && realWordCounter == effectiveWord1
                            val start = length
                            withStyle(
                                SpanStyle(
                                    color = if (isAllah) allahRed else primaryText,
                                    background = ayahBg
                                )
                            ) {
                                append(w)
                            }
                            if (isWordActive && length > start) range = start until length
                            withStyle(SpanStyle(background = ayahBg)) {
                                append(" ")
                            }
                        }
                        withStyle(SpanStyle(color = goldColor, background = ayahBg)) {
                            append("﴿${toArabicDigits(ayah.numberInSurah)}﴾")
                        }
                        pop()
                        if (idx < bodyAyahs.lastIndex) {
                            append(" ")
                        }
                    }
                }
                str to range
            }

            var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
            var segOffsetY by remember { mutableFloatStateOf(0f) }

            Text(
                text = annotated,
                fontFamily = mushafFont,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * 1.80f).sp,
                textAlign = TextAlign.Justify,
                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                onTextLayout = { layoutResult = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { segOffsetY = it.positionInParent().y }
                    .glidingTranslucentWordCursor(
                        layoutResult = layoutResult,
                        activeWordRange = activeWordRange,
                        cursorColor = cursorColor,
                        onActiveCursorLocalY = { localY ->
                            onActiveCursorY?.invoke(segOffsetY + localY)
                        }
                    )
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
 * Geleneksel Mushaf Sure Başlığı (Serlevha) Şeridi — Kompakt & Zarif.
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
        shape = RoundedCornerShape(10.dp),
        color = goldColor.copy(alpha = 0.11f),
        border = BorderStroke(0.9.dp, goldColor.copy(alpha = 0.50f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "$surahNumber. $nameTr Suresi",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (ayahCount > 0) {
                    Text(text = "• $ayahCount ayet", fontSize = 10.sp, color = secondaryText, maxLines = 1)
                }
            }
            if (nameAr.isNotBlank()) {
                Text(
                    text = QuranRepository.formatTurkishMushafArabic(nameAr),
                    fontFamily = mushafFont,
                    fontSize = 19.sp,
                    color = goldColor
                )
            }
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
    mealFontSizeSp: Float,
    showSingleLabel: Boolean
) {
    val lineH = (mealFontSizeSp * 1.48f).sp
    when (mealSource) {
        MealSource.DIYANET -> {
            if (showSingleLabel) MealBlock("Diyanet İşleri", ayah.diyanet, primaryText, secondaryText, mealFontSizeSp)
            else Text(text = ayah.diyanet, fontSize = mealFontSizeSp.sp, lineHeight = lineH, color = primaryText)
        }
        MealSource.YAZIR -> {
            if (showSingleLabel) MealBlock("Elmalılı Hamdi Yazır", ayah.yazir, primaryText, secondaryText, mealFontSizeSp)
            else Text(text = ayah.yazir, fontSize = mealFontSizeSp.sp, lineHeight = lineH, color = primaryText)
        }
        MealSource.VAKFI -> {
            if (showSingleLabel) MealBlock("Türkiye Diyanet Vakfı", ayah.vakfi, primaryText, secondaryText, mealFontSizeSp)
            else Text(text = ayah.vakfi, fontSize = mealFontSizeSp.sp, lineHeight = lineH, color = primaryText)
        }
        MealSource.ALL -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MealBlock("Diyanet İşleri", ayah.diyanet, primaryText, secondaryText, mealFontSizeSp)
                MealBlock("Elmalılı Hamdi Yazır", ayah.yazir, primaryText, secondaryText, mealFontSizeSp)
                MealBlock("Türkiye Diyanet Vakfı", ayah.vakfi, primaryText, secondaryText, mealFontSizeSp)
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
private fun MealBlock(
    author: String,
    text: String,
    textColor: Color,
    subColor: Color,
    mealFontSizeSp: Float = 13.5f
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = author,
            fontSize = (mealFontSizeSp * 0.78f).coerceIn(10f, 16f).sp,
            fontWeight = FontWeight.Bold,
            color = subColor
        )
        Text(
            text = text,
            fontSize = mealFontSizeSp.sp,
            lineHeight = (mealFontSizeSp * 1.48f).sp,
            color = textColor
        )
    }
}

private fun toArabicDigits(n: Int): String {
    val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return n.toString().map { c -> if (c in '0'..'9') digits[c - '0'] else c }.joinToString("")
}
