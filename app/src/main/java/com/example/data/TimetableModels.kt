package com.example.data

import java.util.Calendar
import java.util.Locale

val TIMETABLE_DAYS: List<String> = listOf(
    "MONDAY",
    "TUESDAY",
    "WEDNESDAY",
    "THURSDAY",
    "FRIDAY",
    "SATURDAY"
)

val REMINDER_MINUTE_OPTIONS: List<Int> = listOf(5, 10, 15, 20)

/**
 * Strictly minimal period representation — ONLY these 4 fields per period.
 */
data class TimetablePeriod(
    val subject: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val customReminderMinutes: Int? = null
)

data class TimetableSettings(
    val globalReminderMinutes: Int? = null
)

data class NowAndNextStatus(
    val nowTitle: String,
    val nowSubtitle: String,
    val isCurrentlyInClass: Boolean,
    val nextTitle: String,
    val nextSubtitle: String,
    val hasUpcomingClass: Boolean
)

data class TimetableTimeSlot(
    val startTime: String,
    val endTime: String
) {
    val label: String get() = "$startTime - $endTime"
}

object TimetableScheduleHelper {

    private val LEISURE_KEYWORDS = setOf(
        "free",
        "leisure",
        "break",
        "lunch",
        "recess",
        "holiday",
        "off",
        "empty",
        "none",
        "nil",
        "-"
    )

    private val TIME_REGEX = Regex("""^(\d{1,2}):(\d{2})$""")

    fun isLeisurePeriod(subject: String): Boolean {
        val cleaned = subject.trim().lowercase(Locale.US)
        if (cleaned.isEmpty()) return true
        if (cleaned in LEISURE_KEYWORDS) return true
        return cleaned.contains("free period") ||
            cleaned.contains("leisure") ||
            cleaned.contains("lunch break") ||
            cleaned.contains("tea break") ||
            cleaned.contains("short break") ||
            cleaned == "break" ||
            cleaned == "free"
    }

    /**
     * Priority rule:
     * 1. If individual customReminderMinutes is set (> 0), use it (even on leisure cells).
     * 2. Else if leisure/free/break/empty, exclude from Global Reminder (null).
     * 3. Else fall back to globalReminderMinutes (> 0).
     */
    fun effectiveReminderMinutes(
        period: TimetablePeriod,
        settings: TimetableSettings
    ): Int? {
        val custom = period.customReminderMinutes
        if (custom != null && custom > 0) return custom
        if (isLeisurePeriod(period.subject)) return null
        return settings.globalReminderMinutes?.takeIf { it > 0 }
    }

    fun dayKeyFromCalendarDay(calendarDayOfWeek: Int): String? = when (calendarDayOfWeek) {
        Calendar.MONDAY -> "MONDAY"
        Calendar.TUESDAY -> "TUESDAY"
        Calendar.WEDNESDAY -> "WEDNESDAY"
        Calendar.THURSDAY -> "THURSDAY"
        Calendar.FRIDAY -> "FRIDAY"
        Calendar.SATURDAY -> "SATURDAY"
        else -> null
    }

    fun calendarDayFromDayKey(dayKey: String): Int? = when (dayKey.uppercase(Locale.US)) {
        "MONDAY" -> Calendar.MONDAY
        "TUESDAY" -> Calendar.TUESDAY
        "WEDNESDAY" -> Calendar.WEDNESDAY
        "THURSDAY" -> Calendar.THURSDAY
        "FRIDAY" -> Calendar.FRIDAY
        "SATURDAY" -> Calendar.SATURDAY
        else -> null
    }

    fun shortDayLabel(dayKey: String): String = when (dayKey.uppercase(Locale.US)) {
        "MONDAY" -> "MON"
        "TUESDAY" -> "TUE"
        "WEDNESDAY" -> "WED"
        "THURSDAY" -> "THU"
        "FRIDAY" -> "FRI"
        "SATURDAY" -> "SAT"
        else -> dayKey.take(3).uppercase(Locale.US)
    }

    fun timeToMinutes(hhmm: String): Int? {
        val match = TIME_REGEX.matchEntire(hhmm.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    fun normalizeTime(raw: String): String? {
        val trimmed = raw.trim()
        val match = TIME_REGEX.matchEntire(trimmed) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    fun sortedPeriods(periods: List<TimetablePeriod>): List<TimetablePeriod> {
        return periods.sortedWith(
            compareBy(
                { timeToMinutes(it.startTime) ?: Int.MAX_VALUE },
                { timeToMinutes(it.endTime) ?: Int.MAX_VALUE }
            )
        )
    }

    fun uniqueTimeSlots(timetable: Map<String, List<TimetablePeriod>>): List<TimetableTimeSlot> {
        val seen = linkedSetOf<TimetableTimeSlot>()
        TIMETABLE_DAYS.forEach { day ->
            timetable[day].orEmpty().forEach { p ->
                if (p.startTime.isNotBlank() && p.endTime.isNotBlank()) {
                    seen.add(TimetableTimeSlot(p.startTime, p.endTime))
                }
            }
        }
        return seen.sortedWith(
            compareBy(
                { timeToMinutes(it.startTime) ?: Int.MAX_VALUE },
                { timeToMinutes(it.endTime) ?: Int.MAX_VALUE }
            )
        )
    }

    fun emptyTimetable(): Map<String, List<TimetablePeriod>> {
        val map = linkedMapOf<String, List<TimetablePeriod>>()
        TIMETABLE_DAYS.forEach { day -> map[day] = emptyList() }
        return map
    }

    fun normalizeTimetable(
        raw: Map<String, List<TimetablePeriod>>
    ): Map<String, List<TimetablePeriod>> {
        val normalized = linkedMapOf<String, List<TimetablePeriod>>()
        TIMETABLE_DAYS.forEach { day ->
            val cleaned = raw[day].orEmpty()
                .mapNotNull { period ->
                    val start = normalizeTime(period.startTime) ?: return@mapNotNull null
                    val end = normalizeTime(period.endTime) ?: return@mapNotNull null
                    val subj = period.subject.trim().take(80).ifEmpty { "Free" }
                    val custom = period.customReminderMinutes?.takeIf { it in 1..180 }
                    TimetablePeriod(
                        subject = subj,
                        startTime = start,
                        endTime = end,
                        customReminderMinutes = custom
                    )
                }
            normalized[day] = sortedPeriods(cleaned)
        }
        return normalized
    }

    fun computeNowAndNext(
        timetable: Map<String, List<TimetablePeriod>>,
        nowMillis: Long = System.currentTimeMillis()
    ): NowAndNextStatus {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dayKey = dayKeyFromCalendarDay(cal.get(Calendar.DAY_OF_WEEK))
        if (dayKey == null) {
            return NowAndNextStatus(
                nowTitle = "Free / Leisure Period",
                nowSubtitle = "Sunday schedule",
                isCurrentlyInClass = false,
                nextTitle = "No more classes today",
                nextSubtitle = "Weekend",
                hasUpcomingClass = false
            )
        }

        val todayPeriods = sortedPeriods(timetable[dayKey].orEmpty())
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val currentPeriod = todayPeriods.firstOrNull { period ->
            val start = timeToMinutes(period.startTime) ?: return@firstOrNull false
            val end = timeToMinutes(period.endTime) ?: return@firstOrNull false
            nowMinutes in start until end
        }

        val upcomingClass = todayPeriods.firstOrNull { period ->
            val start = timeToMinutes(period.startTime) ?: return@firstOrNull false
            start > nowMinutes && !isLeisurePeriod(period.subject)
        }

        val (nowTitle, nowSubtitle, inClass) = when {
            currentPeriod != null && !isLeisurePeriod(currentPeriod.subject) -> {
                val end = timeToMinutes(currentPeriod.endTime) ?: nowMinutes
                val remaining = (end - nowMinutes).coerceAtLeast(1)
                Triple(currentPeriod.subject, "${remaining}m left", true)
            }
            else -> {
                Triple("Free / Leisure Period", "", false)
            }
        }

        val (nextTitle, nextSubtitle, hasNext) = if (upcomingClass != null) {
            Triple(upcomingClass.subject, upcomingClass.startTime, true)
        } else {
            Triple("No more classes today", "", false)
        }

        return NowAndNextStatus(
            nowTitle = nowTitle,
            nowSubtitle = nowSubtitle,
            isCurrentlyInClass = inClass,
            nextTitle = nextTitle,
            nextSubtitle = nextSubtitle,
            hasUpcomingClass = hasNext
        )
    }

    fun hasAnyPeriods(timetable: Map<String, List<TimetablePeriod>>): Boolean {
        return TIMETABLE_DAYS.any { day -> timetable[day].orEmpty().isNotEmpty() }
    }
}
