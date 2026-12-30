package com.acavdar.mikat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acavdar.mikat.core.*
import com.acavdar.mikat.notifications.PrayerAlarmReceiver
import com.acavdar.mikat.sensors.CompassTelemetry
import com.acavdar.mikat.sensors.GpsState
import com.acavdar.mikat.sensors.GpsTelemetry
import com.acavdar.mikat.ui.components.HorologicalCompass
import com.acavdar.mikat.ui.components.QiblaMapSection
import com.acavdar.mikat.ui.components.SolarArcCanvas
import com.acavdar.mikat.ui.theme.LocalMikatColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MainTab(val label: String) {
    VAKITLER("Vakitler"),
    KIBLE("Kıble"),
    ZIKIR_KAZA("Zikir & Kaza"),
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
    var showLocationDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(2300L)
        showSplash = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = cs.background,
            topBar = {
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
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(cs.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Explore,
                                    contentDescription = null,
                                    tint = cs.onPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "İkra",
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    lineHeight = 19.sp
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
            },
            bottomBar = {
                NavigationBar(
                    containerColor = cs.surface,
                    tonalElevation = 2.dp
                ) {
                    NavigationBarItem(
                        selected = currentTab == MainTab.VAKITLER,
                        onClick = { currentTab = MainTab.VAKITLER },
                        icon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                        label = { Text(MainTab.VAKITLER.label, fontSize = 11.sp, maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = currentTab == MainTab.KIBLE,
                        onClick = { currentTab = MainTab.KIBLE },
                        icon = { Icon(Icons.Rounded.Explore, contentDescription = null) },
                        label = { Text(MainTab.KIBLE.label, fontSize = 11.sp, maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = currentTab == MainTab.ZIKIR_KAZA,
                        onClick = { currentTab = MainTab.ZIKIR_KAZA },
                        icon = { Icon(Icons.Rounded.TouchApp, contentDescription = null) },
                        label = { Text(MainTab.ZIKIR_KAZA.label, fontSize = 11.sp, maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = currentTab == MainTab.TAKVIM,
                        onClick = { currentTab = MainTab.TAKVIM },
                        icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
                        label = { Text(MainTab.TAKVIM.label, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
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
                        onToggleAlarm = onToggleAlarm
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
                    MainTab.ZIKIR_KAZA -> ZikirKazaTab(
                        prefs = prefs,
                        onUpdatePrefs = onUpdatePrefs,
                        onHapticTick = onHapticTick
                    )
                    MainTab.TAKVIM -> TakvimTab(prefs = prefs)
                }
            }
        }

        // İlk Açılış Karşılama Ekranı ("Yaratan Rabbinin adıyla...")
        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = 600))
        ) {
            IkraSplashOverlay(onDismiss = { showSplash = false })
        }
    }

    if (showLocationDialog) {
        LocationPickerDialog(
            current = prefs.location,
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
    onToggleAlarm: (PrayerKey) -> Unit
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val isToday = selectedDate == LocalDate.now(
        runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
    )
    var verseOffset by remember { mutableIntStateOf(0) }
    var hadithOffset by remember { mutableIntStateOf(0) }
    val dailyVerse = remember(selectedDate, verseOffset) {
        IslamicContent.verseForDate(selectedDate, verseOffset)
    }
    val dailyHadith = remember(selectedDate, hadithOffset) {
        IslamicContent.hadithForDate(selectedDate, hadithOffset)
    }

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

        // Kompakt Sıradaki Vakit + Güneş Yayı Hero Kartı
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(extras.heroStart, extras.heroEnd)))
                .padding(horizontal = 16.dp, vertical = 13.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = "SIRADAKİ VAKİT",
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = "${liveStatus.next.key.titleTr} (${liveStatus.next.formatted})",
                            fontFamily = FontFamily.Serif,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = PrayerCalculator.formatCountdown(liveStatus.remainingSeconds),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = extras.heroAccent
                        )
                        Text(
                            text = "${prefs.location.name} $localClockStr",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }

                SolarArcCanvas(
                    progress = liveStatus.progress,
                    accentColor = extras.heroAccent,
                    modifier = Modifier.height(40.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Şu an: ${liveStatus.current.key.titleTr} (${liveStatus.current.formatted})",
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (schedule.isOnlineSynced) "${schedule.methodName} API" else "${schedule.methodName} (Çevrimdışı)",
                            fontSize = 10.5.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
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

        // TÜM 6 VAKİT 3x2 KOMPAKT IZGARADA BİR ARADA (TEK EKRANA SIĞAR!)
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
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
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
                                        fontSize = 12.5.sp,
                                        color = when {
                                            isCurrent -> cs.primary
                                            isNext -> extras.brass
                                            else -> cs.onSurfaceVariant
                                        },
                                        maxLines = 1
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
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface
                                )

                                Box(
                                    modifier = Modifier.height(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        isCurrent -> BadgePill("ŞU AN", cs.primary, cs.onPrimary)
                                        isNext -> BadgePill("SIRADAKİ", extras.brass, Color.White)
                                        else -> {
                                            val snd = prefs.prayerSounds[key] ?: SoundOption.defaultFor(key)
                                            Text(
                                                text = snd.shortLabel,
                                                fontSize = 9.5.sp,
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

        // Günün Ayeti (Diyanet Meali) & Günün Hadisi (Kütüb-i Sitte) — İkisi Birlikte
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "GÜNÜN AYETİ",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = extras.brass
                        )
                        Text(
                            text = "“${dailyVerse.text}”",
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = cs.onSurface
                        )
                        Text(
                            text = "— ${dailyVerse.source}",
                            fontSize = 10.5.sp,
                            color = cs.onSurfaceVariant
                        )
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "GÜNÜN HADİS-İ ŞERİFİ",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = cs.primary
                        )
                        Text(
                            text = "“${dailyHadith.text}”",
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = cs.onSurface
                        )
                        Text(
                            text = "— ${dailyHadith.source}",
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
    var viewMode by remember { mutableIntStateOf(0) } // 0 = Kıble Pusulası, 1 = Harita & Camiler, 2 = Klasik Pusula

    val heading = compass.trueHeading
    val dir = QiblaMath.getCardinalDirection(heading)
    val qDir = QiblaMath.getCardinalDirection(qiblaBearing)
    val guidance = QiblaMath.getQiblaGuidance(heading, qiblaBearing, tolerance = 4.0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 3'lü Mod Seçici: Kıble | Harita | Klasik
        Surface(
            shape = CircleShape,
            color = extras.subtleSurface,
            border = BorderStroke(1.dp, extras.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(3.dp)) {
                ModeChip("Kıble Pusulası", selected = viewMode == 0, modifier = Modifier.weight(1f)) { viewMode = 0 }
                ModeChip("Harita & Cami", selected = viewMode == 1, modifier = Modifier.weight(1f)) { viewMode = 1 }
                ModeChip("Klasik", selected = viewMode == 2, modifier = Modifier.weight(0.75f)) { viewMode = 2 }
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

        val isQiblaMode = viewMode == 0

        // Canlı Yönlendirme Kartı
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
                        else "Gerçek Kuzeye sapma: ${abs(QiblaMath.signedAngleDiff(0.0, heading)).roundToInt()}°",
                        fontSize = 11.5.sp,
                        color = cs.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${heading.roundToInt()}°",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = dir.name, fontSize = 11.5.sp, color = cs.onSurfaceVariant)
                }
            }
        }

        if (compass.needsCalibration || !compass.sensorAvailable) {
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
                        text = if (!compass.sensorAvailable)
                            "Manyetometre sensörü yok — Harita & Cami sekmesinden Kıble hattını görebilirsiniz."
                        else
                            "Manyetik parazit algılandı — telefonu havada 8 çizerek kalibre edin.",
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
            MetricTile("KIBLE AÇISI", "%.1f° %s".format(qiblaBearing, qDir.abbr), Modifier.weight(1f))
            MetricTile("KÂBE MESAFE", "${"%,d".format(Locale("tr", "TR"), kaabaDistanceKm.roundToInt())} km", Modifier.weight(1f))
            val dSign = if (compass.declination >= 0) "+" else ""
            val dSide = if (compass.declination >= 0) "D" else "B"
            MetricTile("MANYETİK SAPMA", "$dSign%.1f° $dSide".format(compass.declination), Modifier.weight(1f))
        }

        val levelTxt = if (compass.isLevel) "Yatay ✓" else "${compass.tiltDeg.roundToInt()}° (Yatay tutun)"
        val altTxt = gps.altitudeMeters?.let { " • ${it}m" } ?: ""
        Text(
            text = "${gps.statusText}$altTxt • ${compass.sourceLabel} • Eğim: $levelTxt",
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = onToggleGps, modifier = Modifier.weight(1f), shape = CircleShape) {
                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (gps.state == GpsState.LOCKED || gps.state == GpsState.SEARCHING) "GPS Durdur" else "Canlı GPS",
                    fontSize = 12.5.sp
                )
            }
            OutlinedButton(
                onClick = onOpenCalibration,
                shape = CircleShape,
                border = BorderStroke(1.dp, extras.border)
            ) {
                Text("Kalibrasyon", fontSize = 12.5.sp)
            }
        }

        Surface(shape = RoundedCornerShape(12.dp), color = extras.brassSoft) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(11.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = extras.brass, modifier = Modifier.size(18.dp))
                Text(text = "Güneş ile Doğrulama: ${solarHint.text}", fontSize = 11.5.sp, color = cs.onSurface)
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
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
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
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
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
    onDismiss: () -> Unit,
    onUseGps: () -> Unit,
    onSelectCity: (CityLocation) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val results = remember(query) { CitiesRepository.search(query, limit = 30) }
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Konum Seç", fontFamily = FontFamily.Serif) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onUseGps,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Gerçek GPS ile Otomatik Bul")
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("İl, ilçe veya şehir ara...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(results) { city ->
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
                                Column {
                                    Text(city.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(city.country, fontSize = 11.5.sp, color = cs.onSurfaceVariant)
                                }
                                Text(
                                    text = "%.2f°, %.2f°".format(city.lat, city.lng),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant
                                )
                            }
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
private fun SettingsDialog(
    prefs: AppPreferences,
    onDismiss: () -> Unit,
    onUpdate: (AppPreferences) -> Unit,
    onManualCheckUpdate: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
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
        title = { Text("Ayarlar ve Ezan Sesleri", fontFamily = FontFamily.Serif) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                                    modifier = Modifier.height(26.dp)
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
                                    modifier = Modifier.height(26.dp)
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
                                    modifier = Modifier.height(26.dp)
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
                            modifier = Modifier.fillMaxWidth().height(34.dp)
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
                        modifier = Modifier.weight(1f).height(32.dp)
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
                        modifier = Modifier.weight(1f).height(32.dp)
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
                modifier = Modifier.height(32.dp)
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
private fun IkraSplashOverlay(onDismiss: () -> Unit) {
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
                shape = RoundedCornerShape(22.dp),
                color = gold.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, gold.copy(alpha = 0.38f)),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Explore,
                        contentDescription = null,
                        tint = gold,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "İkra",
                fontFamily = FontFamily.Serif,
                fontSize = 40.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = gold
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
                text = "Yaratan Rabbinin adıyla...",
                fontFamily = FontFamily.Serif,
                fontSize = 23.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFFAF6EC),
                textAlign = TextAlign.Center,
                lineHeight = 32.sp
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = "ALAK SURESİ, 1",
                fontSize = 11.5.sp,
                letterSpacing = 1.6.sp,
                color = Color(0xFFFAF6EC).copy(alpha = 0.62f)
            )
        }
    }
}
