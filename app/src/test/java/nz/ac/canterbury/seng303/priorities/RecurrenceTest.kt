package nz.ac.canterbury.seng303.priorities

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

// ---------------------------------------------------------------------------
// Pure functions extracted from TaskViewModel.createNextRecurrence()
// so they can be tested on the JVM without Android or Room dependencies.
// ---------------------------------------------------------------------------

/**
 * Mirror of the date-advancement do-while loop in createNextRecurrence().
 *
 * Advances [oldDueDate] by [recurrence].interval units until the result is
 * strictly greater than [now].  Matches the production behaviour exactly,
 * including the clamp of zero/negative intervals to 1.
 */
fun computeNextDueDate(oldDueDate: Long, recurrence: Recurrence, now: Long): Long {
    val safeInterval = maxOf(1, recurrence.interval)
    val calendar = Calendar.getInstance().apply { timeInMillis = oldDueDate }
    val originalDayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
    do {
        when (recurrence.type) {
            RecurrenceType.DAILY   -> calendar.add(Calendar.DAY_OF_MONTH, safeInterval)
            RecurrenceType.WEEKLY  -> calendar.add(Calendar.WEEK_OF_YEAR, safeInterval)
            RecurrenceType.MONTHLY -> {
                calendar.add(Calendar.MONTH, safeInterval)
                calendar.set(Calendar.DAY_OF_MONTH,
                    minOf(originalDayOfMonth, calendar.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            RecurrenceType.YEARLY  -> {
                calendar.add(Calendar.YEAR, safeInterval)
                calendar.set(Calendar.DAY_OF_MONTH,
                    minOf(originalDayOfMonth, calendar.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
        }
    } while (calendar.timeInMillis <= now)
    return calendar.timeInMillis
}

/**
 * Mirror of the reminder-delta calculation in createNextRecurrence().
 *
 * Preserves the signed offset between the original [reminderTime] and
 * [oldDueDate] by applying the same delta to [nextDueDate].
 * Returns null when either input is null (no reminder on the new task).
 */
fun computeNewReminderTime(reminderTime: Long?, oldDueDate: Long?, nextDueDate: Long): Long? {
    if (reminderTime == null || oldDueDate == null) return null
    return nextDueDate + (reminderTime - oldDueDate)
}

/**
 * Mirror of the end-date guard in createNextRecurrence().
 *
 * Returns true when a next occurrence should be inserted:
 * either no end date is configured, or the computed next due date still falls
 * on or before the end date.
 */
fun shouldCreateNextOccurrence(nextDueDate: Long, recurrence: Recurrence): Boolean {
    return recurrence.endDate == null || nextDueDate <= recurrence.endDate
}

private val ONE_DAY_MS  = 86_400_000L
private val ONE_WEEK_MS = 7 * ONE_DAY_MS

/**
 * Uses the same Calendar.add() call as production code to produce the
 * expected date after exactly [times] advances of the given type/interval.
 */
private fun advanceCalendar(
    from: Long,
    type: RecurrenceType,
    interval: Int,
    times: Int
): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = from }
    val originalDay = cal.get(Calendar.DAY_OF_MONTH)
    repeat(times) {
        when (type) {
            RecurrenceType.DAILY   -> cal.add(Calendar.DAY_OF_MONTH, interval)
            RecurrenceType.WEEKLY  -> cal.add(Calendar.WEEK_OF_YEAR, interval)
            RecurrenceType.MONTHLY -> {
                cal.add(Calendar.MONTH, interval)
                cal.set(Calendar.DAY_OF_MONTH,
                    minOf(originalDay, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            RecurrenceType.YEARLY  -> {
                cal.add(Calendar.YEAR, interval)
                cal.set(Calendar.DAY_OF_MONTH,
                    minOf(originalDay, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
        }
    }
    return cal.timeInMillis
}

class ComputeNextDueDateTest {

    @Test
    fun `daily interval 1 advances once from recent past due date`() {
        // oldDueDate 1 s before fixedNow → one advance puts it ~24 h in the future.
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 1_000L
        val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.DAILY, 1), fixedNow)
        val expected = advanceCalendar(oldDueDate, RecurrenceType.DAILY, 1, 1)
        assertEquals("Expected exactly one advance", expected, result)
        assertTrue("Result must be strictly in the future", result > fixedNow)
    }

    @Test
    fun `daily interval 1 skips multiple times when task is heavily overdue`() {
        // Due 5 full days ago → loop advances 6× to land 1 day in the future.
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 5 * ONE_DAY_MS - 1_000L
        val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.DAILY, 1), fixedNow)
        val expected = advanceCalendar(oldDueDate, RecurrenceType.DAILY, 1, 6)
        assertEquals("Expected 6 advances for a 5-day-overdue task", expected, result)
        assertTrue("Result must be strictly in the future", result > fixedNow)
    }

    @Test
    fun `daily interval 3 advances by 3 days at once`() {
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 1_000L
        val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.DAILY, 3), fixedNow)
        val expected = advanceCalendar(oldDueDate, RecurrenceType.DAILY, 3, 1)
        assertEquals("Expected one 3-day advance", expected, result)
        assertTrue("Result must be strictly in the future", result > fixedNow)
    }

    @Test
    fun `weekly interval 1 advances once from a recently past due date`() {
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 1_000L
        val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.WEEKLY, 1), fixedNow)
        val expected = advanceCalendar(oldDueDate, RecurrenceType.WEEKLY, 1, 1)
        assertEquals(expected, result)
        assertTrue(result > fixedNow)
    }

    @Test
    fun `weekly interval 1 skips when task is 2 weeks overdue`() {
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 2 * ONE_WEEK_MS - 1_000L
        val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.WEEKLY, 1), fixedNow)
        val expected = advanceCalendar(oldDueDate, RecurrenceType.WEEKLY, 1, 3)
        assertEquals("Expected 3 weekly advances for a 2-week-overdue task", expected, result)
        assertTrue(result > fixedNow)
    }

    @Test
    fun `monthly interval 1 produces a future date from a recent past due date`() {
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 1_000L
        val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.MONTHLY, 1), fixedNow)
        val expected = advanceCalendar(oldDueDate, RecurrenceType.MONTHLY, 1, 1)
        assertEquals(expected, result)
        assertTrue("Monthly result must be in the future", result > fixedNow)
        // Should be approximately 1 month ahead
        assertTrue("Monthly advance should be at least 28 days", result >= fixedNow + 28 * ONE_DAY_MS)
    }

    @Test
    fun `monthly interval 1 skips when task is 2 months overdue`() {
        val fixedNow = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = fixedNow
            add(Calendar.MONTH, -2)
            add(Calendar.SECOND, -1)
        }
        val oldDueDate = cal.timeInMillis
        val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.MONTHLY, 1), fixedNow)
        val expected = advanceCalendar(oldDueDate, RecurrenceType.MONTHLY, 1, 3)
        assertEquals("Expected 3 monthly advances for a 2-month-overdue task", expected, result)
        assertTrue(result > fixedNow)
    }

    @Test
    fun `yearly interval 1 produces a future date from a recent past due date`() {
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 1_000L
        val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.YEARLY, 1), fixedNow)
        val expected = advanceCalendar(oldDueDate, RecurrenceType.YEARLY, 1, 1)
        assertEquals(expected, result)
        assertTrue("Yearly result must be in the future", result > fixedNow)
        assertTrue("Yearly advance should be at least 365 days", result >= oldDueDate + 365 * ONE_DAY_MS)
    }

    @Test
    fun `zero interval is clamped to 1 and behaves like interval 1`() {
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 1_000L
        val zeroResult = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.DAILY, 0), fixedNow)
        val oneResult  = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.DAILY, 1), fixedNow)
        assertEquals("interval=0 should behave identically to interval=1", oneResult, zeroResult)
    }

    @Test
    fun `negative interval is clamped to 1 and behaves like interval 1`() {
        val fixedNow = System.currentTimeMillis()
        val oldDueDate = fixedNow - 1_000L
        val negResult = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.DAILY, -5), fixedNow)
        val oneResult = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.DAILY, 1), fixedNow)
        assertEquals("interval=-5 should behave identically to interval=1", oneResult, negResult)
    }

    @Test
    fun `result is always strictly greater than now regardless of how overdue the task is`() {
        val fixedNow = System.currentTimeMillis()
        listOf(0L, 1_000L, ONE_DAY_MS, 30 * ONE_DAY_MS, 365 * ONE_DAY_MS).forEach { overdueMs ->
            val oldDueDate = fixedNow - overdueMs - 1L
            val result = computeNextDueDate(oldDueDate, Recurrence(RecurrenceType.DAILY, 1), fixedNow)
            assertTrue(
                "Result ($result) must be > now ($fixedNow) for overdue=${overdueMs}ms",
                result > fixedNow
            )
        }
    }
}

class ComputeNewReminderTimeTest {

    @Test
    fun `reminder 1 hour before due date is preserved on next occurrence`() {
        val oldDueDate   = 1_000_000_000L
        val reminderTime = oldDueDate - 3_600_000L // 1 hour before
        val nextDueDate  = oldDueDate + ONE_DAY_MS

        val result = computeNewReminderTime(reminderTime, oldDueDate, nextDueDate)

        assertEquals("Reminder should be 1 hour before the next due date",
            nextDueDate - 3_600_000L, result)
    }

    @Test
    fun `reminder delta can be positive (reminder after due date)`() {
        val oldDueDate   = 1_000_000_000L
        val reminderTime = oldDueDate + 1_800_000L // 30 minutes after
        val nextDueDate  = oldDueDate + ONE_DAY_MS

        val result = computeNewReminderTime(reminderTime, oldDueDate, nextDueDate)

        assertEquals("Positive delta should be preserved",
            nextDueDate + 1_800_000L, result)
    }

    @Test
    fun `null reminderTime returns null (no reminder on new task)`() {
        val result = computeNewReminderTime(null, 1_000_000_000L, 2_000_000_000L)
        assertNull("No reminder → result must be null", result)
    }

    @Test
    fun `null oldDueDate returns null`() {
        val result = computeNewReminderTime(1_000_000_000L, null, 2_000_000_000L)
        assertNull("Null oldDueDate → result must be null", result)
    }

    @Test
    fun `zero delta (reminder equals due date) is preserved`() {
        val oldDueDate   = 1_000_000_000L
        val reminderTime = oldDueDate
        val nextDueDate  = oldDueDate + ONE_DAY_MS

        val result = computeNewReminderTime(reminderTime, oldDueDate, nextDueDate)

        assertEquals("Zero delta → reminder equals next due date", nextDueDate, result)
    }
}

class ShouldCreateNextOccurrenceTest {

    @Test
    fun `no end date always allows next occurrence`() {
        val rec = Recurrence(RecurrenceType.DAILY, 1, endDate = null)
        assertTrue(shouldCreateNextOccurrence(Long.MAX_VALUE, rec))
    }

    @Test
    fun `next due date before end date allows next occurrence`() {
        val endDate     = 2_000_000_000L
        val nextDueDate = endDate - ONE_DAY_MS
        val rec = Recurrence(RecurrenceType.DAILY, 1, endDate = endDate)
        assertTrue(shouldCreateNextOccurrence(nextDueDate, rec))
    }

    @Test
    fun `next due date equal to end date allows next occurrence`() {
        val endDate = 2_000_000_000L
        val rec = Recurrence(RecurrenceType.DAILY, 1, endDate = endDate)
        assertTrue("Exactly on the end date should still be allowed",
            shouldCreateNextOccurrence(endDate, rec))
    }

    @Test
    fun `next due date after end date blocks next occurrence`() {
        val endDate     = 2_000_000_000L
        val nextDueDate = endDate + ONE_DAY_MS
        val rec = Recurrence(RecurrenceType.DAILY, 1, endDate = endDate)
        assertFalse("Past the end date → no new task should be created",
            shouldCreateNextOccurrence(nextDueDate, rec))
    }

    @Test
    fun `end date in the distant past blocks occurrence`() {
        val rec = Recurrence(RecurrenceType.WEEKLY, 1, endDate = 1L)
        assertFalse(shouldCreateNextOccurrence(System.currentTimeMillis(), rec))
    }
}

/** Returns epoch millis for the given date at 10:00:00.000 local time. */
private fun dateMs(year: Int, month: Int, day: Int): Long =
    Calendar.getInstance().apply {
        set(year, month, day, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

class MonthlyDriftTest {

    @Test
    fun `monthly from Jan 31 skips Feb and lands on Mar 31 not Mar 28`() {
        // now = Feb 28 2025.  First advance (Jan 31 + 1 month) → Feb 28 (≤ now, equal) → skip.
        // Second advance → Mar 31 (> now) → stop.
        val jan31  = dateMs(2025, Calendar.JANUARY,  31)
        val feb28  = dateMs(2025, Calendar.FEBRUARY, 28)

        val result = computeNextDueDate(jan31, Recurrence(RecurrenceType.MONTHLY, 1), feb28)
        val rc = Calendar.getInstance().apply { timeInMillis = result }

        assertEquals("Month should be March",  Calendar.MARCH, rc.get(Calendar.MONTH))
        assertEquals("Day should be 31, not 28 (no drift)", 31, rc.get(Calendar.DAY_OF_MONTH))
        assertEquals("Year should be 2025", 2025, rc.get(Calendar.YEAR))
    }

    @Test
    fun `monthly from Jan 31 clamps to Feb 28 when February is the next occurrence`() {
        // now = Jan 30 2025.  First advance → Feb 28 (> Jan 30) → stop immediately.
        val jan31 = dateMs(2025, Calendar.JANUARY, 31)
        val jan30 = dateMs(2025, Calendar.JANUARY, 30)

        val result = computeNextDueDate(jan31, Recurrence(RecurrenceType.MONTHLY, 1), jan30)
        val rc = Calendar.getInstance().apply { timeInMillis = result }

        assertEquals("Month should be February", Calendar.FEBRUARY, rc.get(Calendar.MONTH))
        assertEquals("Feb 2025 has 28 days; must clamp to 28", 28, rc.get(Calendar.DAY_OF_MONTH))
        assertEquals("Year should be 2025", 2025, rc.get(Calendar.YEAR))
    }

    @Test
    fun `monthly from Mar 31 restores 31st in May after being clamped in April`() {
        // now = May 15 2025.
        // Iter 1: Mar 31 + 1 month → Apr 31 clamped to Apr 30; snap to min(31,30)=30 → Apr 30 ≤ May 15 → continue.
        // Iter 2: Apr 30 + 1 month → May 30; snap to min(31,31)=31 → May 31 > May 15 → stop.
        val mar31 = dateMs(2025, Calendar.MARCH, 31)
        val may15 = dateMs(2025, Calendar.MAY,   15)

        val result = computeNextDueDate(mar31, Recurrence(RecurrenceType.MONTHLY, 1), may15)
        val rc = Calendar.getInstance().apply { timeInMillis = result }

        assertEquals("Month should be May",  Calendar.MAY, rc.get(Calendar.MONTH))
        assertEquals("Original day 31 should be restored in May (31 days)", 31, rc.get(Calendar.DAY_OF_MONTH))
        assertEquals("Year should be 2025", 2025, rc.get(Calendar.YEAR))
    }

    @Test
    fun `monthly interval 2 from Jan 31 lands on Mar 31 not Mar 28`() {
        // now = Feb 1 2025.  One advance of 2 months: Jan 31 + 2 months → Mar 31 > Feb 1 → stop.
        val jan31 = dateMs(2025, Calendar.JANUARY, 31)
        val feb01 = dateMs(2025, Calendar.FEBRUARY, 1)

        val result = computeNextDueDate(jan31, Recurrence(RecurrenceType.MONTHLY, 2), feb01)
        val rc = Calendar.getInstance().apply { timeInMillis = result }

        assertEquals("Month should be March",  Calendar.MARCH, rc.get(Calendar.MONTH))
        assertEquals("Day should be 31", 31, rc.get(Calendar.DAY_OF_MONTH))
    }
}

class YearlyDriftTest {

    @Test
    fun `yearly from Feb 29 2020 lands on Feb 29 2024 skipping non-leap years`() {
        // now = Feb 27 2024. Loop must skip 2021, 2022, 2023 (Feb 28 each, ≤ now)
        // and then land on Feb 29 2024 (originalDay=29, Feb 2024 has 29 days → snap to 29 > Feb 27 → stop).
        val feb29_2020 = dateMs(2020, Calendar.FEBRUARY, 29)
        val feb27_2024 = dateMs(2024, Calendar.FEBRUARY, 27)

        val result = computeNextDueDate(feb29_2020, Recurrence(RecurrenceType.YEARLY, 1), feb27_2024)
        val rc = Calendar.getInstance().apply { timeInMillis = result }

        assertEquals("Month should be February", Calendar.FEBRUARY, rc.get(Calendar.MONTH))
        assertEquals("Should land on Feb 29 in 2024 (leap year)", 29, rc.get(Calendar.DAY_OF_MONTH))
        assertEquals("Year should be 2024", 2024, rc.get(Calendar.YEAR))
    }

    @Test
    fun `yearly from Feb 29 2020 clamps to Feb 28 when next occurrence is in a non-leap year`() {
        // now = Jan 1 2021.  One advance: Feb 29 2020 + 1 year → Feb 28 2021 (clamped);
        // snap to min(29, 28) = 28 → Feb 28 2021 > Jan 1 2021 → stop.
        val feb29_2020 = dateMs(2020, Calendar.FEBRUARY, 29)
        val jan01_2021 = dateMs(2021, Calendar.JANUARY,   1)

        val result = computeNextDueDate(feb29_2020, Recurrence(RecurrenceType.YEARLY, 1), jan01_2021)
        val rc = Calendar.getInstance().apply { timeInMillis = result }

        assertEquals("Month should be February", Calendar.FEBRUARY, rc.get(Calendar.MONTH))
        assertEquals("Feb 2021 has 28 days; must clamp to 28", 28, rc.get(Calendar.DAY_OF_MONTH))
        assertEquals("Year should be 2021", 2021, rc.get(Calendar.YEAR))
    }
}
