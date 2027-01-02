package com.acavdar.mikat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acavdar.mikat.R
import com.acavdar.mikat.core.*
import com.acavdar.mikat.notifications.PrayerAlarmReceiver
import com.acavdar.mikat.sensors.CompassTelemetry
import com.acavdar.mikat.sensors.GpsState
import com.acavdar.mikat.sensors.GpsTelemetry
import com.acavdar.mikat.ui.components.ArQiblaView
import com.acavdar.mikat.ui.components.HorologicalCompass
import com.acavdar.mikat.ui.components.QiblaMapSection
import com.acavdar.mikat.ui.components.SolarArcCanvas
import com.acavdar.mikat.ui.theme.LocalMikatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MainTab(val label: String) {
    VAKITLER("Vakitler"),
    KURAN("Kur'an"),
    KIBLE("Kıble"),
    IBADET("İbadet"),
    TAKVIM("Takvim")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MikatAppRoot(
    prefs: AppPreferences,
    selectedDate: LocalDate,
    schedule: DailyPrayerSchedule,
    liveStatus: LivePrayerStatus,
    localClockStr: String,
    compass: CompassTelemetry,
    gps: GpsTelemetry,
    qiblaBearing: Double,
    kaabaDistanceKm: Double,
    solarHint: SolarQiblaHint,
    onToggleGps: () -> Unit,
    onQiblaActiveChanged: (Boolean) -> Unit = {},
    onRecalibrateCompass: () -> Unit = {},
    onArVerticalModeChanged: (Boolean) -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
    onSelectCity: (CityLocation) -> Unit,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit,
    onToggleAlarm: (PrayerKey) -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit,
    availableUpdate: UpdateInfo? = null,
    updateDownloadProgress: Float? = null,
    updateErrorText: String? = null,
    onDismissUpdate: () -> Unit = {},
    onStartUpdateDownload: (UpdateInfo) -> Unit = {},
    onManualCheckUpdate: () -> Unit = {}
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    var currentTab by remember { mutableStateOf(MainTab.VAKITLER) }
    var ibadetSection by remember { mutableStateOf<IbadetSection?>(null) }
    var ibadetResetNonce by remember { mutableIntStateOf(0) }
    var quranJumpSurah by remember { mutableStateOf<Int?>(null) }
    var quranJumpAyah by remember { mutableStateOf<Int?>(null) }
    var quranReaderActive by remember { mutableStateOf(false) }
    var quranFullscreen by remember { mutableStateOf(false) }
    var ibadetReaderActive by remember { mutableStateOf(false) }
    var ibadetFullscreen by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }

    BackHandler(enabled = currentTab != MainTab.VAKITLER) {
        quranReaderActive = false
        quranFullscreen = false
        ibadetReaderActive = false
        ibadetFullscreen = false
        ibadetSection = null
        currentTab = MainTab.VAKITLER
    }

    LaunchedEffect(currentTab) {
        if (currentTab != MainTab.KURAN) {
            quranReaderActive = false
            quranFullscreen = false
        }
        if (currentTab != MainTab.IBADET) {
            ibadetReaderActive = false
            ibadetFullscreen = false
        }
    }

    LaunchedEffect(Unit) {
        delay(2300L)
        showSplash = false
    }

    val hideTopBar = (currentTab == MainTab.KURAN && (quranReaderActive || quranFullscreen)) ||
        (currentTab == MainTab.IBADET && (ibadetReaderActive || ibadetFullscreen))
    val hideBottomBar = (currentTab == MainTab.KURAN && quranFullscreen) ||
        (currentTab == MainTab.IBADET && ibadetFullscreen)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = cs.background,
            topBar = {
                if (!hideTopBar) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = cs.background,
                            titleContentColor = cs.onBackground
                        ),
                        title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_ikra_emblem),
                                contentDescription = IkraI18n.appName(prefs.appLanguage),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = IkraI18n.appName(prefs.appLanguage),
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    lineHeight = 19.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = prefs.location.name,
                                    fontSize = 11.5.sp,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { showLocationDialog = true }
                                )
                            }
                        }
                    },
                    actions = {
                        val isGpsGreen = gps.state == GpsState.LOCKED || gps.state == GpsState.SEARCHING
                        Surface(
                            onClick = onToggleGps,
                            shape = CircleShape,
                            color = if (isGpsGreen) extras.alignedSoft else cs.surface,
                            border = BorderStroke(
                                1.2.dp,
                                when {
                                    isGpsGreen -> extras.aligned
                                    gps.state == GpsState.NO_PERMISSION || gps.state == GpsState.PROVIDER_DISABLED -> extras.warn.copy(alpha = 0.7f)
                                    else -> extras.border
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = "GPS",
                                    tint = when {
                                        isGpsGreen -> extras.aligned
                                        gps.state == GpsState.NO_PERMISSION || gps.state == GpsState.PROVIDER_DISABLED -> extras.warn
                                        else -> cs.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = when (gps.state) {
                                        GpsState.LOCKED -> gps.accuracyMeters?.let { "±${it}m" } ?: "GPS"
                                        GpsState.SEARCHING -> "GPS..."
                                        else -> "GPS"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isGpsGreen) extras.aligned else cs.onSurface
                                )
                            }
                        }

                        IconButton(onClick = { showLocationDialog = true }) {
                            Icon(
                                Icons.Rounded.LocationOn,
                                contentDescription = "Konum Seç",
                                tint = if (isGpsGreen) extras.aligned else extras.brass
                            )
                        }
                        IconButton(onClick = { showSettingsDialog = true }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Ayarlar")
                        }
                        IconButton(onClick = { onUpdatePrefs(prefs.copy(darkTheme = !prefs.darkTheme)) }) {
                            Icon(
                                imageVector = if (prefs.darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Tema Değiştir"
                            )
                        }
                    }
                    )
                }
            },
            bottomBar = {
                if (!hideBottomBar) {
                    NavigationBar(
                        containerColor = cs.surface,
                        tonalElevation = 2.dp
                    ) {
                        val lang = prefs.appLanguage
                        NavigationBarItem(
                            selected = currentTab == MainTab.VAKITLER,
                            onClick = { currentTab = MainTab.VAKITLER },
                            icon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                            label = { Text(IkraI18n.pick(lang, "Vakitler", "Prayers"), fontSize = 10.5.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.KURAN,
                            onClick = { currentTab = MainTab.KURAN },
                            icon = { Icon(Icons.Rounded.MenuBook, contentDescription = null) },
                            label = { Text(IkraI18n.pick(lang, "Kur'an", "Qur'an"), fontSize = 10.5.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.KIBLE,
                            onClick = { currentTab = MainTab.KIBLE },
                            icon = { Icon(Icons.Rounded.Explore, contentDescription = null) },
                            label = { Text(IkraI18n.pick(lang, "Kıble", "Qibla"), fontSize = 10.5.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.IBADET,
                            onClick = {
                                ibadetSection = null
                                ibadetResetNonce++
                                ibadetReaderActive = false
                                ibadetFullscreen = false
                                currentTab = MainTab.IBADET
                            },
                            icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                            label = { Text(IkraI18n.pick(lang, "İbadet", "Worship"), fontSize = 10.5.sp, maxLines = 1, softWrap = false) }
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.TAKVIM,
                            onClick = { currentTab = MainTab.TAKVIM },
                            icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
                            label = { Text(IkraI18n.pick(lang, "Takvim", "Calendar"), fontSize = 10.5.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            val ezanLive by com.acavdar.mikat.notifications.EzanPlayerService.liveState.collectAsState()
            val ctxBanner = androidx.compose.ui.platform.LocalContext.current
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (ezanLive.isPlaying) {
                    Surface(
                        color = cs.primary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ezanLive.title.ifBlank { "Ezan Çalıyor" },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ezanLive.soundLabel} • Ses: %${(ezanLive.volumeLevel * 100).toInt()}",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        com.acavdar.mikat.notifications.EzanPlayerService.sendControlAction(
                                            ctxBanner,
                                            com.acavdar.mikat.notifications.EzanPlayerService.ACTION_VOL_DOWN
                                        )
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.VolumeDown, contentDescription = "Sesi Kıs", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = {
                                        com.acavdar.mikat.notifications.EzanPlayerService.sendControlAction(
                                            ctxBanner,
                                            com.acavdar.mikat.notifications.EzanPlayerService.ACTION_VOL_UP
                                        )
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Sesi Aç", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                Surface(
                                    onClick = {
                                        com.acavdar.mikat.notifications.EzanPlayerService.sendControlAction(
                                            ctxBanner,
                                            com.acavdar.mikat.notifications.EzanPlayerService.ACTION_STOP
                                        )
                                    },
                                    shape = CircleShape,
                                    color = extras.heroAccent
                                ) {
                                    Text(
                                        text = "Kapat",
                                        color = Color(0xFF1A221F),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (currentTab) {
                        MainTab.VAKITLER -> PrayerTimesTab(
                        prefs = prefs,
                        selectedDate = selectedDate,
                        schedule = schedule,
                        liveStatus = liveStatus,
                        localClockStr = localClockStr,
                        qiblaBearing = qiblaBearing,
                        onPrevDay = onPrevDay,
                        onNextDay = onNextDay,
                        onToday = onToday,
                        onToggleAlarm = onToggleAlarm,
                        onOpenQibla = { currentTab = MainTab.KIBLE },
                        onOpenQuranVerse = { surah, ayah ->
                            quranJumpSurah = surah
                            quranJumpAyah = ayah
                            currentTab = MainTab.KURAN
                        },
                        onOpenIbadetSection = { sec ->
                            ibadetSection = sec
                            currentTab = MainTab.IBADET
                        },
                        onUpdatePrefs = onUpdatePrefs,
                        onHapticTick = onHapticTick
                    )
                    MainTab.KURAN -> QuranTabScreen(
                        prefs = prefs,
                        initialJumpSurah = quranJumpSurah,
                        initialJumpAyah = quranJumpAyah,
                        onConsumeInitialJump = {
                            quranJumpSurah = null
                            quranJumpAyah = null
                        },
                        isFullscreen = quranFullscreen,
                        onFullscreenChanged = { quranFullscreen = it },
                        onReaderActiveChanged = { active ->
                            quranReaderActive = active
                            if (!active) quranFullscreen = false
                        },
                        onUpdatePrefs = onUpdatePrefs,
                        onHapticTick = onHapticTick
                    )
                    MainTab.KIBLE -> CompassTab(
                        prefs = prefs,
                        compass = compass,
                        gps = gps,
                        qiblaBearing = qiblaBearing,
                        kaabaDistanceKm = kaabaDistanceKm,
                        solarHint = solarHint,
                        onToggleGps = onToggleGps,
                        onQiblaActiveChanged = onQiblaActiveChanged,
                        onRecalibrateCompass = onRecalibrateCompass,
                        onArVerticalModeChanged = onArVerticalModeChanged,
                        onOpenLocationSettings = onOpenLocationSettings,
                        onOpenLocationPicker = { showLocationDialog = true },
                        onOpenCalibration = { showCalibrationDialog = true }
                    )
                    MainTab.IBADET -> IbadetHubScreen(
                        prefs = prefs,
                        currentPrayer = liveStatus.current.key,
                        initialSection = ibadetSection,
                        resetToGridNonce = ibadetResetNonce,
                        isFullscreen = ibadetFullscreen,
                        onFullscreenChanged = { ibadetFullscreen = it },
                        onReaderActiveChanged = { active ->
                            ibadetReaderActive = active
                            if (!active) ibadetFullscreen = false
                        },
                        onUpdatePrefs = onUpdatePrefs,
                        onHapticTick = onHapticTick,
                        onOpenQuranSurah = { surah, ayah ->
                            ibadetReaderActive = false
                            ibadetFullscreen = false
                            quranJumpSurah = surah
                            quranJumpAyah = ayah
                            currentTab = MainTab.KURAN
                        }
                    )
                        MainTab.TAKVIM -> TakvimTab(prefs = prefs)
                    }

                    // Sayfa büyük modda (tam ekran) veya herhangi bir sekmede tek dokunuşla Ana Sayfa'ya dönüş simgesi
                    if (currentTab != MainTab.VAKITLER) {
                        Surface(
                            onClick = {
                                onHapticTick(false)
                                quranReaderActive = false
                                quranFullscreen = false
                                ibadetReaderActive = false
                                ibadetFullscreen = false
                                ibadetSection = null
                                currentTab = MainTab.VAKITLER
                            },
                            shape = CircleShape,
                            color = cs.surface.copy(alpha = 0.86f),
                            border = BorderStroke(1.dp, extras.brass.copy(alpha = 0.55f)),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(
                                    start = 10.dp,
                                    bottom = if (hideTopBar) 52.dp else 10.dp
                                )
                                .size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = "Ana Sayfa",
                                    tint = cs.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // İlk Açılış Karşılama Ekranı ("Yaratan Rabbinin adıyla oku")
        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = 600))
        ) {
            IkraSplashOverlay(
                lang = prefs.appLanguage,
                onDismiss = { showSplash = false }
            )
        }
    }

    if (showLocationDialog) {
        LocationPickerDialog(
            current = prefs.location,
            lang = prefs.appLanguage,
            onDismiss = { showLocationDialog = false },
            onUseGps = {
                showLocationDialog = false
                onToggleGps()
            },
            onSelectCity = { city ->
                showLocationDialog = false
                onSelectCity(city)
            }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            prefs = prefs,
            onDismiss = { showSettingsDialog = false },
            onUpdate = onUpdatePrefs,
            onManualCheckUpdate = onManualCheckUpdate
        )
    }

    if (showCalibrationDialog) {
        CalibrationDialog(onDismiss = { showCalibrationDialog = false })
    }

    if (availableUpdate != null && !showSplash) {
        UpdateAvailableDialog(
            info = availableUpdate,
            downloadProgress = updateDownloadProgress,
            errorText = updateErrorText,
            onDismiss = onDismissUpdate,
            onInstallClick = { onStartUpdateDownload(availableUpdate) }
        )
    }
}

private enum class DailyFeedTab { AYET, HADIS, DUA }

private data class ShareCardPayload(
    val badge: String,
    val arabic: String?,
    val quote: String,
    val source: String
)

/**
 * Yenilenmiş kompakt & işlevsel İkra Namaz Ana Ekranı:
 * - İnce tarih şeridi (Miladî + Hicrî)
 * - Hero kartı: Büyütülmüş Güneş & Ay gök kubbesi, tıklanabilir şehir adı ve Kıble kısayol rozeti
 * - 📖 Kur'an'da Kaldığım Yer devam şeridi (ayraç varsa tek tıkla tam o ayete gider)
 * - 6 vakit 3×2 kompakt ızgara (tek tıkla alarm aç/kapa)
 * - 4'lü hızlı İbadet kısayol şeridi (Tesbihat • Cevşen • Zikir • İmsakiye)
 * - Birleşik sekmeli Ayet | Hadis | Vaktin Duası kartı (Varsayılan Meal + Diğer Mealler + 🎨 Çerçeveli Kart Paylaş)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PrayerTimesTab(
    prefs: AppPreferences,
    selectedDate: LocalDate,
    schedule: DailyPrayerSchedule,
    liveStatus: LivePrayerStatus,
    localClockStr: String,
    qiblaBearing: Double,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit,
    onToggleAlarm: (PrayerKey) -> Unit,
    onOpenQibla: () -> Unit,
    onOpenQuranVerse: (Int, Int) -> Unit,
    onOpenIbadetSection: (IbadetSection) -> Unit,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val lang = prefs.appLanguage
    val zoneId = remember(prefs.location.timeZoneId) {
        runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
    }
    val isToday = selectedDate == LocalDate.now(zoneId)
    val nowTime = remember(localClockStr, zoneId) { LocalTime.now(zoneId) }

    var verseOffset by remember { mutableIntStateOf(0) }
    var hadithOffset by remember { mutableIntStateOf(0) }
    var feedTab by remember { mutableStateOf(DailyFeedTab.AYET) }
    var sharePayload by remember { mutableStateOf<ShareCardPayload?>(null) }
    var otherMealsAyah by remember { mutableStateOf<QuranAyah?>(null) }
    var quickPrayerSettingsKey by remember { mutableStateOf<PrayerKey?>(null) }

    // 6.236 Ayetlik tam Kur'an havuzundan Günün Ayeti + 500 Riyâzü's-Sâlihîn hadisinden Günün Hadisi
    var richVerse by remember { mutableStateOf<QuranAyah?>(null) }
    var richHadith by remember { mutableStateOf<RichHadith?>(null) }
    var bookmarkSummary by remember { mutableStateOf<Triple<String, Int, Int>?>(null) } // (sureAdı, ayet, sayfa)

    LaunchedEffect(selectedDate, verseOffset) {
        richVerse = withContext(Dispatchers.IO) {
            QuranRepository.dailyVerseFor(context, selectedDate, verseOffset)
        }
    }
    LaunchedEffect(selectedDate, hadithOffset) {
        richHadith = withContext(Dispatchers.IO) {
            QuranRepository.dailyHadithFor(context, selectedDate, hadithOffset)
        }
    }
    LaunchedEffect(prefs.quranBookmarkSurah, prefs.quranBookmarkAyah) {
        if (prefs.quranBookmarkSurah in 1..114 && prefs.quranBookmarkAyah >= 1) {
            bookmarkSummary = withContext(Dispatchers.IO) {
                runCatching {
                    val (surahs, _) = QuranRepository.loadQuran(context)
                    val s = surahs.firstOrNull { it.number == prefs.quranBookmarkSurah }
                    val a = s?.ayahs?.firstOrNull { it.numberInSurah == prefs.quranBookmarkAyah }
                    if (s != null && a != null) Triple(s.nameTr, a.numberInSurah, a.page) else null
                }.getOrNull()
            }
        } else {
            bookmarkSummary = null
        }
    }

    val fallbackVerse = remember(selectedDate, verseOffset) {
        IslamicContent.verseForDate(selectedDate, verseOffset)
    }
    val fallbackHadith = remember(selectedDate, hadithOffset) {
        IslamicContent.hadithForDate(selectedDate, hadithOffset)
    }

    // Çift Güneşli Gökyüzü Yayı hesaplaması (Şu anki güneş + Sıradaki namaz vaktindeki güneş)
    val sunriseEntry = schedule.times[PrayerKey.GUNES]
    val sunsetEntry = schedule.times[PrayerKey.AKSAM]
    val sunriseMin = (sunriseEntry?.hour ?: 7) * 60 + (sunriseEntry?.minute ?: 0)
    val sunsetMin = (sunsetEntry?.hour ?: 18) * 60 + (sunsetEntry?.minute ?: 0)
    val nowMin = nowTime.hour * 60 + nowTime.minute
    val nextMin = liveStatus.next.hour * 60 + liveStatus.next.minute

    fun skyFraction(m: Int): Pair<Float, Boolean> {
        return if (m in sunriseMin..sunsetMin && sunsetMin > sunriseMin) {
            ((m - sunriseMin).toFloat() / (sunsetMin - sunriseMin).toFloat()).coerceIn(0f, 1f) to true
        } else {
            val nightDur = ((1440 - sunsetMin) + sunriseMin).coerceAtLeast(1)
            val elapsed = if (m > sunsetMin) (m - sunsetMin) else (1440 - sunsetMin + m)
            (elapsed.toFloat() / nightDur.toFloat()).coerceIn(0f, 1f) to false
        }
    }

    val (nowSkyFrac, isDayNow) = skyFraction(nowMin)
    val (nextSkyFrac, isDayNext) = skyFraction(nextMin)

    val contextualDua = remember(nowTime.hour, selectedDate.dayOfWeek) {
        SpiritualLibrary.contextualDuaFor(nowTime, selectedDate.dayOfWeek)
    }
    val fastStatus = remember(selectedDate) { SpiritualLibrary.evaluateSunnahFast(selectedDate) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1) İnce Tarih Şeridi
        Surface(
            shape = RoundedCornerShape(13.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPrevDay, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Önceki gün", modifier = Modifier.size(19.dp))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(enabled = !isToday) { onToday() }
                ) {
                    Text(
                        text = PrayerCalculator.formatGregorianTr(selectedDate),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        lineHeight = 15.sp
                    )
                    Text(
                        text = PrayerCalculator.formatHijriTr(selectedDate),
                        fontSize = 11.sp,
                        lineHeight = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = extras.brass
                    )
                }
                IconButton(onClick = onNextDay, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Sonraki gün", modifier = Modifier.size(19.dp))
                }
            }
        }

        // 2) ÇİFT GÜNEŞLİ HERO KARTI (Kompakt, Dengeli Orantı — Vakitler İlk Ekranda Belirgin Görünür)
        val heroColors = if (isDayNow) {
            listOf(extras.heroStart, extras.heroEnd)
        } else {
            listOf(Color(0xFF10263E), Color(0xFF0A1526))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(heroColors))
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    val curName = IkraI18n.prayerName(liveStatus.current.key, lang)
                    val nextName = IkraI18n.prayerName(liveStatus.next.key, lang)
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "ŞU AN: ${curName.uppercase(Locale("tr", "TR"))}",
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            letterSpacing = 0.7.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                        Text(
                            text = localClockStr,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 21.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${nextName.uppercase(Locale("tr", "TR"))} VAKTİNE KALAN",
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            letterSpacing = 0.6.sp,
                            color = extras.heroAccent,
                            maxLines = 1
                        )
                        Text(
                            text = PrayerCalculator.formatCountdown(liveStatus.remainingSeconds),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 21.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = extras.heroAccent,
                            maxLines = 1
                        )
                    }
                }

                val prayerTicks = remember(schedule) {
                    listOf(PrayerKey.IMSAK, PrayerKey.OGLE, PrayerKey.IKINDI, PrayerKey.YATSI).mapNotNull { pk ->
                        val e = schedule.times[pk] ?: return@mapNotNull null
                        val (f, d) = skyFraction(e.hour * 60 + e.minute)
                        val phase = if (d) f else 1f + f
                        com.acavdar.mikat.ui.components.CelestialTick(phase = phase, label = pk.titleTr)
                    }
                }

                SolarArcCanvas(
                    nowFraction = nowSkyFrac,
                    nextFraction = nextSkyFrac,
                    isDayNow = isDayNow,
                    isDayNext = isDayNext,
                    nowLabel = "${if (isDayNow) "☀" else "☽"} $localClockStr",
                    nextLabel = "${IkraI18n.prayerName(liveStatus.next.key, lang)} ${liveStatus.next.formatted}",
                    sunriseLabel = "☀ ${sunriseEntry?.formatted ?: "--:--"}",
                    sunsetLabel = "☽ ${sunsetEntry?.formatted ?: "--:--"}",
                    dayWatermark = "GÜNDÜZ",
                    nightWatermark = "GECE",
                    prayerTicks = prayerTicks,
                    accentColor = extras.heroAccent
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val nowSymbol = if (isDayNow) "☀" else "☽"
                    val nextSymbol = if (isDayNext) "☀" else "☽"
                    Text(
                        text = "$nowSymbol ${if (isDayNow) "Gündüz" else "Gece"} → $nextSymbol ${liveStatus.next.key.titleTr} • ${schedule.methodName}",
                        fontSize = 10.5.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        onClick = onOpenQibla,
                        shape = CircleShape,
                        color = extras.heroAccent.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, extras.heroAccent.copy(alpha = 0.55f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Explore,
                                contentDescription = null,
                                tint = extras.heroAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Kıble ${qiblaBearing.roundToInt()}°",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 3) Kur'an'da Kaldığım Yer İnce Devam Şeridi (Ayraç kayıtlıysa tek tıkla açar)
        bookmarkSummary?.let { (surahName, ayahNum, pageNum) ->
            Surface(
                onClick = { onOpenQuranVerse(prefs.quranBookmarkSurah, prefs.quranBookmarkAyah) },
                shape = RoundedCornerShape(13.dp),
                color = cs.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.primary.copy(alpha = 0.16f),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kur'an'da Kaldığım Yer",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary,
                            letterSpacing = 0.4.sp
                        )
                        Text(
                            text = "$surahName Suresi • $ayahNum. Ayet (Sayfa $pageNum)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Devam →",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary
                    )
                }
            }
        }

        // Ramazan / Sünnet Oruç Şeridi (özel bir oruç günündeysek)
        fastStatus.todayLabel?.let { fastLbl ->
            Surface(
                onClick = { onOpenIbadetSection(IbadetSection.IMSAKIYE) },
                shape = RoundedCornerShape(12.dp),
                color = extras.brassSoft,
                border = BorderStroke(1.dp, extras.brass.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "🌙 $fastLbl",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text("İmsakiye →", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.primary)
                }
            }
        }

        // Kerahat Uyarısı (yalnızca kerahat vaktindeyken görünür)
        liveStatus.kerahatWarning?.let { warning ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extras.warnSoft,
                border = BorderStroke(1.dp, extras.warn.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = extras.warn, modifier = Modifier.size(16.dp))
                    Text(text = warning, fontSize = 11.5.sp, color = extras.warn, fontWeight = FontWeight.Medium)
                }
            }
        }

        // 4) TÜM 6 VAKİT 3x2 KOMPAKT IZGARADA (Kısa bas: alarm aç/kapa • Uzun bas: vakit ses & bildirim ayarı)
        val gridRows = PrayerKey.entries.chunked(3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (rowKeys in gridRows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (key in rowKeys) {
                        val entry = schedule.times[key]
                        val isCurrent = isToday && liveStatus.current.key == key
                        val isNext = isToday && liveStatus.next.key == key
                        val alarmOn = key in prefs.enabledAlarms

                        val bg = when {
                            isCurrent -> cs.primary.copy(alpha = 0.12f)
                            isNext -> extras.brassSoft
                            else -> cs.surface
                        }
                        val borderCol = when {
                            isCurrent -> cs.primary
                            isNext -> extras.brass
                            else -> extras.border
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = bg,
                            border = BorderStroke(if (isCurrent || isNext) 1.5.dp else 1.dp, borderCol),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = { onToggleAlarm(key) },
                                    onLongClick = {
                                        onHapticTick(true)
                                        quickPrayerSettingsKey = key
                                    }
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = key.titleTr,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = when {
                                            isCurrent -> cs.primary
                                            isNext -> extras.brass
                                            else -> cs.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (alarmOn) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                        contentDescription = "${key.titleTr} alarm",
                                        tint = if (alarmOn) extras.brass else cs.onSurfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }

                                Text(
                                    text = entry?.formatted ?: "--:--",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 18.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    maxLines = 1
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 22.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        isCurrent -> BadgePill("ŞU AN", cs.primary, cs.onPrimary)
                                        isNext -> BadgePill("SIRADAKİ", extras.brass, Color.White)
                                        else -> {
                                            val snd = prefs.prayerSounds[key] ?: SoundOption.defaultFor(key)
                                            Text(
                                                text = snd.shortLabel,
                                                fontSize = 10.sp,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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

        // 5) 4'lü Hızlı İbadet Erişim Şeridi (Tesbihat • Cevşen • Zikir • İmsakiye)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            QuickActionPill(IkraI18n.pick(lang, "Tesbihat", "Tasbihat"), Icons.Rounded.AutoAwesome, Modifier.weight(1f)) {
                onOpenIbadetSection(IbadetSection.TESBIHAT)
            }
            QuickActionPill(IkraI18n.pick(lang, "Cevşen", "Jawshan"), Icons.Rounded.MenuBook, Modifier.weight(1f)) {
                onOpenIbadetSection(IbadetSection.CEVSEN)
            }
            QuickActionPill(IkraI18n.pick(lang, "Zikir", "Dhikr"), Icons.Rounded.TouchApp, Modifier.weight(1f)) {
                onOpenIbadetSection(IbadetSection.ZIKIR)
            }
            QuickActionPill(IkraI18n.pick(lang, "İmsakiye", "Schedule"), Icons.Rounded.CalendarMonth, Modifier.weight(1f)) {
                onOpenIbadetSection(IbadetSection.IMSAKIYE)
            }
        }

        // 6) BİRLEŞİK SEKMELİ "AYET | HADİS | VAKTİN DUASI" KARTI (+ Yenile + Çerçeveli Kart Paylaş + Diğer Mealler)
        val (selectedVerseText, selectedMealLabel) = remember(richVerse, prefs.quranMealSource, fallbackVerse) {
            val rv = richVerse
            if (rv != null) {
                QuranRepository.mealTextFor(rv, prefs.quranMealSource)
            } else {
                fallbackVerse.text to "Diyanet İşleri"
            }
        }
        val verseSourceLabel = richVerse?.let {
            "${it.surahNameTr}, ${it.numberInSurah} ($selectedMealLabel)"
        } ?: fallbackVerse.source
        val hadithText = richHadith?.text ?: fallbackHadith.text
        val hadithSource = richHadith?.source ?: fallbackHadith.source

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                // Üst Sekme + Yenile & Paylaş Çubuğu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val tabs = listOf(
                        DailyFeedTab.AYET to IkraI18n.pick(lang, "Ayet", "Verse"),
                        DailyFeedTab.HADIS to IkraI18n.pick(lang, "Hadis", "Hadith"),
                        DailyFeedTab.DUA to IkraI18n.pick(lang, "Dua", "Dua")
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        tabs.forEach { (tab, title) ->
                            val active = feedTab == tab
                            Surface(
                                onClick = { feedTab = tab },
                                shape = CircleShape,
                                color = if (active) cs.primary else cs.primary.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, if (active) cs.primary else extras.border)
                            ) {
                                Text(
                                    text = title,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) Color.White else cs.onSurfaceVariant,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (feedTab != DailyFeedTab.DUA) {
                        Surface(
                            onClick = {
                                if (feedTab == DailyFeedTab.AYET) verseOffset++ else hadithOffset++
                            },
                            shape = CircleShape,
                            color = cs.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Yenile",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            sharePayload = when (feedTab) {
                                DailyFeedTab.AYET -> ShareCardPayload(
                                    badge = IkraI18n.pick(lang, "Günün Ayeti", "Verse of the Day"),
                                    arabic = richVerse?.let {
                                        QuranRepository.stripLeadingBismillah(it.surahNumber, it.numberInSurah, it.arabic).second
                                    },
                                    quote = selectedVerseText,
                                    source = verseSourceLabel
                                )
                                DailyFeedTab.HADIS -> ShareCardPayload(
                                    badge = IkraI18n.pick(lang, "Günün Hadis-i Şerifi", "Hadith of the Day"),
                                    arabic = null,
                                    quote = hadithText,
                                    source = hadithSource
                                )
                                DailyFeedTab.DUA -> ShareCardPayload(
                                    badge = "${IkraI18n.pick(lang, "Vaktin Duası", "Prayer of the Hour")} • ${contextualDua.category}",
                                    arabic = contextualDua.arabic.takeIf { it.isNotBlank() },
                                    quote = contextualDua.meaning,
                                    source = contextualDua.title
                                )
                            }
                        },
                        shape = CircleShape,
                        color = extras.brassSoft,
                        border = BorderStroke(1.dp, extras.brass.copy(alpha = 0.45f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Kart Paylaş",
                                tint = extras.brass,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = IkraI18n.pick(lang, "Paylaş", "Share"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = extras.brass,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Sekme İçeriği
                when (feedTab) {
                    DailyFeedTab.AYET -> {
                        Text(
                            text = "“$selectedVerseText”",
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = cs.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "— $verseSourceLabel",
                                fontSize = 10.5.sp,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        richVerse?.let { rv ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = IkraI18n.pick(lang, "Diğer Mealler ▾", "Other Meals ▾"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = extras.brass,
                                    modifier = Modifier.clickable { otherMealsAyah = rv }
                                )
                                Text(
                                    text = IkraI18n.pick(lang, "Kur'an'da Oku →", "Read in Qur'an →"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.primary,
                                    modifier = Modifier.clickable { onOpenQuranVerse(rv.surahNumber, rv.numberInSurah) }
                                )
                            }
                        }
                    }
                    DailyFeedTab.HADIS -> {
                        Text(
                            text = "“$hadithText”",
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = cs.onSurface
                        )
                        Text(
                            text = "— $hadithSource",
                            fontSize = 10.5.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                    DailyFeedTab.DUA -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${contextualDua.title} • ${contextualDua.category}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = cs.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = IkraI18n.pick(lang, "Tümü →", "All →"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = extras.brass,
                                modifier = Modifier.clickable { onOpenIbadetSection(IbadetSection.DUA_ILMIHAL) }
                            )
                        }
                        if (contextualDua.arabic.isNotBlank()) {
                            Text(
                                text = contextualDua.arabic,
                                fontSize = 17.sp,
                                lineHeight = 27.sp,
                                textAlign = TextAlign.Right,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                color = cs.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            text = contextualDua.meaning,
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            lineHeight = 18.5.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // Çerçeveli Kart Paylaşım Penceresi (3 Tezhip Tema + 1080x1350 PNG + Metin Paylaş)
    sharePayload?.let { payload ->
        ShareCardDialog(
            payload = payload,
            lang = lang,
            onDismiss = { sharePayload = null }
        )
    }

    // Günün Ayeti için "Diğer Hocalar / Mealler" + "Varsayılan Yap" Penceresi
    otherMealsAyah?.let { targetAyah ->
        HomeOtherMealsDialog(
            ayah = targetAyah,
            currentDefault = prefs.quranMealSource,
            onSelectDefault = { ms -> onUpdatePrefs(prefs.copy(quranMealSource = ms)) },
            onDismiss = { otherMealsAyah = null }
        )
    }

    // Vakit kartına uzun basılınca açılan o vakte özel hızlı bildirim & ses ayar penceresi
    quickPrayerSettingsKey?.let { targetKey ->
        PrayerQuickSettingsDialog(
            prayerKey = targetKey,
            prayerTimeFormatted = schedule.times[targetKey]?.formatted ?: "--:--",
            prefs = prefs,
            onUpdatePrefs = onUpdatePrefs,
            onDismiss = { quickPrayerSettingsKey = null }
        )
    }
}

@Composable
private fun PrayerQuickSettingsDialog(
    prayerKey: PrayerKey,
    prayerTimeFormatted: String,
    prefs: AppPreferences,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    val alarmEnabled = prayerKey in prefs.enabledAlarms
    val assignedSound = prefs.prayerSounds[prayerKey] ?: SoundOption.defaultFor(prayerKey)
    var isPlaying by remember { mutableStateOf(false) }
    var showSoundPicker by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { com.acavdar.mikat.notifications.EzanPlayerService.stopPreview() }
    }

    AlertDialog(
        onDismissRequest = {
            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
            onDismiss()
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (alarmEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                    contentDescription = null,
                    tint = if (alarmEnabled) extras.brass else cs.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text("${prayerKey.titleTr} Vakti Bildirimi", fontFamily = FontFamily.Serif, fontSize = 18.sp)
                    Text(
                        text = "Bugünkü vakit: $prayerTimeFormatted",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (alarmEnabled) cs.primary.copy(alpha = 0.08f) else extras.subtleSurface,
                    border = BorderStroke(1.dp, if (alarmEnabled) cs.primary.copy(alpha = 0.3f) else extras.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bildirim / Ezan Açık", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                text = if (alarmEnabled) "${prayerKey.titleTr} vakti girince haber verilir" else "Bu vakit için bildirim kapalı",
                                fontSize = 11.sp,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = alarmEnabled,
                            onCheckedChange = { enabled ->
                                val next = prefs.enabledAlarms.toMutableSet().apply {
                                    if (enabled) add(prayerKey) else remove(prayerKey)
                                }
                                onUpdatePrefs(prefs.copy(enabledAlarms = next))
                            }
                        )
                    }
                }

                SoundSettingRow(
                    label = "${prayerKey.titleTr} Sesi",
                    selectedOption = assignedSound,
                    isPlaying = isPlaying,
                    onTogglePlay = {
                        if (isPlaying) {
                            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                            isPlaying = false
                        } else {
                            isPlaying = assignedSound.usesMediaFile
                            com.acavdar.mikat.notifications.EzanPlayerService.playPreview(context, assignedSound) {
                                isPlaying = false
                            }
                        }
                    },
                    onOpenPicker = {
                        com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                        isPlaying = false
                        showSoundPicker = true
                    }
                )

                Text(
                    text = "İpucu: Ana sayfadaki vakit kutusuna kısa dokunarak alarmı açıp kapatabilir, uzun basarak sesini değiştirebilirsiniz.",
                    fontSize = 10.5.sp,
                    lineHeight = 14.5.sp,
                    color = cs.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                onDismiss()
            }) {
                Text("Tamam")
            }
        }
    )

    if (showSoundPicker) {
        SoundPickerDialog(
            title = "${prayerKey.titleTr} Vakti Sesi",
            options = SoundOption.entries,
            selected = assignedSound,
            onSelect = { chosen ->
                val nextMap = prefs.prayerSounds.toMutableMap().apply { put(prayerKey, chosen) }
                onUpdatePrefs(prefs.copy(prayerSounds = nextMap))
                showSoundPicker = false
            },
            onDismiss = { showSoundPicker = false }
        )
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extras.border),
        modifier = modifier.defaultMinSize(minHeight = 52.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(17.dp))
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 3 Tezhip Çerçeveli Tema ile Canlı Kart Önizlemesi & 1080×1350 HD PNG Paylaşım Diyaloğu.
 */
@Composable
private fun ShareCardDialog(
    payload: ShareCardPayload,
    lang: AppLanguage,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val mushafFont = remember { FontFamily(Font(R.font.mushaf_hamdullah)) }
    var selectedTheme by remember { mutableStateOf(ShareCardTheme.EMERALD_GOLD) }
    var sharing by remember { mutableStateOf(false) }

    val bgCenter = Color(selectedTheme.bgCenter)
    val bgEdge = Color(selectedTheme.bgEdge)
    val borderPrimary = Color(selectedTheme.borderPrimary)
    val borderInner = Color(selectedTheme.borderInner)
    val textPrimary = Color(selectedTheme.textPrimary)
    val textArabic = Color(selectedTheme.textArabic)
    val textMuted = Color(selectedTheme.textMuted)
    val badgeBg = Color(selectedTheme.badgeBg)
    val badgeText = Color(selectedTheme.badgeText)
    val brandTitle = IkraI18n.pick(lang, "İKRA NAMAZ", "IQRA SALAH")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = IkraI18n.pick(lang, "Çerçeveli Kart Paylaş", "Share Framed Card"),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 3 Tema Seçici
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ShareCardTheme.entries.forEach { theme ->
                        val active = selectedTheme == theme
                        Surface(
                            onClick = { selectedTheme = theme },
                            shape = CircleShape,
                            color = if (active) Color(theme.bgCenter) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                if (active) 1.6.dp else 1.dp,
                                if (active) Color(theme.borderPrimary) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (lang == AppLanguage.TR) theme.titleTr else theme.titleEn,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color(theme.textPrimary) else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Canlı Çift Altın Çerçeveli Kart Önizlemesi
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.radialGradient(listOf(bgCenter, bgEdge)))
                        .padding(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.8.dp, borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.padding(5.dp)) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, borderInner),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = badgeBg,
                                        border = BorderStroke(1.dp, borderInner)
                                    ) {
                                        Text(
                                            text = payload.badge.uppercase(Locale("tr", "TR")),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp,
                                            color = badgeText,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 3.dp)
                                        )
                                    }

                                    if (!payload.arabic.isNullOrBlank()) {
                                        Text(
                                            text = QuranRepository.formatTurkishMushafArabic(payload.arabic),
                                            fontFamily = mushafFont,
                                            fontSize = 19.sp,
                                            lineHeight = 32.sp,
                                            color = textArabic,
                                            textAlign = TextAlign.Center,
                                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = "─── ✦ ───",
                                            fontSize = 10.sp,
                                            color = borderPrimary.copy(alpha = 0.7f)
                                        )
                                    }

                                    Text(
                                        text = "“${payload.quote.trim()}”",
                                        fontFamily = FontFamily.Serif,
                                        fontSize = 13.5.sp,
                                        lineHeight = 20.sp,
                                        color = textPrimary,
                                        textAlign = TextAlign.Center
                                    )

                                    Text(
                                        text = "— ${payload.source}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = textMuted,
                                        textAlign = TextAlign.Center
                                    )

                                    Text(
                                        text = "✦  $brandTitle  ✦",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.4.sp,
                                        color = textMuted.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Ana Paylaşım Butonu (1080x1350 HD Görsel PNG)
                Button(
                    onClick = {
                        if (sharing) return@Button
                        sharing = true
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                ShareCardGenerator.renderAndShareCard(
                                    context = context,
                                    theme = selectedTheme,
                                    badge = payload.badge,
                                    arabic = payload.arabic,
                                    quote = payload.quote,
                                    source = payload.source,
                                    footerBrand = brandTitle
                                )
                            }
                            sharing = false
                            onDismiss()
                        }
                    },
                    enabled = !sharing,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (sharing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = IkraI18n.pick(lang, "Görsel Kart Olarak Paylaş", "Share as Framed Image"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = {
                        ShareCardGenerator.sharePlainText(
                            context = context,
                            badge = payload.badge,
                            arabic = payload.arabic,
                            quote = payload.quote,
                            source = payload.source,
                            footerBrand = IkraI18n.appName(lang)
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.TextSnippet, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = IkraI18n.pick(lang, "Metin Olarak Paylaş", "Share as Text"),
                        fontSize = 12.5.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(IkraI18n.pick(lang, "Kapat", "Close")) }
        }
    )
}

@Composable
private fun HomeOtherMealsDialog(
    ayah: QuranAyah,
    currentDefault: MealSource,
    onSelectDefault: (MealSource) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var loading by remember(ayah.globalNumber) { mutableStateOf(true) }
    var extraMeals by remember(ayah.globalNumber) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    LaunchedEffect(ayah.globalNumber) {
        loading = true
        extraMeals = withContext(Dispatchers.IO) {
            QuranRepository.fetchExtraMealsOnline(ayah.surahNumber, ayah.numberInSurah)
        }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${ayah.surahNameTr} ${ayah.numberInSurah}. Ayet — Diğer Mealler",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp
                )
                Text(
                    text = "Varsayılan: ${currentDefault.titleTr}",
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
                    Triple(MealSource.DIYANET, "Diyanet İşleri Başkanlığı", ayah.diyanet),
                    Triple(MealSource.YAZIR, "Elmalılı Hamdi Yazır", ayah.yazir),
                    Triple(MealSource.VAKFI, "Türkiye Diyanet Vakfı", ayah.vakfi)
                )
                offlineMeals.forEach { (source, author, txt) ->
                    val isDef = currentDefault == source
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = author,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDef) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = { onSelectDefault(source) },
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
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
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
                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Çevrimiçi mealler getiriliyor…", fontSize = 12.sp)
                    }
                } else if (extraMeals.isEmpty()) {
                    Text("Çevrimiçi ek mealler için internet bağlantısı gerekir.", fontSize = 11.5.sp, color = cs.onSurfaceVariant)
                } else {
                    for ((author, txt) in extraMeals) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(author, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant)
                            Text(txt, fontSize = 13.sp, lineHeight = 19.sp, color = cs.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Kapat") }
        }
    )
}

@Composable
private fun CompassTab(
    prefs: AppPreferences,
    compass: CompassTelemetry,
    gps: GpsTelemetry,
    qiblaBearing: Double,
    kaabaDistanceKm: Double,
    solarHint: SolarQiblaHint,
    onToggleGps: () -> Unit,
    onQiblaActiveChanged: (Boolean) -> Unit = {},
    onRecalibrateCompass: () -> Unit = {},
    onArVerticalModeChanged: (Boolean) -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
    onOpenLocationPicker: () -> Unit = {},
    onOpenCalibration: () -> Unit
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    // 0 = Kıble, 1 = Harita, 2 = AR Kamera, 3 = Pusula
    var viewMode by remember { mutableIntStateOf(0) }
    var showSolarGuide by remember { mutableStateOf(false) }

    // Sayfa açılınca GPS ve otomatik pusula kalibrasyonu başlar; sayfadan çıkınca GPS kapanır
    DisposableEffect(Unit) {
        onQiblaActiveChanged(true)
        onDispose { onQiblaActiveChanged(false) }
    }

    // Yalnızca AR Kamera görünümünde dikey eksen eşlemesini zorla
    LaunchedEffect(viewMode) {
        onArVerticalModeChanged(viewMode == 2)
    }

    val heading = compass.trueHeading
    val dir = QiblaMath.getCardinalDirection(heading)
    val qDir = QiblaMath.getCardinalDirection(qiblaBearing)
    val guidance = QiblaMath.getQiblaGuidance(heading, qiblaBearing, tolerance = 2.5)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 4'lü Mod Seçici: Kıble | Harita | AR Kamera | Pusula
        Surface(
            shape = CircleShape,
            color = extras.subtleSurface,
            border = BorderStroke(1.dp, extras.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            val cLang = prefs.appLanguage
            Row(modifier = Modifier.padding(3.dp)) {
                ModeChip(IkraI18n.pick(cLang, "Kıble", "Qibla"), selected = viewMode == 0, modifier = Modifier.weight(1f)) { viewMode = 0 }
                ModeChip(IkraI18n.pick(cLang, "Harita", "Map"), selected = viewMode == 1, modifier = Modifier.weight(1f)) { viewMode = 1 }
                ModeChip(IkraI18n.pick(cLang, "AR Kamera", "AR Camera"), selected = viewMode == 2, modifier = Modifier.weight(1.15f)) { viewMode = 2 }
                ModeChip(IkraI18n.pick(cLang, "Pusula", "Compass"), selected = viewMode == 3, modifier = Modifier.weight(1f)) { viewMode = 3 }
            }
        }

        // Konum Durumu / Kapalıysa Net Uyarı Şeridi (Kıble açısı konuma göre değişir!)
        when (gps.state) {
            GpsState.NO_PERMISSION, GpsState.PROVIDER_DISABLED -> {
                val isPerm = gps.state == GpsState.NO_PERMISSION
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = extras.warnSoft,
                    border = BorderStroke(1.1.dp, extras.warn.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.LocationOff, contentDescription = null, tint = extras.warn, modifier = Modifier.size(19.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isPerm) "Konum izni kapalı — Kıble yanlış hesaplanabilir!"
                                    else "Telefonun konum (GPS) servisi kapalı!",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = extras.warn
                                )
                                Text(
                                    text = "Kıble açısı şu an kayıtlı '${prefs.location.name}' konumuna göre hesaplanıyor. Doğru yön için konumu açın veya GPS yoksa bulunduğunuz yeri manuel olarak doğru girin.",
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = cs.onSurface
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { if (isPerm) onToggleGps() else onOpenLocationSettings() },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                            ) {
                                Text(if (isPerm) "Konum İzni Ver" else "Konumu Aç", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onOpenLocationPicker,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, extras.warn.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                            ) {
                                Text("Konumu Manuel Gir", fontSize = 11.sp, color = cs.onSurface)
                            }
                        }
                    }
                }
            }
            GpsState.IDLE -> {
                Surface(
                    onClick = onOpenLocationPicker,
                    shape = RoundedCornerShape(12.dp),
                    color = extras.brassSoft,
                    border = BorderStroke(1.dp, extras.brass.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = extras.brass, modifier = Modifier.size(16.dp))
                        Text(
                            text = "GPS kapalı — Kıble '${prefs.location.name}' konumuna göre hesaplanıyor. Canlı konum için yukarıdaki GPS butonuna dokunun.",
                            fontSize = 11.sp,
                            lineHeight = 14.5.sp,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            GpsState.SEARCHING, GpsState.LOCKED -> {
                Surface(
                    shape = CircleShape,
                    color = extras.alignedSoft,
                    border = BorderStroke(1.dp, extras.aligned.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = extras.aligned, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (gps.state == GpsState.LOCKED) {
                                "Canlı konum aktif • ${prefs.location.name}${gps.accuracyMeters?.let { " (±${it}m)" } ?: ""}"
                            } else {
                                "Canlı konum alınıyor • ${prefs.location.name}..."
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = extras.aligned,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (viewMode == 1) {
            QiblaMapSection(
                lat = prefs.location.lat,
                lng = prefs.location.lng,
                qiblaBearing = qiblaBearing,
                kaabaDistanceKm = kaabaDistanceKm
            )
            return@Column
        }

        if (viewMode == 2) {
            ArQiblaView(
                heading = heading,
                qiblaBearing = qiblaBearing,
                distanceKm = kaabaDistanceKm
            )
            Surface(shape = RoundedCornerShape(12.dp), color = extras.brassSoft, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Telefonu dik tutup yavaşça çevirin. Kâbe işareti ekranın ortasına geldiğinde Kıbleye tam hizalanmış olursunuz (WGS-84: %.2f° • %,d km)."
                        .format(Locale("tr", "TR"), qiblaBearing, kaabaDistanceKm.roundToInt()),
                    fontSize = 11.5.sp,
                    color = cs.onSurface,
                    modifier = Modifier.padding(11.dp)
                )
            }
            return@Column
        }

        val isQiblaMode = viewMode == 0

        // Canlı Hassas Yönlendirme Kartı
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isQiblaMode && guidance.aligned) extras.alignedSoft else cs.surface,
            border = BorderStroke(
                1.2.dp,
                if (isQiblaMode && guidance.aligned) extras.aligned else extras.border
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 15.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isQiblaMode) guidance.label else "Yön: ${dir.name} (${dir.abbr})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = if (isQiblaMode && guidance.aligned) extras.aligned else cs.onSurface
                    )
                    Text(
                        text = if (compass.isAutoCalibrating) "Pusula otomatik kalibre ediliyor…"
                        else if (isQiblaMode) guidance.sublabel
                        else "Gerçek Kuzeye sapma: %.1f°".format(Locale.US, abs(QiblaMath.signedAngleDiff(0.0, heading))),
                        fontSize = 11.5.sp,
                        color = if (compass.isAutoCalibrating) extras.aligned else cs.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "%.1f°".format(Locale.US, heading),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = dir.name, fontSize = 11.5.sp, color = cs.onSurfaceVariant)
                }
            }
        }

        if (compass.needsCalibration || compass.magneticInterference || !compass.sensorAvailable) {
            Surface(
                onClick = {
                    onRecalibrateCompass()
                    onOpenCalibration()
                },
                shape = RoundedCornerShape(12.dp),
                color = extras.warnSoft,
                border = BorderStroke(1.dp, extras.warn.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = extras.warn, modifier = Modifier.size(18.dp))
                    Text(
                        text = when {
                            !compass.sensorAvailable -> "Manyetometre sensörü yok — Harita sekmesinden Kıble hattını görebilirsiniz."
                            compass.magneticInterference -> "Manyetik parazit (${compass.magneticFieldMicroTesla.roundToInt()} µT / normal ~${compass.expectedFieldMicroTesla.roundToInt()} µT)! Metalden uzaklaşıp telefonu havada 8 çizerek kalibre edin."
                            else -> "Manyetometre hassasiyeti düşük — telefonu havada 8 çizerek kalibrasyonu tamamlayın."
                        },
                        fontSize = 11.5.sp,
                        color = extras.warn,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        val needsCal = compass.needsCalibration || compass.magneticInterference
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            HorologicalCompass(
                headingDeg = heading.toFloat(),
                qiblaBearingDeg = qiblaBearing.toFloat(),
                isQiblaMode = isQiblaMode,
                isAligned = guidance.aligned,
                sunAzimuthDeg = if (solarHint.available) solarHint.sun.azimuth.toFloat() else null,
                pitchDeg = compass.pitchDeg,
                rollDeg = compass.rollDeg,
                isLevel = compass.isLevel,
                modifier = Modifier.widthIn(max = 286.dp)
            )
            // Pusulanın sağ üst köşesinde zarif, tek "Kalibre Et" butonu (tıklayınca sensörü yeniler ve rehberi açar)
            Surface(
                onClick = {
                    onRecalibrateCompass()
                    onOpenCalibration()
                },
                shape = CircleShape,
                color = if (needsCal) extras.warnSoft else cs.surface.copy(alpha = 0.92f),
                border = BorderStroke(
                    1.dp,
                    if (needsCal) extras.warn.copy(alpha = 0.7f) else extras.border
                ),
                shadowElevation = 2.dp,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Kalibre Et",
                        tint = if (needsCal) extras.warn else cs.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Kalibre Et",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (needsCal) extras.warn else cs.onSurface,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricTile("KIBLE (WGS-84)", "%.2f° %s".format(Locale.US, qiblaBearing, qDir.abbr), Modifier.weight(1f))
            MetricTile("KÂBE MESAFE", "${"%,d".format(Locale("tr", "TR"), kaabaDistanceKm.roundToInt())} km", Modifier.weight(1f))
            val dSign = if (compass.declination >= 0) "+" else ""
            val dSide = if (compass.declination >= 0) "D" else "B"
            MetricTile("MANYETİK SAPMA", "$dSign%.1f° $dSide".format(Locale.US, compass.declination), Modifier.weight(1f))
        }

        val levelTxt = if (compass.isLevel) "Yatay ✓" else "${compass.tiltDeg.roundToInt()}° (Yatay tutun)"
        val altTxt = gps.altitudeMeters?.let { " • ${it}m" } ?: ""
        Text(
            text = "${gps.statusText}$altTxt • ${compass.magneticFieldMicroTesla.roundToInt()} µT • ${compass.sourceLabel} • $levelTxt",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        // Güneş ile Kıble Doğrulama Kartı + Açılır "Nasıl Yapılır?" Adım Adım Rehberi
        Surface(
            onClick = { showSolarGuide = !showSolarGuide },
            shape = RoundedCornerShape(14.dp),
            color = extras.brassSoft,
            border = BorderStroke(1.dp, extras.brass.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = extras.brass, modifier = Modifier.size(18.dp))
                        Text("Güneş ile Kıble Doğrulaması", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = cs.onSurface)
                    }
                    Text(
                        text = if (showSolarGuide) "Gizle ▲" else "Nasıl yapılır? ▾",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary
                    )
                }
                Text(text = solarHint.text, fontSize = 11.5.sp, color = cs.onSurface)
                if (showSolarGuide) {
                    HorizontalDivider(color = extras.brass.copy(alpha = 0.25f))
                    Text(
                        text = "1. Güneş'e dönün: Açık alanda veya pencereden yüzünüzü doğrudan Güneş'e çevirin (gölgeniz tam arkanızda olsun).\n" +
                            "2. Belirtilen açı kadar dönün: Yukarıda yazan derece kadar sağa veya sola dönün (45° ≈ yarım çeyrek, 90° ≈ tam sağ/sol yan, 180° ≈ tam arkanız).\n" +
                            "3. Neden %100 güvenilir? Güneş'in açısı konumunuza ve saatinize göre astronomik hesaplanır; metal, mıknatıs veya telefon kılıfı pusulayı saptırsa bile Güneş doğrulaması asla yanılmaz.",
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun BadgePill(text: String, bg: Color, fg: Color) {
    Surface(shape = CircleShape, color = bg) {
        Text(
            text = text,
            color = fg,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ModeChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) cs.primary else Color.Transparent,
        modifier = modifier.defaultMinSize(minHeight = 34.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
            Text(
                text = text,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extras.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, fontSize = 9.5.sp, color = cs.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LocationPickerDialog(
    current: CityLocation,
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onUseGps: () -> Unit,
    onSelectCity: (CityLocation) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val localResults = remember(query) { CitiesRepository.search(query, limit = 20) }
    var onlineResults by remember { mutableStateOf<List<CityLocation>>(emptyList()) }
    var searchingOnline by remember { mutableStateOf(false) }
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme

    LaunchedEffect(query, lang) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            onlineResults = emptyList()
            searchingOnline = false
            return@LaunchedEffect
        }
        searchingOnline = true
        delay(320L)
        onlineResults = withContext(Dispatchers.IO) {
            CitiesRepository.searchWorldwideOnline(trimmed, lang.code)
        }
        searchingOnline = false
    }

    val mergedResults = remember(localResults, onlineResults) {
        val seen = HashSet<String>()
        val list = ArrayList<CityLocation>()
        for (c in localResults + onlineResults) {
            val k = "${c.name.lowercase()}_${(c.lat * 10).roundToInt()}_${(c.lng * 10).roundToInt()}"
            if (seen.add(k)) list.add(c)
        }
        list
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                IkraI18n.pick(lang, "Dünya Geneli Konum Seç", "Select Worldwide Location"),
                fontFamily = FontFamily.Serif
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onUseGps,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 42.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(IkraI18n.pick(lang, "Gerçek GPS ile Otomatik Bul", "Auto-Detect with Live GPS"))
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            IkraI18n.pick(lang, "Dünyadan herhangi bir şehir ara…", "Search any city worldwide…"),
                            fontSize = 13.sp
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (searchingOnline) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text(
                            IkraI18n.pick(lang, "Dünya genelinde aranıyor…", "Searching worldwide…"),
                            fontSize = 11.5.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 270.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(mergedResults) { city ->
                        val selected = city.name == current.name && city.country == current.country
                        Surface(
                            onClick = { onSelectCity(city) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) cs.primary.copy(alpha = 0.12f) else extras.subtleSurface,
                            border = BorderStroke(1.dp, if (selected) cs.primary else Color.Transparent)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(city.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${city.country} • ${city.timeZoneId}", fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    text = "%.2f°, %.2f°".format(Locale.US, city.lat, city.lng),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(IkraI18n.pick(lang, "Kapat", "Close")) }
        }
    )
}

@Composable
private fun SettingsDialog(
    prefs: AppPreferences,
    onDismiss: () -> Unit,
    onUpdate: (AppPreferences) -> Unit,
    onManualCheckUpdate: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val lang = prefs.appLanguage
    var playingTag by remember { mutableStateOf<String?>(null) }
    var pickerTargetPrayer by remember { mutableStateOf<PrayerKey?>(null) }
    var smartPickerTarget by remember { mutableStateOf<String?>(null) } // "pre", "kerahat", "friday"
    var methodMenuExpanded by remember { mutableStateOf(false) }
    var asrMenuExpanded by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { com.acavdar.mikat.notifications.EzanPlayerService.stopPreview() }
    }

    AlertDialog(
        onDismissRequest = {
            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
            onDismiss()
        },
        title = {
            Text(
                IkraI18n.pick(lang, "Ayarlar ve Ezan Sesleri", "Settings & Adhan Sounds"),
                fontFamily = FontFamily.Serif
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Üst Çubukta Canlı Geri Sayım & Ses Kısma Tuşuyla Susturma
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Üst Çubukta Canlı Geri Sayım",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "Kilit ekranı ve bildirim çubuğunda kalan süreyi gösterir",
                                    fontSize = 10.5.sp,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.ongoingCountdownNotification,
                                onCheckedChange = { onUpdate(prefs.copy(ongoingCountdownNotification = it)) }
                            )
                        }
                        HorizontalDivider(color = cs.primary.copy(alpha = 0.16f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ses Kısma Tuşuyla Ezanı Sustur",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "Ezan veya uyarı çalarken ses kısma tuşuna tek basışta anında kapatır",
                                    fontSize = 10.5.sp,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.volumeDownStopsEzan,
                                onCheckedChange = { onUpdate(prefs.copy(volumeDownStopsEzan = it)) }
                            )
                        }
                    }
                }
                // Bildirim Sağlığı & 5 Saniye Gerçek Alarm Testi
                var refreshTick by remember { mutableIntStateOf(0) }
                val hasNotifPerm = remember(refreshTick) {
                    com.acavdar.mikat.notifications.PrayerAlarmScheduler.hasNotificationPermission(context)
                }
                val hasExactAlarm = remember(refreshTick) {
                    com.acavdar.mikat.notifications.PrayerAlarmScheduler.canScheduleExactAlarms(context)
                }
                val ignoresBattery = remember(refreshTick) {
                    com.acavdar.mikat.notifications.PrayerAlarmScheduler.isIgnoringBatteryOptimizations(context)
                }
                val allHealthy = hasNotifPerm && hasExactAlarm && ignoresBattery

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (allHealthy) cs.primary.copy(alpha = 0.08f) else Color(0xFFFFF4E5),
                    border = BorderStroke(
                        1.dp,
                        if (allHealthy) cs.primary.copy(alpha = 0.25f) else Color(0xFFE0A94B)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (allHealthy) "✓ Bildirim & Alarm Motoru Tam Hazır" else "⚠ Bildirimlerin Gelmesi İçin İzinler",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (allHealthy) cs.primary else Color(0xFF8A5300)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${if (hasNotifPerm) "✓" else "✕"} Bildirim İzni",
                                fontSize = 11.sp,
                                color = if (hasNotifPerm) cs.primary else Color(0xFFB42318)
                            )
                            if (!hasNotifPerm) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                            }
                                            context.startActivity(intent)
                                        }
                                        refreshTick++
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                                ) { Text("İzin Ver", fontSize = 11.sp) }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${if (hasExactAlarm) "✓" else "✕"} Tam Zamanlı Alarm",
                                fontSize = 11.sp,
                                color = if (hasExactAlarm) cs.primary else Color(0xFFB42318)
                            )
                            if (!hasExactAlarm && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            val intent = android.content.Intent(
                                                android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                                android.net.Uri.parse("package:${context.packageName}")
                                            )
                                            context.startActivity(intent)
                                        }
                                        refreshTick++
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                                ) { Text("Aktif Et", fontSize = 11.sp) }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${if (ignoresBattery) "✓" else "⚠"} Arka Plan Pil Muafiyeti",
                                fontSize = 11.sp,
                                color = if (ignoresBattery) cs.primary else Color(0xFF9A5B00)
                            )
                            if (!ignoresBattery) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            val intent = android.content.Intent(
                                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                                android.net.Uri.parse("package:${context.packageName}")
                                            )
                                            context.startActivity(intent)
                                        }
                                        refreshTick++
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                                ) { Text("Kısıtlamayı Kaldır", fontSize = 11.sp) }
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                com.acavdar.mikat.notifications.PrayerAlarmScheduler.scheduleTestAlarmInSeconds(
                                    context = context,
                                    soundOption = prefs.preAlertSound,
                                    delaySeconds = 5
                                )
                                android.widget.Toast.makeText(
                                    context,
                                    "5 sn sonra gerçek alarm çalacak — ekranı kilitleyip test edebilirsiniz.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                                refreshTick++
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 38.dp)
                        ) {
                            Text("🔔 5 sn Sonra Gerçek Alarm Testi", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Text("Her Vakit İçin Ezan / Bildirim Sesi", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    "Her vakit için yandaki 'Seç' butonundan stüdyo ezanı, gerçek Türk Neyi, Kanun veya farklı tonlar seçebilirsiniz.",
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant
                )

                // Hızlı Ezan Paket Seçenekleri (Mişari Uzun • İstanbul 5 Vakit • Kısa Ezan)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = {
                            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                            playingTag = null
                            val nextMap = prefs.prayerSounds.mapValues { (k, v) ->
                                when (k) {
                                    PrayerKey.GUNES -> v
                                    PrayerKey.IMSAK -> SoundOption.EZAN_MISHARY_SABAH_UZUN
                                    else -> SoundOption.EZAN_MISHARY_UZUN
                                }
                            }
                            onUpdate(prefs.copy(prayerSounds = nextMap))
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                    ) {
                        Text("Mişari Uzun", fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = {
                            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                            playingTag = null
                            val nextMap = prefs.prayerSounds.mapValues { (k, v) ->
                                if (k == PrayerKey.GUNES) v else SoundOption.defaultFor(k)
                            }
                            onUpdate(prefs.copy(prayerSounds = nextMap))
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                    ) {
                        Text("İstanbul 5 Vakit", fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = {
                            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                            playingTag = null
                            val nextMap = prefs.prayerSounds.mapValues { (k, v) ->
                                if (k == PrayerKey.GUNES) v else SoundOption.EZAN_KISA_MISHARY
                            }
                            onUpdate(prefs.copy(prayerSounds = nextMap))
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                    ) {
                        Text("Kısa Ezan", fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                val prayerRows = listOf(
                    PrayerKey.IMSAK to "Sabah (İmsak)",
                    PrayerKey.GUNES to "Güneş",
                    PrayerKey.OGLE to "Öğle",
                    PrayerKey.IKINDI to "İkindi",
                    PrayerKey.AKSAM to "Akşam",
                    PrayerKey.YATSI to "Yatsı"
                )

                for ((pKey, pLabel) in prayerRows) {
                    val assigned = prefs.prayerSounds[pKey] ?: SoundOption.defaultFor(pKey)
                    val tag = "prayer_${pKey.name}"
                    val isPlayingThis = playingTag == tag

                    SoundSettingRow(
                        label = pLabel,
                        selectedOption = assigned,
                        isPlaying = isPlayingThis,
                        onTogglePlay = {
                            if (isPlayingThis) {
                                com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                playingTag = null
                            } else {
                                playingTag = if (assigned.usesMediaFile) tag else null
                                com.acavdar.mikat.notifications.EzanPlayerService.playPreview(context, assigned) {
                                    playingTag = null
                                }
                            }
                        },
                        onOpenPicker = {
                            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                            playingTag = null
                            pickerTargetPrayer = pKey
                        }
                    )
                }

                HorizontalDivider()
                Text("Akıllı Bildirimler & Sessiz Mod", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

                // 1) Vakit Öncesi Ön Uyarı + Bağımsız Bildirim Sesi
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.subtleSurface,
                    border = BorderStroke(1.dp, extras.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("Vakit Öncesi Ön Uyarı", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            for ((lbl, min) in listOf("Kapalı" to 0, "10 dk" to 10, "15 dk" to 15, "30 dk" to 30)) {
                                val active = prefs.preAlertMinutes == min
                                Surface(
                                    onClick = { onUpdate(prefs.copy(preAlertMinutes = min)) },
                                    shape = CircleShape,
                                    color = if (active) cs.primary else cs.surface,
                                    border = BorderStroke(1.dp, if (active) cs.primary else extras.border),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = lbl,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) cs.onPrimary else cs.onSurface,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        if (prefs.preAlertMinutes > 0) {
                            SmartAlertSoundCompactRow(
                                label = "Ön Uyarı Sesi",
                                selectedOption = prefs.preAlertSound,
                                isPlaying = playingTag == "smart_pre",
                                onTogglePlay = {
                                    if (playingTag == "smart_pre") {
                                        com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                        playingTag = null
                                    } else {
                                        playingTag = if (prefs.preAlertSound.usesMediaFile) "smart_pre" else null
                                        com.acavdar.mikat.notifications.EzanPlayerService.playPreview(
                                            context, prefs.preAlertSound
                                        ) { playingTag = null }
                                    }
                                },
                                onOpenPicker = {
                                    com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                    playingTag = null
                                    smartPickerTarget = "pre"
                                }
                            )
                        }
                    }
                }

                // 2) Vakit Çıkış (Kerahat) Uyarısı + Bağımsız Bildirim Sesi
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.subtleSurface,
                    border = BorderStroke(1.dp, extras.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SettingSwitchRow(
                            title = "Vakit Çıkış (Kerahat) Uyarısı",
                            subtitle = "Vaktin çıkmasına 20 dakika kala hatırlatır",
                            checked = prefs.kerahatExitAlertEnabled
                        ) { onUpdate(prefs.copy(kerahatExitAlertEnabled = it)) }
                        if (prefs.kerahatExitAlertEnabled) {
                            SmartAlertSoundCompactRow(
                                label = "Kerahat Uyarı Sesi",
                                selectedOption = prefs.kerahatExitSound,
                                isPlaying = playingTag == "smart_kerahat",
                                onTogglePlay = {
                                    if (playingTag == "smart_kerahat") {
                                        com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                        playingTag = null
                                    } else {
                                        playingTag = if (prefs.kerahatExitSound.usesMediaFile) "smart_kerahat" else null
                                        com.acavdar.mikat.notifications.EzanPlayerService.playPreview(
                                            context, prefs.kerahatExitSound
                                        ) { playingTag = null }
                                    }
                                },
                                onOpenPicker = {
                                    com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                    playingTag = null
                                    smartPickerTarget = "kerahat"
                                }
                            )
                        }
                    }
                }

                // 3) Cuma Namazı Hatırlatıcısı + Bağımsız Bildirim Sesi
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.subtleSurface,
                    border = BorderStroke(1.dp, extras.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SettingSwitchRow(
                            title = "Cuma Namazı Hatırlatıcısı",
                            subtitle = "Cuma günleri Öğleden 45 dk önce hatırlatır",
                            checked = prefs.fridayReminderEnabled
                        ) { onUpdate(prefs.copy(fridayReminderEnabled = it)) }
                        if (prefs.fridayReminderEnabled) {
                            SmartAlertSoundCompactRow(
                                label = "Cuma Hatırlatma Sesi",
                                selectedOption = prefs.fridayReminderSound,
                                isPlaying = playingTag == "smart_friday",
                                onTogglePlay = {
                                    if (playingTag == "smart_friday") {
                                        com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                        playingTag = null
                                    } else {
                                        playingTag = if (prefs.fridayReminderSound.usesMediaFile) "smart_friday" else null
                                        com.acavdar.mikat.notifications.EzanPlayerService.playPreview(
                                            context, prefs.fridayReminderSound
                                        ) { playingTag = null }
                                    }
                                },
                                onOpenPicker = {
                                    com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                    playingTag = null
                                    smartPickerTarget = "friday"
                                }
                            )
                        }
                    }
                }

                val hasDnd = com.acavdar.mikat.notifications.SilentModeManager.hasDndPermission(context)

                SettingSwitchRow(
                    title = "Cuma Vaktinde Telefonu Sessize Al",
                    subtitle = "Cuma Öğleden 15 dk önce sessize alır, 60 dk sonra otomatik açar",
                    checked = prefs.autoSilentFridayEnabled
                ) { enabled ->
                    if (enabled && !hasDnd) {
                        com.acavdar.mikat.notifications.SilentModeManager.openDndPermissionSettings(context)
                        android.widget.Toast.makeText(
                            context,
                            "Otomatik sessiz mod için İkra'ya 'Rahatsız Etme' izni verin.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                    onUpdate(prefs.copy(autoSilentFridayEnabled = enabled))
                }

                Text("Her Vakit Namazında Otomatik Sessize Al", fontWeight = FontWeight.Medium, fontSize = 12.sp, color = cs.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    for ((lbl, min) in listOf("Kapalı" to 0, "15 dk" to 15, "20 dk" to 20, "30 dk" to 30)) {
                        val active = prefs.autoSilentPrayerMinutes == min
                        Surface(
                            onClick = {
                                if (min > 0 && !hasDnd) {
                                    com.acavdar.mikat.notifications.SilentModeManager.openDndPermissionSettings(context)
                                    android.widget.Toast.makeText(
                                        context,
                                        "Otomatik sessiz mod için İkra'ya 'Rahatsız Etme' izni verin.",
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                                onUpdate(prefs.copy(autoSilentPrayerMinutes = min))
                            },
                            shape = CircleShape,
                            color = if (active) cs.primary else extras.subtleSurface,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = lbl,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) cs.onPrimary else cs.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 7.dp)
                            )
                        }
                    }
                }

                if ((prefs.autoSilentFridayEnabled || prefs.autoSilentPrayerMinutes > 0) && !hasDnd) {
                    Surface(
                        onClick = { com.acavdar.mikat.notifications.SilentModeManager.openDndPermissionSettings(context) },
                        shape = RoundedCornerShape(10.dp),
                        color = extras.warnSoft,
                        border = BorderStroke(1.dp, extras.warn.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "⚠ Tam sessiz mod için 'Rahatsız Etme Erişimi' izni gerekli — izin vermek için dokunun.",
                            fontSize = 11.sp,
                            color = extras.warn,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider()
                // Hesaplama Yöntemi — Kompakt Açılır Seçim Çubuğu (Varsayılan: Diyanet)
                Text("Hesaplama Yöntemi", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { methodMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        color = extras.subtleSurface,
                        border = BorderStroke(1.dp, extras.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = prefs.method.displayName,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Seç",
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = methodMenuExpanded,
                        onDismissRequest = { methodMenuExpanded = false }
                    ) {
                        CalculationMethod.entries.forEach { method ->
                            val selected = prefs.method == method
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = method.displayName,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) cs.primary else cs.onSurface
                                    )
                                },
                                trailingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    onUpdate(prefs.copy(method = method))
                                    methodMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // İkindi Mezhep Hesabı — Kompakt Açılır Seçim Çubuğu
                Text("İkindi Mezhep Hesabı", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { asrMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        color = extras.subtleSurface,
                        border = BorderStroke(1.dp, extras.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = prefs.asrSchool.displayName,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Seç",
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = asrMenuExpanded,
                        onDismissRequest = { asrMenuExpanded = false }
                    ) {
                        AsrSchool.entries.forEach { asr ->
                            val selected = prefs.asrSchool == asr
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = asr.displayName,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) cs.primary else cs.onSurface
                                    )
                                },
                                trailingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    onUpdate(prefs.copy(asrSchool = asr))
                                    asrMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()
                SettingSwitchRow(
                    title = "Gerçek Kuzey (Manyetik Sapma)",
                    subtitle = "Android GeomagneticField otomatik düzeltme",
                    checked = prefs.trueNorthCorrection
                ) { onUpdate(prefs.copy(trueNorthCorrection = it)) }

                SettingSwitchRow(
                    title = "Çevrimiçi Diyanet API Eşitleme",
                    subtitle = "İnternet varsa güncel takvimi eşitle",
                    checked = prefs.useOnlineApi
                ) { onUpdate(prefs.copy(useOnlineApi = it)) }

                SettingSwitchRow(
                    title = "Titreşim Geri Bildirimi",
                    subtitle = "Kıble hizalama ve Zikirmatik dokunuş titreşimi",
                    checked = prefs.hapticFeedback
                ) { onUpdate(prefs.copy(hapticFeedback = it)) }

                HorizontalDivider()
                OutlinedButton(
                    onClick = {
                        com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                        onDismiss()
                        onManualCheckUpdate()
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Güncellemeleri Denetle (v${AppUpdateChecker.getCurrentVersionName(context)})", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                onDismiss()
            }) { Text("Tamam") }
        }
    )

    // Vakit bazlı tam ses / ezan seçici penceresi
    pickerTargetPrayer?.let { targetKey ->
        val currentOpt = prefs.prayerSounds[targetKey] ?: SoundOption.defaultFor(targetKey)
        SoundPickerDialog(
            title = "${targetKey.titleTr} Vakti Sesi",
            options = SoundOption.entries,
            selected = currentOpt,
            onSelect = { chosen ->
                val nextMap = prefs.prayerSounds.toMutableMap().apply { put(targetKey, chosen) }
                onUpdate(prefs.copy(prayerSounds = nextMap))
                pickerTargetPrayer = null
            },
            onDismiss = { pickerTargetPrayer = null }
        )
    }

    // Her akıllı bildirim için bağımsız çoklu ses seçici (Ön uyarı / Kerahat / Cuma)
    smartPickerTarget?.let { target ->
        val (title, currentOpt) = when (target) {
            "pre" -> "Vakit Öncesi Ön Uyarı Sesi" to prefs.preAlertSound
            "kerahat" -> "Vakit Çıkış (Kerahat) Uyarı Sesi" to prefs.kerahatExitSound
            else -> "Cuma Namazı Hatırlatma Sesi" to prefs.fridayReminderSound
        }
        SoundPickerDialog(
            title = title,
            options = SoundOption.smartAlertChoices,
            selected = currentOpt,
            onSelect = { chosen ->
                val updated = when (target) {
                    "pre" -> prefs.copy(preAlertSound = chosen)
                    "kerahat" -> prefs.copy(kerahatExitSound = chosen)
                    else -> prefs.copy(fridayReminderSound = chosen)
                }
                onUpdate(updated)
                smartPickerTarget = null
            },
            onDismiss = { smartPickerTarget = null }
        )
    }
}

@Composable
private fun SmartAlertSoundCompactRow(
    label: String,
    selectedOption: SoundOption,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onOpenPicker: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extras = LocalMikatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cs.surface)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = extras.brass, modifier = Modifier.size(15.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 10.sp, color = cs.onSurfaceVariant)
            Text(
                text = selectedOption.titleTr,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        FilledTonalIconButton(
            onClick = onTogglePlay,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Durdur" else "Dinle",
                tint = if (isPlaying) extras.warn else cs.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        OutlinedButton(
            onClick = onOpenPicker,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
            modifier = Modifier.defaultMinSize(minHeight = 32.dp)
        ) {
            Text("Seç ▾", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SoundSettingRow(
    label: String,
    selectedOption: SoundOption,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onOpenPicker: () -> Unit,
    subtitlePrefix: String = ""
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = extras.subtleSurface,
        border = BorderStroke(1.dp, if (isPlaying) cs.primary else extras.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Text(
                    text = "$subtitlePrefix${selectedOption.titleTr}",
                    fontSize = 11.sp,
                    color = extras.brass,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Anında dinle / durdur butonu
            FilledTonalIconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Durdur" else "Dinle",
                    tint = if (isPlaying) extras.warn else cs.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            // Yandaki "Seç ▾" butonu — o vakit için tüm seçenekleri açar
            OutlinedButton(
                onClick = onOpenPicker,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.defaultMinSize(minHeight = 36.dp)
            ) {
                Text("Seç ▾", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SoundPickerDialog(
    title: String,
    options: List<SoundOption>,
    selected: SoundOption,
    onSelect: (SoundOption) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    var playingOpt by remember { mutableStateOf<SoundOption?>(null) }

    DisposableEffect(Unit) {
        onDispose { com.acavdar.mikat.notifications.EzanPlayerService.stopPreview() }
    }

    val grouped = remember(options) {
        SoundCategory.entries.mapNotNull { cat ->
            val items = options.filter { it.category == cat }
            if (items.isEmpty()) null else cat to items
        }
    }

    AlertDialog(
        onDismissRequest = {
            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
            onDismiss()
        },
        title = { Text(title, fontFamily = FontFamily.Serif, fontSize = 18.sp) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for ((category, items) in grouped) {
                    Text(
                        text = category.titleTr,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    for (opt in items) {
                        val isChosen = opt == selected
                        val isPlayingThis = playingOpt == opt
                        Surface(
                            onClick = {
                                com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                playingOpt = null
                                onSelect(opt)
                            },
                            shape = RoundedCornerShape(11.dp),
                            color = if (isChosen) cs.primary.copy(alpha = 0.12f) else extras.subtleSurface,
                            border = BorderStroke(1.dp, if (isChosen) cs.primary else extras.border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RadioButton(
                                    selected = isChosen,
                                    onClick = {
                                        com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                        playingOpt = null
                                        onSelect(opt)
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(opt.titleTr, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(opt.descTr, fontSize = 10.sp, color = cs.onSurfaceVariant)
                                }
                                if (opt != SoundOption.SILENT) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            if (isPlayingThis) {
                                                com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                                                playingOpt = null
                                            } else {
                                                playingOpt = if (opt.usesMediaFile) opt else null
                                                com.acavdar.mikat.notifications.EzanPlayerService.playPreview(
                                                    context,
                                                    opt
                                                ) { playingOpt = null }
                                            }
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = "Dinle",
                                            tint = if (isPlayingThis) extras.warn else cs.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                onDismiss()
            }) { Text("Kapat") }
        }
    )
}

@Composable
private fun UpdateAvailableDialog(
    info: UpdateInfo,
    downloadProgress: Float?,
    errorText: String?,
    onDismiss: () -> Unit,
    onInstallClick: () -> Unit
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val isDownloading = downloadProgress != null

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = cs.primary) },
        title = {
            Text(
                text = "Yeni Güncelleme Mevcut!",
                fontFamily = FontFamily.Serif,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = CircleShape,
                    color = extras.brassSoft,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = "v${info.currentVersion} → v${info.latestVersion}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = extras.brass,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = info.releaseNotes.take(360),
                    fontSize = 12.5.sp,
                    color = cs.onSurfaceVariant,
                    lineHeight = 18.sp
                )

                if (downloadProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape)
                        )
                        Text(
                            text = "Güncelleme indiriliyor... %${(downloadProgress * 100).roundToInt()}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = cs.primary
                        )
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Text(text = errorText, fontSize = 12.sp, color = extras.warn)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onInstallClick,
                enabled = !isDownloading,
                shape = CircleShape
            ) {
                Text(if (isDownloading) "İndiriliyor..." else "Şimdi Güncelle")
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(onClick = onDismiss) { Text("Sonra") }
            }
        }
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CalibrationDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pusula Kalibrasyonu", fontFamily = FontFamily.Serif) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pusula sensörü yenilendi. Doğru yön ölçümü için aşağıdaki adımları şimdi uygulayın:",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("1. Telefonu yere paralel tutun ve kadranın ortasındaki su terazisini merkeze getirin.", fontSize = 13.sp)
                Text("2. Bileğinizle havada 2-3 kez geniş bir 8 (∞) çizerek manyetometreyi kalibre edin.", fontSize = 13.sp)
                Text("3. Mıknatıslı telefon kılıfları, hoparlörler ve metal masalardan uzaklaşın.", fontSize = 13.sp)
                Text("4. Emin olmak için Kıble sekmesindeki 'Harita & Cami' görünümünden evinizin duvarlarını altın Kıble hattıyla karşılaştırabilirsiniz.", fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tamamladım", fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
private fun IkraSplashOverlay(
    lang: AppLanguage = AppLanguage.TR,
    onDismiss: () -> Unit
) {
    val gold = Color(0xFFF2CE72)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1D5447), Color(0xFF13362E))
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF0F2A25),
                border = BorderStroke(1.5.dp, gold.copy(alpha = 0.55f)),
                modifier = Modifier.size(104.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_ikra_emblem),
                    contentDescription = IkraI18n.appName(lang),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = IkraI18n.appName(lang),
                fontFamily = FontFamily.Serif,
                fontSize = 36.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                color = gold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(1.5.dp)
                    .background(gold.copy(alpha = 0.55f))
            )

            Spacer(Modifier.height(18.dp))

            Text(
                text = IkraI18n.pick(
                    lang,
                    "Yaratan Rabbinin adıyla oku",
                    "Read in the name of your Lord who created"
                ),
                fontFamily = FontFamily.Serif,
                fontSize = 23.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFFAF6EC),
                textAlign = TextAlign.Center,
                lineHeight = 32.sp
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = IkraI18n.pick(lang, "ALAK SURESİ, 1", "SURAH AL-ALAQ, 1"),
                fontSize = 11.5.sp,
                letterSpacing = 1.6.sp,
                color = Color(0xFFFAF6EC).copy(alpha = 0.62f)
            )
        }
    }
}
