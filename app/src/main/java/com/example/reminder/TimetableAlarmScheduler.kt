package com.example.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.ProfilePreferencesStore
import com.example.data.TIMETABLE_DAYS
import com.example.data.TimetablePeriod
import com.example.data.TimetableScheduleHelper
import com.example.data.TimetableSettings
import java.util.Calendar

object TimetableAlarmScheduler {

    const val CHANNEL_ID = "timetable_reminders"
    const val CHANNEL_NAME = "Class Timetable Reminders"
    const val EXTRA_SUBJECT = "extra_timetable_subject"
    const val EXTRA_START_TIME = "extra_timetable_start_time"
    const val EXTRA_MINUTES_BEFORE = "extra_timetable_minutes_before"
    const val EXTRA_NOTIFICATION_ID = "extra_timetable_notification_id"
    const val EXTRA_OPEN_REMINDER_TAB = "extra_open_reminder_tab"

    private const val TAG = "TimetableAlarmSched"
    private const val PREFS_NAME = "grade_ledger_timetable_alarms"
    private const val KEY_REQUEST_CODES = "scheduled_request_codes"
    private const val BASE_REQUEST_CODE = 42000

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts before your scheduled classes start"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                ?: return false
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun cancelAllAlarms(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedCodes = prefs.getStringSet(KEY_REQUEST_CODES, emptySet()).orEmpty()
        savedCodes.forEach { codeStr ->
            val reqCode = codeStr.toIntOrNull() ?: return@forEach
            val intent = Intent(context, TimetableAlarmReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        }
        prefs.edit().remove(KEY_REQUEST_CODES).apply()
    }

    fun rescheduleAll(
        context: Context,
        timetable: Map<String, List<TimetablePeriod>>,
        settings: TimetableSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        ensureNotificationChannel(context)
        cancelAllAlarms(context)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return 0
        val useExact = canScheduleExactAlarms(context)
        val scheduledCodes = mutableSetOf<String>()
        var count = 0

        TIMETABLE_DAYS.forEachIndexed { dayIndex, dayKey ->
            val calendarDay = TimetableScheduleHelper.calendarDayFromDayKey(dayKey) ?: return@forEachIndexed
            val periods = TimetableScheduleHelper.sortedPeriods(timetable[dayKey].orEmpty())
            periods.forEachIndexed { periodIndex, period ->
                if (!TimetableScheduleHelper.shouldSchedulePeriodAlarm(periods, periodIndex)) {
                    return@forEachIndexed
                }
                val minutesBefore = TimetableScheduleHelper.effectiveReminderMinutes(period, settings)
                    ?: return@forEachIndexed
                val triggerAt = computeNextTriggerMillis(
                    calendarDayOfWeek = calendarDay,
                    startTime = period.startTime,
                    minutesBefore = minutesBefore,
                    nowMillis = nowMillis
                ) ?: return@forEachIndexed

                val requestCode = BASE_REQUEST_CODE + dayIndex * 100 + periodIndex
                val intent = Intent(context, TimetableAlarmReceiver::class.java).apply {
                    putExtra(EXTRA_SUBJECT, period.subject)
                    putExtra(EXTRA_START_TIME, period.startTime)
                    putExtra(EXTRA_MINUTES_BEFORE, minutesBefore)
                    putExtra(EXTRA_NOTIFICATION_ID, requestCode)
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                try {
                    if (useExact) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAt,
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAt,
                            pendingIntent
                        )
                    }
                    scheduledCodes.add(requestCode.toString())
                    count++
                } catch (se: SecurityException) {
                    Log.w(TAG, "Exact alarm denied, falling back to inexact alarm", se)
                    runCatching {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAt,
                            pendingIntent
                        )
                        scheduledCodes.add(requestCode.toString())
                        count++
                    }
                }
            }
        }

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putStringSet(KEY_REQUEST_CODES, scheduledCodes).apply()
        return count
    }

    fun rescheduleFromPrefs(context: Context): Int {
        val store = ProfilePreferencesStore(context)
        val timetable = store.loadTimetable()
        val settings = store.loadTimetableSettings()
        if (!TimetableScheduleHelper.hasAnyPeriods(timetable)) {
            cancelAllAlarms(context)
            return 0
        }
        return rescheduleAll(context, timetable, settings)
    }

    internal fun computeNextTriggerMillis(
        calendarDayOfWeek: Int,
        startTime: String,
        minutesBefore: Int,
        nowMillis: Long
    ): Long? {
        val totalStartMinutes = TimetableScheduleHelper.timeToMinutes(startTime) ?: return null
        val triggerMinutesOfDay = totalStartMinutes - minutesBefore
        val hourOffset = if (triggerMinutesOfDay >= 0) triggerMinutesOfDay / 60 else -1
        val minuteOffset = if (triggerMinutesOfDay >= 0) triggerMinutesOfDay % 60 else (60 + (triggerMinutesOfDay % 60)) % 60

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.DAY_OF_WEEK, calendarDayOfWeek)
            if (triggerMinutesOfDay >= 0) {
                set(Calendar.HOUR_OF_DAY, hourOffset)
                set(Calendar.MINUTE, minuteOffset)
            } else {
                add(Calendar.DAY_OF_YEAR, -1)
                val prevMinutes = 24 * 60 + triggerMinutesOfDay
                set(Calendar.HOUR_OF_DAY, (prevMinutes / 60).coerceIn(0, 23))
                set(Calendar.MINUTE, (prevMinutes % 60).coerceIn(0, 59))
            }
        }

        if (cal.timeInMillis <= nowMillis + 1_000L) {
            cal.add(Calendar.WEEK_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
