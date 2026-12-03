package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AcademicBackupManager
import com.example.data.AcademicDatabase
import com.example.data.AcademicRepository
import com.example.data.AcademicYearEntity
import com.example.data.AcademicYearWithSemesters
import com.example.data.ConfirmSgpaResult
import com.example.data.ExamTab
import com.example.data.ProfilePreferencesStore
import com.example.data.QueuedEmailReport
import com.example.data.SemesterEntity
import com.example.data.SemesterWithSubjects
import com.example.data.SilentAutoSendPlanner
import com.example.data.StudentProfile
import com.example.data.SubjectEntity
import com.example.data.safeAverage
import com.example.email.EmailJsReportService
import com.example.email.EmailSendResult
import com.example.export.AcademicExcelExporter
import com.example.export.AcademicPdfExporter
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

enum class AppDestination {
    HOME,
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
    val isNetworkAvailable: Boolean = true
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
}

class AcademicViewModel(application: Application) : AndroidViewModel(application) {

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
    private val isSendingEmailFlow = MutableStateFlow(false)
    private val isNetworkAvailableFlow = MutableStateFlow(checkCurrentInternetAvailable())

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private val outboxMutex = Mutex()
    private val autoSendMutex = Mutex()
    private var savedBadgeJob: Job? = null
    private var settleRevealJob: Job? = null
    private var sgpaScheduleDebounceJob: Job? = null
    private var scheduleTickerJob: Job? = null
    private var autoSelectedInitialSemester = false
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
        isNetworkAvailableFlow
    ) { profile, outbox, isSending, isOnline ->
        ProfileEmailSlice(
            profile = profile,
            outbox = outbox,
            isSending = isSending,
            isOnline = isOnline
        )
    }

    val uiState: StateFlow<AcademicUiState> = combine(
        repository.academicYears,
        navSelectionFlow,
        metaSliceFlow,
        profileEmailSliceFlow
    ) { allYears, nav, meta, emailSlice ->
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
            isNetworkAvailable = emailSlice.isOnline
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AcademicUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeededIfEmpty()
            isSeededFlow.value = true
            checkAndExecuteScheduledEmailTask()
        }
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

    override fun onCleared() {
        super.onCleared()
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

    fun resetSampleData() {
        viewModelScope.launch {
            autoSelectedInitialSemester = false
            repository.resetSampleData()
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
