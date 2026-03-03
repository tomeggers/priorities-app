package nz.ac.canterbury.seng303.priorities

import java.util.Calendar

data class Task(
    val id: Long,
    val title: String,
    val priority: Priority,
    val category: TaskCategory,
    val description: String? = null,
    val dueDate: Long? = null,
    val estimatedDuration: Int? = null, // In minutes
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val subtasks: List<Subtask> = emptyList(),
    val recurrence: Recurrence? = null,
    val timeSpentMinutes: Int = 0,
    val reminderTime: Long? = null, // Epoch ms when to fire the reminder notification
    val lastInteractedAt: Long? = null // Epoch ms of the most recent user interaction
) {
    fun getComputedPriority(): Priority {
        if (dueDate == null) return priority

        val daysUntilDue = ((dueDate - System.currentTimeMillis()) / (1000L * 60 * 60 * 24)).toInt()

        return when {
            daysUntilDue < 0 -> Priority.HIGH
            daysUntilDue <= 2 -> Priority.HIGH
            daysUntilDue <= 7 -> Priority.MEDIUM
            else -> priority
        }
    }

    fun isOverdue(): Boolean {
        return dueDate != null && dueDate < System.currentTimeMillis() && !isCompleted
    }

    fun getDaysUntilDue(): Int? {
        if (dueDate == null) return null
        return ((dueDate - System.currentTimeMillis()) / (1000L * 60 * 60 * 24)).toInt()
    }

    /**
     * Returns true if [dueDate] falls within today's calendar day (midnight to 23:59:59.999).
     * Uses start-of-day / end-of-day boundaries so the check is not broken by tasks that
     * straddle midnight or by the integer truncation in [getDaysUntilDue].
     */
    fun isDueToday(): Boolean {
        if (dueDate == null) return false
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        return dueDate in startOfDay..endOfDay
    }

    fun getCompletionPercentage(): Float {
        if (subtasks.isEmpty()) return if (isCompleted) 1f else 0f
        val completedSubtasks = subtasks.count { it.isCompleted }
        return completedSubtasks.toFloat() / subtasks.size
    }

    fun areAllSubtasksCompleted(): Boolean {
        if (subtasks.isEmpty()) return true
        return subtasks.all { it.isCompleted }
    }

    fun getSortScore(): Int {
        var score = 0

        if (isOverdue()) score -= 10000

        score += when (getComputedPriority()) {
            Priority.HIGH -> 0
            Priority.MEDIUM -> 1000
            Priority.LOW -> 2000
        }

        getDaysUntilDue()?.let { days ->
            score += days * 10
        } ?: run {
            score += 5000
        }

        return score
    }
}

data class Subtask(
    val id: Long,
    val title: String,
    val isCompleted: Boolean = false
)

data class Recurrence(
    val type: RecurrenceType,
    val interval: Int = 1, // e.g., every 2 days, every 3 weeks
    val endDate: Long? = null // When to stop recurring
)

enum class RecurrenceType {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY
}
