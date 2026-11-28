package com.ccreminder.app.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ccreminder.app.data.remote.ApiClient
import com.ccreminder.app.notifications.BillNotificationHelper
import com.ccreminder.app.notifications.BillReminderScheduler
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    apiClient: ApiClient,
    onLoggedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val currentUrl by apiClient.baseUrl.collectAsState()
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }

    var localNotifEnabled by remember { mutableStateOf(BillNotificationHelper.isEnabled(context)) }
    var reminderHour by remember { mutableIntStateOf(BillNotificationHelper.getReminderHour(context)) }
    var reminderMinute by remember { mutableIntStateOf(BillNotificationHelper.getReminderMinute(context)) }
    var frequencyPerDay by remember { mutableIntStateOf(BillNotificationHelper.getFrequencyPerDay(context)) }
    var onlyDueUnder3Days by remember { mutableStateOf(BillNotificationHelper.isOnlyDueUnder3Days(context)) }
    var showTimePicker by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            if (granted) {
                BillReminderScheduler.reschedule(context)
                BillNotificationHelper.sendTestNotification(context)
                snackbarHostState.showSnackbar("Notifications enabled")
            } else {
                snackbarHostState.showSnackbar("Notification permission denied")
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium)

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Notifications", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Background Bill Reminders", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Check unpaid bills on schedule and notify",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = localNotifEnabled,
                            onCheckedChange = { checked ->
                                localNotifEnabled = checked
                                BillNotificationHelper.setEnabled(context, checked)
                                BillReminderScheduler.reschedule(context)
                                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !BillNotificationHelper.hasPermission(context)
                                ) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        )
                    }

                    if (localNotifEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Reminder Time", style = MaterialTheme.typography.bodyLarge)
                                val amPm = if (reminderHour < 12) "AM" else "PM"
                                val displayHour = when {
                                    reminderHour == 0 -> 12
                                    reminderHour > 12 -> reminderHour - 12
                                    else -> reminderHour
                                }
                                Text(
                                    String.format(Locale.getDefault(), "%02d:%02d %s", displayHour, reminderMinute, amPm),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            OutlinedButton(onClick = { showTimePicker = true }) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Change Time")
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("How often per day", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1 to "1x / day", 2 to "2x / day", 3 to "3x / day").forEach { (freq, label) ->
                                    FilterChip(
                                        selected = frequencyPerDay == freq,
                                        onClick = {
                                            frequencyPerDay = freq
                                            BillNotificationHelper.setFrequencyPerDay(context, freq)
                                            BillReminderScheduler.reschedule(context)
                                            scope.launch { snackbarHostState.showSnackbar("Reminder schedule updated ($label)") }
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Only if due < 3 days", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Notify only for bills due in less than 3 days or overdue",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = onlyDueUnder3Days,
                                onCheckedChange = { checked ->
                                    onlyDueUnder3Days = checked
                                    BillNotificationHelper.setOnlyDueUnder3Days(context, checked)
                                    BillReminderScheduler.reschedule(context)
                                }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !BillNotificationHelper.hasPermission(context)
                            ) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                BillNotificationHelper.sendTestNotification(context)
                                scope.launch { snackbarHostState.showSnackbar("Test notification sent") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.NotificationsActive, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Send Test Local Notification")
                    }
                    Text(
                        "For server-side background push alerts, configure your topic under Cards → Ntfy Alerts.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Backend Server", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                if (apiClient.updateBaseUrl(urlInput)) {
                                    snackbarHostState.showSnackbar("Server URL updated")
                                } else {
                                    snackbarHostState.showSnackbar("Invalid URL")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Server URL") }
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        apiClient.safeCall { it.logout() }
                        apiClient.setAuthenticated(false)
                        BillReminderScheduler.reschedule(context)
                        onLoggedOut()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Set Reminder Time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                Button(onClick = {
                    reminderHour = timePickerState.hour
                    reminderMinute = timePickerState.minute
                    BillNotificationHelper.setReminderTime(context, reminderHour, reminderMinute)
                    BillReminderScheduler.reschedule(context)
                    showTimePicker = false
                    scope.launch { snackbarHostState.showSnackbar("Reminder time saved") }
                }) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }
}
