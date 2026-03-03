package nz.ac.canterbury.seng303.priorities.uiLayout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import nz.ac.canterbury.seng303.priorities.Priority
import nz.ac.canterbury.seng303.priorities.R
import nz.ac.canterbury.seng303.priorities.Screen
import nz.ac.canterbury.seng303.priorities.Task
import nz.ac.canterbury.seng303.priorities.TaskViewModel
import nz.ac.canterbury.seng303.priorities.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

private fun priorityColor(priority: nz.ac.canterbury.seng303.priorities.Priority): Color = when (priority) {
    Priority.HIGH   -> Danger
    Priority.MEDIUM -> Warning
    Priority.LOW    -> Success
}

private fun priorityLabel(priority: nz.ac.canterbury.seng303.priorities.Priority): String = when (priority) {
    Priority.HIGH   -> "High"
    Priority.MEDIUM -> "Medium"
    Priority.LOW    -> "Low"
}

private fun dueDateLabel(task: Task): String? {
    val days = task.getDaysUntilDue() ?: return null
    return when {
        task.isOverdue() -> if (-days > 0) "Overdue by ${-days}d" else "Overdue"
        days == 0        -> "Due today"
        days == 1        -> "Due tomorrow"
        else             -> "Due in ${days}d"
    }
}

@Composable
fun HomeUI(
    navController: NavHostController,
    viewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    val allTasks by viewModel.tasks.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.error.collect { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    val dayVersion       by viewModel.dayVersion.collectAsState()
    val incompleteTasks  = remember(allTasks, dayVersion) { viewModel.getIncompleteTasks() }
    val nextTask         = incompleteTasks.firstOrNull()
    val neglectedTask    = remember(allTasks, dayVersion) { viewModel.getMostNeglectedTask() }
    val completedToday   = remember(allTasks, dayVersion) { viewModel.getCompletedTasksToday() }
    val currentStreak    = remember(allTasks, dayVersion) { viewModel.getCurrentStreak() }

    val activeTimerStartTimes  = viewModel.activeTimerStartTimes
    val activeTimerPausedState = viewModel.activeTimerPausedState
    val activeTimerEntry       = activeTimerStartTimes.entries.firstOrNull()
    val activeTaskId           = activeTimerEntry?.key
    val activeTask             = allTasks.find { it.id == activeTaskId }
    val isTimerPaused          = activeTaskId?.let { activeTimerPausedState[it] } ?: false
    val timerElapsedMs         by viewModel.timerElapsedMs.collectAsState()

    val greeting = run {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour in 5..11  -> "Good morning"
            hour in 12..16 -> "Good afternoon"
            else           -> "Good evening"
        }
    }

    val todayLabel = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault())
        .format(Calendar.getInstance().time)

    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Background, BackgroundGradientEnd)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            HomeHeader(
                greeting    = greeting,
                todayLabel  = todayLabel,
                remaining   = incompleteTasks.size,
                completed   = completedToday,
                onSettings  = { navController.navigate(Screen.Settings.route) { launchSingleTop = true } }
            )

            if (neglectedTask != null) {
                NeglectedBanner(
                    task   = neglectedTask,
                    onDone = {
                        // Capture primitives before launch — neglectedTask may be
                        // replaced by recomposition before the user taps "Undo".
                        val capturedId    = neglectedTask.id
                        val capturedTitle = neglectedTask.title
                        viewModel.toggleTaskCompleted(capturedId)
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message     = "\"$capturedTitle\" completed",
                                actionLabel = "Undo",
                                duration    = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.toggleTaskCompleted(capturedId)
                            }
                        }
                    }
                )
            }

            TimerCard(
                taskTitle     = activeTask?.title,
                elapsedMs     = timerElapsedMs,
                isPaused      = isTimerPaused,
                onStart       = { nextTask?.let { viewModel.startTimer(it.id, it.title) } },
                onPauseResume = {
                    if (activeTaskId != null) {
                        if (isTimerPaused) viewModel.resumeTimer(activeTaskId)
                        else viewModel.pauseTimer(activeTaskId)
                    }
                },
                onStop = { activeTaskId?.let { viewModel.stopTimer(it) } }
            )

            HeroNextUpCard(
                task     = nextTask,
                onDone   = {
                    nextTask?.let { task ->
                        // Capture primitives before launch — nextTask reference may
                        // become stale after recomposition triggered by the toggle.
                        val capturedId    = task.id
                        val capturedTitle = task.title
                        viewModel.toggleTaskCompleted(capturedId)
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message     = "\"$capturedTitle\" completed",
                                actionLabel = "Undo",
                                duration    = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.toggleTaskCompleted(capturedId)
                            }
                        }
                    }
                },
                onAddNew = { navController.navigate(Screen.AddTask.route) { launchSingleTop = true } }
            )

            StatsRow(
                completedToday = completedToday,
                streak         = currentStreak,
                totalPending   = incompleteTasks.size
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier  = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }
}

@Composable
private fun TimerCard(
    taskTitle:     String?,
    elapsedMs:     Long,
    isPaused:      Boolean,
    onStart:       () -> Unit,
    onPauseResume: () -> Unit,
    onStop:        () -> Unit
) {
    // elapsedMs is driven by a StateFlow in the ViewModel (ticked every second on
    // Dispatchers.Default). No SharedPrefs reads or polling loops here.
    val hasActiveTimer = taskTitle != null
    val elapsedSeconds = elapsedMs / 1_000L

    Card(
        modifier  = Modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(20.dp),
        colors    = CardDefaults.cardColors(containerColor = Surface),
        border    = BorderStroke(1.dp, Divider),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        if (!hasActiveTimer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector        = Icons.Outlined.Timer,
                        contentDescription = null,
                        tint               = DisabledText,
                        modifier           = Modifier.size(18.dp)
                    )
                    Text(
                        text       = stringResource(R.string.timer_no_active),
                        fontSize   = 14.sp,
                        color      = DisabledText,
                        fontWeight = FontWeight.Medium
                    )
                }
                FilledIconButton(
                    onClick  = onStart,
                    modifier = Modifier.size(48.dp),
                    colors   = IconButtonDefaults.filledIconButtonColors(
                        containerColor = AccentLight,
                        contentColor   = Accent
                    )
                ) {
                    Icon(
                        imageVector        = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.timer_start_cd),
                        modifier           = Modifier.size(20.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text       = taskTitle ?: "",
                        fontSize   = 14.sp,
                        color      = TextSecondary,
                        fontWeight = FontWeight.Medium,
                        maxLines   = 1,
                        overflow   = TextOverflow.Ellipsis,
                        modifier   = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val pillColor = if (isPaused) Warning else Success
                    val pillLabel = if (isPaused) stringResource(R.string.timer_status_paused)
                                   else stringResource(R.string.timer_status_running)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(pillColor.copy(alpha = 0.15f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(pillColor)
                        )
                        Text(
                            text          = pillLabel,
                            fontSize      = 11.sp,
                            fontWeight    = FontWeight.Bold,
                            color         = pillColor,
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text       = formatElapsedTime(elapsedSeconds),
                        fontSize   = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color      = TextPrimary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    FilledIconButton(
                        onClick  = onPauseResume,
                        modifier = Modifier.size(48.dp),
                        colors   = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isPaused) Success.copy(alpha = 0.15f)
                                             else Warning.copy(alpha = 0.15f),
                            contentColor   = if (isPaused) Success else Warning
                        )
                    ) {
                        Icon(
                            imageVector        = if (isPaused) Icons.Filled.PlayArrow
                                                 else Icons.Filled.Pause,
                            contentDescription = if (isPaused) stringResource(R.string.timer_resume_cd)
                                                 else stringResource(R.string.timer_pause_cd),
                            modifier           = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledIconButton(
                        onClick  = onStop,
                        modifier = Modifier.size(48.dp),
                        colors   = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Danger.copy(alpha = 0.12f),
                            contentColor   = Danger
                        )
                    ) {
                        Icon(
                            imageVector        = Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.timer_stop_cd),
                            modifier           = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    greeting:   String,
    todayLabel: String,
    remaining:  Int,
    completed:  Int,
    onSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text       = greeting,
                fontSize   = 14.sp,
                fontWeight = FontWeight.Medium,
                color      = TextSecondary,
                letterSpacing = 0.3.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text       = stringResource(R.string.home_headline),
                fontSize   = 26.sp,
                fontWeight = FontWeight.Bold,
                color      = TextPrimary,
                lineHeight = 32.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text       = todayLabel,
                fontSize   = 13.sp,
                fontWeight = FontWeight.Normal,
                color      = DisabledText
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick  = onSettings,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector        = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                    tint               = DisabledText,
                    modifier           = Modifier.size(20.dp)
                )
            }

            if (remaining > 0 || completed > 0) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(AccentLight)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text       = "$remaining",
                        fontSize   = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color      = Accent
                    )
                    Text(
                        text       = "left",
                        fontSize   = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color      = Accent.copy(alpha = 0.75f)
                    )
                }
            }
        }
    }
}

@Composable
private fun NeglectedBanner(task: Task, onDone: () -> Unit) {
    val daysNeglected = remember(task) {
        TimeUnit.MILLISECONDS.toDays(
            System.currentTimeMillis() - (task.lastInteractedAt ?: task.createdAt)
        ).toInt()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NeglectedBg)
            .border(
                width = 1.dp,
                color = NeglectedAccent.copy(alpha = 0.35f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(NeglectedAccent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector         = Icons.Default.Warning,
                contentDescription  = null,
                tint                = NeglectedAccent,
                modifier            = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text       = "Neglected for $daysNeglected days",
                fontSize   = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color      = NeglectedAccent,
                letterSpacing = 0.4.sp
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text      = task.title,
                fontSize  = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color     = NeglectedText,
                maxLines  = 1,
                overflow  = TextOverflow.Ellipsis
            )
        }

        FilledIconButton(
            onClick  = onDone,
            modifier = Modifier.size(48.dp),
            colors   = IconButtonDefaults.filledIconButtonColors(
                containerColor = NeglectedAccent,
                contentColor   = Color.White
            )
        ) {
            Icon(
                imageVector        = Icons.Default.Check,
                contentDescription = stringResource(R.string.mark_complete),
                modifier           = Modifier.size(20.dp)
            )
        }
    }
}

private fun formatElapsedTime(seconds: Long): String {
    val h = seconds / 3600; val m = (seconds % 3600) / 60; val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

@Composable
private fun HeroNextUpCard(
    task:    Task?,
    onDone:  () -> Unit,
    onAddNew: () -> Unit
) {
    val cardGradient = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to Primary,
            1.0f to PrimaryGradientEnd
        )
    )

    Card(
        modifier  = Modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(28.dp),
        colors    = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardGradient)
                .padding(24.dp)
        ) {
            if (task == null) {
                Column(
                    modifier            = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Success.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector        = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint               = Success,
                            modifier           = Modifier.size(40.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text       = stringResource(R.string.home_all_done_title),
                        fontSize   = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color      = Color.White,
                        textAlign  = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text      = stringResource(R.string.home_all_done_subtitle),
                        fontSize  = 14.sp,
                        color     = Color.White.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick  = onAddNew,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape    = RoundedCornerShape(14.dp),
                        colors   = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor   = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Icon(
                            imageVector        = Icons.Default.Add,
                            contentDescription = null,
                            modifier           = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text       = stringResource(R.string.add_new_task),
                            fontSize   = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                val computedPriority = task.getComputedPriority()
                val pColor           = priorityColor(computedPriority)
                val dueLabel         = dueDateLabel(task)
                val completionPct    = task.getCompletionPercentage()

                Column(modifier = Modifier.fillMaxWidth()) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text          = stringResource(R.string.hero_next_up),
                            fontSize      = 11.sp,
                            fontWeight    = FontWeight.Bold,
                            color         = Color.White.copy(alpha = 0.55f),
                            letterSpacing = 2.sp
                        )

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(pColor.copy(alpha = 0.22f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(pColor)
                            )
                            Text(
                                text       = priorityLabel(computedPriority),
                                fontSize   = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color      = pColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text       = task.title,
                        fontSize   = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color      = Color.White,
                        lineHeight = 30.sp,
                        maxLines   = 3,
                        overflow   = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MetaChip(
                            label = task.category.displayName,
                            color = task.category.color
                        )

                        if (dueLabel != null) {
                            val dueLabelColor = if (task.isOverdue()) Danger else Color.White.copy(alpha = 0.8f)
                            MetaChip(
                                label      = dueLabel,
                                color      = dueLabelColor,
                                icon       = Icons.Default.Schedule,
                                isOverdue  = task.isOverdue()
                            )
                        }

                        if (task.estimatedDuration != null) {
                            val hrs = task.estimatedDuration / 60
                            val mins = task.estimatedDuration % 60
                            val durationText = when {
                                hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
                                hrs > 0             -> "${hrs}h"
                                else                -> "${mins}m"
                            }
                            MetaChip(label = durationText, color = Color.White.copy(alpha = 0.7f))
                        }
                    }

                    if (task.subtasks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        SubtaskProgressBar(
                            percentage     = completionPct,
                            completedCount = task.subtasks.count { it.isCompleted },
                            totalCount     = task.subtasks.size
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick  = onDone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape    = RoundedCornerShape(14.dp),
                        colors   = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor   = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Icon(
                            imageVector        = Icons.Default.Check,
                            contentDescription = null,
                            modifier           = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text       = stringResource(R.string.mark_complete),
                            fontSize   = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaChip(
    label:     String,
    color:     Color,
    icon:      ImageVector? = null,
    isOverdue: Boolean = false
) {
    val bgColor = if (isOverdue)
        Danger.copy(alpha = 0.22f)
    else
        Color.White.copy(alpha = 0.12f)

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector        = icon,
                contentDescription = null,
                tint               = color,
                modifier           = Modifier.size(12.dp)
            )
        }
        Text(
            text       = label,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Medium,
            color      = color
        )
    }
}

@Composable
private fun SubtaskProgressBar(
    percentage:     Float,
    completedCount: Int,
    totalCount:     Int
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text      = stringResource(R.string.subtasks_label),
                fontSize  = 12.sp,
                color     = Color.White.copy(alpha = 0.6f),
                fontWeight = FontWeight.Medium
            )
            Text(
                text      = "$completedCount / $totalCount",
                fontSize  = 12.sp,
                color     = Color.White.copy(alpha = 0.6f),
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.15f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction = percentage.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Accent, Success)
                        )
                    )
            )
        }
    }
}

@Composable
private fun StatsRow(
    completedToday: Int,
    streak:         Int,
    totalPending:   Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatTile(
            modifier = Modifier.weight(1f),
            value    = "$completedToday",
            label    = stringResource(R.string.stat_done_today),
            icon     = Icons.Outlined.CheckCircle,
            iconTint = Success,
            bgColor  = Success.copy(alpha = 0.08f),
            accent   = Success
        )

        StatTile(
            modifier = Modifier.weight(1f),
            value    = "$streak",
            label    = stringResource(R.string.stat_day_streak),
            icon     = Icons.Outlined.LocalFireDepartment,
            iconTint = StreakOrange,
            bgColor  = StreakOrange.copy(alpha = 0.08f),
            accent   = StreakOrange
        )

        StatTile(
            modifier = Modifier.weight(1f),
            value    = "$totalPending",
            label    = stringResource(R.string.stat_remaining),
            icon     = Icons.Outlined.CalendarToday,
            iconTint = Accent,
            bgColor  = AccentLight,
            accent   = Accent
        )
    }
}

@Composable
private fun StatTile(
    modifier: Modifier = Modifier,
    value:    String,
    label:    String,
    icon:     ImageVector,
    iconTint: Color,
    bgColor:  Color,
    accent:   Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .border(
                width = 1.dp,
                color = Divider,
                shape = RoundedCornerShape(20.dp)
            )
            .padding(16.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector        = icon,
                contentDescription = null,
                tint               = iconTint,
                modifier           = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text       = value,
            fontSize   = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color      = TextPrimary
        )

        Text(
            text       = label,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Medium,
            color      = TextSecondary,
            maxLines   = 1,
            overflow   = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PrimaryCTA(
    text:    String,
    icon:    ImageVector,
    onClick: () -> Unit
) {
    Button(
        onClick   = onClick,
        modifier  = Modifier
            .fillMaxWidth()
            .height(60.dp),
        shape     = RoundedCornerShape(18.dp),
        colors    = ButtonDefaults.buttonColors(
            containerColor = Accent,
            contentColor   = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp
        )
    ) {
        Icon(
            imageVector        = icon,
            contentDescription = null,
            modifier           = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text       = text,
            fontSize   = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp
        )
    }
}

@Composable
private fun SecondaryActionButton(
    text:     String,
    icon:     ImageVector,
    onClick:  () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick   = onClick,
        modifier  = modifier.height(56.dp),
        shape     = RoundedCornerShape(16.dp),
        colors    = ButtonDefaults.outlinedButtonColors(
            containerColor = Surface,
            contentColor   = TextPrimary
        ),
        border    = BorderStroke(1.dp, Divider),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
    ) {
        Icon(
            imageVector        = icon,
            contentDescription = null,
            tint               = Accent,
            modifier           = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text       = text,
            fontSize   = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color      = TextPrimary
        )
    }
}
