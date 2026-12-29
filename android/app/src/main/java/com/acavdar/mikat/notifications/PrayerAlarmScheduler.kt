package com.acavdar.mikat.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.acavdar.mikat.core.AlarmSoundMode
import com.acavdar.mikat.core.AppPreferences
import com.acavdar.mikat.core.MuezzinVoice
import com.acavdar.mikat.core.PrayerCalculator
import com.acavdar.mikat.core.PrayerKey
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
    const val EXTRA_SOUND_MODE = "extra_sound_mode"
    const val EXTRA_IS_MAIN_PRAYER = "extra_is_main_prayer"
    const val EXTRA_VOICE = "extra_voice"
    const val EXTRA_ACTION_TYPE = "extra_action_type"
    const val EXTRA_SILENT_HINT = "extra_silent_hint"

    const val ACTION_PRAYER_ALERT = "prayer_alert"
    const val ACTION_SILENT_START = "silent_start"
    const val ACTION_SILENT_RESTORE = "silent_restore"

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    fun channelFor(mode: AlarmSoundMode): String = when (mode) {
        AlarmSoundMode.DEFAULT -> CHANNEL_DEFAULT
        AlarmSoundMode.EZAN_KISA,
        AlarmSoundMode.EZAN_UZUN,
        AlarmSoundMode.HICAZ_TONE,
        AlarmSoundMode.CRYSTAL_BELL,
        AlarmSoundMode.CHIME -> CHANNEL_CHIME
        AlarmSoundMode.VIBRATE_ONLY -> CHANNEL_VIBRATE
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
                NotificationChannel(CHANNEL_CHIME, "Namaz Vakitleri (Ezan & Melodi)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Kâbe ezanı, Hicaz makamı ve kristal huzur çanı bildirimleri."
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

        // 1) Ana vakit alarmları + Ön uyarılar + Namaz süresince otomatik sessiz mod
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

            val prayerVoice = prefs.prayerVoices[key] ?: MuezzinVoice.defaultFor(key)

            scheduleSingle(
                context = context,
                alarmManager = alarmManager,
                reqCode = mainCode,
                triggerMillis = targetZdt.toInstant().toEpochMilli(),
                title = "İkra — ${key.titleTr} Vakti Girdi",
                body = richPrayerMessage(key, prefs.location.name, displayTime),
                soundMode = prefs.alarmSoundMode,
                isMainPrayer = true,
                voice = prayerVoice
            )

            // Vakit öncesi ön uyarı (10 / 15 / 30 dk kala)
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
                        title = "İkra — ${key.titleTr} Vaktine ${prefs.preAlertMinutes} dk Kaldı",
                        body = "${prefs.location.name} • Abdest ve hazırlık için hatırlatma (${key.titleTr}: $displayTime).",
                        soundMode = prefs.alarmSoundMode,
                        isMainPrayer = false,
                        voice = prayerVoice
                    )
                }
            } else {
                cancelAlarm(context, alarmManager, preCode)
            }

            // Her vakitte namaz süresince otomatik sessize alma (Güneş hariç 5 vakitte)
            if (prefs.autoSilentPrayerMinutes > 0 && key != PrayerKey.GUNES) {
                val delayMin = if (prefs.alarmSoundMode == AlarmSoundMode.EZAN_UZUN) 3L else 1L
                val silentStart = targetZdt.plusMinutes(delayMin)
                val silentEnd = silentStart.plusMinutes(prefs.autoSilentPrayerMinutes.toLong())
                val endStr = silentEnd.format(timeFmt)

                scheduleSilentAction(
                    context = context,
                    alarmManager = alarmManager,
                    reqCode = silentStartCode,
                    triggerMillis = silentStart.toInstant().toEpochMilli(),
                    actionType = ACTION_SILENT_START,
                    title = "İkra — ${key.titleTr} Namazı Sessiz Modu",
                    hint = "$endStr itibarıyla otomatik normale dönecek."
                )
                scheduleSilentAction(
                    context = context,
                    alarmManager = alarmManager,
                    reqCode = silentEndCode,
                    triggerMillis = silentEnd.toInstant().toEpochMilli(),
                    actionType = ACTION_SILENT_RESTORE,
                    title = "İkra — Ses Modu Normale Döndü",
                    hint = "${key.titleTr} namazı sessiz süresi tamamlandı"
                )
            } else {
                cancelAlarm(context, alarmManager, silentStartCode)
                cancelAlarm(context, alarmManager, silentEndCode)
            }
        }

        // 2) Vakit Çıkış / Kerahat Uyarısı (Güneş doğmadan, Öğleden, İkindiden ve Akşamdan 20 dk önce)
        val exitTargets = listOf(
            PrayerKey.GUNES to "Sabah namazı vaktinin çıkmasına",
            PrayerKey.IKINDI to "Öğle namazı vaktinin çıkmasına",
            PrayerKey.AKSAM to "İkindi namazı vaktinin çıkmasına (Kerahat yaklaşıyor)",
            PrayerKey.YATSI to "Akşam namazı vaktinin çıkmasına"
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
                title = "İkra — Vakit Çıkış Hatırlatıcısı",
                body = "$label 20 dakika kaldı (${prefs.location.name}).",
                soundMode = if (prefs.alarmSoundMode == AlarmSoundMode.VIBRATE_ONLY) AlarmSoundMode.VIBRATE_ONLY else AlarmSoundMode.CHIME,
                isMainPrayer = false,
                voice = MuezzinVoice.ALI_MOLLA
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
                title = "Hayırlı Cumalar — İkra",
                body = "${prefs.location.name} için Cuma namazı vaktine 45 dakika kaldı ($ogleStr).",
                soundMode = prefs.alarmSoundMode,
                isMainPrayer = false,
                voice = MuezzinVoice.ABDULLAH_BASNAWI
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
                title = "Hayırlı Cumalar — Cuma Sessiz Modu",
                hint = "Cuma namazı boyunca telefon sessize alındı ($endStr itibarıyla normale dönecek)."
            )
            scheduleSilentAction(
                context = context,
                alarmManager = alarmManager,
                reqCode = fridaySilentEndCode,
                triggerMillis = silentEnd.toInstant().toEpochMilli(),
                actionType = ACTION_SILENT_RESTORE,
                title = "İkra — Cuma Sessiz Modu Bitti",
                hint = "Cuma namazı vakti tamamlandı"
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
        soundMode: AlarmSoundMode,
        isMainPrayer: Boolean,
        voice: MuezzinVoice
    ) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ACTION_TYPE, ACTION_PRAYER_ALERT)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, reqCode)
            putExtra(EXTRA_SOUND_MODE, soundMode.name)
            putExtra(EXTRA_IS_MAIN_PRAYER, isMainPrayer)
            putExtra(EXTRA_VOICE, voice.name)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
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
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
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
