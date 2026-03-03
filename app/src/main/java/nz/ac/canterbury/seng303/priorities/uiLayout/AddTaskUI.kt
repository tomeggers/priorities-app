package nz.ac.canterbury.seng303.priorities.uiLayout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import nz.ac.canterbury.seng303.priorities.TaskViewModel

@Composable
fun AddTaskUI(
    navController: NavHostController,
    viewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    TaskFormUI(navController = navController, viewModel = viewModel, existingTask = null, modifier = modifier)
}
