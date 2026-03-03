package nz.ac.canterbury.seng303.priorities

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

/**
 * Unit tests for Task data class methods.
 *
 * TaskCategory has Compose-type fields (ImageVector, Color) that cannot be
 * instantiated on the JVM, so we reference only enum constants by name and
 * never access .icon or .color.
 */
class TaskModelTest {

    private val now: Long get() = System.currentTimeMillis()

    /** Milliseconds for N full calendar days from now (positive = future). */
    private fun daysFromNow(days: Int): Long = now + days.toLong() * 24 * 60 * 60 * 1000L

    private fun baseTask(
        priority: Priority = Priority.MEDIUM,
        dueDate: Long? = null,
        isCompleted: Boolean = false,
        subtasks: List<Subtask> = emptyList(),
        completedAt: Long? = null
    ) = Task(
        id = 1L,
        title = "Test Task",
        priority = priority,
        category = TaskCategory.OTHER,
        dueDate = dueDate,
        isCompleted = isCompleted,
        subtasks = subtasks,
        completedAt = completedAt
    )

    @Test
    fun `getComputedPriority - null dueDate returns manual priority`() {
        assertEquals(Priority.LOW, baseTask(priority = Priority.LOW).getComputedPriority())
        assertEquals(Priority.MEDIUM, baseTask(priority = Priority.MEDIUM).getComputedPriority())
        assertEquals(Priority.HIGH, baseTask(priority = Priority.HIGH).getComputedPriority())
    }

    @Test
    fun `getComputedPriority - overdue task returns HIGH regardless of manual priority`() {
        val task = baseTask(priority = Priority.LOW, dueDate = daysFromNow(-1))
        assertEquals(Priority.HIGH, task.getComputedPriority())
    }

    @Test
    fun `getComputedPriority - due in 1 day returns HIGH`() {
        // Use 20 hours ahead to stay well within the 0..2 day window after integer truncation
        val task = baseTask(priority = Priority.LOW, dueDate = now + 20 * 60 * 60 * 1000L)
        assertEquals(Priority.HIGH, task.getComputedPriority())
    }

    @Test
    fun `getComputedPriority - due in 3 days returns MEDIUM`() {
        val task = baseTask(priority = Priority.LOW, dueDate = daysFromNow(3))
        assertEquals(Priority.MEDIUM, task.getComputedPriority())
    }

    @Test
    fun `getComputedPriority - due in 10 days with LOW manual priority returns LOW`() {
        val task = baseTask(priority = Priority.LOW, dueDate = daysFromNow(10))
        assertEquals(Priority.LOW, task.getComputedPriority())
    }

    @Test
    fun `getComputedPriority - due in 10 days with HIGH manual priority returns HIGH`() {
        val task = baseTask(priority = Priority.HIGH, dueDate = daysFromNow(10))
        assertEquals(Priority.HIGH, task.getComputedPriority())
    }

    @Test
    fun `isOverdue - no dueDate returns false`() {
        assertFalse(baseTask(dueDate = null).isOverdue())
    }

    @Test
    fun `isOverdue - past dueDate and not completed returns true`() {
        assertTrue(baseTask(dueDate = daysFromNow(-1), isCompleted = false).isOverdue())
    }

    @Test
    fun `isOverdue - past dueDate but completed returns false`() {
        assertFalse(baseTask(dueDate = daysFromNow(-1), isCompleted = true).isOverdue())
    }

    @Test
    fun `isOverdue - future dueDate returns false`() {
        assertFalse(baseTask(dueDate = daysFromNow(5)).isOverdue())
    }

    @Test
    fun `getDaysUntilDue - null dueDate returns null`() {
        assertNull(baseTask(dueDate = null).getDaysUntilDue())
    }

    @Test
    fun `getDaysUntilDue - dueDate 3 days ahead returns value in range 2 to 3`() {
        val task = baseTask(dueDate = daysFromNow(3))
        val days = task.getDaysUntilDue()!!
        // Integer truncation means result is either 2 or 3 depending on sub-day timing
        assertTrue("Expected 2 or 3 but was $days", days in 2..3)
    }

    @Test
    fun `getDaysUntilDue - past dueDate returns negative value`() {
        val task = baseTask(dueDate = daysFromNow(-2))
        val days = task.getDaysUntilDue()!!
        assertTrue("Expected negative value but was $days", days < 0)
    }

    @Test
    fun `getDaysUntilDue - dueDate exactly now returns 0`() {
        // A timestamp only milliseconds in the future truncates to 0
        val task = baseTask(dueDate = now + 1000L)
        assertEquals(0, task.getDaysUntilDue())
    }

    @Test
    fun `isDueToday - null dueDate returns false`() {
        assertFalse(baseTask(dueDate = null).isDueToday())
    }

    @Test
    fun `isDueToday - start of today returns true`() {
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertTrue(baseTask(dueDate = startOfDay).isDueToday())
    }

    @Test
    fun `isDueToday - end of today returns true`() {
        val endOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        assertTrue(baseTask(dueDate = endOfDay).isDueToday())
    }

    @Test
    fun `isDueToday - yesterday returns false`() {
        val yesterday = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertFalse(baseTask(dueDate = yesterday).isDueToday())
    }

    @Test
    fun `isDueToday - tomorrow returns false`() {
        val tomorrow = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertFalse(baseTask(dueDate = tomorrow).isDueToday())
    }

    @Test
    fun `getCompletionPercentage - no subtasks and not completed returns 0`() {
        assertEquals(0f, baseTask(isCompleted = false).getCompletionPercentage(), 0.001f)
    }

    @Test
    fun `getCompletionPercentage - no subtasks and completed returns 1`() {
        assertEquals(1f, baseTask(isCompleted = true).getCompletionPercentage(), 0.001f)
    }

    @Test
    fun `getCompletionPercentage - 2 subtasks 1 completed returns 0_5`() {
        val subtasks = listOf(
            Subtask(1L, "A", isCompleted = true),
            Subtask(2L, "B", isCompleted = false)
        )
        assertEquals(0.5f, baseTask(subtasks = subtasks).getCompletionPercentage(), 0.001f)
    }

    @Test
    fun `getCompletionPercentage - all subtasks completed returns 1`() {
        val subtasks = listOf(
            Subtask(1L, "A", isCompleted = true),
            Subtask(2L, "B", isCompleted = true)
        )
        assertEquals(1f, baseTask(subtasks = subtasks).getCompletionPercentage(), 0.001f)
    }

    @Test
    fun `getCompletionPercentage - no subtasks completed returns 0`() {
        val subtasks = listOf(
            Subtask(1L, "A", isCompleted = false),
            Subtask(2L, "B", isCompleted = false)
        )
        assertEquals(0f, baseTask(subtasks = subtasks).getCompletionPercentage(), 0.001f)
    }

    @Test
    fun `areAllSubtasksCompleted - no subtasks returns true`() {
        assertTrue(baseTask().areAllSubtasksCompleted())
    }

    @Test
    fun `areAllSubtasksCompleted - all completed returns true`() {
        val subtasks = listOf(
            Subtask(1L, "A", isCompleted = true),
            Subtask(2L, "B", isCompleted = true)
        )
        assertTrue(baseTask(subtasks = subtasks).areAllSubtasksCompleted())
    }

    @Test
    fun `areAllSubtasksCompleted - some not completed returns false`() {
        val subtasks = listOf(
            Subtask(1L, "A", isCompleted = true),
            Subtask(2L, "B", isCompleted = false)
        )
        assertFalse(baseTask(subtasks = subtasks).areAllSubtasksCompleted())
    }

    @Test
    fun `getSortScore - overdue task scores lower than non-overdue task`() {
        val overdue = baseTask(priority = Priority.HIGH, dueDate = daysFromNow(-1))
        val notOverdue = baseTask(priority = Priority.HIGH, dueDate = daysFromNow(5))
        assertTrue(
            "Overdue score (${overdue.getSortScore()}) should be less than non-overdue score (${notOverdue.getSortScore()})",
            overdue.getSortScore() < notOverdue.getSortScore()
        )
    }

    @Test
    fun `getSortScore - task with no due date gets 5000 penalty relative to task with near due date`() {
        // A task with no due date adds 5000 for missing due date; a task due in 1 day adds ~10.
        val noDate = baseTask(priority = Priority.MEDIUM, dueDate = null)
        val nearDate = baseTask(priority = Priority.MEDIUM, dueDate = daysFromNow(1))
        assertTrue(
            "No-date score (${noDate.getSortScore()}) should be greater than near-date score (${nearDate.getSortScore()})",
            noDate.getSortScore() > nearDate.getSortScore()
        )
    }

    @Test
    fun `getSortScore - HIGH priority task scores lower than LOW priority task`() {
        // Lower score = sorted first = higher priority.
        val high = baseTask(priority = Priority.HIGH, dueDate = null)
        val low = baseTask(priority = Priority.LOW, dueDate = null)
        assertTrue(
            "HIGH priority score (${high.getSortScore()}) should be less than LOW priority score (${low.getSortScore()})",
            high.getSortScore() < low.getSortScore()
        )
    }

    @Test
    fun `getSortScore - MEDIUM priority task scores between HIGH and LOW`() {
        val high = baseTask(priority = Priority.HIGH, dueDate = null)
        val medium = baseTask(priority = Priority.MEDIUM, dueDate = null)
        val low = baseTask(priority = Priority.LOW, dueDate = null)
        assertTrue(high.getSortScore() < medium.getSortScore())
        assertTrue(medium.getSortScore() < low.getSortScore())
    }
}
