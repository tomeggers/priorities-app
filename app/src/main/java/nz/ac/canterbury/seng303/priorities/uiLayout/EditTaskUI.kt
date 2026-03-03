package nz.ac.canterbury.seng303.priorities.uiLayout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import nz.ac.canterbury.seng303.priorities.TaskViewModel

@Composable
fun EditTaskUI(
    navController: NavHostController,
    viewModel: TaskViewModel,
    taskId: Long,
    modifier: Modifier = Modifier
) {
    val allTasks by viewModel.tasks.collectAsState()
    val task = allTasks.find { it.id == taskId }

    if (task == null) {
        LaunchedEffect(Unit) { navController.popBackStack() }
        return
    }

    TaskFormUI(navController = navController, viewModel = viewModel, existingTask = task, modifier = modifier)
}
