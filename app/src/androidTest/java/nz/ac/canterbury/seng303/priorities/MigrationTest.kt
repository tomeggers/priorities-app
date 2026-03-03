package nz.ac.canterbury.seng303.priorities

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import nz.ac.canterbury.seng303.priorities.database.MIGRATION_1_2
import nz.ac.canterbury.seng303.priorities.database.MIGRATION_2_3
import nz.ac.canterbury.seng303.priorities.database.MIGRATION_3_4
import nz.ac.canterbury.seng303.priorities.database.TaskDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * Verifies that every Room migration correctly transforms the schema and preserves
 * existing data. MigrationTestHelper reads the exported schema JSON files from
 * the assets folder (configured via ksp { arg("room.schemaLocation", ...) }).
 *
 * Run with: ./gradlew connectedAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    companion object {
        private const val TEST_DB = "migration-test"
    }

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        TaskDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    // -------------------------------------------------------------------------
    // Individual migration steps
    // -------------------------------------------------------------------------

    @Test
    @Throws(IOException::class)
    fun migrate1To2() {
        // Create v1 DB and seed a row with the columns that existed in v1.
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                """INSERT INTO tasks
                   (title, priority, category, description, dueDate, estimatedDuration,
                    isCompleted, createdAt, completedAt)
                   VALUES ('Test task', 'MEDIUM', 'WORK', NULL, NULL, NULL, 0, 1000, NULL)"""
            )
        }

        // Apply migration and validate schema.
        helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2).use { db ->
            // New columns must exist with their default values.
            val cursor = db.query("SELECT timeSpentMinutes, recurrenceType FROM tasks WHERE title='Test task'")
            assert(cursor.moveToFirst()) { "Seeded row not found after migration 1→2" }
            assertEquals("timeSpentMinutes default should be 0", 0, cursor.getInt(0))
            assertNull("recurrenceType default should be NULL", cursor.getString(1))
            cursor.close()

            // Subtasks table must have been created.
            val tableCheck = db.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='subtasks'"
            )
            assert(tableCheck.moveToFirst()) { "subtasks table not created in migration 1→2" }
            tableCheck.close()
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate2To3() {
        helper.createDatabase(TEST_DB, 2).use { db ->
            db.execSQL(
                """INSERT INTO tasks
                   (title, priority, category, description, dueDate, estimatedDuration,
                    isCompleted, createdAt, completedAt,
                    recurrenceType, recurrenceInterval, recurrenceEndDate, timeSpentMinutes)
                   VALUES ('Test task', 'HIGH', 'PERSONAL', NULL, NULL, NULL, 0, 2000, NULL,
                           NULL, NULL, NULL, 0)"""
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3).use { db ->
            val cursor = db.query("SELECT reminderTime FROM tasks WHERE title='Test task'")
            assert(cursor.moveToFirst()) { "Seeded row not found after migration 2→3" }
            // reminderTime is nullable INTEGER; existing rows must default to NULL.
            assertNull("reminderTime default should be NULL", cursor.getString(0))
            cursor.close()
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrate3To4() {
        helper.createDatabase(TEST_DB, 3).use { db ->
            db.execSQL(
                """INSERT INTO tasks
                   (title, priority, category, description, dueDate, estimatedDuration,
                    isCompleted, createdAt, completedAt,
                    recurrenceType, recurrenceInterval, recurrenceEndDate,
                    timeSpentMinutes, reminderTime)
                   VALUES ('Test task', 'LOW', 'OTHER', NULL, NULL, NULL, 0, 3000, NULL,
                           NULL, NULL, NULL, 5, NULL)"""
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 4, true, MIGRATION_3_4).use { db ->
            val cursor = db.query("SELECT lastInteractedAt FROM tasks WHERE title='Test task'")
            assert(cursor.moveToFirst()) { "Seeded row not found after migration 3→4" }
            // lastInteractedAt is nullable; existing rows receive NULL (falls back to createdAt).
            assertNull("lastInteractedAt default should be NULL", cursor.getString(0))
            cursor.close()
        }
    }

    // -------------------------------------------------------------------------
    // Full chain: v1 → v4 in one pass
    // -------------------------------------------------------------------------

    @Test
    @Throws(IOException::class)
    fun migrateFullChain1To4() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                """INSERT INTO tasks
                   (title, priority, category, description, dueDate, estimatedDuration,
                    isCompleted, createdAt, completedAt)
                   VALUES ('Chained task', 'MEDIUM', 'HEALTH', 'desc', 9999, 30, 0, 500, NULL)"""
            )
        }

        helper.runMigrationsAndValidate(
            TEST_DB, 4, true,
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4
        ).use { db ->
            val cursor = db.query(
                """SELECT timeSpentMinutes, recurrenceType, reminderTime, lastInteractedAt
                   FROM tasks WHERE title='Chained task'"""
            )
            assert(cursor.moveToFirst()) { "Seeded row not found after full chain migration" }
            assertEquals("timeSpentMinutes", 0, cursor.getInt(0))
            assertNull("recurrenceType",    cursor.getString(1))
            assertNull("reminderTime",      cursor.getString(2))
            assertNull("lastInteractedAt",  cursor.getString(3))
            cursor.close()
        }
    }
}
