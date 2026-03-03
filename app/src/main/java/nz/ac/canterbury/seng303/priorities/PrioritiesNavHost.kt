package nz.ac.canterbury.seng303.priorities

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import nz.ac.canterbury.seng303.priorities.ui.theme.*
import nz.ac.canterbury.seng303.priorities.uiLayout.*

@Composable
fun PrioritiesNavHost(
    navController: NavHostController,
    taskViewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Bottom nav is shown only on the top-level destinations
    val topLevelRoutes = setOf(
        Screen.Home.route,
        Screen.TodaysPlan.route,
        Screen.SmartPlan.route,
        Screen.Stats.route
    )
    val showBottomNav = currentRoute in topLevelRoutes

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            if (showBottomNav) {
                SharedBottomNavBar(
                    navController = navController,
                    currentRoute  = currentRoute
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController    = navController,
            startDestination = Screen.Home.route,
            modifier = modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(Screen.Home.route) {
                HomeUI(navController = navController, viewModel = taskViewModel)
            }

            composable(Screen.TodaysPlan.route) {
                TodaysPlanUI(navController = navController, viewModel = taskViewModel)
            }

            composable(Screen.Stats.route) {
                StatsUI(viewModel = taskViewModel)
            }

            composable(Screen.SmartPlan.route) {
                SmartPlanUI(navController = navController, viewModel = taskViewModel)
            }

            composable(Screen.AddTask.route) {
                AddTaskUI(navController = navController, viewModel = taskViewModel)
            }

            composable(
                route     = Screen.EditTask.route,
                arguments = listOf(navArgument("taskId") { type = NavType.LongType })
            ) { backStackEntry ->
                val taskId = backStackEntry.arguments?.getLong("taskId") ?: return@composable
                EditTaskUI(
                    navController = navController,
                    viewModel     = taskViewModel,
                    taskId        = taskId
                )
            }

            composable(Screen.Settings.route) {
                SettingsUI(navController = navController, viewModel = taskViewModel)
            }
        }
    }
}

@Composable
private fun SharedBottomNavBar(
    navController: NavHostController,
    currentRoute:  String?
) {
    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(Screen.Home.route) { saveState = true }
            launchSingleTop = true
            restoreState    = true
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Single hairline divider — replaces the heavy 48dp gradient fade
        HorizontalDivider(
            color     = Divider,
            thickness = 0.5.dp
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface)
                .navigationBarsPadding()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            NavBarTab(
                icon         = Icons.Outlined.Home,
                iconSelected = Icons.Filled.Home,
                label        = "Home",
                isSelected   = currentRoute == Screen.Home.route,
                onClick      = { navigateTab(Screen.Home.route) }
            )

            NavBarTab(
                icon         = Icons.Outlined.CheckCircle,
                iconSelected = Icons.Filled.CheckCircle,
                label        = "Tasks",
                isSelected   = currentRoute == Screen.TodaysPlan.route,
                onClick      = { navigateTab(Screen.TodaysPlan.route) }
            )

            // Centre action — not a destination tab, so no selection state
            AddNavButton(
                onClick = {
                    navController.navigate(Screen.AddTask.route) { launchSingleTop = true }
                }
            )

            NavBarTab(
                icon         = Icons.Outlined.AutoAwesome,
                iconSelected = Icons.Filled.AutoAwesome,
                label        = "Plan",
                isSelected   = currentRoute == Screen.SmartPlan.route,
                onClick      = { navigateTab(Screen.SmartPlan.route) }
            )

            NavBarTab(
                icon         = Icons.Outlined.Analytics,
                iconSelected = Icons.Filled.Analytics,
                label        = "History",
                isSelected   = currentRoute == Screen.Stats.route,
                onClick      = { navigateTab(Screen.Stats.route) }
            )
        }
    }
}

@Composable
private fun NavBarTab(
    icon:         ImageVector,
    iconSelected: ImageVector,
    label:        String,
    isSelected:   Boolean,
    onClick:      () -> Unit
) {
    val iconColor by animateColorAsState(
        targetValue  = if (isSelected) Accent else DisabledText,
        animationSpec = tween(durationMillis = 200),
        label        = "navIconColor_$label"
    )
    val labelColor by animateColorAsState(
        targetValue  = if (isSelected) Accent else TextSecondary,
        animationSpec = tween(durationMillis = 200),
        label        = "navLabelColor_$label"
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue  = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label        = "navIndicatorAlpha_$label"
    )

    Column(
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null,   // suppress ripple — color shift is the feedback
                onClick           = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Accent.copy(alpha = indicatorAlpha))
        )

        Icon(
            imageVector        = if (isSelected) iconSelected else icon,
            contentDescription = label,
            tint               = iconColor,
            modifier           = Modifier.size(22.dp)
        )

        Text(
            text          = label,
            fontSize      = 10.sp,
            fontWeight    = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color         = labelColor,
            letterSpacing = 0.3.sp
        )
    }
}

@Composable
private fun AddNavButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(Accent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector        = Icons.Default.Add,
            contentDescription = "Add Task",
            tint               = Color.White,
            modifier           = Modifier.size(22.dp)
        )
    }
}
