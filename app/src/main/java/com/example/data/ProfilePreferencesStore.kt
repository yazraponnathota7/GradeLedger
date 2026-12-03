package com.example.data

import android.content.Context
import android.content.SharedPreferences

class ProfilePreferencesStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadProfile(): StudentProfile {
        return StudentProfile(
            name = prefs.getString(KEY_NAME, "") ?: "",
            studentId = prefs.getString(KEY_STUDENT_ID, "") ?: "",
            branch = prefs.getString(KEY_BRANCH, "") ?: "",
            email = prefs.getString(KEY_EMAIL, "") ?: "",
            autoSendEnabled = prefs.getBoolean(KEY_AUTO_SEND, false),
            emailJsServiceId = prefs.getString(KEY_SERVICE_ID, "") ?: "",
            emailJsTemplateId = prefs.getString(KEY_TEMPLATE_ID, "") ?: "",
            emailJsPublicKey = prefs.getString(KEY_PUBLIC_KEY, "") ?: ""
        )
    }

    fun saveProfile(profile: StudentProfile) {
        prefs.edit()
            .putString(KEY_NAME, profile.name.trim())
            .putString(KEY_STUDENT_ID, profile.studentId.trim())
            .putString(KEY_BRANCH, profile.branch.trim())
            .putString(KEY_EMAIL, profile.email.trim())
            .putBoolean(KEY_AUTO_SEND, profile.autoSendEnabled)
            .putString(KEY_SERVICE_ID, profile.emailJsServiceId.trim())
            .putString(KEY_TEMPLATE_ID, profile.emailJsTemplateId.trim())
            .putString(KEY_PUBLIC_KEY, profile.emailJsPublicKey.trim())
            .apply()
    }

    fun loadOutboxQueue(): List<QueuedEmailReport> {
        val raw = prefs.getString(KEY_EMAIL_OUTBOX_QUEUE, null) ?: return emptyList()
        return decodeOutboxQueue(raw)
    }

    fun saveOutboxQueue(queue: List<QueuedEmailReport>) {
        prefs.edit()
            .putString(KEY_EMAIL_OUTBOX_QUEUE, encodeOutboxQueue(queue))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "grade_ledger_profile_prefs"
        private const val KEY_NAME = "student_name"
        private const val KEY_STUDENT_ID = "student_id"
        private const val KEY_BRANCH = "student_branch"
        private const val KEY_EMAIL = "student_email"
        private const val KEY_AUTO_SEND = "auto_send_email_report"
        private const val KEY_SERVICE_ID = "emailjs_service_id"
        private const val KEY_TEMPLATE_ID = "emailjs_template_id"
        private const val KEY_PUBLIC_KEY = "emailjs_public_key"
        const val KEY_EMAIL_OUTBOX_QUEUE = "email_outbox_queue"

        internal fun encodeOutboxQueue(queue: List<QueuedEmailReport>): String {
            val rows = queue.map { item ->
                linkedMapOf<String, Any?>(
                    "id" to item.id,
                    "toEmail" to item.toEmail,
                    "studentName" to item.studentName,
                    "studentId" to item.studentId,
                    "studentBranch" to item.studentBranch,
                    "reportSubject" to item.reportSubject,
                    "reportHtml" to item.reportHtml,
                    "triggerLabel" to item.triggerLabel,
                    "createdAtMillis" to item.createdAtMillis,
                    "lastError" to item.lastError,
                    "pdfAttachment" to item.pdfAttachment,
                    "excelAttachment" to item.excelAttachment
                )
            }
            return SimpleJson.stringify(rows, indent = 0)
        }

        internal fun decodeOutboxQueue(raw: String): List<QueuedEmailReport> {
            return runCatching {
                val parsed = SimpleJson.parse(raw) as? List<*> ?: return emptyList()
                parsed.mapNotNull { entry ->
                    val map = entry as? Map<*, *> ?: return@mapNotNull null
                    val id = map["id"] as? String ?: return@mapNotNull null
                    val toEmail = map["toEmail"] as? String ?: return@mapNotNull null
                    QueuedEmailReport(
                        id = id,
                        toEmail = toEmail,
                        studentName = map["studentName"] as? String ?: "",
                        studentId = map["studentId"] as? String ?: "",
                        studentBranch = map["studentBranch"] as? String ?: "",
                        reportSubject = map["reportSubject"] as? String ?: "GradeLedger Academic Report",
                        reportHtml = map["reportHtml"] as? String ?: "",
                        triggerLabel = map["triggerLabel"] as? String ?: "Queued Report",
                        createdAtMillis = (map["createdAtMillis"] as? Number)?.toLong() ?: 0L,
                        lastError = map["lastError"] as? String,
                        pdfAttachment = map["pdfAttachment"] as? String ?: "",
                        excelAttachment = map["excelAttachment"] as? String ?: ""
                    )
                }
            }.getOrDefault(emptyList())
        }
    }
}
