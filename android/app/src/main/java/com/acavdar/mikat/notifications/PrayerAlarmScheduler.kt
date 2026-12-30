package com.acavdar.mikat.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.acavdar.mikat.core.AppLanguage
import com.acavdar.mikat.core.AppPreferences
import com.acavdar.mikat.core.IkraI18n
import com.acavdar.mikat.core.PrayerCalculator
import com.acavdar.mikat.core.PrayerKey
import com.acavdar.mikat.core.PreferencesStore
import com.acavdar.mikat.core.SoundOption
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object PrayerAlarmScheduler {
    const val CHANNEL_DEFAULT = "ikra_prayer_default"
    const val CHANNEL_CHIME = "ikra_prayer_chime"
    const val CHANNEL_VIBRATE = "ikra_prayer_vibrate"

    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_SOUND_OPTION = "extra_sound_option"
    const val EXTRA_ACTION_TYPE = "extra_action_type"
    const val EXTRA_SILENT_HINT = "extra_silent_hint"

    const val ACTION_PRAYER_ALERT = "prayer_alert"
    const val ACTION_SILENT_START = "silent_start"
    const val ACTION_SILENT_RESTORE = "silent_restore"

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    fun channelFor(option: SoundOption): String = when (option) {
        SoundOption.SYSTEM_DEFAULT -> CHANNEL_DEFAULT
        SoundOption.VIBRATE_ONLY, SoundOption.SILENT -> CHANNEL_VIBRATE
        else -> CHANNEL_CHIME
    }

    fun ensureNotificationChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (nm.getNotificationChannel(CHANNEL_DEFAULT) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DEFAULT, "Namaz Vakitleri (Telefon Sesi)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Telefonun varsayılan bildirim sesiyle namaz vakti bildirimleri."
                    enableVibration(true)
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_CHIME) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_CHIME, "Namaz Vakitleri (Stüdyo Ezan & Ton)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Seçilen stüdyo ezanı, gerçek Türk Neyi, Kanun ve Huzur Kâsesi bildirimleri."
                    setSound(null, null)
                    enableVibration(true)
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_VIBRATE) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_VIBRATE, "Namaz Vakitleri (Sessiz / Titreşim)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Titreşimli vakit bildirimleri ve otomatik sessiz mod durumları."
                    setSound(null, null)
                    enableVibration(true)
                }
            )
        }
    }

    private fun richPrayerMessage(key: PrayerKey, city: String, timeStr: String): String = when (key) {
        PrayerKey.IMSAK -> "Hayye ale's-salâh! $city için Sabah (İmsak) vakti girdi ($timeStr). Güne bereketle başlayın."
        PrayerKey.GUNES -> "$city için Güneş doğdu ($timeStr). İşrak vaktine yaklaşık 45 dk var."
        PrayerKey.OGLE -> "$city için Öğle namazı vakti girdi ($timeStr). Gün ortasında huzurlu bir mola."
        PrayerKey.IKINDI -> "$city için İkindi (Orta Namaz) vakti girdi ($timeStr). Vakti geçirmeden eda edelim."
        PrayerKey.AKSAM -> "$city için Akşam vakti girdi ($timeStr). Güneş battı, hayırlı akşamlar."
        PrayerKey.YATSI -> "$city için Yatsı vakti girdi ($timeStr). Günü şükür ve huzurla tamamlayın."
    }

    fun scheduleAlarms(context: Context, prefs: AppPreferences) {
        ensureNotificationChannels(context)
        OngoingCountdownNotification.update(context, prefs)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val zoneId = runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
        val now = ZonedDateTime.now(zoneId)
        val today = now.toLocalDate()

        val todaySchedule = PrayerCalculator.calculateOffline(
            date = today, lat = prefs.location.lat, lng = prefs.location.lng,
            zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
        )
        val tomorrowSchedule = PrayerCalculator.calculateOffline(
            date = today.plusDays(1), lat = prefs.location.lat, lng = prefs.location.lng,
            zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
        )

        // 1) Ana vakit alarmları (her vakit kendi seçili sesiyle) + Ön uyarı + Namaz sessiz modu
        for (key in PrayerKey.entries) {
            val mainCode = 1000 + key.ordinal
            val preCode = 2000 + key.ordinal
            val silentStartCode = 4000 + key.ordinal
            val silentEndCode = 4100 + key.ordinal

            if (key !in prefs.enabledAlarms) {
                cancelAlarm(context, alarmManager, mainCode)
                cancelAlarm(context, alarmManager, preCode)
                cancelAlarm(context, alarmManager, silentStartCode)
                cancelAlarm(context, alarmManager, silentEndCode)
                continue
            }

            val todayEntry = todaySchedule.times[key] ?: continue
            var targetZdt = ZonedDateTime.of(today, LocalTime.of(todayEntry.hour, todayEntry.minute), zoneId)
            var displayTime = todayEntry.formatted

            if (!targetZdt.isAfter(now)) {
                val tomEntry = tomorrowSchedule.times[key] ?: continue
                targetZdt = ZonedDateTime.of(today.plusDays(1), LocalTime.of(tomEntry.hour, tomEntry.minute), zoneId)
                displayTime = tomEntry.formatted
            }

            val prayerSound = prefs.prayerSounds[key] ?: SoundOption.defaultFor(key)
            val lang = prefs.appLanguage
            val brand = IkraI18n.appName(lang)
            val prayerLabel = IkraI18n.prayerName(key, lang)

            scheduleSingle(
                context = context,
                alarmManager = alarmManager,
                reqCode = mainCode,
                triggerMillis = targetZdt.toInstant().toEpochMilli(),
                title = IkraI18n.pick(lang, "$brand — $prayerLabel Vakti Girdi", "$brand — $prayerLabel Time"),
                body = if (lang == AppLanguage.EN) {
                    "${prefs.location.name} • $prayerLabel ($displayTime)"
                } else {
                    richPrayerMessage(key, prefs.location.name, displayTime)
                },
                soundOption = prayerSound
            )

            // Vakit öncesi ön uyarı (10 / 15 / 30 dk kala) — kullanıcının seçtiği Akıllı Bildirim Sesi ile
            if (prefs.preAlertMinutes > 0) {
                var preZdt = targetZdt.minusMinutes(prefs.preAlertMinutes.toLong())
                if (!preZdt.isAfter(now)) {
                    val tomEntry = tomorrowSchedule.times[key]
                    if (tomEntry != null) {
                        preZdt = ZonedDateTime.of(today.plusDays(1), LocalTime.of(tomEntry.hour, tomEntry.minute), zoneId)
                            .minusMinutes(prefs.preAlertMinutes.toLong())
                    }
                }
                if (preZdt.isAfter(now)) {
                    scheduleSingle(
                        context = context,
                        alarmManager = alarmManager,
                        reqCode = preCode,
                        triggerMillis = preZdt.toInstant().toEpochMilli(),
                        title = IkraI18n.pick(
                            lang,
                            "$brand — $prayerLabel Vaktine ${prefs.preAlertMinutes} dk Kaldı",
                            "$brand — ${prefs.preAlertMinutes}m until $prayerLabel"
                        ),
                        body = IkraI18n.pick(
                            lang,
                            "${prefs.location.name} • Abdest ve hazırlık için hatırlatma ($prayerLabel: $displayTime).",
                            "${prefs.location.name} • Reminder to prepare for $prayerLabel ($displayTime)."
                        ),
                        soundOption = prefs.smartAlertSound
                    )
                }
            } else {
                cancelAlarm(context, alarmManager, preCode)
            }

            // Her vakitte namaz süresince otomatik sessize alma (Güneş hariç 5 vakitte)
            if (prefs.autoSilentPrayerMinutes > 0 && key != PrayerKey.GUNES) {
                val delayMin = if (prayerSound.isLongAdhan) 4L else 1L
                val silentStart = targetZdt.plusMinutes(delayMin)
                val silentEnd = silentStart.plusMinutes(prefs.autoSilentPrayerMinutes.toLong())
                val endStr = silentEnd.format(timeFmt)

                scheduleSilentAction(
                    context = context,
                    alarmManager = alarmManager,
                    reqCode = silentStartCode,
                    triggerMillis = silentStart.toInstant().toEpochMilli(),
                    actionType = ACTION_SILENT_START,
                    title = IkraI18n.pick(lang, "$brand — $prayerLabel Namazı Sessiz Modu", "$brand — $prayerLabel Silent Mode"),
                    hint = IkraI18n.pick(lang, "$endStr itibarıyla otomatik normale dönecek.", "Will automatically restore at $endStr.")
                )
                scheduleSilentAction(
                    context = context,
                    alarmManager = alarmManager,
                    reqCode = silentEndCode,
                    triggerMillis = silentEnd.toInstant().toEpochMilli(),
                    actionType = ACTION_SILENT_RESTORE,
                    title = IkraI18n.pick(lang, "$brand — Ses Modu Normale Döndü", "$brand — Sound Restored"),
                    hint = IkraI18n.pick(lang, "$prayerLabel namazı sessiz süresi tamamlandı", "$prayerLabel silent period ended")
                )
            } else {
                cancelAlarm(context, alarmManager, silentStartCode)
                cancelAlarm(context, alarmManager, silentEndCode)
            }
        }

        val langGlobal = prefs.appLanguage
        val brandGlobal = IkraI18n.appName(langGlobal)

        // 2) Vakit Çıkış / Kerahat Uyarısı (20 dk kala) — Akıllı Bildirim Sesi ile
        val exitTargets = listOf(
            PrayerKey.GUNES to IkraI18n.pick(langGlobal, "Sabah namazı vaktinin çıkmasına", "Fajr prayer time ends in"),
            PrayerKey.IKINDI to IkraI18n.pick(langGlobal, "Öğle namazı vaktinin çıkmasına", "Dhuhr prayer time ends in"),
            PrayerKey.AKSAM to IkraI18n.pick(langGlobal, "İkindi namazı vaktinin çıkmasına (Kerahat yaklaşıyor)", "Asr prayer time ends in"),
            PrayerKey.YATSI to IkraI18n.pick(langGlobal, "Akşam namazı vaktinin çıkmasına", "Maghrib prayer time ends in")
        )
        for ((nextKey, label) in exitTargets) {
            val exitCode = 2500 + nextKey.ordinal
            if (!prefs.kerahatExitAlertEnabled) {
                cancelAlarm(context, alarmManager, exitCode)
                continue
            }
            val todayEntry = todaySchedule.times[nextKey] ?: continue
            var exitZdt = ZonedDateTime.of(today, LocalTime.of(todayEntry.hour, todayEntry.minute), zoneId).minusMinutes(20)
            if (!exitZdt.isAfter(now)) {
                val tomEntry = tomorrowSchedule.times[nextKey] ?: continue
                exitZdt = ZonedDateTime.of(today.plusDays(1), LocalTime.of(tomEntry.hour, tomEntry.minute), zoneId).minusMinutes(20)
            }
            scheduleSingle(
                context = context,
                alarmManager = alarmManager,
                reqCode = exitCode,
                triggerMillis = exitZdt.toInstant().toEpochMilli(),
                title = IkraI18n.pick(langGlobal, "$brandGlobal — Vakit Çıkış Hatırlatıcısı", "$brandGlobal — Prayer Ending Reminder"),
                body = IkraI18n.pick(langGlobal, "$label 20 dakika kaldı (${prefs.location.name}).", "$label 20 minutes (${prefs.location.name})."),
                soundOption = prefs.smartAlertSound
            )
        }

        // 3) Cuma Hatırlatıcısı (45 dk önce) + Cuma Namazında Otomatik Sessize Al (-15 dk .. +60 dk)
        val fridayCode = 3001
        val fridaySilentStartCode = 3101
        val fridaySilentEndCode = 3102

        var fridayDate = today
        while (fridayDate.dayOfWeek != DayOfWeek.FRIDAY) {
            fridayDate = fridayDate.plusDays(1)
        }
        val friSchedule = PrayerCalculator.calculateOffline(
            date = fridayDate, lat = prefs.location.lat, lng = prefs.location.lng,
            zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
        )
        val friOgle = friSchedule.times[PrayerKey.OGLE]

        if (prefs.fridayReminderEnabled && friOgle != null) {
            var friZdt = ZonedDateTime.of(fridayDate, LocalTime.of(friOgle.hour, friOgle.minute), zoneId).minusMinutes(45)
            var ogleStr = friOgle.formatted
            if (!friZdt.isAfter(now)) {
                val nextFri = fridayDate.plusWeeks(1)
                val nextOgle = PrayerCalculator.calculateOffline(
                    date = nextFri, lat = prefs.location.lat, lng = prefs.location.lng,
                    zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
                ).times[PrayerKey.OGLE]
                if (nextOgle != null) {
                    friZdt = ZonedDateTime.of(nextFri, LocalTime.of(nextOgle.hour, nextOgle.minute), zoneId).minusMinutes(45)
                    ogleStr = nextOgle.formatted
                }
            }
            scheduleSingle(
                context = context,
                alarmManager = alarmManager,
                reqCode = fridayCode,
                triggerMillis = friZdt.toInstant().toEpochMilli(),
                title = IkraI18n.pick(langGlobal, "Hayırlı Cumalar — $brandGlobal", "Jumu'ah Mubarak — $brandGlobal"),
                body = IkraI18n.pick(
                    langGlobal,
                    "${prefs.location.name} için Cuma namazı vaktine 45 dakika kaldı ($ogleStr).",
                    "45 minutes until Jumu'ah prayer in ${prefs.location.name} ($ogleStr)."
                ),
                soundOption = prefs.smartAlertSound
            )
        } else {
            cancelAlarm(context, alarmManager, fridayCode)
        }

        if (prefs.autoSilentFridayEnabled && friOgle != null) {
            var friBase = ZonedDateTime.of(fridayDate, LocalTime.of(friOgle.hour, friOgle.minute), zoneId)
            var silentStart = friBase.minusMinutes(15)
            if (!silentStart.isAfter(now)) {
                val nextFri = fridayDate.plusWeeks(1)
                val nextOgle = PrayerCalculator.calculateOffline(
                    date = nextFri, lat = prefs.location.lat, lng = prefs.location.lng,
                    zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
                ).times[PrayerKey.OGLE]
                if (nextOgle != null) {
                    friBase = ZonedDateTime.of(nextFri, LocalTime.of(nextOgle.hour, nextOgle.minute), zoneId)
                    silentStart = friBase.minusMinutes(15)
                }
            }
            val silentEnd = friBase.plusMinutes(60)
            val endStr = silentEnd.format(timeFmt)

            scheduleSilentAction(
                context = context,
                alarmManager = alarmManager,
                reqCode = fridaySilentStartCode,
                triggerMillis = silentStart.toInstant().toEpochMilli(),
                actionType = ACTION_SILENT_START,
                title = IkraI18n.pick(langGlobal, "Hayırlı Cumalar — Cuma Sessiz Modu", "Jumu'ah Mubarak — Silent Mode"),
                hint = IkraI18n.pick(
                    langGlobal,
                    "Cuma namazı boyunca telefon sessize alındı ($endStr itibarıyla normale dönecek).",
                    "Phone muted for Jumu'ah prayer (restores at $endStr)."
                )
            )
            scheduleSilentAction(
                context = context,
                alarmManager = alarmManager,
                reqCode = fridaySilentEndCode,
                triggerMillis = silentEnd.toInstant().toEpochMilli(),
                actionType = ACTION_SILENT_RESTORE,
                title = IkraI18n.pick(langGlobal, "$brandGlobal — Cuma Sessiz Modu Bitti", "$brandGlobal — Jumu'ah Silent Ended"),
                hint = IkraI18n.pick(langGlobal, "Cuma namazı vakti tamamlandı", "Jumu'ah prayer time completed")
            )
        } else {
            cancelAlarm(context, alarmManager, fridaySilentStartCode)
            cancelAlarm(context, alarmManager, fridaySilentEndCode)
        }
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        reqCode: Int,
        triggerMillis: Long,
        title: String,
        body: String,
        soundOption: SoundOption
    ) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ACTION_TYPE, ACTION_PRAYER_ALERT)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, reqCode)
            putExtra(EXTRA_SOUND_OPTION, soundOption.name)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrAlarmClock(context, alarmManager, reqCode, triggerMillis, pi, useAlarmClock = true)
    }

    private fun scheduleSilentAction(
        context: Context,
        alarmManager: AlarmManager,
        reqCode: Int,
        triggerMillis: Long,
        actionType: String,
        title: String,
        hint: String
    ) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ACTION_TYPE, actionType)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SILENT_HINT, hint)
            putExtra(EXTRA_NOTIF_ID, reqCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrAlarmClock(context, alarmManager, reqCode, triggerMillis, pi, useAlarmClock = false)
    }

    /**
     * Android Doze (uyku) modunda ve Xiaomi/Samsung/Huawei pil optimizasyonlarında
     * ezan alarmlarının tam saniyesinde çalabilmesi için öncelikle AlarmClock API'sini,
     * aksi durumda setExactAndAllowWhileIdle'ı kullanır.
     */
    private fun scheduleExactOrAlarmClock(
        context: Context,
        alarmManager: AlarmManager,
        reqCode: Int,
        triggerMillis: Long,
        operation: PendingIntent,
        useAlarmClock: Boolean
    ) {
        val canExact = canScheduleExactAlarms(context)
        if (useAlarmClock && canExact) {
            val showIntent = Intent(context, com.acavdar.mikat.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val showPi = PendingIntent.getActivity(
                context,
                9000 + reqCode,
                showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val scheduled = runCatching {
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMillis, showPi), operation)
            }.isSuccess
            if (scheduled) return
        }

        if (canExact) {
            val scheduled = runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, operation)
            }.isSuccess
            if (scheduled) return
        }

        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, operation)
        }
    }

    /** Kullanıcının ekranı kilitleyip gerçek arka plan alarmını test etmesi için 5 sn sonra alarm kurar. */
    fun scheduleTestAlarmInSeconds(context: Context, soundOption: SoundOption, delaySeconds: Int = 5) {
        ensureNotificationChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerMillis = System.currentTimeMillis() + delaySeconds * 1000L
        val lang = PreferencesStore(context).load().appLanguage
        val brand = IkraI18n.appName(lang)
        scheduleSingle(
            context = context,
            alarmManager = alarmManager,
            reqCode = 7777,
            triggerMillis = triggerMillis,
            title = IkraI18n.pick(lang, "$brand — Test Vakit Bildirimi", "$brand — Test Prayer Notification"),
            body = IkraI18n.pick(
                lang,
                "Harika! Telefon kilitliyken bile tam zamanlı bildirim ve ezan servisi sorunsuz çalışıyor.",
                "Great! Exact prayer notifications and adhan audio work even when the screen is locked."
            ),
            soundOption = soundOption
        )
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun cancelAlarm(context: Context, alarmManager: AlarmManager, reqCode: Int) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }
}
