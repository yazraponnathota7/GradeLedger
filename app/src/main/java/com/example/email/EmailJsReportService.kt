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

    fun resolveConfig(): EmailJsConfig {
        return EmailJsConfig(
            serviceId = DEFAULT_SERVICE_ID.trim(),
            templateId = DEFAULT_TEMPLATE_ID.trim(),
            publicKey = DEFAULT_PUBLIC_KEY.trim()
        )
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

        val payloadMap = linkedMapOf<String, Any?>(
            "service_id" to config.serviceId,
            "template_id" to config.templateId,
            "user_id" to config.publicKey,
            "template_params" to linkedMapOf<String, Any?>(
                "to_email" to report.toEmail,
                "student_name" to report.studentName.ifBlank { "Student" },
                "student_id" to report.studentId.ifBlank { "—" },
                "student_branch" to report.studentBranch.ifBlank { "—" },
                "report_subject" to report.reportSubject,
                "report_html" to report.reportHtml
            )
        )
        val payloadJson = SimpleJson.stringify(payloadMap, indent = 0)

        var conn: HttpURLConnection? = null
        try {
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
            if (status in 200..299) {
                EmailSendResult.Success
            } else {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader()?.readText()
                }.getOrNull().orEmpty()
                val msg = if (errBody.isNotBlank()) {
                    "EmailJS HTTP $status: ${errBody.take(140)}"
                } else {
                    "EmailJS returned HTTP $status"
                }
                EmailSendResult.ApiFailure(msg)
            }
        } catch (e: IOException) {
            EmailSendResult.NetworkFailure(e.message ?: "No network connection")
        } catch (e: Exception) {
            EmailSendResult.ApiFailure(e.message ?: "Failed to send email")
        } finally {
            conn?.disconnect()
        }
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
