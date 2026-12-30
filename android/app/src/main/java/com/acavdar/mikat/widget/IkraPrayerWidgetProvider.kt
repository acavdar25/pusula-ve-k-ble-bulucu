package com.acavdar.mikat.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.R
import com.acavdar.mikat.core.AppLanguage
import com.acavdar.mikat.core.IkraI18n
import com.acavdar.mikat.core.PrayerCalculator
import com.acavdar.mikat.core.PrayerKey
import com.acavdar.mikat.core.PreferencesStore
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * İkra Android Ana Ekran Widget'ı (4x2):
 * Sıradaki namaz vaktini, kalan süreyi ve 6 günlük vakti tek bakışta yan yana gösterir.
 */
class IkraPrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            updateAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.acavdar.mikat.widget.ACTION_REFRESH"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, IkraPrayerWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val prefs = PreferencesStore(context).load()
            val zoneId = runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
            val today = LocalDate.now(zoneId)
            val nowTime = LocalTime.now(zoneId)

            val schedule = PrayerCalculator.calculateOffline(
                date = today,
                lat = prefs.location.lat,
                lng = prefs.location.lng,
                zoneId = zoneId,
                method = prefs.method,
                asrSchool = prefs.asrSchool
            )
            val status = PrayerCalculator.evaluateLiveStatus(schedule, nowTime)

            val lang = prefs.appLanguage
            val remMin = status.remainingSeconds / 60
            val remH = remMin / 60
            val remM = remMin % 60
            val remText = if (lang == AppLanguage.EN) {
                if (remH > 0) "${remH}h ${remM}m left" else "${remM}m left"
            } else {
                if (remH > 0) "${remH} sa ${remM} dk kaldı" else "${remM} dk kaldı"
            }

            val views = RemoteViews(context.packageName, R.layout.widget_ikra_prayer)
            views.setTextViewText(R.id.w_city, "${IkraI18n.appName(lang)} • ${prefs.location.name}")
            val nextLabel = IkraI18n.prayerName(status.next.key, lang)
            views.setTextViewText(
                R.id.w_next_title,
                IkraI18n.pick(lang, "Sıradaki: $nextLabel (${status.next.formatted})", "Next: $nextLabel (${status.next.formatted})")
            )
            views.setTextViewText(R.id.w_remaining, remText)

            val pairs = listOf(
                Triple(PrayerKey.IMSAK, R.id.w_lbl_imsak, R.id.w_val_imsak),
                Triple(PrayerKey.GUNES, R.id.w_lbl_gunes, R.id.w_val_gunes),
                Triple(PrayerKey.OGLE, R.id.w_lbl_ogle, R.id.w_val_ogle),
                Triple(PrayerKey.IKINDI, R.id.w_lbl_ikindi, R.id.w_val_ikindi),
                Triple(PrayerKey.AKSAM, R.id.w_lbl_aksam, R.id.w_val_aksam),
                Triple(PrayerKey.YATSI, R.id.w_lbl_yatsi, R.id.w_val_yatsi)
            )

            val goldColor = Color.parseColor("#F3D078")
            val softWhite = Color.parseColor("#E6FAF8F3")
            val mutedWhite = Color.parseColor("#B8FAF8F3")

            for ((key, lblId, valId) in pairs) {
                val entry = schedule.times[key]
                views.setTextViewText(valId, entry?.formatted ?: "--:--")
                val highlight = key == status.next.key || key == status.current.key
                views.setTextColor(lblId, if (highlight) goldColor else mutedWhite)
                views.setTextColor(valId, if (highlight) goldColor else softWhite)
            }

            // Widget'a dokununca İkra uygulamasını aç
            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context,
                4001,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            // Yenile simgesine dokununca vakitleri tazele
            val refreshIntent = Intent(context, IkraPrayerWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                4002,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.w_refresh, refreshPi)

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
