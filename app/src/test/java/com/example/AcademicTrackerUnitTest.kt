package com.example

import com.example.data.AcademicBackupManager
import com.example.data.AcademicYearEntity
import com.example.data.AcademicYearWithSemesters
import com.example.data.CalculatorSubjectInput
import com.example.data.FirestoreWorkspaceRepository
import com.example.data.ProfilePreferencesStore
import com.example.data.QueuedEmailReport
import com.example.data.SemesterEntity
import com.example.data.SemesterWithSubjects
import com.example.data.SgpaCalculatorEngine
import com.example.data.SilentAutoSendPlanner
import com.example.data.StudentProfile
import com.example.data.SubjectEntity
import com.example.data.computeInitials
import com.example.data.formatCalculatorSgpa
import com.example.data.formatGpa
import com.example.data.formatNumberClean
import com.example.data.safeAverage
import com.example.data.sanitizeMarkInput
import com.example.email.DEFAULT_PUBLIC_KEY
import com.example.email.DEFAULT_SERVICE_ID
import com.example.email.DEFAULT_TEMPLATE_ID
import com.example.email.EmailJsConfig
import com.example.email.EmailJsReportService
import com.example.export.AcademicExcelExporter
import com.example.export.AcademicPdfExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class AcademicTrackerUnitTest {

    private fun sampleSemester(semNum: Int, sgpa: Double?): SemesterWithSubjects {
        return SemesterWithSubjects(
            semester = SemesterEntity(
                id = semNum.toLong(),
                academicYearId = 1L,
                semesterNumber = semNum,
                sgpaText = sgpa?.toString() ?: "",
                sgpa = sgpa,
                isCompleted = sgpa != null
            ),
            subjects = listOf(
                SubjectEntity(id = 1, semesterId = semNum.toLong(), name = "MATHEMATICS", isLab = false, sortOrder = 0, mid1 = "18", mid2 = "19", mid3 = "20", semMarks = "56", grade = "Ex"),
                SubjectEntity(id = 2, semesterId = semNum.toLong(), name = "PHYSICS", isLab = false, sortOrder = 1, mid1 = "17", mid2 = "AB", mid3 = "18", semMarks = "52", grade = "A"),
                SubjectEntity(id = 3, semesterId = semNum.toLong(), name = "PHYSICS LAB", isLab = true, sortOrder = 0, grade = "Ex")
            )
        )
    }

    @Test
    fun midTotal_sumsNumericMarksAndIgnoresAB() {
        val sem = sampleSemester(1, 9.13)
        assertEquals(35.0, sem.midTotal(1), 0.001)
        assertEquals(19.0, sem.midTotal(2), 0.001)
        assertEquals(38.0, sem.midTotal(3), 0.001)
        assertEquals(1, sem.midAbsentCount(2))
        assertEquals(2, sem.theorySubjects.size)
        assertEquals(1, sem.labSubjects.size)
    }

    @Test
    fun sanitizeMarkInput_allowsNumericDecimalsAndAB() {
        assertEquals("AB", sanitizeMarkInput("ab"))
        assertEquals("18.5", sanitizeMarkInput("18.5"))
        assertEquals("19", sanitizeMarkInput("19abc"))
    }

    @Test
    fun bestTwoMids_picksTopTwoAndTreatsABOrBlankAsZero() {
        val math = SubjectEntity(id = 1, semesterId = 1, name = "MATH", mid1 = "18", mid2 = "19", mid3 = "20")
        val mathBest = math.bestTwoMids()
        assertEquals(setOf(2, 3), mathBest.topIndices)
        assertEquals(39.0, mathBest.sum, 0.001)
        assertEquals(19.5, mathBest.average, 0.001)

        val physics = SubjectEntity(id = 2, semesterId = 1, name = "PHYSICS", mid1 = "17", mid2 = "AB", mid3 = "18")
        val physicsBest = physics.bestTwoMids()
        assertEquals(setOf(1, 3), physicsBest.topIndices)
        assertEquals(35.0, physicsBest.sum, 0.001)
        assertEquals(17.5, physicsBest.average, 0.001)

        val partial = SubjectEntity(id = 3, semesterId = 1, name = "CHEM", mid1 = "19", mid2 = "", mid3 = "AB")
        val partialBest = partial.bestTwoMids()
        assertEquals(setOf(1), partialBest.topIndices)
        assertEquals(19.0, partialBest.sum, 0.001)
        assertEquals(9.5, partialBest.average, 0.001)
    }

    @Test
    fun excelExport_buildsValidStyledXlsxWithExpectedColorsAndContent() {
        val ay = AcademicYearWithSemesters(
            year = AcademicYearEntity(id = 1, title = "PUC 1 – 2024-25", isCompleted = true),
            sem1 = sampleSemester(1, 9.13),
            sem2 = sampleSemester(2, 9.38)
        )

        val singleBytes = AcademicExcelExporter.exportSingleSemester(ay.year.title, ay.sem1)
        val yearBytes = AcademicExcelExporter.exportAcademicYear(ay)
        val allBytes = AcademicExcelExporter.exportAllAcademicYears(listOf(ay), 9.26)

        listOf(singleBytes, yearBytes, allBytes).forEach { bytes ->
            val entries = mutableMapOf<String, String>()
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                    entry = zis.nextEntry
                }
            }
            assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
            assertTrue(entries.containsKey("xl/styles.xml"))
            val styles = entries.getValue("xl/styles.xml")
            assertTrue(styles.contains("FFFEF9C3")) // #FEF9C3 yellow header
            assertTrue(styles.contains("FFE2E8F0")) // #E2E8F0 sub-header
            assertTrue(styles.contains("FFDCFCE7")) // #DCFCE7 lime-green subject
            val sheet = entries.getValue("xl/worksheets/sheet1.xml")
            assertTrue(sheet.contains("MATHEMATICS"))
            assertTrue(sheet.contains("SEMESTER EXAM RESULTS"))
            assertTrue(sheet.contains("mergeCells"))
        }

        val allSheet = readSheetXml(allBytes)
        assertTrue(allSheet.contains("OVERALL CGPA: 9.26"))
    }

    @Test
    fun profileInitials_and_emailJsConfig_behaveAsExpected() {
        assertEquals("SP", computeInitials("Surya Ponna"))
        assertEquals("SU", computeInitials("Surya"))
        assertEquals("ST", computeInitials("  "))

        val defaultCfg = EmailJsReportService.resolveConfig()
        assertEquals("service_ao1r2xk", defaultCfg.serviceId)
        assertEquals("template_brtwzor", defaultCfg.templateId)
        assertEquals("QnJoT2klkv6fryJ0X", defaultCfg.publicKey)
        assertEquals(DEFAULT_SERVICE_ID, defaultCfg.serviceId)
        assertEquals(DEFAULT_TEMPLATE_ID, defaultCfg.templateId)
        assertEquals(DEFAULT_PUBLIC_KEY, defaultCfg.publicKey)
        assertTrue(defaultCfg.isConfigured)
        assertFalse(
            EmailJsConfig(
                serviceId = "YOUR_SERVICE_ID",
                templateId = "YOUR_TEMPLATE_ID",
                publicKey = "YOUR_PUBLIC_KEY"
            ).isConfigured
        )
    }

    @Test
    fun backupJson_and_outboxQueue_roundTripCleanly() {
        val profile = StudentProfile(
            name = "Surya Ponna",
            studentId = "N210456",
            branch = "CSE",
            email = "ponnasurya8@gmail.com",
            autoSendEnabled = true,
            emailJsServiceId = "svc_test",
            emailJsTemplateId = "tpl_test",
            emailJsPublicKey = "pub_test"
        )
        val ay = AcademicYearWithSemesters(
            year = AcademicYearEntity(id = 1, title = "PUC 1 – 2024-25", isCompleted = true),
            sem1 = sampleSemester(1, 9.13),
            sem2 = sampleSemester(2, 9.38)
        )

        val json = AcademicBackupManager.exportToJson(profile, listOf(ay), exportedAtMillis = 12345L)
        val restored = AcademicBackupManager.parseFromJson(json).getOrThrow()
        assertEquals(profile.name, restored.profile.name)
        assertEquals(profile.studentId, restored.profile.studentId)
        assertEquals(profile.branch, restored.profile.branch)
        assertEquals(profile.email, restored.profile.email)
        assertTrue(restored.profile.autoSendEnabled)
        assertEquals(1, restored.years.size)
        assertEquals("PUC 1 – 2024-25", restored.years.first().year.title)
        assertEquals(3, restored.years.first().sem1.subjects.size)

        val html = EmailJsReportService.buildSemesterReportHtml(profile, ay.year.title, ay.sem1)
        assertTrue(html.contains("MATHEMATICS"))
        assertTrue(html.contains("SGPA: 9.13"))

        val queued = listOf(
            QueuedEmailReport(
                id = "q1",
                toEmail = profile.email,
                studentName = profile.name,
                studentId = profile.studentId,
                studentBranch = profile.branch,
                reportSubject = EmailJsReportService.buildDefaultSubject(profile.name, profile.studentId),
                reportHtml = html,
                triggerLabel = "PUC 1 • SEM-1",
                createdAtMillis = 999L,
                pdfAttachment = "data:application/pdf;base64,JVBERi0=",
                excelAttachment = "data:application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;base64,UEsDBBQ="
            )
        )
        val encodedQueue = ProfilePreferencesStore.encodeOutboxQueue(queued)
        val decodedQueue = ProfilePreferencesStore.decodeOutboxQueue(encodedQueue)
        assertEquals(1, decodedQueue.size)
        assertEquals("PUC 1 • SEM-1", decodedQueue.first().triggerLabel)
        assertEquals(html, decodedQueue.first().reportHtml)
        assertEquals("data:application/pdf;base64,JVBERi0=", decodedQueue.first().pdfAttachment)
        assertEquals(
            "data:application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;base64,UEsDBBQ=",
            decodedQueue.first().excelAttachment
        )
    }

    @Test
    fun compactPdfAndExcelEmailAttachments_haveSubjectAndStayUnder50Kb() {
        val profile = StudentProfile(
            name = "Surya Ponna",
            studentId = "N210456",
            branch = "CSE",
            email = "ponnasurya8@gmail.com",
            autoSendEnabled = true
        )
        val ay1 = AcademicYearWithSemesters(
            year = AcademicYearEntity(id = 1, title = "PUC 1 – 2024-25", isCompleted = true),
            sem1 = sampleSemester(1, 9.13),
            sem2 = sampleSemester(2, 9.38)
        )
        val ay2 = AcademicYearWithSemesters(
            year = AcademicYearEntity(id = 2, title = "PUC 2 – 2025-26", isCompleted = true),
            sem1 = sampleSemester(1, 9.20),
            sem2 = sampleSemester(2, 9.40)
        )

        assertEquals(
            "Academic Performance Report - Surya Ponna (N210456)",
            EmailJsReportService.buildDefaultSubject(profile.name, profile.studentId)
        )

        val pdfBytes = AcademicPdfExporter.exportCompactAllAcademicYears(listOf(ay1, ay2), 9.28)
        val pdfText = pdfBytes.toString(Charsets.ISO_8859_1)
        assertTrue(pdfText.startsWith("%PDF-1.4"))
        assertTrue(pdfText.contains("/BaseFont /Helvetica"))
        assertTrue(pdfText.contains("/BaseFont /Helvetica-Bold"))
        assertTrue(pdfText.trimEnd().endsWith("%%EOF"))

        val excelBytes = AcademicExcelExporter.exportAllAcademicYears(listOf(ay1, ay2), 9.28)
        val pdfDataUrl = EmailJsReportService.toPdfDataUrl(pdfBytes)
        val excelDataUrl = EmailJsReportService.toExcelDataUrl(excelBytes)

        assertTrue(pdfDataUrl.startsWith("data:application/pdf;base64,"))
        assertTrue(
            excelDataUrl.startsWith(
                "data:application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;base64,"
            )
        )

        val combinedAttachmentBytes = pdfDataUrl.length + excelDataUrl.length
        assertTrue(
            "Combined attachment payload ($combinedAttachmentBytes bytes) must be under 50 KB",
            combinedAttachmentBytes < 50_000
        )

        val report = QueuedEmailReport(
            id = "test-1",
            toEmail = profile.email,
            studentName = profile.name,
            studentId = profile.studentId,
            studentBranch = profile.branch,
            reportSubject = EmailJsReportService.buildDefaultSubject(profile.name, profile.studentId),
            reportHtml = EmailJsReportService.buildFullReportHtml(profile, listOf(ay1, ay2), 9.28),
            triggerLabel = "Manual Report",
            createdAtMillis = 1000L,
            pdfAttachment = pdfDataUrl,
            excelAttachment = excelDataUrl
        )

        val cfg = EmailJsReportService.resolveConfig()
        val withAttachments = EmailJsReportService.buildPayloadMap(cfg, report, includeAttachments = true)
        @Suppress("UNCHECKED_CAST")
        val paramsWithAtt = withAttachments["template_params"] as Map<String, Any?>
        assertEquals(
            "Academic Performance Report - Surya Ponna (N210456)",
            paramsWithAtt["subject"]
        )
        assertEquals(pdfDataUrl, paramsWithAtt["pdf_attachment"])
        assertEquals(excelDataUrl, paramsWithAtt["excel_attachment"])

        val withoutAttachments = EmailJsReportService.buildPayloadMap(cfg, report, includeAttachments = false)
        @Suppress("UNCHECKED_CAST")
        val paramsNoAtt = withoutAttachments["template_params"] as Map<String, Any?>
        assertEquals(
            "Academic Performance Report - Surya Ponna (N210456)",
            paramsNoAtt["subject"]
        )
        assertFalse(paramsNoAtt.containsKey("pdf_attachment"))
        assertFalse(paramsNoAtt.containsKey("excel_attachment"))

        assertTrue(EmailJsReportService.isAttachmentSizeRejection(413, ""))
        assertTrue(
            EmailJsReportService.isAttachmentSizeRejection(
                400,
                "Attachment size exceeds 50Kb limit"
            )
        )
        assertFalse(EmailJsReportService.isAttachmentSizeRejection(401, "Invalid public key"))
    }

    @Test
    fun silent24HourScheduler_safeStorageParsing_and_mathGuards() {
        val profile = StudentProfile(
            name = "Surya Ponna",
            studentId = "N210456",
            branch = "CSE",
            email = "ponnasurya8@gmail.com",
            autoSendEnabled = true
        )
        val ayPartial = AcademicYearWithSemesters(
            year = AcademicYearEntity(id = 10, title = "E1 – 2025-26", isCompleted = false),
            sem1 = sampleSemester(1, 9.10),
            sem2 = sampleSemester(2, null)
        )
        val now = 1_000_000L
        assertNull(
            SilentAutoSendPlanner.reconcileScheduledTask(
                years = listOf(ayPartial),
                profile = profile,
                currentTask = null,
                sentSignatures = emptyList(),
                nowMillis = now
            )
        )

        val ayReady = ayPartial.copy(sem2 = sampleSemester(2, 9.40))
        val scheduled = SilentAutoSendPlanner.reconcileScheduledTask(
            years = listOf(ayReady),
            profile = profile,
            currentTask = null,
            sentSignatures = emptyList(),
            nowMillis = now
        )
        assertNotNull(scheduled)
        assertEquals("9.10_9.40", scheduled!!.sgpaSignature)
        assertEquals(now + SilentAutoSendPlanner.TWENTY_FOUR_HOURS_MILLIS, scheduled.sendAtMillis)

        // Same signature later should preserve original sendAtMillis
        val preserved = SilentAutoSendPlanner.reconcileScheduledTask(
            years = listOf(ayReady),
            profile = profile,
            currentTask = scheduled,
            sentSignatures = emptyList(),
            nowMillis = now + 50_000L
        )
        assertEquals(scheduled.sendAtMillis, preserved!!.sendAtMillis)

        // Editing either SGPA resets 24h timer from latest edit
        val ayEdited = ayReady.copy(sem2 = sampleSemester(2, 9.55))
        val editTime = now + 120_000L
        val resetTask = SilentAutoSendPlanner.reconcileScheduledTask(
            years = listOf(ayEdited),
            profile = profile,
            currentTask = scheduled,
            sentSignatures = emptyList(),
            nowMillis = editTime
        )
        assertEquals("9.10_9.55", resetTask!!.sgpaSignature)
        assertEquals(editTime + SilentAutoSendPlanner.TWENTY_FOUR_HOURS_MILLIS, resetTask.sendAtMillis)

        // Already-sent signature can never schedule again
        assertNull(
            SilentAutoSendPlanner.reconcileScheduledTask(
                years = listOf(ayEdited),
                profile = profile,
                currentTask = resetTask,
                sentSignatures = listOf("9.10_9.55"),
                nowMillis = editTime + 1_000L
            )
        )

        // Corrupted JSON storage fallbacks never crash
        assertTrue(ProfilePreferencesStore.decodeOutboxQueue("{broken json").isEmpty())
        assertNull(ProfilePreferencesStore.decodeScheduledEmailTask("not-json"))
        assertTrue(ProfilePreferencesStore.decodeSentSgpaSignatures("12345").isEmpty())
        assertTrue(AcademicBackupManager.parseFromJson("corrupt").isFailure)

        val roundTripTask = ProfilePreferencesStore.decodeScheduledEmailTask(
            ProfilePreferencesStore.encodeScheduledEmailTask(resetTask)
        )
        assertEquals(resetTask, roundTripTask)

        // Division-by-zero & NaN/Infinity math guards
        assertNull(safeAverage(emptyList()))
        assertNull(safeAverage(listOf(Double.NaN, Double.POSITIVE_INFINITY)))
        assertEquals("0.00", formatGpa(Double.NaN))
        assertEquals("0", formatNumberClean(Double.NaN))

        // Attachment generation failure safely falls back without crashing
        val (fallbackPdf, fallbackExcel) = EmailJsReportService.buildSafeAttachments(
            pdfGenerator = { throw IllegalStateException("PDF boom") },
            excelGenerator = { throw IllegalStateException("Excel boom") }
        )
        assertEquals("", fallbackPdf)
        assertEquals("", fallbackExcel)
    }

    @Test
    fun sgpaCalculator_handlesProgressionWeightedMathAndPersistence() {
        // Empty state when no active academic year exists
        assertNull(SgpaCalculatorEngine.resolveActiveTarget(emptyList()))

        val completedOnly = AcademicYearWithSemesters(
            year = AcademicYearEntity(id = 1, title = "PUC 1", isCompleted = true),
            sem1 = sampleSemester(1, 9.1),
            sem2 = sampleSemester(2, 9.2)
        )
        assertNull(SgpaCalculatorEngine.resolveActiveTarget(listOf(completedOnly)))

        // Sem 1 active -> shows Sem 1 Theory + Lab
        val sem1Only = SemesterWithSubjects(
            semester = SemesterEntity(id = 101, academicYearId = 2L, semesterNumber = 1, isCompleted = false),
            subjects = listOf(
                SubjectEntity(id = 11, semesterId = 101, name = "DS", isLab = false, sortOrder = 0),
                SubjectEntity(id = 12, semesterId = 101, name = "DS LAB", isLab = true, sortOrder = 0)
            )
        )
        val sem2Empty = SemesterWithSubjects(
            semester = SemesterEntity(id = 102, academicYearId = 2L, semesterNumber = 2, isCompleted = false),
            subjects = emptyList()
        )
        val activeYearSem1 = AcademicYearWithSemesters(
            year = AcademicYearEntity(id = 2, title = "E1 – 2026-27", isCompleted = false),
            sem1 = sem1Only,
            sem2 = sem2Empty
        )
        val target1 = SgpaCalculatorEngine.resolveActiveTarget(listOf(activeYearSem1))
        assertNotNull(target1)
        assertEquals(1, target1!!.semester.semester.semesterNumber)
        assertEquals(2, target1.subjects.size)
        assertEquals("E1 – 2026-27 • Semester 1", target1.headerLabel)

        // Sem 1 SGPA entered & Sem 2 subjects added -> automatically switches to Sem 2
        val sem1WithSgpa = sem1Only.copy(
            semester = sem1Only.semester.copy(sgpaText = "9.10", sgpa = 9.10, isCompleted = true)
        )
        val sem2WithSubjects = sem2Empty.copy(
            subjects = listOf(
                SubjectEntity(id = 21, semesterId = 102, name = "DBMS", isLab = false, sortOrder = 0),
                SubjectEntity(id = 22, semesterId = 102, name = "DBMS LAB", isLab = true, sortOrder = 0)
            )
        )
        val activeYearSem2 = activeYearSem1.copy(sem1 = sem1WithSgpa, sem2 = sem2WithSubjects)
        val target2 = SgpaCalculatorEngine.resolveActiveTarget(listOf(activeYearSem2))
        assertNotNull(target2)
        assertEquals(2, target2!!.semester.semester.semesterNumber)
        assertEquals(listOf(21L, 22L), target2.subjects.map { it.id })

        // Grade point scale verification
        assertEquals(10, SgpaCalculatorEngine.gradeToPoints("Ex"))
        assertEquals(9, SgpaCalculatorEngine.gradeToPoints("A"))
        assertEquals(8, SgpaCalculatorEngine.gradeToPoints("B"))
        assertEquals(7, SgpaCalculatorEngine.gradeToPoints("C"))
        assertEquals(6, SgpaCalculatorEngine.gradeToPoints("D"))
        assertEquals(5, SgpaCalculatorEngine.gradeToPoints("E"))
        assertEquals(0, SgpaCalculatorEngine.gradeToPoints("R"))
        assertNull(SgpaCalculatorEngine.gradeToPoints("Z"))

        // Division-by-zero / incomplete row safety
        val zeroSummary = SgpaCalculatorEngine.calculate(target2.subjects, emptyMap())
        assertEquals(0.0, zeroSummary.sgpa, 0.0001)
        assertEquals(0.0, zeroSummary.totalCredits, 0.0001)
        assertEquals(0, zeroSummary.countedSubjects)

        // Weighted SGPA calculation including decimal credits and R = 0 grade
        val inputs = mapOf(
            21L to CalculatorSubjectInput(creditsText = "4", grade = "Ex"), // 4 * 10 = 40
            22L to CalculatorSubjectInput(creditsText = "1.5", grade = "A") // 1.5 * 9 = 13.5
        )
        val summary = SgpaCalculatorEngine.calculate(target2.subjects, inputs)
        // (40 + 13.5) / 5.5 = 9.72727...
        assertEquals(5.5, summary.totalCredits, 0.0001)
        assertEquals(2, summary.countedSubjects)
        assertEquals(9.727272, summary.sgpa, 0.001)

        val rInputs = mapOf(
            21L to CalculatorSubjectInput(creditsText = "3", grade = "Ex"), // 30
            22L to CalculatorSubjectInput(creditsText = "1", grade = "R")   // 0
        )
        val rSummary = SgpaCalculatorEngine.calculate(target2.subjects, rInputs)
        assertEquals(4.0, rSummary.totalCredits, 0.0001)
        assertEquals(7.5, rSummary.sgpa, 0.0001)

        // 4-decimal precision without premature 2-decimal rounding
        assertEquals("0.0000", formatCalculatorSgpa(zeroSummary.sgpa))
        assertEquals("0.0000", formatCalculatorSgpa(Double.NaN))
        assertEquals("8.9375", formatCalculatorSgpa(143.0 / 16.0))
        assertEquals("9.7273", formatCalculatorSgpa(summary.sgpa))

        // Persistence round-trip + malformed JSON resilience
        val encoded = ProfilePreferencesStore.encodeCalculatorInputs(inputs)
        val decoded = ProfilePreferencesStore.decodeCalculatorInputs(encoded)
        assertEquals(inputs, decoded)
        assertTrue(ProfilePreferencesStore.decodeCalculatorInputs("broken json").isEmpty())
    }

    @Test
    fun firestoreWorkspaceMapping_matchesRulesSchemaAndOmitsNulls() {
        assertFalse(StudentProfile().hasAnyUserFields())
        val profile = StudentProfile(
            name = "  Surya Ponna ",
            studentId = " N210456 ",
            branch = " CSE ",
            email = " ponnasurya8@gmail.com ",
            autoSendEnabled = true
        )
        assertTrue(profile.hasAnyUserFields())

        val profileMap = FirestoreWorkspaceRepository.profileToMap(profile)
        assertEquals(
            setOf("name", "studentId", "branch", "email", "autoSendEnabled"),
            profileMap.keys
        )
        assertEquals("Surya Ponna", profileMap["name"])
        assertEquals("N210456", profileMap["studentId"])
        assertEquals("CSE", profileMap["branch"])
        assertEquals("ponnasurya8@gmail.com", profileMap["email"])
        assertEquals(true, profileMap["autoSendEnabled"])

        val activeYear = AcademicYearWithSemesters(
            year = AcademicYearEntity(id = 5L, title = "E1 – 2026-27", sortOrder = 0, isCompleted = false),
            sem1 = sampleSemester(1, null),
            sem2 = sampleSemester(2, 9.25)
        )
        val yearsList = FirestoreWorkspaceRepository.academicYearsToList(listOf(activeYear))
        assertEquals(1, yearsList.size)
        val yearMap = yearsList.first()
        assertEquals(false, yearMap["completed"])
        assertFalse(yearMap.containsKey("isCompleted"))

        @Suppress("UNCHECKED_CAST")
        val sem1Map = yearMap["sem1"] as Map<String, Any>
        assertFalse(sem1Map.containsKey("sgpa"))
        assertEquals(false, sem1Map["completed"])
        @Suppress("UNCHECKED_CAST")
        val sem1Subjects = sem1Map["subjects"] as List<Map<String, Any>>
        assertEquals(3, sem1Subjects.size)
        assertEquals(false, sem1Subjects.first()["lab"])
        assertEquals(true, sem1Subjects.last()["lab"])
        assertFalse(sem1Subjects.first().containsKey("isLab"))

        @Suppress("UNCHECKED_CAST")
        val sem2Map = yearMap["sem2"] as Map<String, Any>
        assertEquals(9.25, sem2Map["sgpa"] as Double, 0.0001)
        assertEquals(true, sem2Map["completed"])

        val calcMap = FirestoreWorkspaceRepository.calculatorEntriesToMap(
            mapOf(
                101L to CalculatorSubjectInput(creditsText = "4", grade = "Ex"),
                102L to CalculatorSubjectInput(creditsText = "", grade = "")
            )
        )
        assertEquals(setOf("101"), calcMap.keys)
        assertEquals("4", calcMap.getValue("101")["credits"])
        assertEquals("Ex", calcMap.getValue("101")["grade"])
    }

    private fun readSheetXml(xlsxBytes: ByteArray): String {
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "xl/worksheets/sheet1.xml") {
                    return zis.readBytes().toString(Charsets.UTF_8)
                }
                entry = zis.nextEntry
            }
        }
        return ""
    }
}
