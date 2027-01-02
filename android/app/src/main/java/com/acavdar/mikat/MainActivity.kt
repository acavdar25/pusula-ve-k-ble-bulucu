package com.acavdar.mikat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.acavdar.mikat.core.*
import com.acavdar.mikat.notifications.PrayerAlarmScheduler
import com.acavdar.mikat.sensors.GpsState
import com.acavdar.mikat.sensors.NativeCompassManager
import com.acavdar.mikat.sensors.NativeLocationManager
import com.acavdar.mikat.ui.MikatAppRoot
import com.acavdar.mikat.ui.theme.MikatTheme
import com.acavdar.mikat.widget.IkraPrayerWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.hypot

class MainActivity : ComponentActivity() {

    private lateinit var prefsStore: PreferencesStore
    private lateinit var compassManager: NativeCompassManager
    private lateinit var locationManager: NativeLocationManager

    private val prefsFlow = MutableStateFlow(AppPreferences())
    private var lastSyncedCoord: Pair<Double, Double>? = null
    private var wasAligned = false
    private var isOnQiblaTab = false
    private var askedQiblaPermissionOnce = false

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            locationManager.start()
        } else {
            locationManager.refreshState()
        }
        requestNotificationPermissionIfNeeded()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            PrayerAlarmScheduler.scheduleAlarms(this, prefsFlow.value)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefsStore = PreferencesStore(this)
        val initialPrefs = prefsStore.load()
        prefsFlow.value = initialPrefs

        compassManager = NativeCompassManager(this).apply {
            updateLocation(initialPrefs.location.lat, initialPrefs.location.lng)
            setTrueNorthCorrection(initialPrefs.trueNorthCorrection)
        }

        locationManager = NativeLocationManager(
            context = this,
            scope = lifecycleScope
        ) { resolvedCity, _, alt ->
            val current = prefsFlow.value
            val updated = current.copy(location = resolvedCity)
            prefsFlow.value = updated
            prefsStore.save(updated)
            compassManager.updateLocation(resolvedCity.lat, resolvedCity.lng, (alt ?: 0).toFloat())

            val movedEnough = lastSyncedCoord == null ||
                hypot(resolvedCity.lat - lastSyncedCoord!!.first, resolvedCity.lng - lastSyncedCoord!!.second) > 0.01
            if (movedEnough) {
                lastSyncedCoord = resolvedCity.lat to resolvedCity.lng
                PrayerAlarmScheduler.scheduleAlarms(this, updated)
                IkraPrayerWidgetProvider.updateAllWidgets(this)
            }
        }

        PrayerAlarmScheduler.scheduleAlarms(this, initialPrefs)
        IkraPrayerWidgetProvider.updateAllWidgets(this)
        requestNotificationPermissionIfNeeded()

        setContent {
            val prefs by prefsFlow.collectAsState()
            val compass by compassManager.telemetry.collectAsState()
            val gps by locationManager.telemetry.collectAsState()

            var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
            var updateDownloadProgress by remember { mutableStateOf<Float?>(null) }
            var updateErrorText by remember { mutableStateOf<String?>(null) }
            var cachedApkFile by remember { mutableStateOf<File?>(null) }
            var isCheckingUpdate by remember { mutableStateOf(false) }

            // Uygulama açılışında arka planda otomatik yeni sürüm kontrolü
            LaunchedEffect(Unit) {
                delay(1800L)
                val info = withContext(Dispatchers.IO) {
                    AppUpdateChecker.checkForUpdate(this@MainActivity)
                }
                if (info != null) {
                    availableUpdate = info
                }
            }

            val zoneId = remember(prefs.location.timeZoneId) {
                runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
            }

            var selectedDate by remember { mutableStateOf(LocalDate.now(zoneId)) }
            var nowEpoch by remember { mutableLongStateOf(System.currentTimeMillis()) }

            LaunchedEffect(Unit) {
                while (true) {
                    nowEpoch = System.currentTimeMillis()
                    delay(1000L)
                }
            }

            var schedule by remember(selectedDate, prefs.location.lat, prefs.location.lng, prefs.method, prefs.asrSchool) {
                mutableStateOf(
                    PrayerCalculator.calculateOffline(
                        date = selectedDate,
                        lat = prefs.location.lat,
                        lng = prefs.location.lng,
                        zoneId = zoneId,
                        method = prefs.method,
                        asrSchool = prefs.asrSchool
                    )
                )
            }

            LaunchedEffect(selectedDate, prefs.location.lat, prefs.location.lng, prefs.method, prefs.asrSchool, prefs.useOnlineApi) {
                if (prefs.useOnlineApi) {
                    val synced = withContext(Dispatchers.IO) {
                        PrayerCalculator.fetchOnlineOrFallback(
                            date = selectedDate,
                            lat = prefs.location.lat,
                            lng = prefs.location.lng,
                            zoneId = zoneId,
                            method = prefs.method,
                            asrSchool = prefs.asrSchool
                        )
                    }
                    schedule = synced
                }
            }

            val todaySchedule = remember(prefs.location.lat, prefs.location.lng, prefs.method, prefs.asrSchool, schedule) {
                if (selectedDate == LocalDate.now(zoneId)) schedule
                else PrayerCalculator.calculateOffline(
                    date = LocalDate.now(zoneId),
                    lat = prefs.location.lat,
                    lng = prefs.location.lng,
                    zoneId = zoneId,
                    method = prefs.method,
                    asrSchool = prefs.asrSchool
                )
            }

            val nowLocalTime = remember(nowEpoch, zoneId) { LocalTime.now(zoneId) }
            val localClockStr = remember(nowLocalTime) {
                nowLocalTime.format(DateTimeFormatter.ofPattern("HH:mm"))
            }
            val liveStatus = remember(todaySchedule, nowLocalTime) {
                PrayerCalculator.evaluateLiveStatus(todaySchedule, nowLocalTime)
            }

            val qiblaBearing = remember(prefs.location.lat, prefs.location.lng) {
                QiblaMath.calculateQiblaBearing(prefs.location.lat, prefs.location.lng)
            }
            val kaabaDistanceKm = remember(prefs.location.lat, prefs.location.lng) {
                QiblaMath.calculateDistanceToKaabaKm(prefs.location.lat, prefs.location.lng)
            }
            val solarHint = remember(nowEpoch / 60000L, prefs.location.lat, prefs.location.lng, qiblaBearing) {
                QiblaMath.getSolarQiblaHint(nowEpoch, prefs.location.lat, prefs.location.lng, qiblaBearing)
            }

            LaunchedEffect(compass.trueHeading, qiblaBearing, prefs.hapticFeedback) {
                val guidance = QiblaMath.getQiblaGuidance(compass.trueHeading, qiblaBearing, 4.0)
                if (guidance.aligned && !wasAligned && compass.sensorActive) {
                    wasAligned = true
                    if (prefs.hapticFeedback) pulseHaptic(strong = true)
                } else if (!guidance.aligned && guidance.absDiff > 7.0) {
                    wasAligned = false
                }
            }

            MikatTheme(darkTheme = prefs.darkTheme) {
                MikatAppRoot(
                    prefs = prefs,
                    selectedDate = selectedDate,
                    schedule = schedule,
                    liveStatus = liveStatus,
                    localClockStr = localClockStr,
                    compass = compass,
                    gps = gps,
                    qiblaBearing = qiblaBearing,
                    kaabaDistanceKm = kaabaDistanceKm,
                    solarHint = solarHint,
                    onToggleGps = {
                        if (gps.state == GpsState.LOCKED || gps.state == GpsState.SEARCHING) {
                            locationManager.stop()
                        } else if (!locationManager.hasLocationPermission()) {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else if (!locationManager.isAnyProviderEnabled()) {
                            runCatching {
                                startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                            }
                            locationManager.refreshState()
                        } else {
                            locationManager.start()
                        }
                    },
                    onQiblaActiveChanged = { active ->
                        isOnQiblaTab = active
                        if (active) {
                            compassManager.recalibrate()
                            if (locationManager.hasLocationPermission()) {
                                locationManager.start()
                            } else {
                                locationManager.refreshState()
                                if (!askedQiblaPermissionOnce) {
                                    askedQiblaPermissionOnce = true
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            }
                        } else {
                            compassManager.setArVerticalMode(false)
                            locationManager.stop()
                        }
                    },
                    onRecalibrateCompass = {
                        compassManager.recalibrate()
                    },
                    onArVerticalModeChanged = { isAr ->
                        compassManager.setArVerticalMode(isAr)
                    },
                    onOpenLocationSettings = {
                        runCatching {
                            startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        }
                    },
                    onSelectCity = { city ->
                        locationManager.stop()
                        val updated = prefs.copy(location = city.copy(isGps = false))
                        prefsFlow.value = updated
                        prefsStore.save(updated)
                        compassManager.updateLocation(city.lat, city.lng)
                        PrayerAlarmScheduler.scheduleAlarms(this, updated)
                        IkraPrayerWidgetProvider.updateAllWidgets(this)
                    },
                    onPrevDay = { selectedDate = selectedDate.minusDays(1) },
                    onNextDay = { selectedDate = selectedDate.plusDays(1) },
                    onToday = { selectedDate = LocalDate.now(zoneId) },
                    onToggleAlarm = { key ->
                        val nextSet = if (key in prefs.enabledAlarms) {
                            prefs.enabledAlarms - key
                        } else {
                            requestNotificationPermissionIfNeeded()
                            prefs.enabledAlarms + key
                        }
                        val updated = prefs.copy(enabledAlarms = nextSet)
                        prefsFlow.value = updated
                        prefsStore.save(updated)
                        PrayerAlarmScheduler.scheduleAlarms(this, updated)
                    },
                    onUpdatePrefs = { updated ->
                        val alarmsChanged = updated.method != prefs.method ||
                            updated.asrSchool != prefs.asrSchool ||
                            updated.enabledAlarms != prefs.enabledAlarms ||
                            updated.preAlertMinutes != prefs.preAlertMinutes ||
                            updated.kerahatExitAlertEnabled != prefs.kerahatExitAlertEnabled ||
                            updated.fridayReminderEnabled != prefs.fridayReminderEnabled ||
                            updated.autoSilentFridayEnabled != prefs.autoSilentFridayEnabled ||
                            updated.autoSilentPrayerMinutes != prefs.autoSilentPrayerMinutes ||
                            updated.prayerSounds != prefs.prayerSounds ||
                            updated.smartAlertSound != prefs.smartAlertSound ||
                            updated.preAlertSound != prefs.preAlertSound ||
                            updated.kerahatExitSound != prefs.kerahatExitSound ||
                            updated.fridayReminderSound != prefs.fridayReminderSound ||
                            updated.ongoingCountdownNotification != prefs.ongoingCountdownNotification ||
                            updated.appLanguage != prefs.appLanguage

                        val languageChanged = updated.appLanguage != prefs.appLanguage
                        prefsFlow.value = updated
                        prefsStore.save(updated)
                        compassManager.setTrueNorthCorrection(updated.trueNorthCorrection)

                        if (languageChanged && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            runCatching {
                                val localeManager = getSystemService(android.app.LocaleManager::class.java)
                                val tag = if (updated.appLanguage == AppLanguage.EN) "en" else "tr"
                                localeManager?.applicationLocales = android.os.LocaleList.forLanguageTags(tag)
                            }
                        }

                        if (alarmsChanged) {
                            requestNotificationPermissionIfNeeded()
                            PrayerAlarmScheduler.scheduleAlarms(this, updated)
                            IkraPrayerWidgetProvider.updateAllWidgets(this)
                        }
                    },
                    onHapticTick = { strong ->
                        if (prefs.hapticFeedback) pulseHaptic(strong)
                    },
                    availableUpdate = availableUpdate,
                    updateDownloadProgress = updateDownloadProgress,
                    updateErrorText = updateErrorText,
                    onDismissUpdate = {
                        if (updateDownloadProgress == null) {
                            availableUpdate = null
                            updateErrorText = null
                        }
                    },
                    onStartUpdateDownload = { info ->
                        if (updateDownloadProgress != null) return@MikatAppRoot
                        updateErrorText = null
                        val existing = cachedApkFile
                        if (existing != null && existing.exists() && existing.length() > 100_000L) {
                            val launched = AppUpdateChecker.launchApkInstaller(this@MainActivity, existing)
                            if (!launched) {
                                updateErrorText = "Lütfen açılan ekrandan 'Bilinmeyen uygulamalara izin ver' seçeneğini aktif edip tekrar Güncelle'ye dokunun."
                            }
                            return@MikatAppRoot
                        }
                        lifecycleScope.launch {
                            updateDownloadProgress = 0.01f
                            val file = withContext(Dispatchers.IO) {
                                AppUpdateChecker.downloadApk(
                                    context = this@MainActivity,
                                    downloadUrl = info.apkDownloadUrl
                                ) { p ->
                                    runOnUiThread { updateDownloadProgress = p }
                                }
                            }
                            updateDownloadProgress = null
                            if (file == null) {
                                updateErrorText = "Güncelleme dosyası indirilemedi. İnternet bağlantınızı kontrol edip tekrar deneyin."
                            } else {
                                cachedApkFile = file
                                val launched = AppUpdateChecker.launchApkInstaller(this@MainActivity, file)
                                if (!launched) {
                                    updateErrorText = "Lütfen açılan ekrandan kurulum iznini verip geri dönün ve tekrar 'Şimdi Güncelle'ye dokunun."
                                }
                            }
                        }
                    },
                    onManualCheckUpdate = {
                        if (isCheckingUpdate) return@MikatAppRoot
                        isCheckingUpdate = true
                        Toast.makeText(this@MainActivity, "Güncellemeler denetleniyor…", Toast.LENGTH_SHORT).show()
                        lifecycleScope.launch {
                            val info = withContext(Dispatchers.IO) {
                                AppUpdateChecker.checkForUpdate(this@MainActivity)
                            }
                            isCheckingUpdate = false
                            if (info != null) {
                                updateErrorText = null
                                cachedApkFile = null
                                availableUpdate = info
                            } else {
                                val ver = AppUpdateChecker.getCurrentVersionName(this@MainActivity)
                                val appTitle = IkraI18n.appName(prefsFlow.value.appLanguage)
                                Toast.makeText(
                                    this@MainActivity,
                                    IkraI18n.pick(
                                        prefsFlow.value.appLanguage,
                                        "$appTitle zaten güncel (v$ver)",
                                        "$appTitle is up to date (v$ver)"
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (isOnQiblaTab) {
            compassManager.recalibrate()
            if (locationManager.hasLocationPermission()) {
                locationManager.start()
            } else {
                locationManager.refreshState()
            }
        } else {
            compassManager.start()
        }
        PrayerAlarmScheduler.scheduleAlarms(this, prefsFlow.value)
        IkraPrayerWidgetProvider.updateAllWidgets(this)
    }

    override fun onPause() {
        super.onPause()
        compassManager.stop()
        if (isOnQiblaTab) {
            locationManager.stop()
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN &&
            event.action == android.view.KeyEvent.ACTION_DOWN &&
            prefsFlow.value.volumeDownStopsEzan &&
            com.acavdar.mikat.notifications.EzanPlayerService.liveState.value.isPlaying
        ) {
            com.acavdar.mikat.notifications.EzanPlayerService.sendControlAction(
                this,
                com.acavdar.mikat.notifications.EzanPlayerService.ACTION_STOP
            )
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        super.onDestroy()
        compassManager.stop()
        locationManager.stop()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun pulseHaptic(strong: Boolean) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (strong) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 45, 70, 65), -1))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
