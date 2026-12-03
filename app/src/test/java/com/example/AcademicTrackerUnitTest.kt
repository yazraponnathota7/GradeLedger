package com.example

import com.example.data.AcademicBackupManager
import com.example.data.AcademicYearEntity
import com.example.data.AcademicYearWithSemesters
import com.example.data.ProfilePreferencesStore
import com.example.data.QueuedEmailReport
import com.example.data.SemesterEntity
import com.example.data.SemesterWithSubjects
import com.example.data.StudentProfile
import com.example.data.SubjectEntity
import com.example.data.computeInitials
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
