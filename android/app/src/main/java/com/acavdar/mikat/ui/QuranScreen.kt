package com.acavdar.mikat.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.text.font.Font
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

internal val LocalQuranFontStyle = staticCompositionLocalOf { QuranFontStyle.HAMDULLAH }

/**
 * İkra Namaz / Iqra Salah — Kur'an-ı Kerim Okuyucu:
 * - Gerçek 604 sayfalık Türkiye / Diyanet Mushafı (1 sayfa = 1 ekran, tam ekran büyütme/küçültme)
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

    // Çoklu Hatim / Mukabele ve Cüz Dağıtımı durumu
    var selectedHatimId by remember { mutableStateOf<String?>(null) }
    var showCreateHatimDialog by remember { mutableStateOf(false) }
    var newHatimName by remember { mutableStateOf("") }
    var newHatimNote by remember { mutableStateOf("") }
    var renamingHatim by remember { mutableStateOf<HatimList?>(null) }
    var renameText by remember { mutableStateOf("") }
    var renameNote by remember { mutableStateOf("") }
    var deletingHatim by remember { mutableStateOf<HatimList?>(null) }
    var editingJuzTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var sharingHatimId by remember { mutableStateOf<String?>(null) }
    var importingHatimId by remember { mutableStateOf<String?>(null) }
    var importPasteText by remember { mutableStateOf("") }
    var resettingHatimId by remember { mutableStateOf<String?>(null) }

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

    BackHandler(enabled = activeTarget != null) {
        onFullscreenChanged(false)
        com.acavdar.mikat.notifications.StreamAudioPlayer.stop()
        activeTarget = null
    }

    BackHandler(enabled = activeTarget == null && browseTab == QuranBrowseTab.HATIM && selectedHatimId != null) {
        selectedHatimId = null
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
                jumpSurah = s.number
                jumpAyah = safeAyah
                initialMushafPage = targetAyahObj.page.coerceIn(1, 604)
            }
            is ReaderTarget.Juz -> {
                val jInfo = juzList.firstOrNull { it.juzNumber == target.juzNumber }
                val startPage = (jInfo?.startPage ?: 1).coerceIn(1, 604)
                val firstOnPage = allPagesMap[startPage]?.ayahs?.firstOrNull()
                jumpSurah = jInfo?.startSurah ?: (firstOnPage?.surahNumber ?: 1)
                jumpAyah = jInfo?.startAyah ?: (firstOnPage?.numberInSurah ?: 1)
                initialMushafPage = startPage
            }
            is ReaderTarget.Page -> {
                val safePage = target.pageNumber.coerceIn(1, 604)
                val pageAyahs = allPagesMap[safePage]?.ayahs ?: emptyList()
                jumpSurah = target.highlightSurah.takeIf { it > 0 } ?: (pageAyahs.firstOrNull()?.surahNumber ?: 1)
                jumpAyah = target.highlightAyah.takeIf { it > 0 } ?: (pageAyahs.firstOrNull()?.numberInSurah ?: 1)
                initialMushafPage = safePage
            }
        }

        val targetHatim = (target as? ReaderTarget.Juz)?.hatimId?.let { id ->
            hatimLists.firstOrNull { it.id == id }
        } ?: hatimLists.first()

        CompositionLocalProvider(LocalQuranFontStyle provides prefs.quranFontStyle) {
            QuranReaderView(
                sessionKey = readerSessionId,
                surahMap = surahMap,
                allPagesMap = allPagesMap,
                initialMushafPage = initialMushafPage,
                jumpSurah = jumpSurah,
                jumpAyah = jumpAyah,
                isJuzMode = target is ReaderTarget.Juz || target is ReaderTarget.Page,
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
                onMarkJuzCompleted = { juzNum ->
                    if (juzNum in 1..30 && juzNum !in targetHatim.completedJuz) {
                        val updated = hatimLists.map { h ->
                            if (h.id == targetHatim.id) h.copy(completedJuz = h.completedJuz + juzNum) else h
                        }
                        updateHatimLists(updated)
                    }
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
        }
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
        // 1) Kaldığım Yer (Ayraç — Tam İsabetli Açma + Tek Tıkla Kaldırma)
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
                onClick = {
                    onHapticTick(false)
                    openReader(ReaderTarget.Surah(1, 1))
                },
                shape = RoundedCornerShape(14.dp),
                color = extras.brassSoft.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, extras.brass.copy(alpha = 0.40f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extras.brass.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, extras.brass.copy(alpha = 0.45f)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                tint = extras.brass,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = IkraI18n.pick(lang, "Kaldığınız Yeri İşaretleyin (Ayraç)", "Save Your Place (Bookmark)"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = IkraI18n.pick(
                                lang,
                                "Kur'an okurken sağ üstteki Ayraç simgesine dokunarak kaldığınız ayeti kaydedin; buradan tek dokunuşla devam edin.",
                                "Tap the Bookmark icon in the top-right corner while reading to save your verse and resume here with one tap."
                            ),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Doğrudan Cüz veya Kur'an Sayfasına (1–604) Git — Hem Mushaf hem Mealli (Ayet Bazında) için!
        Surface(
            onClick = {
                onHapticTick(false)
                goToPageText = if (hasBookmark) bookmarkedPage.toString() else "1"
                showGoToPageDialog = true
            },
            shape = RoundedCornerShape(13.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.FindInPage, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = IkraI18n.pick(lang, "Doğrudan Cüz / Sayfaya Git (1–604)", "Go Directly to Juz / Page (1–604)"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                }
                Surface(shape = CircleShape, color = cs.primary.copy(alpha = 0.12f)) {
                    Text(
                        text = IkraI18n.pick(lang, "Seç ▾", "Pick ▾"),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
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
                                        text = QuranRepository.formatTurkishMushafArabic(surah.nameAr, prefs.quranFontStyle),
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
                                        onClick = {
                                            if (!isDone) {
                                                val primaryId = hatimLists.first().id
                                                updateHatimLists(hatimLists.map { h ->
                                                    if (h.id == primaryId) h.copy(completedJuz = h.completedJuz + juz.juzNumber) else h
                                                })
                                            }
                                            openReader(ReaderTarget.Juz(juz.juzNumber))
                                        },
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
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Text(
                                                        text = "S. ${juz.startPage}",
                                                        fontSize = 10.5.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = if (isDone) cs.primary else cs.onSurfaceVariant
                                                    )
                                                    if (isDone) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.CheckCircle,
                                                            contentDescription = "Tamamlandı",
                                                            tint = cs.primary,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "${juz.juzNumber}. Cüz",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = if (isDone) cs.primary else cs.onSurface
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
                                onClick = {
                                    if (!isDone) {
                                        val primaryId = hatimLists.first().id
                                        updateHatimLists(hatimLists.map { h ->
                                            if (h.id == primaryId) h.copy(completedJuz = h.completedJuz + juz.juzNumber) else h
                                        })
                                    }
                                    openReader(ReaderTarget.Juz(juz.juzNumber))
                                },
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
                                            Text(
                                                text = "${juz.juzNumber}. Cüz",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                color = if (isDone) cs.primary else cs.onSurface
                                            )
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
                                            IkraI18n.pick(lang, "Hatim & Cüz Dağıtımı", "Khatm & Juz Distribution"),
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Text(
                                            IkraI18n.pick(
                                                lang,
                                                "Kişisel veya grup hatmi oluşturun, cüzlere isim atayın ve WhatsApp'ta canlı paylaşın",
                                                "Create personal or group Khatm lists, assign Juz to people and share on WhatsApp"
                                            ),
                                            fontSize = 11.5.sp,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            newHatimName = ""
                                            newHatimNote = ""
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
                            val doneCount = hatim.completedJuz.count { it in 1..30 }
                            val takenCount = hatim.takenNotDoneCount
                            val emptyCount = hatim.emptyCount
                            val hasAssignees = hatim.juzAssignees.isNotEmpty()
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
                                                if (hatim.note.isNotBlank()) {
                                                    Text(
                                                        text = "🤲 ${hatim.note}",
                                                        fontSize = 11.sp,
                                                        color = extras.brass,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = when {
                                                        doneCount == 30 -> "Tamamlandı 🎉 (30 / 30 Cüz)"
                                                        hasAssignees -> "$doneCount Okundu • $takenCount Alındı • $emptyCount Boş"
                                                        else -> "$doneCount / 30 Cüz • %$pct tamamlandı"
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
                                                    renameNote = hatim.note
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Düzenle", tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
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

                                    DualProgressHatimBar(
                                        doneCount = doneCount,
                                        takenCount = takenCount,
                                        doneColor = cs.primary,
                                        takenColor = extras.brass,
                                        trackColor = cs.primary.copy(alpha = 0.14f),
                                        height = 8.dp
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val doneCount = activeHatim.completedJuz.count { it in 1..30 }
                    val takenCount = activeHatim.takenNotDoneCount
                    val emptyCount = activeHatim.emptyCount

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
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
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
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = activeHatim.name,
                                                        fontFamily = FontFamily.Serif,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 16.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            renamingHatim = activeHatim
                                                            renameText = activeHatim.name
                                                            renameNote = activeHatim.note
                                                        },
                                                        modifier = Modifier.size(26.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Edit,
                                                            contentDescription = "Hatimi Düzenle",
                                                            tint = cs.onSurfaceVariant,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                                if (activeHatim.note.isNotBlank()) {
                                                    Text(
                                                        text = "🤲 ${activeHatim.note}",
                                                        fontSize = 11.5.sp,
                                                        color = extras.brass,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                } else {
                                                    Text(
                                                        text = IkraI18n.pick(
                                                            lang,
                                                            "Kişi atamak veya işaretlemek için cüz kutusuna dokunun",
                                                            "Tap any Juz tile to assign a reader or mark completed"
                                                        ),
                                                        fontSize = 11.sp,
                                                        color = cs.onSurfaceVariant
                                                    )
                                                }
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

                                    // 3 durumlu canlı özet rozetleri: Okundu / Alındı / Boş
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = cs.primary.copy(alpha = 0.12f),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "✅ $doneCount Okundu",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = cs.primary,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = extras.brassSoft,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "⏳ $takenCount Alındı",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = extras.brass,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = extras.subtleSurface,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "⬜ $emptyCount Boş",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = cs.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                                            )
                                        }
                                    }

                                    DualProgressHatimBar(
                                        doneCount = doneCount,
                                        takenCount = takenCount,
                                        doneColor = cs.primary,
                                        takenColor = extras.brass,
                                        trackColor = cs.primary.copy(alpha = 0.14f),
                                        height = 9.dp
                                    )

                                    // WhatsApp Canlı Liste Paylaşımı + Mesajdan Güncelleme
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                onHapticTick(false)
                                                sharingHatimId = activeHatim.id
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp)
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                IkraI18n.pick(lang, "WhatsApp Paylaş", "Share List"),
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onHapticTick(false)
                                                importPasteText = ""
                                                importingHatimId = activeHatim.id
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp)
                                        ) {
                                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                IkraI18n.pick(lang, "Mesajdan Güncelle", "Import Reply"),
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = when {
                                                doneCount == 30 -> "Maşallah! ${activeHatim.name} tamamlandı 🎉"
                                                emptyCount == 0 -> "Tüm cüzler dağıtıldı • ${30 - doneCount} cüz okunuyor"
                                                else -> "Dağıtılacak: $emptyCount boş cüz • Kalan: ${30 - doneCount} cüz"
                                            },
                                            fontSize = 11.5.sp,
                                            color = extras.brass,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (doneCount > 0 || activeHatim.juzAssignees.isNotEmpty()) {
                                            TextButton(
                                                onClick = { resettingHatimId = activeHatim.id },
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
                                    val assignee = activeHatim.juzAssignees[juzNum]?.trim().orEmpty()
                                    val taken = !done && assignee.isNotBlank()
                                    val jInfo = juzList.firstOrNull { it.juzNumber == juzNum }
                                    val tileBg = when {
                                        done -> cs.primary
                                        taken -> extras.brassSoft
                                        else -> cs.surface
                                    }
                                    val tileBorderColor = when {
                                        done -> cs.primary
                                        taken -> extras.brass
                                        else -> extras.border
                                    }
                                    Surface(
                                        onClick = {
                                            onHapticTick(false)
                                            editingJuzTarget = activeHatim.id to juzNum
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = tileBg,
                                        border = BorderStroke(if (taken) 1.25.dp else 1.dp, tileBorderColor),
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 88.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 8.dp),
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
                                                text = assignee.ifBlank { jInfo?.startSurahNameTr ?: "" },
                                                fontSize = if (assignee.isNotBlank()) 11.sp else 10.sp,
                                                fontWeight = if (assignee.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                                color = when {
                                                    done -> Color.White.copy(alpha = 0.92f)
                                                    taken -> extras.brass
                                                    else -> cs.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Text(
                                                    text = when {
                                                        done -> "Okundu ✓"
                                                        taken -> "Alındı ⏳"
                                                        else -> "Boş ⬜"
                                                    },
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = when {
                                                        done -> extras.heroAccent
                                                        taken -> extras.brass
                                                        else -> cs.onSurfaceVariant
                                                    },
                                                    maxLines = 1
                                                )
                                                Surface(
                                                    onClick = {
                                                        openReader(ReaderTarget.Juz(juzNum, activeHatim.id))
                                                    },
                                                    shape = CircleShape,
                                                    color = when {
                                                        done -> Color.White.copy(alpha = 0.2f)
                                                        taken -> extras.brass.copy(alpha = 0.18f)
                                                        else -> cs.primary.copy(alpha = 0.1f)
                                                    }
                                                ) {
                                                    Text(
                                                        text = "Oku",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = when {
                                                            done -> Color.White
                                                            taken -> extras.brass
                                                            else -> cs.primary
                                                        },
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
        val primaryHatim = hatimLists.first()
        GoToMushafPageDialog(
            initialText = goToPageText,
            allPagesMap = allPagesMap,
            completedJuz = primaryHatim.completedJuz,
            lang = lang,
            onDismiss = { showGoToPageDialog = false },
            onConfirm = { p ->
                showGoToPageDialog = false
                val targetJuz = allPagesMap[p]?.juzNumber
                if (targetJuz != null && targetJuz in 1..30 && targetJuz !in primaryHatim.completedJuz) {
                    updateHatimLists(hatimLists.map { h ->
                        if (h.id == primaryHatim.id) h.copy(completedJuz = h.completedJuz + targetJuz) else h
                    })
                }
                openReader(ReaderTarget.Page(p))
            }
        )
    }

    if (showCreateHatimDialog) {
        val suggestions = listOf("Aile Hatmi", "Cuma Hatmi", "Ramazan Mukabelesi", "Şehitlerimizin Ruhuna")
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
                        placeholder = { Text("Ör. Aile Hatmi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newHatimNote,
                        onValueChange = { newHatimNote = it },
                        label = { Text(IkraI18n.pick(lang, "Niyet / Açıklama (İsteğe Bağlı)", "Intention / Note (Optional)")) },
                        placeholder = { Text("Ör. Bitiş: Cuma akşamı, dua saati 21:00") },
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
                            completedJuz = emptySet(),
                            note = newHatimNote.trim(),
                            juzAssignees = emptyMap()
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
            title = { Text(IkraI18n.pick(lang, "Hatim Bilgilerini Düzenle", "Edit Khatm Details"), fontFamily = FontFamily.Serif, fontSize = 17.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text(IkraI18n.pick(lang, "Hatim Adı", "List Name")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = renameNote,
                        onValueChange = { renameNote = it },
                        label = { Text(IkraI18n.pick(lang, "Niyet / Açıklama (İsteğe Bağlı)", "Intention / Note (Optional)")) },
                        placeholder = { Text("Ör. Merhum ... ruhuna") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotEmpty()) {
                            updateHatimLists(hatimLists.map {
                                if (it.id == targetHatim.id) it.copy(name = trimmed, note = renameNote.trim()) else it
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
                Text("“${targetHatim.name}” listesi, kişi dağılımı ve cüz işaretleri silinsin mi?")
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

    // Cüz Kişi Atama & 3-Durumlu İşaretleme Diyaloğu
    editingJuzTarget?.let { (hatimId, juzNum) ->
        val targetHatim = hatimLists.firstOrNull { it.id == hatimId }
        if (targetHatim != null) {
            val jInfo = juzList.firstOrNull { it.juzNumber == juzNum }
            JuzAssignDialog(
                hatim = targetHatim,
                juzNum = juzNum,
                surahStartName = jInfo?.startSurahNameTr.orEmpty(),
                lang = lang,
                onDismiss = { editingJuzTarget = null },
                onReadJuz = {
                    editingJuzTarget = null
                    openReader(ReaderTarget.Juz(juzNum, targetHatim.id))
                },
                onSave = { personName, isDone ->
                    val trimmedName = personName.trim()
                    updateHatimLists(hatimLists.map { h ->
                        if (h.id == targetHatim.id) {
                            val nextDone = if (isDone) h.completedJuz + juzNum else h.completedJuz - juzNum
                            val nextAssignees = h.juzAssignees.toMutableMap()
                            if (trimmedName.isNotEmpty()) {
                                nextAssignees[juzNum] = trimmedName
                            } else {
                                nextAssignees.remove(juzNum)
                            }
                            h.copy(completedJuz = nextDone, juzAssignees = nextAssignees.toMap())
                        } else h
                    })
                    editingJuzTarget = null
                }
            )
        } else {
            editingJuzTarget = null
        }
    }

    // WhatsApp Canlı Hatim Listesi Paylaşım Diyaloğu
    sharingHatimId?.let { hatimId ->
        val targetHatim = hatimLists.firstOrNull { it.id == hatimId }
        if (targetHatim != null) {
            HatimShareDialog(
                hatim = targetHatim,
                lang = lang,
                onDismiss = { sharingHatimId = null },
                onShareWhatsApp = { text ->
                    shareHatimTextToWhatsApp(context, text)
                    sharingHatimId = null
                },
                onCopy = { text ->
                    copyHatimTextToClipboard(context, text)
                }
            )
        } else {
            sharingHatimId = null
        }
    }

    // WhatsApp Mesajından Otomatik Güncelleme Diyaloğu
    importingHatimId?.let { hatimId ->
        val targetHatim = hatimLists.firstOrNull { it.id == hatimId }
        if (targetHatim != null) {
            HatimImportDialog(
                hatim = targetHatim,
                pasteText = importPasteText,
                onPasteTextChange = { importPasteText = it },
                lang = lang,
                onPasteFromClipboard = {
                    val clip = readClipboardText(context)
                    if (clip.isBlank()) {
                        Toast.makeText(context, "Panoda yapıştırılacak metin bulunamadı.", Toast.LENGTH_SHORT).show()
                    } else {
                        importPasteText = clip
                    }
                },
                onDismiss = { importingHatimId = null },
                onApply = { updatedHatim, changedCount ->
                    updateHatimLists(hatimLists.map { if (it.id == targetHatim.id) updatedHatim else it })
                    Toast.makeText(context, "$changedCount cüz başarıyla güncellendi ✓", Toast.LENGTH_SHORT).show()
                    importingHatimId = null
                }
            )
        } else {
            importingHatimId = null
        }
    }

    // Güvenli Sıfırlama Onay Diyaloğu
    resettingHatimId?.let { hatimId ->
        val targetHatim = hatimLists.firstOrNull { it.id == hatimId }
        if (targetHatim != null) {
            AlertDialog(
                onDismissRequest = { resettingHatimId = null },
                title = { Text("Hatim Listesini Sıfırla", fontFamily = FontFamily.Serif, fontSize = 17.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "“${targetHatim.name}” için nasıl sıfırlama yapmak istersiniz?",
                            fontSize = 13.sp,
                            color = cs.onSurfaceVariant
                        )
                        if (targetHatim.completedJuz.isNotEmpty() && targetHatim.juzAssignees.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    updateHatimLists(hatimLists.map {
                                        if (it.id == targetHatim.id) it.copy(completedJuz = emptySet()) else it
                                    })
                                    resettingHatimId = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Sadece Okundu Tiklerini Sıfırla (İsimler Kalsın)", fontSize = 12.sp)
                            }
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = cs.error),
                            onClick = {
                                updateHatimLists(hatimLists.map {
                                    if (it.id == targetHatim.id) {
                                        it.copy(completedJuz = emptySet(), juzAssignees = emptyMap())
                                    } else it
                                })
                                resettingHatimId = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Tüm İsimleri ve İşaretleri Temizle", fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { resettingHatimId = null }) {
                        Text(IkraI18n.pick(lang, "Vazgeç", "Cancel"))
                    }
                }
            )
        } else {
            resettingHatimId = null
        }
    }
}

private enum class JuzStatusChoice { EMPTY, TAKEN, DONE }

@Composable
private fun DualProgressHatimBar(
    doneCount: Int,
    takenCount: Int,
    doneColor: Color,
    takenColor: Color,
    trackColor: Color,
    height: androidx.compose.ui.unit.Dp
) {
    val doneFraction = (doneCount / 30f).coerceIn(0f, 1f)
    val allocatedFraction = ((doneCount + takenCount) / 30f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        if (allocatedFraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(allocatedFraction)
                    .clip(CircleShape)
                    .background(takenColor.copy(alpha = 0.72f))
            )
        }
        if (doneFraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(doneFraction)
                    .clip(CircleShape)
                    .background(doneColor)
            )
        }
    }
}

@Composable
private fun JuzAssignDialog(
    hatim: HatimList,
    juzNum: Int,
    surahStartName: String,
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onReadJuz: () -> Unit,
    onSave: (personName: String, isDone: Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val initialDone = juzNum in hatim.completedJuz
    val initialPerson = hatim.juzAssignees[juzNum].orEmpty()

    var personText by remember(hatim.id, juzNum) { mutableStateOf(initialPerson) }
    var status by remember(hatim.id, juzNum) {
        mutableStateOf(
            when {
                initialDone -> JuzStatusChoice.DONE
                initialPerson.isNotBlank() -> JuzStatusChoice.TAKEN
                else -> JuzStatusChoice.EMPTY
            }
        )
    }

    val existingPeople = remember(hatim.juzAssignees) {
        hatim.juzAssignees.values
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "$juzNum. Cüz",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                if (surahStartName.isNotBlank()) {
                    Text(
                        text = "Başlangıç: $surahStartName Suresi",
                        fontSize = 11.5.sp,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = personText,
                    onValueChange = { next ->
                        personText = next
                        if (next.isNotBlank() && status == JuzStatusChoice.EMPTY) {
                            status = JuzStatusChoice.TAKEN
                        } else if (next.isBlank() && status == JuzStatusChoice.TAKEN) {
                            status = JuzStatusChoice.EMPTY
                        }
                    },
                    label = { Text(IkraI18n.pick(lang, "Okuyacak Kişi (İsteğe Bağlı)", "Reader Name (Optional)")) },
                    placeholder = { Text("Ör. Ahmet, Ayşe Teyze, Ben") },
                    singleLine = true,
                    trailingIcon = {
                        if (personText.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    personText = ""
                                    if (status == JuzStatusChoice.TAKEN) status = JuzStatusChoice.EMPTY
                                }
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Temizle", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (existingPeople.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Bu hatimdeki kişiler (hızlı seç):",
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            existingPeople.forEach { person ->
                                AssistChip(
                                    onClick = {
                                        personText = person
                                        if (status == JuzStatusChoice.EMPTY) status = JuzStatusChoice.TAKEN
                                    },
                                    label = { Text(person, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Cüz Durumu",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val options = listOf(
                        Triple(JuzStatusChoice.EMPTY, "⬜ Boş", cs.onSurfaceVariant),
                        Triple(JuzStatusChoice.TAKEN, "⏳ Alındı", extras.brass),
                        Triple(JuzStatusChoice.DONE, "✅ Okundu", cs.primary)
                    )
                    options.forEach { (choice, label, accent) ->
                        val selected = status == choice
                        Surface(
                            onClick = {
                                status = choice
                                if (choice == JuzStatusChoice.EMPTY) {
                                    personText = ""
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent.copy(alpha = 0.16f) else cs.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) accent else extras.border
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else cs.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onReadJuz,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Bu Cüzü Mushafta Oku", fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalName = if (status == JuzStatusChoice.EMPTY) "" else personText.trim()
                    val finalDone = status == JuzStatusChoice.DONE
                    onSave(finalName, finalDone)
                }
            ) {
                Text(IkraI18n.pick(lang, "Kaydet", "Save"))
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
private fun HatimShareDialog(
    hatim: HatimList,
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onShareWhatsApp: (String) -> Unit,
    onCopy: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    var onlyEmpty by remember(hatim.id) { mutableStateOf(false) }
    val shareText = remember(hatim, onlyEmpty) {
        HatimShareCodec.formatForWhatsApp(hatim, onlyRemainingEmpty = onlyEmpty)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                IkraI18n.pick(lang, "WhatsApp Canlı Hatim Listesi", "WhatsApp Live Khatm List"),
                fontFamily = FontFamily.Serif,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { onlyEmpty = false },
                        shape = RoundedCornerShape(10.dp),
                        color = if (!onlyEmpty) cs.primary else cs.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Tüm Liste (30)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!onlyEmpty) Color.White else cs.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                        )
                    }
                    Surface(
                        onClick = { onlyEmpty = true },
                        shape = RoundedCornerShape(10.dp),
                        color = if (onlyEmpty) cs.primary else cs.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Sadece Boşlar (${hatim.emptyCount})",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (onlyEmpty) Color.White else cs.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.subtleSurface,
                    border = BorderStroke(1.dp, extras.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 230.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = shareText,
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            color = cs.onSurface
                        )
                    }
                }

                Text(
                    text = "Grupta okuyanlar listeyi kopyalayıp cüzünün yanına adını / ✅ yazıp paylaştığında, o mesajı 'Mesajdan Güncelle' ile tek dokunuşla buraya aktarabilirsiniz.",
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = cs.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCopy(shareText) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Kopyala", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onShareWhatsApp(shareText) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.35f)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("WhatsApp'ta Paylaş", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(IkraI18n.pick(lang, "Kapat", "Close"))
            }
        }
    )
}

@Composable
private fun HatimImportDialog(
    hatim: HatimList,
    pasteText: String,
    onPasteTextChange: (String) -> Unit,
    lang: AppLanguage,
    onPasteFromClipboard: () -> Unit,
    onDismiss: () -> Unit,
    onApply: (HatimList, Int) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val (previewHatim, changedCount) = remember(hatim, pasteText) {
        if (pasteText.isBlank()) hatim to 0
        else HatimShareCodec.parseWhatsAppUpdate(hatim, pasteText)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                IkraI18n.pick(lang, "WhatsApp Mesajından Güncelle", "Update from WhatsApp Message"),
                fontFamily = FontFamily.Serif,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Gruptan kopyaladığınız tam listeyi veya tek satırlık yanıtları (ör. “5. Cüz: Mehmet ✅” veya “8. Cüz: Ayşe”) aşağıya yapıştırın:",
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = cs.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onPasteFromClipboard,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Panodan Yapıştır", fontSize = 12.sp)
                }

                OutlinedTextField(
                    value = pasteText,
                    onValueChange = onPasteTextChange,
                    placeholder = { Text("1. Cüz: Ahmet ✅\n2. Cüz: Zeynep ⏳\n3. Cüz: Boş ⬜", fontSize = 12.sp) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )

                if (pasteText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (changedCount > 0) cs.primary.copy(alpha = 0.12f) else extras.warnSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (changedCount > 0) {
                                "✓ $changedCount cüz güncellenecek (${previewHatim.completedJuz.size} Okundu • ${previewHatim.takenNotDoneCount} Alındı • ${previewHatim.emptyCount} Boş)"
                            } else {
                                "Mesajda yeni bir değişiklik algılanmadı. Örnek: 5. Cüz: Mehmet ✅"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (changedCount > 0) cs.primary else extras.warn,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = changedCount > 0,
                onClick = { onApply(previewHatim, changedCount) }
            ) {
                Text(IkraI18n.pick(lang, "Listeyi Güncelle", "Apply Update"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(IkraI18n.pick(lang, "İptal", "Cancel"))
            }
        }
    )
}

private fun shareHatimTextToWhatsApp(context: Context, text: String) {
    val baseIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }

    // Yüklü WhatsApp paketlerini kontrol et (<queries> ile Android 11+ uyumlu)
    val resolvedWhatsappIntents = listOf("com.whatsapp", "com.whatsapp.w4b").mapNotNull { pkg ->
        val candidate = Intent(baseIntent).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val canHandle = runCatching {
            candidate.resolveActivity(context.packageManager) != null
        }.getOrDefault(false)
        if (canHandle) candidate else null
    }

    // Tek WhatsApp kuruluysa doğrudan aç; birden fazla (WhatsApp + Business) veya hiçbiri yoksa Paylaş menüsünü aç
    if (resolvedWhatsappIntents.size == 1) {
        val launchedDirect = runCatching {
            context.startActivity(resolvedWhatsappIntents.first())
            true
        }.getOrDefault(false)
        if (launchedDirect) return
    }

    val launchedChooser = runCatching {
        val chooser = Intent.createChooser(baseIntent, "Hatim Listesini Paylaş").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    if (!launchedChooser) {
        copyHatimTextToClipboard(context, text)
    }
}

private fun copyHatimTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("Hatim Listesi", text))
    Toast.makeText(context, "Hatim listesi panoya kopyalandı ✓", Toast.LENGTH_SHORT).show()
}

private fun readClipboardText(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
    val clip = cm.primaryClip ?: return ""
    if (clip.itemCount <= 0) return ""
    return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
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

@Composable
private fun GoToMushafPageDialog(
    initialText: String,
    allPagesMap: Map<Int, MushafPageGroup>,
    completedJuz: Set<Int> = emptySet(),
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var text by remember(initialText) { mutableStateOf(initialText) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in 1..604

    val initialPageInt = initialText.trim().toIntOrNull()?.coerceIn(1, 604) ?: 1
    val initialJuz = allPagesMap[initialPageInt]?.juzNumber ?: 1
    var selectedJuz by remember(initialText) { mutableIntStateOf(initialJuz) }

    val pagesByJuz = remember(allPagesMap) {
        val map = HashMap<Int, MutableList<Int>>()
        for (p in 1..604) {
            val j = allPagesMap[p]?.juzNumber ?: 1
            map.getOrPut(j) { ArrayList() }.add(p)
        }
        map
    }
    val juzPages = pagesByJuz[selectedJuz].orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                IkraI18n.pick(lang, "Cüz & Sayfaya Git (1–604)", "Go to Juz & Page (1–604)"),
                fontFamily = FontFamily.Serif,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { s ->
                        val clean = s.filter { it.isDigit() }.take(3)
                        text = clean
                        clean.toIntOrNull()?.takeIf { it in 1..604 }?.let { pg ->
                            allPagesMap[pg]?.juzNumber?.let { selectedJuz = it }
                        }
                    },
                    label = { Text(IkraI18n.pick(lang, "Doğrudan Sayfa Numarası (1–604)", "Direct Page Number (1–604)"), fontSize = 12.sp) },
                    placeholder = { Text("Ör. 10 veya 440") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (valid && parsed != null) onConfirm(parsed) }),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = IkraI18n.pick(lang, "Cüz Seç (1–30):", "Select Juz (1–30):"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..30).forEach { j ->
                        val isSel = j == selectedJuz
                        val isDone = j in completedJuz
                        val chipBg = when {
                            isSel -> cs.primary
                            isDone -> cs.primary.copy(alpha = 0.16f)
                            else -> cs.surfaceVariant.copy(alpha = 0.6f)
                        }
                        val chipFg = when {
                            isSel -> Color.White
                            isDone -> cs.primary
                            else -> cs.onSurface
                        }
                        Surface(
                            onClick = {
                                selectedJuz = j
                                pagesByJuz[j]?.firstOrNull()?.let { text = it.toString() }
                            },
                            shape = CircleShape,
                            color = chipBg,
                            border = if (isDone && !isSel) BorderStroke(1.dp, cs.primary.copy(alpha = 0.5f)) else null
                        ) {
                            Text(
                                text = if (isDone) "$j. Cüz ✓" else "$j. Cüz",
                                fontSize = 11.5.sp,
                                fontWeight = if (isSel || isDone) FontWeight.Bold else FontWeight.Medium,
                                color = chipFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (juzPages.isNotEmpty()) {
                    Text(
                        text = IkraI18n.pick(
                            lang,
                            "$selectedJuz. Cüz'ün Sayfaları (1–${juzPages.size} • Kur'an S.${juzPages.first()}–${juzPages.last()}):",
                            "Juz $selectedJuz Pages (1–${juzPages.size} • Mushaf P.${juzPages.first()}–${juzPages.last()}):"
                        ),
                        fontSize = 11.5.sp,
                        color = cs.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        juzPages.withIndex().toList().chunked(5).forEach { rowPages ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowPages.forEach { (idxInJuz, pg) ->
                                    val inJuzNum = idxInJuz + 1
                                    val isCurrent = pg == parsed
                                    Surface(
                                        onClick = { onConfirm(pg) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isCurrent) cs.primary else cs.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.weight(1f).height(42.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "$inJuzNum.",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isCurrent) Color.White else cs.onSurface
                                            )
                                            Text(
                                                text = "S.$pg",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 9.5.sp,
                                                color = if (isCurrent) Color.White.copy(alpha = 0.85f) else cs.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                repeat(5 - rowPages.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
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
    surahMap: Map<Int, QuranSurah>,
    allPagesMap: Map<Int, MushafPageGroup>,
    initialMushafPage: Int,
    jumpSurah: Int,
    jumpAyah: Int,
    isJuzMode: Boolean,
    activeHatim: HatimList,
    onToggleJuzInHatim: (Int) -> Unit,
    onMarkJuzCompleted: (Int) -> Unit = {},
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

    // Her açılışta önce temiz Mushaf açılır; tek tıkla aynı sayfada Ayet Bazında Meal açılıp kapatılır!
    var showMeal by remember(sessionKey) { mutableStateOf(false) }

    var reciterMenuExpanded by remember { mutableStateOf(false) }
    var mealMenuExpanded by remember { mutableStateOf(false) }
    var fontMenuExpanded by remember { mutableStateOf(false) }
    var pageMenuExpanded by remember { mutableStateOf(false) }
    var showGoToPageDialog by remember { mutableStateOf(false) }

    // A- / A+ büyütme-küçültme işlemi Türkçe mealleri ve okunuşu da orantılı büyütüp küçültür!
    val mealFontSizeSp = (prefs.quranFontSizeSp * 0.58f).coerceIn(12f, 24f)
    val translitFontSizeSp = (prefs.quranFontSizeSp * 0.52f).coerceIn(11f, 21f)

    // Mushaf'ta veya Meal'de dokunularak başlangıç seçilen ayet + Mushaf'ta tek ayet hızlı meal penceresi
    var selectedAyahGlobal by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var quickMealAyah by remember { mutableStateOf<QuranAyah?>(null) }

    var extraMealsTarget by remember { mutableStateOf<QuranAyah?>(null) }
    var extraMealsLoading by remember { mutableStateOf(false) }
    var extraMealsList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    // Gerçek milisaniye bazlı kelime-kelime ses takip durumu (Quran.com QDC)
    var liveSyncedWord1Based by remember { mutableStateOf<Int?>(null) }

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

    // TEK VE BİRLEŞİK 604 SAYFALIK MEDİNE MUSHAF PAGER (Hem Mushaf hem Ayet Bazında Meal aynı sayfada!)
    val mushafPagerState = rememberPagerState(
        initialPage = (initialMushafPage - 1).coerceIn(0, 603),
        pageCount = { 604 }
    )
    val currentMushafPageNum = mushafPagerState.currentPage + 1
    val currentMushafPageGroup = allPagesMap[currentMushafPageNum]
    val currentJuzNum = (currentMushafPageGroup?.juzNumber ?: 1).coerceIn(1, 30)

    LaunchedEffect(sessionKey) {
        val targetPg = (initialMushafPage - 1).coerceIn(0, 603)
        if (mushafPagerState.currentPage != targetPg) {
            runCatching { mushafPagerState.scrollToPage(targetPg) }
        }
    }

    // Tüm Kur'an ayetlerini global sıraya göre tek seferde tut (604 sayfa boyunca kesintisiz tilavet için)
    val allAyahsOrdered = remember(allPagesMap) {
        (1..604).flatMap { pg -> allPagesMap[pg]?.ayahs ?: emptyList() }
    }
    val allAyahIndexByGlobal = remember(allAyahsOrdered) {
        allAyahsOrdered.withIndex().associate { it.value.globalNumber to it.index }
    }
    val ayahBySurahAndNum = remember(allAyahsOrdered) {
        allAyahsOrdered.associateBy { it.surahNumber to it.numberInSurah }
    }

    val isPlayingSurahBismillah = playback.activeKey?.startsWith("quran_bism_") == true
    val activePlayingGlobal = playback.activeKey
        ?.removePrefix("quran_bism_")
        ?.removePrefix("quran_")
        ?.toIntOrNull()

    // 35ms gerçek milisaniye kelime takip döngüsü (tek ayet MP3'ünün 0ms'den başlayan konumu + QDC/Muaykli stüdyo segmentleri)
    LaunchedEffect(activePlayingGlobal, isPlayingSurahBismillah, prefs.quranReciter, playback.isPlaying) {
        val gNum = activePlayingGlobal
        if (gNum == null || !playback.isPlaying) {
            liveSyncedWord1Based = null
            return@LaunchedEffect
        }
        val ayahObj = allAyahIndexByGlobal[gNum]?.let { allAyahsOrdered[it] } ?: run {
            liveSyncedWord1Based = null
            return@LaunchedEffect
        }
        val reciter = prefs.quranReciter
        if (!reciter.hasWordTimings) {
            liveSyncedWord1Based = null
            return@LaunchedEffect
        }
        val timingSurah = if (isPlayingSurahBismillah) 1 else ayahObj.surahNumber
        val timingAyah = if (isPlayingSurahBismillah) 1 else ayahObj.numberInSurah
        val timing = withContext(Dispatchers.IO) {
            QuranRepository.fetchChapterAudioTiming(reciter, timingSurah, context)
        }
        val verseTiming = timing?.verses?.firstOrNull { it.ayahNumber == timingAyah }
        if (verseTiming == null) {
            liveSyncedWord1Based = null
            return@LaunchedEffect
        }
        while (true) {
            val posMs = StreamAudioPlayer.currentPositionMs()
            liveSyncedWord1Based = if (posMs >= 0L) {
                QuranRepository.findActiveWordInVerse(verseTiming, posMs)
            } else null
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

    // Birleşik tilavet motoru:
    // - Tevbe (9) ve Fâtiha (1) hariç her surenin 1. ayetinden başlarken önce hafızın kendi Besmele sesini çalar
    // - Ardından ayetin tam 0.000s başından devam eder; sayfa bitince sonraki sayfaya otomatik geçer!
    fun playFromGlobal(
        globalNumber: Int,
        reciterOverride: QuranReciter? = null,
        skipOpeningBismillah: Boolean = false
    ) {
        val idx = allAyahIndexByGlobal[globalNumber] ?: return
        val a = allAyahsOrdered[idx]
        val reciter = reciterOverride ?: prefs.quranReciter
        liveSyncedWord1Based = null

        val shouldPlayOpeningBismillah =
            !skipOpeningBismillah && a.numberInSurah == 1 && a.surahNumber != 1 && a.surahNumber != 9
        if (shouldPlayOpeningBismillah) {
            val bismAyah = allAyahsOrdered.firstOrNull()
            if (bismAyah != null) {
                val bismKey = "quran_bism_${a.globalNumber}"
                val bismUrl = QuranRepository.audioUrlForAyah(reciter, bismAyah)
                StreamAudioPlayer.playUrl(
                    context = context,
                    key = bismKey,
                    label = "${a.surahNameTr} • Besmele (${reciter.shortTr})",
                    url = bismUrl,
                    onCompleted = {
                        scope.launch {
                            playFromGlobal(a.globalNumber, reciter, skipOpeningBismillah = true)
                        }
                    }
                )
                return
            }
        }

        val key = "quran_${a.globalNumber}"
        val url = QuranRepository.audioUrlForAyah(reciter, a)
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
                        playFromGlobal(nextA.globalNumber, reciter, skipOpeningBismillah = false)
                    }
                }
            }
        )
    }

    // Açılan hedef ayet (aynı Mushaf sayfasında birden fazla sure varsa açılan surenin 1. ayetinden başlamak için)
    val openingTargetGlobal = remember(sessionKey, ayahBySurahAndNum, jumpSurah, jumpAyah) {
        ayahBySurahAndNum[jumpSurah to jumpAyah]?.globalNumber
    }

    // Kullanıcı başka bir sayfaya kaydırdığında eski sayfadaki seçili ayeti temizle
    LaunchedEffect(currentMushafPageNum) {
        val sel = selectedAyahGlobal
        if (sel != null && currentMushafPageGroup?.ayahs?.none { it.globalNumber == sel } == true) {
            selectedAyahGlobal = null
        }
    }

    fun startOrStopPlayback() {
        if (playback.activeKey != null) {
            liveSyncedWord1Based = null
            StreamAudioPlayer.stop()
            return
        }
        val pageAyahs = currentMushafPageGroup?.ayahs.orEmpty()
        val selOnPage = selectedAyahGlobal?.takeIf { g -> pageAyahs.any { it.globalNumber == g } }
        val openingOnPage = openingTargetGlobal?.takeIf { g -> pageAyahs.any { it.globalNumber == g } }
        val startGlobal = selOnPage
            ?: openingOnPage
            ?: pageAyahs.firstOrNull()?.globalNumber
            ?: return
        selectedAyahGlobal = null
        playFromGlobal(startGlobal)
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

    val activeWord1Based: Int? = if (activePlayingGlobal != null && playback.isPlaying) liveSyncedWord1Based else null

    val selectedAyah = selectedAyahGlobal?.let { g ->
        allAyahIndexByGlobal[g]?.let { allAyahsOrdered[it] }
    }

    // Üst başlık: hem Mushaf hem Meal modunda geçerli sayfanın suresini, cüzünü, sayfa numarasını ve okunan ayeti gösterir
    val liveHeaderTitle = currentMushafPageGroup?.ayahs
        ?.map { it.surahNameTr }
        ?.distinct()
        ?.joinToString(" • ")
        .orEmpty()
        .ifBlank { "Sayfa $currentMushafPageNum" }

    val activePlayingAyahObj = activePlayingGlobal?.let { g -> allAyahIndexByGlobal[g]?.let { allAyahsOrdered[it] } }
    val baseHeaderSub = "$currentJuzNum. Cüz • S.$currentMushafPageNum"
    val liveHeaderSub = if (activePlayingAyahObj != null) {
        "$baseHeaderSub • ${activePlayingAyahObj.numberInSurah}. Ayet"
    } else baseHeaderSub

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        // =========================================================================
        // SADE VE FERAH ÜST KONTROL ÇUBUĞU (Tam Ekran Modunda Tamamen Gizlenir!)
        // =========================================================================
        if (!isFullscreen) {
            Surface(color = cardBg, border = BorderStroke(0.75.dp, borderCol)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // SATIR 1: Geri • Başlık • [ Meali Göster / Meali Kapat ] • ☀️ 📜 🌙 Tema Simgeleri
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
                                    fontSize = 14.sp,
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

                        // ☀️ Beyaz • 📜 Mushaf • 🌙 Gece
                        ThemeSymbolStrip(
                            current = prefs.quranThemeMode,
                            accentColor = cs.primary,
                            onSelect = { mode ->
                                onHapticTick(false)
                                onUpdatePrefs(prefs.copy(quranThemeMode = mode))
                            }
                        )
                    }

                    // SATIR 2: TEK VE ŞIK [ ▶ | Hafız ▾ ] + [ Hat ▾ / Meal ▾ ] + BÜYÜK [ A- ][ A+ ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // TEKİL YAŞLI DOSTU DİNLEME + HAFIZ SEÇİM KUTUSU (40dp ferah yükseklik)
                        Box(modifier = Modifier.weight(1.1f)) {
                            val isActiveAudio = playback.activeKey != null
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
                                            if (playback.isLoading) {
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

                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clickable { reciterMenuExpanded = !reciterMenuExpanded }
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = prefs.quranReciter.shortTr,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isActiveAudio) cs.primary else primaryText,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = if (reciterMenuExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Hafız Seç",
                                            tint = secondaryText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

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
                                                playFromGlobal(curGlobal, rec)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Meal Açıkken: Meal Kaynağı (+ Okunuş & Hat) | Mushaf'ta: Türkiye Hat Seçicisi
                        if (showMeal) {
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
                                    modifier = Modifier.widthIn(min = 235.dp)
                                ) {
                                    MealSource.entries.forEach { ms ->
                                        CompactMenuOption(
                                            text = "Meal: ${ms.titleTr}",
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
                                            text = "Hat: ${fs.titleTr}",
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
                                    modifier = Modifier.widthIn(min = 235.dp)
                                ) {
                                    QuranFontStyle.entries.forEach { fs ->
                                        CompactMenuOption(
                                            text = "Hat: ${fs.titleTr}",
                                            selected = prefs.quranFontStyle == fs,
                                            accentColor = cs.primary,
                                            onClick = {
                                                fontMenuExpanded = false
                                                onHapticTick(false)
                                                onUpdatePrefs(prefs.copy(quranFontStyle = fs))
                                            }
                                        )
                                    }
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                    MealSource.entries.forEach { ms ->
                                        CompactMenuOption(
                                            text = "Meal: ${ms.titleTr}",
                                            selected = prefs.quranMealSource == ms,
                                            accentColor = mushafGold,
                                            onClick = {
                                                fontMenuExpanded = false
                                                onHapticTick(false)
                                                onUpdatePrefs(prefs.copy(quranMealSource = ms))
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Tek Tıkla "Meali Göster" <-> "Meali Kapat" (Aynı sayfada, ses kesilmeden!)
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
                                    text = if (showMeal) {
                                        IkraI18n.pick(lang, "Meali Kapat", "Hide Meal")
                                    } else {
                                        IkraI18n.pick(lang, "Meali Göster", "Show Meal")
                                    },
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

        // Yalnızca hata oluşursa ince uyarı şeridi göster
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
        // BİRLEŞİK 604 SAYFALIK KUR'AN OKUMA ALANI (MUSHAF <-> AYET BAZINDA MEAL)
        // =========================================================================
        HorizontalPager(
            state = mushafPagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { pageIdx ->
            val pgNum = pageIdx + 1
            val pgGroup = allPagesMap[pgNum]
            if (pgGroup != null) {
                if (!showMeal) {
                    SingleScreenMushafPage(
                        pageGroup = pgGroup,
                        surahMap = surahMap,
                        mushafFont = mushafFont,
                        fontSizeSp = prefs.quranFontSizeSp,
                        lang = lang,
                        isFullscreen = isFullscreen,
                        isAudioActive = playback.activeKey != null,
                        frameBg = mushafFrameBg,
                        goldColor = mushafGold,
                        allahRed = allahRed,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        accentColor = cs.primary,
                        highlightColor = cursorAccent.copy(alpha = 0.16f),
                        cursorColor = cursorAccent,
                        selectedAyahGlobal = selectedAyahGlobal,
                        playingAyahGlobal = activePlayingGlobal,
                        isPlayingBismillah = isPlayingSurahBismillah,
                        activeWord1Based = activeWord1Based,
                        bookmarkedSurah = prefs.quranBookmarkSurah,
                        bookmarkedAyah = prefs.quranBookmarkAyah,
                        onTapAyah = { globalNum ->
                            onHapticTick(false)
                            if (playback.activeKey != null) {
                                selectedAyahGlobal = null
                                playFromGlobal(globalNum)
                            } else {
                                selectedAyahGlobal = if (selectedAyahGlobal == globalNum) null else globalNum
                            }
                        },
                        onToggleMeal = {
                            onHapticTick(false)
                            showMeal = true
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
                } else {
                    SinglePageAyahByAyahMealView(
                        pageGroup = pgGroup,
                        surahMap = surahMap,
                        mealSource = prefs.quranMealSource,
                        showTranslit = prefs.quranShowTranslit,
                        mushafFont = mushafFont,
                        fontSizeSp = prefs.quranFontSizeSp,
                        mealFontSizeSp = mealFontSizeSp,
                        translitFontSizeSp = translitFontSizeSp,
                        lang = lang,
                        isFullscreen = isFullscreen,
                        isAudioActive = playback.activeKey != null,
                        frameBg = mushafFrameBg,
                        cardBg = cardBg,
                        borderCol = borderCol,
                        goldColor = mushafGold,
                        allahRed = allahRed,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        accentColor = cs.primary,
                        brassColor = extras.brass,
                        cursorColor = cursorAccent,
                        selectedAyahGlobal = selectedAyahGlobal,
                        playingAyahGlobal = activePlayingGlobal,
                        isPlayingBismillah = isPlayingSurahBismillah,
                        openingTargetGlobal = openingTargetGlobal,
                        activeWord1Based = activeWord1Based,
                        bookmarkedSurah = prefs.quranBookmarkSurah,
                        bookmarkedAyah = prefs.quranBookmarkAyah,
                        onTapAyah = { globalNum ->
                            onHapticTick(false)
                            if (playback.activeKey != null) {
                                selectedAyahGlobal = null
                                playFromGlobal(globalNum)
                            } else {
                                selectedAyahGlobal = if (selectedAyahGlobal == globalNum) null else globalNum
                            }
                        },
                        onToggleMeal = {
                            onHapticTick(false)
                            showMeal = false
                        },
                        onPlayOrStopAyah = { ayah ->
                            onHapticTick(false)
                            if (activePlayingGlobal == ayah.globalNumber) {
                                liveSyncedWord1Based = null
                                StreamAudioPlayer.stop()
                            } else {
                                selectedAyahGlobal = null
                                playFromGlobal(ayah.globalNumber)
                            }
                        },
                        onBookmarkAyah = { ayah -> toggleBookmark(ayah.surahNumber, ayah.numberInSurah) },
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
                        },
                        onCompareMeals = { openExtraMeals(it) }
                    )
                }
            }
        }

        // MUSHAF'TA SEÇİLİ AYET ŞERİDİ: Başlangıç bilgisi + Tek Tıkla "📖 Mealini Gör" (Sayfadan çıkmadan!)
        if (!showMeal && selectedAyah != null && playback.activeKey == null) {
            Surface(
                color = cardBg,
                border = BorderStroke(1.dp, mushafGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "✓ ${selectedAyah.surahNameTr} • ${selectedAyah.numberInSurah}. Ayet",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            onClick = {
                                onHapticTick(false)
                                quickMealAyah = selectedAyah
                            },
                            shape = CircleShape,
                            color = cs.primary
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = IkraI18n.pick(lang, "Mealini Gör", "View Meal"),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        IconButton(onClick = { selectedAyahGlobal = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Seçimi Kaldır", tint = secondaryText, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // =========================================================================
        // BİRLEŞİK ALT CÜZ & SAYFA GEZİNME ÇUBUĞU: [ 1. Cüz ▾ ]  [ ◀ ] [ S.10 / 604 ▾ ] [ ▶ ]
        // =========================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(pageBg)
                .padding(horizontal = 10.dp, vertical = if (isFullscreen) 4.dp else 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Doğrudan Cüz & Cüz içi Sayfa Seçim Çipi
            Surface(
                onClick = {
                    onHapticTick(false)
                    showGoToPageDialog = true
                },
                shape = CircleShape,
                color = cs.primary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.40f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "$currentJuzNum. Cüz",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Cüz Seç",
                        tint = cs.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(Modifier.width(7.dp))

            // [ ◀ ] [ S.10 / 604 ▾ ] [ ▶ ]
            Surface(
                shape = CircleShape,
                color = cardBg,
                border = BorderStroke(1.dp, mushafGold.copy(alpha = 0.48f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        enabled = currentMushafPageNum > 1,
                        onClick = {
                            onHapticTick(false)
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
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "S.$currentMushafPageNum / 604",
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
                                text = "Cüz / Sayfa Seç (1–604)…",
                                selected = false,
                                accentColor = cs.primary,
                                leadingIcon = Icons.Rounded.FindInPage,
                                onClick = {
                                    pageMenuExpanded = false
                                    showGoToPageDialog = true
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
                            onHapticTick(false)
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

            // Geçerli cüzün Hatim / tamamlanma tik rozeti (Cüzle gidilince otomatik yeşil + ✓ yanar; dokunarak değiştirilebilir)
            if (!isFullscreen) {
                Spacer(Modifier.width(7.dp))
                val done = currentJuzNum in activeHatim.completedJuz
                Surface(
                    onClick = {
                        onHapticTick(true)
                        onToggleJuzInHatim(currentJuzNum)
                    },
                    shape = CircleShape,
                    color = if (done) cs.primary else cs.primary.copy(alpha = 0.12f),
                    border = if (!done) BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)) else null
                ) {
                    Text(
                        text = if (done) "$currentJuzNum. Cüz ✓" else "Cüz ✓",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (done) Color.White else cs.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }

    if (showGoToPageDialog) {
        GoToMushafPageDialog(
            initialText = currentMushafPageNum.toString(),
            allPagesMap = allPagesMap,
            completedJuz = activeHatim.completedJuz,
            lang = lang,
            onDismiss = { showGoToPageDialog = false },
            onConfirm = { pg ->
                showGoToPageDialog = false
                val safePg = pg.coerceIn(1, 604)
                val targetJuz = allPagesMap[safePg]?.juzNumber ?: currentJuzNum
                onMarkJuzCompleted(targetJuz)
                scope.launch { mushafPagerState.scrollToPage((safePg - 1).coerceIn(0, 603)) }
            }
        )
    }

    // MUSHAF'TA TEK AYET HIZLI MEAL PENCERESİ ("📖 Mealini Gör")
    quickMealAyah?.let { targetAyah ->
        QuickAyahMealDialog(
            ayah = targetAyah,
            mealSource = prefs.quranMealSource,
            showTranslit = prefs.quranShowTranslit,
            mushafFont = mushafFont,
            fontSizeSp = prefs.quranFontSizeSp,
            mealFontSizeSp = mealFontSizeSp,
            translitFontSizeSp = translitFontSizeSp,
            goldColor = mushafGold,
            allahRed = allahRed,
            lang = lang,
            onDismiss = { quickMealAyah = null },
            onPlayFromHere = {
                quickMealAyah = null
                selectedAyahGlobal = null
                playFromGlobal(targetAyah.globalNumber)
            },
            onOpenPageMeal = {
                quickMealAyah = null
                showMeal = true
            },
            onOpenOtherMeals = {
                quickMealAyah = null
                openExtraMeals(targetAyah)
            }
        )
    }

    extraMealsTarget?.let { targetAyah ->
        AlertDialog(
            onDismissRequest = { extraMealsTarget = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${targetAyah.surahNameTr} ${targetAyah.numberInSurah}. Ayet — Diğer Mealler",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp
                    )
                    Text(
                        text = "Varsayılan: ${prefs.quranMealSource.titleTr}",
                        fontSize = 11.sp,
                        color = cs.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val offlineMeals = listOf(
                        Triple(MealSource.DIYANET, "Diyanet İşleri Başkanlığı", targetAyah.diyanet),
                        Triple(MealSource.YAZIR, "Elmalılı Hamdi Yazır", targetAyah.yazir),
                        Triple(MealSource.VAKFI, "Türkiye Diyanet Vakfı", targetAyah.vakfi)
                    )
                    offlineMeals.forEach { (source, author, txt) ->
                        val isDef = prefs.quranMealSource == source
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = author,
                                    fontSize = (mealFontSizeSp * 0.80f).coerceIn(10.5f, 15f).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDef) cs.primary else cs.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    onClick = {
                                        onHapticTick(false)
                                        onUpdatePrefs(prefs.copy(quranMealSource = source))
                                    },
                                    shape = CircleShape,
                                    color = if (isDef) cs.primary else cs.primary.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, cs.primary.copy(alpha = if (isDef) 1f else 0.35f))
                                ) {
                                    Text(
                                        text = if (isDef) "✓ Varsayılan" else "Varsayılan Yap",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDef) Color.White else cs.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = txt,
                                fontSize = mealFontSizeSp.sp,
                                lineHeight = (mealFontSizeSp * 1.48f).sp,
                                color = cs.onSurface
                            )
                        }
                    }
                    HorizontalDivider()
                    Text(
                        text = "Diğer Hocalar (Çevrimiçi)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurfaceVariant
                    )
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
    lang: AppLanguage,
    isFullscreen: Boolean,
    isAudioActive: Boolean,
    frameBg: Color,
    goldColor: Color,
    allahRed: Color,
    primaryText: Color,
    secondaryText: Color,
    accentColor: Color,
    highlightColor: Color,
    cursorColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    isPlayingBismillah: Boolean = false,
    activeWord1Based: Int?,
    bookmarkedSurah: Int,
    bookmarkedAyah: Int,
    onTapAyah: (Int) -> Unit,
    onToggleMeal: () -> Unit,
    onSingleBookmarkAction: () -> Unit,
    onTogglePlayback: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onFontChange: (Int) -> Unit
) {
    val segments = remember(pageGroup.ayahs) { buildSurahSegments(pageGroup.ayahs, surahMap) }
    val pageSecdeAyahs = remember(pageGroup.ayahs) { QuranRepository.secdeAyahsOnPage(pageGroup.ayahs) }
    var showSecdeDialog by remember(pageGroup.pageNumber) { mutableStateOf(false) }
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
                    // Sayfa İçi Üst Şerit: Tam ekranda Cüz & Sure ayrı tam genişlik satırda (asla kesilmez/küçülmez!)
                    val btnSize = if (isFullscreen) 38.dp else 40.dp
                    if (isFullscreen) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${pageGroup.juzNumber}. Cüz • $pageSurahLabel",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = goldColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(
                                    text = IkraI18n.pick(lang, "Sayfa ${pageGroup.pageNumber}", "Page ${pageGroup.pageNumber}"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = secondaryText,
                                    maxLines = 1
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Sol taraf: Oynat/Durdur (Play) + Meal
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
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
                                                modifier = Modifier.size(23.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = onToggleMeal,
                                        shape = RoundedCornerShape(10.dp),
                                        color = accentColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.1.dp, accentColor.copy(alpha = 0.55f)),
                                        modifier = Modifier.height(btnSize).widthIn(min = 52.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
                                            Text(
                                                text = "Meal",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = accentColor,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                                // Sağ taraf: A- / A+ + Ayraç + Küçült
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Surface(
                                        onClick = { onFontChange((fontSizeSp - 2).coerceAtLeast(16)) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = goldColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(btnSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("A-", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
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
                                            Text("A+", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                                        }
                                    }
                                    Spacer(Modifier.width(3.dp))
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
                                    Surface(
                                        onClick = onToggleFullscreen,
                                        shape = RoundedCornerShape(10.dp),
                                        color = goldColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(btnSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.FullscreenExit,
                                                contentDescription = "Sayfayı Küçült",
                                                tint = goldColor,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${pageGroup.juzNumber}. Cüz • $pageSurahLabel",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = goldColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    onClick = { onFontChange((fontSizeSp - 2).coerceAtLeast(16)) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = goldColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("A-", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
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
                                        Text("A+", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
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
                                Surface(
                                    onClick = onToggleFullscreen,
                                    shape = RoundedCornerShape(10.dp),
                                    color = goldColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Fullscreen,
                                            contentDescription = "Sayfayı Büyüt (Tam Ekran)",
                                            tint = goldColor,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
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
                            if (pageSecdeAyahs.isNotEmpty()) {
                                SecdePageBanner(
                                    secdeAyahs = pageSecdeAyahs,
                                    allahRed = allahRed,
                                    goldColor = goldColor,
                                    primaryText = primaryText,
                                    onClick = { showSecdeDialog = true }
                                )
                            }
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
                                isPlayingBismillah = isPlayingBismillah,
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

    if (showSecdeDialog && pageSecdeAyahs.isNotEmpty()) {
        TilavetSecdesiDialog(
            secdeAyahs = pageSecdeAyahs,
            allahRed = allahRed,
            goldColor = goldColor,
            onDismiss = { showSecdeDialog = false }
        )
    }
}

/**
 * Tek Sayfa Ayet Bazında Meal Görünümü (Aynı 604 sayfalık Pager içinde!):
 * - Her ayet Arapça metni + hemen altında Türkçe mealiyle gösterilir.
 * - Hafız okurken aktif ayet otomatik ortalanır, kelime imleci canlı ilerler ve sayfa bitince sonraki sayfaya geçer.
 * - Besmele veya ayet kartına dokunarak sezgisel başlangıç noktası seçilebilir.
 */
@Composable
private fun SinglePageAyahByAyahMealView(
    pageGroup: MushafPageGroup,
    surahMap: Map<Int, QuranSurah>,
    mealSource: MealSource,
    showTranslit: Boolean,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    mealFontSizeSp: Float,
    translitFontSizeSp: Float,
    lang: AppLanguage,
    isFullscreen: Boolean,
    isAudioActive: Boolean,
    frameBg: Color,
    cardBg: Color,
    borderCol: Color,
    goldColor: Color,
    allahRed: Color,
    primaryText: Color,
    secondaryText: Color,
    accentColor: Color,
    brassColor: Color,
    cursorColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    isPlayingBismillah: Boolean = false,
    openingTargetGlobal: Int?,
    activeWord1Based: Int?,
    bookmarkedSurah: Int,
    bookmarkedAyah: Int,
    onTapAyah: (Int) -> Unit,
    onToggleMeal: () -> Unit,
    onPlayOrStopAyah: (QuranAyah) -> Unit,
    onBookmarkAyah: (QuranAyah) -> Unit,
    onSingleBookmarkAction: () -> Unit,
    onTogglePlayback: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onFontChange: (Int) -> Unit,
    onCompareMeals: (QuranAyah) -> Unit
) {
    val pageSurahLabel = remember(pageGroup.ayahs) {
        pageGroup.ayahs.map { it.surahNameTr }.distinct().joinToString(" • ")
    }
    var secdeDialogItems by remember(pageGroup.pageNumber) {
        mutableStateOf<List<Pair<QuranAyah, SecdeAyahInfo>>?>(null)
    }
    val hasBookmarkOnPage = pageGroup.ayahs.any {
        it.surahNumber == bookmarkedSurah && it.numberInSurah == bookmarkedAyah
    }
    val listState = rememberLazyListState()

    // Meal açıldığında seçili/okunan/hedef ayet bu sayfadaysa doğrudan o ayete konumlan
    LaunchedEffect(pageGroup.pageNumber) {
        val focusGlobal = playingAyahGlobal ?: selectedAyahGlobal ?: openingTargetGlobal
        if (focusGlobal != null) {
            val idx = pageGroup.ayahs.indexOfFirst { it.globalNumber == focusGlobal }
            if (idx > 0) {
                runCatching { listState.scrollToItem(idx) }
            }
        }
    }

    // Hafız okudukça aktif ayet + meal kartını ekranda otomatik takip et
    LaunchedEffect(playingAyahGlobal) {
        val g = playingAyahGlobal ?: return@LaunchedEffect
        val idx = pageGroup.ayahs.indexOfFirst { it.globalNumber == g }
        if (idx >= 0) {
            runCatching { listState.animateScrollToItem(idx) }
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
                    // Sayfa İçi Üst Şerit: Tam ekranda Cüz & Sure ayrı tam genişlik satırda (asla kesilmez/küçülmez!)
                    val btnSize = if (isFullscreen) 38.dp else 40.dp
                    if (isFullscreen) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${pageGroup.juzNumber}. Cüz • $pageSurahLabel",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = goldColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(
                                    text = IkraI18n.pick(lang, "Sayfa ${pageGroup.pageNumber}", "Page ${pageGroup.pageNumber}"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = secondaryText,
                                    maxLines = 1
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Sol taraf: Oynat/Durdur (Play) + Meal ✕
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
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
                                                modifier = Modifier.size(23.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = onToggleMeal,
                                        shape = RoundedCornerShape(10.dp),
                                        color = accentColor,
                                        modifier = Modifier.height(btnSize).widthIn(min = 56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
                                            Text(
                                                text = "Meal ✕",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                                // Sağ taraf: A- / A+ + Ayraç + Küçült
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Surface(
                                        onClick = { onFontChange((fontSizeSp - 2).coerceAtLeast(16)) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = goldColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(btnSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("A-", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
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
                                            Text("A+", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                                        }
                                    }
                                    Spacer(Modifier.width(3.dp))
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
                                    Surface(
                                        onClick = onToggleFullscreen,
                                        shape = RoundedCornerShape(10.dp),
                                        color = goldColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(btnSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.FullscreenExit,
                                                contentDescription = "Sayfayı Küçült",
                                                tint = goldColor,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${pageGroup.juzNumber}. Cüz • $pageSurahLabel",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = goldColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    onClick = { onFontChange((fontSizeSp - 2).coerceAtLeast(16)) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = goldColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("A-", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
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
                                        Text("A+", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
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
                                Surface(
                                    onClick = onToggleFullscreen,
                                    shape = RoundedCornerShape(10.dp),
                                    color = goldColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.1.dp, goldColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.size(btnSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Fullscreen,
                                            contentDescription = "Sayfayı Büyüt (Tam Ekran)",
                                            tint = goldColor,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = goldColor.copy(alpha = 0.25f))

                    // Sayfanın Ayet + Altında Meal Kartları
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        itemsIndexed(pageGroup.ayahs, key = { _, a -> a.globalNumber }) { _, ayah ->
                            val isPlayingThis = playingAyahGlobal == ayah.globalNumber
                            val isSelectedThis = selectedAyahGlobal == ayah.globalNumber
                            val isBookmarked = bookmarkedSurah == ayah.surahNumber && bookmarkedAyah == ayah.numberInSurah
                            val (hasBism, cleanArabic) = QuranRepository.stripLeadingBismillah(
                                ayah.surahNumber,
                                ayah.numberInSurah,
                                ayah.arabic
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (ayah.numberInSurah == 1) {
                                    val sInfo = surahMap[ayah.surahNumber]
                                    SurahBannerHeader(
                                        surahNumber = ayah.surahNumber,
                                        nameTr = ayah.surahNameTr,
                                        nameAr = sInfo?.nameAr ?: "",
                                        ayahCount = sInfo?.ayahCount ?: 0,
                                        mushafFont = mushafFont,
                                        goldColor = goldColor,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText
                                    )
                                    if (hasBism && ayah.surahNumber != 1) {
                                        val isPlayingThisBism = isPlayingThis && isPlayingBismillah
                                        Surface(
                                            onClick = { onTapAyah(ayah.globalNumber) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = when {
                                                isPlayingThisBism -> accentColor.copy(alpha = 0.14f)
                                                isSelectedThis -> goldColor.copy(alpha = 0.16f)
                                                else -> Color.Transparent
                                            },
                                            border = if (isSelectedThis || isPlayingThisBism) {
                                                BorderStroke(1.2.dp, if (isPlayingThisBism) accentColor else goldColor)
                                            } else null,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            StandaloneBismillahLine(
                                                mushafFont = mushafFont,
                                                fontSizeSp = fontSizeSp,
                                                primaryText = primaryText,
                                                allahRed = allahRed,
                                                goldColor = goldColor,
                                                ayahNumberSuffix = null,
                                                isPlaying = isPlayingThisBism,
                                                activeWord1Based = if (isPlayingThisBism) activeWord1Based else null,
                                                cursorColor = cursorColor
                                            )
                                        }
                                    }
                                }

                                val secdeInfo = QuranRepository.secdeInfoFor(ayah.surahNumber, ayah.numberInSurah)
                                Surface(
                                    onClick = { onTapAyah(ayah.globalNumber) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = when {
                                        isPlayingThis && !isPlayingBismillah -> accentColor.copy(alpha = 0.09f)
                                        isSelectedThis -> goldColor.copy(alpha = 0.11f)
                                        secdeInfo != null -> allahRed.copy(alpha = 0.055f)
                                        else -> cardBg
                                    },
                                    border = BorderStroke(
                                        if (isPlayingThis || isSelectedThis || isBookmarked || secdeInfo != null) 1.6.dp else 1.dp,
                                        when {
                                            isPlayingThis -> accentColor
                                            isSelectedThis -> goldColor
                                            isBookmarked -> brassColor
                                            secdeInfo != null -> allahRed.copy(alpha = 0.55f)
                                            else -> borderCol
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f, fill = false)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = when {
                                                        isSelectedThis -> goldColor
                                                        isBookmarked -> brassColor
                                                        else -> accentColor.copy(alpha = 0.12f)
                                                    }
                                                ) {
                                                    Text(
                                                        text = if (isSelectedThis) {
                                                            "✓ ${ayah.surahNameTr} • ${ayah.numberInSurah} (Başlangıç)"
                                                        } else {
                                                            "${ayah.surahNameTr} • ${ayah.numberInSurah}. Ayet"
                                                        },
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (isSelectedThis || isBookmarked) Color.White else accentColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                                    )
                                                }
                                                if (secdeInfo != null) {
                                                    Surface(
                                                        onClick = { secdeDialogItems = listOf(ayah to secdeInfo) },
                                                        shape = CircleShape,
                                                        color = allahRed.copy(alpha = 0.14f),
                                                        border = BorderStroke(1.dp, allahRed.copy(alpha = 0.55f))
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            SecdeMihrabIcon(color = allahRed, modifier = Modifier.size(12.dp))
                                                            Text(
                                                                text = if (secdeInfo.type == SecdeType.SHAFII_EXTRA) "Secde (Şâfiî)" else "Secde Ayeti",
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = allahRed,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = { onPlayOrStopAyah(ayah) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                                        contentDescription = if (isPlayingThis) "Durdur" else "Dinle",
                                                        tint = if (isPlayingThis) Color(0xFFC62828) else accentColor,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onBookmarkAyah(ayah) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                        contentDescription = if (isBookmarked) "Ayracı Kaldır" else "Ayraç Koy",
                                                        tint = if (isBookmarked) brassColor else secondaryText,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                            }
                                        }

                                        SingleAyahTrackedArabicText(
                                            cleanArabic = cleanArabic,
                                            ayahNumberInSurah = ayah.numberInSurah,
                                            mushafFont = mushafFont,
                                            fontSizeSp = fontSizeSp,
                                            primaryText = primaryText,
                                            goldColor = goldColor,
                                            allahRed = allahRed,
                                            isPlaying = isPlayingThis && !isPlayingBismillah,
                                            activeWord1Based = if (isPlayingThis && !isPlayingBismillah) activeWord1Based else null,
                                            cursorColor = cursorColor,
                                            centered = (ayah.surahNumber == 1 && ayah.numberInSurah == 1),
                                            wordSyncMap = ayah.wordSyncMap
                                        )

                                        if (showTranslit && ayah.transliteration.isNotBlank()) {
                                            Text(
                                                text = ayah.transliteration,
                                                fontSize = translitFontSizeSp.sp,
                                                lineHeight = (translitFontSizeSp * 1.44f).sp,
                                                color = brassColor
                                            )
                                        }

                                        HorizontalDivider(color = borderCol.copy(alpha = 0.7f))

                                        SelectedMealContent(
                                            mealSource = mealSource,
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
                                                onClick = { onCompareMeals(ayah) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.defaultMinSize(minHeight = 28.dp)
                                            ) {
                                                Text("Diğer Hocalardan Mealler ▾", fontSize = 11.sp, color = accentColor)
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

    secdeDialogItems?.let { items ->
        TilavetSecdesiDialog(
            secdeAyahs = items,
            allahRed = allahRed,
            goldColor = goldColor,
            onDismiss = { secdeDialogItems = null }
        )
    }
}

/**
 * Mushaf modundayken dokunulan tek bir ayetin mealini sayfadan çıkmadan gösteren hızlı pencere ("📖 Mealini Gör").
 */
@Composable
private fun QuickAyahMealDialog(
    ayah: QuranAyah,
    mealSource: MealSource,
    showTranslit: Boolean,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    mealFontSizeSp: Float,
    translitFontSizeSp: Float,
    goldColor: Color,
    allahRed: Color,
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onPlayFromHere: () -> Unit,
    onOpenPageMeal: () -> Unit,
    onOpenOtherMeals: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val (_, cleanArabic) = remember(ayah.globalNumber) {
        QuranRepository.stripLeadingBismillah(ayah.surahNumber, ayah.numberInSurah, ayah.arabic)
    }
    val secdeInfo = remember(ayah.surahNumber, ayah.numberInSurah) {
        QuranRepository.secdeInfoFor(ayah.surahNumber, ayah.numberInSurah)
    }
    var showSecdeGuide by remember(ayah.globalNumber) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${ayah.surahNameTr} • ${ayah.numberInSurah}. Ayet",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
                Text(
                    text = "${ayah.juz}. Cüz • Sayfa ${ayah.page}",
                    fontSize = 11.5.sp,
                    color = cs.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (secdeInfo != null) {
                    Surface(
                        onClick = { showSecdeGuide = !showSecdeGuide },
                        shape = RoundedCornerShape(10.dp),
                        color = allahRed.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, allahRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    SecdeMihrabIcon(color = allahRed, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = if (secdeInfo.type == SecdeType.SHAFII_EXTRA) {
                                            "Secde Ayeti (Şâfiî)"
                                        } else {
                                            "Tilâvet Secdesi Ayeti"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = allahRed
                                    )
                                }
                                Text(
                                    text = if (showSecdeGuide) "Gizle ▲" else "Nasıl yapılır? ▾",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = allahRed
                                )
                            }
                            Text(
                                text = secdeInfo.noteTr,
                                fontSize = 11.sp,
                                color = cs.onSurfaceVariant,
                                lineHeight = 15.sp
                            )
                            if (showSecdeGuide) {
                                HorizontalDivider(color = allahRed.copy(alpha = 0.25f))
                                Text(
                                    text = QuranRepository.TILAVET_SECDESI_GUIDE_TR,
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp,
                                    color = cs.onSurface
                                )
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = goldColor.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, goldColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                        SingleAyahTrackedArabicText(
                            cleanArabic = cleanArabic,
                            ayahNumberInSurah = ayah.numberInSurah,
                            mushafFont = mushafFont,
                            fontSizeSp = fontSizeSp.coerceAtMost(28),
                            primaryText = cs.onSurface,
                            goldColor = goldColor,
                            allahRed = allahRed,
                            isPlaying = false,
                            activeWord1Based = null,
                            cursorColor = Color.Transparent,
                            centered = (ayah.surahNumber == 1 && ayah.numberInSurah == 1)
                        )
                    }
                }

                if (showTranslit && ayah.transliteration.isNotBlank()) {
                    Text(
                        text = ayah.transliteration,
                        fontSize = translitFontSizeSp.sp,
                        lineHeight = (translitFontSizeSp * 1.44f).sp,
                        color = goldColor
                    )
                }

                SelectedMealContent(
                    mealSource = mealSource,
                    ayah = ayah,
                    primaryText = cs.onSurface,
                    secondaryText = cs.onSurfaceVariant,
                    mealFontSizeSp = mealFontSizeSp,
                    showSingleLabel = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onOpenOtherMeals,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(
                            IkraI18n.pick(lang, "Diğer Hocalar ▾", "Other Translations ▾"),
                            fontSize = 11.5.sp,
                            color = cs.primary
                        )
                    }
                    TextButton(
                        onClick = onOpenPageMeal,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            IkraI18n.pick(lang, "Sayfa Mealini Aç", "Open Page Meal"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onPlayFromHere,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text(IkraI18n.pick(lang, "Dinle", "Listen"), fontSize = 12.5.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(IkraI18n.pick(lang, "Kapat", "Close"))
            }
        }
    )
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
    val fontStyle = LocalQuranFontStyle.current
    val formattedBism = remember(fontStyle) {
        QuranRepository.formatTurkishMushafArabic(QuranRepository.BISMILLAH_DISPLAY, fontStyle)
    }
    val words = remember(formattedBism) { formattedBism.split(" ") }
    val targetWordIdx = if (isPlaying && activeWord1Based != null) activeWord1Based - 1 else -1

    val (annotated, activeWordRange) = remember(words, targetWordIdx, primaryText, allahRed, goldColor, ayahNumberSuffix, isSelectedOrBookmarkedBg) {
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
        val endExclusive = (safeLast + 1).coerceAtMost(lineEnd)
        val lineLeft = runCatching { lr.getLineLeft(line) }.getOrDefault(0f)
        val lineRight = runCatching { lr.getLineRight(line) }.getOrDefault(lr.size.width.toFloat())

        // 1. Öncelik: Android'in yerel kelime seçim yolu (getPathForRange) — Arapça bitişik harf,
        // ligatür (لا / اللّٰه) ve ayet numarası (﴿١﴾) BiDi geçişlerinde kelimeye birebir oturur!
        var minLeft = Float.POSITIVE_INFINITY
        var maxRight = Float.NEGATIVE_INFINITY
        val pathBounds = runCatching { lr.getPathForRange(range.first, endExclusive).getBounds() }.getOrNull()
        if (pathBounds != null && pathBounds.width > 2f && pathBounds.left.isFinite() && pathBounds.right.isFinite()) {
            minLeft = pathBounds.left.coerceIn(lineLeft, lineRight)
            maxRight = pathBounds.right.coerceIn(lineLeft, lineRight)
        }

        // 2. Yedek: Karakter kutularını tara
        if (!minLeft.isFinite() || !maxRight.isFinite() || (maxRight - minLeft) < 3f) {
            minLeft = Float.POSITIVE_INFINITY
            maxRight = Float.NEGATIVE_INFINITY
            for (i in range.first..safeLast) {
                val charLine = runCatching { lr.getLineForOffset(i) }.getOrDefault(-1)
                if (charLine != line) continue
                val b = runCatching { lr.getBoundingBox(i) }.getOrNull()
                if (b != null && b.width > 0.5f) {
                    if (b.left < minLeft) minLeft = b.left
                    if (b.right > maxRight) maxRight = b.right
                }
            }
        }

        // 3. Yedek: Satır yatay başlangıç/bitiş konumu
        if (!minLeft.isFinite() || !maxRight.isFinite() || (maxRight - minLeft) < 3f) {
            val x1 = runCatching { lr.getHorizontalPosition(range.first, usePrimaryDirection = true) }.getOrNull()
            val x2 = runCatching { lr.getHorizontalPosition(endExclusive, usePrimaryDirection = true) }.getOrNull()
            if (x1 != null && x2 != null) {
                minLeft = minOf(x1, x2).coerceIn(lineLeft, lineRight)
                maxRight = maxOf(x1, x2).coerceIn(lineLeft, lineRight)
            }
        }

        if (!minLeft.isFinite() || !maxRight.isFinite()) return@remember null
        val lineTop = lr.getLineTop(line)
        val lineBottom = lr.getLineBottom(line)
        val lineH = (lineBottom - lineTop).coerceAtLeast(18f)
        val topTrim = lineH * 0.09f
        androidx.compose.ui.geometry.Rect(
            left = minLeft,
            top = lineTop + topTrim,
            right = maxRight.coerceAtLeast(minLeft + 14f),
            bottom = lineBottom.coerceAtLeast(lineTop + 18f)
        )
    }

    LaunchedEffect(targetRect?.top) {
        val top = targetRect?.top ?: return@LaunchedEffect
        onActiveCursorLocalY?.invoke(top)
    }

    var lastRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    if (targetRect != null) lastRect = targetRect
    val ref = targetRect ?: lastRect

    val animSpec = tween<Float>(durationMillis = 100, easing = FastOutSlowInEasing)
    val animLeft by animateFloatAsState(targetValue = ref?.left ?: 0f, animationSpec = animSpec, label = "cLeft")
    val animTop by animateFloatAsState(targetValue = ref?.top ?: 0f, animationSpec = animSpec, label = "cTop")
    val animWidth by animateFloatAsState(targetValue = (ref?.width ?: 0f).coerceAtLeast(16f), animationSpec = animSpec, label = "cW")
    val animHeight by animateFloatAsState(targetValue = (ref?.height ?: 0f).coerceAtLeast(20f), animationSpec = animSpec, label = "cH")
    val animAlpha by animateFloatAsState(
        targetValue = if (targetRect != null) 1f else 0f,
        animationSpec = tween(durationMillis = 110),
        label = "cAlpha"
    )

    this.drawWithContent {
        drawContent()
        if (animAlpha > 0.01f && ref != null) {
            val padX = 3.dp.toPx()
            val padTop = 1.dp.toPx()
            val padBottom = 3.5.dp.toPx()
            val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            val topLeft = Offset((animLeft - padX).coerceAtLeast(0f), (animTop - padTop).coerceAtLeast(0f))
            val boxSize = Size(
                width = (animWidth + padX * 2f).coerceAtMost((size.width - topLeft.x).coerceAtLeast(14f)),
                height = (animHeight + padTop + padBottom).coerceAtMost((size.height - topLeft.y).coerceAtLeast(16f))
            )
            // Yarı saydam yumuşak dolgu (kelimeye tam oturan şeffaf imleç)
            drawRoundRect(
                color = cursorColor.copy(alpha = 0.24f * animAlpha),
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
                style = Stroke(width = 1.5.dp.toPx())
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
    centered: Boolean = false,
    wordSyncMap: List<Int>? = null
) {
    val fontStyle = LocalQuranFontStyle.current
    val formatted = remember(cleanArabic, fontStyle) { QuranRepository.formatTurkishMushafArabic(cleanArabic, fontStyle) }
    val words = remember(formatted) { formatted.trim().split(Regex("\\s+")).filter { it.isNotEmpty() } }
    val targetWord1 = if (isPlaying) activeWord1Based else null

    val (annotated, activeWordRange) = remember(words, wordSyncMap, targetWord1, primaryText, goldColor, allahRed) {
        var range: IntRange? = null
        var realWordIndex0 = 0
        val str = buildAnnotatedString {
            words.forEach { w ->
                val isWaqf = QuranRepository.isStandaloneWaqfToken(w)
                val qdcSlot = if (!isWaqf) QuranRepository.resolveQdcWordSlot(wordSyncMap, realWordIndex0++) else null
                val isAllah = QuranRepository.isLafzatullahWord(w)
                val isWordActive = !isWaqf && QuranRepository.matchesActiveWordSlot(qdcSlot, targetWord1)
                val start = length
                withStyle(SpanStyle(color = if (isAllah) allahRed else primaryText)) {
                    append(w)
                }
                if (isWordActive && length > start) {
                    range = if (range == null) start until length else range!!.first until length
                }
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
        textAlign = if (centered) TextAlign.Center else TextAlign.Right,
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
    isPlayingBismillah: Boolean = false,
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
                            val isSelBism = firstAyah.globalNumber == selectedAyahGlobal
                            val isPlayBism = firstAyah.globalNumber == playingAyahGlobal && isPlayingBismillah
                            var bismOffsetY by remember { mutableFloatStateOf(0f) }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { bismOffsetY = it.positionInParent().y }
                            ) {
                                Surface(
                                    onClick = { onTapAyah(firstAyah.globalNumber) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isPlayBism -> highlightColor
                                        isSelBism -> goldColor.copy(alpha = 0.16f)
                                        else -> Color.Transparent
                                    },
                                    border = if (isSelBism) BorderStroke(1.dp, goldColor.copy(alpha = 0.65f)) else null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    StandaloneBismillahLine(
                                        mushafFont = mushafFont,
                                        fontSizeSp = fontSizeSp,
                                        primaryText = primaryText,
                                        allahRed = allahRed,
                                        goldColor = goldColor,
                                        ayahNumberSuffix = null,
                                        isPlaying = isPlayBism,
                                        activeWord1Based = if (isPlayBism) activeWord1Based else null,
                                        cursorColor = cursorColor,
                                        onActiveCursorLocalY = { localY ->
                                            if (isPlayBism) onActiveCursorY?.invoke(bismOffsetY + localY)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (bodyAyahs.isEmpty()) return@forEach

            val playingThisSegment = bodyAyahs.any { it.globalNumber == playingAyahGlobal }
            val effectiveWord1 = if (playingThisSegment && !isPlayingBismillah) activeWord1Based else null
            val effectivePlayingGlobal = if (isPlayingBismillah) null else playingAyahGlobal

            val endsSurah = seg.ayahCount > 0 && seg.ayahs.lastOrNull()?.numberInSurah == seg.ayahCount
            var segOffsetY by remember { mutableFloatStateOf(0f) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { segOffsetY = it.positionInParent().y }
            ) {
                JustifiedMushafSegmentCanvas(
                    bodyAyahs = bodyAyahs,
                    justifyFinalLineWhenFull = !endsSurah,
                    mushafFont = mushafFont,
                    fontSizeSp = fontSizeSp,
                    goldColor = goldColor,
                    allahRed = allahRed,
                    primaryText = primaryText,
                    highlightColor = highlightColor,
                    cursorColor = cursorColor,
                    selectedAyahGlobal = selectedAyahGlobal,
                    playingAyahGlobal = effectivePlayingGlobal,
                    activeWord1Based = effectiveWord1,
                    bookmarkedSurah = bookmarkedSurah,
                    bookmarkedAyah = bookmarkedAyah,
                    onTapAyah = onTapAyah,
                    onActiveCursorLocalY = { localY ->
                        onActiveCursorY?.invoke(segOffsetY + localY)
                    }
                )
            }
        }
    }
}

/**
 * İki yana tam yaslı (gerçek matbu Mushaf düzeni) + sıfır kaymalı şeffaf kelime takip imleçli
 * + birebir isabetli ayet dokunma motoru.
 * Android 15/16'daki StaticLayout TextAlign.Justify koordinat hatasından tamamen bağımsızdır.
 */
@Composable
private fun JustifiedMushafSegmentCanvas(
    bodyAyahs: List<QuranAyah>,
    justifyFinalLineWhenFull: Boolean,
    mushafFont: FontFamily,
    fontSizeSp: Int,
    goldColor: Color,
    allahRed: Color,
    primaryText: Color,
    highlightColor: Color,
    cursorColor: Color,
    selectedAyahGlobal: Int?,
    playingAyahGlobal: Int?,
    activeWord1Based: Int?,
    bookmarkedSurah: Int,
    bookmarkedAyah: Int,
    onTapAyah: (Int) -> Unit,
    onActiveCursorLocalY: ((Float) -> Unit)? = null
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 256)
    val density = LocalDensity.current
    val fontStyle = LocalQuranFontStyle.current

    val normalStyle = remember(mushafFont, fontSizeSp, primaryText) {
        TextStyle(
            fontFamily = mushafFont,
            fontSize = fontSizeSp.sp,
            color = primaryText,
            textDirection = TextDirection.Rtl
        )
    }
    val allahStyle = remember(mushafFont, fontSizeSp, allahRed) {
        TextStyle(
            fontFamily = mushafFont,
            fontSize = fontSizeSp.sp,
            color = allahRed,
            textDirection = TextDirection.Rtl
        )
    }
    val rosetteStyle = remember(mushafFont, fontSizeSp, goldColor) {
        TextStyle(
            fontFamily = mushafFont,
            fontSize = fontSizeSp.sp,
            color = goldColor,
            textDirection = TextDirection.Rtl
        )
    }

    val bookmarkedGlobal = remember(bodyAyahs, bookmarkedSurah, bookmarkedAyah) {
        bodyAyahs.firstOrNull {
            it.surahNumber == bookmarkedSurah && it.numberInSurah == bookmarkedAyah
        }?.globalNumber
    }
    val secdeGlobals = remember(bodyAyahs) {
        bodyAyahs.filter { QuranRepository.isSecdeAyah(it.surahNumber, it.numberInSurah) }
            .map { it.globalNumber }
            .toSet()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth.toFloat()
        if (maxWidthPx <= 1f) return@BoxWithConstraints

        val fontSizePx = with(density) { fontSizeSp.sp.toPx() }
        val minLineHeightPx = fontSizePx * 1.80f

        val layoutData = remember(
            bodyAyahs,
            fontStyle,
            secdeGlobals,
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

            val measureTokens = ArrayList<MushafMeasureToken>(bodyAyahs.size * 10)
            val measuredLayouts = ArrayList<TextLayoutResult>(bodyAyahs.size * 10)

            for (ayah in bodyAyahs) {
                val (_, cleanText) = QuranRepository.stripLeadingBismillah(
                    ayah.surahNumber,
                    ayah.numberInSurah,
                    ayah.arabic
                )
                val turkishText = QuranRepository.formatTurkishMushafArabic(cleanText, fontStyle)
                val words = turkishText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                var realWordIndex0 = 0
                var bindNext = false
                var boundChain = 0

                for (w in words) {
                    val isWaqf = QuranRepository.isStandaloneWaqfToken(w)
                    val qdcSlot = if (!isWaqf) QuranRepository.resolveQdcWordSlot(ayah.wordSyncMap, realWordIndex0++) else null
                    val keepWithPrev = !isWaqf && bindNext
                    val isAllah = QuranRepository.isLafzatullahWord(w)
                    val displayW = if (isWaqf) "\u00A0$w" else w
                    val style = when {
                        isAllah -> allahStyle
                        isWaqf -> rosetteStyle
                        else -> normalStyle
                    }
                    val lr = textMeasurer.measure(AnnotatedString(displayW), style = style, softWrap = false, maxLines = 1)
                    measuredLayouts.add(lr)
                    measureTokens.add(
                        MushafMeasureToken(
                            text = displayW,
                            ayahGlobalNumber = ayah.globalNumber,
                            word1Based = qdcSlot,
                            isAllah = isAllah,
                            isRosette = false,
                            attachToPrevious = isWaqf,
                            widthPx = lr.size.width.toFloat(),
                            heightPx = lr.size.height.toFloat(),
                            baselinePx = lr.firstBaseline,
                            keepWithPrevious = keepWithPrev
                        )
                    )
                    if (!isWaqf && boundChain < 2 && QuranRepository.shouldBindToNextWord(w)) {
                        bindNext = true
                        boundChain++
                    } else {
                        bindNext = false
                        boundChain = 0
                    }
                }

                val isSecdeRosette = ayah.globalNumber in secdeGlobals
                val rosetteText = "﴿${toArabicDigits(ayah.numberInSurah)}﴾"
                val rosetteLr = textMeasurer.measure(
                    AnnotatedString(rosetteText),
                    style = if (isSecdeRosette) allahStyle else rosetteStyle,
                    softWrap = false,
                    maxLines = 1
                )
                measuredLayouts.add(rosetteLr)
                measureTokens.add(
                    MushafMeasureToken(
                        text = rosetteText,
                        ayahGlobalNumber = ayah.globalNumber,
                        word1Based = null,
                        isAllah = isSecdeRosette,
                        isRosette = true,
                        attachToPrevious = true,
                        widthPx = rosetteLr.size.width.toFloat(),
                        heightPx = rosetteLr.size.height.toFloat(),
                        baselinePx = rosetteLr.firstBaseline
                    )
                )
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

        val activeTokens = remember(paragraph, playingAyahGlobal, activeWord1Based) {
            MushafJustifiedLayout.findActiveWordTokens(paragraph, playingAyahGlobal, activeWord1Based)
        }
        val activeToken = activeTokens.firstOrNull()
        val activeLine = activeToken?.let { paragraph.lines.getOrNull(it.lineIndex) }

        val extraBottomPx = with(density) { 3.5.dp.toPx() }
        fun lineVerticalBand(ln: MushafPlacedLine): Pair<Float, Float> {
            val lineH = (ln.bottomPx - ln.topPx).coerceAtLeast(18f)
            val top = (ln.topPx + lineH * 0.08f).coerceAtLeast(0f)
            val maxTokBottom = ln.tokens.maxOfOrNull { it.bottomPx } ?: ln.bottomPx
            val bottom = (maxOf(ln.bottomPx, maxTokBottom) + extraBottomPx).coerceAtLeast(top + 18f)
            return top to bottom
        }

        val targetRect = remember(activeTokens, activeLine, extraBottomPx) {
            val firstTok = activeTokens.firstOrNull() ?: return@remember null
            val ln = activeLine ?: return@remember null
            val sameLine = activeTokens.filter { it.lineIndex == firstTok.lineIndex }
            val leftPx = sameLine.minOf { it.leftPx }
            val rightPx = sameLine.maxOf { it.rightPx }
            val (bandTop, bandBottom) = lineVerticalBand(ln)
            androidx.compose.ui.geometry.Rect(
                left = leftPx,
                top = bandTop,
                right = rightPx.coerceAtLeast(leftPx + 14f),
                bottom = bandBottom
            )
        }

        LaunchedEffect(targetRect?.top) {
            val top = targetRect?.top ?: return@LaunchedEffect
            onActiveCursorLocalY?.invoke(top)
        }

        var lastRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        if (targetRect != null) lastRect = targetRect
        val ref = targetRect ?: lastRect

        val animSpec = tween<Float>(durationMillis = 95, easing = FastOutSlowInEasing)
        val animLeft by animateFloatAsState(targetValue = ref?.left ?: 0f, animationSpec = animSpec, label = "mLeft")
        val animTop by animateFloatAsState(targetValue = ref?.top ?: 0f, animationSpec = animSpec, label = "mTop")
        val animWidth by animateFloatAsState(targetValue = (ref?.width ?: 0f).coerceAtLeast(16f), animationSpec = animSpec, label = "mW")
        val animHeight by animateFloatAsState(targetValue = (ref?.height ?: 0f).coerceAtLeast(20f), animationSpec = animSpec, label = "mH")
        val animAlpha by animateFloatAsState(
            targetValue = if (targetRect != null) 1f else 0f,
            animationSpec = tween(durationMillis = 105),
            label = "mAlpha"
        )

        val totalHeightDp = with(density) { paragraph.totalHeightPx.toDp() } + 6.dp

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp)
                .pointerInput(paragraph) {
                    detectTapGestures { pos ->
                        MushafJustifiedLayout.findTappedAyahGlobal(paragraph, pos.x, pos.y)?.let(onTapAyah)
                    }
                }
        ) {
            val bgPadX = 3.dp.toPx()
            val sharedCorner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            val secdeLineStroke = 1.6.dp.toPx()

            // 1) Kesintisiz ayet arka plan vurgusu + klasik Mushaf secde üst çizgisi
            for (line in paragraph.lines) {
                val (bandTop, bandBottom) = lineVerticalBand(line)
                val bandHeight = (bandBottom - bandTop).coerceAtMost((size.height - bandTop).coerceAtLeast(16f))

                var i = 0
                while (i < line.tokens.size) {
                    val gNum = line.tokens[i].ayahGlobalNumber
                    var j = i
                    while (j + 1 < line.tokens.size && line.tokens[j + 1].ayahGlobalNumber == gNum) {
                        j++
                    }
                    val isSecdeRun = gNum in secdeGlobals
                    val bgColor = when {
                        gNum == playingAyahGlobal -> highlightColor
                        gNum == selectedAyahGlobal -> goldColor.copy(alpha = 0.16f)
                        gNum == bookmarkedGlobal -> goldColor.copy(alpha = 0.20f)
                        isSecdeRun -> allahRed.copy(alpha = 0.06f)
                        else -> Color.Transparent
                    }
                    // RTL sırasında line.tokens[i] en sağda, line.tokens[j] en soldadır
                    val runLeft = (line.tokens[j].leftPx - bgPadX).coerceAtLeast(0f)
                    val runRight = (line.tokens[i].rightPx + bgPadX).coerceAtMost(size.width)
                    if (bgColor != Color.Transparent) {
                        drawRoundRect(
                            color = bgColor,
                            topLeft = Offset(runLeft, bandTop),
                            size = Size((runRight - runLeft).coerceAtLeast(8f), bandHeight),
                            cornerRadius = sharedCorner
                        )
                    }
                    if (isSecdeRun) {
                        // Basılı Türkiye Diyanet Mushaflarındaki geleneksel kırmızı secde üst çizgisi
                        val overlineY = (bandTop + 1.dp.toPx()).coerceAtLeast(1f)
                        drawLine(
                            color = allahRed.copy(alpha = 0.72f),
                            start = Offset(runLeft + 2.dp.toPx(), overlineY),
                            end = Offset((runRight - 2.dp.toPx()).coerceAtLeast(runLeft + 4.dp.toPx()), overlineY),
                            strokeWidth = secdeLineStroke,
                            cap = StrokeCap.Round
                        )
                    }
                    i = j + 1
                }
            }

            val showCursor = animAlpha > 0.01f && ref != null
            val cursorPadX = 3.dp.toPx()
            val cursorCorner = sharedCorner
            val cursorTopLeft = if (showCursor) {
                Offset((animLeft - cursorPadX).coerceAtLeast(0f), animTop.coerceAtLeast(0f))
            } else Offset.Zero
            val cursorBoxSize = if (showCursor) {
                Size(
                    width = (animWidth + cursorPadX * 2f).coerceAtMost((size.width - cursorTopLeft.x).coerceAtLeast(14f)),
                    height = animHeight.coerceAtMost((size.height - cursorTopLeft.y).coerceAtLeast(16f))
                )
            } else Size.Zero

            // 2) Takip imlecinin yarı saydam dolgusunu yazının ALTINA çiz (Arapça harfler net ve keskin kalsın!)
            if (showCursor) {
                drawRoundRect(
                    color = cursorColor.copy(alpha = 0.24f * animAlpha),
                    topLeft = cursorTopLeft,
                    size = cursorBoxSize,
                    cornerRadius = cursorCorner
                )
            }

            // 3) İki yana yaslı Mushaf kelimelerini, ayet güllerini ve secde mihrap nişanını çiz
            for (line in paragraph.lines) {
                for (tok in line.tokens) {
                    val lr = measuredLayouts.getOrNull(tok.tokenIndex) ?: continue
                    drawText(
                        textLayoutResult = lr,
                        topLeft = Offset(tok.leftPx, tok.topPx)
                    )
                    if (tok.isRosette && tok.ayahGlobalNumber in secdeGlobals) {
                        val cx = (tok.leftPx + tok.rightPx) * 0.5f
                        val archW = 6.dp.toPx()
                        val archH = 5.5.dp.toPx()
                        val baseY = (tok.topPx + 4.dp.toPx()).coerceAtLeast(archH + 2f)
                        val mihrab = Path().apply {
                            moveTo(cx - archW, baseY)
                            lineTo(cx - archW, baseY - archH * 0.45f)
                            quadraticTo(cx, baseY - archH * 1.35f, cx + archW, baseY - archH * 0.45f)
                            lineTo(cx + archW, baseY)
                        }
                        drawPath(
                            path = mihrab,
                            color = allahRed,
                            style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawCircle(
                            color = allahRed,
                            radius = 1.3.dp.toPx(),
                            center = Offset(cx, baseY - archH * 0.22f)
                        )
                    }
                }
            }

            // 4) Sıfır kaymalı yarı saydam yeşil takip imlecinin zarif çerçevesi
            if (showCursor) {
                drawRoundRect(
                    color = cursorColor.copy(alpha = 0.80f * animAlpha),
                    topLeft = cursorTopLeft,
                    size = cursorBoxSize,
                    cornerRadius = cursorCorner,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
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
                    text = QuranRepository.formatTurkishMushafArabic(nameAr, LocalQuranFontStyle.current),
                    fontFamily = mushafFont,
                    fontSize = 19.sp,
                    color = goldColor
                )
            }
        }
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

/** Fonttan bağımsız, her hatta aynı keskinlikte çizilen geleneksel Mushaf secde mihrap nişanı (۩). */
@Composable
private fun SecdeMihrabIcon(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = (w * 0.13f).coerceAtLeast(1.2.dp.toPx())
        val pad = strokeW * 0.7f
        val path = Path().apply {
            moveTo(pad, h - pad)
            lineTo(pad, h * 0.45f)
            quadraticTo(w * 0.5f, -h * 0.08f, w - pad, h * 0.45f)
            lineTo(w - pad, h - pad)
        }
        drawPath(path = path, color = color, style = Stroke(width = strokeW, cap = StrokeCap.Round))
        drawLine(
            color = color,
            start = Offset(pad * 0.6f, h - pad),
            end = Offset(w - pad * 0.6f, h - pad),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = color,
            radius = (w * 0.11f).coerceAtLeast(1.3.dp.toPx()),
            center = Offset(w * 0.5f, h * 0.62f)
        )
    }
}

/** Yalnızca secde ayeti bulunan 15 Mushaf sayfasının üstünde beliren zarif tilâvet secdesi şeridi. */
@Composable
private fun SecdePageBanner(
    secdeAyahs: List<Pair<QuranAyah, SecdeAyahInfo>>,
    allahRed: Color,
    goldColor: Color,
    primaryText: Color,
    onClick: () -> Unit
) {
    val label = secdeAyahs.joinToString(" • ") { (_, info) ->
        if (info.type == SecdeType.SHAFII_EXTRA) {
            "${info.surahNameTr} ${info.ayahNumber} (Şâfiî)"
        } else {
            "${info.surahNameTr} ${info.ayahNumber}"
        }
    }
    val allShafii = secdeAyahs.all { it.second.type == SecdeType.SHAFII_EXTRA }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = allahRed.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, allahRed.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                SecdeMihrabIcon(color = allahRed, modifier = Modifier.size(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = if (allShafii) "Secde Ayeti (Şâfiî) • $label" else "Secde Ayeti • $label",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = allahRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Bu sayfada tilâvet secdesi ayeti var",
                        fontSize = 10.sp,
                        color = primaryText.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = goldColor.copy(alpha = 0.16f),
                border = BorderStroke(0.8.dp, allahRed.copy(alpha = 0.35f))
            ) {
                Text(
                    text = "Tilâvet Secdesi ⓘ",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = allahRed,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/** Tilâvet Secdesi kısa rehberi ve sayfadaki secde ayetlerinin Diyanet notu. */
@Composable
private fun TilavetSecdesiDialog(
    secdeAyahs: List<Pair<QuranAyah, SecdeAyahInfo>>,
    allahRed: Color,
    goldColor: Color,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecdeMihrabIcon(color = allahRed, modifier = Modifier.size(20.dp))
                Text(
                    text = "Tilâvet Secdesi",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = allahRed
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                secdeAyahs.forEach { (ayah, info) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = allahRed.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, allahRed.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "${ayah.surahNameTr} Sûresi • ${ayah.numberInSurah}. Ayet (Sayfa ${ayah.page})",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = allahRed
                            )
                            Text(
                                text = info.noteTr,
                                fontSize = 11.5.sp,
                                color = cs.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = goldColor.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, goldColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Tilâvet Secdesi Nasıl Yapılır?",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = QuranRepository.TILAVET_SECDESI_GUIDE_TR,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = cs.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Anladım", fontWeight = FontWeight.Bold)
            }
        }
    )
}

