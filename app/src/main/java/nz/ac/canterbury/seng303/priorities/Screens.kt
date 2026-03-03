package nz.ac.canterbury.seng303.priorities

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object AddTask : Screen("add_task")
    object Stats : Screen("stats")
    object TodaysPlan : Screen("todays_plan")
    object SmartPlan : Screen("smart_plan")
    object EditTask : Screen("edit_task/{taskId}") {
        fun createRoute(taskId: Long) = "edit_task/$taskId"
    }
    object Settings : Screen("settings")
}
