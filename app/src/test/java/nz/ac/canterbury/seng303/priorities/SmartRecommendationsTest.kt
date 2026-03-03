package nz.ac.canterbury.seng303.priorities

import org.junit.Assert.*
import org.junit.Test

// ---------------------------------------------------------------------------
// Pure function extracted from TaskViewModel so it can be tested on the JVM
// without any Android or Compose dependencies.
// ---------------------------------------------------------------------------

fun generateSmartRecommendations(
    tasks: List<Task>,
    availableMinutes: Int,
    focusCategory: TaskCategory?,
    balanceCategories: Boolean
): List<Task> {
    val candidateTasks = if (focusCategory != null) {
        tasks.filter { it.category == focusCategory }
    } else {
        tasks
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
            if (progress > 0 && progress < 1) score += 150
        }
        val estimatedTime = task.estimatedDuration ?: 60
        if (estimatedTime <= availableMinutes) score += 50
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
            if (categoryCount >= 2 && categoriesUsed.size < availableCategories) continue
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

private val now: Long get() = System.currentTimeMillis()
private fun daysFromNow(days: Int): Long = now + days.toLong() * 24 * 60 * 60 * 1000L

private fun makeTask(
    id: Long,
    category: TaskCategory = TaskCategory.OTHER,
    priority: Priority = Priority.MEDIUM,
    dueDate: Long? = null,
    estimatedDuration: Int? = null,
    subtasks: List<Subtask> = emptyList(),
    isCompleted: Boolean = false
) = Task(
    id = id,
    title = "Task $id",
    priority = priority,
    category = category,
    dueDate = dueDate,
    estimatedDuration = estimatedDuration,
    subtasks = subtasks,
    isCompleted = isCompleted
)

class SmartRecommendationsTest {

    @Test
    fun `empty task list returns empty result`() {
        val result = generateSmartRecommendations(
            tasks = emptyList(),
            availableMinutes = 120,
            focusCategory = null,
            balanceCategories = false
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `all tasks exceed available time returns empty result`() {
        val tasks = listOf(
            makeTask(1L, estimatedDuration = 90),
            makeTask(2L, estimatedDuration = 120)
        )
        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = 30,
            focusCategory = null,
            balanceCategories = false
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `overdue tasks appear first in result`() {
        val overdueTask = makeTask(1L, dueDate = daysFromNow(-2), estimatedDuration = 30)
        val normalTask = makeTask(2L, estimatedDuration = 30)
        val tasks = listOf(normalTask, overdueTask)   // normal first to ensure sort is exercised

        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = 120,
            focusCategory = null,
            balanceCategories = false
        )

        assertTrue(result.isNotEmpty())
        assertEquals(
            "Overdue task should be first but was: ${result.firstOrNull()?.id}",
            overdueTask.id,
            result.first().id
        )
    }

    @Test
    fun `focusCategory filters to only that category`() {
        val uniTask = makeTask(1L, category = TaskCategory.UNIVERSITY, estimatedDuration = 30)
        val workTask = makeTask(2L, category = TaskCategory.WORK, estimatedDuration = 30)
        val tasks = listOf(uniTask, workTask)

        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = 120,
            focusCategory = TaskCategory.UNIVERSITY,
            balanceCategories = false
        )

        assertTrue(result.all { it.category == TaskCategory.UNIVERSITY })
        assertFalse(result.any { it.category == TaskCategory.WORK })
    }

    @Test
    fun `balanceCategories true limits same category to at most 2 when other categories available`() {
        // 5 WORK tasks and 1 UNIVERSITY task, all equal priority/duration.
        val workTasks = (1L..5L).map {
            makeTask(it, category = TaskCategory.WORK, estimatedDuration = 20)
        }
        val uniTask = makeTask(10L, category = TaskCategory.UNIVERSITY, estimatedDuration = 20)
        val tasks = workTasks + uniTask

        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = 300,
            focusCategory = null,
            balanceCategories = true
        )

        val workCount = result.count { it.category == TaskCategory.WORK }
        assertTrue(
            "Expected at most 2 WORK tasks with balancing enabled but got $workCount",
            workCount <= 2
        )
    }

    @Test
    fun `balanceCategories false allows more than 2 tasks from same category`() {
        val workTasks = (1L..5L).map {
            makeTask(it, category = TaskCategory.WORK, estimatedDuration = 20)
        }
        val result = generateSmartRecommendations(
            tasks = workTasks,
            availableMinutes = 300,
            focusCategory = null,
            balanceCategories = false
        )

        val workCount = result.count { it.category == TaskCategory.WORK }
        assertTrue(
            "Expected more than 2 WORK tasks without balancing but got $workCount",
            workCount > 2
        )
    }

    @Test
    fun `total estimated duration of result does not exceed availableMinutes`() {
        val tasks = (1L..10L).map { makeTask(it, estimatedDuration = 25) }
        val availableMinutes = 100

        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = availableMinutes,
            focusCategory = null,
            balanceCategories = false
        )

        val totalDuration = result.sumOf { it.estimatedDuration ?: 60 }
        assertTrue(
            "Total duration $totalDuration exceeded budget $availableMinutes",
            totalDuration <= availableMinutes
        )
    }

    @Test
    fun `tasks without estimatedDuration default to 60 minutes in budget calculation`() {
        // Two tasks with no duration estimate; budget = 60 → only first fits.
        val tasks = listOf(
            makeTask(1L, priority = Priority.HIGH, estimatedDuration = null),
            makeTask(2L, priority = Priority.LOW, estimatedDuration = null)
        )

        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = 60,
            focusCategory = null,
            balanceCategories = false
        )

        // After selecting the first task (60 min default) remaining is 0, which is < 30,
        // so the loop breaks. At most 1 task should be selected.
        assertTrue(
            "Expected at most 1 task but got ${result.size}",
            result.size <= 1
        )
    }

    @Test
    fun `never returns more than 8 tasks even with large time budget`() {
        val tasks = (1L..20L).map { makeTask(it, estimatedDuration = 10) }

        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = 9999,
            focusCategory = null,
            balanceCategories = false
        )

        assertTrue(
            "Expected at most 8 tasks but got ${result.size}",
            result.size <= 8
        )
    }

    @Test
    fun `task with partial subtask completion scores higher than equivalent task without subtasks`() {
        // Both tasks are identical except one has a partial subtask.
        val partialTask = makeTask(
            id = 1L,
            category = TaskCategory.WORK,
            priority = Priority.MEDIUM,
            estimatedDuration = 30,
            subtasks = listOf(
                Subtask(1L, "Step 1", isCompleted = true),
                Subtask(2L, "Step 2", isCompleted = false)
            )
        )
        val plainTask = makeTask(
            id = 2L,
            category = TaskCategory.HEALTH,
            priority = Priority.MEDIUM,
            estimatedDuration = 30
        )

        val result = generateSmartRecommendations(
            tasks = listOf(plainTask, partialTask),  // plain listed first to force ordering test
            availableMinutes = 120,
            focusCategory = null,
            balanceCategories = false
        )

        assertTrue(result.size >= 2)
        assertEquals(
            "Task with in-progress subtasks should be ranked first but was: ${result.first().id}",
            partialTask.id,
            result.first().id
        )
    }

    @Test
    fun `single category with balanceCategories true still returns tasks`() {
        // If only one category exists, categoriesUsed.size == availableCategories, so the
        // continue guard is never triggered. We must still get results.
        val tasks = (1L..5L).map {
            makeTask(it, category = TaskCategory.WORK, estimatedDuration = 20)
        }

        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = 300,
            focusCategory = null,
            balanceCategories = true
        )

        assertTrue(
            "Expected tasks to be returned when only one category exists, but got ${result.size}",
            result.isNotEmpty()
        )
    }

    @Test
    fun `result contains only tasks from the input list`() {
        val tasks = (1L..6L).map { makeTask(it, estimatedDuration = 30) }
        val inputIds = tasks.map { it.id }.toSet()

        val result = generateSmartRecommendations(
            tasks = tasks,
            availableMinutes = 120,
            focusCategory = null,
            balanceCategories = false
        )

        assertTrue(result.all { it.id in inputIds })
    }
}
