package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.CourtDate
import com.example.data.CaseWithDetails
import com.example.data.SettingsEntity

class ReminderScheduler(private val context: Context) {

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun areNotificationsAllowed(): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun sendTestNotification(isUrdu: Boolean, upcomingCount: Int): Boolean {
        ensureChannel()
        if (!areNotificationsAllowed()) return false

        val title = if (isUrdu) "چیمبر بک — ٹیسٹ الرٹ" else "ChamberBook — Alert Test"
        val body = if (isUrdu) {
            "آپ کی عدالتی یاددہانی درست کام کر رہی ہے۔ فعال مقدمات: $upcomingCount"
        } else {
            "Internal hearing notifications are active. Pending cases tracked: $upcomingCount"
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            99901,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_chamberbook_notif)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(99901, notification)
            true
        }.getOrDefault(false)
    }

    /**
     * Schedules one daily summary notification per upcoming hearing date.
     * Capped to the nearest 48 alarms to stay well within OS limits.
     */
    fun rescheduleAll(cases: List<CaseWithDetails>, settings: SettingsEntity) {
        ensureChannel()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelPreviouslyScheduled(alarmManager)

        val today = CourtDate.todayIso()
        val now = System.currentTimeMillis()
        val isUrdu = settings.language == "ur"

        val byDate = linkedMapOf<String, MutableList<CaseWithDetails>>()
        cases.filter { !it.caseEntity.archived && !it.caseEntity.status.contains("disposed", true) }
            .forEach { item ->
                val dateIso = item.effectiveNextDate(today) ?: return@forEach
                if (dateIso >= today) {
                    byDate.getOrPut(dateIso) { mutableListOf() }.add(item)
                }
            }

        data class ScheduledAlert(val requestCode: Int, val triggerAt: Long, val dateIso: String, val title: String, val body: String)
        val alerts = mutableListOf<ScheduledAlert>()

        for ((dateIso, dayCases) in byDate.entries.sortedBy { it.key }) {
            val count = dayCases.size
            val courts = dayCases.map { it.caseEntity.districtName }.distinct()
            val hasClash = dayCases.map { "${it.caseEntity.districtName}|${it.caseEntity.judgeName}" }.distinct().size > 1
            val dateLabel = CourtDate.formatFriendlyDate(dateIso, includeYear = false, isUrdu = isUrdu)

            val summaryTitle = if (isUrdu) {
                "$count ${if (count == 1) "پیشی" else "پیشیاں"} — $dateLabel"
            } else {
                "$count ${if (count == 1) "hearing" else "hearings"} on $dateLabel"
            }
            val firstTitle = dayCases.first().caseEntity.let {
                if (isUrdu && it.titleUr.isNotBlank()) it.titleUr else it.titleEn
            }
            val clashSuffix = if (hasClash) {
                if (isUrdu) " • توجہ: مختلف عدالتوں میں پیشی" else " • Clash: multiple courts"
            } else ""
            val summaryBody = "$firstTitle${if (count > 1) " +${count - 1} more" else ""}$clashSuffix"

            if (settings.eveningReminderEnabled) {
                val prevIso = CourtDate.addDays(dateIso, -1)
                val trigger = CourtDate.epochAtLocalTime(prevIso, settings.eveningReminderHour, settings.eveningReminderMinute)
                if (trigger > now) {
                    val label = if (isUrdu) "کل $count ${if (count == 1) "پیشی" else "پیشیاں"}" else "$count ${if (count == 1) "hearing" else "hearings"} tomorrow"
                    alerts.add(ScheduledAlert((dateIso + "_eve").hashCode(), trigger, dateIso, label, "$summaryBody (${courts.joinToString()})"))
                }
            }
            if (settings.morningReminderEnabled) {
                val trigger = CourtDate.epochAtLocalTime(dateIso, settings.morningReminderHour, settings.morningReminderMinute)
                if (trigger > now) {
                    val label = if (isUrdu) "آج $count ${if (count == 1) "پیشی" else "پیشیاں"}" else "$count ${if (count == 1) "hearing" else "hearings"} today"
                    alerts.add(ScheduledAlert((dateIso + "_morn").hashCode(), trigger, dateIso, label, summaryBody))
                }
            }
            if (settings.remind3DaysBefore) {
                val iso3 = CourtDate.addDays(dateIso, -3)
                val trigger = CourtDate.epochAtLocalTime(iso3, settings.eveningReminderHour, settings.eveningReminderMinute)
                if (trigger > now) {
                    alerts.add(ScheduledAlert((dateIso + "_3d").hashCode(), trigger, dateIso, "In 3 days: $summaryTitle", summaryBody))
                }
            }
            if (settings.remind7DaysBefore) {
                val iso7 = CourtDate.addDays(dateIso, -7)
                val trigger = CourtDate.epochAtLocalTime(iso7, settings.eveningReminderHour, settings.eveningReminderMinute)
                if (trigger > now) {
                    alerts.add(ScheduledAlert((dateIso + "_7d").hashCode(), trigger, dateIso, "In 7 days: $summaryTitle", summaryBody))
                }
            }
        }

        val capped = alerts.sortedBy { it.triggerAt }.take(MAX_ALARMS)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ids = mutableSetOf<String>()

        capped.forEach { alert ->
            val intent = Intent(context, HearingReminderReceiver::class.java).apply {
                putExtra(EXTRA_TITLE, alert.title)
                putExtra(EXTRA_BODY, alert.body)
                putExtra(EXTRA_DATE_ISO, alert.dateIso)
                putExtra(EXTRA_NOTIF_ID, alert.requestCode)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                alert.requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alert.triggerAt, pi)
            ids.add(alert.requestCode.toString())
        }
        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, ids).apply()
    }

    private fun cancelPreviouslyScheduled(alarmManager: AlarmManager) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ids = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty()
        ids.forEach { raw ->
            val code = raw.toIntOrNull() ?: return@forEach
            val intent = Intent(context, HearingReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pi != null) alarmManager.cancel(pi)
        }
        prefs.edit().remove(KEY_SCHEDULED_IDS).apply()
    }

    companion object {
        const val CHANNEL_ID = "wakeel_hearing_reminders"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_DATE_ISO = "extra_date_iso"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        private const val PREFS_NAME = "wakeel_alarm_ids"
        private const val KEY_SCHEDULED_IDS = "ids"
        private const val MAX_ALARMS = 48
    }
}
