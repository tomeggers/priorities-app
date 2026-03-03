package nz.ac.canterbury.seng303.priorities

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE)
            ?: context.getString(R.string.notif_reminder_fallback_title)
        val taskId    = intent.getLongExtra(EXTRA_TASK_ID, -1L)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create the channel inline so reminders work even if the user has never
        // opened the app since a device reboot (BootReceiver reschedules alarms
        // before MainActivity — and thus before its channel-registration code —
        // ever runs). createNotificationChannel() is idempotent; calling it here
        // is always safe.
        notificationManager.createNotificationChannel(
            android.app.NotificationChannel(
                CHANNEL_ID,
                "Task Reminders",
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Fires when a task reminder time is reached" }
        )

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (taskId and Int.MAX_VALUE.toLong()).toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_reminder_title))
            .setContentText(taskTitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify((taskId and Int.MAX_VALUE.toLong()).toInt(), notification)
    }

    companion object {
        const val CHANNEL_ID        = "task_reminders"
        const val EXTRA_TASK_TITLE  = "task_title"
        const val EXTRA_TASK_ID     = "task_id"
    }
}