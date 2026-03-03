package nz.ac.canterbury.seng303.priorities.database

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import nz.ac.canterbury.seng303.priorities.*

class TaskRepository(private val database: TaskDatabase) {
    private val taskDao = database.taskDao()
    private val subtaskDao = database.subtaskDao()
    private val taskWithSubtasksDao = database.taskWithSubtasksDao()

    val tasksFlow: Flow<List<Task>>
        get() = taskWithSubtasksDao.getAllTasksWithSubtasksStream()
            .distinctUntilChanged()   // skip mapping when entities are structurally unchanged
            .map { entities -> entities.map { it.toDomainModel() } }
            .flowOn(Dispatchers.Default) // entity→domain conversion runs off the main thread

    suspend fun getAllTasks(): List<Task> {
        val tasksWithSubtasks = taskWithSubtasksDao.getAllTasksWithSubtasks()
        return tasksWithSubtasks.map { it.toDomainModel() }
    }

    suspend fun getIncompleteTasks(): List<Task> {
        val tasksWithSubtasks = taskWithSubtasksDao.getIncompleteTasksWithSubtasks()
        return tasksWithSubtasks.map { it.toDomainModel() }
    }

    suspend fun insertTask(task: Task): Long {
        var generatedId = 0L
        database.withTransaction {
            val taskEntity = task.toEntity()
            generatedId = taskDao.insertTask(taskEntity)
            val subtaskEntities = task.subtasks.map { subtask ->
                SubtaskEntity(id = 0, taskId = generatedId, title = subtask.title, isCompleted = subtask.isCompleted)
            }
            if (subtaskEntities.isNotEmpty()) {
                subtaskDao.insertSubtasks(subtaskEntities)
            }
        }
        return generatedId
    }

    suspend fun updateTask(task: Task) {
        database.withTransaction {
            val taskEntity = task.toEntity()
            taskDao.updateTask(taskEntity)
            // Replace all subtasks atomically — no data loss if the app crashes mid-update.
            // Use subtask.toEntity() so existing IDs are preserved; subtasks whose id is 0
            // (or UUID-derived values not yet in the DB) receive a fresh AUTOINCREMENT ID.
            subtaskDao.deleteSubtasksForTask(task.id)
            val subtaskEntities = task.subtasks.map { subtask ->
                subtask.toEntity(task.id)
            }
            if (subtaskEntities.isNotEmpty()) {
                subtaskDao.insertSubtasks(subtaskEntities)
            }
        }
    }

    suspend fun deleteTask(taskId: Long) {
        taskDao.deleteTaskById(taskId)
    }

    suspend fun getTaskById(taskId: Long): Task? {
        val taskWithSubtasks = taskWithSubtasksDao.getTaskWithSubtasks(taskId)
        return taskWithSubtasks?.toDomainModel()
    }

    suspend fun getCompletedCountToday(todayStart: Long): Int {
        return taskDao.getCompletedCountToday(todayStart)
    }

    suspend fun getAllCompletedTasks(): List<Task> {
        return taskDao.getAllCompletedTasks().map { taskEntity ->
            val subtasks = subtaskDao.getSubtasksForTask(taskEntity.id)
            taskEntity.toDomainModel(subtasks)
        }
    }

    /**
     * Marks a task complete via a targeted SQL UPDATE that leaves timeSpentMinutes
     * untouched. This prevents a TOCTOU race where updateTask() (which writes the
     * full row from an in-memory snapshot) could overwrite the atomic increment
     * written by TimerService.addTimeSpentMinutes() if both run concurrently.
     */
    suspend fun completeTask(taskId: Long, completedAt: Long, lastInteractedAt: Long) {
        taskDao.markTaskCompleted(taskId, completedAt, lastInteractedAt)
    }

    suspend fun clearCompletedTasks()      = taskDao.deleteCompletedTasks()
    suspend fun deleteAllIncompleteTasks() = taskDao.deleteIncompleteTasks()
    suspend fun resetAllData()             = taskDao.deleteAllTasks()
}

fun Task.toEntity(): TaskEntity {
    return TaskEntity(
        id = id,
        title = title,
        priority = priority.name,
        category = category.name,
        description = description,
        dueDate = dueDate,
        estimatedDuration = estimatedDuration,
        isCompleted = isCompleted,
        createdAt = createdAt,
        completedAt = completedAt,
        recurrenceType = recurrence?.type?.name,
        recurrenceInterval = recurrence?.interval,
        recurrenceEndDate = recurrence?.endDate,
        timeSpentMinutes = timeSpentMinutes,
        reminderTime = reminderTime,
        lastInteractedAt = lastInteractedAt
    )
}

fun TaskEntity.toDomainModel(subtasks: List<SubtaskEntity> = emptyList()): Task {
    return Task(
        id = id,
        title = title,
        priority = runCatching { Priority.valueOf(priority) }.getOrDefault(Priority.MEDIUM),
        category = runCatching { TaskCategory.valueOf(category) }.getOrDefault(TaskCategory.OTHER),
        description = description,
        dueDate = dueDate,
        estimatedDuration = estimatedDuration,
        isCompleted = isCompleted,
        createdAt = createdAt,
        completedAt = completedAt,
        subtasks = subtasks.map { it.toDomainModel() },
        recurrence = recurrenceType?.let { typeStr ->
            runCatching { RecurrenceType.valueOf(typeStr) }.getOrNull()
        }?.let { type ->
            Recurrence(type = type, interval = recurrenceInterval ?: 1, endDate = recurrenceEndDate)
        },
        timeSpentMinutes = timeSpentMinutes,
        reminderTime = reminderTime,
        lastInteractedAt = lastInteractedAt
    )
}

fun Subtask.toEntity(taskId: Long): SubtaskEntity {
    return SubtaskEntity(
        id = id,
        taskId = taskId,
        title = title,
        isCompleted = isCompleted
    )
}

fun SubtaskEntity.toDomainModel(): Subtask {
    return Subtask(
        id = id,
        title = title,
        isCompleted = isCompleted
    )
}

fun TaskWithSubtasks.toDomainModel(): Task {
    return task.toDomainModel(subtasks)
}