package com.example.email

import com.example.data.AcademicYearWithSemesters
import com.example.data.QueuedEmailReport
import com.example.data.SemesterWithSubjects
import com.example.data.SimpleJson
import com.example.data.StudentProfile
import com.example.data.formatGpa
import com.example.data.formatNumberClean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

const val DEFAULT_SERVICE_ID = "service_ao1r2xk"
const val DEFAULT_TEMPLATE_ID = "template_brtwzor"
const val DEFAULT_PUBLIC_KEY = "QnJoT2klkv6fryJ0X"

data class EmailJsConfig(
    val serviceId: String,
    val templateId: String,
    val publicKey: String
) {
    val isConfigured: Boolean
        get() = serviceId.isNotBlank() &&
            templateId.isNotBlank() &&
            publicKey.isNotBlank() &&
            serviceId != "YOUR_SERVICE_ID" &&
            templateId != "YOUR_TEMPLATE_ID" &&
            publicKey != "YOUR_PUBLIC_KEY"
}

sealed interface EmailSendResult {
    data object Success : EmailSendResult
    data class NotConfigured(val reason: String) : EmailSendResult
    data class NetworkFailure(val reason: String) : EmailSendResult
    data class ApiFailure(val reason: String) : EmailSendResult
}

object EmailJsReportService {

    private const val EMAILJS_SEND_ENDPOINT = "https://api.emailjs.com/api/v1.0/email/send"
    private const val PDF_DATA_URL_PREFIX = "data:application/pdf;base64,"
    private const val EXCEL_DATA_URL_PREFIX =
        "data:application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;base64,"
    internal const val MAX_COMBINED_ATTACHMENT_CHARS = 48_000

    fun resolveConfig(): EmailJsConfig {
        return EmailJsConfig(
            serviceId = DEFAULT_SERVICE_ID.trim(),
            templateId = DEFAULT_TEMPLATE_ID.trim(),
            publicKey = DEFAULT_PUBLIC_KEY.trim()
        )
    }

    fun buildDefaultSubject(studentName: String, studentId: String): String {
        val safeName = studentName.trim().ifBlank { "Student" }
        val safeId = studentId.trim().ifBlank { "—" }
        return "Academic Performance Report - $safeName ($safeId)"
    }

    fun toPdfDataUrl(pdfBytes: ByteArray): String {
        return PDF_DATA_URL_PREFIX + encodeBase64(pdfBytes)
    }

    fun toExcelDataUrl(excelBytes: ByteArray): String {
        return EXCEL_DATA_URL_PREFIX + encodeBase64(excelBytes)
    }

    fun buildSafeAttachments(
        pdfGenerator: () -> ByteArray,
        excelGenerator: () -> ByteArray
    ): Pair<String, String> {
        val pdfUrl = try {
            toPdfDataUrl(pdfGenerator())
        } catch (e: Exception) {
            safeLogError("PDF attachment generation failed", e)
            ""
        }
        val excelUrl = try {
            toExcelDataUrl(excelGenerator())
        } catch (e: Exception) {
            safeLogError("Excel attachment generation failed", e)
            ""
        }
        val totalChars = pdfUrl.length + excelUrl.length
        return if (totalChars <= MAX_COMBINED_ATTACHMENT_CHARS) {
            pdfUrl to excelUrl
        } else {
            safeLogError(
                "Combined attachments ($totalChars chars) exceed EmailJS 50 KB budget; falling back to HTML-only email",
                null
            )
            "" to ""
        }
    }

    private fun safeLogError(message: String, throwable: Throwable?) {
        val loggedToAndroid = runCatching {
            if (throwable != null) {
                android.util.Log.e("EmailJsReportService", message, throwable)
            } else {
                android.util.Log.e("EmailJsReportService", message)
            }
        }.isSuccess
        if (!loggedToAndroid) {
            System.err.println("EmailJsReportService: $message ${throwable?.message.orEmpty()}")
        }
    }

    internal fun buildPayloadMap(
        config: EmailJsConfig,
        report: QueuedEmailReport,
        includeAttachments: Boolean
    ): Map<String, Any?> {
        val templateParams = linkedMapOf<String, Any?>(
            "to_email" to report.toEmail,
            "student_name" to report.studentName.ifBlank { "Student" },
            "student_id" to report.studentId.ifBlank { "—" },
            "student_branch" to report.studentBranch.ifBlank { "—" },
            "subject" to buildDefaultSubject(report.studentName, report.studentId),
            "report_subject" to report.reportSubject,
            "report_html" to report.reportHtml
        )
        if (includeAttachments) {
            if (report.pdfAttachment.isNotBlank()) {
                templateParams["pdf_attachment"] = report.pdfAttachment
            }
            if (report.excelAttachment.isNotBlank()) {
                templateParams["excel_attachment"] = report.excelAttachment
            }
        }
        return linkedMapOf(
            "service_id" to config.serviceId,
            "template_id" to config.templateId,
            "user_id" to config.publicKey,
            "template_params" to templateParams
        )
    }

    internal fun isAttachmentSizeRejection(statusCode: Int, errorBody: String): Boolean {
        if (statusCode == 413) return true
        if (statusCode !in 400..499) return false
        val lower = errorBody.lowercase()
        return lower.contains("size") ||
            lower.contains("limit") ||
            lower.contains("large") ||
            lower.contains("exceed") ||
            lower.contains("50kb") ||
            lower.contains("50 kb") ||
            lower.contains("attachment") ||
            lower.contains("payload") ||
            lower.contains("too big")
    }

    suspend fun sendQueuedReport(
        report: QueuedEmailReport
    ): EmailSendResult = withContext(Dispatchers.IO) {
        if (report.toEmail.isBlank() || !report.toEmail.contains("@")) {
            return@withContext EmailSendResult.NotConfigured(
                "Enter a valid student email address in Profile"
            )
        }
        val config = resolveConfig()
        if (!config.isConfigured) {
            return@withContext EmailSendResult.NotConfigured(
                "EmailJS service credentials are not configured"
            )
        }

        val hasAttachments = report.pdfAttachment.isNotBlank() || report.excelAttachment.isNotBlank()
        val firstPayloadJson = SimpleJson.stringify(
            buildPayloadMap(config, report, includeAttachments = hasAttachments),
            indent = 0
        )

        val firstAttempt = postEmailJson(firstPayloadJson)
        if (firstAttempt.statusCode in 200..299) {
            return@withContext EmailSendResult.Success
        }
        if (firstAttempt.ioException != null) {
            return@withContext EmailSendResult.NetworkFailure(
                firstAttempt.ioException.message ?: "No network connection"
            )
        }
        if (firstAttempt.otherException != null) {
            return@withContext EmailSendResult.ApiFailure(
                firstAttempt.otherException.message ?: "Failed to send email"
            )
        }

        // If EmailJS rejects attachments due to size limit, automatically retry HTML-only without attachments
        if (hasAttachments && isAttachmentSizeRejection(firstAttempt.statusCode, firstAttempt.errorBody)) {
            val fallbackPayloadJson = SimpleJson.stringify(
                buildPayloadMap(config, report, includeAttachments = false),
                indent = 0
            )
            val retryAttempt = postEmailJson(fallbackPayloadJson)
            if (retryAttempt.statusCode in 200..299) {
                return@withContext EmailSendResult.Success
            }
            if (retryAttempt.ioException != null) {
                return@withContext EmailSendResult.NetworkFailure(
                    retryAttempt.ioException.message ?: "No network connection"
                )
            }
            if (retryAttempt.otherException != null) {
                return@withContext EmailSendResult.ApiFailure(
                    retryAttempt.otherException.message ?: "Failed to send email"
                )
            }
            return@withContext EmailSendResult.ApiFailure(
                formatHttpError(retryAttempt.statusCode, retryAttempt.errorBody)
            )
        }

        return@withContext EmailSendResult.ApiFailure(
            formatHttpError(firstAttempt.statusCode, firstAttempt.errorBody)
        )
    }

    private data class HttpPostAttempt(
        val statusCode: Int = -1,
        val errorBody: String = "",
        val ioException: IOException? = null,
        val otherException: Exception? = null
    )

    private fun postEmailJson(payloadJson: String): HttpPostAttempt {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(EMAILJS_SEND_ENDPOINT)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json, text/plain, */*")
            }
            conn.outputStream.use { os ->
                os.write(payloadJson.toByteArray(Charsets.UTF_8))
                os.flush()
            }
            val status = conn.responseCode
            val errBody = if (status in 200..299) {
                ""
            } else {
                runCatching {
                    conn.errorStream?.bufferedReader()?.readText()
                }.getOrNull().orEmpty()
            }
            HttpPostAttempt(statusCode = status, errorBody = errBody)
        } catch (e: IOException) {
            HttpPostAttempt(ioException = e)
        } catch (e: Exception) {
            HttpPostAttempt(otherException = e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun formatHttpError(status: Int, errBody: String): String {
        return if (errBody.isNotBlank()) {
            "EmailJS HTTP $status: ${errBody.take(140)}"
        } else {
            "EmailJS returned HTTP $status"
        }
    }

    internal fun encodeBase64(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val sb = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(table[(triple ushr 18) and 0x3F])
            sb.append(table[(triple ushr 12) and 0x3F])
            sb.append(if (hasB1) table[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (hasB2) table[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    fun buildSemesterReportHtml(
        profile: StudentProfile,
        yearTitle: String,
        semester: SemesterWithSubjects
    ): String {
        val sb = StringBuilder()
        sb.append("<div style=\"font-family:Inter,Segoe UI,Arial,sans-serif;color:#0F172A;max-width:680px;\">")
        appendStudentBanner(sb, profile, "$yearTitle • ${semester.semester.label} Completed")
        appendSemesterHtmlSection(sb, yearTitle, semester)
        sb.append("</div>")
        return sb.toString()
    }

    fun buildYearReportHtml(
        profile: StudentProfile,
        year: AcademicYearWithSemesters,
        cgpa: Double?
    ): String {
        val sb = StringBuilder()
        sb.append("<div style=\"font-family:Inter,Segoe UI,Arial,sans-serif;color:#0F172A;max-width:680px;\">")
        val cgpaNote = cgpa?.let { " • Overall CGPA: ${formatGpa(it)}" }.orEmpty()
        appendStudentBanner(sb, profile, "${year.year.title} Completed$cgpaNote")
        appendSemesterHtmlSection(sb, year.year.title, year.sem1)
        appendSemesterHtmlSection(sb, year.year.title, year.sem2)
        sb.append("</div>")
        return sb.toString()
    }

    fun buildFullReportHtml(
        profile: StudentProfile,
        years: List<AcademicYearWithSemesters>,
        cgpa: Double?
    ): String {
        val sb = StringBuilder()
        sb.append("<div style=\"font-family:Inter,Segoe UI,Arial,sans-serif;color:#0F172A;max-width:680px;\">")
        val headline = cgpa?.let { "Academic Performance Summary • CGPA ${formatGpa(it)}" }
            ?: "Academic Marks Summary"
        appendStudentBanner(sb, profile, headline)
        if (years.isEmpty()) {
            sb.append("<p style=\"color:#64748B;font-size:14px;\">No academic records found.</p>")
        } else {
            years.forEach { ay ->
                val statusLabel = if (ay.year.isCompleted) "Completed" else "In Progress"
                sb.append(
                    "<h3 style=\"margin:20px 0 8px;color:#312E81;font-size:16px;\">" +
                        "${escapeHtml(ay.year.title)} <span style=\"color:#10B981;font-size:12px;\">($statusLabel)</span></h3>"
                )
                appendSemesterHtmlSection(sb, ay.year.title, ay.sem1)
                appendSemesterHtmlSection(sb, ay.year.title, ay.sem2)
            }
        }
        sb.append("</div>")
        return sb.toString()
    }

    private fun appendStudentBanner(
        sb: StringBuilder,
        profile: StudentProfile,
        headline: String
    ) {
        sb.append(
            "<div style=\"background:#EEF2FF;border:1px solid #C7D2FE;border-radius:10px;padding:14px 16px;margin-bottom:16px;\">"
        )
        sb.append("<div style=\"font-size:18px;font-weight:700;color:#312E81;\">${escapeHtml(headline)}</div>")
        sb.append("<div style=\"margin-top:6px;font-size:13px;color:#334155;\">")
        sb.append("<strong>Name:</strong> ${escapeHtml(profile.name.ifBlank { "Student" })} &nbsp;|&nbsp; ")
        sb.append("<strong>ID:</strong> ${escapeHtml(profile.studentId.ifBlank { "—" })} &nbsp;|&nbsp; ")
        sb.append("<strong>Branch:</strong> ${escapeHtml(profile.branch.ifBlank { "—" })}")
        sb.append("</div></div>")
    }

    private fun appendSemesterHtmlSection(
        sb: StringBuilder,
        yearTitle: String,
        sem: SemesterWithSubjects
    ) {
        val sgpaLabel = sem.semester.sgpa?.let { formatGpa(it) } ?: "In Progress"
        sb.append(
            "<div style=\"margin:12px 0 18px;border:1px solid #E2E8F0;border-radius:8px;overflow:hidden;\">"
        )
        sb.append(
            "<div style=\"background:#F8FAFC;padding:10px 14px;border-bottom:1px solid #E2E8F0;font-weight:700;font-size:14px;\">" +
                "${escapeHtml(yearTitle)} — ${escapeHtml(sem.semester.label)} " +
                "<span style=\"color:#047857;float:right;\">SGPA: ${escapeHtml(sgpaLabel)}</span>" +
                "</div>"
        )
        sb.append("<table style=\"width:100%;border-collapse:collapse;font-size:12px;\">")
        sb.append(
            "<thead><tr style=\"background:#FEF9C3;color:#0F172A;text-align:left;\">" +
                "<th style=\"padding:8px 10px;border-bottom:1px solid #E2E8F0;\">Subject</th>" +
                "<th style=\"padding:8px 6px;border-bottom:1px solid #E2E8F0;text-align:center;\">M1</th>" +
                "<th style=\"padding:8px 6px;border-bottom:1px solid #E2E8F0;text-align:center;\">M2</th>" +
                "<th style=\"padding:8px 6px;border-bottom:1px solid #E2E8F0;text-align:center;\">M3</th>" +
                "<th style=\"padding:8px 6px;border-bottom:1px solid #E2E8F0;text-align:center;\">Best 2</th>" +
                "<th style=\"padding:8px 6px;border-bottom:1px solid #E2E8F0;text-align:center;\">Sem</th>" +
                "<th style=\"padding:8px 8px;border-bottom:1px solid #E2E8F0;text-align:center;\">Grade</th>" +
                "</tr></thead><tbody>"
        )
        if (sem.theorySubjects.isEmpty() && sem.labSubjects.isEmpty()) {
            sb.append(
                "<tr><td colspan=\"7\" style=\"padding:10px;color:#64748B;text-align:center;\">No subjects recorded</td></tr>"
            )
        } else {
            sem.theorySubjects.forEach { subj ->
                val best2 = subj.bestTwoMids()
                sb.append("<tr style=\"border-bottom:1px solid #F1F5F9;\">")
                sb.append("<td style=\"padding:7px 10px;background:#DCFCE7;font-weight:600;\">${escapeHtml(subj.name)}</td>")
                sb.append("<td style=\"padding:7px 6px;text-align:center;\">${escapeHtml(subj.mid1.ifBlank { "—" })}</td>")
                sb.append("<td style=\"padding:7px 6px;text-align:center;\">${escapeHtml(subj.mid2.ifBlank { "—" })}</td>")
                sb.append("<td style=\"padding:7px 6px;text-align:center;\">${escapeHtml(subj.mid3.ifBlank { "—" })}</td>")
                sb.append(
                    "<td style=\"padding:7px 6px;text-align:center;color:#047857;font-weight:600;\">" +
                        "${formatNumberClean(best2.sum)} (${formatNumberClean(best2.average)})</td>"
                )
                sb.append("<td style=\"padding:7px 6px;text-align:center;\">${escapeHtml(subj.semMarks.ifBlank { "—" })}</td>")
                sb.append("<td style=\"padding:7px 8px;text-align:center;font-weight:700;\">${escapeHtml(subj.grade.ifBlank { "—" })}</td>")
                sb.append("</tr>")
            }
            sem.labSubjects.forEach { lab ->
                sb.append("<tr style=\"border-bottom:1px solid #F1F5F9;\">")
                sb.append("<td style=\"padding:7px 10px;background:#EEF2FF;font-weight:600;\">${escapeHtml(lab.name)} (Lab)</td>")
                sb.append("<td style=\"padding:7px 6px;text-align:center;color:#94A3B8;\">—</td>")
                sb.append("<td style=\"padding:7px 6px;text-align:center;color:#94A3B8;\">—</td>")
                sb.append("<td style=\"padding:7px 6px;text-align:center;color:#94A3B8;\">—</td>")
                sb.append("<td style=\"padding:7px 6px;text-align:center;color:#94A3B8;\">—</td>")
                sb.append("<td style=\"padding:7px 6px;text-align:center;color:#94A3B8;\">—</td>")
                sb.append("<td style=\"padding:7px 8px;text-align:center;font-weight:700;\">${escapeHtml(lab.grade.ifBlank { "—" })}</td>")
                sb.append("</tr>")
            }
        }
        sb.append("</tbody></table></div>")
    }

    private fun escapeHtml(raw: String): String {
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}
