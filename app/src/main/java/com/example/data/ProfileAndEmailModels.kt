package com.example.data

import java.util.Locale

data class StudentProfile(
    val name: String = "",
    val studentId: String = "",
    val branch: String = "",
    val email: String = "",
    val autoSendEnabled: Boolean = false,
    val emailJsServiceId: String = "",
    val emailJsTemplateId: String = "",
    val emailJsPublicKey: String = ""
) {
    val initials: String
        get() = computeInitials(name)
}

data class QueuedEmailReport(
    val id: String,
    val toEmail: String,
    val studentName: String,
    val studentId: String,
    val studentBranch: String,
    val reportSubject: String,
    val reportHtml: String,
    val triggerLabel: String,
    val createdAtMillis: Long,
    val lastError: String? = null,
    val pdfAttachment: String = "",
    val excelAttachment: String = ""
)

fun computeInitials(name: String): String {
    val parts = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "ST"
        parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
        else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.US)
    }
}
