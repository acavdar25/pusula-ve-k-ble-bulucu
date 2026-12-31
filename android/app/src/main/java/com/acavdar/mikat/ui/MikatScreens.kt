package com.acavdar.mikat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    var ibadetSection by remember { mutableStateOf(IbadetSection.CEVSEN) }
    var quranJumpSurah by remember { mutableStateOf<Int?>(null) }
    var quranJumpAyah by remember { mutableStateOf<Int?>(null) }
    var quranReaderActive by remember { mutableStateOf(false) }
    var quranFullscreen by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }

    LaunchedEffect(currentTab) {
        if (currentTab != MainTab.KURAN) {
            quranReaderActive = false
            quranFullscreen = false
        }
    }

    LaunchedEffect(Unit) {
        delay(2300L)
        showSplash = false
    }

    val hideTopBar = currentTab == MainTab.KURAN && (quranReaderActive || quranFullscreen)
    val hideBottomBar = currentTab == MainTab.KURAN && quranFullscreen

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
                        Surface(
                            onClick = onToggleGps,
                            shape = CircleShape,
                            color = if (gps.state == GpsState.LOCKED) extras.alignedSoft else cs.surface,
                            border = BorderStroke(
                                1.dp,
                                if (gps.state == GpsState.LOCKED) extras.aligned else extras.border
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (gps.state) {
                                                GpsState.LOCKED -> extras.aligned
                                                GpsState.SEARCHING -> extras.brass
                                                GpsState.NO_PERMISSION, GpsState.PROVIDER_DISABLED -> extras.warn
                                                GpsState.IDLE -> cs.onSurfaceVariant
                                            }
                                        )
                                )
                                Text(
                                    text = when (gps.state) {
                                        GpsState.LOCKED -> gps.accuracyMeters?.let { "±${it}m" } ?: "GPS"
                                        GpsState.SEARCHING -> "GPS..."
                                        else -> "GPS"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (gps.state == GpsState.LOCKED) extras.aligned else cs.onSurface
                                )
                            }
                        }

                        IconButton(onClick = { showLocationDialog = true }) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = "Konum Seç", tint = extras.brass)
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
                            onClick = { currentTab = MainTab.IBADET },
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
                        onPrevDay = onPrevDay,
                        onNextDay = onNextDay,
                        onToday = onToday,
                        onToggleAlarm = onToggleAlarm,
                        onOpenQuranVerse = { surah, ayah ->
                            quranJumpSurah = surah
                            quranJumpAyah = ayah
                            currentTab = MainTab.KURAN
                        },
                        onOpenIbadetSection = { sec ->
                            ibadetSection = sec
                            currentTab = MainTab.IBADET
                        }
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
                        onOpenCalibration = { showCalibrationDialog = true }
                    )
                    MainTab.IBADET -> IbadetHubScreen(
                        prefs = prefs,
                        currentPrayer = liveStatus.current.key,
                        initialSection = ibadetSection,
                        onUpdatePrefs = onUpdatePrefs,
                        onHapticTick = onHapticTick
                    )
                        MainTab.TAKVIM -> TakvimTab(prefs = prefs)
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

/**
 * Tek ekrana sığan kompakt Namaz Vakitleri görünümü:
 * - İnce tarih şeridi (Miladî + Hicrî)
 * - Sıradaki vakit geri sayımı + Güneş yayı
 * - Tüm 6 vakit 3x2 kompakt ızgarada bir arada (kaydırma gerektirmeden)
 * - Günün Ayeti / Hadisi kartı
 */
@Composable
private fun PrayerTimesTab(
    prefs: AppPreferences,
    selectedDate: LocalDate,
    schedule: DailyPrayerSchedule,
    liveStatus: LivePrayerStatus,
    localClockStr: String,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit,
    onToggleAlarm: (PrayerKey) -> Unit,
    onOpenQuranVerse: (Int, Int) -> Unit,
    onOpenIbadetSection: (IbadetSection) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val zoneId = remember(prefs.location.timeZoneId) {
        runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
    }
    val isToday = selectedDate == LocalDate.now(zoneId)
    val nowTime = remember(localClockStr, zoneId) { LocalTime.now(zoneId) }

    var verseOffset by remember { mutableIntStateOf(0) }
    var hadithOffset by remember { mutableIntStateOf(0) }

    // 6.236 Ayetlik tam Kur'an havuzundan Günün Ayeti + 500 Riyâzü's-Sâlihîn hadisinden Günün Hadisi
    var richVerse by remember { mutableStateOf<QuranAyah?>(null) }
    var richHadith by remember { mutableStateOf<RichHadith?>(null) }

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
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // İnce Tarih Şeridi
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPrevDay, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Önceki gün", modifier = Modifier.size(20.dp))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(enabled = !isToday) { onToday() }
                ) {
                    Text(
                        text = PrayerCalculator.formatGregorianTr(selectedDate),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = PrayerCalculator.formatHijriTr(selectedDate),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = extras.brass
                    )
                }
                IconButton(onClick = onNextDay, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Sonraki gün", modifier = Modifier.size(20.dp))
                }
            }
        }

        // ÇİFT GÜNEŞLİ HERO KARTI (Şu Anki Saat + Kalan Süre + 2 Güneş Konumu)
        val heroColors = if (isDayNow) {
            listOf(extras.heroStart, extras.heroEnd)
        } else {
            listOf(Color(0xFF10263E), Color(0xFF0A1526))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(heroColors))
                .padding(horizontal = 15.dp, vertical = 12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    val lang = prefs.appLanguage
                    val curName = IkraI18n.prayerName(liveStatus.current.key, lang)
                    val nextName = IkraI18n.prayerName(liveStatus.next.key, lang)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = IkraI18n.pick(lang, "ŞU AN: ${curName.uppercase(Locale("tr", "TR"))}", "NOW: ${curName.uppercase(Locale.US)}"),
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = localClockStr,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = prefs.location.name,
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = IkraI18n.pick(lang, "${nextName.uppercase(Locale("tr", "TR"))} VAKTİNE KALAN", "UNTIL ${nextName.uppercase(Locale.US)}"),
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            color = extras.heroAccent,
                            maxLines = 1
                        )
                        Text(
                            text = PrayerCalculator.formatCountdown(liveStatus.remainingSeconds),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = extras.heroAccent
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
                    nextLabel = "${IkraI18n.prayerName(liveStatus.next.key, prefs.appLanguage)} ${liveStatus.next.formatted}",
                    sunriseLabel = "☀ ${sunriseEntry?.formatted ?: "--:--"}",
                    sunsetLabel = "☽ ${sunsetEntry?.formatted ?: "--:--"}",
                    dayWatermark = IkraI18n.pick(prefs.appLanguage, "GÜNDÜZ", "DAY"),
                    nightWatermark = IkraI18n.pick(prefs.appLanguage, "GECE", "NIGHT"),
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
                        text = IkraI18n.pick(
                            prefs.appLanguage,
                            "$nowSymbol ${if (isDayNow) "Şu an (Gündüz)" else "Şu an (Gece)"}  →  $nextSymbol ${liveStatus.next.key.titleTr}",
                            "$nowSymbol ${if (isDayNow) "Now (Day)" else "Now (Night)"}  →  $nextSymbol ${IkraI18n.prayerName(liveStatus.next.key, AppLanguage.EN)}"
                        ),
                        fontSize = 10.5.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (schedule.isOnlineSynced) "${schedule.methodName} API" else "${schedule.methodName}",
                            fontSize = 10.sp,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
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
                    Text(IkraI18n.pick(prefs.appLanguage, "İmsakiye →", "Schedule →"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.primary)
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

        // TÜM 6 VAKİT 3x2 KOMPAKT IZGARADA (ŞU AN & SIRADAKİ ROZETLERİ ASLA KESİLMEZ!)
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
                            onClick = { onToggleAlarm(key) },
                            shape = RoundedCornerShape(14.dp),
                            color = bg,
                            border = BorderStroke(if (isCurrent || isNext) 1.5.dp else 1.dp, borderCol),
                            modifier = Modifier.weight(1f)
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
                                        text = IkraI18n.prayerName(key, prefs.appLanguage),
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
                                        isCurrent -> BadgePill(IkraI18n.pick(prefs.appLanguage, "ŞU AN", "NOW"), cs.primary, cs.onPrimary)
                                        isNext -> BadgePill(IkraI18n.pick(prefs.appLanguage, "SIRADAKİ", "NEXT"), extras.brass, Color.White)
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

        // Hızlı İbadet Erişim Şeridi (Tesbihat • Cevşen • İmsakiye)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            QuickActionPill(IkraI18n.pick(prefs.appLanguage, "Tesbihat", "Tasbihat"), Icons.Rounded.AutoAwesome, Modifier.weight(1f)) {
                onOpenIbadetSection(IbadetSection.TESBIHAT)
            }
            QuickActionPill(IkraI18n.pick(prefs.appLanguage, "Cevşen", "Jawshan"), Icons.Rounded.MenuBook, Modifier.weight(1f)) {
                onOpenIbadetSection(IbadetSection.CEVSEN)
            }
            QuickActionPill(IkraI18n.pick(prefs.appLanguage, "İmsakiye", "Schedule"), Icons.Rounded.CalendarMonth, Modifier.weight(1f)) {
                onOpenIbadetSection(IbadetSection.IMSAKIYE)
            }
        }

        // Vakte Göre Akıllı Dua Kartı (Hisnü'l-Müslim)
        Surface(
            onClick = { onOpenIbadetSection(IbadetSection.DUA_ILMIHAL) },
            shape = RoundedCornerShape(14.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "VAKTİN DUASI • ${contextualDua.category.uppercase(Locale("tr", "TR"))}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        color = cs.primary
                    )
                    Text("Tümü →", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = extras.brass)
                }
                Text(text = contextualDua.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = cs.onSurface)
                Text(
                    text = contextualDua.meaning,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Günün Ayeti (6.236 Ayetlik Tam Kur'an) & Günün Hadisi (500 Riyâzü's-Sâlihîn)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "GÜNÜN AYETİ (6.236 AYETTEN)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = extras.brass
                        )
                        val vText = richVerse?.diyanet ?: fallbackVerse.text
                        val vSource = richVerse?.let { "${it.surahNameTr}, ${it.numberInSurah} (Diyanet Meali)" } ?: fallbackVerse.source
                        Text(
                            text = "“$vText”",
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = cs.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "— $vSource",
                                fontSize = 10.5.sp,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            richVerse?.let { rv ->
                                Text(
                                    text = "Kur'an'da Oku →",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.primary,
                                    modifier = Modifier.clickable { onOpenQuranVerse(rv.surahNumber, rv.numberInSurah) }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { verseOffset++ }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Başka ayet",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                HorizontalDivider(color = extras.border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "GÜNÜN HADİS-İ ŞERİFİ (RİYÂZÜ'S-SÂLİHÎN)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = cs.primary
                        )
                        Text(
                            text = "“${richHadith?.text ?: fallbackHadith.text}”",
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = cs.onSurface
                        )
                        Text(
                            text = "— ${richHadith?.source ?: fallbackHadith.source}",
                            fontSize = 10.5.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { hadithOffset++ }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Başka hadis",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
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
        shape = RoundedCornerShape(12.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extras.border),
        modifier = modifier.defaultMinSize(minHeight = 38.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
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
    onOpenCalibration: () -> Unit
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    // 0 = Kıble, 1 = Harita, 2 = AR Kamera, 3 = Pusula
    var viewMode by remember { mutableIntStateOf(0) }
    var showSolarGuide by remember { mutableStateOf(false) }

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
                        text = if (isQiblaMode) guidance.sublabel
                        else "Gerçek Kuzeye sapma: %.1f°".format(Locale.US, abs(QiblaMath.signedAngleDiff(0.0, heading))),
                        fontSize = 11.5.sp,
                        color = cs.onSurfaceVariant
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
                onClick = onOpenCalibration,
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
                            compass.magneticInterference -> "Manyetik parazit (${compass.magneticFieldMicroTesla.roundToInt()} µT / normal ~${compass.expectedFieldMicroTesla.roundToInt()} µT)! Metalden uzaklaşıp 8 çizerek kalibre edin."
                            else -> "Pusula hassasiyeti düşük — telefonu havada 8 çizerek kalibre edin."
                        },
                        fontSize = 11.5.sp,
                        color = extras.warn,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        HorologicalCompass(
            headingDeg = heading.toFloat(),
            qiblaBearingDeg = qiblaBearing.toFloat(),
            isQiblaMode = isQiblaMode,
            isAligned = guidance.aligned,
            sunAzimuthDeg = if (solarHint.available) solarHint.sun.azimuth.toFloat() else null,
            pitchDeg = compass.pitchDeg,
            rollDeg = compass.rollDeg,
            isLevel = compass.isLevel,
            modifier = Modifier
                .widthIn(max = 286.dp)
                .padding(vertical = 2.dp)
        )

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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onToggleGps,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp),
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (gps.state == GpsState.LOCKED || gps.state == GpsState.SEARCHING) "GPS Durdur" else "Canlı GPS",
                    fontSize = 12.5.sp,
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = onOpenCalibration,
                shape = CircleShape,
                border = BorderStroke(1.dp, extras.border),
                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
            ) {
                Text("Kalibrasyon", fontSize = 12.5.sp, maxLines = 1)
            }
        }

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
    var showSmartAlertPicker by remember { mutableStateOf(false) }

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
                // Dil / Language Seçici (Türkçe / English)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Dil / Language",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = cs.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            AppLanguage.entries.forEach { optionLang ->
                                val selected = prefs.appLanguage == optionLang
                                Surface(
                                    onClick = { onUpdate(prefs.copy(appLanguage = optionLang)) },
                                    shape = CircleShape,
                                    color = if (selected) cs.primary else cs.surface,
                                    border = BorderStroke(1.dp, if (selected) cs.primary else extras.border),
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                                        Text(
                                            text = if (optionLang == AppLanguage.TR) "🇹🇷 Türkçe" else "🇬🇧 English",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) Color.White else cs.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = cs.primary.copy(alpha = 0.18f), modifier = Modifier.padding(top = 4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = IkraI18n.pick(lang, "Üst Çubukta Canlı Geri Sayım", "Status Bar Live Countdown"),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = IkraI18n.pick(lang, "Kilit ekranı ve bildirim çubuğunda kalan süreyi gösterir", "Shows remaining time on lock screen & status bar"),
                                    fontSize = 10.5.sp,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.ongoingCountdownNotification,
                                onCheckedChange = { onUpdate(prefs.copy(ongoingCountdownNotification = it)) }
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
                                    soundOption = prefs.smartAlertSound,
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

                // Hızlı Kısa / 5 Vakit İstanbul Uzun Ezan geçiş çipleri
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = {
                            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                            playingTag = null
                            val nextMap = prefs.prayerSounds.mapValues { (k, v) ->
                                if (k == PrayerKey.GUNES) v else SoundOption.EZAN_KISA_SEGAH
                            }
                            onUpdate(prefs.copy(prayerSounds = nextMap))
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                    ) {
                        Text("Tümü Kısa Ezan", fontSize = 11.sp)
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
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                    ) {
                        Text("5 Vakit İstanbul (Uzun)", fontSize = 11.sp)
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

                // Akıllı bildirimler için bağımsız bildirim sesi seçici
                SoundSettingRow(
                    label = "Akıllı Bildirim Sesi",
                    subtitlePrefix = "Ön uyarı • Vakit çıkış • Cuma: ",
                    selectedOption = prefs.smartAlertSound,
                    isPlaying = playingTag == "smart_alert",
                    onTogglePlay = {
                        if (playingTag == "smart_alert") {
                            com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                            playingTag = null
                        } else {
                            playingTag = if (prefs.smartAlertSound.usesMediaFile) "smart_alert" else null
                            com.acavdar.mikat.notifications.EzanPlayerService.playPreview(
                                context,
                                prefs.smartAlertSound
                            ) { playingTag = null }
                        }
                    },
                    onOpenPicker = {
                        com.acavdar.mikat.notifications.EzanPlayerService.stopPreview()
                        playingTag = null
                        showSmartAlertPicker = true
                    }
                )

                Text("Vakit Öncesi Ön Uyarı", fontWeight = FontWeight.Medium, fontSize = 12.sp, color = cs.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    for ((lbl, min) in listOf("Kapalı" to 0, "10 dk" to 10, "15 dk" to 15, "30 dk" to 30)) {
                        val active = prefs.preAlertMinutes == min
                        Surface(
                            onClick = { onUpdate(prefs.copy(preAlertMinutes = min)) },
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

                SettingSwitchRow(
                    title = "Vakit Çıkış (Kerahat) Uyarısı",
                    subtitle = "Vaktin çıkmasına 20 dakika kala hatırlatır",
                    checked = prefs.kerahatExitAlertEnabled
                ) { onUpdate(prefs.copy(kerahatExitAlertEnabled = it)) }

                SettingSwitchRow(
                    title = "Cuma Namazı Hatırlatıcısı",
                    subtitle = "Cuma günleri Öğleden 45 dk önce hatırlatır",
                    checked = prefs.fridayReminderEnabled
                ) { onUpdate(prefs.copy(fridayReminderEnabled = it)) }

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
                Text("Hesaplama Yöntemi", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                for (method in CalculationMethod.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdate(prefs.copy(method = method)) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = prefs.method == method,
                            onClick = { onUpdate(prefs.copy(method = method)) }
                        )
                        Text(method.displayName, fontSize = 12.5.sp)
                    }
                }

                HorizontalDivider()
                Text("İkindi Mezhep Hesabı", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                for (asr in AsrSchool.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdate(prefs.copy(asrSchool = asr)) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = prefs.asrSchool == asr,
                            onClick = { onUpdate(prefs.copy(asrSchool = asr)) }
                        )
                        Text(asr.displayName, fontSize = 12.5.sp)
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

    // Akıllı bildirimler (ön uyarı, vakit çıkış, Cuma hatırlatıcısı) ses seçici
    if (showSmartAlertPicker) {
        SoundPickerDialog(
            title = "Akıllı Bildirim Sesi",
            options = SoundOption.smartAlertChoices,
            selected = prefs.smartAlertSound,
            onSelect = { chosen ->
                onUpdate(prefs.copy(smartAlertSound = chosen))
                showSmartAlertPicker = false
            },
            onDismiss = { showSmartAlertPicker = false }
        )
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
        title = { Text("Pusula Kalibrasyon Rehberi", fontFamily = FontFamily.Serif) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. Telefonu yere paralel tutun ve kadranın ortasındaki su terazisini merkeze getirin.", fontSize = 13.sp)
                Text("2. Bileğinizle havada 2-3 kez geniş bir 8 (∞) çizerek manyetometreyi kalibre edin.", fontSize = 13.sp)
                Text("3. Mıknatıslı telefon kılıfları, hoparlörler ve metal masalardan uzaklaşın.", fontSize = 13.sp)
                Text("4. Emin olmak için Kıble sekmesindeki 'Harita & Cami' görünümünden evinizin duvarlarını altın Kıble hattıyla karşılaştırabilirsiniz.", fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Anladım") }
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
