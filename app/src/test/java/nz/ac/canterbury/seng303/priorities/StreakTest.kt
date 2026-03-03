package nz.ac.canterbury.seng303.priorities

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

// ---------------------------------------------------------------------------
// Pure function extracted from TaskViewModel so it can be tested on the JVM.
// ---------------------------------------------------------------------------

fun getCurrentStreak(tasks: List<Task>): Int {
    val completedTasks = tasks.filter { it.completedAt != null }.sortedByDescending { it.completedAt }
    if (completedTasks.isEmpty()) return 0

    var streak = 0
    var currentDate = Calendar.getInstance()
    currentDate.set(Calendar.HOUR_OF_DAY, 0)
    currentDate.set(Calendar.MINUTE, 0)
    currentDate.set(Calendar.SECOND, 0)
    currentDate.set(Calendar.MILLISECOND, 0)

    val tasksByDay = completedTasks.groupBy { task ->
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = task.completedAt!!
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        calendar.timeInMillis
    }

    // Grace period: if today has no completed tasks, fall back to yesterday so
    // the streak doesn't reset the moment midnight passes.
    if (!tasksByDay.containsKey(currentDate.timeInMillis)) {
        currentDate.add(Calendar.DAY_OF_MONTH, -1)
    }

    while (tasksByDay.containsKey(currentDate.timeInMillis)) {
        streak++
        currentDate.add(Calendar.DAY_OF_MONTH, -1)
    }

    return streak
}

/** Returns the start-of-day timestamp (midnight) for today minus [daysAgo] days. */
private fun startOfDayMillis(daysAgo: Int = 0): Long {
    return Calendar.getInstance().apply {
        add(Calendar.DAY_OF_MONTH, -daysAgo)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

/** Returns a noon timestamp for today minus [daysAgo] days (safely within the day). */
private fun noonMillis(daysAgo: Int = 0): Long {
    return Calendar.getInstance().apply {
        add(Calendar.DAY_OF_MONTH, -daysAgo)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun completedTask(id: Long, completedAt: Long) = Task(
    id = id,
    title = "Task $id",
    priority = Priority.MEDIUM,
    category = TaskCategory.OTHER,
    isCompleted = true,
    completedAt = completedAt
)

class StreakTest {

    @Test
    fun `no completed tasks returns streak of 0`() {
        val tasks = listOf(
            Task(
                id = 1L,
                title = "Incomplete",
                priority = Priority.LOW,
                category = TaskCategory.OTHER,
                isCompleted = false,
                completedAt = null
            )
        )
        assertEquals(0, getCurrentStreak(tasks))
    }

    @Test
    fun `empty task list returns streak of 0`() {
        assertEquals(0, getCurrentStreak(emptyList()))
    }

    @Test
    fun `one task completed today returns streak of 1`() {
        val tasks = listOf(completedTask(1L, noonMillis(daysAgo = 0)))
        assertEquals(1, getCurrentStreak(tasks))
    }

    @Test
    fun `tasks completed today and yesterday returns streak of 2`() {
        val tasks = listOf(
            completedTask(1L, noonMillis(daysAgo = 0)),
            completedTask(2L, noonMillis(daysAgo = 1))
        )
        assertEquals(2, getCurrentStreak(tasks))
    }

    @Test
    fun `tasks completed today, yesterday, and two days ago returns streak of 3`() {
        val tasks = listOf(
            completedTask(1L, noonMillis(daysAgo = 0)),
            completedTask(2L, noonMillis(daysAgo = 1)),
            completedTask(3L, noonMillis(daysAgo = 2))
        )
        assertEquals(3, getCurrentStreak(tasks))
    }

    @Test
    fun `gap in streak - tasks today and two days ago but not yesterday returns streak of 1`() {
        val tasks = listOf(
            completedTask(1L, noonMillis(daysAgo = 0)),
            completedTask(2L, noonMillis(daysAgo = 2))  // skips yesterday
        )
        assertEquals(1, getCurrentStreak(tasks))
    }

    @Test
    fun `tasks completed only yesterday returns streak of 1 via grace period`() {
        // Today has no tasks → grace period falls back to yesterday → streak = 1.
        val tasks = listOf(completedTask(1L, noonMillis(daysAgo = 1)))
        assertEquals(1, getCurrentStreak(tasks))
    }

    @Test
    fun `tasks only from last week with no entry today or yesterday returns streak of 0`() {
        val tasks = listOf(
            completedTask(1L, noonMillis(daysAgo = 7)),
            completedTask(2L, noonMillis(daysAgo = 8))
        )
        // Grace period falls back to yesterday; yesterday also has no task, so streak = 0.
        assertEquals(0, getCurrentStreak(tasks))
    }

    @Test
    fun `multiple tasks on same day count as only one day in streak`() {
        val tasks = listOf(
            completedTask(1L, noonMillis(daysAgo = 0)),
            completedTask(2L, startOfDayMillis(daysAgo = 0) + 3600_000L), // 1 AM today
            completedTask(3L, startOfDayMillis(daysAgo = 0) + 7200_000L)  // 2 AM today
        )
        assertEquals(1, getCurrentStreak(tasks))
    }

    @Test
    fun `multiple tasks on consecutive days with multiple per day counts correctly`() {
        val tasks = listOf(
            completedTask(1L, noonMillis(daysAgo = 0)),
            completedTask(2L, startOfDayMillis(daysAgo = 0) + 3600_000L),
            completedTask(3L, noonMillis(daysAgo = 1)),
            completedTask(4L, startOfDayMillis(daysAgo = 1) + 3600_000L)
        )
        assertEquals(2, getCurrentStreak(tasks))
    }

    @Test
    fun `streak continues through many consecutive days`() {
        val tasks = (0..6).map { completedTask(it.toLong(), noonMillis(daysAgo = it)) }
        assertEquals(7, getCurrentStreak(tasks))
    }

    @Test
    fun `task with null completedAt is ignored in streak calculation`() {
        // One task completed today, one with null completedAt (should be ignored).
        val tasks = listOf(
            completedTask(1L, noonMillis(daysAgo = 0)),
            Task(
                id = 2L,
                title = "No completedAt",
                priority = Priority.LOW,
                category = TaskCategory.OTHER,
                isCompleted = true,
                completedAt = null
            )
        )
        assertEquals(1, getCurrentStreak(tasks))
    }
}
