package nz.ac.canterbury.seng303.priorities.uiLayout

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import nz.ac.canterbury.seng303.priorities.*
import nz.ac.canterbury.seng303.priorities.R
import nz.ac.canterbury.seng303.priorities.ui.theme.*

private data class TimeSlotOption(val labelRes: Int, val minutes: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartPlanUI(
    navController: NavHostController,
    viewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    val allTasks by viewModel.tasks.collectAsState()

    val timeSlots = listOf(
        TimeSlotOption(R.string.time_slot_morning,   120),
        TimeSlotOption(R.string.time_slot_afternoon, 180),
        TimeSlotOption(R.string.time_slot_evening,   120),
        TimeSlotOption(R.string.time_slot_full_day,  480)
    )
    var selectedTimeSlot by remember { mutableStateOf(timeSlots[1]) }
    var selectedCategory by remember { mutableStateOf<TaskCategory?>(null) }
    var balanceCategories by remember { mutableStateOf(true) }

    var recommendedTaskIds by remember { mutableStateOf<List<Long>?>(null) }
    val recommendedTasks = remember(allTasks, recommendedTaskIds) {
        recommendedTaskIds?.let { ids ->
            ids.mapNotNull { id -> allTasks.find { it.id == id } }
        }
    }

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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = stringResource(R.string.smart_plan_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Surface),
                    elevation = CardDefaults.cardElevation(0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.smart_plan_available_time),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                timeSlots.take(2).forEach { slot ->
                                    FilterChip(
                                        selected = selectedTimeSlot == slot,
                                        onClick = { selectedTimeSlot = slot },
                                        label = { Text(stringResource(slot.labelRes), fontSize = 12.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Accent,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                timeSlots.drop(2).forEach { slot ->
                                    FilterChip(
                                        selected = selectedTimeSlot == slot,
                                        onClick = { selectedTimeSlot = slot },
                                        label = { Text(stringResource(slot.labelRes), fontSize = 12.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Accent,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = TextSecondary.copy(alpha = 0.15f))

                        Text(
                            text = stringResource(R.string.smart_plan_focus_category),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text(stringResource(R.string.filter_all), fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Indigo,
                                    selectedLabelColor = Color.White
                                )
                            )
                            TaskCategory.entries.forEach { category ->
                                FilterChip(
                                    selected = selectedCategory == category,
                                    onClick = {
                                        selectedCategory =
                                            if (selectedCategory == category) null else category
                                    },
                                    label = { Text(category.displayName, fontSize = 12.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = category.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = if (selectedCategory == category) Color.White
                                                   else category.color
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = category.color,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }

                        HorizontalDivider(color = TextSecondary.copy(alpha = 0.15f))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = balanceCategories,
                                onCheckedChange = { balanceCategories = it },
                                colors = CheckboxDefaults.colors(checkedColor = Accent)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.smart_plan_balance),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }

                        Button(
                            onClick = {
                                recommendedTaskIds = viewModel.generateSmartRecommendations(
                                    availableMinutes  = selectedTimeSlot.minutes,
                                    focusCategory     = selectedCategory,
                                    balanceCategories = balanceCategories
                                ).map { it.id }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent),
                            elevation = ButtonDefaults.buttonElevation(0.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.smart_plan_generate),
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            if (recommendedTasks != null) {
                // Capture as a local non-null val so LazyColumn lambdas don't require !!.
                val planTasks = recommendedTasks
                item {
                    SmartPlanResultHeader(
                        tasks     = planTasks,
                        onDismiss = { recommendedTaskIds = null }
                    )
                }

                if (planTasks.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Surface),
                            elevation = CardDefaults.cardElevation(0.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(R.string.smart_plan_no_tasks),
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(planTasks, key = { it.id }) { task ->
                        ModernTaskCard(
                            task            = task,
                            onToggle        = {
                                val wasIncomplete = !task.isCompleted
                                viewModel.toggleTaskCompleted(task.id)
                                if (wasIncomplete) {
                                    scope.launch {
                                        val result = snackbarHostState.showSnackbar(
                                            message     = "\"${task.title}\" completed",
                                            actionLabel = "Undo",
                                            duration    = SnackbarDuration.Short
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            viewModel.toggleTaskCompleted(task.id)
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
private fun SmartPlanResultHeader(tasks: List<Task>, onDismiss: () -> Unit) {
    val totalMinutes = tasks.sumOf { it.estimatedDuration ?: 60 }
    val timeLabel = if (totalMinutes >= 60) {
        val hours = totalMinutes / 60
        val mins  = totalMinutes % 60
        if (mins == 0) "${hours}h" else "${hours}h ${mins}m"
    } else {
        "${totalMinutes}m"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Accent.copy(alpha = 0.12f)),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.smart_plan_result_header),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Accent
                    )
                    Text(
                        text = "${tasks.size} ${if (tasks.size == 1) "task" else "tasks"}, ~$timeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.smart_plan_clear_cd),
                    tint = TextSecondary
                )
            }
        }
    }
}
