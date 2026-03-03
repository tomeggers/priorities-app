package nz.ac.canterbury.seng303.priorities

import org.junit.Assert.*
import org.junit.Test

// ---------------------------------------------------------------------------
// Pure functions extracted from TaskViewModel so they can be tested on the JVM.
// ---------------------------------------------------------------------------

/** Mirror of TaskViewModel.shouldShowTask() */
fun shouldShowTask(task: Task, now: Long): Boolean {
    return if (task.recurrence != null) {
        task.dueDate != null && task.dueDate <= now
    } else {
        true
    }
}

/** Mirror of TaskViewModel.getIncompleteTasks() */
fun getIncompleteTasks(tasks: List<Task>, now: Long = System.currentTimeMillis()): List<Task> {
    return tasks.filter { task ->
        !task.isCompleted && shouldShowTask(task, now)
    }
}

private val now: Long get() = System.currentTimeMillis()
private fun msFromNow(ms: Long) = now + ms
private fun msAgo(ms: Long) = now - ms

private val dailyRecurrence = Recurrence(type = RecurrenceType.DAILY, interval = 1)

private fun baseTask(
    id: Long = 1L,
    isCompleted: Boolean = false,
    dueDate: Long? = null,
    recurrence: Recurrence? = null
) = Task(
    id = id,
    title = "Task $id",
    priority = Priority.MEDIUM,
    category = TaskCategory.OTHER,
    isCompleted = isCompleted,
    dueDate = dueDate,
    recurrence = recurrence
)

class TaskVisibilityTest {

    @Test
    fun `non-recurring task with no due date is always visible`() {
        val task = baseTask(dueDate = null, recurrence = null)
        assertTrue(shouldShowTask(task, now))
    }

    @Test
    fun `non-recurring task with past due date is visible`() {
        val task = baseTask(dueDate = msAgo(86_400_000L), recurrence = null)
        assertTrue(shouldShowTask(task, now))
    }

    @Test
    fun `non-recurring task with future due date is visible`() {
        val task = baseTask(dueDate = msFromNow(86_400_000L), recurrence = null)
        assertTrue(shouldShowTask(task, now))
    }

    @Test
    fun `recurring task with null dueDate is never visible`() {
        val task = baseTask(dueDate = null, recurrence = dailyRecurrence)
        assertFalse(shouldShowTask(task, now))
    }

    @Test
    fun `recurring task whose dueDate is in the past is visible`() {
        val task = baseTask(dueDate = msAgo(1_000L), recurrence = dailyRecurrence)
        assertTrue(shouldShowTask(task, now))
    }

    @Test
    fun `recurring task whose dueDate equals now is visible`() {
        val fixedNow = System.currentTimeMillis()
        val task = baseTask(dueDate = fixedNow, recurrence = dailyRecurrence)
        assertTrue(shouldShowTask(task, fixedNow))
    }

    @Test
    fun `recurring task whose dueDate is in the future is not visible`() {
        val task = baseTask(dueDate = msFromNow(3_600_000L), recurrence = dailyRecurrence)
        assertFalse(shouldShowTask(task, now))
    }

    @Test
    fun `completed tasks are excluded regardless of recurrence`() {
        val tasks = listOf(
            baseTask(id = 1L, isCompleted = true, dueDate = msAgo(1_000L)),
            baseTask(id = 2L, isCompleted = true, recurrence = dailyRecurrence, dueDate = msAgo(1_000L))
        )
        assertTrue(getIncompleteTasks(tasks).isEmpty())
    }

    @Test
    fun `mix of visible and hidden recurring tasks filtered correctly`() {
        val pastDue   = baseTask(id = 1L, dueDate = msAgo(1_000L), recurrence = dailyRecurrence)
        val futureDue = baseTask(id = 2L, dueDate = msFromNow(3_600_000L), recurrence = dailyRecurrence)
        val noDate    = baseTask(id = 3L, dueDate = null, recurrence = dailyRecurrence)
        val nonRecurring = baseTask(id = 4L, dueDate = null, recurrence = null)

        val result = getIncompleteTasks(listOf(pastDue, futureDue, noDate, nonRecurring))

        val ids = result.map { it.id }
        assertIn("Past-due recurring task should be visible", 1L, ids)
        assertNotIn("Future-due recurring task should be hidden", 2L, ids)
        assertNotIn("No-date recurring task should be hidden", 3L, ids)
        assertIn("Non-recurring task always visible", 4L, ids)
    }

    @Test
    fun `empty task list returns empty result`() {
        assertTrue(getIncompleteTasks(emptyList()).isEmpty())
    }

    @Test
    fun `weekly recurring task due exactly one minute ago is visible`() {
        val weeklyRec = Recurrence(type = RecurrenceType.WEEKLY, interval = 1)
        val task = baseTask(dueDate = msAgo(60_000L), recurrence = weeklyRec)
        assertTrue(shouldShowTask(task, now))
    }

    @Test
    fun `monthly recurring task due in the future is not visible`() {
        val monthlyRec = Recurrence(type = RecurrenceType.MONTHLY, interval = 1)
        val task = baseTask(dueDate = msFromNow(60_000L), recurrence = monthlyRec)
        assertFalse(shouldShowTask(task, now))
    }

    private fun assertIn(message: String, id: Long, ids: List<Long>) {
        assertTrue("$message — expected $id in $ids", id in ids)
    }

    private fun assertNotIn(message: String, id: Long, ids: List<Long>) {
        assertFalse("$message — expected $id NOT in $ids", id in ids)
    }
}
