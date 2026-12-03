package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AcademicDatabase
import com.example.data.AcademicRepository
import com.example.data.AcademicYearEntity
import com.example.data.AcademicYearWithSemesters
import com.example.data.ConfirmSgpaResult
import com.example.data.ExamTab
import com.example.data.SemesterEntity
import com.example.data.SemesterWithSubjects
import com.example.data.SubjectEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppDestination {
    HOME,
    PERFORMANCE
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
    val completedSemesterCount: Int = 0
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

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var savedBadgeJob: Job? = null
    private var settleRevealJob: Job? = null
    private var autoSelectedInitialSemester = false

    private data class NavSelectionState(
        val destination: AppDestination,
        val selectedActiveYearId: Long?,
        val selectedSemesterNumber: Int,
        val selectedExamTab: ExamTab,
        val selectedPerfYearId: Long?,
        val selectedPerfSemNumber: Int?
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

    val uiState: StateFlow<AcademicUiState> = combine(
        repository.academicYears,
        navSelectionFlow,
        showSavedBadgeFlow,
        isSeededFlow,
        combine(splashPhaseFlow, homeRevealStateFlow) { s, h -> s to h }
    ) { allYears, nav, savedBadge, seeded, splashPair ->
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
        val calculatedCgpa = if (completedSems.isNotEmpty()) {
            completedSems.average()
        } else {
            null
        }

        AcademicUiState(
            isLoading = !seeded,
            splashPhase = splashPair.first,
            homeRevealState = splashPair.second,
            destination = nav.destination,
            activeYears = active,
            completedYears = completed,
            selectedActiveYearId = resolvedActiveId,
            selectedSemesterNumber = nav.selectedSemesterNumber,
            selectedExamTab = nav.selectedExamTab,
            selectedPerformanceYearId = resolvedPerfYearId,
            selectedPerformanceSemesterNumber = resolvedPerfSemNum,
            showSavedBadge = savedBadge,
            cgpa = calculatedCgpa,
            completedSemesterCount = completedSems.size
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
        }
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
                }
            }
        }
    }

    fun unlockSemester(semester: SemesterEntity) {
        viewModelScope.launch {
            repository.unlockSemester(semester)
            triggerSavedIndicator()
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
}
