package com.example.data

import android.content.Context
import android.content.SharedPreferences

class ProfilePreferencesStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadProfile(): StudentProfile {
        return runCatching {
            StudentProfile(
                name = prefs.getString(KEY_NAME, "") ?: "",
                studentId = prefs.getString(KEY_STUDENT_ID, "") ?: "",
                branch = prefs.getString(KEY_BRANCH, "") ?: "",
                email = prefs.getString(KEY_EMAIL, "") ?: "",
                autoSendEnabled = prefs.getBoolean(KEY_AUTO_SEND, false),
                emailJsServiceId = prefs.getString(KEY_SERVICE_ID, "") ?: "",
                emailJsTemplateId = prefs.getString(KEY_TEMPLATE_ID, "") ?: "",
                emailJsPublicKey = prefs.getString(KEY_PUBLIC_KEY, "") ?: ""
            )
        }.getOrDefault(StudentProfile())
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
        return runCatching {
            val raw = prefs.getString(KEY_EMAIL_OUTBOX_QUEUE, null) ?: return emptyList()
            decodeOutboxQueue(raw)
        }.getOrDefault(emptyList())
    }

    fun saveOutboxQueue(queue: List<QueuedEmailReport>) {
        prefs.edit()
            .putString(KEY_EMAIL_OUTBOX_QUEUE, encodeOutboxQueue(queue))
            .apply()
    }

    fun loadScheduledEmailTask(): ScheduledEmailTask? {
        return runCatching {
            val raw = prefs.getString(KEY_SCHEDULED_EMAIL_TASK, null) ?: return null
            decodeScheduledEmailTask(raw)
        }.getOrNull()
    }

    fun saveScheduledEmailTask(task: ScheduledEmailTask?) {
        val editor = prefs.edit()
        if (task == null) {
            editor.remove(KEY_SCHEDULED_EMAIL_TASK)
        } else {
            editor.putString(KEY_SCHEDULED_EMAIL_TASK, encodeScheduledEmailTask(task))
        }
        editor.apply()
    }

    fun loadSentSgpaSignatures(): List<String> {
        return runCatching {
            val raw = prefs.getString(KEY_SENT_SGPA_SIGNATURES, null) ?: return emptyList()
            decodeSentSgpaSignatures(raw)
        }.getOrDefault(emptyList())
    }

    fun saveSentSgpaSignatures(signatures: List<String>) {
        prefs.edit()
            .putString(KEY_SENT_SGPA_SIGNATURES, encodeSentSgpaSignatures(signatures))
            .apply()
    }

    fun loadCalculatorInputs(): Map<Long, CalculatorSubjectInput> {
        return runCatching {
            val raw = prefs.getString(KEY_CALCULATOR_INPUTS, null) ?: return emptyMap()
            decodeCalculatorInputs(raw)
        }.getOrDefault(emptyMap())
    }

    fun saveCalculatorInputs(inputs: Map<Long, CalculatorSubjectInput>) {
        prefs.edit()
            .putString(KEY_CALCULATOR_INPUTS, encodeCalculatorInputs(inputs))
            .apply()
    }

    fun loadTimetable(): Map<String, List<TimetablePeriod>> {
        return runCatching {
            val raw = prefs.getString(KEY_TIMETABLE, null) ?: return emptyMap()
            decodeTimetable(raw)
        }.getOrDefault(emptyMap())
    }

    fun saveTimetable(timetable: Map<String, List<TimetablePeriod>>) {
        prefs.edit()
            .putString(KEY_TIMETABLE, encodeTimetable(TimetableScheduleHelper.normalizeTimetable(timetable)))
            .apply()
    }

    fun loadTimetableSettings(): TimetableSettings {
        return runCatching {
            val minutes = prefs.getInt(KEY_TIMETABLE_GLOBAL_MINUTES, -1)
            TimetableSettings(globalReminderMinutes = minutes.takeIf { it > 0 })
        }.getOrDefault(TimetableSettings())
    }

    fun saveTimetableSettings(settings: TimetableSettings) {
        prefs.edit()
            .putInt(KEY_TIMETABLE_GLOBAL_MINUTES, settings.globalReminderMinutes?.takeIf { it > 0 } ?: 0)
            .apply()
    }

    fun isLocalMigrationConsumed(): Boolean {
        return runCatching {
            prefs.getBoolean(KEY_MIGRATION_CONSUMED, false)
        }.getOrDefault(false)
    }

    fun setLocalMigrationConsumed(consumed: Boolean) {
        prefs.edit()
            .putBoolean(KEY_MIGRATION_CONSUMED, consumed)
            .apply()
    }

    fun clearUserSessionData() {
        prefs.edit()
            .remove(KEY_NAME)
            .remove(KEY_STUDENT_ID)
            .remove(KEY_BRANCH)
            .remove(KEY_EMAIL)
            .remove(KEY_AUTO_SEND)
            .remove(KEY_SERVICE_ID)
            .remove(KEY_TEMPLATE_ID)
            .remove(KEY_PUBLIC_KEY)
            .remove(KEY_EMAIL_OUTBOX_QUEUE)
            .remove(KEY_SCHEDULED_EMAIL_TASK)
            .remove(KEY_SENT_SGPA_SIGNATURES)
            .remove(KEY_CALCULATOR_INPUTS)
            .remove(KEY_TIMETABLE)
            .remove(KEY_TIMETABLE_GLOBAL_MINUTES)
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
        const val KEY_SCHEDULED_EMAIL_TASK = "scheduled_email_task"
        const val KEY_SENT_SGPA_SIGNATURES = "sent_sgpa_signatures"
        const val KEY_CALCULATOR_INPUTS = "calculator_subject_inputs"
        const val KEY_MIGRATION_CONSUMED = "local_cloud_migration_consumed"
        const val KEY_TIMETABLE = "live_timetable_schedule"
        const val KEY_TIMETABLE_GLOBAL_MINUTES = "live_timetable_global_reminder_minutes"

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

        internal fun encodeScheduledEmailTask(task: ScheduledEmailTask): String {
            return SimpleJson.stringify(
                linkedMapOf<String, Any?>(
                    "yearId" to task.yearId,
                    "yearTitle" to task.yearTitle,
                    "sgpaSignature" to task.sgpaSignature,
                    "sendAt" to task.sendAtMillis
                ),
                indent = 0
            )
        }

        internal fun decodeScheduledEmailTask(raw: String): ScheduledEmailTask? {
            return runCatching {
                val map = SimpleJson.parse(raw) as? Map<*, *> ?: return null
                val yearId = (map["yearId"] as? Number)?.toLong() ?: return null
                val yearTitle = (map["yearTitle"] as? String).orEmpty()
                val signature = (map["sgpaSignature"] as? String)?.takeIf { it.isNotBlank() } ?: return null
                val sendAt = (map["sendAt"] as? Number)?.toLong() ?: return null
                ScheduledEmailTask(
                    yearId = yearId,
                    yearTitle = yearTitle,
                    sgpaSignature = signature,
                    sendAtMillis = sendAt
                )
            }.getOrNull()
        }

        internal fun encodeSentSgpaSignatures(signatures: List<String>): String {
            return SimpleJson.stringify(signatures.distinct(), indent = 0)
        }

        internal fun decodeSentSgpaSignatures(raw: String): List<String> {
            return runCatching {
                val list = SimpleJson.parse(raw) as? List<*> ?: return emptyList()
                list.mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }.distinct()
            }.getOrDefault(emptyList())
        }

        internal fun encodeCalculatorInputs(inputs: Map<Long, CalculatorSubjectInput>): String {
            val map = linkedMapOf<String, Any?>()
            inputs.forEach { (subjectId, entry) ->
                if (entry.creditsText.isNotBlank() || entry.grade.isNotBlank()) {
                    map[subjectId.toString()] = linkedMapOf<String, Any?>(
                        "credits" to entry.creditsText,
                        "grade" to entry.grade
                    )
                }
            }
            return SimpleJson.stringify(map, indent = 0)
        }

        internal fun decodeCalculatorInputs(raw: String): Map<Long, CalculatorSubjectInput> {
            return runCatching {
                val parsed = SimpleJson.parse(raw) as? Map<*, *> ?: return emptyMap()
                val result = linkedMapOf<Long, CalculatorSubjectInput>()
                parsed.forEach { (key, value) ->
                    val subjectId = key?.toString()?.toLongOrNull() ?: return@forEach
                    val entryMap = value as? Map<*, *> ?: return@forEach
                    val creditsText = (entryMap["credits"] as? String).orEmpty()
                    val grade = (entryMap["grade"] as? String).orEmpty()
                    if (creditsText.isNotBlank() || grade.isNotBlank()) {
                        result[subjectId] = CalculatorSubjectInput(
                            creditsText = creditsText,
                            grade = grade
                        )
                    }
                }
                result
            }.getOrDefault(emptyMap())
        }

        internal fun encodeTimetable(timetable: Map<String, List<TimetablePeriod>>): String {
            val map = linkedMapOf<String, Any?>()
            TIMETABLE_DAYS.forEach { day ->
                val list = timetable[day].orEmpty().map { period ->
                    val entry = linkedMapOf<String, Any?>(
                        "subject" to period.subject,
                        "startTime" to period.startTime,
                        "endTime" to period.endTime
                    )
                    if (period.customReminderMinutes != null) {
                        entry["customReminderMinutes"] = period.customReminderMinutes
                    }
                    entry
                }
                map[day] = list
            }
            return SimpleJson.stringify(map, indent = 0)
        }

        internal fun decodeTimetable(raw: String): Map<String, List<TimetablePeriod>> {
            return runCatching {
                val parsed = SimpleJson.parse(raw) as? Map<*, *> ?: return emptyMap()
                val result = linkedMapOf<String, List<TimetablePeriod>>()
                TIMETABLE_DAYS.forEach { day ->
                    val rawList = parsed[day] as? List<*> ?: emptyList<Any?>()
                    val periods = rawList.mapNotNull { item ->
                        val m = item as? Map<*, *> ?: return@mapNotNull null
                        val subject = (m["subject"] as? String).orEmpty()
                        val startTime = (m["startTime"] as? String).orEmpty()
                        val endTime = (m["endTime"] as? String).orEmpty()
                        val custom = (m["customReminderMinutes"] as? Number)?.toInt()?.takeIf { it in 1..180 }
                        if (startTime.isNotBlank() && endTime.isNotBlank()) {
                            TimetablePeriod(
                                subject = subject,
                                startTime = startTime,
                                endTime = endTime,
                                customReminderMinutes = custom
                            )
                        } else {
                            null
                        }
                    }
                    result[day] = TimetableScheduleHelper.sortedPeriods(periods)
                }
                result
            }.getOrDefault(emptyMap())
        }
    }
}
