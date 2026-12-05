package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface ConfirmSgpaResult {
    data object InvalidInput : ConfirmSgpaResult
    data class SemesterCompleted(val semesterLabel: String, val sgpa: Double) : ConfirmSgpaResult
    data class YearCompleted(val yearTitle: String) : ConfirmSgpaResult
}

class AcademicRepository(private val dao: AcademicDao) {

    private val seedMutex = Mutex()

    val academicYears: Flow<List<AcademicYearWithSemesters>> =
        dao.observeAcademicYears().map { relations ->
            relations.mapNotNull { rel ->
                val sortedSemesters = rel.semesters.sortedBy { it.semester.semesterNumber }
                val sem1Rel = sortedSemesters.firstOrNull { it.semester.semesterNumber == 1 }
                val sem2Rel = sortedSemesters.firstOrNull { it.semester.semesterNumber == 2 }
                if (sem1Rel != null && sem2Rel != null) {
                    AcademicYearWithSemesters(
                        year = rel.year,
                        sem1 = SemesterWithSubjects(sem1Rel.semester, sem1Rel.subjects),
                        sem2 = SemesterWithSubjects(sem2Rel.semester, sem2Rel.subjects)
                    )
                } else {
                    null
                }
            }
        }

    suspend fun ensureSeededIfEmpty() {
        seedMutex.withLock {
            // Start with a clean empty state on first launch (no pre-populated sample years).
            dao.countAcademicYears()
        }
    }

    suspend fun resetSampleData() {
        seedMutex.withLock {
            dao.clearAllAcademicYears()
            SampleDataSeeder.seed(dao)
        }
    }

    suspend fun createAcademicYear(title: String): Long {
        val cleanTitle = title.trim()
        val nextSortOrder = dao.getMaxYearSortOrder() + 1
        val yearId = dao.insertAcademicYear(
            AcademicYearEntity(
                title = cleanTitle,
                sortOrder = nextSortOrder,
                isCompleted = false
            )
        )
        dao.insertSemester(
            SemesterEntity(academicYearId = yearId, semesterNumber = 1)
        )
        dao.insertSemester(
            SemesterEntity(academicYearId = yearId, semesterNumber = 2)
        )
        return yearId
    }

    suspend fun renameAcademicYear(year: AcademicYearEntity, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotEmpty()) {
            dao.updateAcademicYear(year.copy(title = clean))
        }
    }

    suspend fun deleteAcademicYear(yearId: Long) {
        dao.deleteAcademicYear(yearId)
    }

    suspend fun addSubject(semesterId: Long, name: String, isLab: Boolean) {
        val clean = name.trim().uppercase()
        if (clean.isEmpty()) return
        val nextOrder = dao.getMaxSubjectSortOrder(semesterId, isLab) + 1
        dao.insertSubject(
            SubjectEntity(
                semesterId = semesterId,
                name = clean,
                isLab = isLab,
                sortOrder = nextOrder
            )
        )
    }

    suspend fun renameSubject(subject: SubjectEntity, newName: String) {
        val clean = newName.trim().uppercase()
        if (clean.isNotEmpty()) {
            dao.updateSubject(subject.copy(name = clean))
        }
    }

    suspend fun deleteSubject(subjectId: Long) {
        dao.deleteSubject(subjectId)
    }

    suspend fun updateMidMark(subject: SubjectEntity, midIndex: Int, rawInput: String) {
        val sanitized = sanitizeMarkInput(rawInput)
        dao.updateSubject(subject.withMidValue(midIndex, sanitized))
    }

    suspend fun toggleMidAbsent(subject: SubjectEntity, midIndex: Int) {
        val next = if (subject.isAbsent(midIndex)) "" else "AB"
        dao.updateSubject(subject.withMidValue(midIndex, next))
    }

    suspend fun updateSemMarks(subject: SubjectEntity, rawInput: String) {
        val sanitized = sanitizeMarkInput(rawInput).let {
            if (it.equals("A", true) || it.equals("AB", true)) "" else it
        }
        dao.updateSubject(subject.copy(semMarks = sanitized))
    }

    suspend fun updateSemGrade(subject: SubjectEntity, grade: String) {
        dao.updateSubject(subject.copy(grade = grade))
    }

    suspend fun updateSgpaDraft(semester: SemesterEntity, rawInput: String) {
        val filtered = buildString {
            var hasDot = false
            for (ch in rawInput) {
                if (ch.isDigit()) append(ch)
                else if (ch == '.' && !hasDot) {
                    hasDot = true
                    if (isEmpty()) append('0')
                    append('.')
                }
            }
        }.take(5)
        dao.updateSemester(semester.copy(sgpaText = filtered))
    }

    suspend fun confirmSemesterSgpa(
        year: AcademicYearEntity,
        semester: SemesterEntity,
        sgpaInput: String
    ): ConfirmSgpaResult {
        val parsed = sgpaInput.trim().toDoubleOrNull()
        if (parsed == null || !parsed.isFinite() || parsed < 0.0 || parsed > 10.0) {
            return ConfirmSgpaResult.InvalidInput
        }
        val formatted = formatGpa(parsed)
        dao.updateSemester(
            semester.copy(
                sgpaText = formatted,
                sgpa = parsed,
                isCompleted = true
            )
        )

        val updatedSemesters = dao.getSemestersForYear(year.id)
        val bothCompleted = updatedSemesters.size == 2 &&
            updatedSemesters.all { it.isCompleted && it.sgpa != null }

        if (bothCompleted) {
            dao.setAcademicYearCompleted(year.id, true)
            return ConfirmSgpaResult.YearCompleted(year.title)
        }
        return ConfirmSgpaResult.SemesterCompleted(semester.label, parsed)
    }

    suspend fun unlockSemester(semester: SemesterEntity) {
        dao.updateSemester(semester.copy(isCompleted = false))
    }

    suspend fun reopenAcademicYear(yearId: Long) {
        dao.setAcademicYearCompleted(yearId, false)
    }

    suspend fun restoreAcademicYears(years: List<AcademicYearWithSemesters>) {
        seedMutex.withLock {
            dao.replaceAllAcademicYears(years)
        }
    }

    suspend fun syncCloudAcademicYears(years: List<AcademicYearWithSemesters>) {
        seedMutex.withLock {
            dao.replaceAllAcademicYearsPreservingIds(years)
        }
    }

    suspend fun clearAllData() {
        seedMutex.withLock {
            dao.clearAllAcademicYears()
        }
    }
}
