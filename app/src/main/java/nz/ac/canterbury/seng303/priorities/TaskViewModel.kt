package nz.ac.canterbury.seng303.priorities

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import nz.ac.canterbury.seng303.priorities.database.TaskRepository
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import java.text.SimpleDateFormat
import java.util.*

class TaskViewModel(
    application: Application,
    private val repository: TaskRepository
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks: StateFlow<List<Task>> = _tasks.asStateFlow()

    // Surfaces DB/coroutine errors to the UI layer (one-shot events)
    private val _error = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val error: SharedFlow<String> = _error.asSharedFlow()

    // Timer: Compose-observable map of taskId → startEpochMillis.
    //
    // THREAD-SAFETY CONTRACT
    // ----------------------
    // SnapshotStateMap writes (put / remove / clear) MUST occur on the main thread.
    // The Compose snapshot system applies mutation records at apply() time; calling
    // apply() from a background thread races with the main-thread snapshot and can
    // produce silent state corruption or a SnapshotApplyConflictException crash.
    //
    // READS from background threads are safe (reads are always linearizable in the
    // snapshot system). The ticker coroutine (Dispatchers.Default) reads
    // _activeTimerStartTimes[taskId]; this is intentional and correct.
    private val _activeTimerStartTimes = mutableStateMapOf<Long, Long>()
    val activeTimerStartTimes: SnapshotStateMap<Long, Long> get() = _activeTimerStartTimes

    // Same thread-safety contract as _activeTimerStartTimes above.
    private val _activeTimerPausedState = mutableStateMapOf<Long, Boolean>()
    val activeTimerPausedState: SnapshotStateMap<Long, Boolean> get() = _activeTimerPausedState

    // Timer elapsed milliseconds exposed as StateFlow so the UI never reads SharedPrefs directly.
    private val _timerElapsedMs = MutableStateFlow(0L)
    val timerElapsedMs: StateFlow<Long> = _timerElapsedMs.asStateFlow()

    // Ticks at midnight so composables keyed on dayVersion recompute overdue status without polling.
    private val _dayVersion = MutableStateFlow(0)
    val dayVersion: StateFlow<Int> = _dayVersion.asStateFlow()

    // In-memory mirror of the pause-accounting values written by TimerService to SharedPrefs.
    // Updated on start/pause/resume/restore so the ticker never touches disk.
    //
    // Written on main, read on Dispatchers.Default inside the ticker — @Volatile establishes
    // the happens-before edge.
    @Volatile private var vmPausedDuration: Long = 0L  // total ms spent paused
    @Volatile private var vmPauseStartMs: Long   = 0L  // epoch of current pause, 0 = not paused

    private var tickerJob: Job? = null

    @Volatile private var tickerTaskId: Long = -1L

    private val timerPrefs
        get() = appContext.getSharedPreferences("timer_prefs", Context.MODE_PRIVATE)

    private val timerStoppedReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            when (intent.action) {
                "nz.ac.canterbury.seng303.priorities.TIMER_STOPPED" -> {
                    val taskId = intent.getLongExtra("task_id", -1L)
                    if (taskId != -1L) {
                        _activeTimerStartTimes.remove(taskId)
                        _activeTimerPausedState.remove(taskId)
                        // Only cancel the ticker if it still belongs to this task. If a new timer
                        // started before this broadcast arrived, tickerTaskId will already be the
                        // new task's ID — killing the ticker here would cancel the new timer's
                        // display update loop.
                        if (tickerTaskId == taskId) stopTicker()
                    }
                }
                "nz.ac.canterbury.seng303.priorities.BOOT_RESTORE_COMPLETE" -> {
                    // Re-derive timer maps from SharedPrefs after BootReceiver restores state.
                    _activeTimerStartTimes.clear()
                    _activeTimerPausedState.clear()
                    restoreTimerState()
                }
            }
        }
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, e ->
        e.printStackTrace()
        _error.tryEmit("Something went wrong. Please try again.")
    }

    init {
        viewModelScope.launch {
            repository.tasksFlow
                .catch { e ->
                    e.printStackTrace()
                    _error.tryEmit(appContext.getString(R.string.error_generic))
                }
                .collect { allTasks ->
                    _tasks.value = allTasks.sortedBy { it.getSortScore() }
                }
        }
        restoreTimerState()

        viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                val now = System.currentTimeMillis()
                val nextMidnight = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_MONTH, 1)
                }.timeInMillis
                delay(nextMidnight - now)
                _dayVersion.value++
            }
        }

        val filter = android.content.IntentFilter("nz.ac.canterbury.seng303.priorities.TIMER_STOPPED").also {
            it.addAction("nz.ac.canterbury.seng303.priorities.BOOT_RESTORE_COMPLETE")
        }
        appContext.registerReceiver(timerStoppedReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
    }

    override fun onCleared() {
        super.onCleared()
        try { appContext.unregisterReceiver(timerStoppedReceiver) } catch (_: IllegalArgumentException) {}
    }

    fun addTask(task: Task) {
        viewModelScope.launch(exceptionHandler) {
            val generatedId = repository.insertTask(task)
            if (task.reminderTime != null) {
                ReminderScheduler.schedule(appContext, task.copy(id = generatedId))
                warnIfExactAlarmRevoked()
            }
        }
    }

    fun toggleTaskCompleted(taskId: Long) {
        viewModelScope.launch(exceptionHandler) {
            val task = _tasks.value.find { it.id == taskId } ?: return@launch

            if (task.isCompleted) {
                val updatedTask = task.copy(
                    isCompleted = false,
                    completedAt = null,
                    lastInteractedAt = System.currentTimeMillis()
                )
                repository.updateTask(updatedTask)
                val now = System.currentTimeMillis()
                if (updatedTask.reminderTime != null && updatedTask.reminderTime > now) {
                    ReminderScheduler.schedule(appContext, updatedTask)
                }
            } else {
                if (_activeTimerStartTimes.containsKey(task.id)) stopTimer(task.id)
                ReminderScheduler.cancel(appContext, task.id)
                val now = System.currentTimeMillis()
                // Use a targeted UPDATE that only sets isCompleted/completedAt/lastInteractedAt
                // and leaves timeSpentMinutes untouched. This avoids a TOCTOU race:
                // stopTimer() fires ACTION_STOP asynchronously, and TimerService's
                // addTimeSpentMinutes() atomic increment may arrive after a full
                // updateTask() write — causing the stale in-memory timeSpentMinutes
                // to overwrite the timer's contribution silently.
                repository.completeTask(task.id, now, now)

                if (task.recurrence != null) {
                    createNextRecurrence(task)
                }
            }
        }
    }

    fun toggleSubtaskCompleted(taskId: Long, subtaskId: Long) {
        viewModelScope.launch(exceptionHandler) {
            val task = _tasks.value.find { it.id == taskId } ?: return@launch
            val updatedSubtasks = task.subtasks.map { subtask ->
                if (subtask.id == subtaskId) {
                    subtask.copy(isCompleted = !subtask.isCompleted)
                } else {
                    subtask
                }
            }
            val updatedTask = task.copy(
                subtasks = updatedSubtasks,
                lastInteractedAt = System.currentTimeMillis()
            )
            repository.updateTask(updatedTask)
        }
    }

    fun addSubtask(taskId: Long, subtaskTitle: String) {
        if (subtaskTitle.isBlank()) return
        viewModelScope.launch(exceptionHandler) {
            val task = _tasks.value.find { it.id == taskId } ?: return@launch
            val newSubtask = Subtask(
                // id=0 lets Room assign the ID; a non-zero value risks an AUTOINCREMENT collision.
                id = 0L,
                title = subtaskTitle
            )
            val updatedTask = task.copy(
                subtasks = task.subtasks + newSubtask,
                lastInteractedAt = System.currentTimeMillis()
            )
            repository.updateTask(updatedTask)
        }
    }

    fun deleteSubtask(taskId: Long, subtaskId: Long) {
        viewModelScope.launch(exceptionHandler) {
            val task = _tasks.value.find { it.id == taskId } ?: return@launch
            val updatedTask = task.copy(
                subtasks = task.subtasks.filter { it.id != subtaskId },
                lastInteractedAt = System.currentTimeMillis()
            )
            repository.updateTask(updatedTask)
        }
    }

    private fun restoreTimerState() {
        // Enforce the SnapshotStateMap write-on-main-thread invariant at runtime.
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "restoreTimerState() must be called on the main thread " +
                "(SnapshotStateMap writes require main-thread confinement). " +
                "Current thread: ${Thread.currentThread().name}"
        }

        val taskId    = timerPrefs.getLong("timer_task_id", -1L)
        val startTime = timerPrefs.getLong("timer_start_time", -1L)
        vmPausedDuration = timerPrefs.getLong("timer_paused_duration", 0L)
        vmPauseStartMs   = timerPrefs.getLong("timer_pause_start", 0L)
        val isPaused     = vmPauseStartMs != 0L
        if (taskId != -1L && startTime != -1L) {
            _activeTimerStartTimes[taskId] = startTime
            _activeTimerPausedState[taskId] = isPaused
            val effectiveNow = if (isPaused) vmPauseStartMs else System.currentTimeMillis()
            _timerElapsedMs.value = maxOf(0L, effectiveNow - startTime - vmPausedDuration)
            startTicker(taskId)
        }
    }

    private fun startTicker(taskId: Long) {
        tickerTaskId = taskId
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                val startTime = _activeTimerStartTimes[taskId] ?: break
                val effectiveNow = if (vmPauseStartMs != 0L) vmPauseStartMs
                                   else System.currentTimeMillis()
                _timerElapsedMs.value = maxOf(0L, effectiveNow - startTime - vmPausedDuration)
                delay(1_000L)
            }
        }
    }

    private fun stopTicker() {
        tickerTaskId = -1L
        tickerJob?.cancel()
        tickerJob = null
        _timerElapsedMs.value = 0L
    }

    fun startTimer(taskId: Long, taskTitle: String) {
        if (_activeTimerStartTimes.containsKey(taskId)) return
        viewModelScope.launch(exceptionHandler) {
            // Await any displaced timer's DB write before starting the new session.
            _activeTimerStartTimes.keys.toList()
                .filter { it != taskId }
                .forEach { id -> forceStopTimer(id) }
            val startTime = System.currentTimeMillis()
            vmPausedDuration = 0L
            vmPauseStartMs   = 0L
            _timerElapsedMs.value = 0L
            _activeTimerStartTimes[taskId] = startTime
            _activeTimerPausedState[taskId] = false
            startTicker(taskId)
            timerPrefs.edit()
                .putLong("timer_task_id", taskId)
                .putLong("timer_start_time", startTime)
                .apply()
            // Must use startForegroundService — TimerService.handleStart() calls startForeground() within 5s.
            appContext.startForegroundService(
                Intent(appContext, TimerService::class.java).apply {
                    action = TimerService.ACTION_START
                    putExtra(TimerService.EXTRA_TASK_ID, taskId)
                    putExtra(TimerService.EXTRA_TASK_TITLE, taskTitle)
                }
            )
            val task = _tasks.value.find { it.id == taskId } ?: return@launch
            repository.updateTask(task.copy(lastInteractedAt = System.currentTimeMillis()))
        }
    }

    fun stopTimer(taskId: Long) {
        _activeTimerStartTimes.remove(taskId) ?: return
        _activeTimerPausedState.remove(taskId)
        if (tickerTaskId == taskId) stopTicker()
        appContext.startService(
            Intent(appContext, TimerService::class.java).apply {
                action = TimerService.ACTION_STOP
            }
        )
        cancelTimerNotification(taskId)
    }

    /**
     * Suspend variant of [stopTimer] that awaits the TimerService's DB write before
     * returning. Use this before bulk-delete operations to prevent the delete racing with
     * an in-flight [addTimeSpentMinutes] call and silently losing the timer session's data.
     *
     * A 3-second timeout guards against the completion signal never arriving (e.g., the
     * service was already stopped or the process was killed mid-write). In the timeout case
     * the delete still proceeds — a partial session loss is preferable to a UI hang.
     */
    private suspend fun stopTimerAndWait(taskId: Long) {
        _activeTimerStartTimes.remove(taskId) ?: return
        _activeTimerPausedState.remove(taskId)
        if (tickerTaskId == taskId) stopTicker()
        cancelTimerNotification(taskId)
        val deferred = CompletableDeferred<Unit>()
        TimerService.stopCompletable.set(deferred)
        appContext.startService(
            Intent(appContext, TimerService::class.java).apply {
                action = TimerService.ACTION_STOP
            }
        )
        withTimeoutOrNull(3_000L) { deferred.await() }
    }

    fun pauseTimer(taskId: Long) {
        _activeTimerPausedState[taskId] = true
        vmPauseStartMs = System.currentTimeMillis()
        appContext.startService(
            Intent(appContext, TimerService::class.java).apply {
                action = TimerService.ACTION_PAUSE
            }
        )
    }

    fun resumeTimer(taskId: Long) {
        _activeTimerPausedState[taskId] = false
        if (vmPauseStartMs != 0L) {
            vmPausedDuration += System.currentTimeMillis() - vmPauseStartMs
            vmPauseStartMs = 0L
        }
        appContext.startService(
            Intent(appContext, TimerService::class.java).apply {
                action = TimerService.ACTION_RESUME
            }
        )
    }

    private suspend fun forceStopTimer(taskId: Long) {
        stopTimerAndWait(taskId)
    }

    private fun cancelTimerNotification(@Suppress("UNUSED_PARAMETER") taskId: Long) {
        // TimerService always uses a single fixed NOTIFICATION_ID. Cancelling by
        // TIMER_NOTIF_BASE + taskId would only work when taskId == 1 (10000+1 == 10001),
        // leaving a ghost notification for every other task ID.
        (appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .cancel(TimerService.NOTIFICATION_ID)
    }

    fun updateTask(task: Task) {
        viewModelScope.launch(exceptionHandler) {
            val taskWithInteraction = task.copy(lastInteractedAt = System.currentTimeMillis())
            ReminderScheduler.cancel(appContext, task.id)
            repository.updateTask(taskWithInteraction)
            if (taskWithInteraction.reminderTime != null && !taskWithInteraction.isCompleted) {
                ReminderScheduler.schedule(appContext, taskWithInteraction)
                warnIfExactAlarmRevoked()
            }
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch(exceptionHandler) {
            if (_activeTimerStartTimes.containsKey(taskId)) stopTimer(taskId)
            ReminderScheduler.cancel(appContext, taskId)
            repository.deleteTask(taskId)
        }
    }

    fun clearCompletedTasks() {
        viewModelScope.launch(exceptionHandler) {
            _tasks.value.filter { it.isCompleted && it.reminderTime != null }
                .forEach { ReminderScheduler.cancel(appContext, it.id) }
            repository.clearCompletedTasks()
        }
    }

    fun deleteAllIncompleteTasks() {
        viewModelScope.launch(exceptionHandler) {
            // Await timer DB writes before deleting rows to prevent addTimeSpentMinutes()
            // writing to a deleted row.
            _activeTimerStartTimes.keys.toList().forEach { stopTimerAndWait(it) }
            _tasks.value.filter { !it.isCompleted && it.reminderTime != null }
                .forEach { ReminderScheduler.cancel(appContext, it.id) }
            repository.deleteAllIncompleteTasks()
        }
    }

    fun resetAllData() {
        viewModelScope.launch(exceptionHandler) {
            // Await timer DB writes before deleting rows to prevent addTimeSpentMinutes()
            // writing to a deleted row.
            _activeTimerStartTimes.keys.toList().forEach { stopTimerAndWait(it) }
            _tasks.value.filter { it.reminderTime != null }
                .forEach { ReminderScheduler.cancel(appContext, it.id) }
            appContext.getSharedPreferences("timer_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            appContext.getSharedPreferences("priorities_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            repository.resetAllData()
        }
    }

    private fun warnIfExactAlarmRevoked() {
        if (!ReminderScheduler.hasExactAlarmPermission(appContext)) {
            _error.tryEmit(appContext.getString(R.string.error_alarm_revoked))
        }
    }

    fun getIncompleteTasks(): List<Task> {
        val now = System.currentTimeMillis()
        return _tasks.value.filter { task ->
            !task.isCompleted && shouldShowTask(task, now)
        }
    }

    private fun shouldShowTask(task: Task, now: Long): Boolean {
        return if (task.recurrence != null) {
            task.dueDate != null && task.dueDate <= now
        } else {
            true
        }
    }

    fun getTodaysTasks(): List<Task> {
        val now = System.currentTimeMillis()
        val todayEnd = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        return getIncompleteTasks().filter { task ->
            task.isOverdue() || (task.dueDate != null && task.dueDate <= todayEnd)
        }
    }

    fun getCompletedTasksToday(): Int {
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        return _tasks.value.count { task ->
            task.completedAt != null && task.completedAt >= todayStart
        }
    }

    fun getCurrentStreak(): Int {
        val completedTasks = _tasks.value
            .filter { it.completedAt != null }
            .sortedByDescending { it.completedAt }

        if (completedTasks.isEmpty()) return 0

        val tasksByDay = completedTasks.groupBy { task ->
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = task.completedAt!!
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }

        // Start counting from today. If nothing was completed today, fall back
        // to yesterday so the streak doesn't reset the moment midnight passes.
        val startDate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!tasksByDay.containsKey(startDate.timeInMillis)) {
            startDate.add(Calendar.DAY_OF_MONTH, -1)
        }

        var streak = 0
        while (tasksByDay.containsKey(startDate.timeInMillis)) {
            streak++
            startDate.add(Calendar.DAY_OF_MONTH, -1)
        }

        return streak
    }

    fun getTasksByCategory(category: TaskCategory): List<Task> {
        return getIncompleteTasks().filter { it.category == category }
    }

    fun getOverdueTasks(): List<Task> {
        return getIncompleteTasks().filter { it.isOverdue() }
    }

    fun getMostNeglectedTask(): Task? {
        val oneWeekAgo = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
        return getIncompleteTasks()
            .filter { (it.lastInteractedAt ?: it.createdAt) < oneWeekAgo }
            .minByOrNull { it.lastInteractedAt ?: it.createdAt }
    }

    fun getCompletedTasks(): List<Task> {
        return _tasks.value.filter { it.isCompleted }.sortedByDescending { it.completedAt }
    }

    fun getCompletionStatsByCategory(): Map<TaskCategory, Pair<Int, Int>> {
        return TaskCategory.entries.associateWith { category ->
            val categoryTasks = _tasks.value.filter { it.category == category }
            val completed = categoryTasks.count { it.isCompleted }
            val total = categoryTasks.size
            Pair(completed, total)
        }
    }

    fun getWeeklyCompletionData(): Map<String, Int> {
        // Use Locale.ENGLISH so day-name abbreviations are stable and never
        // collide in locales that share short-form names (e.g. some CJK locales).
        val dayFormat = SimpleDateFormat("EEE", Locale.ENGLISH)
        val result = mutableMapOf<String, Int>()

        // Find this week's Monday at local midnight using Calendar arithmetic
        // (not raw milliseconds) so DST transitions are handled correctly.
        val weekStart = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val mondayTimestamp = weekStart.timeInMillis

        // Build the ordered map using calendar.add so DST days (23h/25h) are correct.
        val dayIterator = weekStart.clone() as Calendar
        for (i in 0..6) {
            result[dayFormat.format(dayIterator.time)] = 0
            dayIterator.add(Calendar.DAY_OF_YEAR, 1)
        }

        val weekEnd = dayIterator.timeInMillis // Monday + 7 days = next Monday

        val taskCal = Calendar.getInstance()
        _tasks.value.filter { it.completedAt != null }.forEach { task ->
            val ts = task.completedAt!!
            if (ts in mondayTimestamp until weekEnd) {
                taskCal.timeInMillis = ts
                val dayName = dayFormat.format(taskCal.time)
                result[dayName] = (result[dayName] ?: 0) + 1
            }
        }

        return result
    }

    fun getTotalTimeSpent(): Int {
        return _tasks.value.sumOf { it.timeSpentMinutes }
    }

    fun getAverageCompletionTime(): Double {
        val completedTasks = _tasks.value.filter { it.isCompleted && it.completedAt != null }
        if (completedTasks.isEmpty()) return 0.0

        val totalDays = completedTasks.sumOf { task ->
            (task.completedAt!! - task.createdAt) / (1000L * 60 * 60 * 24)
        }

        return totalDays.toDouble() / completedTasks.size
    }

    fun generateSmartRecommendations(
        availableMinutes: Int,
        focusCategory: TaskCategory?,
        balanceCategories: Boolean
    ): List<Task> {
        val incompleteTasks = getIncompleteTasks()

        val candidateTasks = if (focusCategory != null) {
            incompleteTasks.filter { it.category == focusCategory }
        } else {
            incompleteTasks
        }

        val scoredTasks = candidateTasks.map { task ->
            var score = 0

            if (task.isOverdue()) score += 1000

            task.getDaysUntilDue()?.let { days ->
                score += when {
                    days <= 0 -> 500
                    days <= 2 -> 300
                    days <= 7 -> 100
                    else -> 0
                }
            }

            score += when (task.getComputedPriority()) {
                Priority.HIGH -> 200
                Priority.MEDIUM -> 100
                Priority.LOW -> 50
            }

            if (task.subtasks.isNotEmpty()) {
                val progress = task.getCompletionPercentage()
                if (progress > 0 && progress < 1) {
                    score += 150
                }
            }

            val estimatedTime = task.estimatedDuration ?: 60
            if (estimatedTime <= availableMinutes) {
                score += 50
            }

            Pair(task, score)
        }.sortedByDescending { it.second }

        val selectedTasks = mutableListOf<Task>()
        var remainingMinutes = availableMinutes
        val categoriesUsed = mutableSetOf<TaskCategory>()

        for ((task, _) in scoredTasks) {
            val taskDuration = task.estimatedDuration ?: 60

            if (balanceCategories) {
                val categoryCount = selectedTasks.count { it.category == task.category }
                val availableCategories = candidateTasks.map { it.category }.toSet().size
                if (categoryCount >= 2 && categoriesUsed.size < availableCategories) {
                    continue
                }
            }

            if (taskDuration <= remainingMinutes) {
                selectedTasks.add(task)
                remainingMinutes -= taskDuration
                categoriesUsed.add(task.category)

                if (selectedTasks.size >= 8) break
            }

            if (remainingMinutes < 30) break
        }

        return selectedTasks
    }

    companion object {
    }

    class Factory(
        private val application: Application,
        private val repository: TaskRepository
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(TaskViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return TaskViewModel(application, repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    private suspend fun createNextRecurrence(completedTask: Task) {
        val recurrence = completedTask.recurrence ?: return
        val oldDueDate = completedTask.dueDate ?: return

        val safeInterval = maxOf(1, recurrence.interval)

        val calendar = Calendar.getInstance().apply { timeInMillis = oldDueDate }
        val originalDayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
        val now = System.currentTimeMillis()
        do {
            when (recurrence.type) {
                RecurrenceType.DAILY   -> calendar.add(Calendar.DAY_OF_MONTH, safeInterval)
                RecurrenceType.WEEKLY  -> calendar.add(Calendar.WEEK_OF_YEAR, safeInterval)
                RecurrenceType.MONTHLY -> {
                    calendar.add(Calendar.MONTH, safeInterval)
                    // Restore the original day of month to prevent drift. Calendar.add(MONTH)
                    // clamps short months (e.g. Jan 31 → Feb 28), so without this correction
                    // subsequent occurrences advance from Feb 28 → Mar 28 instead of Mar 31.
                    calendar.set(Calendar.DAY_OF_MONTH,
                        minOf(originalDayOfMonth, calendar.getActualMaximum(Calendar.DAY_OF_MONTH)))
                }
                RecurrenceType.YEARLY  -> {
                    calendar.add(Calendar.YEAR, safeInterval)
                    // Same fix for yearly: restores Feb 29 in leap years after being clamped
                    // to Feb 28 in the intervening non-leap years.
                    calendar.set(Calendar.DAY_OF_MONTH,
                        minOf(originalDayOfMonth, calendar.getActualMaximum(Calendar.DAY_OF_MONTH)))
                }
            }
        } while (calendar.timeInMillis <= now)

        val nextDueDate = calendar.timeInMillis

        if (recurrence.endDate != null && nextDueDate > recurrence.endDate) {
            return
        }

        // Compute a new reminderTime offset from the next due date by the same delta that
        // existed between the original reminderTime and the original due date. If the resulting
        // time is already in the past (e.g. heavily overdue task with a large negative delta),
        // discard it — a past epoch would schedule an alarm that fires immediately and silently.
        val newReminderTime: Long? = if (
            completedTask.reminderTime != null && completedTask.dueDate != null
        ) {
            val delta = completedTask.reminderTime - completedTask.dueDate
            val candidate = nextDueDate + delta
            if (candidate > System.currentTimeMillis()) candidate else null
        } else null

        val newTask = completedTask.copy(
            id = 0,
            dueDate = nextDueDate,
            isCompleted = false,
            completedAt = null,
            createdAt = System.currentTimeMillis(),
            subtasks = completedTask.subtasks.map { it.copy(id = 0, isCompleted = false) },
            timeSpentMinutes = 0,
            reminderTime = newReminderTime
        )

        val newId = repository.insertTask(newTask)
        if (newTask.reminderTime != null) {
            ReminderScheduler.schedule(appContext, newTask.copy(id = newId))
        }
    }
}
