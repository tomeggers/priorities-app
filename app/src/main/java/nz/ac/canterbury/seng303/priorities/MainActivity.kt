package nz.ac.canterbury.seng303.priorities

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.rememberNavController
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import nz.ac.canterbury.seng303.priorities.database.TaskDatabase
import nz.ac.canterbury.seng303.priorities.database.TaskRepository
import nz.ac.canterbury.seng303.priorities.ui.theme.LocalThemeController
import nz.ac.canterbury.seng303.priorities.ui.theme.PrioritiesTheme
import nz.ac.canterbury.seng303.priorities.ui.theme.ThemeController
import nz.ac.canterbury.seng303.priorities.ui.theme.ThemePreference
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private lateinit var taskViewModel: TaskViewModel

    // Compose-observable flag set synchronously in onCreate() before setContent(),
    // then read inside the Compose tree. Using mutableStateOf here (rather than
    // remember{}) means the initial value set before setContent is preserved through
    // the first composition without needing to pass it as a parameter.
    private var showNotifRationale by mutableStateOf(false)

    companion object {
        private const val THEME_PREFS    = "theme_prefs"
        private const val KEY_THEME_PREF = "theme_preference"
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, getString(R.string.notif_disabled_toast), Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when {
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED -> {
                }
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) -> {
                    // User denied once before — show the Compose rationale dialog (built
                    // inside setContent below) once the Compose tree is ready.
                    showNotifRationale = true
                }
                else -> {
                    // First time asking, or permanently denied (launcher handles the latter
                    // gracefully by immediately returning granted=false to the callback).
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }

        // Create notification channels once at app start so they are always
        // registered before any receiver or worker tries to post to them.
        val notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(
            NotificationChannel(
                ReminderReceiver.CHANNEL_ID,
                getString(R.string.notif_channel_reminders_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = getString(R.string.notif_channel_reminders_desc) }
        )
        notificationManager.createNotificationChannel(
            NotificationChannel(
                "timer_running",
                getString(R.string.notif_channel_timer_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = getString(R.string.notif_channel_timer_desc) }
        )
        notificationManager.createNotificationChannel(
            NotificationChannel(
                InactivityWorker.CHANNEL_ID,
                getString(R.string.notif_channel_inactivity_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = getString(R.string.notif_channel_inactivity_desc) }
        )

        // Record that the user opened the app right now so InactivityWorker
        // can calculate how long ago the last visit was.
        getSharedPreferences(InactivityWorker.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(InactivityWorker.KEY_LAST_OPENED, System.currentTimeMillis())
            .apply()

        // KEEP means: if a job with this name already exists, leave it alone —
        // we don't want to restart the countdown on every launch.
        val inactivityWork = PeriodicWorkRequestBuilder<InactivityWorker>(12, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            InactivityWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            inactivityWork
        )

        val database = TaskDatabase.getDatabase(applicationContext)
        val repository = TaskRepository(database)
        taskViewModel = ViewModelProvider(
            this,
            TaskViewModel.Factory(application, repository)
        )[TaskViewModel::class.java]

        setContent {
            val themeState = remember {
                mutableStateOf(
                    runCatching {
                        ThemePreference.valueOf(
                            getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE)
                                .getString(KEY_THEME_PREF, ThemePreference.SYSTEM.name)!!
                        )
                    }.getOrDefault(ThemePreference.SYSTEM)
                )
            }
            val themeController = remember(themeState.value) {
                ThemeController(
                    preference    = themeState.value,
                    setPreference = { pref ->
                        themeState.value = pref
                        getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE)
                            .edit()
                            .putString(KEY_THEME_PREF, pref.name)
                            .apply()
                    }
                )
            }
            CompositionLocalProvider(LocalThemeController provides themeController) {
                PrioritiesTheme(themePreference = themeState.value) {
                    val navController = rememberNavController()

                    PrioritiesNavHost(
                        navController = navController,
                        taskViewModel = taskViewModel,
                        modifier      = Modifier.fillMaxSize()
                    )

                    // Material3 rationale dialog for POST_NOTIFICATIONS. Shown only
                    // when the user previously denied the permission once and the system
                    // asks us to explain why we need it before requesting again.
                    if (showNotifRationale) {
                        AlertDialog(
                            onDismissRequest = { showNotifRationale = false },
                            title   = { Text(stringResource(R.string.notif_permission_dialog_title)) },
                            text    = { Text(stringResource(R.string.notif_permission_dialog_message)) },
                            confirmButton = {
                                Button(onClick = {
                                    showNotifRationale = false
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                }) {
                                    Text(stringResource(R.string.notif_permission_allow))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showNotifRationale = false }) {
                                    Text(stringResource(R.string.notif_permission_no_thanks))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
