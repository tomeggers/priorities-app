package nz.ac.canterbury.seng303.priorities.uiLayout

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import nz.ac.canterbury.seng303.priorities.*
import nz.ac.canterbury.seng303.priorities.R
import nz.ac.canterbury.seng303.priorities.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

// ─── Duration preset model ────────────────────────────────────────────────────

private data class DurationPreset(val label: String, val minutes: String)

private val durationPresets = listOf(
    DurationPreset("15m", "15"),
    DurationPreset("30m", "30"),
    DurationPreset("1h", "60"),
    DurationPreset("2h", "120"),
    DurationPreset("4h", "240")
)

// ─── Recurrence plural label helper ──────────────────────────────────────────

private fun RecurrenceType.pluralLabel(interval: Int): String = when (this) {
    RecurrenceType.DAILY   -> if (interval == 1) "day"   else "days"
    RecurrenceType.WEEKLY  -> if (interval == 1) "week"  else "weeks"
    RecurrenceType.MONTHLY -> if (interval == 1) "month" else "months"
    RecurrenceType.YEARLY  -> if (interval == 1) "year"  else "years"
}

// ─── Section header ───────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        color = TextSecondary,
        modifier = modifier.padding(bottom = 12.dp)
    )
}

// ─── Section surface wrapper ──────────────────────────────────────────────────

@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Surface,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, Divider)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            content = content
        )
    }
}

// ─── Priority chip ────────────────────────────────────────────────────────────

@Composable
private fun PriorityChip(
    priority: Priority,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = when (priority) {
        Priority.HIGH   -> Danger
        Priority.MEDIUM -> Warning
        Priority.LOW    -> Success
    }
    val label = when (priority) {
        Priority.HIGH   -> stringResource(R.string.priority_high)
        Priority.MEDIUM -> stringResource(R.string.priority_medium)
        Priority.LOW    -> stringResource(R.string.priority_low)
    }

    Surface(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.12f) else Color.Transparent,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else Divider
        )
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) accentColor else TextSecondary
            )
        }
    }
}

// ─── Category grid card ───────────────────────────────────────────────────────

@Composable
private fun CategoryCard(
    category: TaskCategory,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(72.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) category.color.copy(alpha = 0.10f) else Surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) category.color else Divider
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = if (isSelected) category.color else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = category.displayName,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) category.color else TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 13.sp
            )
        }
    }
}

// ─── Main composable ──────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskFormUI(
    navController: NavHostController,
    viewModel: TaskViewModel,
    existingTask: Task? = null,
    modifier: Modifier = Modifier
) {
    val isEditMode = existingTask != null

    // ── Form state ───────────────────────────────────────────────────────────
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedPriority by remember { mutableStateOf(Priority.MEDIUM) }
    var selectedCategory by remember { mutableStateOf(TaskCategory.OTHER) }
    var selectedDate by remember { mutableStateOf<Long?>(null) }
    var estimatedDuration by remember { mutableStateOf("") }
    var subtasks by remember { mutableStateOf<List<Subtask>>(emptyList()) }
    var newSubtaskTitle by remember { mutableStateOf("") }
    var showAddSubtask by remember { mutableStateOf(false) }
    var isRecurring by remember { mutableStateOf(false) }
    var recurrenceType by remember { mutableStateOf(RecurrenceType.WEEKLY) }
    var recurrenceInterval by remember { mutableStateOf("1") }

    // ── Local UI state ───────────────────────────────────────────────────────
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()
    var selectedDurationPreset by remember { mutableStateOf<String?>(null) }
    var showCustomDuration by remember { mutableStateOf(false) }
    var customDurationText by remember { mutableStateOf("") }

    // ── Reminder state ───────────────────────────────────────────────────────
    var reminderEnabled by remember { mutableStateOf(false) }
    var reminderHour by remember { mutableIntStateOf(9) }
    var reminderMinute by remember { mutableIntStateOf(0) }
    var showReminderTimePicker by remember { mutableStateOf(false) }

    // ── Pre-populate from existingTask (edit mode) ───────────────────────────
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(existingTask) {
        if (existingTask != null && !initialized) {
            title = existingTask.title
            description = existingTask.description ?: ""
            selectedPriority = existingTask.priority
            selectedCategory = existingTask.category
            selectedDate = existingTask.dueDate
            estimatedDuration = existingTask.estimatedDuration?.toString() ?: ""
            subtasks = existingTask.subtasks
            isRecurring = existingTask.recurrence != null
            recurrenceType = existingTask.recurrence?.type ?: RecurrenceType.WEEKLY
            recurrenceInterval = existingTask.recurrence?.interval?.toString() ?: "1"

            val matchingPreset = durationPresets.find {
                it.minutes == existingTask.estimatedDuration?.toString()
            }
            when {
                matchingPreset != null -> selectedDurationPreset = matchingPreset.label
                existingTask.estimatedDuration != null -> {
                    showCustomDuration = true
                    customDurationText = existingTask.estimatedDuration.toString()
                }
            }

            if (existingTask.reminderTime != null) {
                reminderEnabled = true
                val cal = Calendar.getInstance().apply { timeInMillis = existingTask.reminderTime }
                reminderHour = cal.get(Calendar.HOUR_OF_DAY)
                reminderMinute = cal.get(Calendar.MINUTE)
            }

            initialized = true
        }
    }

    val dateFormatter = SimpleDateFormat("EEE, MMM dd yyyy", Locale.getDefault())
    val canSave = title.isNotBlank() && (!isRecurring || selectedDate != null)

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.error.collect { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    // ── Discard-changes guard ─────────────────────────────────────────────────
    var showDiscardDialog by remember { mutableStateOf(false) }
    // Add mode: any non-default field means there is something to lose.
    // Edit mode: once the form is pre-populated we consider it dirty immediately,
    //            so a back gesture never silently discards an in-progress edit.
    val hasUnsavedChanges = if (isEditMode) {
        initialized
    } else {
        title.isNotBlank() || description.isNotBlank() || selectedDate != null ||
        estimatedDuration.isNotBlank() || subtasks.isNotEmpty() || isRecurring || reminderEnabled
    }
    val onBackPressed: () -> Unit = {
        if (hasUnsavedChanges) showDiscardDialog = true else navController.popBackStack()
    }
    BackHandler(enabled = hasUnsavedChanges) { showDiscardDialog = true }
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title  = { Text(stringResource(R.string.form_discard_title), fontWeight = FontWeight.Bold) },
            text   = { Text(stringResource(R.string.form_discard_message)) },
            confirmButton = {
                Button(
                    onClick = { showDiscardDialog = false; navController.popBackStack() },
                    colors  = ButtonDefaults.buttonColors(containerColor = Danger)
                ) { Text(stringResource(R.string.form_discard_confirm), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text(stringResource(R.string.form_keep_editing)) }
            }
        )
    }

    // ── Root layout ──────────────────────────────────────────────────────────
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
                .navigationBarsPadding()
        ) {
            // ── Top bar ──────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackPressed) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(AccentLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd),
                            tint = Accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = if (isEditMode) stringResource(R.string.form_screen_edit_title)
                               else stringResource(R.string.form_screen_new_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = if (isEditMode) stringResource(R.string.form_screen_edit_subtitle)
                               else stringResource(R.string.form_screen_new_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // ── Scrollable form body ─────────────────────────────────────────
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {

                // ════════════════════════════════════════
                // SECTION: TASK
                // ════════════════════════════════════════
                Column {
                    SectionHeader(title = stringResource(R.string.form_section_task))
                    SectionCard {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.form_task_title_placeholder),
                                    fontSize = 18.sp,
                                    color = DisabledText
                                )
                            },
                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary
                            ),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Accent,
                                unfocusedBorderColor = Divider,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Divider, thickness = 1.dp)
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.form_task_desc_placeholder),
                                    color = DisabledText
                                )
                            },
                            minLines = 3,
                            maxLines = 6,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Accent,
                                unfocusedBorderColor = Divider,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                // ════════════════════════════════════════
                // SECTION: CATEGORY
                // ════════════════════════════════════════
                Column {
                    SectionHeader(title = stringResource(R.string.form_section_category))
                    val categories = TaskCategory.entries
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        categories.take(3).forEach { category ->
                            CategoryCard(
                                category = category,
                                isSelected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        categories.drop(3).forEach { category ->
                            CategoryCard(
                                category = category,
                                isSelected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // ════════════════════════════════════════
                // SECTION: PRIORITY
                // ════════════════════════════════════════
                Column {
                    SectionHeader(title = stringResource(R.string.form_section_priority))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Priority.entries.forEach { priority ->
                            PriorityChip(
                                priority = priority,
                                isSelected = selectedPriority == priority,
                                onClick = { selectedPriority = priority },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // ════════════════════════════════════════
                // SECTION: SCHEDULE
                // ════════════════════════════════════════
                Column {
                    SectionHeader(title = stringResource(R.string.form_section_schedule))
                    SectionCard {

                        // ── Due date ─────────────────────────────────────────
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AccentLight),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = null,
                                        tint = Accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.form_due_date_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.form_due_date_optional),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            if (selectedDate != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        onClick = { showDatePicker = true },
                                        shape = RoundedCornerShape(8.dp),
                                        color = AccentLight
                                    ) {
                                        Text(
                                            text = dateFormatter.format(Date(selectedDate!!)),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Accent,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    IconButton(
                                        onClick = {
                                            selectedDate = null
                                            reminderEnabled = false
                                            reminderHour = 9
                                            reminderMinute = 0
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.form_clear_date_cd),
                                            tint = Danger,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            } else {
                                TextButton(
                                    onClick = { showDatePicker = true },
                                    colors = ButtonDefaults.textButtonColors(contentColor = Accent)
                                ) {
                                    Text(
                                        text = stringResource(R.string.form_set_date),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Divider, thickness = 1.dp)
                        Spacer(modifier = Modifier.height(16.dp))

                        // ── Reminder ──────────────────────────────────────────
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (reminderEnabled) Accent.copy(alpha = 0.12f)
                                            else AccentLight
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = null,
                                        tint = if (reminderEnabled) Accent else TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.form_reminder_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (reminderEnabled && selectedDate != null)
                                            "%02d:%02d".format(reminderHour, reminderMinute)
                                        else if (reminderEnabled)
                                            stringResource(R.string.form_reminder_set_date_first)
                                        else stringResource(R.string.form_reminder_no_reminder),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (reminderEnabled && selectedDate != null) Accent
                                        else TextSecondary
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (reminderEnabled && selectedDate != null) {
                                    Surface(
                                        onClick = { showReminderTimePicker = true },
                                        shape = RoundedCornerShape(8.dp),
                                        color = AccentLight
                                    ) {
                                        Text(
                                            text = "%02d:%02d".format(reminderHour, reminderMinute),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Accent,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                Switch(
                                    checked = reminderEnabled,
                                    onCheckedChange = { reminderEnabled = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Accent,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = Divider
                                    )
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = reminderEnabled && selectedDate == null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Text(
                                text = stringResource(R.string.form_reminder_requires_date),
                                style = MaterialTheme.typography.bodySmall,
                                color = Warning,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        val reminderEpoch = if (reminderEnabled && selectedDate != null) {
                            Calendar.getInstance().apply {
                                timeInMillis = selectedDate!!
                                set(Calendar.HOUR_OF_DAY, reminderHour)
                                set(Calendar.MINUTE, reminderMinute)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                        } else null
                        AnimatedVisibility(
                            visible = reminderEpoch != null && reminderEpoch <= System.currentTimeMillis(),
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Text(
                                text = stringResource(R.string.form_reminder_past_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = Warning,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Divider, thickness = 1.dp)
                        Spacer(modifier = Modifier.height(16.dp))

                        // ── Duration ─────────────────────────────────────────
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AccentLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = Accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.form_duration_label),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            durationPresets.forEach { preset ->
                                val isSelected = selectedDurationPreset == preset.label
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedDurationPreset = preset.label
                                        showCustomDuration = false
                                        estimatedDuration = preset.minutes
                                    },
                                    label = {
                                        Text(
                                            text = preset.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Accent,
                                        selectedLabelColor = Color.White,
                                        containerColor = Color.Transparent,
                                        labelColor = TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = Divider,
                                        selectedBorderColor = Accent
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val isCustomSelected = showCustomDuration
                        FilterChip(
                            selected = isCustomSelected,
                            onClick = {
                                showCustomDuration = !showCustomDuration
                                if (showCustomDuration) {
                                    selectedDurationPreset = null
                                    estimatedDuration = customDurationText
                                } else {
                                    customDurationText = ""
                                    estimatedDuration = ""
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.form_duration_custom),
                                    fontSize = 12.sp,
                                    fontWeight = if (isCustomSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent,
                                selectedLabelColor = Color.White,
                                containerColor = Color.Transparent,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isCustomSelected,
                                borderColor = Divider,
                                selectedBorderColor = Accent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        AnimatedVisibility(
                            visible = showCustomDuration,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = customDurationText,
                                    onValueChange = { input ->
                                        if (input.all { it.isDigit() }) {
                                            customDurationText = input
                                            estimatedDuration = input
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text(stringResource(R.string.form_duration_minutes_hint)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    suffix = { Text(stringResource(R.string.form_duration_min_suffix), color = TextSecondary) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Accent,
                                        unfocusedBorderColor = Divider
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Divider, thickness = 1.dp)
                        Spacer(modifier = Modifier.height(16.dp))

                        // ── Recurrence toggle row ─────────────────────────────
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isRecurring) Accent.copy(alpha = 0.12f) else AccentLight
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Repeat,
                                        contentDescription = null,
                                        tint = if (isRecurring) Accent else TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.form_repeat_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    if (isRecurring) {
                                        Text(
                                            text = "Every $recurrenceInterval ${recurrenceType.pluralLabel(recurrenceInterval.toIntOrNull() ?: 1)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Accent
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.form_does_not_repeat),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }

                            Switch(
                                checked = isRecurring,
                                onCheckedChange = { isRecurring = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Accent,
                                    uncheckedThumbColor = Color.White,
                                    uncheckedTrackColor = Divider
                                )
                            )
                        }

                        AnimatedVisibility(
                            visible = isRecurring,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column {
                                Spacer(modifier = Modifier.height(16.dp))
                                HorizontalDivider(
                                    color = Accent.copy(alpha = 0.15f),
                                    thickness = 1.dp
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = stringResource(R.string.form_repeat_type_header),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RecurrenceType.entries.forEach { type ->
                                        val isTypeSelected = recurrenceType == type
                                        FilterChip(
                                            selected = isTypeSelected,
                                            onClick = { recurrenceType = type },
                                            label = {
                                                Text(
                                                    text = type.name.lowercase()
                                                        .replaceFirstChar { it.uppercase() },
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isTypeSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Accent,
                                                selectedLabelColor = Color.White,
                                                containerColor = Color.Transparent,
                                                labelColor = TextSecondary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isTypeSelected,
                                                borderColor = Divider,
                                                selectedBorderColor = Accent
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = stringResource(R.string.form_repeat_every_header),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            val current = recurrenceInterval.toIntOrNull() ?: 1
                                            if (current > 1) recurrenceInterval = (current - 1).toString()
                                        },
                                        shape = CircleShape,
                                        color = if ((recurrenceInterval.toIntOrNull() ?: 1) > 1)
                                            AccentLight else Divider,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Remove,
                                                contentDescription = stringResource(R.string.form_interval_decrease_cd),
                                                tint = if ((recurrenceInterval.toIntOrNull() ?: 1) > 1)
                                                    Accent else DisabledText,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = AccentLight,
                                        modifier = Modifier
                                            .widthIn(min = 52.dp)
                                            .height(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = recurrenceInterval,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Accent,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = {
                                            val current = recurrenceInterval.toIntOrNull() ?: 1
                                            recurrenceInterval = (current + 1).toString()
                                        },
                                        shape = CircleShape,
                                        color = AccentLight,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = stringResource(R.string.form_interval_increase_cd),
                                                tint = Accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = recurrenceType.pluralLabel(recurrenceInterval.toIntOrNull() ?: 1),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // ════════════════════════════════════════
                // SECTION: SUBTASKS
                // ════════════════════════════════════════
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.form_section_subtasks).uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = TextSecondary
                        )
                        if (!showAddSubtask) {
                            Surface(
                                onClick = { showAddSubtask = true },
                                shape = RoundedCornerShape(8.dp),
                                color = AccentLight
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.form_subtask_add_cd),
                                        tint = Accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.form_subtask_add_label),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Accent
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    SectionCard {
                        if (subtasks.isEmpty() && !showAddSubtask) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = null,
                                    tint = DisabledText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.form_subtask_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DisabledText
                                )
                            }
                        }
                        if (subtasks.isNotEmpty()) {
                            subtasks.forEachIndexed { index, subtask ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = Divider,
                                        thickness = 1.dp,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = Accent.copy(alpha = 0.4f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = subtask.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { subtasks = subtasks.filter { it.id != subtask.id } },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.form_subtask_remove_cd),
                                            tint = Danger.copy(alpha = 0.7f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showAddSubtask,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column {
                                if (subtasks.isNotEmpty()) {
                                    HorizontalDivider(
                                        color = Divider,
                                        thickness = 1.dp,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newSubtaskTitle,
                                        onValueChange = { newSubtaskTitle = it },
                                        modifier = Modifier.weight(1f),
                                        placeholder = { Text(stringResource(R.string.form_new_subtask_hint), color = DisabledText) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Accent,
                                            unfocusedBorderColor = Divider
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (newSubtaskTitle.isNotBlank()) {
                                                subtasks = subtasks + Subtask(
                                                    id = UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE,
                                                    title = newSubtaskTitle.trim()
                                                )
                                                newSubtaskTitle = ""
                                                showAddSubtask = false
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (newSubtaskTitle.isNotBlank()) Accent else Divider
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = stringResource(R.string.form_confirm_cd),
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            showAddSubtask = false
                                            newSubtaskTitle = ""
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(Divider)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.cancel_label),
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (subtasks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${subtasks.size} subtask${if (subtasks.size != 1) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }

                // ════════════════════════════════════════
                // SAVE BUTTON
                // ════════════════════════════════════════
                Column {
                    AnimatedVisibility(
                        visible = isRecurring && selectedDate == null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = Danger.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Danger.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = Danger,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.form_recurring_requires_date),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Danger
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (!canSave) return@Button
                            val reminderTime = if (reminderEnabled && selectedDate != null) {
                                Calendar.getInstance().apply {
                                    timeInMillis = selectedDate!!
                                    set(Calendar.HOUR_OF_DAY, reminderHour)
                                    set(Calendar.MINUTE, reminderMinute)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                            } else null
                            val recurrence = if (isRecurring) {
                                Recurrence(
                                    type = recurrenceType,
                                    interval = recurrenceInterval.toIntOrNull() ?: 1,
                                    endDate = existingTask?.recurrence?.endDate
                                )
                            } else null

                            if (isEditMode) {
                                viewModel.updateTask(
                                    existingTask!!.copy(
                                        title = title,
                                        description = description.takeIf { it.isNotBlank() },
                                        priority = selectedPriority,
                                        category = selectedCategory,
                                        dueDate = selectedDate,
                                        estimatedDuration = estimatedDuration.toIntOrNull(),
                                        subtasks = subtasks,
                                        recurrence = recurrence,
                                        reminderTime = reminderTime
                                    )
                                )
                            } else {
                                viewModel.addTask(
                                    Task(
                                        id = 0,
                                        title = title,
                                        priority = selectedPriority,
                                        category = selectedCategory,
                                        description = description.takeIf { it.isNotBlank() },
                                        dueDate = selectedDate,
                                        estimatedDuration = estimatedDuration.toIntOrNull(),
                                        subtasks = subtasks,
                                        recurrence = recurrence,
                                        reminderTime = reminderTime
                                    )
                                )
                            }
                            navController.popBackStack()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            disabledContainerColor = Divider
                        ),
                        enabled = canSave,
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 0.dp,
                            pressedElevation = 0.dp
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isEditMode) stringResource(R.string.form_save_changes)
                                   else stringResource(R.string.form_create_task),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!canSave && title.isBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.form_title_required_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = DisabledText,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }

    // ── Reminder Time Picker Dialog ───────────────────────────────────────────
    // Use a custom Dialog (not AlertDialog) so the TimePicker clock face is never
    // clipped on small or narrow screens. The Surface owns the padding and shape.
    if (showReminderTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            is24Hour = true
        )
        Dialog(onDismissRequest = { showReminderTimePicker = false }) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.form_reminder_time_dialog_title),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .align(Alignment.Start)
                            .padding(bottom = 20.dp)
                    )
                    TimePicker(state = timePickerState)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showReminderTimePicker = false }) {
                            Text(stringResource(R.string.cancel_label))
                        }
                        TextButton(onClick = {
                            reminderHour = timePickerState.hour
                            reminderMinute = timePickerState.minute
                            showReminderTimePicker = false
                        }) { Text(stringResource(R.string.ok_label)) }
                    }
                }
            }
        }
    }

    // ── Date Picker Dialog ────────────────────────────────────────────────────
    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedDate = datePickerState.selectedDateMillis?.let { utcMs ->
                            val utcCal = Calendar.getInstance(
                                java.util.TimeZone.getTimeZone("UTC")
                            ).apply { timeInMillis = utcMs }
                            Calendar.getInstance().apply {
                                set(utcCal.get(Calendar.YEAR),
                                    utcCal.get(Calendar.MONTH),
                                    utcCal.get(Calendar.DAY_OF_MONTH),
                                    23, 59, 59)
                                set(Calendar.MILLISECOND, 999)
                            }.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.ok_label))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel_label))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
