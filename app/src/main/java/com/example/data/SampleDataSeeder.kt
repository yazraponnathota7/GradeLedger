package com.example.data

object SampleDataSeeder {

    suspend fun seed(dao: AcademicDao) {
        // 1. Completed Academic Year: PUC 1 – 2024-25
        val puc1Id = dao.insertAcademicYear(
            AcademicYearEntity(
                title = "PUC 1 – 2024-25",
                sortOrder = 0,
                isCompleted = true
            )
        )

        val puc1Sem1Id = dao.insertSemester(
            SemesterEntity(
                academicYearId = puc1Id,
                semesterNumber = 1,
                sgpaText = "9.13",
                sgpa = 9.13,
                isCompleted = true
            )
        )
        dao.insertSubjects(
            listOf(
                SubjectEntity(semesterId = puc1Sem1Id, name = "MATHEMATICS-I", isLab = false, sortOrder = 0, mid1 = "18", mid2 = "19", mid3 = "20", semMarks = "56", grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem1Id, name = "PHYSICS-I", isLab = false, sortOrder = 1, mid1 = "17", mid2 = "AB", mid3 = "18", semMarks = "52", grade = "A"),
                SubjectEntity(semesterId = puc1Sem1Id, name = "CHEMISTRY-I", isLab = false, sortOrder = 2, mid1 = "19", mid2 = "18", mid3 = "19", semMarks = "55", grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem1Id, name = "ENGLISH-I", isLab = false, sortOrder = 3, mid1 = "16", mid2 = "17", mid3 = "18", semMarks = "50", grade = "A"),
                SubjectEntity(semesterId = puc1Sem1Id, name = "COMPUTER SCIENCE", isLab = false, sortOrder = 4, mid1 = "20", mid2 = "19", mid3 = "20", semMarks = "58", grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem1Id, name = "PHYSICS LAB", isLab = true, sortOrder = 0, grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem1Id, name = "CHEMISTRY LAB", isLab = true, sortOrder = 1, grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem1Id, name = "IT WORKSHOP LAB", isLab = true, sortOrder = 2, grade = "A")
            )
        )

        val puc1Sem2Id = dao.insertSemester(
            SemesterEntity(
                academicYearId = puc1Id,
                semesterNumber = 2,
                sgpaText = "9.38",
                sgpa = 9.38,
                isCompleted = true
            )
        )
        dao.insertSubjects(
            listOf(
                SubjectEntity(semesterId = puc1Sem2Id, name = "MATHEMATICS-II", isLab = false, sortOrder = 0, mid1 = "19", mid2 = "20", mid3 = "19", semMarks = "57", grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem2Id, name = "PHYSICS-II", isLab = false, sortOrder = 1, mid1 = "18", mid2 = "18", mid3 = "19", semMarks = "54", grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem2Id, name = "CHEMISTRY-II", isLab = false, sortOrder = 2, mid1 = "17", mid2 = "18", mid3 = "18", semMarks = "51", grade = "A"),
                SubjectEntity(semesterId = puc1Sem2Id, name = "ENGLISH-II", isLab = false, sortOrder = 3, mid1 = "17", mid2 = "18", mid3 = "17", semMarks = "52", grade = "A"),
                SubjectEntity(semesterId = puc1Sem2Id, name = "DATA STRUCTURES", isLab = false, sortOrder = 4, mid1 = "20", mid2 = "20", mid3 = "19", semMarks = "59", grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem2Id, name = "APPLIED PHYSICS LAB", isLab = true, sortOrder = 0, grade = "Ex"),
                SubjectEntity(semesterId = puc1Sem2Id, name = "DATA STRUCTURES LAB", isLab = true, sortOrder = 1, grade = "Ex")
            )
        )

        // 2. Active Academic Year: PUC 2 – 2025-26
        val puc2Id = dao.insertAcademicYear(
            AcademicYearEntity(
                title = "PUC 2 – 2025-26",
                sortOrder = 1,
                isCompleted = false
            )
        )

        val puc2Sem1Id = dao.insertSemester(
            SemesterEntity(
                academicYearId = puc2Id,
                semesterNumber = 1,
                sgpaText = "9.25",
                sgpa = 9.25,
                isCompleted = true
            )
        )
        dao.insertSubjects(
            listOf(
                SubjectEntity(semesterId = puc2Sem1Id, name = "CALCULUS & LINEAR ALG", isLab = false, sortOrder = 0, mid1 = "19", mid2 = "18", mid3 = "20", semMarks = "55", grade = "Ex"),
                SubjectEntity(semesterId = puc2Sem1Id, name = "OPTICS & WAVES", isLab = false, sortOrder = 1, mid1 = "17", mid2 = "18", mid3 = "17", semMarks = "51", grade = "A"),
                SubjectEntity(semesterId = puc2Sem1Id, name = "ORGANIC CHEMISTRY", isLab = false, sortOrder = 2, mid1 = "18", mid2 = "19", mid3 = "18", semMarks = "54", grade = "Ex"),
                SubjectEntity(semesterId = puc2Sem1Id, name = "TECHNICAL ENGLISH", isLab = false, sortOrder = 3, mid1 = "17", mid2 = "17", mid3 = "18", semMarks = "50", grade = "A"),
                SubjectEntity(semesterId = puc2Sem1Id, name = "PYTHON PROGRAMMING", isLab = false, sortOrder = 4, mid1 = "20", mid2 = "19", mid3 = "20", semMarks = "58", grade = "Ex"),
                SubjectEntity(semesterId = puc2Sem1Id, name = "OPTICS LAB", isLab = true, sortOrder = 0, grade = "Ex"),
                SubjectEntity(semesterId = puc2Sem1Id, name = "PYTHON LAB", isLab = true, sortOrder = 1, grade = "Ex")
            )
        )

        val puc2Sem2Id = dao.insertSemester(
            SemesterEntity(
                academicYearId = puc2Id,
                semesterNumber = 2,
                sgpaText = "",
                sgpa = null,
                isCompleted = false
            )
        )
        dao.insertSubjects(
            listOf(
                SubjectEntity(semesterId = puc2Sem2Id, name = "DIFFERENTIAL EQUATIONS", isLab = false, sortOrder = 0, mid1 = "19", mid2 = "18", mid3 = "", semMarks = "", grade = ""),
                SubjectEntity(semesterId = puc2Sem2Id, name = "ELECTROMAGNETISM", isLab = false, sortOrder = 1, mid1 = "17", mid2 = "AB", mid3 = "", semMarks = "", grade = ""),
                SubjectEntity(semesterId = puc2Sem2Id, name = "PHYSICAL CHEMISTRY", isLab = false, sortOrder = 2, mid1 = "18", mid2 = "19", mid3 = "", semMarks = "", grade = ""),
                SubjectEntity(semesterId = puc2Sem2Id, name = "COMMUNICATION SKILLS", isLab = false, sortOrder = 3, mid1 = "18", mid2 = "17", mid3 = "", semMarks = "", grade = ""),
                SubjectEntity(semesterId = puc2Sem2Id, name = "DATABASE SYSTEMS", isLab = false, sortOrder = 4, mid1 = "20", mid2 = "19", mid3 = "", semMarks = "", grade = ""),
                SubjectEntity(semesterId = puc2Sem2Id, name = "ELECTROMAGNETISM LAB", isLab = true, sortOrder = 0, grade = ""),
                SubjectEntity(semesterId = puc2Sem2Id, name = "SQL LAB", isLab = true, sortOrder = 1, grade = "")
            )
        )
    }
}
