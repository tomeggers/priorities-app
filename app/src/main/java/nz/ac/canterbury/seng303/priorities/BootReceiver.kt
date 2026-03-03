package nz.ac.canterbury.seng303.priorities

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import nz.ac.canterbury.seng303.priorities.database.TaskDatabase
import nz.ac.canterbury.seng303.priorities.database.TaskRepository

/**
 * Re-schedules all pending task reminder alarms after a device reboot.
 *
 * AlarmManager alarms do not survive a reboot. This receiver listens for
 * BOOT_COMPLETED and restores every alarm whose reminder time is still in
 * the future.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // goAsync() lets us do I/O without blocking the main thread within the
        // hard 10-second BroadcastReceiver window.
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = TaskDatabase.getDatabase(context)
                val repo = TaskRepository(db)
                val now = System.currentTimeMillis()

                repo.getAllTasks()
                    .filter { task ->
                        !task.isCompleted &&
                            task.reminderTime != null &&
                            task.reminderTime > now
                    }
                    .forEach { task ->
                        // Per-task try/catch: a bad alarm for one task must not
                        // prevent the remaining tasks from being re-scheduled.
                        try {
                            ReminderScheduler.schedule(context, task)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                // Notify the ViewModel (if alive) to refresh its task list.
                context.sendBroadcast(
                    Intent("nz.ac.canterbury.seng303.priorities.BOOT_RESTORE_COMPLETE")
                        .setPackage(context.packageName)
                )

                // Restart TimerService if a timer was active before reboot.
                // START_STICKY + null-intent path in TimerService restores state from prefs.
                val timerTaskId = context
                    .getSharedPreferences("timer_prefs", Context.MODE_PRIVATE)
                    .getLong("timer_task_id", -1L)
                if (timerTaskId != -1L) {
                    context.startForegroundService(Intent(context, TimerService::class.java))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}