package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AcademicYearWithSemesters
import com.example.data.SemesterWithSubjects
import com.example.data.formatGpa
import com.example.data.formatNumberClean
import com.example.ui.components.AppLogoBadge
import com.example.ui.components.ExecutiveCard
import com.example.ui.components.SavedStatusPill
import com.example.ui.theme.AmberDark
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberSoftBorder
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSoftBorder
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

private sealed interface PerformanceLevel {
    val depth: Int

    data object YearsList : PerformanceLevel {
        override val depth = 0
    }

    data class YearDetail(val year: AcademicYearWithSemesters) : PerformanceLevel {
        override val depth = 1
    }

    data class SemesterDetail(
        val year: AcademicYearWithSemesters,
        val semester: SemesterWithSubjects
    ) : PerformanceLevel {
        override val depth = 2
    }
}

@Composable
fun PerformanceScreen(
    uiState: AcademicUiState,
    onOpenYear: (Long) -> Unit,
    onOpenSemester: (Int) -> Unit,
    onNavigateBack: () -> Unit,
    onReopenYear: (Long) -> Unit,
    onDeleteYear: (Long) -> Unit,
    onOpenResetDialog: () -> Unit,
    onExportAllPdf: () -> Unit,
    onExportAllExcel: () -> Unit,
    onExportYearPdf: (AcademicYearWithSemesters) -> Unit,
    onExportYearExcel: (AcademicYearWithSemesters) -> Unit,
    onExportSemesterPdf: (String, SemesterWithSubjects) -> Unit,
    onExportSemesterExcel: (String, SemesterWithSubjects) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedYear = uiState.selectedPerformanceYear
    val selectedSemester = uiState.selectedPerformanceSemester

    val currentLevel: PerformanceLevel = when {
        selectedYear != null && selectedSemester != null -> {
            PerformanceLevel.SemesterDetail(selectedYear, selectedSemester)
        }
        selectedYear != null -> {
            PerformanceLevel.YearDetail(selectedYear)
        }
        else -> {
            PerformanceLevel.YearsList
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SlateBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedContent(
            targetState = currentLevel,
            transitionSpec = {
                val forward = targetState.depth >= initialState.depth
                if (forward) {
                    (slideInHorizontally(animationSpec = tween(240)) { it / 4 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(animationSpec = tween(200)) { -it / 6 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(animationSpec = tween(240)) { -it / 4 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(animationSpec = tween(200)) { it / 6 } + fadeOut(tween(180)))
                }
            },
            contentKey = { level ->
                when (level) {
                    is PerformanceLevel.YearsList -> "level_1"
                    is PerformanceLevel.YearDetail -> "level_2_${level.year.year.id}"
                    is PerformanceLevel.SemesterDetail -> "level_3_${level.year.year.id}_${level.semester.semester.id}"
                }
            },
            label = "performance_drilldown",
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) { level ->
            when (level) {
                is PerformanceLevel.YearsList -> {
                    PerformanceYearsListLevel(
                        uiState = uiState,
                        onOpenYear = onOpenYear,
                        onDeleteYear = onDeleteYear,
                        onOpenResetDialog = onOpenResetDialog,
                        onExportAllPdf = onExportAllPdf,
                        onExportAllExcel = onExportAllExcel
                    )
                }

                is PerformanceLevel.YearDetail -> {
                    PerformanceYearDetailLevel(
                        year = level.year,
                        showSavedBadge = uiState.showSavedBadge,
                        onBack = onNavigateBack,
                        onOpenSemester = onOpenSemester,
                        onReopenYear = { onReopenYear(level.year.year.id) },
                        onExportYearPdf = { onExportYearPdf(level.year) },
                        onExportYearExcel = { onExportYearExcel(level.year) }
                    )
                }

                is PerformanceLevel.SemesterDetail -> {
                    PerformanceSemesterDetailLevel(
                        yearTitle = level.year.year.title,
                        semester = level.semester,
                        showSavedBadge = uiState.showSavedBadge,
                        onBack = onNavigateBack,
                        onExportPdf = { onExportSemesterPdf(level.year.year.title, level.semester) },
                        onExportExcel = { onExportSemesterExcel(level.year.year.title, level.semester) }
                    )
                }
            }
        }
    }
}

// ============================================================================
// LEVEL 1: Completed Academic Years List
// ============================================================================

@Composable
private fun PerformanceYearsListLevel(
    uiState: AcademicUiState,
    onOpenYear: (Long) -> Unit,
    onDeleteYear: (Long) -> Unit,
    onOpenResetDialog: () -> Unit,
    onExportAllPdf: () -> Unit,
    onExportAllExcel: () -> Unit
) {
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var yearPendingDelete by remember { mutableStateOf<AcademicYearWithSemesters?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "perf_header") {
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
                            text = "Performance",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Slate900
                        )
                        Text(
                            text = "Completed Academic Years & Transcripts",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate500
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SavedStatusPill(visible = uiState.showSavedBadge)

                    Box {
                        IconButton(
                            onClick = { moreMenuExpanded = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("perf_more_menu_button")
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
                                }
                            )
                        }
                    }
                }
            }
        }

        item(key = "cgpa_hero_card") {
            CgpaHeroCard(
                cgpa = uiState.cgpa,
                completedYearsCount = uiState.completedYears.size,
                completedSemestersCount = uiState.completedSemesterCount,
                onExportAllPdf = onExportAllPdf,
                onExportAllExcel = onExportAllExcel
            )
        }

        if (uiState.completedYears.isEmpty()) {
            item(key = "empty_completed_years") {
                ExecutiveCard(contentPadding = PaddingValues(24.dp)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = IndigoPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No completed academic years yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = Slate900,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Confirm both SEM-1 and SEM-2 SGPAs on the Home tab to automatically archive a year here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate600,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            item(key = "completed_years_label") {
                Text(
                    text = "Completed Academic Years (${uiState.completedYears.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = Slate900,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            items(
                items = uiState.completedYears,
                key = { "compact_ay_${it.year.id}" }
            ) { ay ->
                CompactCompletedYearCard(
                    year = ay,
                    onClick = { onOpenYear(ay.year.id) },
                    onDeleteClick = { yearPendingDelete = ay }
                )
            }
        }

        item(key = "perf_l1_bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    yearPendingDelete?.let { targetYear ->
        AlertDialog(
            onDismissRequest = { yearPendingDelete = null },
            containerColor = PureWhite,
            title = {
                Text(
                    text = "Delete ${targetYear.year.title}?",
                    style = MaterialTheme.typography.titleLarge,
                    color = Slate900
                )
            },
            text = {
                Text(
                    text = "Delete ${targetYear.year.title}? This will remove its marks from your Cumulative GPA.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Slate600
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        yearPendingDelete = null
                        onDeleteYear(targetYear.year.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                    modifier = Modifier.testTag("confirm_delete_completed_year_${targetYear.year.id}")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { yearPendingDelete = null }) {
                    Text("Cancel", color = Slate600)
                }
            }
        )
    }
}

@Composable
private fun CompactCompletedYearCard(
    year: AcademicYearWithSemesters,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val s1 = year.sem1.semester.sgpa
    val s2 = year.sem2.semester.sgpa
    val yearGpa = if (s1 != null && s2 != null) (s1 + s2) / 2.0 else null

    Surface(
        color = PureWhite,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, SlateBorder),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable { onClick() }
            .testTag("completed_ay_card_${year.year.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(IndigoSoft)
                            .border(1.dp, IndigoSoftBorder, RoundedCornerShape(10.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.School,
                            contentDescription = null,
                            tint = IndigoPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = year.year.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Slate900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (yearGpa != null) {
                        Surface(
                            color = IndigoSoft,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, IndigoSoftBorder)
                        ) {
                            Text(
                                text = "GPA ${formatGpa(yearGpa)}",
                                style = TabularNumericStyle.copy(fontSize = 11.sp, color = IndigoDark),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SgpaPill("SEM-1", s1)
                    SgpaPill("SEM-2", s2)
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_completed_year_${year.year.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete ${year.year.title}",
                        tint = Slate400,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open ${year.year.title}",
                    tint = Slate400,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

// ============================================================================
// LEVEL 2: Inside a Selected Academic Year
// ============================================================================

@Composable
private fun PerformanceYearDetailLevel(
    year: AcademicYearWithSemesters,
    showSavedBadge: Boolean,
    onBack: () -> Unit,
    onOpenSemester: (Int) -> Unit,
    onReopenYear: () -> Unit,
    onExportYearPdf: () -> Unit,
    onExportYearExcel: () -> Unit
) {
    val s1 = year.sem1.semester.sgpa
    val s2 = year.sem2.semester.sgpa
    val yearGpa = if (s1 != null && s2 != null) (s1 + s2) / 2.0 else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Back Navigation Bar
        item(key = "l2_back_bar") {
            DrillDownBackHeader(
                backLabel = "Back to Performance",
                showSavedBadge = showSavedBadge,
                onBack = onBack,
                testTag = "back_to_performance_button"
            )
        }

        // Selected Academic Year Header + Year-level Actions
        item(key = "l2_year_header_card") {
            ExecutiveCard(contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = year.year.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Slate900,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (yearGpa != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Year Average GPA: ${formatGpa(yearGpa)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate600
                                )
                            }
                        }

                        TextButton(
                            onClick = onReopenYear,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("reopen_year_${year.year.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = Slate600,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Reopen / Edit",
                                style = MaterialTheme.typography.labelMedium,
                                color = Slate600
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportYearPdf,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, IndigoSoftBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("export_year_pdf_${year.year.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Export Year (PDF)",
                                style = MaterialTheme.typography.labelMedium,
                                color = IndigoPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onExportYearExcel,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldSoftBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("export_year_excel_${year.year.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TableChart,
                                contentDescription = null,
                                tint = EmeraldDark,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Export Year (Excel)",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item(key = "l2_semesters_title") {
            Text(
                text = "Select a Semester",
                style = MaterialTheme.typography.titleMedium,
                color = Slate900,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        // ONLY Two Clean Clickable Cards (SEM-1 & SEM-2)
        item(key = "l2_semester_cards") {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideBySide = maxWidth >= 520.dp
                if (sideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SemesterSummaryNavCard(
                            semester = year.sem1,
                            onClick = { onOpenSemester(1) },
                            modifier = Modifier.weight(1f)
                        )
                        SemesterSummaryNavCard(
                            semester = year.sem2,
                            onClick = { onOpenSemester(2) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SemesterSummaryNavCard(
                            semester = year.sem1,
                            onClick = { onOpenSemester(1) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        SemesterSummaryNavCard(
                            semester = year.sem2,
                            onClick = { onOpenSemester(2) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SemesterSummaryNavCard(
    semester: SemesterWithSubjects,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theoryCount = semester.theorySubjects.size
    val labCount = semester.labSubjects.size

    Surface(
        color = PureWhite,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, SlateBorder),
        shadowElevation = 1.dp,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable { onClick() }
            .testTag("open_semester_card_${semester.semester.semesterNumber}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = semester.semester.label,
                        style = MaterialTheme.typography.titleLarge,
                        color = Slate900
                    )
                    Surface(
                        color = EmeraldSoft,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, EmeraldSoftBorder)
                    ) {
                        Text(
                            text = "SGPA ${semester.semester.sgpa?.let { formatGpa(it) } ?: "—"}",
                            style = TabularNumericStyle.copy(fontSize = 13.sp, color = EmeraldDark),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = "$theoryCount Theory • $labCount Lab",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Slate500
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open ${semester.semester.label}",
                tint = Slate400,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// ============================================================================
// LEVEL 3: Inside a Selected Semester (SEM-1 or SEM-2)
// ============================================================================

@Composable
private fun PerformanceSemesterDetailLevel(
    yearTitle: String,
    semester: SemesterWithSubjects,
    showSavedBadge: Boolean,
    onBack: () -> Unit,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Back Button Header: "← Back to [Academic Year]"
        item(key = "l3_back_bar") {
            DrillDownBackHeader(
                backLabel = "Back to $yearTitle",
                showSavedBadge = showSavedBadge,
                onBack = onBack,
                testTag = "back_to_year_button"
            )
        }

        // Semester Title, SGPA Badge, and Export SEM Buttons
        item(key = "l3_sem_header_card") {
            ExecutiveCard(contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = semester.semester.label,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Slate900
                            )
                            Text(
                                text = "$yearTitle • ${semester.theorySubjects.size} Theory • ${semester.labSubjects.size} Lab",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate500
                            )
                        }

                        Surface(
                            color = EmeraldSoft,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldSoftBorder)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "SGPA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldDark
                                )
                                Text(
                                    text = semester.semester.sgpa?.let { formatGpa(it) } ?: "—",
                                    style = TabularNumericStyle.copy(fontSize = 22.sp, color = EmeraldDark)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportPdf,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, IndigoSoftBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("export_sem_${semester.semester.id}_pdf")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Export ${semester.semester.label} (PDF)",
                                style = MaterialTheme.typography.labelMedium,
                                color = IndigoPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onExportExcel,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldSoftBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("export_sem_${semester.semester.id}_excel")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TableChart,
                                contentDescription = null,
                                tint = EmeraldDark,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Export ${semester.semester.label} (Excel)",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Mid-1, Mid-2, and Mid-3 Individual Marks, Best-2 Indicator & Totals Table
        item(key = "l3_mid_table") {
            ExecutiveCard(contentPadding = PaddingValues(0.dp)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlateSurfaceMuted)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MID-TERM MARKS",
                            style = MaterialTheme.typography.labelMedium,
                            color = Slate700,
                            modifier = Modifier.weight(1.55f)
                        )
                        Text(
                            text = "M1",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate600,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.6f)
                        )
                        Text(
                            text = "M2",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate600,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.6f)
                        )
                        Text(
                            text = "M3",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate600,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.6f)
                        )
                        Text(
                            text = "BEST 2",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldDark,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.95f)
                        )
                    }

                    HorizontalDivider(color = SlateBorder)

                    if (semester.theorySubjects.isEmpty()) {
                        Text(
                            text = "No theory subjects recorded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate500,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        semester.theorySubjects.forEachIndexed { idx, subj ->
                            val bestTwo = subj.bestTwoMids()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = subj.name.uppercase(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1.55f)
                                        .padding(end = 6.dp)
                                )
                                MidScoreCell(
                                    raw = subj.mid1,
                                    isTopTwo = 1 in bestTwo.topIndices,
                                    modifier = Modifier.weight(0.6f)
                                )
                                MidScoreCell(
                                    raw = subj.mid2,
                                    isTopTwo = 2 in bestTwo.topIndices,
                                    modifier = Modifier.weight(0.6f)
                                )
                                MidScoreCell(
                                    raw = subj.mid3,
                                    isTopTwo = 3 in bestTwo.topIndices,
                                    modifier = Modifier.weight(0.6f)
                                )
                                Box(
                                    contentAlignment = Alignment.CenterEnd,
                                    modifier = Modifier.weight(0.95f)
                                ) {
                                    Surface(
                                        color = if (bestTwo.topIndices.isNotEmpty()) EmeraldSoft else SlateSurfaceMuted,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (bestTwo.topIndices.isNotEmpty()) EmeraldSoftBorder else SlateBorder
                                        ),
                                        modifier = Modifier.testTag("perf_best2_badge_${subj.id}")
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = formatNumberClean(bestTwo.sum),
                                                style = TabularNumericStyle.copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (bestTwo.topIndices.isNotEmpty()) EmeraldDark else Slate500
                                                )
                                            )
                                            Text(
                                                text = "Avg ${formatNumberClean(bestTwo.average)}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                color = if (bestTwo.topIndices.isNotEmpty()) EmeraldDark else Slate500
                                            )
                                        }
                                    }
                                }
                            }
                            if (idx < semester.theorySubjects.lastIndex) {
                                HorizontalDivider(color = SlateBorder)
                            }
                        }

                        HorizontalDivider(color = SlateBorder)

                        // Totals Footer Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(IndigoSoft.copy(alpha = 0.7f))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TOTAL",
                                style = MaterialTheme.typography.labelLarge,
                                color = IndigoDark,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1.55f)
                            )
                            listOf(1, 2, 3).forEach { midIdx ->
                                Text(
                                    text = formatNumberClean(semester.midTotal(midIdx)),
                                    style = TabularNumericStyle.copy(fontSize = 13.5.sp, color = IndigoPrimary),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(0.6f)
                                )
                            }
                            Spacer(modifier = Modifier.weight(0.95f))
                        }
                    }
                }
            }
        }

        // Theory Subjects: Sem Marks + Grade
        item(key = "l3_sem_theory_results") {
            ExecutiveCard(contentPadding = PaddingValues(0.dp)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlateSurfaceMuted)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "THEORY SEM EXAM",
                            style = MaterialTheme.typography.labelMedium,
                            color = Slate700,
                            modifier = Modifier.weight(2f)
                        )
                        Text(
                            text = "MARKS",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate600,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.8f)
                        )
                        Text(
                            text = "GRADE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate600,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.7f)
                        )
                    }

                    HorizontalDivider(color = SlateBorder)

                    if (semester.theorySubjects.isEmpty()) {
                        Text(
                            text = "No theory subjects recorded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate500,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        semester.theorySubjects.forEachIndexed { idx, subj ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = subj.name.uppercase(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(2f)
                                        .padding(end = 6.dp)
                                )
                                Text(
                                    text = subj.semMarks.ifBlank { "—" },
                                    style = TabularNumericStyle.copy(
                                        fontSize = 14.sp,
                                        color = if (subj.semMarks.isBlank()) Slate400 else Slate900
                                    ),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(0.8f)
                                )
                                Box(
                                    contentAlignment = Alignment.CenterEnd,
                                    modifier = Modifier.weight(0.7f)
                                ) {
                                    GradeChip(subj.grade)
                                }
                            }
                            if (idx < semester.theorySubjects.lastIndex) {
                                HorizontalDivider(color = SlateBorder)
                            }
                        }
                    }
                }
            }
        }

        // Lab Subjects: Grade Only
        if (semester.labSubjects.isNotEmpty()) {
            item(key = "l3_sem_lab_results") {
                ExecutiveCard(contentPadding = PaddingValues(0.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SlateSurfaceMuted)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(2f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Science,
                                    contentDescription = null,
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "LAB SUBJECTS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Slate700
                                )
                            }
                            Text(
                                text = "GRADE",
                                style = MaterialTheme.typography.labelSmall,
                                color = Slate600,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.7f)
                            )
                        }

                        HorizontalDivider(color = SlateBorder)

                        semester.labSubjects.forEachIndexed { idx, lab ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = lab.name.uppercase(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(2f)
                                        .padding(end = 6.dp)
                                )
                                Box(
                                    contentAlignment = Alignment.CenterEnd,
                                    modifier = Modifier.weight(0.7f)
                                ) {
                                    GradeChip(lab.grade)
                                }
                            }
                            if (idx < semester.labSubjects.lastIndex) {
                                HorizontalDivider(color = SlateBorder)
                            }
                        }
                    }
                }
            }
        }

        item(key = "l3_bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

// ============================================================================
// Shared Components for Performance Drill-Down
// ============================================================================

@Composable
private fun DrillDownBackHeader(
    backLabel: String,
    showSavedBadge: Boolean,
    onBack: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            color = PureWhite,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onBack() }
                .testTag(testTag)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = backLabel,
                    tint = IndigoPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = backLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = IndigoPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        SavedStatusPill(visible = showSavedBadge)
    }
}

@Composable
private fun MidScoreCell(
    raw: String,
    isTopTwo: Boolean,
    modifier: Modifier = Modifier
) {
    val clean = raw.trim()
    val isAb = clean.equals("AB", ignoreCase = true)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        when {
            isTopTwo && clean.isNotEmpty() && !isAb -> {
                Surface(
                    color = EmeraldSoft,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, EmeraldSoftBorder)
                ) {
                    Text(
                        text = clean,
                        style = TabularNumericStyle.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldDark
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            isAb -> {
                Surface(
                    color = SlateSurfaceMuted,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, SlateBorder)
                ) {
                    Text(
                        text = "AB",
                        style = MaterialTheme.typography.labelSmall,
                        color = Slate500,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            else -> {
                Text(
                    text = clean.ifBlank { "—" },
                    style = TabularNumericStyle.copy(
                        fontSize = 12.5.sp,
                        color = if (clean.isBlank()) Slate400 else Slate500
                    ),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun CgpaHeroCard(
    cgpa: Double?,
    completedYearsCount: Int,
    completedSemestersCount: Int,
    onExportAllPdf: () -> Unit,
    onExportAllExcel: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cgpa_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(IndigoPrimary, IndigoDark)
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "CUMULATIVE GPA",
                            style = MaterialTheme.typography.labelMedium,
                            color = IndigoSoft
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatGpa(cgpa ?: 0.0),
                            style = TabularNumericStyle.copy(
                                fontSize = 42.sp,
                                color = PureWhite
                            ),
                            modifier = Modifier.testTag("overall_cgpa_value")
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = PureWhite.copy(alpha = 0.16f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = "$completedYearsCount ${if (completedYearsCount == 1) "Year" else "Years"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = PureWhite,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        Surface(
                            color = PureWhite.copy(alpha = 0.16f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = "$completedSemestersCount Semesters",
                                style = MaterialTheme.typography.labelMedium,
                                color = PureWhite,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Global Export All Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExportAllPdf,
                        enabled = completedYearsCount > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PureWhite,
                            contentColor = IndigoDark,
                            disabledContainerColor = PureWhite.copy(alpha = 0.4f),
                            disabledContentColor = IndigoDark.copy(alpha = 0.6f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("export_all_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export All (PDF)",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = onExportAllExcel,
                        enabled = completedYearsCount > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = PureWhite,
                            disabledContainerColor = PureWhite.copy(alpha = 0.3f),
                            disabledContentColor = PureWhite.copy(alpha = 0.7f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("export_all_excel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TableChart,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export All (Excel)",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SgpaPill(label: String, sgpa: Double?) {
    Surface(
        color = EmeraldSoft,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, EmeraldSoftBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = "$label:",
                style = MaterialTheme.typography.labelSmall,
                color = Slate600
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = sgpa?.let { formatGpa(it) } ?: "—",
                style = TabularNumericStyle.copy(fontSize = 13.sp, color = EmeraldDark)
            )
        }
    }
}

@Composable
private fun GradeChip(grade: String) {
    val display = grade.ifBlank { "—" }
    val (bg, border, fg) = when (grade) {
        "Ex" -> Triple(EmeraldSoft, EmeraldSoftBorder, EmeraldDark)
        "A", "B" -> Triple(IndigoSoft, IndigoSoftBorder, IndigoDark)
        "C", "D", "E" -> Triple(AmberSoft, AmberSoftBorder, AmberDark)
        "R" -> Triple(RoseSoft, RoseSoftBorder, RoseError)
        else -> Triple(PureWhite, SlateBorder, Slate400)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = display,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
