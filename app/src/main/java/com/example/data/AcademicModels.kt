package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.util.Locale

val GRADE_OPTIONS = listOf("Ex", "A", "B", "C", "D", "E", "R")

enum class ExamTab(val label: String, val shortLabel: String) {
    MID_1("Mid 1", "MID-1"),
    MID_2("Mid 2", "MID-2"),
    MID_3("Mid 3", "MID-3"),
    SEM_EXAM("Sem Exam", "SEM")
}

@Entity(tableName = "academic_years")
data class AcademicYearEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sortOrder: Int = 0,
    val isCompleted: Boolean = false
)

@Entity(
    tableName = "semesters",
    foreignKeys = [
        ForeignKey(
            entity = AcademicYearEntity::class,
            parentColumns = ["id"],
            childColumns = ["academicYearId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("academicYearId")]
)
data class SemesterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val academicYearId: Long,
    val semesterNumber: Int, // 1 or 2
    val sgpaText: String = "",
    val sgpa: Double? = null,
    val isCompleted: Boolean = false
) {
    val label: String get() = "SEM-$semesterNumber"
}

@Entity(
    tableName = "subjects",
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("semesterId")]
)
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val semesterId: Long,
    val name: String,
    val isLab: Boolean = false,
    val sortOrder: Int = 0,
    val mid1: String = "",
    val mid2: String = "",
    val mid3: String = "",
    val semMarks: String = "",
    val grade: String = ""
) {
    fun midValue(midIndex: Int): String = when (midIndex) {
        1 -> mid1
        2 -> mid2
        3 -> mid3
        else -> ""
    }

    fun isAbsent(midIndex: Int): Boolean = midValue(midIndex).equals("AB", ignoreCase = true)

    fun withMidValue(midIndex: Int, value: String): SubjectEntity = when (midIndex) {
        1 -> copy(mid1 = value)
        2 -> copy(mid2 = value)
        3 -> copy(mid3 = value)
        else -> this
    }

    fun bestTwoMids(): BestTwoMidsSummary {
        data class MidEntry(val index: Int, val score: Double, val isEnteredNumeric: Boolean)

        val entries = (1..3).map { idx ->
            val raw = midValue(idx).trim()
            val parsed = if (raw.equals("AB", ignoreCase = true) || raw.isEmpty()) {
                null
            } else {
                raw.toDoubleOrNull()?.takeIf { it.isFinite() }
            }
            MidEntry(
                index = idx,
                score = parsed ?: 0.0,
                isEnteredNumeric = parsed != null
            )
        }

        val top2 = entries
            .sortedWith(
                compareByDescending<MidEntry> { it.score }
                    .thenByDescending { it.isEnteredNumeric }
                    .thenBy { it.index }
            )
            .take(2)

        val sum = top2.sumOf { it.score }
        val avg = sum / 2.0
        val highlightedIndices = top2
            .filter { it.isEnteredNumeric }
            .map { it.index }
            .toSet()

        return BestTwoMidsSummary(
            topIndices = highlightedIndices,
            sum = sum,
            average = avg
        )
    }
}

data class BestTwoMidsSummary(
    val topIndices: Set<Int>,
    val sum: Double,
    val average: Double
)

data class SemesterWithSubjectsRelation(
    @Embedded val semester: SemesterEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "semesterId"
    )
    val subjects: List<SubjectEntity>
)

data class AcademicYearWithSemestersRelation(
    @Embedded val year: AcademicYearEntity,
    @Relation(
        entity = SemesterEntity::class,
        parentColumn = "id",
        entityColumn = "academicYearId"
    )
    val semesters: List<SemesterWithSubjectsRelation>
)

data class SemesterWithSubjects(
    val semester: SemesterEntity,
    val subjects: List<SubjectEntity>
) {
    val theorySubjects: List<SubjectEntity>
        get() = subjects.filter { !it.isLab }.sortedBy { it.sortOrder }

    val labSubjects: List<SubjectEntity>
        get() = subjects.filter { it.isLab }.sortedBy { it.sortOrder }

    fun midTotal(midIndex: Int): Double {
        return theorySubjects.sumOf { subject ->
            val raw = subject.midValue(midIndex).trim()
            if (raw.equals("AB", ignoreCase = true) || raw.isEmpty()) 0.0
            else raw.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
        }
    }

    fun midNumericCount(midIndex: Int): Int {
        return theorySubjects.count { subject ->
            val raw = subject.midValue(midIndex).trim()
            !raw.equals("AB", ignoreCase = true) &&
                raw.toDoubleOrNull()?.let { it.isFinite() } == true
        }
    }

    fun midAbsentCount(midIndex: Int): Int {
        return theorySubjects.count { it.isAbsent(midIndex) }
    }
}

data class AcademicYearWithSemesters(
    val year: AcademicYearEntity,
    val sem1: SemesterWithSubjects,
    val sem2: SemesterWithSubjects
) {
    val semesters: List<SemesterWithSubjects> get() = listOf(sem1, sem2)
}

fun safeAverage(values: List<Double>): Double? {
    val finite = values.filter { it.isFinite() }
    if (finite.isEmpty()) return null
    return finite.sum() / finite.size.toDouble()
}

fun resolveValidSgpa(semester: SemesterEntity): Double? {
    val fromValue = semester.sgpa?.takeIf { it.isFinite() && it in 0.0..10.0 }
    if (fromValue != null) return fromValue
    val raw = semester.sgpaText.trim()
    if (raw.isEmpty()) return null
    return raw.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..10.0 }
}

fun formatNumberClean(value: Double): String {
    if (!value.isFinite()) return "0"
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        val formatted = String.format(Locale.US, "%.2f", value)
        formatted.trimEnd('0').trimEnd('.')
    }
}

fun formatGpa(value: Double): String {
    if (!value.isFinite()) return "0.00"
    return String.format(Locale.US, "%.2f", value)
}

fun sanitizeMarkInput(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.equals("A", ignoreCase = true) || trimmed.equals("AB", ignoreCase = true)) {
        return trimmed.uppercase(Locale.US)
    }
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
    return sb.toString().take(6)
}
