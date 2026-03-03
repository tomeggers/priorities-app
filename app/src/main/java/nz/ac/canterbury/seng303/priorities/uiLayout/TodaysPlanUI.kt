package nz.ac.canterbury.seng303.priorities.uiLayout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import nz.ac.canterbury.seng303.priorities.*
import nz.ac.canterbury.seng303.priorities.R
import nz.ac.canterbury.seng303.priorities.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun TodaysPlanUI(
    navController: NavHostController,
    viewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    val allTasks by viewModel.tasks.collectAsState()
    var selectedFilter by remember { mutableStateOf("All") }
    var searchQuery    by remember { mutableStateOf("") }
    val localFocusManager = LocalFocusManager.current

    val dayVersion      by viewModel.dayVersion.collectAsState()
    val incompleteTasks = remember(allTasks, dayVersion) { viewModel.getIncompleteTasks() }
    val overdueTasks    = remember(incompleteTasks, dayVersion) { incompleteTasks.filter { it.isOverdue() } }

    val chipFilteredTasks = when (selectedFilter) {
        "Overdue"    -> overdueTasks
        "Today"      -> incompleteTasks.filter { it.isDueToday() }
        "This Week"  -> incompleteTasks.filter {
            it.isDueToday() || it.isOverdue() || run {
                val days = it.getDaysUntilDue()
                days != null && days in 1..7
            }
        }
        else -> incompleteTasks
    }

    // Second-pass in-memory search — recomputes only when source list or query changes
    val displayedTasks = remember(chipFilteredTasks, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) chipFilteredTasks
        else chipFilteredTasks.filter { it.title.contains(q, ignoreCase = true) }
    }

    val isSearchActive = searchQuery.trim().isNotEmpty()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        viewModel.error.collect { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(Background, BackgroundGradientEnd)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Text(
                text = stringResource(R.string.all_tasks_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
            )

            OutlinedTextField(
                value         = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 12.dp),
                placeholder = { Text(stringResource(R.string.search_tasks_hint), color = TextSecondary) },
                leadingIcon = {
                    Icon(
                        imageVector        = Icons.Default.Search,
                        contentDescription = null,
                        tint               = TextSecondary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector        = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint               = TextSecondary
                            )
                        }
                    }
                },
                singleLine     = true,
                shape          = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { localFocusManager.clearFocus() }
                )
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickStatCard(
                            title = stringResource(R.string.filter_total),
                            value = incompleteTasks.size.toString(),
                            color = Indigo,
                            modifier = Modifier.weight(1f)
                        )
                        QuickStatCard(
                            title = stringResource(R.string.filter_overdue),
                            value = overdueTasks.size.toString(),
                            color = Danger,
                            modifier = Modifier.weight(1f)
                        )
                        QuickStatCard(
                            title = stringResource(R.string.filter_today),
                            value = incompleteTasks.count { it.isDueToday() }.toString(),
                            color = Warning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Pair(stateKey, displayLabel) — stateKey must match the `when`
                        // branches above; displayLabel is what is shown in the UI.
                        listOf(
                            "All"       to stringResource(R.string.filter_all),
                            "Overdue"   to stringResource(R.string.filter_overdue),
                            "Today"     to stringResource(R.string.filter_today),
                            "This Week" to stringResource(R.string.filter_this_week)
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedFilter == key,
                                onClick  = { selectedFilter = key },
                                label    = { Text(label) },
                                colors   = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Accent,
                                    selectedLabelColor     = Color.White
                                )
                            )
                        }
                    }
                }

                if (displayedTasks.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            colors = CardDefaults.cardColors(containerColor = Surface),
                            shape  = RoundedCornerShape(20.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isSearchActive) "🔍" else "✨",
                                    fontSize = 64.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = when {
                                        isSearchActive          -> "No results for \"${searchQuery.trim()}\""
                                        selectedFilter != "All" -> stringResource(R.string.empty_filter)
                                        else                    -> stringResource(R.string.empty_no_tasks)
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        isSearchActive          -> stringResource(R.string.empty_search_hint)
                                        selectedFilter == "All" -> stringResource(R.string.empty_no_tasks_hint)
                                        else                    -> stringResource(R.string.empty_filter_hint)
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(displayedTasks, key = { it.id }) { task ->
                        ModernTaskCard(
                            task            = task,
                            onToggle        = {
                                val wasIncomplete = !task.isCompleted
                                // Capture primitives before launch so the coroutine
                                // never holds a reference to a potentially-stale Task object.
                                val capturedId    = task.id
                                val capturedTitle = task.title
                                viewModel.toggleTaskCompleted(capturedId)
                                if (wasIncomplete) {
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
                            onToggleSubtask = { subtaskId ->
                                viewModel.toggleSubtaskCompleted(task.id, subtaskId)
                            },
                            onEdit = {
                                navController.navigate(Screen.EditTask.createRoute(task.id)) {
                                    launchSingleTop = true
                                }
                            },
                            onDelete = { viewModel.deleteTask(task.id) }
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }
}

@Composable
fun QuickStatCard(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.height(80.dp),
        shape    = RoundedCornerShape(16.dp),
        colors   = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
fun ModernTaskCard(
    task: Task,
    onToggle: () -> Unit,
    onToggleSubtask: (Long) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember(task.id) { mutableStateOf(false) }
    var showDeleteDialog by remember(task.id) { mutableStateOf(false) }
    val dateFormatter = SimpleDateFormat("MMM dd", Locale.getDefault())

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title  = { Text(stringResource(R.string.delete_task_title), fontWeight = FontWeight.Bold) },
            text   = { Text("\"${task.title}\" will be permanently removed.") },
            confirmButton = {
                Button(
                    onClick = { onDelete(); showDeleteDialog = false },
                    colors  = ButtonDefaults.buttonColors(containerColor = Danger)
                ) { Text(stringResource(R.string.delete_label), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel_label))
                }
            }
        )
    }

    Card(
        modifier  = modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(20.dp),
        colors    = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.Top
                ) {
                    Checkbox(
                        checked  = task.isCompleted,
                        onCheckedChange = { onToggle() },
                        colors   = CheckboxDefaults.colors(checkedColor = Success)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment     = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.background(
                                    task.category.color.copy(alpha = 0.15f),
                                    RoundedCornerShape(6.dp)
                                )
                            ) {
                                Text(
                                    text = task.category.displayName,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = task.category.color,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            val priorityColor = when (task.getComputedPriority()) {
                                Priority.HIGH   -> Danger
                                Priority.MEDIUM -> Warning
                                Priority.LOW    -> Success
                            }
                            Box(
                                modifier = Modifier.background(
                                    priorityColor.copy(alpha = 0.15f),
                                    RoundedCornerShape(6.dp)
                                )
                            ) {
                                Text(
                                    text = task.getComputedPriority().name,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = priorityColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment     = Alignment.CenterVertically
                        ) {
                            if (task.dueDate != null) {
                                Row(
                                    verticalAlignment     = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector        = Icons.Default.DateRange,
                                        contentDescription = null,
                                        tint = if (task.isOverdue()) Danger else TextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    val dueDateLabel = if (task.isOverdue()) {
                                        val daysLate = -(task.getDaysUntilDue() ?: 0)
                                        if (daysLate <= 0) "Overdue today"
                                        else if (daysLate == 1) "1 day overdue"
                                        else "$daysLate days overdue"
                                    } else {
                                        dateFormatter.format(Date(task.dueDate))
                                    }
                                    Text(
                                        text = dueDateLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (task.isOverdue()) Danger else TextSecondary,
                                        fontWeight = if (task.isOverdue()) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }

                            if (task.estimatedDuration != null) {
                                Row(
                                    verticalAlignment     = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector        = Icons.Default.Timer,
                                        contentDescription = null,
                                        tint     = TextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text  = "${task.estimatedDuration}m",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            if (task.subtasks.isNotEmpty()) {
                                val completedSubtasks = task.subtasks.count { it.isCompleted }
                                Row(
                                    verticalAlignment     = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector        = Icons.AutoMirrored.Filled.List,
                                        contentDescription = null,
                                        tint     = TextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text  = "$completedSubtasks/${task.subtasks.size}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector        = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.edit_cd),
                            tint     = Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick  = { showDeleteDialog = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector        = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_cd),
                            tint     = Danger,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (task.subtasks.isNotEmpty() || task.description != null) {
                        IconButton(
                            onClick  = { expanded = !expanded },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Default.KeyboardArrowUp
                                              else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (expanded) stringResource(R.string.collapse_cd)
                                                     else stringResource(R.string.expand_cd),
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 56.dp, top = 8.dp)) {
                    task.description?.let { desc ->
                        Text(
                            text  = desc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (task.subtasks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            task.subtasks.forEach { subtask ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = subtask.isCompleted,
                                        onCheckedChange = { onToggleSubtask(subtask.id) },
                                        modifier = Modifier.size(20.dp),
                                        colors = CheckboxDefaults.colors(checkedColor = Success)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text  = subtask.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        textDecoration = if (subtask.isCompleted) TextDecoration.LineThrough else null
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
