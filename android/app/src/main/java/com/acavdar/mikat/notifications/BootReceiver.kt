package com.acavdar.mikat.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.acavdar.mikat.core.PreferencesStore
import com.acavdar.mikat.widget.IkraPrayerWidgetProvider

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val shouldReschedule = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        if (shouldReschedule) {
            val prefs = PreferencesStore(context).load()
            PrayerAlarmScheduler.scheduleAlarms(context, prefs)
            IkraPrayerWidgetProvider.updateAllWidgets(context)
        }
    }
}
