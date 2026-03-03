package nz.ac.canterbury.seng303.priorities.uiLayout

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import nz.ac.canterbury.seng303.priorities.R
import nz.ac.canterbury.seng303.priorities.TaskViewModel
import nz.ac.canterbury.seng303.priorities.ui.theme.*

private enum class PendingAction { CLEAR_COMPLETED, DELETE_INCOMPLETE, FULL_RESET }

private data class ConfirmSheetConfig(
    val title:        String,
    val message:      String,
    val confirmLabel: String,
    val confirmColor: Color,
    val onConfirm:    () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsUI(
    navController: NavHostController,
    viewModel:     TaskViewModel
) {
    val context        = LocalContext.current
    val themeController = LocalThemeController.current
    val tasks          by viewModel.tasks.collectAsState()
    val completedTasks  = tasks.filter { it.isCompleted }
    val incompleteTasks = tasks.filter { !it.isCompleted }

    val notifPrefs = context.getSharedPreferences("priorities_prefs", Context.MODE_PRIVATE)
    var taskRemindersEnabled by remember {
        mutableStateOf(notifPrefs.getBoolean("notif_task_reminders_enabled", true))
    }
    var inactivityEnabled by remember {
        mutableStateOf(notifPrefs.getBoolean("notif_inactivity_enabled", true))
    }
    var pendingAction by remember { mutableStateOf<PendingAction?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Background, BackgroundGradientEnd)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Row(
                modifier          = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick  = { navController.popBackStack() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector        = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_cd),
                        tint               = TextPrimary,
                        modifier           = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text       = stringResource(R.string.settings_title),
                    fontSize   = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color      = TextPrimary
                )
            }

            SettingsSection(title = stringResource(R.string.settings_appearance)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = themeController.preference == ThemePreference.SYSTEM,
                        onClick  = { themeController.setPreference(ThemePreference.SYSTEM) },
                        shape    = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
                    ) { Text(stringResource(R.string.theme_system)) }
                    SegmentedButton(
                        selected = themeController.preference == ThemePreference.LIGHT,
                        onClick  = { themeController.setPreference(ThemePreference.LIGHT) },
                        shape    = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
                    ) { Text(stringResource(R.string.theme_light)) }
                    SegmentedButton(
                        selected = themeController.preference == ThemePreference.DARK,
                        onClick  = { themeController.setPreference(ThemePreference.DARK) },
                        shape    = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
                    ) { Text(stringResource(R.string.theme_dark)) }
                }
            }

            SettingsSection(title = stringResource(R.string.settings_notifications)) {
                SwitchRow(
                    label       = stringResource(R.string.notif_task_reminders_label),
                    description = stringResource(R.string.notif_task_reminders_desc_ui),
                    checked     = taskRemindersEnabled,
                    onCheckedChange = { checked ->
                        taskRemindersEnabled = checked
                        notifPrefs.edit().putBoolean("notif_task_reminders_enabled", checked).apply()
                    }
                )
                HorizontalDivider(color = Divider, thickness = 0.5.dp)
                SwitchRow(
                    label       = stringResource(R.string.notif_inactivity_label),
                    description = stringResource(R.string.notif_inactivity_desc_ui),
                    checked     = inactivityEnabled,
                    onCheckedChange = { checked ->
                        inactivityEnabled = checked
                        notifPrefs.edit().putBoolean("notif_inactivity_enabled", checked).apply()
                    }
                )
            }

            SettingsSection(title = stringResource(R.string.settings_legal)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://tomeggers.github.io/priorities-privacy.html")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        .padding(vertical = 14.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text       = stringResource(R.string.privacy_policy_label),
                        fontSize   = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color      = TextPrimary
                    )
                    Icon(
                        imageVector        = Icons.Outlined.OpenInNew,
                        contentDescription = null,
                        tint               = DisabledText,
                        modifier           = Modifier.size(16.dp)
                    )
                }
            }

            SettingsSection(title = stringResource(R.string.settings_data)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick  = { pendingAction = PendingAction.CLEAR_COMPLETED },
                        modifier = Modifier.fillMaxWidth(),
                        shape    = RoundedCornerShape(12.dp),
                        colors   = ButtonDefaults.outlinedButtonColors(contentColor = Warning),
                        border   = BorderStroke(1.dp, Warning.copy(alpha = 0.5f))
                    ) {
                        Text(stringResource(R.string.action_clear_completed), fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick  = { pendingAction = PendingAction.DELETE_INCOMPLETE },
                        modifier = Modifier.fillMaxWidth(),
                        shape    = RoundedCornerShape(12.dp),
                        colors   = ButtonDefaults.outlinedButtonColors(contentColor = Warning),
                        border   = BorderStroke(1.dp, Warning.copy(alpha = 0.5f))
                    ) {
                        Text(stringResource(R.string.action_delete_all_incomplete), fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick   = { pendingAction = PendingAction.FULL_RESET },
                        modifier  = Modifier.fillMaxWidth(),
                        shape     = RoundedCornerShape(12.dp),
                        colors    = ButtonDefaults.buttonColors(
                            containerColor = Danger,
                            contentColor   = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Text(stringResource(R.string.action_full_reset), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Text(
                text      = stringResource(R.string.app_version_footer),
                fontSize  = 12.sp,
                color     = TextSecondary,
                textAlign = TextAlign.Center,
                modifier  = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )
        }
    }

    val deleteLabel   = stringResource(R.string.delete_label)
    val resetLabel    = stringResource(R.string.action_reset)
    val clearTitle    = stringResource(R.string.dialog_clear_completed_title)
    val deleteTitle   = stringResource(R.string.dialog_delete_tasks_title)
    val resetTitle    = stringResource(R.string.dialog_full_reset_title)

    val config: ConfirmSheetConfig? = pendingAction?.let { action ->
        when (action) {
            PendingAction.CLEAR_COMPLETED -> {
                val n = completedTasks.size
                val s = if (n == 1) "" else "s"
                ConfirmSheetConfig(
                    title        = clearTitle,
                    message      = "This will permanently delete $n completed task$s. This cannot be undone.",
                    confirmLabel = deleteLabel,
                    confirmColor = Warning,
                    onConfirm    = { viewModel.clearCompletedTasks(); pendingAction = null }
                )
            }
            PendingAction.DELETE_INCOMPLETE -> {
                val n = incompleteTasks.size
                val s = if (n == 1) "" else "s"
                ConfirmSheetConfig(
                    title        = deleteTitle,
                    message      = "This will permanently delete $n incomplete task$s. Completed history is kept. This cannot be undone.",
                    confirmLabel = deleteLabel,
                    confirmColor = Warning,
                    onConfirm    = { viewModel.deleteAllIncompleteTasks(); pendingAction = null }
                )
            }
            PendingAction.FULL_RESET -> {
                val n  = tasks.size
                val s  = if (n == 1) "" else "s"
                val nc = completedTasks.size
                val ni = incompleteTasks.size
                val completedPart = if (nc > 0) ", $nc completed" else ""
                ConfirmSheetConfig(
                    title        = resetTitle,
                    message      = "This will permanently delete ALL $n task$s ($ni incomplete$completedPart) and clear timer state. Theme settings are kept. This cannot be undone.",
                    confirmLabel = resetLabel,
                    confirmColor = Danger,
                    onConfirm    = { viewModel.resetAllData(); pendingAction = null }
                )
            }
        }
    }

    config?.let {
        ConfirmDeleteSheet(
            title        = it.title,
            message      = it.message,
            confirmLabel = it.confirmLabel,
            confirmColor = it.confirmColor,
            onConfirm    = it.onConfirm,
            onDismiss    = { pendingAction = null }
        )
    }
}

@Composable
private fun SettingsSection(
    title:   String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text          = title.uppercase(),
            fontSize      = 11.sp,
            fontWeight    = FontWeight.SemiBold,
            color         = DisabledText,
            letterSpacing = 1.2.sp
        )
        Card(
            modifier  = Modifier.fillMaxWidth(),
            shape     = RoundedCornerShape(16.dp),
            colors    = CardDefaults.cardColors(containerColor = Surface),
            border    = BorderStroke(1.dp, Divider),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SwitchRow(
    label:           String,
    description:     String,
    checked:         Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text       = label,
                fontSize   = 15.sp,
                fontWeight = FontWeight.Medium,
                color      = TextPrimary
            )
            Text(
                text       = description,
                fontSize   = 12.sp,
                color      = TextSecondary,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked         = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmDeleteSheet(
    title:        String,
    message:      String,
    confirmLabel: String,
    confirmColor: Color,
    onConfirm:    () -> Unit,
    onDismiss:    () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState       = sheetState,
        containerColor   = Surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text       = title,
                fontSize   = 18.sp,
                fontWeight = FontWeight.Bold,
                color      = TextPrimary
            )
            Text(
                text       = message,
                fontSize   = 14.sp,
                color      = TextSecondary,
                lineHeight = 20.sp
            )
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick  = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape    = RoundedCornerShape(12.dp),
                    colors   = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    border   = BorderStroke(1.dp, Divider)
                ) {
                    Text(stringResource(R.string.cancel_label), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick   = onConfirm,
                    modifier  = Modifier.weight(1f),
                    shape     = RoundedCornerShape(12.dp),
                    colors    = ButtonDefaults.buttonColors(
                        containerColor = confirmColor,
                        contentColor   = Color.White
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text(confirmLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
