package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthManager
import com.example.auth.authStateFlow
import com.example.auth.configureAppCheck
import com.example.auth.findActivity
import com.example.data.AcademicBackupManager
import com.example.data.FirestoreWorkspaceRepository
import com.example.data.SubjectEntity
import com.example.export.AcademicExcelExporter
import com.example.export.AcademicPdfExporter
import com.example.export.ExportFormat
import com.example.export.ExportShareHelper
import com.example.export.PendingExportPayload
import com.example.reminder.TimetableAlarmScheduler
import com.example.ui.AcademicViewModel
import com.example.ui.AppDestination
import com.example.ui.AuthCheckingSessionScreen
import com.example.ui.AuthScreen
import com.example.ui.CalculatorScreen
import com.example.ui.HomeScreen
import com.example.ui.PerformanceScreen
import com.example.ui.ProfileScreen
import com.example.ui.ReminderScreen
import com.example.ui.SplashPhase
import com.example.ui.UiEvent
import com.example.ui.components.ExportActionSheet
import com.example.ui.components.NewAcademicYearDialog
import com.example.ui.components.RenameSubjectDialog
import com.example.ui.components.ResetSampleDataDialog
import com.example.ui.components.SplashOverlay
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.GradeLedgerTheme
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoseError
import com.example.ui.theme.RoseSoft
import com.example.ui.theme.RoseSoftBorder
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate900
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var openReminderRequestId = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)
        TimetableAlarmScheduler.ensureNotificationChannel(this)
        if (intent?.getBooleanExtra(TimetableAlarmScheduler.EXTRA_OPEN_REMINDER_TAB, false) == true) {
            openReminderRequestId.value += 1
        }
        enableEdgeToEdge()
        setContent {
            GradeLedgerTheme {
                GradeLedgerAuthRoot(openReminderSignal = openReminderRequestId.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(TimetableAlarmScheduler.EXTRA_OPEN_REMINDER_TAB, false)) {
            openReminderRequestId.value += 1
        }
    }
}

@Composable
fun GradeLedgerAuthRoot(openReminderSignal: Int = 0) {
    val context = LocalContext.current
    val activityContext = remember(context) { context.findActivity() ?: context }
    val scope = rememberCoroutineScope()
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var isCheckingSession by remember { mutableStateOf(Firebase.auth.currentUser == null) }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            AuthManager.attemptAutoSignIn(
                context = activityContext,
                scope = scope,
                onAuthSuccess = { isCheckingSession = false },
                onUnauthenticated = { isCheckingSession = false }
            )
        } else {
            isCheckingSession = false
        }
    }

    val user = currentUser
    when {
        isCheckingSession && user == null -> AuthCheckingSessionScreen()
        user == null -> AuthScreen(
            onAuthSuccess = { isCheckingSession = false }
        )
        else -> {
            key(user.uid) {
                val viewModel: AcademicViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val dbId = app.getString(R.string.firestore_database_id)
                            val firestore = FirestoreWorkspaceRepository.createConfiguredFirestore(dbId)
                            AcademicViewModel(
                                application = app,
                                currentUserId = user.uid,
                                currentUserEmail = user.email.orEmpty(),
                                firestoreRepository = FirestoreWorkspaceRepository(firestore)
                            )
                        }
                    }
                )
                GradeLedgerApp(
                    viewModel = viewModel,
                    openReminderSignal = openReminderSignal,
                    onSignOut = { onComplete ->
                        AuthManager.signOut(
                            context = activityContext,
                            scope = scope,
                            beforeAuthSignOut = { viewModel.prepareForSignOut() },
                            onSignOutComplete = onComplete
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun GradeLedgerApp(
    viewModel: AcademicViewModel,
    openReminderSignal: Int = 0,
    onSignOut: (onComplete: () -> Unit) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(openReminderSignal) {
        if (openReminderSignal > 0) {
            viewModel.selectDestination(AppDestination.REMINDER)
        }
    }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var isSigningOut by remember { mutableStateOf(false) }

    var showNewYearDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var subjectToRename by remember { mutableStateOf<SubjectEntity?>(null) }
    var pendingExport by remember { mutableStateOf<PendingExportPayload?>(null) }
    var activeSavePayload by remember { mutableStateOf<PendingExportPayload?>(null) }
    var pendingJsonBackupText by remember { mutableStateOf<String?>(null) }
    var pendingRestoreConfirmation by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var lastSnackbarIsSuccess by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val payload = activeSavePayload
        activeSavePayload = null
        if (uri != null && payload != null) {
            coroutineScope.launch {
                withContext(Dispatchers.IO) {
                    ExportShareHelper.writeBytesToUri(context, uri, payload.bytes)
                }
                snackbarHostState.showSnackbar("Saved ${payload.fileName}")
            }
        }
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        val payload = activeSavePayload
        activeSavePayload = null
        if (uri != null && payload != null) {
            coroutineScope.launch {
                withContext(Dispatchers.IO) {
                    ExportShareHelper.writeBytesToUri(context, uri, payload.bytes)
                }
                snackbarHostState.showSnackbar("Saved ${payload.fileName}")
            }
        }
    }

    val saveJsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val jsonText = pendingJsonBackupText
        pendingJsonBackupText = null
        if (uri != null && jsonText != null) {
            coroutineScope.launch {
                withContext(Dispatchers.IO) {
                    ExportShareHelper.writeBytesToUri(context, uri, jsonText.toByteArray(Charsets.UTF_8))
                }
                snackbarHostState.showSnackbar("JSON backup saved")
            }
        }
    }

    val openJsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val rawText = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader().readText()
                        }
                    }.getOrNull()
                }
                if (rawText.isNullOrBlank()) {
                    snackbarHostState.showSnackbar("Unable to read backup file")
                } else {
                    val parsed = AcademicBackupManager.parseFromJson(rawText)
                    parsed.onSuccess { snapshot ->
                        pendingRestoreConfirmation = rawText to snapshot.years.size
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(
                            "Invalid backup JSON: ${err.message ?: "Parse error"}"
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    lastSnackbarIsSuccess = event.isSuccess
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    if (uiState.destination == AppDestination.PERFORMANCE) {
        BackHandler {
            viewModel.navigatePerformanceBack()
        }
    } else if (
        uiState.destination == AppDestination.PROFILE ||
        uiState.destination == AppDestination.CALCULATOR ||
        uiState.destination == AppDestination.REMINDER
    ) {
        BackHandler {
            viewModel.selectDestination(AppDestination.HOME)
        }
    }

    fun launchExport(fileNamePrefix: String, format: ExportFormat, generator: () -> ByteArray) {
        coroutineScope.launch {
            val bytes = withContext(Dispatchers.Default) { generator() }
            val safeName = "${ExportShareHelper.sanitizeFileName(fileNamePrefix)}.${format.extension}"
            pendingExport = PendingExportPayload(
                fileName = safeName,
                format = format,
                bytes = bytes
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(SlateBackground)
        ) {
            val isWideScreen = maxWidth >= 700.dp

        Scaffold(
            containerColor = SlateBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (lastSnackbarIsSuccess) EmeraldDark else Slate900,
                        contentColor = PureWhite,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            bottomBar = {
                if (!isWideScreen) {
                    GradeLedgerBottomBar(
                        currentDestination = uiState.destination,
                        onSelectDestination = viewModel::selectDestination
                    )
                }
            }
        ) { innerPadding ->
            if (uiState.isLoading) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    CircularProgressIndicator(color = IndigoPrimary)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        GradeLedgerNavRail(
                            currentDestination = uiState.destination,
                            onSelectDestination = viewModel::selectDestination
                        )
                        VerticalDivider(color = SlateBorder)
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        val syncError = uiState.cloudSyncError
                        if (!syncError.isNullOrBlank()) {
                            Surface(
                                color = RoseSoft,
                                border = BorderStroke(1.dp, RoseSoftBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .testTag("global_cloud_sync_error_banner")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudOff,
                                        contentDescription = "Cloud Firestore error",
                                        tint = RoseError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Cloud Firestore Error: $syncError",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RoseError,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = viewModel::dismissCloudSyncError,
                                        modifier = Modifier.testTag("dismiss_cloud_sync_error_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Dismiss cloud error",
                                            tint = RoseError,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Crossfade(
                            targetState = uiState.destination,
                            animationSpec = tween(durationMillis = 220),
                            label = "screen_crossfade",
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) { dest ->
                        when (dest) {
                            AppDestination.HOME -> {
                                HomeScreen(
                                    uiState = uiState,
                                    onOpenNewYearDialog = { showNewYearDialog = true },
                                    onOpenResetDialog = { showResetDialog = true },
                                    onGoToPerformance = {
                                        viewModel.selectDestination(AppDestination.PERFORMANCE)
                                    },
                                    onSelectSemester = viewModel::selectSemester,
                                    onSelectExamTab = viewModel::selectExamTab,
                                    onAddTheorySubject = viewModel::addTheorySubject,
                                    onAddLabSubject = viewModel::addLabSubject,
                                    onRequestRenameSubject = { subjectToRename = it },
                                    onDeleteSubject = viewModel::deleteSubject,
                                    onUpdateMidMark = viewModel::updateMidMark,
                                    onToggleMidAbsent = viewModel::toggleMidAbsent,
                                    onUpdateSemMarks = viewModel::updateSemMarks,
                                    onUpdateSemGrade = viewModel::updateSemGrade,
                                    onUpdateSgpaDraft = viewModel::updateSgpaDraft,
                                    onConfirmSgpa = viewModel::confirmSemesterSgpa,
                                    onUnlockSemester = viewModel::unlockSemester,
                                    onOpenReminderTab = {
                                        viewModel.selectDestination(AppDestination.REMINDER)
                                    }
                                )
                            }

                            AppDestination.CALCULATOR -> {
                                CalculatorScreen(
                                    uiState = uiState,
                                    onCreditsChanged = viewModel::updateCalculatorCredits,
                                    onGradeChanged = viewModel::updateCalculatorGrade,
                                    onResetCalculator = viewModel::resetCalculatorForCurrentSemester
                                )
                            }

                            AppDestination.REMINDER -> {
                                ReminderScreen(
                                    uiState = uiState,
                                    onUploadTimetable = viewModel::uploadTimetable,
                                    onDismissTimetableError = viewModel::dismissTimetableError,
                                    onUpdateGlobalReminder = viewModel::updateGlobalReminderMinutes,
                                    onEditPeriodSubject = viewModel::editTimetablePeriodSubject,
                                    onUpdatePeriodReminder = viewModel::updateTimetablePeriodReminder,
                                    onPermissionsUpdated = viewModel::rescheduleTimetableAlarms
                                )
                            }

                            AppDestination.PERFORMANCE -> {
                                PerformanceScreen(
                                    uiState = uiState,
                                    onOpenYear = viewModel::openPerformanceYear,
                                    onOpenSemester = viewModel::openPerformanceSemester,
                                    onNavigateBack = viewModel::navigatePerformanceBack,
                                    onReopenYear = viewModel::reopenAcademicYear,
                                    onDeleteYear = viewModel::deleteAcademicYear,
                                    onOpenResetDialog = { showResetDialog = true },
                                    onExportAllPdf = {
                                        launchExport(
                                            fileNamePrefix = "Academic_Performance_All_Years",
                                            format = ExportFormat.PDF
                                        ) {
                                            AcademicPdfExporter.exportAllAcademicYears(
                                                years = uiState.completedYears,
                                                cgpa = uiState.cgpa
                                            )
                                        }
                                    },
                                    onExportAllExcel = {
                                        launchExport(
                                            fileNamePrefix = "Academic_Performance_All_Years",
                                            format = ExportFormat.EXCEL
                                        ) {
                                            AcademicExcelExporter.exportAllAcademicYears(
                                                years = uiState.completedYears,
                                                cgpa = uiState.cgpa
                                            )
                                        }
                                    },
                                    onExportYearPdf = { year ->
                                        launchExport(
                                            fileNamePrefix = "${year.year.title}_Performance",
                                            format = ExportFormat.PDF
                                        ) {
                                            AcademicPdfExporter.exportAcademicYear(year)
                                        }
                                    },
                                    onExportYearExcel = { year ->
                                        launchExport(
                                            fileNamePrefix = "${year.year.title}_Performance",
                                            format = ExportFormat.EXCEL
                                        ) {
                                            AcademicExcelExporter.exportAcademicYear(year)
                                        }
                                    },
                                    onExportSemesterPdf = { yearTitle, sem ->
                                        launchExport(
                                            fileNamePrefix = "${yearTitle}_${sem.semester.label}",
                                            format = ExportFormat.PDF
                                        ) {
                                            AcademicPdfExporter.exportSingleSemester(yearTitle, sem)
                                        }
                                    },
                                    onExportSemesterExcel = { yearTitle, sem ->
                                        launchExport(
                                            fileNamePrefix = "${yearTitle}_${sem.semester.label}",
                                            format = ExportFormat.EXCEL
                                        ) {
                                            AcademicExcelExporter.exportSingleSemester(yearTitle, sem)
                                        }
                                    }
                                )
                            }

                            AppDestination.PROFILE -> {
                                ProfileScreen(
                                    uiState = uiState,
                                    onSaveProfile = viewModel::saveStudentProfile,
                                    onToggleAutoSend = viewModel::setAutoSendEmailEnabled,
                                    onSendCurrentReportNow = viewModel::sendCurrentReportNow,
                                    onFlushOutboxNow = viewModel::flushOutboxNow,
                                    onClearOutbox = viewModel::clearOutboxQueue,
                                    onExportJsonBackup = {
                                        coroutineScope.launch {
                                            val json = viewModel.buildJsonBackupContent()
                                            pendingJsonBackupText = json
                                            saveJsonBackupLauncher.launch("GradeLedger_Backup.json")
                                        }
                                    },
                                    onRestoreJsonBackup = {
                                        openJsonBackupLauncher.launch(
                                            arrayOf("application/json", "text/plain", "*/*")
                                        )
                                    },
                                    onSignOut = {
                                        if (!isSigningOut) {
                                            isSigningOut = true
                                            onSignOut { isSigningOut = false }
                                        }
                                    },
                                    isSigningOut = isSigningOut
                                )
                            }
                        }
                    }
                    }
                }
            }
        }
        }

        if (uiState.splashPhase != SplashPhase.FINISHED) {
            SplashOverlay(
                onBeginReveal = viewModel::beginSplashReveal,
                onFinished = viewModel::finishSplash
            )
        }
    }

    if (showNewYearDialog) {
        NewAcademicYearDialog(
            onDismiss = { showNewYearDialog = false },
            onCreate = { title ->
                showNewYearDialog = false
                viewModel.createAcademicYear(title)
            }
        )
    }

    if (showResetDialog) {
        ResetSampleDataDialog(
            onDismiss = { showResetDialog = false },
            onConfirm = {
                showResetDialog = false
                viewModel.resetSampleData()
            }
        )
    }

    subjectToRename?.let { subject ->
        RenameSubjectDialog(
            initialName = subject.name,
            isLab = subject.isLab,
            onDismiss = { subjectToRename = null },
            onConfirm = { newName ->
                subjectToRename = null
                viewModel.renameSubject(subject, newName)
            }
        )
    }

    pendingExport?.let { payload ->
        ExportActionSheet(
            payload = payload,
            onDismiss = { pendingExport = null },
            onSaveToDevice = {
                pendingExport = null
                activeSavePayload = payload
                when (payload.format) {
                    ExportFormat.PDF -> savePdfLauncher.launch(payload.fileName)
                    ExportFormat.EXCEL -> saveExcelLauncher.launch(payload.fileName)
                }
            },
            onShareFile = {
                pendingExport = null
                val launched = ExportShareHelper.shareFile(context, payload)
                if (!launched) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Unable to open share chooser")
                    }
                }
            }
        )
    }

    pendingRestoreConfirmation?.let { (jsonText, yearCount) ->
        AlertDialog(
            onDismissRequest = { pendingRestoreConfirmation = null },
            containerColor = PureWhite,
            title = {
                Text(
                    text = "Restore JSON Backup?",
                    style = MaterialTheme.typography.titleLarge,
                    color = Slate900
                )
            },
            text = {
                Text(
                    text = "This will replace current academic records and profile settings with $yearCount academic year${if (yearCount == 1) "" else "s"} from the selected backup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Slate600
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRestoreConfirmation = null
                        viewModel.restoreFromJsonBackup(jsonText)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                    modifier = Modifier.testTag("confirm_restore_json_button")
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreConfirmation = null }) {
                    Text("Cancel", color = Slate600)
                }
            }
        )
    }
}

@Composable
private fun GradeLedgerBottomBar(
    currentDestination: AppDestination,
    onSelectDestination: (AppDestination) -> Unit
) {
    Surface(
        color = PureWhite,
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            HorizontalDivider(color = SlateBorder)
            NavigationBar(
                containerColor = PureWhite,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets(0)
            ) {
                NavigationBarItem(
                    selected = currentDestination == AppDestination.HOME,
                    onClick = { onSelectDestination(AppDestination.HOME) },
                    icon = {
                        Icon(
                            imageVector = if (currentDestination == AppDestination.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                            contentDescription = "Home"
                        )
                    },
                    label = {
                        Text(
                            text = "Home",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (currentDestination == AppDestination.HOME) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IndigoPrimary,
                        selectedTextColor = IndigoPrimary,
                        indicatorColor = IndigoSoft,
                        unselectedIconColor = Slate500,
                        unselectedTextColor = Slate500
                    ),
                    modifier = Modifier.testTag("nav_home_tab")
                )

                NavigationBarItem(
                    selected = currentDestination == AppDestination.CALCULATOR,
                    onClick = { onSelectDestination(AppDestination.CALCULATOR) },
                    icon = {
                        Icon(
                            imageVector = if (currentDestination == AppDestination.CALCULATOR) Icons.Filled.Calculate else Icons.Outlined.Calculate,
                            contentDescription = "Calculator"
                        )
                    },
                    label = {
                        Text(
                            text = "Calculator",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (currentDestination == AppDestination.CALCULATOR) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IndigoPrimary,
                        selectedTextColor = IndigoPrimary,
                        indicatorColor = IndigoSoft,
                        unselectedIconColor = Slate500,
                        unselectedTextColor = Slate500
                    ),
                    modifier = Modifier.testTag("nav_calculator_tab")
                )

                NavigationBarItem(
                    selected = currentDestination == AppDestination.REMINDER,
                    onClick = { onSelectDestination(AppDestination.REMINDER) },
                    icon = {
                        Icon(
                            imageVector = if (currentDestination == AppDestination.REMINDER) Icons.Filled.Schedule else Icons.Outlined.Schedule,
                            contentDescription = "Reminder"
                        )
                    },
                    label = {
                        Text(
                            text = "Reminder",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (currentDestination == AppDestination.REMINDER) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IndigoPrimary,
                        selectedTextColor = IndigoPrimary,
                        indicatorColor = IndigoSoft,
                        unselectedIconColor = Slate500,
                        unselectedTextColor = Slate500
                    ),
                    modifier = Modifier.testTag("nav_reminder_tab")
                )

                NavigationBarItem(
                    selected = currentDestination == AppDestination.PERFORMANCE,
                    onClick = { onSelectDestination(AppDestination.PERFORMANCE) },
                    icon = {
                        Icon(
                            imageVector = if (currentDestination == AppDestination.PERFORMANCE) Icons.Filled.Assessment else Icons.Outlined.Assessment,
                            contentDescription = "Performance"
                        )
                    },
                    label = {
                        Text(
                            text = "Performance",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (currentDestination == AppDestination.PERFORMANCE) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IndigoPrimary,
                        selectedTextColor = IndigoPrimary,
                        indicatorColor = IndigoSoft,
                        unselectedIconColor = Slate500,
                        unselectedTextColor = Slate500
                    ),
                    modifier = Modifier.testTag("nav_performance_tab")
                )

                NavigationBarItem(
                    selected = currentDestination == AppDestination.PROFILE,
                    onClick = { onSelectDestination(AppDestination.PROFILE) },
                    icon = {
                        Icon(
                            imageVector = if (currentDestination == AppDestination.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
                            contentDescription = "Profile"
                        )
                    },
                    label = {
                        Text(
                            text = "Profile",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (currentDestination == AppDestination.PROFILE) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IndigoPrimary,
                        selectedTextColor = IndigoPrimary,
                        indicatorColor = IndigoSoft,
                        unselectedIconColor = Slate500,
                        unselectedTextColor = Slate500
                    ),
                    modifier = Modifier.testTag("nav_profile_tab")
                )
            }
        }
    }
}

@Composable
private fun GradeLedgerNavRail(
    currentDestination: AppDestination,
    onSelectDestination: (AppDestination) -> Unit
) {
    NavigationRail(
        containerColor = PureWhite,
        modifier = Modifier
            .fillMaxHeight()
            .padding(top = 12.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        NavigationRailItem(
            selected = currentDestination == AppDestination.HOME,
            onClick = { onSelectDestination(AppDestination.HOME) },
            icon = {
                Icon(
                    imageVector = if (currentDestination == AppDestination.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                    contentDescription = "Home"
                )
            },
            label = { Text("Home", maxLines = 1, softWrap = false) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = IndigoPrimary,
                selectedTextColor = IndigoPrimary,
                indicatorColor = IndigoSoft,
                unselectedIconColor = Slate500,
                unselectedTextColor = Slate500
            ),
            modifier = Modifier.testTag("rail_home_tab")
        )
        Spacer(Modifier.height(10.dp))
        NavigationRailItem(
            selected = currentDestination == AppDestination.CALCULATOR,
            onClick = { onSelectDestination(AppDestination.CALCULATOR) },
            icon = {
                Icon(
                    imageVector = if (currentDestination == AppDestination.CALCULATOR) Icons.Filled.Calculate else Icons.Outlined.Calculate,
                    contentDescription = "Calculator"
                )
            },
            label = { Text("Calculator", maxLines = 1, softWrap = false) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = IndigoPrimary,
                selectedTextColor = IndigoPrimary,
                indicatorColor = IndigoSoft,
                unselectedIconColor = Slate500,
                unselectedTextColor = Slate500
            ),
            modifier = Modifier.testTag("rail_calculator_tab")
        )
        Spacer(Modifier.height(10.dp))
        NavigationRailItem(
            selected = currentDestination == AppDestination.REMINDER,
            onClick = { onSelectDestination(AppDestination.REMINDER) },
            icon = {
                Icon(
                    imageVector = if (currentDestination == AppDestination.REMINDER) Icons.Filled.Schedule else Icons.Outlined.Schedule,
                    contentDescription = "Reminder"
                )
            },
            label = { Text("Reminder", maxLines = 1, softWrap = false) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = IndigoPrimary,
                selectedTextColor = IndigoPrimary,
                indicatorColor = IndigoSoft,
                unselectedIconColor = Slate500,
                unselectedTextColor = Slate500
            ),
            modifier = Modifier.testTag("rail_reminder_tab")
        )
        Spacer(Modifier.height(10.dp))
        NavigationRailItem(
            selected = currentDestination == AppDestination.PERFORMANCE,
            onClick = { onSelectDestination(AppDestination.PERFORMANCE) },
            icon = {
                Icon(
                    imageVector = if (currentDestination == AppDestination.PERFORMANCE) Icons.Filled.Assessment else Icons.Outlined.Assessment,
                    contentDescription = "Performance"
                )
            },
            label = { Text("Performance", maxLines = 1, softWrap = false) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = IndigoPrimary,
                selectedTextColor = IndigoPrimary,
                indicatorColor = IndigoSoft,
                unselectedIconColor = Slate500,
                unselectedTextColor = Slate500
            ),
            modifier = Modifier.testTag("rail_performance_tab")
        )
        Spacer(Modifier.height(10.dp))
        NavigationRailItem(
            selected = currentDestination == AppDestination.PROFILE,
            onClick = { onSelectDestination(AppDestination.PROFILE) },
            icon = {
                Icon(
                    imageVector = if (currentDestination == AppDestination.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
                    contentDescription = "Profile"
                )
            },
            label = { Text("Profile", maxLines = 1, softWrap = false) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = IndigoPrimary,
                selectedTextColor = IndigoPrimary,
                indicatorColor = IndigoSoft,
                unselectedIconColor = Slate500,
                unselectedTextColor = Slate500
            ),
            modifier = Modifier.testTag("rail_profile_tab")
        )
    }
}
