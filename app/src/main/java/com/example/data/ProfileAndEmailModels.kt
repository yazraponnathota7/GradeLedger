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

    fun hasAnyUserFields(): Boolean {
        return name.isNotBlank() ||
            studentId.isNotBlank() ||
            branch.isNotBlank() ||
            email.isNotBlank() ||
            autoSendEnabled
    }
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

data class ScheduledEmailTask(
    val yearId: Long,
    val yearTitle: String,
    val sgpaSignature: String,
    val sendAtMillis: Long
)

object SilentAutoSendPlanner {
    const val TWENTY_FOUR_HOURS_MILLIS = 24L * 60L * 60L * 1000L
    const val SGPA_DEBOUNCE_MILLIS = 3_000L
    const val SCHEDULE_POLL_INTERVAL_MILLIS = 60_000L

    fun computeSgpaSignature(sem1: SemesterEntity, sem2: SemesterEntity): String? {
        val s1 = resolveValidSgpa(sem1) ?: return null
        val s2 = resolveValidSgpa(sem2) ?: return null
        return "${formatGpa(s1)}_${formatGpa(s2)}"
    }

    fun reconcileScheduledTask(
        years: List<AcademicYearWithSemesters>,
        profile: StudentProfile,
        currentTask: ScheduledEmailTask?,
        sentSignatures: List<String>,
        nowMillis: Long,
        preferredYearId: Long? = null
    ): ScheduledEmailTask? {
        if (!profile.autoSendEnabled) return null
        val cleanEmail = profile.email.trim()
        if (cleanEmail.isEmpty() || !cleanEmail.contains("@")) return null

        val orderedCandidates = buildList {
            if (preferredYearId != null) {
                years.firstOrNull { it.year.id == preferredYearId }?.let { add(it) }
            }
            if (currentTask != null && currentTask.yearId != preferredYearId) {
                years.firstOrNull { it.year.id == currentTask.yearId }?.let { add(it) }
            }
            years.asReversed().forEach { ay ->
                if (none { it.year.id == ay.year.id }) add(ay)
            }
        }

        val target = orderedCandidates.firstOrNull { ay ->
            val sig = computeSgpaSignature(ay.sem1.semester, ay.sem2.semester)
            sig != null && sig !in sentSignatures
        } ?: return null

        val newSig = computeSgpaSignature(target.sem1.semester, target.sem2.semester) ?: return null
        if (currentTask != null &&
            currentTask.yearId == target.year.id &&
            currentTask.sgpaSignature == newSig
        ) {
            return currentTask
        }

        return ScheduledEmailTask(
            yearId = target.year.id,
            yearTitle = target.year.title,
            sgpaSignature = newSig,
            sendAtMillis = nowMillis + TWENTY_FOUR_HOURS_MILLIS
        )
    }
}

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
