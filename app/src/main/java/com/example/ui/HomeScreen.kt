package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.data.AcademicYearWithSemesters
import com.example.data.ExamTab
import com.example.data.NowAndNextStatus
import com.example.data.SemesterWithSubjects
import com.example.data.SubjectEntity
import com.example.data.TimetableScheduleHelper
import com.example.data.formatGpa
import com.example.data.formatNumberClean
import com.example.data.sanitizeMarkInput
import com.example.ui.components.AppLogoBadge
import com.example.ui.components.ExecutiveCard
import com.example.ui.components.GradeDropdownSelector
import com.example.ui.components.SavedStatusPill
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberDark
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberSoftBorder
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSoftBorder
import com.example.ui.theme.IndigoDark
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.IndigoSoftBorder
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoseError
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate900
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateBorderStrong
import com.example.ui.theme.SlateSurfaceMuted
import com.example.ui.theme.TabularNumericStyle

@Composable
fun HomeScreen(
    uiState: AcademicUiState,
    onOpenNewYearDialog: () -> Unit,
    onOpenResetDialog: () -> Unit,
    onGoToPerformance: () -> Unit,
    onSelectSemester: (Int) -> Unit,
    onSelectExamTab: (ExamTab) -> Unit,
    onAddTheorySubject: (Long, String) -> Unit,
    onAddLabSubject: (Long, String) -> Unit,
    onRequestRenameSubject: (SubjectEntity) -> Unit,
    onDeleteSubject: (Long) -> Unit,
    onUpdateMidMark: (SubjectEntity, Int, String) -> Unit,
    onToggleMidAbsent: (SubjectEntity, Int) -> Unit,
    onUpdateSemMarks: (SubjectEntity, String) -> Unit,
    onUpdateSemGrade: (SubjectEntity, String) -> Unit,
    onUpdateSgpaDraft: (com.example.data.SemesterEntity, String) -> Unit,
    onConfirmSgpa: (com.example.data.AcademicYearEntity, com.example.data.SemesterEntity, String) -> Unit,
    onUnlockSemester: (com.example.data.SemesterEntity) -> Unit,
    onOpenReminderTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeYear = uiState.currentActiveYear
    val currentSemester = uiState.currentSemester
    var newTheoryInput by remember(currentSemester?.semester?.id) { mutableStateOf("") }
    var newLabInput by remember(currentSemester?.semester?.id) { mutableStateOf("") }
    var showAddLabBar by remember(currentSemester?.semester?.id) { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    val nowNext = remember(uiState.timetable, nowMillis) {
        TimetableScheduleHelper.computeNowAndNext(uiState.timetable, nowMillis)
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
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Executive Header
            item(key = "home_header") {
                StaggeredRevealBox(revealState = uiState.homeRevealState, staggerIndex = 0) {
                    HomeTopHeader(
                        selectedYear = activeYear,
                        showSavedBadge = uiState.showSavedBadge,
                        onOpenNewYearDialog = onOpenNewYearDialog,
                        onOpenResetDialog = onOpenResetDialog
                    )
                }
            }

            // Compact Live Timetable "Now & Next" Card
            item(key = "home_now_next_card") {
                StaggeredRevealBox(revealState = uiState.homeRevealState, staggerIndex = 0) {
                    NowAndNextCompactCard(
                        status = nowNext,
                        hasTimetable = TimetableScheduleHelper.hasAnyPeriods(uiState.timetable),
                        onClick = onOpenReminderTab
                    )
                }
            }

            if (activeYear == null || currentSemester == null) {
                item(key = "empty_active_years") {
                    StaggeredRevealBox(revealState = uiState.homeRevealState, staggerIndex = 1) {
                        EmptyActiveYearsCard(
                            hasCompletedYears = uiState.completedYears.isNotEmpty(),
                            onOpenNewYearDialog = onOpenNewYearDialog,
                            onGoToPerformance = onGoToPerformance
                        )
                    }
                }
            } else {
                // Segmented Semester Pill Toggle (SEM-1 / SEM-2)
                item(key = "semester_switcher") {
                    StaggeredRevealBox(revealState = uiState.homeRevealState, staggerIndex = 1) {
                        SemesterSegmentedToggle(
                            year = activeYear,
                            selectedSemesterNumber = uiState.selectedSemesterNumber,
                            onSelectSemester = onSelectSemester
                        )
                    }
                }

                // 4 Exam Sub-Tabs (Mid 1 | Mid 2 | Mid 3 | Sem Exam)
                item(key = "exam_sub_tabs") {
                    StaggeredRevealBox(revealState = uiState.homeRevealState, staggerIndex = 2) {
                        ExamSubTabBar(
                            selectedTab = uiState.selectedExamTab,
                            onSelectTab = onSelectExamTab
                        )
                    }
                }

                // Content per Exam Tab
                when (uiState.selectedExamTab) {
                    ExamTab.MID_1, ExamTab.MID_2, ExamTab.MID_3 -> {
                        val midIndex = when (uiState.selectedExamTab) {
                            ExamTab.MID_1 -> 1
                            ExamTab.MID_2 -> 2
                            else -> 3
                        }
                        item(key = "add_theory_bar") {
                            StaggeredRevealBox(revealState = uiState.homeRevealState, staggerIndex = 3) {
                                AddSubjectBar(
                                    value = newTheoryInput,
                                    onValueChange = { newTheoryInput = it },
                                    placeholder = "Add theory subject (syncs across Mids & Sem)",
                                    buttonLabel = "Add",
                                    inputTestTag = "add_theory_subject_input",
                                    buttonTestTag = "add_theory_subject_button",
                                    onAdd = {
                                        if (newTheoryInput.isNotBlank()) {
                                            onAddTheorySubject(currentSemester.semester.id, newTheoryInput)
                                            newTheoryInput = ""
                                        }
                                    }
                                )
                            }
                        }

                        if (currentSemester.theorySubjects.isEmpty()) {
                            item(key = "empty_theory") {
                                StaggeredRevealBox(revealState = uiState.homeRevealState, staggerIndex = 4) {
                                    EmptySectionCard(
                                        title = "No theory subjects yet",
                                        subtitle = "Add your theory subjects above. They will automatically appear in Mid 1, Mid 2, Mid 3, and Sem Exam."
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = currentSemester.theorySubjects,
                                key = { _, it -> "mid_${midIndex}_subj_${it.id}" }
                            ) { idx, subject ->
                                StaggeredRevealBox(
                                    revealState = uiState.homeRevealState,
                                    staggerIndex = 4 + idx.coerceAtMost(3)
                                ) {
                                    MidSubjectRowCard(
                                        subject = subject,
                                        midIndex = midIndex,
                                        onMarkChange = { value ->
                                            onUpdateMidMark(subject, midIndex, value)
                                        },
                                        onToggleAbsent = {
                                            onToggleMidAbsent(subject, midIndex)
                                        },
                                        onRename = { onRequestRenameSubject(subject) },
                                        onDelete = { onDeleteSubject(subject.id) }
                                    )
                                }
                            }

                            item(key = "mid_total_card_$midIndex") {
                                StaggeredRevealBox(revealState = uiState.homeRevealState, staggerIndex = 6) {
                                    MidTotalSummaryCard(
                                        examLabel = uiState.selectedExamTab.label,
                                        total = currentSemester.midTotal(midIndex),
                                        numericCount = currentSemester.midNumericCount(midIndex),
                                        absentCount = currentSemester.midAbsentCount(midIndex),
                                        totalSubjects = currentSemester.theorySubjects.size
                                    )
                                }
                            }
                        }
                    }

                    ExamTab.SEM_EXAM -> {
                        // Theory Subjects Section in Sem Exam
                        item(key = "sem_theory_header") {
                            SectionTitleRow(
                                title = "Theory Subjects",
                                count = currentSemester.theorySubjects.size,
                                subtitle = "Enter semester exam marks & grade"
                            )
                        }

                        if (currentSemester.theorySubjects.isEmpty()) {
                            item(key = "empty_sem_theory") {
                                EmptySectionCard(
                                    title = "No theory subjects added",
                                    subtitle = "Switch to Mid 1, Mid 2, or Mid 3 to add theory subjects."
                                )
                            }
                        } else {
                            items(
                                items = currentSemester.theorySubjects,
                                key = { "sem_theory_${it.id}" }
                            ) { subject ->
                                SemTheorySubjectCard(
                                    subject = subject,
                                    onSemMarksChange = { onUpdateSemMarks(subject, it) },
                                    onGradeSelected = { onUpdateSemGrade(subject, it) }
                                )
                            }
                        }

                        // Lab Subjects Section (ONLY inside Sem Exam)
                        item(key = "sem_lab_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Science,
                                        contentDescription = null,
                                        tint = IndigoPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Lab Subjects (${currentSemester.labSubjects.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Slate900
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showAddLabBar = !showAddLabBar },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, IndigoSoftBorder),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("toggle_add_lab_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = IndigoPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "+ Add Lab",
                                        color = IndigoPrimary,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        if (showAddLabBar) {
                            item(key = "add_lab_bar") {
                                AddSubjectBar(
                                    value = newLabInput,
                                    onValueChange = { newLabInput = it },
                                    placeholder = "Enter lab name (e.g. PHYSICS LAB)",
                                    buttonLabel = "Add Lab",
                                    inputTestTag = "add_lab_subject_input",
                                    buttonTestTag = "add_lab_subject_button",
                                    onAdd = {
                                        if (newLabInput.isNotBlank()) {
                                            onAddLabSubject(currentSemester.semester.id, newLabInput)
                                            newLabInput = ""
                                            showAddLabBar = false
                                        }
                                    }
                                )
                            }
                        }

                        if (currentSemester.labSubjects.isEmpty()) {
                            item(key = "empty_labs") {
                                EmptySectionCard(
                                    title = "No lab subjects added",
                                    subtitle = "Tap \"+ Add Lab\" above to add lab courses (grade only, no marks column)."
                                )
                            }
                        } else {
                            items(
                                items = currentSemester.labSubjects,
                                key = { "sem_lab_${it.id}" }
                            ) { lab ->
                                SemLabSubjectCard(
                                    subject = lab,
                                    onGradeSelected = { onUpdateSemGrade(lab, it) },
                                    onRename = { onRequestRenameSubject(lab) },
                                    onDelete = { onDeleteSubject(lab.id) }
                                )
                            }
                        }

                        // Prominent Semester SGPA Card at bottom
                        item(key = "sgpa_card_${currentSemester.semester.id}") {
                            SemesterSgpaCard(
                                yearTitle = activeYear.year.title,
                                semester = currentSemester.semester,
                                onDraftChange = { onUpdateSgpaDraft(currentSemester.semester, it) },
                                onConfirm = { text ->
                                    onConfirmSgpa(activeYear.year, currentSemester.semester, text)
                                },
                                onUnlock = { onUnlockSemester(currentSemester.semester) }
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun StaggeredRevealBox(
    revealState: HomeRevealState,
    staggerIndex: Int,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val easing = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }
    var hasAnimated by remember { mutableStateOf(revealState == HomeRevealState.SETTLED) }
    val alpha = remember {
        Animatable(if (revealState == HomeRevealState.SETTLED) 1f else 0f)
    }
    val offsetDp = remember {
        Animatable(if (revealState == HomeRevealState.SETTLED) 0f else 14f)
    }

    LaunchedEffect(revealState) {
        when (revealState) {
            HomeRevealState.WAITING_FOR_SPLASH -> {
                if (!hasAnimated) {
                    alpha.snapTo(0f)
                    offsetDp.snapTo(14f)
                }
            }
            HomeRevealState.ANIMATING_IN -> {
                if (!hasAnimated) {
                    hasAnimated = true
                    delay(staggerIndex.coerceAtMost(6) * 50L)
                    launch {
                        alpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 280, easing = easing)
                        )
                    }
                    launch {
                        offsetDp.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 300, easing = easing)
                        )
                    }
                }
            }
            HomeRevealState.SETTLED -> {
                hasAnimated = true
                alpha.snapTo(1f)
                offsetDp.snapTo(0f)
            }
        }
    }

    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha.value
            this.translationY = with(density) { offsetDp.value.dp.toPx() }
        }
    ) {
        content()
    }
}

@Composable
private fun HomeTopHeader(
    selectedYear: AcademicYearWithSemesters?,
    showSavedBadge: Boolean,
    onOpenNewYearDialog: () -> Unit,
    onOpenResetDialog: () -> Unit
) {
    var moreMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                AppLogoBadge(size = 40.dp)
                Column {
                    Text(
                        text = "GradeLedger",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Slate900
                    )
                    Text(
                        text = "Active Academic Tracking",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate500
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SavedStatusPill(visible = showSavedBadge)

                Box {
                    IconButton(
                        onClick = { moreMenuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_more_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "More options",
                            tint = Slate600
                        )
                    }
                    DropdownMenu(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false },
                        modifier = Modifier.background(PureWhite)
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.RestartAlt,
                                    contentDescription = null,
                                    tint = Slate700
                                )
                            },
                            text = { Text("Reset Sample Data", color = Slate900) },
                            onClick = {
                                moreMenuExpanded = false
                                onOpenResetDialog()
                            },
                            modifier = Modifier.testTag("reset_sample_data_menu_item")
                        )
                    }
                }
            }
        }

        // Active Academic Year Badge/Card + "+ New Year" Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = PureWhite,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("active_ay_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.School,
                        contentDescription = null,
                        tint = IndigoPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = selectedYear?.year?.title ?: "No Active Year",
                        style = MaterialTheme.typography.titleSmall,
                        color = Slate900,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onOpenNewYearDialog,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("new_academic_year_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "New Year",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun EmptyActiveYearsCard(
    hasCompletedYears: Boolean,
    onOpenNewYearDialog: () -> Unit,
    onGoToPerformance: () -> Unit
) {
    ExecutiveCard(
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(IndigoSoft)
                    .border(1.dp, IndigoSoftBorder, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Outlined.School,
                    contentDescription = null,
                    tint = IndigoPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (hasCompletedYears) "All Academic Years Completed!" else "No Active Academic Year",
                style = MaterialTheme.typography.titleLarge,
                color = Slate900,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasCompletedYears) {
                    "Completed years are archived in Performance with CGPA & full Excel/PDF exports. Create a new Academic Year whenever you are ready."
                } else {
                    "Tap '+ New Year' to start tracking your marks, Mid 1–3 scores, Sem Exam, and SGPA."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Slate600,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onOpenNewYearDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("empty_new_ay_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Academic Year")
                }
                if (hasCompletedYears) {
                    OutlinedButton(
                        onClick = onGoToPerformance,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("empty_go_performance_button")
                    ) {
                        Text("Performance", color = Slate900)
                    }
                }
            }
        }
    }
}

@Composable
private fun SemesterSegmentedToggle(
    year: AcademicYearWithSemesters,
    selectedSemesterNumber: Int,
    onSelectSemester: (Int) -> Unit
) {
    Surface(
        color = SlateSurfaceMuted,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(year.sem1, year.sem2).forEach { semWithSub ->
                val sem = semWithSub.semester
                val selected = selectedSemesterNumber == sem.semesterNumber
                val containerColor by animateColorAsState(
                    targetValue = if (selected) PureWhite else SlateSurfaceMuted,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "sem_pill_bg"
                )
                Surface(
                    color = containerColor,
                    shape = RoundedCornerShape(10.dp),
                    shadowElevation = if (selected) 2.dp else 0.dp,
                    border = if (selected) BorderStroke(1.dp, SlateBorder) else null,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectSemester(sem.semesterNumber) }
                        .testTag("semester_toggle_${sem.semesterNumber}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = sem.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) Slate900 else Slate600,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusBadge(
                            isCompleted = sem.isCompleted,
                            completedLabel = sem.sgpa?.let { "${formatGpa(it)} ✓" } ?: "Done ✓",
                            inProgressLabel = "In Progress"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamSubTabBar(
    selectedTab: ExamTab,
    onSelectTab: (ExamTab) -> Unit
) {
    Surface(
        color = PureWhite,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ExamTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val bg by animateColorAsState(
                    targetValue = if (isSelected) IndigoPrimary else PureWhite,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "exam_tab_bg"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) PureWhite else Slate600,
                    label = "exam_tab_fg"
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .clickable { onSelectTab(tab) }
                        .testTag("exam_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = fg,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AddSubjectBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    buttonLabel: String,
    inputTestTag: String,
    buttonTestTag: String,
    onAdd: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    ExecutiveCard(
        contentPadding = PaddingValues(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate400,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        onAdd()
                        focusManager.clearFocus()
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IndigoPrimary,
                    unfocusedBorderColor = SlateBorder,
                    focusedContainerColor = SlateBackground,
                    unfocusedContainerColor = SlateBackground
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag(inputTestTag)
            )
            Button(
                onClick = {
                    onAdd()
                    focusManager.clearFocus()
                },
                enabled = value.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag(buttonTestTag)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(buttonLabel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MidSubjectRowCard(
    subject: SubjectEntity,
    midIndex: Int,
    onMarkChange: (String) -> Unit,
    onToggleAbsent: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val persisted = subject.midValue(midIndex)
    var localText by remember(subject.id, midIndex) { mutableStateOf(persisted) }
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(persisted) {
        if (!isFocused && localText != persisted) {
            localText = persisted
        }
    }

    val liveSubject = subject.withMidValue(midIndex, sanitizeMarkInput(localText))
    val bestTwo = liveSubject.bestTwoMids()
    val isAbsent = liveSubject.isAbsent(midIndex)

    ExecutiveCard(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subject.name.uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        color = Slate900,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onRename,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("rename_subject_${subject.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Rename ${subject.name}",
                                tint = Slate400,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("delete_subject_${subject.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete ${subject.name}",
                                tint = Slate400,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Quick AB toggle button
                Surface(
                    color = if (isAbsent) AmberSoft else SlateSurfaceMuted,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isAbsent) AmberSoftBorder else SlateBorder),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            focusManager.clearFocus()
                            onToggleAbsent()
                        }
                        .testTag("ab_toggle_${midIndex}_${subject.id}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "AB",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isAbsent) AmberDark else Slate500,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Numeric / AB marks box
                Surface(
                    color = if (isAbsent) AmberSoft.copy(alpha = 0.45f) else SlateBackground,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        width = if (isFocused) 1.5.dp else 1.dp,
                        color = when {
                            isFocused -> IndigoPrimary
                            isAbsent -> AmberSoftBorder
                            else -> SlateBorderStrong
                        }
                    ),
                    modifier = Modifier
                        .width(82.dp)
                        .heightIn(min = 44.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        if (localText.isEmpty()) {
                            Text(
                                text = "0",
                                style = TabularNumericStyle.copy(fontSize = 15.sp, color = Slate400),
                                textAlign = TextAlign.Center
                            )
                        }
                        BasicTextField(
                            value = localText,
                            onValueChange = { next ->
                                localText = next
                                onMarkChange(next)
                            },
                            singleLine = true,
                            textStyle = TabularNumericStyle.copy(
                                fontSize = 15.sp,
                                color = if (isAbsent) AmberDark else Slate900,
                                textAlign = TextAlign.Center
                            ),
                            cursorBrush = SolidColor(IndigoPrimary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    isFocused = focusState.isFocused
                                    if (!focusState.isFocused) {
                                        onMarkChange(localText)
                                    }
                                }
                                .testTag("mid_mark_input_${midIndex}_${subject.id}")
                        )
                    }
                }
            }

            HorizontalDivider(color = SlateBorder.copy(alpha = 0.65f))

            // Best-of-Two Mids Mini-Pills (M1, M2, M3) + Live Best 2 Badge
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.CenterVertically)
                ) {
                    (1..3).forEach { idx ->
                        val isTopTwo = idx in bestTwo.topIndices
                        val rawVal = liveSubject.midValue(idx).trim()
                        val displayVal = rawVal.ifBlank { "—" }

                        Surface(
                            color = if (isTopTwo) EmeraldSoft else SlateSurfaceMuted,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isTopTwo) EmeraldSoftBorder else SlateBorder
                            ),
                            modifier = Modifier.testTag("mid_best2_pill_${subject.id}_$idx")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "M$idx:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isTopTwo) EmeraldDark else Slate500,
                                    fontWeight = if (isTopTwo) FontWeight.Bold else FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = displayVal,
                                    style = TabularNumericStyle.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (isTopTwo) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isTopTwo) EmeraldDark else Slate500
                                    )
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = if (bestTwo.topIndices.isNotEmpty()) EmeraldSoft else SlateSurfaceMuted,
                    shape = CircleShape,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (bestTwo.topIndices.isNotEmpty()) EmeraldSoftBorder else SlateBorder
                    ),
                    modifier = Modifier.testTag("mid_best2_badge_${subject.id}")
                ) {
                    Text(
                        text = "Best 2: ${formatNumberClean(bestTwo.sum)} (Avg: ${formatNumberClean(bestTwo.average)})",
                        style = TabularNumericStyle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (bestTwo.topIndices.isNotEmpty()) EmeraldDark else Slate500
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MidTotalSummaryCard(
    examLabel: String,
    total: Double,
    numericCount: Int,
    absentCount: Int,
    totalSubjects: Int
) {
    ExecutiveCard(
        containerColor = IndigoSoft,
        borderColor = IndigoSoftBorder,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mid_total_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PureWhite)
                        .border(1.dp, IndigoSoftBorder, RoundedCornerShape(10.dp))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Functions,
                        contentDescription = null,
                        tint = IndigoPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "$examLabel Total",
                        style = MaterialTheme.typography.titleMedium,
                        color = IndigoDark
                    )
                    Text(
                        text = buildString {
                            append("$numericCount/$totalSubjects scored")
                            if (absentCount > 0) append(" • $absentCount AB ignored")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate600
                    )
                }
            }

            Text(
                text = formatNumberClean(total),
                style = TabularNumericStyle.copy(fontSize = 26.sp, color = IndigoPrimary),
                modifier = Modifier.testTag("mid_total_value")
            )
        }
    }
}

@Composable
private fun SemTheorySubjectCard(
    subject: SubjectEntity,
    onSemMarksChange: (String) -> Unit,
    onGradeSelected: (String) -> Unit
) {
    val persistedMarks = subject.semMarks
    var localMarks by remember(subject.id) { mutableStateOf(persistedMarks) }
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(persistedMarks) {
        if (!isFocused && localMarks != persistedMarks) {
            localMarks = persistedMarks
        }
    }

    ExecutiveCard(
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = subject.name.uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = Slate900,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Read-only Mid 1 / Mid 2 / Mid 3 reference pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MidRefPill("M1", subject.mid1)
                MidRefPill("M2", subject.mid2)
                MidRefPill("M3", subject.mid3)
            }

            HorizontalDivider(color = SlateBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sem Marks",
                        style = MaterialTheme.typography.labelSmall,
                        color = Slate500
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = SlateBackground,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = if (isFocused) 1.5.dp else 1.dp,
                            color = if (isFocused) IndigoPrimary else SlateBorderStrong
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (localMarks.isEmpty()) {
                                Text(
                                    text = "Enter marks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate400
                                )
                            }
                            BasicTextField(
                                value = localMarks,
                                onValueChange = {
                                    localMarks = it
                                    onSemMarksChange(it)
                                },
                                singleLine = true,
                                textStyle = TabularNumericStyle.copy(
                                    fontSize = 15.sp,
                                    color = Slate900
                                ),
                                cursorBrush = SolidColor(IndigoPrimary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { focusManager.clearFocus() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged {
                                        isFocused = it.isFocused
                                        if (!it.isFocused) onSemMarksChange(localMarks)
                                    }
                                    .testTag("sem_marks_input_${subject.id}")
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Grade",
                        style = MaterialTheme.typography.labelSmall,
                        color = Slate500
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    GradeDropdownSelector(
                        selectedGrade = subject.grade,
                        onGradeSelected = onGradeSelected,
                        testTag = "sem_theory_grade_${subject.id}"
                    )
                }
            }
        }
    }
}

@Composable
private fun MidRefPill(label: String, value: String) {
    val clean = value.trim()
    val isAb = clean.equals("AB", ignoreCase = true)
    Surface(
        color = if (isAb) AmberSoft else SlateSurfaceMuted,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (isAb) AmberSoftBorder else SlateBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = "$label:",
                style = MaterialTheme.typography.labelSmall,
                color = Slate500
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = clean.ifBlank { "—" },
                style = TabularNumericStyle.copy(
                    fontSize = 12.sp,
                    color = if (isAb) AmberDark else Slate900
                )
            )
        }
    }
}

@Composable
private fun SemLabSubjectCard(
    subject: SubjectEntity,
    onGradeSelected: (String) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    ExecutiveCard(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.name.uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = Slate900,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = SlateSurfaceMuted,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "Marks: —",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate500,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    IconButton(
                        onClick = onRename,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("rename_lab_${subject.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Rename ${subject.name}",
                            tint = Slate400,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("delete_lab_${subject.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete ${subject.name}",
                            tint = Slate400,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            GradeDropdownSelector(
                selectedGrade = subject.grade,
                onGradeSelected = onGradeSelected,
                testTag = "sem_lab_grade_${subject.id}"
            )
        }
    }
}

@Composable
private fun SemesterSgpaCard(
    yearTitle: String,
    semester: com.example.data.SemesterEntity,
    onDraftChange: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onUnlock: () -> Unit
) {
    var sgpaInput by remember(semester.id, semester.sgpaText) { mutableStateOf(semester.sgpaText) }
    var wasFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    ExecutiveCard(
        containerColor = if (semester.isCompleted) EmeraldSoft else PureWhite,
        borderColor = if (semester.isCompleted) EmeraldSoftBorder else IndigoSoftBorder,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${semester.label} Final SGPA",
                        style = MaterialTheme.typography.titleMedium,
                        color = Slate900
                    )
                    Text(
                        text = if (semester.isCompleted) {
                            "Confirmed for $yearTitle"
                        } else {
                            "Confirm SGPA to mark ${semester.label} Completed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (semester.isCompleted) EmeraldDark else Slate600
                    )
                }
                StatusBadge(isCompleted = semester.isCompleted)
            }

            AnimatedContent(
                targetState = semester.isCompleted,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "sgpa_mode"
            ) { completed ->
                if (completed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = semester.sgpa?.let { formatGpa(it) } ?: semester.sgpaText,
                                style = TabularNumericStyle.copy(
                                    fontSize = 28.sp,
                                    color = EmeraldDark
                                ),
                                modifier = Modifier.testTag("confirmed_sgpa_value_${semester.semesterNumber}")
                            )
                        }
                        TextButton(
                            onClick = onUnlock,
                            modifier = Modifier.testTag("edit_sgpa_button_${semester.semesterNumber}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = EmeraldDark,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Edit SGPA", color = EmeraldDark)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = sgpaInput,
                            onValueChange = { next ->
                                sgpaInput = next
                                onDraftChange(next)
                            },
                            placeholder = {
                                Text("e.g. 9.13", color = Slate400)
                            },
                            singleLine = true,
                            textStyle = TabularNumericStyle.copy(fontSize = 18.sp, color = Slate900),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    onConfirm(sgpaInput)
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = IndigoPrimary,
                                unfocusedBorderColor = SlateBorderStrong,
                                focusedContainerColor = SlateBackground,
                                unfocusedContainerColor = SlateBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { focusState ->
                                    if (wasFocused && !focusState.isFocused && sgpaInput.isNotBlank() && !semester.isCompleted) {
                                        onConfirm(sgpaInput)
                                    }
                                    wasFocused = focusState.isFocused
                                }
                                .testTag("sgpa_input_${semester.semesterNumber}")
                        )

                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onConfirm(sgpaInput)
                            },
                            enabled = sgpaInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                            modifier = Modifier
                                .heightIn(min = 54.dp)
                                .testTag("confirm_sgpa_button_${semester.semesterNumber}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Confirm SGPA",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Confirm", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitleRow(
    title: String,
    count: Int,
    subtitle: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$title ($count)",
            style = MaterialTheme.typography.titleMedium,
            color = Slate900
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Slate500
        )
    }
}

@Composable
private fun EmptySectionCard(
    title: String,
    subtitle: String
) {
    ExecutiveCard(
        containerColor = SlateSurfaceMuted,
        borderColor = SlateBorder,
        contentPadding = PaddingValues(18.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Slate700
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Slate500,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun NowAndNextCompactCard(
    status: NowAndNextStatus,
    hasTimetable: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = PureWhite,
        border = BorderStroke(1.dp, if (status.isCurrentlyInClass) IndigoSoftBorder else SlateBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("home_now_next_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Surface(
                color = if (status.isCurrentlyInClass) IndigoSoft else SlateSurfaceMuted,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = "Live timetable",
                        tint = if (status.isCurrentlyInClass) IndigoPrimary else Slate500,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (!hasTimetable) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NOW & NEXT TIMETABLE",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = IndigoPrimary
                    )
                    Text(
                        text = "Tap to upload your weekly schedule & alerts",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate600,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NOW",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = if (status.isCurrentlyInClass) IndigoPrimary else Slate500
                        )
                        Text(
                            text = status.nowTitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (status.nowSubtitle.isNotBlank()) {
                            Text(
                                text = status.nowSubtitle,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (status.isCurrentlyInClass) EmeraldDark else Slate500,
                                maxLines = 1
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(30.dp)
                            .background(SlateBorder)
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NEXT",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = Slate500
                        )
                        Text(
                            text = status.nextTitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (status.hasUpcomingClass) Slate900 else Slate500,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (status.nextSubtitle.isNotBlank()) {
                            Text(
                                text = status.nextSubtitle,
                                style = TabularNumericStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = IndigoPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open Reminder tab",
                tint = Slate400,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

