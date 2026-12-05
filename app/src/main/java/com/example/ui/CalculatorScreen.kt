package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CALCULATOR_CREDIT_PRESETS
import com.example.data.CALCULATOR_GRADE_SCALE
import com.example.data.CalculatorSubjectInput
import com.example.data.CalculatorSummary
import com.example.data.SgpaCalculatorEngine
import com.example.data.SubjectEntity
import com.example.data.formatCalculatorSgpa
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
fun CalculatorScreen(
    uiState: AcademicUiState,
    onCreditsChanged: (Long, String) -> Unit,
    onGradeChanged: (Long, String) -> Unit,
    onResetCalculator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val target = uiState.calculatorTarget
    val subjects = target?.subjects.orEmpty()
    val summary = uiState.calculatorSummary
    val hasAnyInput = subjects.any { subject ->
        val entry = uiState.calculatorInputs[subject.id]
        entry != null && (entry.creditsText.isNotBlank() || entry.grade.isNotBlank())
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
            item(key = "calculator_header") {
                CalculatorTopHeader(
                    headerLabel = target?.headerLabel,
                    showSavedBadge = uiState.showSavedBadge,
                    canReset = hasAnyInput,
                    onReset = onResetCalculator
                )
            }

            if (target == null || subjects.isEmpty()) {
                item(key = "calculator_empty") {
                    CalculatorEmptyStateCard()
                }
            } else {
                item(key = "calculator_summary") {
                    CalculatedSgpaCard(summary = summary)
                }

                item(key = "calculator_column_labels") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SUBJECTS (${subjects.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = Slate500,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = "CREDITS  •  GRADE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate500,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        )
                    }
                }

                items(
                    items = subjects,
                    key = { it.id }
                ) { subject ->
                    val entry = uiState.calculatorInputs[subject.id] ?: CalculatorSubjectInput()
                    CalculatorSubjectRowCard(
                        subject = subject,
                        entry = entry,
                        onCreditsChanged = { value -> onCreditsChanged(subject.id, value) },
                        onGradeChanged = { grade -> onGradeChanged(subject.id, grade) }
                    )
                }

                item(key = "calculator_footer_note") {
                    Text(
                        text = "Standalone SGPA estimator • Changes here do not overwrite your Home marks or saved SGPA.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate500,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CalculatorTopHeader(
    headerLabel: String?,
    showSavedBadge: Boolean,
    canReset: Boolean,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                AppLogoBadge()
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Calculator",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Slate900,
                            fontWeight = FontWeight.Bold
                        )
                        SavedStatusPill(visible = showSavedBadge)
                    }
                    Text(
                        text = "Weighted SGPA Estimator",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate500
                    )
                }
            }

            if (canReset) {
                OutlinedButton(
                    onClick = onReset,
                    border = BorderStroke(1.dp, SlateBorder),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("calculator_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        tint = Slate700,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge,
                        color = Slate700,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (!headerLabel.isNullOrBlank()) {
            Surface(
                color = IndigoSoft,
                shape = CircleShape,
                border = BorderStroke(1.dp, IndigoSoftBorder),
                modifier = Modifier.testTag("calculator_target_chip")
            ) {
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = IndigoDark,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun CalculatedSgpaCard(summary: CalculatorSummary) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calculator_summary_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            IndigoPrimary,
                            IndigoDark
                        )
                    )
                )
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CALCULATED SGPA",
                        style = MaterialTheme.typography.labelSmall,
                        color = PureWhite.copy(alpha = 0.8f),
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatCalculatorSgpa(summary.sgpa),
                        style = TabularNumericStyle.copy(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = PureWhite
                        ),
                        modifier = Modifier.testTag("calculator_sgpa_value")
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${summary.countedSubjects} of ${summary.totalSubjects} subjects counted",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.85f)
                    )
                }

                Surface(
                    color = PureWhite.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.22f))
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "TOTAL CREDITS",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite.copy(alpha = 0.8f),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatNumberClean(summary.totalCredits),
                            style = TabularNumericStyle.copy(
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite
                            ),
                            modifier = Modifier.testTag("calculator_total_credits")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalculatorSubjectRowCard(
    subject: SubjectEntity,
    entry: CalculatorSubjectInput,
    onCreditsChanged: (String) -> Unit,
    onGradeChanged: (String) -> Unit
) {
    var presetMenuExpanded by remember { mutableStateOf(false) }

    ExecutiveCard(
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.testTag("calculator_subject_card_${subject.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = subject.name,
                style = MaterialTheme.typography.titleMedium,
                color = Slate900,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = if (subject.isLab) EmeraldSoft else IndigoSoft,
                shape = CircleShape,
                border = BorderStroke(
                    1.dp,
                    if (subject.isLab) EmeraldSoftBorder else IndigoSoftBorder
                )
            ) {
                Text(
                    text = if (subject.isLab) "Lab" else "Theory",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (subject.isLab) EmeraldDark else IndigoDark,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Column 1: Credits (manual decimal input + quick preset dropdown)
            Box(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = entry.creditsText,
                    onValueChange = onCreditsChanged,
                    label = { Text("Credits") },
                    placeholder = { Text("e.g. 3", color = Slate400) },
                    singleLine = true,
                    textStyle = TabularNumericStyle.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Slate900
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { presetMenuExpanded = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("calculator_credits_preset_button_${subject.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Credit presets",
                                tint = Slate600
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IndigoPrimary,
                        unfocusedBorderColor = SlateBorderStrong,
                        focusedContainerColor = PureWhite,
                        unfocusedContainerColor = PureWhite
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calculator_credits_input_${subject.id}")
                )

                DropdownMenu(
                    expanded = presetMenuExpanded,
                    onDismissRequest = { presetMenuExpanded = false },
                    modifier = Modifier.background(PureWhite)
                ) {
                    CALCULATOR_CREDIT_PRESETS.forEach { preset ->
                        val isSelected = entry.creditsText == preset
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "$preset Credits",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) IndigoPrimary else Slate900
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = IndigoPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            onClick = {
                                presetMenuExpanded = false
                                onCreditsChanged(preset)
                            },
                            modifier = Modifier.testTag("calculator_credit_preset_${subject.id}_$preset")
                        )
                    }
                    if (entry.creditsText.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text("Clear", color = Slate500) },
                            onClick = {
                                presetMenuExpanded = false
                                onCreditsChanged("")
                            }
                        )
                    }
                }
            }

            // Column 2: Grade Selector (Ex=10 .. R=0)
            CalculatorGradeDropdown(
                selectedGrade = entry.grade,
                onGradeSelected = onGradeChanged,
                testTag = "calculator_grade_dropdown_${subject.id}",
                modifier = Modifier
                    .weight(0.9f)
                    .padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun CalculatorGradeDropdown(
    selectedGrade: String,
    onGradeSelected: (String) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    val (bg, border, textColor) = when (selectedGrade) {
        "Ex" -> Triple(EmeraldSoft, EmeraldSoftBorder, EmeraldDark)
        "A", "B" -> Triple(IndigoSoft, IndigoSoftBorder, IndigoDark)
        "C", "D", "E" -> Triple(AmberSoft, AmberSoftBorder, AmberDark)
        "R" -> Triple(Color(0xFFFFF1F2), Color(0xFFFECDD3), RoseError)
        else -> Triple(SlateSurfaceMuted, SlateBorder, Slate600)
    }

    val selectedPoints = SgpaCalculatorEngine.gradeToPoints(selectedGrade)
    val displayLabel = if (selectedPoints != null) {
        "$selectedGrade ($selectedPoints)"
    } else {
        "Grade"
    }

    Box(modifier = modifier) {
        Surface(
            color = bg,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, border),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = true }
                .testTag(testTag)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = displayLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = textColor,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Select grade",
                    tint = textColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(PureWhite)
        ) {
            CALCULATOR_GRADE_SCALE.forEach { (grade, points) ->
                val isSelected = grade == selectedGrade
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "$grade ($points)",
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) IndigoPrimary else Slate900
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onGradeSelected(grade)
                    },
                    modifier = Modifier.testTag("${testTag}_option_$grade")
                )
            }
            if (selectedGrade.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text("Clear", color = Slate500) },
                    onClick = {
                        expanded = false
                        onGradeSelected("")
                    }
                )
            }
        }
    }
}

@Composable
private fun CalculatorEmptyStateCard() {
    ExecutiveCard(
        contentPadding = PaddingValues(24.dp),
        modifier = Modifier.testTag("calculator_empty_state")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(IndigoSoft)
                    .border(1.dp, IndigoSoftBorder, RoundedCornerShape(14.dp))
            ) {
                Icon(
                    imageVector = Icons.Outlined.Calculate,
                    contentDescription = null,
                    tint = IndigoPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "SGPA Calculator Ready",
                style = MaterialTheme.typography.titleMedium,
                color = Slate900,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Add Theory & Lab subjects in an active Academic Year on the Home screen to calculate SGPA.",
                style = MaterialTheme.typography.bodyMedium,
                color = Slate600,
                textAlign = TextAlign.Center
            )
        }
    }
}
