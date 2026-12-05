package com.example.data

import java.util.Locale

val CALCULATOR_CREDIT_PRESETS = listOf("1", "1.5", "2", "2.5", "3", "4", "5")

val CALCULATOR_GRADE_SCALE: List<Pair<String, Int>> = listOf(
    "Ex" to 10,
    "A" to 9,
    "B" to 8,
    "C" to 7,
    "D" to 6,
    "E" to 5,
    "R" to 0
)

data class CalculatorSubjectInput(
    val creditsText: String = "",
    val grade: String = ""
)

data class CalculatorSummary(
    val sgpa: Double,
    val totalCredits: Double,
    val countedSubjects: Int,
    val totalSubjects: Int
)

data class ActiveCalculatorTarget(
    val year: AcademicYearWithSemesters,
    val semester: SemesterWithSubjects
) {
    val subjects: List<SubjectEntity>
        get() = semester.theorySubjects + semester.labSubjects

    val headerLabel: String
        get() = "${year.year.title} • Semester ${semester.semester.semesterNumber}"
}

fun formatCalculatorSgpa(value: Double?): String {
    val safe = value?.takeIf { it.isFinite() } ?: 0.0
    return String.format(Locale.US, "%.4f", safe)
}

object SgpaCalculatorEngine {

    fun gradeToPoints(grade: String): Int? {
        return when (grade.trim()) {
            "Ex" -> 10
            "A" -> 9
            "B" -> 8
            "C" -> 7
            "D" -> 6
            "E" -> 5
            "R" -> 0
            else -> null
        }
    }

    fun sanitizeCreditInput(raw: String): String {
        val trimmed = raw.trim()
        val sb = StringBuilder()
        var hasDot = false
        for (ch in trimmed) {
            if (ch.isDigit()) {
                sb.append(ch)
            } else if (ch == '.' && !hasDot) {
                hasDot = true
                if (sb.isEmpty()) sb.append('0')
                sb.append('.')
            }
        }
        return sb.toString().take(5)
    }

    fun resolveActiveTarget(
        activeYears: List<AcademicYearWithSemesters>,
        selectedActiveYearId: Long? = null
    ): ActiveCalculatorTarget? {
        val unarchived = activeYears.filter { !it.year.isCompleted }
        val activeYear = selectedActiveYearId?.let { id ->
            unarchived.firstOrNull { it.year.id == id }
        } ?: unarchived.firstOrNull() ?: return null
        val sem1Done = activeYear.sem1.semester.isCompleted ||
            (resolveValidSgpa(activeYear.sem1.semester) != null && activeYear.sem2.subjects.isNotEmpty())
        val targetSem = if (sem1Done) activeYear.sem2 else activeYear.sem1
        return ActiveCalculatorTarget(
            year = activeYear,
            semester = targetSem
        )
    }

    fun calculate(
        subjects: List<SubjectEntity>,
        inputs: Map<Long, CalculatorSubjectInput>
    ): CalculatorSummary {
        var totalCredits = 0.0
        var weightedPoints = 0.0
        var counted = 0

        subjects.forEach { subject ->
            val entry = inputs[subject.id] ?: return@forEach
            val credits = entry.creditsText.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                ?: return@forEach
            val points = gradeToPoints(entry.grade) ?: return@forEach

            totalCredits += credits
            weightedPoints += credits * points.toDouble()
            counted++
        }

        val sgpa = if (totalCredits > 0.0) {
            (weightedPoints / totalCredits).takeIf { it.isFinite() } ?: 0.0
        } else {
            0.0
        }

        return CalculatorSummary(
            sgpa = sgpa,
            totalCredits = if (totalCredits.isFinite()) totalCredits else 0.0,
            countedSubjects = counted,
            totalSubjects = subjects.size
        )
    }
}
