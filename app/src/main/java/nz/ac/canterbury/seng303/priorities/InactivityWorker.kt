package nz.ac.canterbury.seng303.priorities

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Runs every 12 hours in the background. If the user hasn't opened the app
 * in the last 2 days it fires a gentle reminder notification.
 */
class InactivityWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val inactivityEnabled = prefs.getBoolean("notif_inactivity_enabled", true)
        if (!inactivityEnabled) return Result.success()

        val lastOpened = prefs.getLong(KEY_LAST_OPENED, System.currentTimeMillis())
        val twoDaysMs = 2L * 24 * 60 * 60 * 1000

        if (System.currentTimeMillis() - lastOpened >= twoDaysMs) {
            postInactivityNotification()
        }

        return Result.success()
    }

    private fun postInactivityNotification() {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Ensure channel exists (MainActivity pre-registers it; this is a safety net
        // for edge cases where the worker fires before the app has ever been opened).
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_inactivity_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = context.getString(R.string.notif_channel_inactivity_desc) }
        notificationManager.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_inactivity_title))
            .setContentText(context.getString(R.string.notif_inactivity_text))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.notif_inactivity_big_text))
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val PREFS_NAME        = "priorities_prefs"
        const val KEY_LAST_OPENED   = "last_opened_at"
        const val CHANNEL_ID        = "inactivity_reminders"
        const val NOTIFICATION_ID   = 9999
        const val WORK_NAME         = "inactivity_check"
    }
}
