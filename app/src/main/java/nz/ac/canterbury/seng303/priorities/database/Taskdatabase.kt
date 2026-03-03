package nz.ac.canterbury.seng303.priorities.database

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val priority: String,
    val category: String,
    val description: String?,
    val dueDate: Long?,
    val estimatedDuration: Int?,
    val isCompleted: Boolean,
    val createdAt: Long,
    val completedAt: Long?,
    val recurrenceType: String?,
    val recurrenceInterval: Int?,
    val recurrenceEndDate: Long?,
    val timeSpentMinutes: Int,
    val reminderTime: Long?,
    val lastInteractedAt: Long?       // null for tasks created before v4
)

@Entity(
    tableName = "subtasks",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId")]
)
data class SubtaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val title: String,
    val isCompleted: Boolean
)

data class TaskWithSubtasks(
    @Embedded val task: TaskEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "taskId"
    )
    val subtasks: List<SubtaskEntity>
)

@Dao
interface TaskDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<TaskEntity>)

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Delete
    suspend fun deleteTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: Long)

    @Query("SELECT * FROM tasks")
    suspend fun getAllTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :taskId")
    suspend fun getTaskById(taskId: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE isCompleted = 0")
    suspend fun getIncompleteTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 1 ORDER BY completedAt DESC")
    suspend fun getCompletedTasks(): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM tasks WHERE completedAt >= :todayStart AND completedAt IS NOT NULL")
    suspend fun getCompletedCountToday(todayStart: Long): Int

    @Query("SELECT * FROM tasks WHERE completedAt IS NOT NULL ORDER BY completedAt DESC")
    suspend fun getAllCompletedTasks(): List<TaskEntity>

    /** Atomically increments timeSpentMinutes without a read-then-write race. */
    @Query("UPDATE tasks SET timeSpentMinutes = timeSpentMinutes + :minutes WHERE id = :id")
    suspend fun addTimeSpentMinutes(id: Long, minutes: Int)

    /**
     * Marks a task complete without touching timeSpentMinutes.
     *
     * Using @Update on the full TaskEntity would overwrite timeSpentMinutes with
     * the stale in-memory value, racing with TimerService.addTimeSpentMinutes which
     * may not have completed yet. This targeted UPDATE only sets the three fields
     * that change on completion, leaving timeSpentMinutes untouched so the atomic
     * timer increment is never lost.
     */
    @Query("UPDATE tasks SET isCompleted = 1, completedAt = :completedAt, lastInteractedAt = :lastInteractedAt WHERE id = :id")
    suspend fun markTaskCompleted(id: Long, completedAt: Long, lastInteractedAt: Long)

    @Query("DELETE FROM tasks WHERE isCompleted = 1")
    suspend fun deleteCompletedTasks()

    @Query("DELETE FROM tasks WHERE isCompleted = 0")
    suspend fun deleteIncompleteTasks()

    @Query("DELETE FROM tasks")
    suspend fun deleteAllTasks()
}

@Dao
interface SubtaskDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtask(subtask: SubtaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtasks(subtasks: List<SubtaskEntity>)

    @Update
    suspend fun updateSubtask(subtask: SubtaskEntity)

    @Delete
    suspend fun deleteSubtask(subtask: SubtaskEntity)

    @Query("DELETE FROM subtasks WHERE id = :subtaskId")
    suspend fun deleteSubtaskById(subtaskId: Long)

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId")
    suspend fun getSubtasksForTask(taskId: Long): List<SubtaskEntity>

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun deleteSubtasksForTask(taskId: Long)
}

@Dao
interface TaskWithSubtasksDao {
    @Transaction
    @Query("SELECT * FROM tasks")
    suspend fun getAllTasksWithSubtasks(): List<TaskWithSubtasks>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :taskId")
    suspend fun getTaskWithSubtasks(taskId: Long): TaskWithSubtasks?

    @Transaction
    @Query("SELECT * FROM tasks WHERE isCompleted = 0")
    suspend fun getIncompleteTasksWithSubtasks(): List<TaskWithSubtasks>

    // @Transaction ensures the task row and its subtask rows are read atomically.
    // Without it, a concurrent delete could yield a TaskWithSubtasks where the task
    // exists but its subtasks were already removed mid-query.
    @Transaction
    @Query("SELECT * FROM tasks")
    fun getAllTasksWithSubtasksStream(): Flow<List<TaskWithSubtasks>>
}

/**
 * Migration from version 1 to version 2.
 *
 * Version 2 introduced the `subtasks` table and added the following columns
 * to the `tasks` table that were not present in version 1:
 *   - recurrenceType     TEXT nullable
 *   - recurrenceInterval INTEGER nullable
 *   - recurrenceEndDate  INTEGER nullable
 *   - timeSpentMinutes   INTEGER not null (default 0)
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE tasks ADD COLUMN recurrenceType TEXT")
        database.execSQL("ALTER TABLE tasks ADD COLUMN recurrenceInterval INTEGER")
        database.execSQL("ALTER TABLE tasks ADD COLUMN recurrenceEndDate INTEGER")
        database.execSQL("ALTER TABLE tasks ADD COLUMN timeSpentMinutes INTEGER NOT NULL DEFAULT 0")

        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS subtasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                taskId INTEGER NOT NULL,
                title TEXT NOT NULL,
                isCompleted INTEGER NOT NULL,
                FOREIGN KEY(taskId) REFERENCES tasks(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        database.execSQL(
            "CREATE INDEX IF NOT EXISTS index_subtasks_taskId ON subtasks(taskId)"
        )
    }
}

/**
 * Migration from version 2 to version 3.
 *
 * Adds the `reminderTime` column (nullable INTEGER) to `tasks`.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE tasks ADD COLUMN reminderTime INTEGER")
    }
}

/**
 * Migration from version 3 to version 4.
 *
 * Adds the `lastInteractedAt` column (nullable INTEGER) to `tasks`.
 * Existing rows receive NULL, which the app treats as falling back to `createdAt`
 * for neglect calculations — preserving backward-compatible behaviour.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE tasks ADD COLUMN lastInteractedAt INTEGER")
    }
}

@Database(
    entities = [TaskEntity::class, SubtaskEntity::class],
    version = 4,
    exportSchema = true
)
abstract class TaskDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun subtaskDao(): SubtaskDao
    abstract fun taskWithSubtasksDao(): TaskWithSubtasksDao

    companion object {
        @Volatile
        private var INSTANCE: TaskDatabase? = null

        fun getDatabase(context: android.content.Context): TaskDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TaskDatabase::class.java,
                    "task_database"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
                INSTANCE = instance
                instance
            }
        }
    }
}