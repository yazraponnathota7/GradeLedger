package com.example.data

data class AcademicBackupSnapshot(
    val profile: StudentProfile,
    val years: List<AcademicYearWithSemesters>
)

object AcademicBackupManager {
    private const val BACKUP_FORMAT = "gradeledger_backup_v1"

    fun exportToJson(
        profile: StudentProfile,
        years: List<AcademicYearWithSemesters>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val profileMap = linkedMapOf<String, Any?>(
            "name" to profile.name,
            "studentId" to profile.studentId,
            "branch" to profile.branch,
            "email" to profile.email,
            "autoSendEnabled" to profile.autoSendEnabled,
            "emailJsServiceId" to profile.emailJsServiceId,
            "emailJsTemplateId" to profile.emailJsTemplateId,
            "emailJsPublicKey" to profile.emailJsPublicKey
        )

        val yearsList = years.map { ay ->
            linkedMapOf<String, Any?>(
                "title" to ay.year.title,
                "sortOrder" to ay.year.sortOrder,
                "isCompleted" to ay.year.isCompleted,
                "semesters" to ay.semesters.map { semWithSub ->
                    linkedMapOf<String, Any?>(
                        "semesterNumber" to semWithSub.semester.semesterNumber,
                        "sgpaText" to semWithSub.semester.sgpaText,
                        "sgpa" to semWithSub.semester.sgpa,
                        "isCompleted" to semWithSub.semester.isCompleted,
                        "subjects" to (semWithSub.theorySubjects + semWithSub.labSubjects).map { subj ->
                            linkedMapOf<String, Any?>(
                                "name" to subj.name,
                                "isLab" to subj.isLab,
                                "sortOrder" to subj.sortOrder,
                                "mid1" to subj.mid1,
                                "mid2" to subj.mid2,
                                "mid3" to subj.mid3,
                                "semMarks" to subj.semMarks,
                                "grade" to subj.grade
                            )
                        }
                    )
                }
            )
        }

        val root = linkedMapOf<String, Any?>(
            "format" to BACKUP_FORMAT,
            "exportedAtMillis" to exportedAtMillis,
            "profile" to profileMap,
            "academicYears" to yearsList
        )
        return SimpleJson.stringify(root, indent = 2)
    }

    fun parseFromJson(jsonText: String): Result<AcademicBackupSnapshot> {
        return runCatching {
            val root = SimpleJson.parse(jsonText) as? Map<*, *>
                ?: throw IllegalArgumentException("Invalid backup file format")

            val format = root["format"] as? String
            if (format != null && format != BACKUP_FORMAT) {
                throw IllegalArgumentException("Unsupported backup format: $format")
            }

            val yearsRaw = root["academicYears"] as? List<*>
                ?: throw IllegalArgumentException("Backup missing academicYears data")

            val profileMap = root["profile"] as? Map<*, *>
            val profile = if (profileMap != null) {
                StudentProfile(
                    name = (profileMap["name"] as? String ?: "").trim(),
                    studentId = (profileMap["studentId"] as? String ?: "").trim(),
                    branch = (profileMap["branch"] as? String ?: "").trim(),
                    email = (profileMap["email"] as? String ?: "").trim(),
                    autoSendEnabled = profileMap["autoSendEnabled"] as? Boolean ?: false,
                    emailJsServiceId = (profileMap["emailJsServiceId"] as? String ?: "").trim(),
                    emailJsTemplateId = (profileMap["emailJsTemplateId"] as? String ?: "").trim(),
                    emailJsPublicKey = (profileMap["emailJsPublicKey"] as? String ?: "").trim()
                )
            } else {
                StudentProfile()
            }

            val parsedYears = yearsRaw.mapIndexed { idx, yearAny ->
                val yMap = yearAny as? Map<*, *>
                    ?: throw IllegalArgumentException("Invalid academic year entry at index $idx")
                val title = (yMap["title"] as? String)?.trim().orEmpty()
                if (title.isEmpty()) {
                    throw IllegalArgumentException("Academic year title cannot be empty")
                }
                val sortOrder = (yMap["sortOrder"] as? Number)?.toInt() ?: idx
                val isCompleted = yMap["isCompleted"] as? Boolean ?: false

                val semsRaw = yMap["semesters"] as? List<*> ?: emptyList<Any?>()
                val semMap = mutableMapOf<Int, SemesterWithSubjects>()

                semsRaw.forEach { semAny ->
                    val sMap = semAny as? Map<*, *> ?: return@forEach
                    val semNum = ((sMap["semesterNumber"] as? Number)?.toInt() ?: 1).coerceIn(1, 2)
                    val sgpa = (sMap["sgpa"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it in 0.0..10.0 }
                    val sgpaText = (sMap["sgpaText"] as? String) ?: sgpa?.let { formatGpa(it) }.orEmpty()
                    val semCompleted = sMap["isCompleted"] as? Boolean ?: (sgpa != null)

                    val subjectsRaw = sMap["subjects"] as? List<*> ?: emptyList<Any?>()
                    val subjects = subjectsRaw.mapIndexedNotNull { sIdx, subjAny ->
                        val subMap = subjAny as? Map<*, *> ?: return@mapIndexedNotNull null
                        val name = (subMap["name"] as? String)?.trim().orEmpty()
                        if (name.isEmpty()) return@mapIndexedNotNull null
                        SubjectEntity(
                            semesterId = 0L,
                            name = name,
                            isLab = subMap["isLab"] as? Boolean ?: false,
                            sortOrder = (subMap["sortOrder"] as? Number)?.toInt() ?: sIdx,
                            mid1 = subMap["mid1"] as? String ?: "",
                            mid2 = subMap["mid2"] as? String ?: "",
                            mid3 = subMap["mid3"] as? String ?: "",
                            semMarks = subMap["semMarks"] as? String ?: "",
                            grade = subMap["grade"] as? String ?: ""
                        )
                    }

                    semMap[semNum] = SemesterWithSubjects(
                        semester = SemesterEntity(
                            academicYearId = 0L,
                            semesterNumber = semNum,
                            sgpaText = sgpaText,
                            sgpa = sgpa,
                            isCompleted = semCompleted
                        ),
                        subjects = subjects
                    )
                }

                val sem1 = semMap[1] ?: SemesterWithSubjects(
                    semester = SemesterEntity(academicYearId = 0L, semesterNumber = 1),
                    subjects = emptyList()
                )
                val sem2 = semMap[2] ?: SemesterWithSubjects(
                    semester = SemesterEntity(academicYearId = 0L, semesterNumber = 2),
                    subjects = emptyList()
                )

                AcademicYearWithSemesters(
                    year = AcademicYearEntity(
                        title = title,
                        sortOrder = sortOrder,
                        isCompleted = isCompleted
                    ),
                    sem1 = sem1,
                    sem2 = sem2
                )
            }

            AcademicBackupSnapshot(profile = profile, years = parsedYears)
        }
    }
}
