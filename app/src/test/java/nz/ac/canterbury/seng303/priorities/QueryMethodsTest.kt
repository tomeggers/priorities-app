package nz.ac.canterbury.seng303.priorities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

private fun nowMs() = System.currentTimeMillis()

private fun daysAgoMs(days: Int): Long =
    nowMs() - days.toLong() * 24 * 60 * 60 * 1000L

private fun daysFromNowMs(days: Int): Long =
    nowMs() + days.toLong() * 24 * 60 * 60 * 1000L

private fun todayStartMs(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun todayEndMs(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

private fun task(
    id: Long = 1L,
    isCompleted: Boolean = false,
    dueDate: Long? = null,
    completedAt: Long? = null,
    createdAt: Long = nowMs(),
    lastInteractedAt: Long? = null
) = Task(
    id              = id,
    title           = "Task $id",
    priority        = Priority.MEDIUM,
    category        = TaskCategory.WORK,
    isCompleted     = isCompleted,
    dueDate         = dueDate,
    createdAt       = createdAt,
    completedAt     = completedAt,
    lastInteractedAt = lastInteractedAt
)

/** Mirror of TaskViewModel.getMostNeglectedTask() */
private fun getMostNeglectedTask(incompleteTasks: List<Task>): Task? {
    val oneWeekAgo = nowMs() - (7L * 24 * 60 * 60 * 1000)
    return incompleteTasks
        .filter { (it.lastInteractedAt ?: it.createdAt) < oneWeekAgo }
        .minByOrNull { it.lastInteractedAt ?: it.createdAt }
}

/** Mirror of TaskViewModel.getTodaysTasks() — receives only incompleteTasks */
private fun getTodaysTasks(incompleteTasks: List<Task>): List<Task> {
    val todayEnd = todayEndMs()
    return incompleteTasks.filter { task ->
        task.isOverdue() || (task.dueDate != null && task.dueDate <= todayEnd)
    }
}

/** Mirror of TaskViewModel.getCompletedTasksToday() — receives all tasks */
private fun getCompletedTasksToday(allTasks: List<Task>): Int {
    val todayStart = todayStartMs()
    return allTasks.count { task ->
        task.completedAt != null && task.completedAt >= todayStart
    }
}

/** Mirror of the ID-truncation used in ReminderScheduler and TaskViewModel */
private fun truncateId(taskId: Long): Int =
    (taskId and Int.MAX_VALUE.toLong()).toInt()

class GetMostNeglectedTaskTest {

    @Test
    fun `empty list returns null`() {
        assertNull(getMostNeglectedTask(emptyList()))
    }

    @Test
    fun `all tasks interacted with recently returns null`() {
        val tasks = listOf(
            task(id = 1L, lastInteractedAt = daysAgoMs(3)),
            task(id = 2L, lastInteractedAt = daysAgoMs(6))
        )
        assertNull(getMostNeglectedTask(tasks))
    }

    @Test
    fun `task interacted with more than 7 days ago is returned`() {
        val t = task(id = 1L, lastInteractedAt = daysAgoMs(7) - 1)
        assertEquals(t, getMostNeglectedTask(listOf(t)))
    }

    @Test
    fun `task interacted with exactly 7 days ago is NOT returned (strict boundary)`() {
        val t = task(id = 1L, lastInteractedAt = daysAgoMs(7))
        assertNull(getMostNeglectedTask(listOf(t)))
    }

    @Test
    fun `null lastInteractedAt falls back to createdAt`() {
        val old = task(id = 1L, createdAt = daysAgoMs(10), lastInteractedAt = null)
        assertEquals(old, getMostNeglectedTask(listOf(old)))
    }

    @Test
    fun `null lastInteractedAt with recent createdAt is excluded`() {
        val recent = task(id = 1L, createdAt = daysAgoMs(3), lastInteractedAt = null)
        assertNull(getMostNeglectedTask(listOf(recent)))
    }

    @Test
    fun `returns the oldest neglected task when multiple qualify`() {
        val older  = task(id = 1L, lastInteractedAt = daysAgoMs(20))
        val newer  = task(id = 2L, lastInteractedAt = daysAgoMs(10))
        assertEquals(older, getMostNeglectedTask(listOf(older, newer)))
    }
}

class GetTodaysTasksTest {

    @Test
    fun `task with no due date is not included`() {
        val t = task(id = 1L, dueDate = null)
        assertEquals(emptyList<Task>(), getTodaysTasks(listOf(t)))
    }

    @Test
    fun `overdue task (yesterday) is included`() {
        val t = task(id = 1L, dueDate = daysAgoMs(1))
        assertEquals(listOf(t), getTodaysTasks(listOf(t)))
    }

    @Test
    fun `task due at start of today is included`() {
        val t = task(id = 1L, dueDate = todayStartMs())
        assertEquals(listOf(t), getTodaysTasks(listOf(t)))
    }

    @Test
    fun `task due at end of today is included`() {
        val t = task(id = 1L, dueDate = todayEndMs())
        assertEquals(listOf(t), getTodaysTasks(listOf(t)))
    }

    @Test
    fun `task due tomorrow is not included`() {
        val t = task(id = 1L, dueDate = daysFromNowMs(1))
        assertEquals(emptyList<Task>(), getTodaysTasks(listOf(t)))
    }

    @Test
    fun `multiple tasks — only today and overdue included`() {
        val overdue  = task(id = 1L, dueDate = daysAgoMs(2))
        val today    = task(id = 2L, dueDate = todayStartMs() + 3600_000L)
        val tomorrow = task(id = 3L, dueDate = daysFromNowMs(1))
        val noDue    = task(id = 4L, dueDate = null)
        val result   = getTodaysTasks(listOf(overdue, today, tomorrow, noDue))
        assertEquals(listOf(overdue, today), result)
    }
}

class GetCompletedTodayTest {

    @Test
    fun `task completed at todayStart is counted (inclusive)`() {
        val t = task(id = 1L, isCompleted = true, completedAt = todayStartMs())
        assertEquals(1, getCompletedTasksToday(listOf(t)))
    }

    @Test
    fun `task completed 1ms before todayStart is not counted`() {
        val t = task(id = 1L, isCompleted = true, completedAt = todayStartMs() - 1)
        assertEquals(0, getCompletedTasksToday(listOf(t)))
    }

    @Test
    fun `task with null completedAt is not counted`() {
        val t = task(id = 1L, isCompleted = false, completedAt = null)
        assertEquals(0, getCompletedTasksToday(listOf(t)))
    }

    @Test
    fun `multiple tasks completed today are all counted`() {
        val tasks = listOf(
            task(id = 1L, isCompleted = true, completedAt = todayStartMs()),
            task(id = 2L, isCompleted = true, completedAt = todayStartMs() + 3_600_000L),
            task(id = 3L, isCompleted = true, completedAt = todayEndMs())
        )
        assertEquals(3, getCompletedTasksToday(tasks))
    }

    @Test
    fun `task completed yesterday is not counted`() {
        val t = task(id = 1L, isCompleted = true, completedAt = todayStartMs() - 1)
        assertEquals(0, getCompletedTasksToday(listOf(t)))
    }

    @Test
    fun `mix of today and yesterday — only today counted`() {
        val today     = task(id = 1L, isCompleted = true, completedAt = todayStartMs() + 1000L)
        val yesterday = task(id = 2L, isCompleted = true, completedAt = todayStartMs() - 1L)
        val noDate    = task(id = 3L, completedAt = null)
        assertEquals(1, getCompletedTasksToday(listOf(today, yesterday, noDate)))
    }
}

class ReminderIdTruncationTest {

    @Test
    fun `taskId 1 returns 1`() {
        assertEquals(1, truncateId(1L))
    }

    @Test
    fun `taskId Int MAX_VALUE returns Int MAX_VALUE`() {
        assertEquals(Int.MAX_VALUE, truncateId(Int.MAX_VALUE.toLong()))
    }

    @Test
    fun `taskId Int MAX_VALUE + 1 wraps to 0 (high bit masked off)`() {
        assertEquals(0, truncateId(Int.MAX_VALUE.toLong() + 1L))
    }

    @Test
    fun `taskId Long MAX_VALUE masks to Int MAX_VALUE`() {
        // Long.MAX_VALUE = 0x7FFFFFFFFFFFFFFF; Int.MAX_VALUE mask = 0x7FFFFFFF
        val expected = (Long.MAX_VALUE and Int.MAX_VALUE.toLong()).toInt()
        assertEquals(expected, truncateId(Long.MAX_VALUE))
    }

    @Test
    fun `negative taskId never produces a negative result`() {
        val result = truncateId(-1L)
        assert(result >= 0) { "Expected non-negative but got $result" }
    }

    @Test
    fun `taskId 0 returns 0`() {
        assertEquals(0, truncateId(0L))
    }
}
