package nz.ac.canterbury.seng303.priorities

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Schedules and cancels exact AlarmManager alarms for task reminders.
 */
object ReminderScheduler {

    /**
     * Schedule a reminder notification for [task]. Does nothing if the task has
     * no [Task.reminderTime] or if the reminder time has already passed.
     */
    fun schedule(context: Context, task: Task) {
        val enabled = context.getSharedPreferences("priorities_prefs", Context.MODE_PRIVATE)
            .getBoolean("notif_task_reminders_enabled", true)
        if (!enabled) return

        val triggerAtMs = task.reminderTime ?: return
        if (triggerAtMs <= System.currentTimeMillis()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context, task.id, task.title) ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // On Android 12+ we need the SCHEDULE_EXACT_ALARM or USE_EXACT_ALARM permission.
            // If the user hasn't granted it, fall back to an inexact alarm so the app
            // doesn't crash.
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent
                )
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent
            )
        }
    }

    /**
     * Returns true when the app can schedule exact alarms.
     *
     * On API < 31 exact alarms are always permitted.
     * On API 31-32, SCHEDULE_EXACT_ALARM is user-revocable; this checks the live state.
     * On API 33+, USE_EXACT_ALARM is auto-granted and non-revocable, so this always returns true.
     */
    fun hasExactAlarmPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    /**
     * Cancel any pending reminder for [taskId].
     */
    fun cancel(context: Context, taskId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            (taskId and Int.MAX_VALUE.toLong()).toInt(),
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildPendingIntent(
        context: Context,
        taskId: Long,
        taskTitle: String
    ): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_TASK_TITLE, taskTitle)
        }
        return PendingIntent.getBroadcast(
            context,
            (taskId and Int.MAX_VALUE.toLong()).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}