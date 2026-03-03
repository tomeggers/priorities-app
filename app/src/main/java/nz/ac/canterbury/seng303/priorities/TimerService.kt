package nz.ac.canterbury.seng303.priorities

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import nz.ac.canterbury.seng303.priorities.database.TaskDatabase
import java.util.concurrent.atomic.AtomicReference

/**
 * Foreground service that owns the task timer lifecycle.
 *
 * - Displays a persistent, ongoing notification with a live HH:MM:SS counter.
 * - Handles START / PAUSE / RESUME / STOP intents.
 * - Persists all state to SharedPreferences ("timer_prefs") so state survives
 *   process death and device reboots.
 * - START_STICKY: Android will restart the service after process kill; the
 *   null-intent path (handleStickyRestart) reads prefs and resumes the timer.
 * - On STOP: writes elapsed minutes directly to Room, then broadcasts
 *   TIMER_STOPPED so the ViewModel can refresh the task list.
 * - onTaskRemoved is intentionally a no-op — swiping the app away must not
 *   kill an active timer.
 */
class TimerService : Service() {

    companion object {
        const val ACTION_START  = "nz.ac.canterbury.seng303.priorities.TIMER_START"
        const val ACTION_PAUSE  = "nz.ac.canterbury.seng303.priorities.TIMER_PAUSE"
        const val ACTION_RESUME = "nz.ac.canterbury.seng303.priorities.TIMER_RESUME"
        const val ACTION_STOP   = "nz.ac.canterbury.seng303.priorities.TIMER_STOP"

        const val EXTRA_TASK_ID    = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"

        const val NOTIFICATION_ID = 10001

        private const val KEY_TASK_ID         = "timer_task_id"
        private const val KEY_START_TIME      = "timer_start_time"
        private const val KEY_TASK_TITLE      = "timer_task_title"
        private const val KEY_PAUSED_DURATION = "timer_paused_duration"
        private const val KEY_PAUSE_START     = "timer_pause_start"
        private const val KEY_IS_RUNNING      = "timer_is_running"

        /**
         * Optionally set by the ViewModel before sending ACTION_STOP to receive a completion
         * signal once TimerService has finished writing elapsed time to the database.
         * The ViewModel calls [AtomicReference.set] before dispatching the stop intent; the
         * service calls [AtomicReference.getAndSet](null)?.complete(Unit) at the end of
         * handleStop's IO coroutine, just before stopSelf(). A 3-second timeout in the
         * ViewModel guards against the signal never arriving (e.g., if the service was
         * already stopped and won't process the intent).
         */
        val stopCompletable = AtomicReference<CompletableDeferred<Unit>?>(null)
    }

    // Coroutine scope tied to this service instance. Cancelled in onDestroy()
    // so no work can outlive the service. SupervisorJob ensures one failing
    // child coroutine does not cancel siblings.
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var taskId: Long         = -1L
    private var taskTitle: String    = ""
    private var startTime: Long      = 0L
    private var pausedDuration: Long = 0L   // total ms spent paused
    private var pauseStart: Long     = 0L   // epoch when current pause began, 0 = not paused
    private var isRunning: Boolean   = false

    private val handler = Handler(Looper.getMainLooper())

    private val timerPrefs: SharedPreferences
        get() = getSharedPreferences("timer_prefs", Context.MODE_PRIVATE)

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateNotification()
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Create the notification channel here so it exists regardless of whether
        // MainActivity has ever run (e.g. after a device reboot the BootReceiver
        // starts this service before the user opens the app).
        // createNotificationChannel() is idempotent — safe to call multiple times.
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                "timer_running",
                "Timer",
                android.app.NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Shows while a task timer is running" }
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START  -> handleStart(intent)
            ACTION_PAUSE  -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP   -> handleStop()
            null          -> handleStickyRestart()
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Intentionally empty — swiping the app away must not kill an active timer.
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleStart(intent: Intent) {
        val id    = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        val title = intent.getStringExtra(EXTRA_TASK_TITLE) ?: ""
        if (id == -1L) {
            // startForegroundService() was already called by the ViewModel, so we MUST
            // call startForeground() within 5 s or crash with
            // ForegroundServiceDidNotStartInTimeException on API 31+. Start with a
            // placeholder notification, then remove it and stop immediately.
            startForeground(NOTIFICATION_ID, buildNotification())
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        taskId         = id
        taskTitle      = title
        startTime      = System.currentTimeMillis()
        pausedDuration = 0L
        pauseStart     = 0L
        isRunning      = true

        persistState()
        startForeground(NOTIFICATION_ID, buildNotification())
        startTicking()
    }

    private fun handlePause() {
        if (!isRunning) return
        pauseStart = System.currentTimeMillis()
        isRunning  = false
        persistState()
        stopTicking()
        updateNotification()
    }

    private fun handleResume() {
        if (isRunning || pauseStart == 0L) return
        pausedDuration += System.currentTimeMillis() - pauseStart
        pauseStart = 0L
        isRunning  = true
        persistState()
        startTicking()
    }

    private fun handleStop() {
        stopTicking()

        val elapsedMs      = computeElapsedMs()
        val elapsedSeconds = elapsedMs / 1_000L
        // Any session of at least 1 second records a minimum of 1 minute so that
        // short sessions (e.g. 45 s) are never silently discarded. Longer sessions
        // truncate to whole minutes (e.g. 2 m 50 s → 2 min).
        val elapsedMinutes = if (elapsedSeconds > 0) maxOf(1, (elapsedMs / 60_000L).toInt()) else 0
        val stoppedTaskId  = taskId

        // Synchronous clear (.commit) so prefs are on disk before the coroutine
        // proceeds. If .apply() were used and the process were killed between the
        // call and the disk flush, BootReceiver would see stale "timer_task_id"
        // and resurrect a session whose time was already recorded — writing
        // elapsed minutes twice to the same task.
        clearState()

        // DB write, notification removal, broadcast, and stopSelf() all run inside
        // serviceScope so the service stays in foreground status until the write
        // completes. Moving stopForeground() before the coroutine would demote the
        // service to background mid-write — an API 26+ contract violation that can
        // cause the process to be killed before the DB write finishes.
        serviceScope.launch {
            if (elapsedMinutes > 0) {
                saveTimeToDb(stoppedTaskId, elapsedMinutes)
            }
            // Remove notification only after the write — service remains foreground
            // during IO so Android cannot kill it under memory pressure.
            stopForeground(STOP_FOREGROUND_REMOVE)
            // Broadcast BEFORE stopSelf(): stopSelf() triggers onDestroy() which
            // cancels serviceScope — anything after it in the same coroutine is
            // silently dropped, causing the ViewModel to miss TIMER_STOPPED and
            // show a phantom timer forever.
            sendBroadcast(
                Intent("nz.ac.canterbury.seng303.priorities.TIMER_STOPPED")
                    .setPackage(packageName)
                    .putExtra("task_id", stoppedTaskId)
            )
            // Signal any waiting ViewModel coroutine that the DB write is complete.
            // getAndSet(null) atomically clears the reference so only one caller wins.
            stopCompletable.getAndSet(null)?.complete(Unit)
            stopSelf()
        }
    }

    /** Called when Android restarts the service after a process kill (intent == null). */
    private fun handleStickyRestart() {
        val prefs      = timerPrefs
        val savedId    = prefs.getLong(KEY_TASK_ID, -1L)
        val savedStart = prefs.getLong(KEY_START_TIME, -1L)
        if (savedId == -1L || savedStart == -1L) {
            // No active timer to restore. START_STICKY means the system restarted
            // this service — we still MUST call startForeground() within 5 s, then
            // remove the notification and stop cleanly.
            startForeground(NOTIFICATION_ID, buildNotification())
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        taskId         = savedId
        taskTitle      = prefs.getString(KEY_TASK_TITLE, "") ?: ""
        startTime      = savedStart
        pausedDuration = prefs.getLong(KEY_PAUSED_DURATION, 0L)
        pauseStart     = prefs.getLong(KEY_PAUSE_START, 0L)
        isRunning      = prefs.getBoolean(KEY_IS_RUNNING, false)

        startForeground(NOTIFICATION_ID, buildNotification())
        if (isRunning) startTicking() else updateNotification()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): android.app.Notification {
        val elapsedLabel = formatElapsed(computeElapsedMs())
        val statusLabel  = if (isRunning) "Running" else "Paused"

        val contentIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (isRunning) {
            val pi = PendingIntent.getService(
                this,
                NOTIFICATION_ID + 1,
                Intent(this, TimerService::class.java).apply { action = ACTION_PAUSE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action(0, "Pause", pi)
        } else {
            val pi = PendingIntent.getService(
                this,
                NOTIFICATION_ID + 2,
                Intent(this, TimerService::class.java).apply { action = ACTION_RESUME },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action(0, "Resume", pi)
        }

        val stopPi = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 3,
            Intent(this, TimerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, "timer_running")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(taskTitle)
            .setContentText("$statusLabel  $elapsedLabel")
            .setSubText("Task Timer")
            .setUsesChronometer(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentIntent)
            .addAction(toggleAction)
            .addAction(NotificationCompat.Action(0, "Stop", stopPi))
            .build()
    }

    private fun startTicking() {
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    private fun stopTicking() {
        handler.removeCallbacks(tickRunnable)
    }

    private fun computeElapsedMs(): Long {
        val effectiveNow = if (!isRunning && pauseStart != 0L) pauseStart
                           else System.currentTimeMillis()
        return maxOf(0L, effectiveNow - startTime - pausedDuration)
    }

    private fun formatElapsed(ms: Long): String {
        val totalSec = ms / 1_000L
        val h = totalSec / 3_600L
        val m = (totalSec % 3_600L) / 60L
        val s = totalSec % 60L
        return if (h > 0) "%02d:%02d:%02d".format(h, m, s)
               else       "%02d:%02d".format(m, s)
    }

    private fun persistState() {
        timerPrefs.edit()
            .putLong(KEY_TASK_ID, taskId)
            .putLong(KEY_START_TIME, startTime)
            .putString(KEY_TASK_TITLE, taskTitle)
            .putLong(KEY_PAUSED_DURATION, pausedDuration)
            .putLong(KEY_PAUSE_START, pauseStart)
            .putBoolean(KEY_IS_RUNNING, isRunning)
            .apply()
    }

    private fun clearState() {
        // .commit() is synchronous — guarantees prefs are on disk before returning.
        // This is critical in handleStop() to prevent BootReceiver from reading
        // stale state and double-recording timer minutes after a process restart.
        timerPrefs.edit().clear().commit()
    }

    private suspend fun saveTimeToDb(id: Long, minutes: Int) {
        try {
            // Single atomic UPDATE — no read-then-write race with the ViewModel.
            // addTimeSpentMinutes increments the column in place so concurrent
            // writes from the ViewModel (subtask toggle, edit, etc.) are never lost.
            TaskDatabase.getDatabase(applicationContext)
                .taskDao()
                .addTimeSpentMinutes(id, minutes)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
