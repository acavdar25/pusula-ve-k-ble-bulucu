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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acavdar.mikat.core.*
import com.acavdar.mikat.sensors.CompassTelemetry
import com.acavdar.mikat.sensors.GpsState
import com.acavdar.mikat.sensors.GpsTelemetry
import com.acavdar.mikat.ui.components.HorologicalCompass
import com.acavdar.mikat.ui.components.SolarArcCanvas
import com.acavdar.mikat.ui.theme.LocalMikatColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MainTab(val label: String) {
    VAKITLER("Vakitler"),
    PUSULA("Kıble & Pusula"),
    IMSAKIYE("İmsakiye")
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
    onUpdatePrefs: (AppPreferences) -> Unit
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cs.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Explore,
                                    contentDescription = null,
                                    tint = cs.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "İkra",
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 19.sp,
                                    lineHeight = 20.sp
                                )
                            Text(
                                text = prefs.location.name,
                                fontSize = 12.sp,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { showLocationDialog = true }
                            )
                        }
                    }
                },
                actions = {
                    // Canlı GPS Pil Düğmesi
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                                fontSize = 12.sp,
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
                    label = { Text(MainTab.VAKITLER.label, fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.PUSULA,
                    onClick = { currentTab = MainTab.PUSULA },
                    icon = { Icon(Icons.Rounded.Explore, contentDescription = null) },
                    label = { Text(MainTab.PUSULA.label, fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.IMSAKIYE,
                    onClick = { currentTab = MainTab.IMSAKIYE },
                    icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
                    label = { Text(MainTab.IMSAKIYE.label, fontSize = 12.sp) }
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
                MainTab.PUSULA -> CompassTab(
                    prefs = prefs,
                    compass = compass,
                    gps = gps,
                    qiblaBearing = qiblaBearing,
                    kaabaDistanceKm = kaabaDistanceKm,
                    solarHint = solarHint,
                    onToggleGps = onToggleGps,
                    onOpenCalibration = { showCalibrationDialog = true }
                )
                MainTab.IMSAKIYE -> ImsakiyeTab(prefs = prefs)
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
            onUpdate = onUpdatePrefs
        )
    }

    if (showCalibrationDialog) {
        CalibrationDialog(onDismiss = { showCalibrationDialog = false })
    }
}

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Tarih Seçici Şeridi
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPrevDay) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Önceki gün")
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(enabled = !isToday) { onToday() }
                ) {
                    Text(
                        text = PrayerCalculator.formatGregorianTr(selectedDate),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = PrayerCalculator.formatHijriTr(selectedDate),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = extras.brass
                    )
                }
                IconButton(onClick = onNextDay) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Sonraki gün")
                }
            }
        }

        // Sıradaki Vakit + Güneş Yayı Hero Kartı
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(extras.heroStart, extras.heroEnd)))
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = "SIRADAKİ VAKİT",
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = "${liveStatus.next.key.titleTr} (${liveStatus.next.formatted})",
                            fontFamily = FontFamily.Serif,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = PrayerCalculator.formatCountdown(liveStatus.remainingSeconds),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = extras.heroAccent
                        )
                        Text(
                            text = "${prefs.location.name} $localClockStr",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }

                SolarArcCanvas(progress = liveStatus.progress, accentColor = extras.heroAccent)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mevcut vakit: ${liveStatus.current.key.titleTr} (${liveStatus.current.formatted})",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (schedule.isOnlineSynced) "${schedule.methodName} API" else "${schedule.methodName} (Çevrimdışı)",
                            fontSize = 11.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // Kerahat Uyarısı
        liveStatus.kerahatWarning?.let { warning ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extras.warnSoft,
                border = BorderStroke(1.dp, extras.warn.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = extras.warn, modifier = Modifier.size(18.dp))
                    Text(text = warning, fontSize = 12.sp, color = extras.warn, fontWeight = FontWeight.Medium)
                }
            }
        }

        // 6 Namaz Vakti Satırları
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            for (key in PrayerKey.entries) {
                val entry = schedule.times[key] ?: continue
                val isCurrent = isToday && liveStatus.current.key == key
                val isNext = isToday && liveStatus.next.key == key
                val alarmOn = key in prefs.enabledAlarms

                val bg = when {
                    isCurrent -> cs.primary.copy(alpha = 0.10f)
                    isNext -> extras.brassSoft
                    else -> cs.surface
                }
                val borderCol = when {
                    isCurrent -> cs.primary.copy(alpha = 0.45f)
                    isNext -> extras.brass.copy(alpha = 0.45f)
                    else -> extras.border
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bg,
                    border = BorderStroke(1.dp, borderCol)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    text = key.titleTr,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                if (isCurrent) {
                                    BadgePill("ŞU AN", cs.primary, cs.onPrimary)
                                } else if (isNext) {
                                    BadgePill("SIRADAKİ", extras.brass, Color.White)
                                }
                            }
                            Text(
                                text = key.subtitleTr,
                                fontSize = 12.sp,
                                color = cs.onSurfaceVariant
                            )
                        }

                        Text(
                            text = entry.formatted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        IconButton(
                            onClick = { onToggleAlarm(key) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (alarmOn) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                contentDescription = "${key.titleTr} hatırlatıcı",
                                tint = if (alarmOn) extras.brass else cs.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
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
    var isQiblaMode by remember { mutableStateOf(true) }

    val heading = compass.trueHeading
    val dir = QiblaMath.getCardinalDirection(heading)
    val qDir = QiblaMath.getCardinalDirection(qiblaBearing)
    val guidance = QiblaMath.getQiblaGuidance(heading, qiblaBearing, tolerance = 4.0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Kıble / Klasik Pusula Mod Seçici + Koordinat
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (isQiblaMode) "Kıble Bulucu" else "Klasik Pusula",
                    fontFamily = FontFamily.Serif,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
                val latH = if (prefs.location.lat >= 0) "K" else "G"
                val lngH = if (prefs.location.lng >= 0) "D" else "B"
                Text(
                    text = "%.4f°%s, %.4f°%s".format(abs(prefs.location.lat), latH, abs(prefs.location.lng), lngH),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant
                )
            }

            Surface(
                shape = CircleShape,
                color = extras.subtleSurface,
                border = BorderStroke(1.dp, extras.border)
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    ModeChip("Kıble", selected = isQiblaMode) { isQiblaMode = true }
                    ModeChip("Pusula", selected = !isQiblaMode) { isQiblaMode = false }
                }
            }
        }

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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isQiblaMode) guidance.label else "Yön: ${dir.name} (${dir.abbr})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = if (isQiblaMode && guidance.aligned) extras.aligned else cs.onSurface
                    )
                    Text(
                        text = if (isQiblaMode) guidance.sublabel
                        else "Gerçek Kuzeye sapma: ${abs(QiblaMath.signedAngleDiff(0.0, heading)).roundToInt()}°",
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${heading.roundToInt()}°",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = dir.name,
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        // Kalibrasyon Uyarısı (Manyetik parazit algılanırsa)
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
                        .padding(11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = extras.warn, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (!compass.sensorAvailable)
                            "Bu cihazda manyetometre sensörü bulunamadı. Güneş doğrulamasını kullanabilirsiniz."
                        else
                            "Manyetik parazit algılandı — telefonu havada 8 çizerek kalibre edin.",
                        fontSize = 12.sp,
                        color = extras.warn,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Özel Canvas Horolojik Pusula + Merkez Su Terazisi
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
                .widthIn(max = 310.dp)
                .padding(vertical = 4.dp)
        )

        // 3 İstatistik Kutusu
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricTile(
                label = "KIBLE AÇISI",
                value = "%.1f° %s".format(qiblaBearing, qDir.abbr),
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "KÂBE MESAFE",
                value = "${"%,d".format(Locale("tr", "TR"), kaabaDistanceKm.roundToInt())} km",
                modifier = Modifier.weight(1f)
            )
            val dSign = if (compass.declination >= 0) "+" else ""
            val dSide = if (compass.declination >= 0) "D" else "B"
            MetricTile(
                label = "MANYETİK SAPMA",
                value = "$dSign%.1f° $dSide".format(compass.declination),
                modifier = Modifier.weight(1f)
            )
        }

        // Canlı Donanım Telemetri Şeridi
        val levelTxt = if (compass.isLevel) "Yatay ✓" else "${compass.tiltDeg.roundToInt()}° (Yatay tutun)"
        val altTxt = gps.altitudeMeters?.let { " • ${it}m rakım" } ?: ""
        Text(
            text = "${gps.statusText}$altTxt • ${compass.sourceLabel} • Eğim: $levelTxt",
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        // GPS Yenile & Kalibrasyon Düğmeleri
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onToggleGps,
                modifier = Modifier.weight(1f),
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (gps.state == GpsState.LOCKED || gps.state == GpsState.SEARCHING) "GPS Durdur" else "Canlı GPS Başlat",
                    fontSize = 13.sp
                )
            }
            OutlinedButton(
                onClick = onOpenCalibration,
                shape = CircleShape,
                border = BorderStroke(1.dp, extras.border)
            ) {
                Text("Kalibrasyon", fontSize = 13.sp)
            }
        }

        // Güneş ile Kıble Doğrulama Kartı
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = extras.brassSoft
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(13.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = extras.brass, modifier = Modifier.size(20.dp))
                Text(
                    text = "Güneş ile Doğrulama: ${solarHint.text}",
                    fontSize = 12.sp,
                    color = cs.onSurface
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ImsakiyeTab(prefs: AppPreferences) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val zoneId = remember(prefs.location.timeZoneId) {
        runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
    }
    val today = remember { LocalDate.now(zoneId) }
    val fmt = remember { DateTimeFormatter.ofPattern("dd MMM EEE", Locale("tr", "TR")) }

    val days = remember(prefs.location, prefs.method, prefs.asrSchool) {
        (0L until 30L).map { offset ->
            val d = today.plusDays(offset)
            d to PrayerCalculator.calculateOffline(
                date = d,
                lat = prefs.location.lat,
                lng = prefs.location.lng,
                zoneId = zoneId,
                method = prefs.method,
                asrSchool = prefs.asrSchool
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = "30 Günlük İmsakiye",
            fontFamily = FontFamily.Serif,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "${prefs.location.name} • ${prefs.method.displayName}",
            fontSize = 12.sp,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 10.dp)
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extras.border),
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(extras.subtleSurface)
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        TableCell("Tarih", weight = 1.45f, bold = true, align = TextAlign.Start)
                        TableCell("İms", weight = 1f, bold = true)
                        TableCell("Gün", weight = 1f, bold = true)
                        TableCell("Öğl", weight = 1f, bold = true)
                        TableCell("İkn", weight = 1f, bold = true)
                        TableCell("Akş", weight = 1f, bold = true)
                        TableCell("Yat", weight = 1f, bold = true)
                    }
                }
                items(days) { (date, sched) ->
                    val isTodayRow = date == today
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isTodayRow) cs.primary.copy(alpha = 0.11f) else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        TableCell(date.format(fmt), weight = 1.45f, bold = isTodayRow, align = TextAlign.Start, mono = false)
                        TableCell(sched.times[PrayerKey.IMSAK]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                        TableCell(sched.times[PrayerKey.GUNES]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                        TableCell(sched.times[PrayerKey.OGLE]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                        TableCell(sched.times[PrayerKey.IKINDI]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                        TableCell(sched.times[PrayerKey.AKSAM]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                        TableCell(sched.times[PrayerKey.YATSI]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                    }
                    HorizontalDivider(color = extras.border.copy(alpha = 0.5f), thickness = 0.6.dp)
                }
            }
        }
    }
}

@Composable
private fun RowScope.TableCell(
    text: String,
    weight: Float,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Center,
    mono: Boolean = true
) {
    Text(
        text = text,
        modifier = Modifier.weight(weight),
        textAlign = align,
        fontSize = 11.5.sp,
        fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1
    )
}

@Composable
private fun BadgePill(text: String, bg: Color, fg: Color) {
    Surface(shape = CircleShape, color = bg) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ModeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) cs.primary else Color.Transparent
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, fontSize = 10.sp, color = cs.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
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
                    modifier = Modifier.heightIn(max = 280.dp),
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
    onUpdate: (AppPreferences) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ayarlar", fontFamily = FontFamily.Serif) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Hesaplama Yöntemi", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                for (method in CalculationMethod.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdate(prefs.copy(method = method)) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = prefs.method == method,
                            onClick = { onUpdate(prefs.copy(method = method)) }
                        )
                        Text(method.displayName, fontSize = 13.sp)
                    }
                }

                HorizontalDivider()
                Text("İkindi Mezhep Hesabı", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                for (asr in AsrSchool.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdate(prefs.copy(asrSchool = asr)) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = prefs.asrSchool == asr,
                            onClick = { onUpdate(prefs.copy(asrSchool = asr)) }
                        )
                        Text(asr.displayName, fontSize = 13.sp)
                    }
                }

                HorizontalDivider()
                SettingSwitchRow(
                    title = "Gerçek Kuzey (Manyetik Sapma)",
                    subtitle = "Android GeomagneticField ile otomatik düzeltme",
                    checked = prefs.trueNorthCorrection
                ) { onUpdate(prefs.copy(trueNorthCorrection = it)) }

                SettingSwitchRow(
                    title = "Çevrimiçi Diyanet API Eşitleme",
                    subtitle = "İnternet varsa güncel takvimi eşitle",
                    checked = prefs.useOnlineApi
                ) { onUpdate(prefs.copy(useOnlineApi = it)) }

                SettingSwitchRow(
                    title = "Kıble Hizalama Titreşimi",
                    subtitle = "Kıbleye hizalandığında hafif titreşim ver",
                    checked = prefs.hapticFeedback
                ) { onUpdate(prefs.copy(hapticFeedback = it)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tamam") }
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
            Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                Text("4. Gündüz saatlerinde sarı Güneş noktasını gökyüzündeki Güneş ile eşleştirerek Kıble yönünü %100 teyit edebilirsiniz.", fontSize = 13.sp)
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
