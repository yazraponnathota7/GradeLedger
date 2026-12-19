package com.example.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class TimetableAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val subject = intent.getStringExtra(TimetableAlarmScheduler.EXTRA_SUBJECT)
            ?.takeIf { it.isNotBlank() } ?: return
        val startTime = intent.getStringExtra(TimetableAlarmScheduler.EXTRA_START_TIME)
            ?.takeIf { it.isNotBlank() } ?: return
        val minutesBefore = intent.getIntExtra(TimetableAlarmScheduler.EXTRA_MINUTES_BEFORE, 10)
        val notificationId = intent.getIntExtra(TimetableAlarmScheduler.EXTRA_NOTIFICATION_ID, 42001)

        TimetableAlarmScheduler.ensureNotificationChannel(context)

        val canNotify = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (canNotify) {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(TimetableAlarmScheduler.EXTRA_OPEN_REMINDER_TAB, true)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, TimetableAlarmScheduler.CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Next in $minutesBefore min: $subject ($startTime)")
                .setContentText("Tap to open your live timetable.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)
                .build()

            try {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
            } catch (e: SecurityException) {
                Log.w("TimetableAlarmReceiver", "Notification permission denied when posting alert", e)
            }
        }

        // Reschedule all weekly alarms so next week's occurrence fires automatically.
        TimetableAlarmScheduler.rescheduleFromPrefs(context)
    }
}
