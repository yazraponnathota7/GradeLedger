package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AccessAlarm
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.REMINDER_MINUTE_OPTIONS
import com.example.data.TIMETABLE_DAYS
import com.example.data.TimetablePeriod
import com.example.data.TimetableScheduleHelper
import com.example.data.TimetableSettings
import com.example.data.TimetableTimeSlot
import com.example.reminder.TimetableAlarmScheduler
import com.example.ui.theme.AmberDark
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberSoftBorder
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.IndigoDark
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.IndigoSoftBorder
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoseError
import com.example.ui.theme.RoseSoft
import com.example.ui.theme.RoseSoftBorder
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate900
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceMuted
import com.example.ui.theme.TabularNumericStyle
import kotlinx.coroutines.delay
import java.util.Calendar

private data class SelectedTimetableCell(
    val dayKey: String,
    val periodIndex: Int,
    val period: TimetablePeriod
)

private enum class CellDialogMode {
    MENU,
    EDIT_NAME,
    SET_REMINDER
}

@Composable
fun ReminderScreen(
    uiState: AcademicUiState,
    onUploadTimetable: (Uri) -> Unit,
    onDismissTimetableError: () -> Unit,
    onUpdateGlobalReminder: (Int?) -> Unit,
    onEditPeriodSubject: (dayKey: String, periodIndex: Int, period: TimetablePeriod, newName: String) -> Unit,
    onUpdatePeriodReminder: (dayKey: String, periodIndex: Int, period: TimetablePeriod, customMinutes: Int?) -> Unit,
    onPermissionsUpdated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedCell by remember { mutableStateOf<SelectedTimetableCell?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    var canExactAlarm by remember {
        mutableStateOf(TimetableAlarmScheduler.canScheduleExactAlarms(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        canExactAlarm = TimetableAlarmScheduler.canScheduleExactAlarms(context)
        if (granted) {
            onPermissionsUpdated()
        }
    }

    val timetablePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            onUploadTimetable(uri)
        }
    }

    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val todayKey = TimetableScheduleHelper.dayKeyFromCalendarDay(cal.get(Calendar.DAY_OF_WEEK))
    val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val hasSchedule = TimetableScheduleHelper.hasAnyPeriods(uiState.timetable)
    val timeSlots = remember(uiState.timetable) {
        TimetableScheduleHelper.uniqueTimeSlots(uiState.timetable)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SlateBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar with title and Upload Timetable button
            item(key = "reminder_top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reminder",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Slate900
                        )
                        Text(
                            text = "Live weekly timetable & alerts",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate500
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            timetablePickerLauncher.launch(
                                arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf")
                            )
                        },
                        enabled = !uiState.isParsingTimetable,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = IndigoPrimary,
                            contentColor = PureWhite
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("upload_timetable_button")
                    ) {
                        if (uiState.isParsingTimetable) {
                            CircularProgressIndicator(
                                color = PureWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Parsing...", maxLines = 1, softWrap = false)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = "Upload Timetable",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Upload Timetable",
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // Parsing banner
            if (uiState.isParsingTimetable) {
                item(key = "parsing_banner") {
                    Surface(
                        color = IndigoSoft,
                        border = BorderStroke(1.dp, IndigoSoftBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = IndigoPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Reading timetable schedule...",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = IndigoDark
                                )
                                Text(
                                    text = "Extracting periods for Monday to Saturday",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate600
                                )
                            }
                        }
                    }
                }
            }

            // AI Error banner
            if (!uiState.timetableError.isNullOrBlank()) {
                item(key = "timetable_error_banner") {
                    Surface(
                        color = RoseSoft,
                        border = BorderStroke(1.dp, RoseSoftBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("timetable_error_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Timetable error",
                                tint = RoseError,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = uiState.timetableError,
                                style = MaterialTheme.typography.bodySmall,
                                color = RoseError,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissTimetableError,
                                modifier = Modifier.testTag("dismiss_timetable_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Dismiss error",
                                    tint = RoseError,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Notification permission notice (Android 13+)
            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item(key = "notification_permission_banner") {
                    Surface(
                        color = AmberSoft,
                        border = BorderStroke(1.dp, AmberSoftBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = AmberDark,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Enable notifications to receive class reminders before each period.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate900,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                },
                                modifier = Modifier.testTag("grant_notifications_button")
                            ) {
                                Text("Enable", color = IndigoPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else if (!canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item(key = "exact_alarm_notice") {
                    Surface(
                        color = IndigoSoft,
                        border = BorderStroke(1.dp, IndigoSoftBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccessAlarm,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Exact alarms are off; alerts may arrive a few minutes late.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate700,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    runCatching { context.startActivity(intent) }
                                },
                                modifier = Modifier.testTag("enable_exact_alarm_button")
                            ) {
                                Text("Allow", color = IndigoPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Global Reminder ("All Periods") selector
            item(key = "global_reminder_card") {
                GlobalReminderSelectorCard(
                    settings = uiState.timetableSettings,
                    onSelectMinutes = { minutes ->
                        if (minutes != null &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !hasNotificationPermission
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onUpdateGlobalReminder(minutes)
                    }
                )
            }

            // Weekly Timetable Grid or Empty State
            if (!hasSchedule) {
                item(key = "empty_timetable") {
                    EmptyTimetableCard(
                        onUploadClick = {
                            timetablePickerLauncher.launch(
                                arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf")
                            )
                        }
                    )
                }
            } else {
                item(key = "timetable_grid_hint") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = Slate500,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Tap any cell to rename or set a custom reminder. Scroll sideways for all days.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate500
                        )
                    }
                }

                item(key = "weekly_grid") {
                    WeeklyTimetableGrid(
                        timetable = uiState.timetable,
                        timeSlots = timeSlots,
                        settings = uiState.timetableSettings,
                        todayKey = todayKey,
                        nowMinutes = nowMinutes,
                        onCellClick = { dayKey, periodIndex, period ->
                            selectedCell = SelectedTimetableCell(dayKey, periodIndex, period)
                        }
                    )
                }
            }
        }
    }

    selectedCell?.let { cell ->
        TimetableCellActionDialog(
            period = cell.period,
            globalMinutes = uiState.timetableSettings.globalReminderMinutes,
            onDismiss = { selectedCell = null },
            onEditNameConfirm = { newName ->
                onEditPeriodSubject(cell.dayKey, cell.periodIndex, cell.period, newName)
                selectedCell = null
            },
            onSetReminderConfirm = { customMinutes ->
                if (customMinutes != null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !hasNotificationPermission
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onUpdatePeriodReminder(cell.dayKey, cell.periodIndex, cell.period, customMinutes)
                selectedCell = null
            }
        )
    }
}

@Composable
private fun GlobalReminderSelectorCard(
    settings: TimetableSettings,
    onSelectMinutes: (Int?) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val savedMinutes = settings.globalReminderMinutes?.takeIf { it in 1..180 }
    var isEnabled by remember { mutableStateOf(savedMinutes != null) }
    var minutesInput by remember { mutableStateOf((savedMinutes ?: 10).toString()) }

    LaunchedEffect(savedMinutes) {
        if (savedMinutes != null) {
            isEnabled = true
            minutesInput = savedMinutes.toString()
        } else {
            isEnabled = false
        }
    }

    val parsedMinutes = minutesInput.toIntOrNull()
    val isValidInput = parsedMinutes != null && parsedMinutes in 1..180
    val statusText = if (savedMinutes != null) "$savedMinutes min before" else "Off"

    Surface(
        color = PureWhite,
        border = BorderStroke(1.dp, SlateBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("global_reminder_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = if (isEnabled) IndigoSoft else SlateSurfaceMuted,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isEnabled) {
                                    Icons.Filled.NotificationsActive
                                } else {
                                    Icons.Outlined.NotificationsOff
                                },
                                contentDescription = null,
                                tint = if (isEnabled) IndigoPrimary else Slate500,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Global Reminder (All Periods)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (savedMinutes != null) IndigoPrimary else Slate500,
                            modifier = Modifier.testTag("global_reminder_status_text")
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Switch(
                    checked = isEnabled,
                    onCheckedChange = { checked ->
                        isEnabled = checked
                        if (!checked) {
                            focusManager.clearFocus()
                            onSelectMinutes(null)
                        } else if (minutesInput.toIntOrNull()?.takeIf { it in 1..180 } == null) {
                            minutesInput = "10"
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PureWhite,
                        checkedTrackColor = IndigoPrimary,
                        uncheckedThumbColor = PureWhite,
                        uncheckedTrackColor = Slate400,
                        uncheckedBorderColor = SlateBorder
                    ),
                    modifier = Modifier.testTag("global_reminder_switch")
                )
            }

            AnimatedVisibility(visible = isEnabled) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = SlateSurfaceMuted,
                            border = BorderStroke(1.dp, SlateBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val current = (minutesInput.toIntOrNull() ?: 10).coerceIn(1, 180)
                                        minutesInput = (current - 1).coerceAtLeast(1).toString()
                                    },
                                    enabled = (parsedMinutes ?: 10) > 1,
                                    modifier = Modifier.testTag("global_reminder_decrement_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = "Decrease minutes",
                                        tint = if ((parsedMinutes ?: 10) > 1) Slate900 else Slate400,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                OutlinedTextField(
                                    value = minutesInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(3)
                                        minutesInput = digits
                                    },
                                    singleLine = true,
                                    textStyle = TabularNumericStyle.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        color = Slate900
                                    ),
                                    suffix = {
                                        Text(
                                            text = "min",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Slate500
                                        )
                                    },
                                    isError = minutesInput.isNotEmpty() && !isValidInput,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (isValidInput && parsedMinutes != null) {
                                                focusManager.clearFocus()
                                                onSelectMinutes(parsedMinutes)
                                            }
                                        }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = PureWhite,
                                        unfocusedContainerColor = PureWhite,
                                        focusedBorderColor = IndigoPrimary,
                                        unfocusedBorderColor = SlateBorder,
                                        errorBorderColor = RoseError
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .width(96.dp)
                                        .testTag("global_reminder_minutes_input")
                                )

                                IconButton(
                                    onClick = {
                                        val current = (minutesInput.toIntOrNull() ?: 10).coerceIn(1, 180)
                                        minutesInput = (current + 1).coerceAtMost(180).toString()
                                    },
                                    enabled = (parsedMinutes ?: 10) < 180,
                                    modifier = Modifier.testTag("global_reminder_increment_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Increase minutes",
                                        tint = if ((parsedMinutes ?: 10) < 180) Slate900 else Slate400,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Button(
                            onClick = {
                                if (isValidInput && parsedMinutes != null) {
                                    focusManager.clearFocus()
                                    onSelectMinutes(parsedMinutes)
                                }
                            },
                            enabled = isValidInput,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = IndigoPrimary,
                                contentColor = PureWhite
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("global_reminder_save_button")
                        ) {
                            Text(
                                text = "Save",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (minutesInput.isNotEmpty() && !isValidInput) {
                            "Enter a value between 1 and 180 minutes."
                        } else {
                            "Applies to non-leisure classes unless a period has its own reminder."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (minutesInput.isNotEmpty() && !isValidInput) RoseError else Slate500
                    )
                }
            }

            if (!isEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Applies to non-leisure classes unless a period has its own reminder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate500
                )
            }
        }
    }
}

@Composable
private fun WeeklyTimetableGrid(
    timetable: Map<String, List<TimetablePeriod>>,
    timeSlots: List<TimetableTimeSlot>,
    settings: TimetableSettings,
    todayKey: String?,
    nowMinutes: Int,
    onCellClick: (dayKey: String, periodIndex: Int, period: TimetablePeriod) -> Unit
) {
    val timeColWidth = 76.dp
    val dayColWidth = 126.dp
    val slotRowHeight = 78.dp
    val dividerThickness = 1.dp
    val horizontalScrollState = rememberScrollState()

    Surface(
        color = PureWhite,
        border = BorderStroke(1.dp, SlateBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_timetable_grid")
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Sticky Time Column (deduplicated, chronologically sorted standard slots)
            Column(modifier = Modifier.width(timeColWidth)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(SlateSurfaceMuted)
                ) {
                    Text(
                        text = "TIME",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Slate600
                    )
                }
                HorizontalDivider(thickness = dividerThickness, color = SlateBorder)
                timeSlots.forEachIndexed { idx, slot ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(slotRowHeight)
                            .background(SlateSurfaceMuted)
                            .padding(horizontal = 4.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = slot.startTime,
                                style = TabularNumericStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Slate900,
                                maxLines = 1
                            )
                            Text(
                                text = slot.endTime,
                                style = TabularNumericStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = Slate500,
                                maxLines = 1
                            )
                        }
                    }
                    if (idx < timeSlots.lastIndex) {
                        HorizontalDivider(thickness = dividerThickness, color = SlateBorder)
                    }
                }
            }

            // Horizontally scrollable Day columns (MON - SAT)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScrollState)
            ) {
                TIMETABLE_DAYS.forEach { dayKey ->
                    val isToday = dayKey == todayKey
                    val dayPeriods = timetable[dayKey].orEmpty()
                    val resolvedCells = remember(dayPeriods, timeSlots) {
                        TimetableScheduleHelper.resolveGridCells(dayPeriods, timeSlots)
                    }
                    Column(
                        modifier = Modifier
                            .width(dayColWidth)
                            .background(if (isToday) IndigoSoft.copy(alpha = 0.25f) else PureWhite)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .background(if (isToday) IndigoPrimary else SlateSurfaceMuted)
                        ) {
                            Text(
                                text = TimetableScheduleHelper.shortDayLabel(dayKey),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isToday) PureWhite else Slate700
                            )
                        }
                        HorizontalDivider(thickness = dividerThickness, color = SlateBorder)

                        resolvedCells.forEach { entry ->
                            val cellHeight = slotRowHeight * entry.rowSpan +
                                dividerThickness * (entry.rowSpan - 1)
                            val startMin = TimetableScheduleHelper.timeToMinutes(entry.period.startTime)
                            val endMin = TimetableScheduleHelper.timeToMinutes(entry.period.endTime)
                            val isNowCell = isToday && startMin != null && endMin != null &&
                                nowMinutes in startMin until endMin

                            val cellTag = if (entry.periodIndex >= 0) {
                                "timetable_cell_${dayKey}_${entry.periodIndex}"
                            } else {
                                "timetable_cell_${dayKey}_slot_${entry.slotStartIndex}"
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(cellHeight)
                                    .padding(4.dp)
                            ) {
                                TimetablePeriodCell(
                                    period = entry.period,
                                    rowSpan = entry.rowSpan,
                                    effectiveMinutes = TimetableScheduleHelper.effectiveReminderMinutes(
                                        entry.period,
                                        settings
                                    ),
                                    isActiveNow = isNowCell,
                                    onClick = { onCellClick(dayKey, entry.periodIndex, entry.period) },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag(cellTag)
                                )
                            }
                            val lastCoveredRow = entry.slotStartIndex + entry.rowSpan - 1
                            if (lastCoveredRow < timeSlots.lastIndex) {
                                HorizontalDivider(thickness = dividerThickness, color = SlateBorder)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimetablePeriodCell(
    period: TimetablePeriod,
    rowSpan: Int,
    effectiveMinutes: Int?,
    isActiveNow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBreak = TimetableScheduleHelper.isBreakPeriod(period.subject)
    val isLeisure = TimetableScheduleHelper.isLeisurePeriod(period.subject)
    val isMultiHourBlock = rowSpan >= 2
    val hasCustomReminder = period.customReminderMinutes != null && period.customReminderMinutes > 0
    val durationLabel = remember(period.startTime, period.endTime) {
        TimetableScheduleHelper.formatDurationLabel(period.startTime, period.endTime)
    }

    val bgColor = when {
        isActiveNow -> IndigoSoft
        isBreak -> AmberSoft.copy(alpha = 0.5f)
        isLeisure -> SlateSurfaceMuted.copy(alpha = 0.6f)
        isMultiHourBlock -> IndigoSoft.copy(alpha = 0.55f)
        else -> PureWhite
    }
    val borderColor = when {
        isActiveNow -> IndigoPrimary
        hasCustomReminder -> EmeraldDark.copy(alpha = 0.55f)
        isBreak -> AmberSoftBorder
        isLeisure -> SlateBorder
        isMultiHourBlock -> IndigoPrimary.copy(alpha = 0.45f)
        else -> IndigoSoftBorder
    }

    Surface(
        color = bgColor,
        border = BorderStroke(if (isActiveNow || isMultiHourBlock) 1.5.dp else 1.dp, borderColor),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 7.dp, vertical = 6.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = period.subject.ifBlank { "Free" },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isLeisure && !isBreak) FontWeight.Medium else FontWeight.SemiBold,
                    color = when {
                        isActiveNow -> IndigoDark
                        isBreak -> AmberDark
                        isLeisure -> Slate500
                        isMultiHourBlock -> IndigoDark
                        else -> Slate900
                    },
                    maxLines = if (isMultiHourBlock) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 14.sp
                )
                if (isMultiHourBlock && !isLeisure) {
                    Text(
                        text = "${period.startTime}–${period.endTime}" +
                            (if (durationLabel != null) " · $durationLabel" else ""),
                        style = TabularNumericStyle.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Medium,
                        color = IndigoPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (hasCustomReminder) {
                    Surface(
                        color = EmeraldSoft,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = "Custom reminder",
                                tint = EmeraldDark,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "${period.customReminderMinutes}m",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark,
                                maxLines = 1
                            )
                        }
                    }
                } else if (effectiveMinutes != null) {
                    Text(
                        text = "Alert ${effectiveMinutes}m",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (isMultiHourBlock) IndigoDark else Slate500,
                        maxLines = 1
                    )
                } else if (isBreak) {
                    Text(
                        text = "Break",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = AmberDark.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                } else if (isLeisure) {
                    Text(
                        text = "Leisure",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Slate400,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyTimetableCard(
    onUploadClick: () -> Unit
) {
    Surface(
        color = PureWhite,
        border = BorderStroke(1.dp, SlateBorder),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_timetable_card")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 36.dp)
        ) {
            Surface(
                color = IndigoSoft,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = IndigoPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "No timetable uploaded yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Slate900,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Upload a photo, screenshot (JPG, PNG, WebP), or PDF of your class schedule to build a live weekly grid with reminders.",
                style = MaterialTheme.typography.bodySmall,
                color = Slate500,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            OutlinedButton(
                onClick = onUploadClick,
                border = BorderStroke(1.dp, IndigoPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("empty_upload_timetable_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.UploadFile,
                    contentDescription = null,
                    tint = IndigoPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Upload Timetable",
                    color = IndigoPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TimetableCellActionDialog(
    period: TimetablePeriod,
    globalMinutes: Int?,
    onDismiss: () -> Unit,
    onEditNameConfirm: (String) -> Unit,
    onSetReminderConfirm: (Int?) -> Unit
) {
    var mode by remember { mutableStateOf(CellDialogMode.MENU) }
    var nameInput by remember(period.subject) { mutableStateOf(period.subject) }

    when (mode) {
        CellDialogMode.MENU -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = PureWhite,
                title = {
                    Column {
                        Text(
                            text = period.subject.ifBlank { "Free" },
                            style = MaterialTheme.typography.titleLarge,
                            color = Slate900,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${period.startTime} - ${period.endTime}",
                            style = TabularNumericStyle.copy(fontSize = 13.sp),
                            color = Slate500
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            color = IndigoSoft,
                            border = BorderStroke(1.dp, IndigoSoftBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { mode = CellDialogMode.EDIT_NAME }
                                .testTag("cell_action_edit_name")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Edit Name",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900
                                )
                            }
                        }

                        Surface(
                            color = SlateSurfaceMuted,
                            border = BorderStroke(1.dp, SlateBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { mode = CellDialogMode.SET_REMINDER }
                                .testTag("cell_action_set_reminder")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccessAlarm,
                                    contentDescription = null,
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Set Reminder",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Slate900
                                    )
                                    val subLabel = when {
                                        period.customReminderMinutes != null ->
                                            "Individual: ${period.customReminderMinutes} min before"
                                        globalMinutes != null && !TimetableScheduleHelper.isLeisurePeriod(period.subject) ->
                                            "Using global: $globalMinutes min before"
                                        else -> "No alert set"
                                    }
                                    Text(
                                        text = subLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Slate500
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Slate600)
                    }
                }
            )
        }

        CellDialogMode.EDIT_NAME -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = PureWhite,
                title = {
                    Text(
                        text = "Edit Name",
                        style = MaterialTheme.typography.titleLarge,
                        color = Slate900
                    )
                },
                text = {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        label = { Text("Subject name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = IndigoPrimary,
                            unfocusedBorderColor = SlateBorder,
                            focusedLabelColor = IndigoPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_period_name_input")
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { onEditNameConfirm(nameInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier.testTag("save_period_name_button")
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { mode = CellDialogMode.MENU }) {
                        Text("Back", color = Slate600)
                    }
                }
            )
        }

        CellDialogMode.SET_REMINDER -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = PureWhite,
                title = {
                    Text(
                        text = "Set Reminder",
                        style = MaterialTheme.typography.titleLarge,
                        color = Slate900
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Individual alert overrides the global setting for ${period.subject} (${period.startTime}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate600
                        )
                        REMINDER_MINUTE_OPTIONS.forEach { minutes ->
                            val isSelected = period.customReminderMinutes == minutes
                            Surface(
                                color = if (isSelected) IndigoSoft else PureWhite,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) IndigoPrimary else SlateBorder
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSetReminderConfirm(minutes) }
                                    .testTag("period_reminder_option_$minutes")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "$minutes min before",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) IndigoDark else Slate900
                                    )
                                }
                            }
                        }

                        val usingGlobal = period.customReminderMinutes == null
                        Surface(
                            color = if (usingGlobal) SlateSurfaceMuted else PureWhite,
                            border = BorderStroke(
                                1.dp,
                                if (usingGlobal) Slate600 else SlateBorder
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSetReminderConfirm(null) }
                                .testTag("period_reminder_option_global")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Use Global Default" + (if (globalMinutes != null) " (${globalMinutes} min)" else " (Off)"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (usingGlobal) FontWeight.Bold else FontWeight.Medium,
                                    color = Slate700
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { mode = CellDialogMode.MENU }) {
                        Text("Back", color = Slate600)
                    }
                }
            )
        }
    }
}
