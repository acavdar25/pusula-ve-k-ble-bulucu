package com.acavdar.mikat.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.core.AlarmSoundMode
import com.acavdar.mikat.core.PreferencesStore
import com.acavdar.mikat.widget.IkraPrayerWidgetProvider
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_TITLE) ?: "İkra — Namaz Vakti"
        val body = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_BODY) ?: "Namaz vakti girdi."
        val notifId = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_NOTIF_ID, 2001)
        val isMainPrayer = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_MAIN_PRAYER, true)
        val mode = runCatching {
            AlarmSoundMode.valueOf(
                intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SOUND_MODE) ?: AlarmSoundMode.EZAN_KISA.name
            )
        }.getOrDefault(AlarmSoundMode.EZAN_KISA)

        PrayerAlarmScheduler.ensureNotificationChannels(context)

        // Ana vakit girdi ve Kısa veya Uzun Ezan seçiliyse EzanPlayerService ile kesintisiz çal
        if (isMainPrayer && (mode == AlarmSoundMode.EZAN_KISA || mode == AlarmSoundMode.EZAN_UZUN)) {
            val svcIntent = Intent(context, EzanPlayerService::class.java).apply {
                putExtra(EzanPlayerService.EXTRA_TITLE, title)
                putExtra(EzanPlayerService.EXTRA_BODY, body)
                putExtra(EzanPlayerService.EXTRA_IS_LONG, mode == AlarmSoundMode.EZAN_UZUN)
            }
            runCatching { ContextCompat.startForegroundService(context, svcIntent) }
        } else {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPi = PendingIntent.getActivity(
                context,
                notifId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

            if (canNotify) {
                val notification = NotificationCompat.Builder(context, PrayerAlarmScheduler.channelFor(mode))
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(contentPi)
                    .build()

                runCatching {
                    NotificationManagerCompat.from(context).notify(notifId, notification)
                }
            }

            if (mode == AlarmSoundMode.CHIME || (!isMainPrayer && (mode == AlarmSoundMode.EZAN_KISA || mode == AlarmSoundMode.EZAN_UZUN))) {
                playGentleChimeAsync()
            }
        }

        // Ertesi gün alarmlarını ve Ana Ekran Widget'ını güncelle
        val prefs = PreferencesStore(context).load()
        PrayerAlarmScheduler.scheduleAlarms(context, prefs)
        IkraPrayerWidgetProvider.updateAllWidgets(context)
    }

    companion object {
        /** Harici ses dosyası gerektirmeyen yumuşak armonik çan tınısı çalar. */
        fun playGentleChimeAsync() {
            thread(start = true) {
                runCatching {
                    val sampleRate = 22050
                    val notes = doubleArrayOf(392.0, 440.0, 523.25, 659.25)
                    val noteDur = 0.38
                    val totalSamples = (sampleRate * (notes.size * 0.24 + noteDur)).toInt()
                    val pcm = ShortArray(totalSamples)

                    for (nIdx in notes.indices) {
                        val startSample = (nIdx * 0.24 * sampleRate).toInt()
                        val durSamples = (noteDur * sampleRate).toInt()
                        val freq = notes[nIdx]
                        for (i in 0 until durSamples) {
                            val pos = startSample + i
                            if (pos >= totalSamples) break
                            val t = i.toDouble() / sampleRate
                            val env = exp(-t * 5.2) * (1.0 - exp(-t * 80.0))
                            val sample = (sin(2.0 * PI * freq * t) * 0.7 + sin(4.0 * PI * freq * t) * 0.2) * env
                            val mixed = pcm[pos] + (sample * 11000).toInt()
                            pcm[pos] = mixed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        }
                    }

                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(pcm.size * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()

                    track.write(pcm, 0, pcm.size)
                    track.play()
                    Thread.sleep(1600)
                    track.stop()
                    track.release()
                }
            }
        }
    }
}
