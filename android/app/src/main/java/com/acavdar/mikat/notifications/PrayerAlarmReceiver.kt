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
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.core.AlarmSoundMode
import com.acavdar.mikat.core.MuezzinVoice
import com.acavdar.mikat.core.PreferencesStore
import com.acavdar.mikat.widget.IkraPrayerWidgetProvider
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actionType = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_ACTION_TYPE)
            ?: PrayerAlarmScheduler.ACTION_PRAYER_ALERT

        // 1) Cuma veya Namaz Otomatik Sessiz Mod Başlat / Bitir
        if (actionType == PrayerAlarmScheduler.ACTION_SILENT_START) {
            val title = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_TITLE) ?: "İkra — Sessiz Mod"
            val hint = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SILENT_HINT) ?: "Süre sonunda normale dönecek."
            SilentModeManager.enableSilentMode(context, title, hint)
            return
        }
        if (actionType == PrayerAlarmScheduler.ACTION_SILENT_RESTORE) {
            val hint = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SILENT_HINT) ?: "Namaz süresi tamamlandı"
            SilentModeManager.restoreNormalMode(context, hint)
            val prefs = PreferencesStore(context).load()
            PrayerAlarmScheduler.scheduleAlarms(context, prefs)
            return
        }

        // 2) Namaz Vakti, Ön Uyarı, Çıkış Uyarısı veya Cuma Hatırlatıcı Bildirimi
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

        // Ana vakit girdi ve Kısa veya Uzun Kâbe Ezanı seçiliyse EzanPlayerService ile kesintisiz çal
        if (isMainPrayer && (mode == AlarmSoundMode.EZAN_KISA || mode == AlarmSoundMode.EZAN_UZUN)) {
            val voiceName = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_VOICE)
                ?: MuezzinVoice.ALI_MOLLA.name
            val svcIntent = Intent(context, EzanPlayerService::class.java).apply {
                putExtra(EzanPlayerService.EXTRA_TITLE, title)
                putExtra(EzanPlayerService.EXTRA_BODY, body)
                putExtra(EzanPlayerService.EXTRA_IS_LONG, mode == AlarmSoundMode.EZAN_UZUN)
                putExtra(EzanPlayerService.EXTRA_VOICE, voiceName)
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

            when (mode) {
                AlarmSoundMode.HICAZ_TONE,
                AlarmSoundMode.CRYSTAL_BELL,
                AlarmSoundMode.CHIME -> playToneAsync(context, mode)
                AlarmSoundMode.VIBRATE_ONLY -> pulseAlertVibration(context)
                AlarmSoundMode.EZAN_KISA, AlarmSoundMode.EZAN_UZUN -> {
                    // Ön uyarı veya Cuma hatırlatıcısında hafif dingin tını
                    if (!isMainPrayer) playToneAsync(context, AlarmSoundMode.CHIME)
                }
                AlarmSoundMode.DEFAULT -> { /* Sistem bildirim kanalı kendi sesini çalar */ }
            }
        }

        // Ertesi gün alarmlarını ve Ana Ekran Widget'ını güncelle
        val prefs = PreferencesStore(context).load()
        PrayerAlarmScheduler.scheduleAlarms(context, prefs)
        IkraPrayerWidgetProvider.updateAllWidgets(context)
    }

    companion object {
        fun pulseAlertVibration(context: Context) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 120, 220, 120, 320), -1))
            }
        }

        fun playGentleChimeAsync() {
            playSynthMelodyAsync(
                notes = doubleArrayOf(392.0, 440.0, 523.25, 659.25),
                stepSec = 0.24,
                noteDur = 0.42,
                decay = 5.0,
                harmonic2 = 0.22,
                harmonic3 = 0.05
            )
        }

        fun playToneAsync(context: Context, mode: AlarmSoundMode) {
            when (mode) {
                AlarmSoundMode.HICAZ_TONE -> {
                    // Klasik Hicaz makamı yürüyüşü: Re - Mib - Fa# - Sol - La - Sol - Fa# - Re
                    playSynthMelodyAsync(
                        notes = doubleArrayOf(293.66, 311.13, 369.99, 392.0, 440.0, 392.0, 369.99, 293.66),
                        stepSec = 0.26,
                        noteDur = 0.52,
                        decay = 4.2,
                        harmonic2 = 0.30,
                        harmonic3 = 0.14
                    )
                }
                AlarmSoundMode.CRYSTAL_BELL -> {
                    // Berrak 3 vuruşlu kristal huzur çanı (528 Hz Solfeggio temelli)
                    playSynthMelodyAsync(
                        notes = doubleArrayOf(528.0, 792.0, 1056.0),
                        stepSec = 0.42,
                        noteDur = 0.95,
                        decay = 3.1,
                        harmonic2 = 0.15,
                        harmonic3 = 0.28
                    )
                }
                AlarmSoundMode.CHIME -> playGentleChimeAsync()
                AlarmSoundMode.DEFAULT -> {
                    runCatching {
                        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        RingtoneManager.getRingtone(context.applicationContext, uri)?.play()
                    }
                }
                AlarmSoundMode.VIBRATE_ONLY -> pulseAlertVibration(context)
                else -> playGentleChimeAsync()
            }
        }

        private fun playSynthMelodyAsync(
            notes: DoubleArray,
            stepSec: Double,
            noteDur: Double,
            decay: Double,
            harmonic2: Double,
            harmonic3: Double
        ) {
            thread(start = true) {
                runCatching {
                    val sampleRate = 22050
                    val totalSec = notes.size * stepSec + noteDur + 0.15
                    val totalSamples = (sampleRate * totalSec).toInt()
                    val pcm = ShortArray(totalSamples)

                    for (nIdx in notes.indices) {
                        val startSample = (nIdx * stepSec * sampleRate).toInt()
                        val durSamples = (noteDur * sampleRate).toInt()
                        val freq = notes[nIdx]
                        for (i in 0 until durSamples) {
                            val pos = startSample + i
                            if (pos >= totalSamples) break
                            val t = i.toDouble() / sampleRate
                            val env = exp(-t * decay) * (1.0 - exp(-t * 75.0))
                            val sample = (
                                sin(2.0 * PI * freq * t) * 0.65 +
                                    sin(4.0 * PI * freq * t) * harmonic2 +
                                    sin(6.0 * PI * freq * t) * harmonic3
                                ) * env
                            val mixed = pcm[pos] + (sample * 11500).toInt()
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
                    Thread.sleep((totalSec * 1000).toLong().coerceAtMost(3200L))
                    track.stop()
                    track.release()
                }
            }
        }
    }
}
