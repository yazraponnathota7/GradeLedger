package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AcademicDao {

    @Transaction
    @Query("SELECT * FROM academic_years ORDER BY sortOrder ASC, id ASC")
    fun observeAcademicYears(): Flow<List<AcademicYearWithSemestersRelation>>

    @Query("SELECT COUNT(*) FROM academic_years")
    suspend fun countAcademicYears(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM academic_years")
    suspend fun getMaxYearSortOrder(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM subjects WHERE semesterId = :semesterId AND isLab = :isLab")
    suspend fun getMaxSubjectSortOrder(semesterId: Long, isLab: Boolean): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAcademicYear(year: AcademicYearEntity): Long

    @Update
    suspend fun updateAcademicYear(year: AcademicYearEntity)

    @Query("DELETE FROM academic_years WHERE id = :yearId")
    suspend fun deleteAcademicYear(yearId: Long)

    @Query("UPDATE academic_years SET isCompleted = :isCompleted WHERE id = :yearId")
    suspend fun setAcademicYearCompleted(yearId: Long, isCompleted: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSemester(semester: SemesterEntity): Long

    @Update
    suspend fun updateSemester(semester: SemesterEntity)

    @Query("SELECT * FROM semesters WHERE academicYearId = :yearId ORDER BY semesterNumber ASC")
    suspend fun getSemestersForYear(yearId: Long): List<SemesterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubject(subject: SubjectEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubjects(subjects: List<SubjectEntity>)

    @Update
    suspend fun updateSubject(subject: SubjectEntity)

    @Query("DELETE FROM subjects WHERE id = :subjectId")
    suspend fun deleteSubject(subjectId: Long)

    @Query("DELETE FROM academic_years")
    suspend fun clearAllAcademicYears()

    @Transaction
    suspend fun replaceAllAcademicYears(years: List<AcademicYearWithSemesters>) {
        clearAllAcademicYears()
        years.forEachIndexed { idx, ay ->
            val yearId = insertAcademicYear(
                ay.year.copy(id = 0L, sortOrder = idx)
            )
            ay.semesters.forEach { semWithSub ->
                val semId = insertSemester(
                    semWithSub.semester.copy(id = 0L, academicYearId = yearId)
                )
                val entities = semWithSub.subjects.map { subj ->
                    subj.copy(id = 0L, semesterId = semId)
                }
                if (entities.isNotEmpty()) {
                    insertSubjects(entities)
                }
            }
        }
    }

    @Transaction
    suspend fun replaceAllAcademicYearsPreservingIds(years: List<AcademicYearWithSemesters>) {
        clearAllAcademicYears()
        years.forEachIndexed { idx, ay ->
            val yearId = insertAcademicYear(
                ay.year.copy(
                    id = ay.year.id.takeIf { it > 0L } ?: 0L,
                    sortOrder = idx
                )
            )
            ay.semesters.forEach { semWithSub ->
                val semId = insertSemester(
                    semWithSub.semester.copy(
                        id = semWithSub.semester.id.takeIf { it > 0L } ?: 0L,
                        academicYearId = yearId
                    )
                )
                val entities = semWithSub.subjects.map { subj ->
                    subj.copy(
                        id = subj.id.takeIf { it > 0L } ?: 0L,
                        semesterId = semId
                    )
                }
                if (entities.isNotEmpty()) {
                    insertSubjects(entities)
                }
            }
        }
    }
}
