package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AcademicBackupManager
import com.example.data.AcademicDatabase
import com.example.data.AcademicRepository
import com.example.data.AcademicYearEntity
import com.example.data.AcademicYearWithSemesters
import com.example.data.ActiveCalculatorTarget
import com.example.data.CalculatorSubjectInput
import com.example.data.CalculatorSummary
import com.example.data.CloudWorkspaceSnapshot
import com.example.data.ConfirmSgpaResult
import com.example.data.ExamTab
import com.example.data.FirestoreWorkspaceRepository
import com.example.data.ProfilePreferencesStore
import com.example.data.QueuedEmailReport
import com.example.data.SemesterEntity
import com.example.data.SemesterWithSubjects
import com.example.data.ServerFetchResult
import com.example.data.SgpaCalculatorEngine
import com.example.data.SilentAutoSendPlanner
import com.example.data.StudentProfile
import com.example.data.SubjectEntity
import com.example.data.TimetablePeriod
import com.example.data.TimetableScheduleHelper
import com.example.data.TimetableSettings
import com.example.data.safeAverage
import com.example.email.EmailJsReportService
import com.example.email.EmailSendResult
import com.example.export.AcademicExcelExporter
import com.example.export.AcademicPdfExporter
import com.example.reminder.TimetableAiParser
import com.example.reminder.TimetableAlarmScheduler
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

enum class AppDestination {
    HOME,
    CALCULATOR,
    REMINDER,
    PERFORMANCE,
    PROFILE
}

enum class SplashPhase {
    ACTIVE,
    EXITING,
    FINISHED
}

enum class HomeRevealState {
    WAITING_FOR_SPLASH,
    ANIMATING_IN,
    SETTLED
}

internal object SplashSessionState {
    @Volatile
    var hasPlayedInSession: Boolean = false
}

sealed interface UiEvent {
    data class ShowMessage(val message: String, val isSuccess: Boolean = false) : UiEvent
}

data class AcademicUiState(
    val isLoading: Boolean = true,
    val splashPhase: SplashPhase = if (SplashSessionState.hasPlayedInSession) {
        SplashPhase.FINISHED
    } else {
        SplashPhase.ACTIVE
    },
    val homeRevealState: HomeRevealState = if (SplashSessionState.hasPlayedInSession) {
        HomeRevealState.SETTLED
    } else {
        HomeRevealState.WAITING_FOR_SPLASH
    },
    val destination: AppDestination = AppDestination.HOME,
    val activeYears: List<AcademicYearWithSemesters> = emptyList(),
    val completedYears: List<AcademicYearWithSemesters> = emptyList(),
    val selectedActiveYearId: Long? = null,
    val selectedSemesterNumber: Int = 1,
    val selectedExamTab: ExamTab = ExamTab.MID_1,
    val selectedPerformanceYearId: Long? = null,
    val selectedPerformanceSemesterNumber: Int? = null,
    val showSavedBadge: Boolean = false,
    val cgpa: Double? = null,
    val completedSemesterCount: Int = 0,
    val studentProfile: StudentProfile = StudentProfile(),
    val emailOutboxQueue: List<QueuedEmailReport> = emptyList(),
    val isSendingEmail: Boolean = false,
    val isNetworkAvailable: Boolean = true,
    val calculatorInputs: Map<Long, CalculatorSubjectInput> = emptyMap(),
    val signedInEmail: String = "",
    val cloudSyncError: String? = null,
    val timetable: Map<String, List<TimetablePeriod>> = emptyMap(),
    val timetableSettings: TimetableSettings = TimetableSettings(),
    val isParsingTimetable: Boolean = false,
    val timetableError: String? = null
) {
    val currentActiveYear: AcademicYearWithSemesters?
        get() = activeYears.firstOrNull { it.year.id == selectedActiveYearId }
            ?: activeYears.firstOrNull()

    val currentSemester: SemesterWithSubjects?
        get() = currentActiveYear?.let { ay ->
            if (selectedSemesterNumber == 2) ay.sem2 else ay.sem1
        }

    val selectedPerformanceYear: AcademicYearWithSemesters?
        get() = completedYears.firstOrNull { it.year.id == selectedPerformanceYearId }

    val selectedPerformanceSemester: SemesterWithSubjects?
        get() = selectedPerformanceYear?.let { ay ->
            when (selectedPerformanceSemesterNumber) {
                1 -> ay.sem1
                2 -> ay.sem2
                else -> null
            }
        }

    val calculatorTarget: ActiveCalculatorTarget?
        get() = SgpaCalculatorEngine.resolveActiveTarget(activeYears, selectedActiveYearId)

    val calculatorSummary: CalculatorSummary
        get() {
            val target = calculatorTarget ?: return CalculatorSummary(
                sgpa = 0.0,
                totalCredits = 0.0,
                countedSubjects = 0,
                totalSubjects = 0
            )
            return SgpaCalculatorEngine.calculate(target.subjects, calculatorInputs)
        }
}

class AcademicViewModel(
    application: Application,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val firestoreRepository: FirestoreWorkspaceRepository
) : AndroidViewModel(application) {

    private val repository = AcademicRepository(
        AcademicDatabase.getInstance(application).academicDao()
    )

    private val profileStore = ProfilePreferencesStore(application)
    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val destinationFlow = MutableStateFlow(AppDestination.HOME)
    private val selectedActiveYearIdFlow = MutableStateFlow<Long?>(null)
    private val selectedSemesterNumberFlow = MutableStateFlow(1)
    private val selectedExamTabFlow = MutableStateFlow(ExamTab.MID_1)
    private val selectedPerfYearIdFlow = MutableStateFlow<Long?>(null)
    private val selectedPerfSemNumberFlow = MutableStateFlow<Int?>(null)
    private val showSavedBadgeFlow = MutableStateFlow(false)
    private val isSeededFlow = MutableStateFlow(false)
    private val splashPhaseFlow = MutableStateFlow(
        if (SplashSessionState.hasPlayedInSession) SplashPhase.FINISHED else SplashPhase.ACTIVE
    )
    private val homeRevealStateFlow = MutableStateFlow(
        if (SplashSessionState.hasPlayedInSession) HomeRevealState.SETTLED else HomeRevealState.WAITING_FOR_SPLASH
    )

    private val studentProfileFlow = MutableStateFlow(profileStore.loadProfile())
    private val outboxQueueFlow = MutableStateFlow(profileStore.loadOutboxQueue())
    private val calculatorInputsFlow = MutableStateFlow(profileStore.loadCalculatorInputs())
    private val isSendingEmailFlow = MutableStateFlow(false)
    private val isNetworkAvailableFlow = MutableStateFlow(checkCurrentInternetAvailable())
    private val cloudSyncErrorFlow = MutableStateFlow<String?>(null)
    private val timetableFlow = MutableStateFlow(profileStore.loadTimetable())
    private val timetableSettingsFlow = MutableStateFlow(profileStore.loadTimetableSettings())
    private val isParsingTimetableFlow = MutableStateFlow(false)
    private val timetableErrorFlow = MutableStateFlow<String?>(null)
    private val timetableAiParser = TimetableAiParser()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private val outboxMutex = Mutex()
    private val autoSendMutex = Mutex()
    private val cloudWriteMutex = Mutex()
    private var savedBadgeJob: Job? = null
    private var settleRevealJob: Job? = null
    private var sgpaScheduleDebounceJob: Job? = null
    private var scheduleTickerJob: Job? = null
    private var firestoreObserverJob: Job? = null
    private var localAcademicYearsSyncJob: Job? = null
    private var academicYearsDebouncePushJob: Job? = null
    private var autoSelectedInitialSemester = false
    private var isWorkspaceReady = false
    private var applyingRemoteSnapshot = false
    private var hasPendingAcademicYearsSync = false
    private var lastPushedAcademicYearsSnapshot: List<AcademicYearWithSemesters>? = null
    private var latestAllYears: List<AcademicYearWithSemesters> = emptyList()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private data class NavSelectionState(
        val destination: AppDestination,
        val selectedActiveYearId: Long?,
        val selectedSemesterNumber: Int,
        val selectedExamTab: ExamTab,
        val selectedPerfYearId: Long?,
        val selectedPerfSemNumber: Int?
    )

    private data class UiMetaSlice(
        val showSavedBadge: Boolean,
        val isSeeded: Boolean,
        val splashPhase: SplashPhase,
        val homeRevealState: HomeRevealState
    )

    private data class ProfileEmailSlice(
        val profile: StudentProfile,
        val outbox: List<QueuedEmailReport>,
        val isSending: Boolean,
        val isOnline: Boolean
    )

    private val navSelectionFlow = combine(
        destinationFlow,
        selectedActiveYearIdFlow,
        selectedSemesterNumberFlow,
        selectedExamTabFlow,
        combine(selectedPerfYearIdFlow, selectedPerfSemNumberFlow) { y, s -> y to s }
    ) { dest, yearId, semNum, examTab, perfPair ->
        NavSelectionState(
            destination = dest,
            selectedActiveYearId = yearId,
            selectedSemesterNumber = semNum,
            selectedExamTab = examTab,
            selectedPerfYearId = perfPair.first,
            selectedPerfSemNumber = perfPair.second
        )
    }

    private val metaSliceFlow = combine(
        showSavedBadgeFlow,
        isSeededFlow,
        splashPhaseFlow,
        homeRevealStateFlow
    ) { savedBadge, seeded, splashPhase, revealState ->
        UiMetaSlice(
            showSavedBadge = savedBadge,
            isSeeded = seeded,
            splashPhase = splashPhase,
            homeRevealState = revealState
        )
    }

    private val profileEmailSliceFlow = combine(
        studentProfileFlow,
        outboxQueueFlow,
        isSendingEmailFlow,
        isNetworkAvailableFlow,
        cloudSyncErrorFlow
    ) { profile, outbox, isSending, isOnline, syncError ->
        ProfileEmailSlice(
            profile = profile,
            outbox = outbox,
            isSending = isSending,
            isOnline = isOnline
        ) to syncError
    }

    private data class TimetableSlice(
        val timetable: Map<String, List<TimetablePeriod>>,
        val settings: TimetableSettings,
        val isParsing: Boolean,
        val error: String?
    )

    private val timetableSliceFlow = combine(
        timetableFlow,
        timetableSettingsFlow,
        isParsingTimetableFlow,
        timetableErrorFlow
    ) { timetable, settings, isParsing, error ->
        TimetableSlice(
            timetable = timetable,
            settings = settings,
            isParsing = isParsing,
            error = error
        )
    }

    val uiState: StateFlow<AcademicUiState> = combine(
        repository.academicYears,
        navSelectionFlow,
        metaSliceFlow,
        profileEmailSliceFlow,
        combine(calculatorInputsFlow, timetableSliceFlow) { calc, tt -> calc to tt }
    ) { allYears, nav, meta, emailPair, calcAndTimetable ->
        val emailSlice = emailPair.first
        val syncError = emailPair.second
        val calcInputs = calcAndTimetable.first
        val timetableSlice = calcAndTimetable.second
        latestAllYears = allYears
        val active = allYears.filter { !it.year.isCompleted }
        val completed = allYears.filter { it.year.isCompleted }

        val resolvedActiveId = nav.selectedActiveYearId?.takeIf { id ->
            active.any { it.year.id == id }
        } ?: active.firstOrNull()?.year?.id

        val activeYear = active.firstOrNull { it.year.id == resolvedActiveId }
        if (!autoSelectedInitialSemester && activeYear != null) {
            autoSelectedInitialSemester = true
            val firstIncompleteSem =
                if (activeYear.sem1.semester.isCompleted && !activeYear.sem2.semester.isCompleted) 2 else 1
            selectedSemesterNumberFlow.value = firstIncompleteSem
        }

        val resolvedPerfYearId = nav.selectedPerfYearId?.takeIf { id ->
            completed.any { it.year.id == id }
        }
        val resolvedPerfSemNum = if (resolvedPerfYearId != null) {
            nav.selectedPerfSemNumber?.takeIf { it == 1 || it == 2 }
        } else {
            null
        }

        val completedSems = completed.flatMap { it.semesters }.mapNotNull { it.semester.sgpa }
        val calculatedCgpa = safeAverage(completedSems)

        AcademicUiState(
            isLoading = !meta.isSeeded,
            splashPhase = meta.splashPhase,
            homeRevealState = meta.homeRevealState,
            destination = nav.destination,
            activeYears = active,
            completedYears = completed,
            selectedActiveYearId = resolvedActiveId,
            selectedSemesterNumber = nav.selectedSemesterNumber,
            selectedExamTab = nav.selectedExamTab,
            selectedPerformanceYearId = resolvedPerfYearId,
            selectedPerformanceSemesterNumber = resolvedPerfSemNum,
            showSavedBadge = meta.showSavedBadge,
            cgpa = calculatedCgpa,
            completedSemesterCount = completedSems.size,
            studentProfile = emailSlice.profile,
            emailOutboxQueue = emailSlice.outbox,
            isSendingEmail = emailSlice.isSending,
            isNetworkAvailable = emailSlice.isOnline,
            calculatorInputs = calcInputs,
            signedInEmail = currentUserEmail,
            cloudSyncError = syncError,
            timetable = timetableSlice.timetable,
            timetableSettings = timetableSlice.settings,
            isParsingTimetable = timetableSlice.isParsing,
            timetableError = timetableSlice.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AcademicUiState(signedInEmail = currentUserEmail)
    )

    init {
        startCloudSync()
        registerNetworkObserver()
        if (isNetworkAvailableFlow.value && outboxQueueFlow.value.isNotEmpty()) {
            viewModelScope.launch {
                flushEmailOutboxQueue(showFeedbackWhenEmpty = false)
            }
        }
        scheduleTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(SilentAutoSendPlanner.SCHEDULE_POLL_INTERVAL_MILLIS)
                checkAndExecuteScheduledEmailTask()
            }
        }
    }

    private fun startCloudSync() {
        firestoreObserverJob?.cancel()
        localAcademicYearsSyncJob?.cancel()

        firestoreObserverJob = viewModelScope.launch {
            repository.ensureSeededIfEmpty()

            when (val initialFetch = firestoreRepository.fetchWorkspaceServerFirst(currentUserId)) {
                is ServerFetchResult.Exists -> {
                    applyRemoteWorkspace(initialFetch.snapshot)
                }
                ServerFetchResult.NotFoundOnServer -> {
                    handleInitialCloudCreation()
                }
                is ServerFetchResult.UnavailableOffline -> {
                    val msg = initialFetch.error.localizedMessage
                        ?: "Unable to reach Cloud Firestore right now"
                    cloudSyncErrorFlow.value = msg
                    _events.tryEmit(UiEvent.ShowMessage("Cloud load failed: $msg"))
                    isWorkspaceReady = true
                    isSeededFlow.value = true
                }
            }

            firestoreRepository.observeWorkspace(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w("AcademicVM", "Firestore workspace observe error", rootError)
                    val msg = rootError.localizedMessage ?: "Cloud sync paused"
                    cloudSyncErrorFlow.value = msg
                    _events.tryEmit(UiEvent.ShowMessage("Cloud sync error: $msg"))
                    isWorkspaceReady = true
                    isSeededFlow.value = true
                }
                .collect { remote ->
                    when (remote) {
                        CloudWorkspaceSnapshot.NotCreatedYet -> {
                            handleInitialCloudCreation()
                        }
                        is CloudWorkspaceSnapshot.Exists -> {
                            applyRemoteWorkspace(remote)
                        }
                    }
                }
        }

        localAcademicYearsSyncJob = viewModelScope.launch {
            repository.academicYears.collect { years ->
                if (!isWorkspaceReady || applyingRemoteSnapshot) return@collect
                if (years == lastPushedAcademicYearsSnapshot) return@collect
                hasPendingAcademicYearsSync = true
                academicYearsDebouncePushJob?.cancel()
                academicYearsDebouncePushJob = viewModelScope.launch {
                    delay(150L)
                    if (!isWorkspaceReady || applyingRemoteSnapshot) return@launch
                    pushFullWorkspaceNow(yearsOverride = years)
                }
            }
        }
    }

    private suspend fun pushFullWorkspaceNow(
        yearsOverride: List<AcademicYearWithSemesters>? = null,
        profileOverride: StudentProfile? = null,
        calcOverride: Map<Long, CalculatorSubjectInput>? = null
    ) {
        cloudWriteMutex.withLock {
            val years = yearsOverride ?: repository.academicYears.first()
            val profile = profileOverride ?: studentProfileFlow.value
            val calc = calcOverride ?: calculatorInputsFlow.value
            lastPushedAcademicYearsSnapshot = years
            hasPendingAcademicYearsSync = false
            val result = firestoreRepository.saveFullWorkspace(
                userId = currentUserId,
                profile = profile,
                academicYears = years,
                calculatorEntries = calc
            )
            result.onSuccess {
                cloudSyncErrorFlow.value = null
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to save to Cloud Firestore"
                cloudSyncErrorFlow.value = msg
                _events.tryEmit(UiEvent.ShowMessage("Cloud save failed: $msg"))
            }
        }
    }

    private suspend fun handleInitialCloudCreation() {
        val localYears = repository.academicYears.first()
        val localProfile = profileStore.loadProfile()
        val localCalc = profileStore.loadCalculatorInputs()
        val hasLocalData = localYears.isNotEmpty() || localProfile.hasAnyUserFields() || localCalc.isNotEmpty()
        val canMigrateLegacy = (!profileStore.isLocalMigrationConsumed() || isWorkspaceReady) && hasLocalData

        if (canMigrateLegacy) {
            lastPushedAcademicYearsSnapshot = localYears
            val result = firestoreRepository.createWorkspace(
                userId = currentUserId,
                profile = localProfile,
                academicYears = localYears,
                calculatorEntries = localCalc
            )
            result.onSuccess {
                profileStore.setLocalMigrationConsumed(true)
                cloudSyncErrorFlow.value = null
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to initialize Cloud Firestore"
                cloudSyncErrorFlow.value = msg
                _events.tryEmit(UiEvent.ShowMessage("Cloud save failed: $msg"))
            }
        } else {
            applyingRemoteSnapshot = true
            try {
                lastPushedAcademicYearsSnapshot = emptyList()
                repository.clearAllData()
                profileStore.clearUserSessionData()
                studentProfileFlow.value = StudentProfile()
                calculatorInputsFlow.value = emptyMap()
                outboxQueueFlow.value = emptyList()
            } finally {
                applyingRemoteSnapshot = false
            }
            val result = firestoreRepository.createWorkspace(
                userId = currentUserId,
                profile = StudentProfile(),
                academicYears = emptyList(),
                calculatorEntries = emptyMap()
            )
            result.onSuccess {
                profileStore.setLocalMigrationConsumed(true)
                cloudSyncErrorFlow.value = null
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to initialize Cloud Firestore"
                cloudSyncErrorFlow.value = msg
                _events.tryEmit(UiEvent.ShowMessage("Cloud save failed: $msg"))
            }
        }
        isWorkspaceReady = true
        isSeededFlow.value = true
        checkAndExecuteScheduledEmailTask()
    }

    private suspend fun applyRemoteWorkspace(remote: CloudWorkspaceSnapshot.Exists) {
        profileStore.setLocalMigrationConsumed(true)
        var timetableChanged = false
        applyingRemoteSnapshot = true
        try {
            if (remote.profile != studentProfileFlow.value) {
                profileStore.saveProfile(remote.profile)
                studentProfileFlow.value = remote.profile
            }
            if (remote.calculatorEntries != calculatorInputsFlow.value) {
                profileStore.saveCalculatorInputs(remote.calculatorEntries)
                calculatorInputsFlow.value = remote.calculatorEntries
            }
            if (remote.timetable != timetableFlow.value) {
                profileStore.saveTimetable(remote.timetable)
                timetableFlow.value = remote.timetable
                timetableChanged = true
            }
            if (remote.timetableSettings != timetableSettingsFlow.value) {
                profileStore.saveTimetableSettings(remote.timetableSettings)
                timetableSettingsFlow.value = remote.timetableSettings
                timetableChanged = true
            }
            val currentLocalYears = repository.academicYears.first()
            lastPushedAcademicYearsSnapshot = remote.academicYears
            if (remote.academicYears != currentLocalYears) {
                repository.syncCloudAcademicYears(remote.academicYears)
            }
        } finally {
            applyingRemoteSnapshot = false
        }
        if (timetableChanged || TimetableScheduleHelper.hasAnyPeriods(remote.timetable)) {
            rescheduleTimetableAlarmsInternal(remote.timetable, remote.timetableSettings)
        }
        cloudSyncErrorFlow.value = null
        isWorkspaceReady = true
        isSeededFlow.value = true
        checkAndExecuteScheduledEmailTask()
    }

    fun dismissCloudSyncError() {
        cloudSyncErrorFlow.value = null
    }

    fun dismissTimetableError() {
        timetableErrorFlow.value = null
    }

    fun rescheduleTimetableAlarms() {
        rescheduleTimetableAlarmsInternal(timetableFlow.value, timetableSettingsFlow.value)
    }

    private fun rescheduleTimetableAlarmsInternal(
        timetable: Map<String, List<TimetablePeriod>>,
        settings: TimetableSettings
    ) {
        val app = getApplication<Application>()
        if (!TimetableScheduleHelper.hasAnyPeriods(timetable)) {
            TimetableAlarmScheduler.cancelAllAlarms(app)
        } else {
            TimetableAlarmScheduler.rescheduleAll(app, timetable, settings)
        }
    }

    fun uploadTimetable(uri: Uri) {
        if (isParsingTimetableFlow.value) return
        viewModelScope.launch {
            isParsingTimetableFlow.value = true
            timetableErrorFlow.value = null
            try {
                val app = getApplication<Application>()
                val parseResult = timetableAiParser.parseFromUri(app, uri)
                parseResult.onSuccess { parsed ->
                    val normalized = TimetableScheduleHelper.normalizeTimetable(parsed)
                    timetableFlow.value = normalized
                    profileStore.saveTimetable(normalized)
                    rescheduleTimetableAlarmsInternal(normalized, timetableSettingsFlow.value)
                    pushTimetableToCloud(normalized)
                    triggerSavedIndicator()
                    _events.tryEmit(
                        UiEvent.ShowMessage("Timetable updated and synced!", isSuccess = true)
                    )
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Failed to parse timetable."
                    timetableErrorFlow.value = msg
                    _events.tryEmit(UiEvent.ShowMessage(msg))
                }
            } finally {
                isParsingTimetableFlow.value = false
            }
        }
    }

    fun updateGlobalReminderMinutes(minutes: Int?) {
        val clean = minutes?.takeIf { it in 1..180 }
        val nextSettings = TimetableSettings(globalReminderMinutes = clean)
        timetableSettingsFlow.value = nextSettings
        profileStore.saveTimetableSettings(nextSettings)
        rescheduleTimetableAlarmsInternal(timetableFlow.value, nextSettings)
        triggerSavedIndicator()
        viewModelScope.launch {
            pushTimetableSettingsToCloud(nextSettings)
        }
        val label = if (clean == null) "Global reminder turned off" else "Global reminder set to $clean min before start"
        _events.tryEmit(UiEvent.ShowMessage(label, isSuccess = true))
    }

    fun editTimetablePeriodSubject(
        dayKey: String,
        periodIndex: Int,
        fallbackPeriod: TimetablePeriod,
        newSubject: String
    ) {
        val current = timetableFlow.value
        val dayPeriods = current[dayKey].orEmpty().toMutableList()
        val cleanName = newSubject.trim().take(80).ifEmpty { "Free" }
        if (periodIndex in dayPeriods.indices) {
            dayPeriods[periodIndex] = dayPeriods[periodIndex].copy(subject = cleanName)
        } else {
            val matchIdx = dayPeriods.indexOfFirst {
                it.startTime == fallbackPeriod.startTime && it.endTime == fallbackPeriod.endTime
            }
            if (matchIdx >= 0) {
                dayPeriods[matchIdx] = dayPeriods[matchIdx].copy(subject = cleanName)
            } else {
                dayPeriods.add(fallbackPeriod.copy(subject = cleanName))
            }
        }
        val updated = current.toMutableMap().apply { put(dayKey, dayPeriods) }
        val normalized = TimetableScheduleHelper.normalizeTimetable(updated)
        timetableFlow.value = normalized
        profileStore.saveTimetable(normalized)
        rescheduleTimetableAlarmsInternal(normalized, timetableSettingsFlow.value)
        triggerSavedIndicator()
        viewModelScope.launch {
            pushTimetableToCloud(normalized)
        }
        _events.tryEmit(UiEvent.ShowMessage("Updated period to $cleanName", isSuccess = true))
    }

    fun updateTimetablePeriodReminder(
        dayKey: String,
        periodIndex: Int,
        fallbackPeriod: TimetablePeriod,
        customMinutes: Int?
    ) {
        val current = timetableFlow.value
        val dayPeriods = current[dayKey].orEmpty().toMutableList()
        val cleanMinutes = customMinutes?.takeIf { it in 1..180 }
        if (periodIndex in dayPeriods.indices) {
            dayPeriods[periodIndex] = dayPeriods[periodIndex].copy(customReminderMinutes = cleanMinutes)
        } else {
            val matchIdx = dayPeriods.indexOfFirst {
                it.startTime == fallbackPeriod.startTime && it.endTime == fallbackPeriod.endTime
            }
            if (matchIdx >= 0) {
                dayPeriods[matchIdx] = dayPeriods[matchIdx].copy(customReminderMinutes = cleanMinutes)
            } else {
                dayPeriods.add(fallbackPeriod.copy(customReminderMinutes = cleanMinutes))
            }
        }
        val updated = current.toMutableMap().apply { put(dayKey, dayPeriods) }
        val normalized = TimetableScheduleHelper.normalizeTimetable(updated)
        timetableFlow.value = normalized
        profileStore.saveTimetable(normalized)
        rescheduleTimetableAlarmsInternal(normalized, timetableSettingsFlow.value)
        triggerSavedIndicator()
        viewModelScope.launch {
            pushTimetableToCloud(normalized)
        }
        val msg = if (cleanMinutes != null) {
            "Reminder set to $cleanMinutes min before start"
        } else {
            "Using global reminder default"
        }
        _events.tryEmit(UiEvent.ShowMessage(msg, isSuccess = true))
    }

    private suspend fun pushTimetableToCloud(timetable: Map<String, List<TimetablePeriod>>) {
        cloudWriteMutex.withLock {
            val years = repository.academicYears.first()
            val result = firestoreRepository.saveTimetable(
                userId = currentUserId,
                timetable = timetable,
                fallbackProfile = studentProfileFlow.value,
                fallbackYears = years,
                fallbackCalc = calculatorInputsFlow.value,
                fallbackSettings = timetableSettingsFlow.value
            )
            result.onSuccess {
                cloudSyncErrorFlow.value = null
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to save timetable to Cloud Firestore"
                cloudSyncErrorFlow.value = msg
                _events.tryEmit(UiEvent.ShowMessage("Cloud save failed: $msg"))
            }
        }
    }

    private suspend fun pushTimetableSettingsToCloud(settings: TimetableSettings) {
        cloudWriteMutex.withLock {
            val years = repository.academicYears.first()
            val result = firestoreRepository.saveTimetableSettings(
                userId = currentUserId,
                settings = settings,
                fallbackProfile = studentProfileFlow.value,
                fallbackYears = years,
                fallbackCalc = calculatorInputsFlow.value,
                fallbackTimetable = timetableFlow.value
            )
            result.onSuccess {
                cloudSyncErrorFlow.value = null
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to save reminder settings"
                cloudSyncErrorFlow.value = msg
                _events.tryEmit(UiEvent.ShowMessage("Cloud save failed: $msg"))
            }
        }
    }

    suspend fun prepareForSignOut() {
        academicYearsDebouncePushJob?.cancel()
        if (isWorkspaceReady && hasPendingAcademicYearsSync) {
            runCatching { pushFullWorkspaceNow() }
        }
        isWorkspaceReady = false
        firestoreObserverJob?.cancel()
        localAcademicYearsSyncJob?.cancel()
        sgpaScheduleDebounceJob?.cancel()
        scheduleTickerJob?.cancel()
        lastPushedAcademicYearsSnapshot = null
        latestAllYears = emptyList()
        studentProfileFlow.value = StudentProfile()
        calculatorInputsFlow.value = emptyMap()
        outboxQueueFlow.value = emptyList()
        timetableFlow.value = emptyMap()
        timetableSettingsFlow.value = TimetableSettings()
        timetableErrorFlow.value = null
        TimetableAlarmScheduler.cancelAllAlarms(getApplication())
        repository.clearAllData()
        profileStore.clearUserSessionData()
        profileStore.setLocalMigrationConsumed(true)
    }

    override fun onCleared() {
        super.onCleared()
        firestoreObserverJob?.cancel()
        localAcademicYearsSyncJob?.cancel()
        academicYearsDebouncePushJob?.cancel()
        sgpaScheduleDebounceJob?.cancel()
        scheduleTickerJob?.cancel()
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
    }

    private fun checkCurrentInternetAvailable(): Boolean {
        val cm = connectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkObserver() {
        val cm = connectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isNetworkAvailableFlow.value = true
                viewModelScope.launch {
                    if (outboxQueueFlow.value.isNotEmpty()) {
                        flushEmailOutboxQueue(showFeedbackWhenEmpty = false)
                    }
                    checkAndExecuteScheduledEmailTask()
                }
            }

            override fun onLost(network: Network) {
                isNetworkAvailableFlow.value = checkCurrentInternetAvailable()
            }
        }
        networkCallback = callback
        runCatching { cm.registerDefaultNetworkCallback(callback) }
    }

    private fun triggerSavedIndicator() {
        savedBadgeJob?.cancel()
        savedBadgeJob = viewModelScope.launch {
            showSavedBadgeFlow.value = true
            delay(1800)
            showSavedBadgeFlow.value = false
        }
    }

    fun beginSplashReveal() {
        SplashSessionState.hasPlayedInSession = true
        if (splashPhaseFlow.value == SplashPhase.ACTIVE) {
            splashPhaseFlow.value = SplashPhase.EXITING
        }
        if (homeRevealStateFlow.value == HomeRevealState.WAITING_FOR_SPLASH) {
            homeRevealStateFlow.value = HomeRevealState.ANIMATING_IN
            settleRevealJob?.cancel()
            settleRevealJob = viewModelScope.launch {
                delay(800L)
                homeRevealStateFlow.value = HomeRevealState.SETTLED
            }
        }
    }

    fun finishSplash() {
        SplashSessionState.hasPlayedInSession = true
        splashPhaseFlow.value = SplashPhase.FINISHED
        if (homeRevealStateFlow.value == HomeRevealState.WAITING_FOR_SPLASH) {
            homeRevealStateFlow.value = HomeRevealState.SETTLED
        }
    }

    fun selectDestination(destination: AppDestination) {
        if (destination != AppDestination.HOME && homeRevealStateFlow.value == HomeRevealState.ANIMATING_IN) {
            settleRevealJob?.cancel()
            homeRevealStateFlow.value = HomeRevealState.SETTLED
        }
        if (destination == AppDestination.PERFORMANCE && destinationFlow.value == AppDestination.PERFORMANCE) {
            selectedPerfYearIdFlow.value = null
            selectedPerfSemNumberFlow.value = null
        }
        destinationFlow.value = destination
    }

    fun selectActiveYear(yearId: Long) {
        selectedActiveYearIdFlow.value = yearId
        val year = uiState.value.activeYears.firstOrNull { it.year.id == yearId }
        if (year != null) {
            selectedSemesterNumberFlow.value =
                if (year.sem1.semester.isCompleted && !year.sem2.semester.isCompleted) 2 else 1
        }
    }

    fun selectSemester(semesterNumber: Int) {
        selectedSemesterNumberFlow.value = semesterNumber.coerceIn(1, 2)
    }

    fun selectExamTab(tab: ExamTab) {
        selectedExamTabFlow.value = tab
    }

    fun openPerformanceYear(yearId: Long) {
        selectedPerfYearIdFlow.value = yearId
        selectedPerfSemNumberFlow.value = null
    }

    fun openPerformanceSemester(semesterNumber: Int) {
        if (selectedPerfYearIdFlow.value != null) {
            selectedPerfSemNumberFlow.value = semesterNumber.coerceIn(1, 2)
        }
    }

    fun navigatePerformanceBack() {
        when {
            selectedPerfSemNumberFlow.value != null -> {
                selectedPerfSemNumberFlow.value = null
            }
            selectedPerfYearIdFlow.value != null -> {
                selectedPerfYearIdFlow.value = null
            }
            else -> {
                destinationFlow.value = AppDestination.HOME
            }
        }
    }

    fun createAcademicYear(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val newId = repository.createAcademicYear(clean)
            selectedActiveYearIdFlow.value = newId
            selectedSemesterNumberFlow.value = 1
            selectedExamTabFlow.value = ExamTab.MID_1
            destinationFlow.value = AppDestination.HOME
            triggerSavedIndicator()
            _events.tryEmit(UiEvent.ShowMessage("Created $clean", isSuccess = true))
        }
    }

    fun deleteAcademicYear(yearId: Long) {
        viewModelScope.launch {
            repository.deleteAcademicYear(yearId)
            pruneCalculatorInputsFromLatestYears()
            triggerSavedIndicator()
            _events.tryEmit(UiEvent.ShowMessage("Academic Year deleted"))
            scheduleSilent24HourEvaluation(preferredYearId = null, debounceMs = 0L)
        }
    }

    fun addTheorySubject(semesterId: Long, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.addSubject(semesterId, clean, isLab = false)
            triggerSavedIndicator()
        }
    }

    fun addLabSubject(semesterId: Long, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.addSubject(semesterId, clean, isLab = true)
            triggerSavedIndicator()
        }
    }

    fun renameSubject(subject: SubjectEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repository.renameSubject(subject, newName)
            triggerSavedIndicator()
        }
    }

    fun deleteSubject(subjectId: Long) {
        viewModelScope.launch {
            repository.deleteSubject(subjectId)
            val updated = calculatorInputsFlow.value - subjectId
            if (updated.size != calculatorInputsFlow.value.size) {
                calculatorInputsFlow.value = updated
                profileStore.saveCalculatorInputs(updated)
            }
            triggerSavedIndicator()
        }
    }

    fun updateMidMark(subject: SubjectEntity, midIndex: Int, value: String) {
        viewModelScope.launch {
            repository.updateMidMark(subject, midIndex, value)
            triggerSavedIndicator()
        }
    }

    fun toggleMidAbsent(subject: SubjectEntity, midIndex: Int) {
        viewModelScope.launch {
            repository.toggleMidAbsent(subject, midIndex)
            triggerSavedIndicator()
        }
    }

    fun updateSemMarks(subject: SubjectEntity, value: String) {
        viewModelScope.launch {
            repository.updateSemMarks(subject, value)
            triggerSavedIndicator()
        }
    }

    fun updateSemGrade(subject: SubjectEntity, grade: String) {
        viewModelScope.launch {
            repository.updateSemGrade(subject, grade)
            triggerSavedIndicator()
        }
    }

    fun updateSgpaDraft(semester: SemesterEntity, sgpaText: String) {
        viewModelScope.launch {
            repository.updateSgpaDraft(semester, sgpaText)
            triggerSavedIndicator()
            scheduleSilent24HourEvaluation(
                preferredYearId = semester.academicYearId,
                debounceMs = SilentAutoSendPlanner.SGPA_DEBOUNCE_MILLIS
            )
        }
    }

    fun confirmSemesterSgpa(
        year: AcademicYearEntity,
        semester: SemesterEntity,
        sgpaText: String
    ) {
        viewModelScope.launch {
            when (val result = repository.confirmSemesterSgpa(year, semester, sgpaText)) {
                is ConfirmSgpaResult.InvalidInput -> {
                    _events.tryEmit(
                        UiEvent.ShowMessage("Enter a valid SGPA between 0.00 and 10.00")
                    )
                }
                is ConfirmSgpaResult.SemesterCompleted -> {
                    triggerSavedIndicator()
                    _events.tryEmit(
                        UiEvent.ShowMessage(
                            "${result.semesterLabel} marked Completed (SGPA ${String.format(java.util.Locale.US, "%.2f", result.sgpa)})",
                            isSuccess = true
                        )
                    )
                    scheduleSilent24HourEvaluation(
                        preferredYearId = year.id,
                        debounceMs = SilentAutoSendPlanner.SGPA_DEBOUNCE_MILLIS
                    )
                }
                is ConfirmSgpaResult.YearCompleted -> {
                    pruneCalculatorInputsFromLatestYears()
                    triggerSavedIndicator()
                    selectedPerfYearIdFlow.value = null
                    selectedPerfSemNumberFlow.value = null
                    destinationFlow.value = AppDestination.PERFORMANCE
                    _events.tryEmit(
                        UiEvent.ShowMessage(
                            "Academic Year Completed! Moved to Performance",
                            isSuccess = true
                        )
                    )
                    scheduleSilent24HourEvaluation(
                        preferredYearId = year.id,
                        debounceMs = SilentAutoSendPlanner.SGPA_DEBOUNCE_MILLIS
                    )
                }
            }
        }
    }

    fun unlockSemester(semester: SemesterEntity) {
        viewModelScope.launch {
            repository.unlockSemester(semester)
            triggerSavedIndicator()
            scheduleSilent24HourEvaluation(
                preferredYearId = semester.academicYearId,
                debounceMs = SilentAutoSendPlanner.SGPA_DEBOUNCE_MILLIS
            )
        }
    }

    fun reopenAcademicYear(yearId: Long) {
        viewModelScope.launch {
            repository.reopenAcademicYear(yearId)
            selectedPerfYearIdFlow.value = null
            selectedPerfSemNumberFlow.value = null
            selectedActiveYearIdFlow.value = yearId
            selectedSemesterNumberFlow.value = 1
            destinationFlow.value = AppDestination.HOME
            triggerSavedIndicator()
            _events.tryEmit(UiEvent.ShowMessage("Moved back to Home for editing"))
        }
    }

    fun updateCalculatorCredits(subjectId: Long, rawCredits: String) {
        val sanitized = SgpaCalculatorEngine.sanitizeCreditInput(rawCredits)
        val currentMap = calculatorInputsFlow.value
        val existing = currentMap[subjectId] ?: CalculatorSubjectInput()
        val updatedEntry = existing.copy(creditsText = sanitized)
        val nextMap = if (updatedEntry.creditsText.isEmpty() && updatedEntry.grade.isEmpty()) {
            currentMap - subjectId
        } else {
            currentMap + (subjectId to updatedEntry)
        }
        calculatorInputsFlow.value = nextMap
        profileStore.saveCalculatorInputs(nextMap)
        if (isWorkspaceReady) {
            viewModelScope.launch {
                pushFullWorkspaceNow(calcOverride = nextMap)
            }
        }
        triggerSavedIndicator()
    }

    fun updateCalculatorGrade(subjectId: Long, grade: String) {
        val clean = grade.trim()
        if (clean.isNotEmpty() && SgpaCalculatorEngine.gradeToPoints(clean) == null) return
        val currentMap = calculatorInputsFlow.value
        val existing = currentMap[subjectId] ?: CalculatorSubjectInput()
        val updatedEntry = existing.copy(grade = clean)
        val nextMap = if (updatedEntry.creditsText.isEmpty() && updatedEntry.grade.isEmpty()) {
            currentMap - subjectId
        } else {
            currentMap + (subjectId to updatedEntry)
        }
        calculatorInputsFlow.value = nextMap
        profileStore.saveCalculatorInputs(nextMap)
        if (isWorkspaceReady) {
            viewModelScope.launch {
                pushFullWorkspaceNow(calcOverride = nextMap)
            }
        }
        triggerSavedIndicator()
    }

    fun resetCalculatorForCurrentSemester() {
        val target = uiState.value.calculatorTarget
        val nextMap = if (target == null) {
            emptyMap()
        } else {
            val targetIds = target.subjects.map { it.id }.toSet()
            calculatorInputsFlow.value.filterKeys { it !in targetIds }
        }
        calculatorInputsFlow.value = nextMap
        profileStore.saveCalculatorInputs(nextMap)
        if (isWorkspaceReady) {
            viewModelScope.launch {
                pushFullWorkspaceNow(calcOverride = nextMap)
            }
        }
        triggerSavedIndicator()
        _events.tryEmit(UiEvent.ShowMessage("Calculator cleared"))
    }

    private suspend fun pruneCalculatorInputsFromLatestYears() {
        val years = repository.academicYears.first()
        val activeSubjectIds = years.filter { !it.year.isCompleted }
            .flatMap { it.semesters }
            .flatMap { it.subjects }
            .map { it.id }
            .toSet()
        val current = calculatorInputsFlow.value
        val pruned = current.filterKeys { it in activeSubjectIds }
        if (pruned.size != current.size) {
            calculatorInputsFlow.value = pruned
            profileStore.saveCalculatorInputs(pruned)
            if (isWorkspaceReady) {
                pushFullWorkspaceNow(yearsOverride = years, calcOverride = pruned)
            }
        }
    }

    fun resetSampleData() {
        viewModelScope.launch {
            autoSelectedInitialSemester = false
            repository.resetSampleData()
            calculatorInputsFlow.value = emptyMap()
            profileStore.saveCalculatorInputs(emptyMap())
            if (isWorkspaceReady) {
                pushFullWorkspaceNow(calcOverride = emptyMap())
            }
            selectedActiveYearIdFlow.value = null
            selectedSemesterNumberFlow.value = 1
            selectedExamTabFlow.value = ExamTab.MID_1
            selectedPerfYearIdFlow.value = null
            selectedPerfSemNumberFlow.value = null
            triggerSavedIndicator()
            _events.tryEmit(UiEvent.ShowMessage("Sample data restored", isSuccess = true))
        }
    }

    fun saveStudentProfile(name: String, studentId: String, branch: String, email: String) {
        val cleanName = name.trim()
        val cleanId = studentId.trim()
        val cleanBranch = branch.trim()
        val cleanEmail = email.trim()

        if (cleanName.isEmpty() || cleanEmail.isEmpty()) {
            _events.tryEmit(
                UiEvent.ShowMessage("Please enter your Name and Recipient Email")
            )
            return
        }

        val updated = studentProfileFlow.value.copy(
            name = cleanName,
            studentId = cleanId,
            branch = cleanBranch,
            email = cleanEmail
        )
        profileStore.saveProfile(updated)
        studentProfileFlow.value = updated
        if (isWorkspaceReady) {
            viewModelScope.launch {
                pushFullWorkspaceNow(profileOverride = updated)
            }
        }
        triggerSavedIndicator()
        _events.tryEmit(UiEvent.ShowMessage("Profile saved successfully!", isSuccess = true))
        scheduleSilent24HourEvaluation(
            preferredYearId = null,
            debounceMs = SilentAutoSendPlanner.SGPA_DEBOUNCE_MILLIS
        )
    }

    fun setAutoSendEmailEnabled(enabled: Boolean) {
        val updated = studentProfileFlow.value.copy(autoSendEnabled = enabled)
        profileStore.saveProfile(updated)
        studentProfileFlow.value = updated
        if (isWorkspaceReady) {
            viewModelScope.launch {
                pushFullWorkspaceNow(profileOverride = updated)
            }
        }
        triggerSavedIndicator()
        scheduleSilent24HourEvaluation(
            preferredYearId = null,
            debounceMs = if (enabled) SilentAutoSendPlanner.SGPA_DEBOUNCE_MILLIS else 0L
        )
    }

    fun sendCurrentReportNow() {
        viewModelScope.launch {
            val profile = studentProfileFlow.value
            val years = latestAllYears.ifEmpty { repository.academicYears.first() }
            val completedSems = years.filter { it.year.isCompleted }
                .flatMap { it.semesters }
                .mapNotNull { it.semester.sgpa }
            val cgpa = safeAverage(completedSems)
            val (html, pdfDataUrl, excelDataUrl) = withContext(Dispatchers.Default) {
                val reportHtml = EmailJsReportService.buildFullReportHtml(profile, years, cgpa)
                val (pdfUrl, excelUrl) = EmailJsReportService.buildSafeAttachments(
                    pdfGenerator = { AcademicPdfExporter.exportCompactAllAcademicYears(years, cgpa) },
                    excelGenerator = { AcademicExcelExporter.exportAllAcademicYears(years, cgpa) }
                )
                Triple(reportHtml, pdfUrl, excelUrl)
            }
            val report = QueuedEmailReport(
                id = UUID.randomUUID().toString(),
                toEmail = profile.email.trim(),
                studentName = profile.name.trim(),
                studentId = profile.studentId.trim(),
                studentBranch = profile.branch.trim(),
                reportSubject = EmailJsReportService.buildDefaultSubject(profile.name, profile.studentId),
                reportHtml = html,
                triggerLabel = "Manual Report",
                createdAtMillis = System.currentTimeMillis(),
                pdfAttachment = pdfDataUrl,
                excelAttachment = excelDataUrl
            )
            dispatchOrQueueEmailReport(report, isAutomatic = false)
        }
    }

    fun flushOutboxNow() {
        viewModelScope.launch {
            flushEmailOutboxQueue(showFeedbackWhenEmpty = true)
        }
    }

    fun clearOutboxQueue() {
        outboxQueueFlow.value = emptyList()
        profileStore.saveOutboxQueue(emptyList())
        _events.tryEmit(UiEvent.ShowMessage("Outbox queue cleared"))
    }

    private fun scheduleSilent24HourEvaluation(preferredYearId: Long?, debounceMs: Long) {
        sgpaScheduleDebounceJob?.cancel()
        sgpaScheduleDebounceJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            val years = repository.academicYears.first()
            val profile = studentProfileFlow.value
            val currentTask = profileStore.loadScheduledEmailTask()
            val sentSignatures = profileStore.loadSentSgpaSignatures()
            val nextTask = SilentAutoSendPlanner.reconcileScheduledTask(
                years = years,
                profile = profile,
                currentTask = currentTask,
                sentSignatures = sentSignatures,
                nowMillis = System.currentTimeMillis(),
                preferredYearId = preferredYearId
            )
            profileStore.saveScheduledEmailTask(nextTask)
        }
    }

    private suspend fun checkAndExecuteScheduledEmailTask() {
        autoSendMutex.withLock {
            val task = profileStore.loadScheduledEmailTask() ?: return
            val now = System.currentTimeMillis()
            if (now < task.sendAtMillis) return

            val profile = studentProfileFlow.value
            if (!profile.autoSendEnabled) return
            val recipient = profile.email.trim()
            if (recipient.isEmpty() || !recipient.contains("@")) return

            val sentSignatures = profileStore.loadSentSgpaSignatures()
            if (task.sgpaSignature in sentSignatures) {
                profileStore.saveScheduledEmailTask(null)
                return
            }

            if (!isNetworkAvailableFlow.value) return
            if (!EmailJsReportService.resolveConfig().isConfigured) return

            val years = repository.academicYears.first()
            val targetYear = years.firstOrNull { it.year.id == task.yearId }
            if (targetYear == null) {
                profileStore.saveScheduledEmailTask(null)
                return
            }

            val currentSig = SilentAutoSendPlanner.computeSgpaSignature(
                targetYear.sem1.semester,
                targetYear.sem2.semester
            )
            if (currentSig == null || currentSig != task.sgpaSignature) {
                val reconciled = SilentAutoSendPlanner.reconcileScheduledTask(
                    years = years,
                    profile = profile,
                    currentTask = null,
                    sentSignatures = sentSignatures,
                    nowMillis = now,
                    preferredYearId = task.yearId
                )
                profileStore.saveScheduledEmailTask(reconciled)
                return
            }

            val completedSems = years.filter { it.year.isCompleted }
                .flatMap { it.semesters }
                .mapNotNull { it.semester.sgpa }
            val cgpa = safeAverage(completedSems)

            val (html, pdfDataUrl, excelDataUrl) = withContext(Dispatchers.Default) {
                val reportHtml = EmailJsReportService.buildYearReportHtml(profile, targetYear, cgpa)
                val (pdfUrl, excelUrl) = EmailJsReportService.buildSafeAttachments(
                    pdfGenerator = { AcademicPdfExporter.exportCompactAcademicYear(targetYear) },
                    excelGenerator = { AcademicExcelExporter.exportAcademicYear(targetYear) }
                )
                Triple(reportHtml, pdfUrl, excelUrl)
            }

            val report = QueuedEmailReport(
                id = UUID.randomUUID().toString(),
                toEmail = recipient,
                studentName = profile.name.trim(),
                studentId = profile.studentId.trim(),
                studentBranch = profile.branch.trim(),
                reportSubject = EmailJsReportService.buildDefaultSubject(profile.name, profile.studentId),
                reportHtml = html,
                triggerLabel = "${targetYear.year.title} Scheduled Report",
                createdAtMillis = now,
                pdfAttachment = pdfDataUrl,
                excelAttachment = excelDataUrl
            )

            when (EmailJsReportService.sendQueuedReport(report)) {
                is EmailSendResult.Success -> {
                    profileStore.saveSentSgpaSignatures(sentSignatures + task.sgpaSignature)
                    profileStore.saveScheduledEmailTask(null)
                }
                else -> {
                    // Keep task pending silently for next reconnect / 60s check without toast spam
                }
            }
        }
    }

    private suspend fun dispatchOrQueueEmailReport(
        report: QueuedEmailReport,
        isAutomatic: Boolean
    ) {
        val profile = studentProfileFlow.value
        if (report.toEmail.isBlank() || !report.toEmail.contains("@")) {
            _events.tryEmit(
                UiEvent.ShowMessage("Add a valid email in Profile to send reports")
            )
            return
        }

        if (!isNetworkAvailableFlow.value) {
            enqueueOutboxReport(report.copy(lastError = "Waiting for internet connection"))
            _events.tryEmit(
                UiEvent.ShowMessage("Offline: Email report queued in outbox")
            )
            return
        }

        val config = EmailJsReportService.resolveConfig()
        if (!config.isConfigured) {
            _events.tryEmit(
                UiEvent.ShowMessage(
                    if (isAutomatic) {
                        "Auto-send skipped: EmailJS credentials not configured"
                    } else {
                        "EmailJS service credentials are not configured"
                    }
                )
            )
            return
        }

        isSendingEmailFlow.value = true
        try {
            when (val result = EmailJsReportService.sendQueuedReport(report)) {
                is EmailSendResult.Success -> {
                    _events.tryEmit(
                        UiEvent.ShowMessage(
                            "Email report sent to ${report.toEmail}",
                            isSuccess = true
                        )
                    )
                }
                is EmailSendResult.NetworkFailure -> {
                    enqueueOutboxReport(report.copy(lastError = result.reason))
                    _events.tryEmit(
                        UiEvent.ShowMessage("No internet: Report queued in outbox")
                    )
                }
                is EmailSendResult.NotConfigured -> {
                    _events.tryEmit(UiEvent.ShowMessage(result.reason))
                }
                is EmailSendResult.ApiFailure -> {
                    _events.tryEmit(UiEvent.ShowMessage("Email failed: ${result.reason}"))
                }
            }
        } finally {
            isSendingEmailFlow.value = false
        }
    }

    private fun enqueueOutboxReport(report: QueuedEmailReport) {
        val next = outboxQueueFlow.value + report
        outboxQueueFlow.value = next
        profileStore.saveOutboxQueue(next)
    }

    private suspend fun flushEmailOutboxQueue(showFeedbackWhenEmpty: Boolean) {
        outboxMutex.withLock {
            val current = outboxQueueFlow.value
            if (current.isEmpty()) {
                if (showFeedbackWhenEmpty) {
                    _events.tryEmit(UiEvent.ShowMessage("Outbox queue is empty"))
                }
                return
            }

            if (!EmailJsReportService.resolveConfig().isConfigured) {
                if (showFeedbackWhenEmpty) {
                    _events.tryEmit(
                        UiEvent.ShowMessage("EmailJS service credentials are not configured")
                    )
                }
                return
            }

            isSendingEmailFlow.value = true
            var sentCount = 0
            val remaining = mutableListOf<QueuedEmailReport>()
            try {
                for (index in current.indices) {
                    val item = current[index]
                    when (val result = EmailJsReportService.sendQueuedReport(item)) {
                        is EmailSendResult.Success -> sentCount++
                        is EmailSendResult.NetworkFailure -> {
                            remaining.add(item.copy(lastError = result.reason))
                            remaining.addAll(current.drop(index + 1))
                            break
                        }
                        is EmailSendResult.NotConfigured -> {
                            remaining.add(item.copy(lastError = result.reason))
                            remaining.addAll(current.drop(index + 1))
                            break
                        }
                        is EmailSendResult.ApiFailure -> {
                            remaining.add(item.copy(lastError = result.reason))
                        }
                    }
                }
                outboxQueueFlow.value = remaining
                profileStore.saveOutboxQueue(remaining)
                if (sentCount > 0) {
                    _events.tryEmit(
                        UiEvent.ShowMessage(
                            "Sent $sentCount queued email report${if (sentCount > 1) "s" else ""}",
                            isSuccess = true
                        )
                    )
                } else if (showFeedbackWhenEmpty && remaining.isNotEmpty()) {
                    _events.tryEmit(
                        UiEvent.ShowMessage(remaining.first().lastError ?: "Unable to send queued reports")
                    )
                }
            } finally {
                isSendingEmailFlow.value = false
            }
        }
    }

    suspend fun buildJsonBackupContent(): String {
        val years = repository.academicYears.first()
        return AcademicBackupManager.exportToJson(studentProfileFlow.value, years)
    }

    fun restoreFromJsonBackup(jsonText: String) {
        viewModelScope.launch {
            val parsed = AcademicBackupManager.parseFromJson(jsonText)
            parsed.onSuccess { snapshot ->
                profileStore.saveProfile(snapshot.profile)
                studentProfileFlow.value = snapshot.profile
                repository.restoreAcademicYears(snapshot.years)
                calculatorInputsFlow.value = emptyMap()
                profileStore.saveCalculatorInputs(emptyMap())
                if (isWorkspaceReady) {
                    val syncedYears = repository.academicYears.first()
                    pushFullWorkspaceNow(
                        yearsOverride = syncedYears,
                        profileOverride = snapshot.profile,
                        calcOverride = emptyMap()
                    )
                }
                autoSelectedInitialSemester = false
                selectedActiveYearIdFlow.value = null
                selectedSemesterNumberFlow.value = 1
                selectedExamTabFlow.value = ExamTab.MID_1
                selectedPerfYearIdFlow.value = null
                selectedPerfSemNumberFlow.value = null
                triggerSavedIndicator()
                _events.tryEmit(
                    UiEvent.ShowMessage(
                        "Restored ${snapshot.years.size} academic year${if (snapshot.years.size == 1) "" else "s"} from backup",
                        isSuccess = true
                    )
                )
            }.onFailure { err ->
                _events.tryEmit(
                    UiEvent.ShowMessage("Invalid backup JSON: ${err.message ?: "Parse error"}")
                )
            }
        }
    }
}
