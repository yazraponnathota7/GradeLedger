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

data class GridCellEntry(
    val slotStartIndex: Int,
    val rowSpan: Int,
    val periodIndex: Int,
    val period: TimetablePeriod,
    val isVirtualPlaceholder: Boolean
)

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

    private val BREAK_WORD_REGEX = Regex("""\b(lunch|break|recess)\b""")
    private val TIME_REGEX = Regex("""^(\d{1,2}):(\d{2})$""")

    fun isBreakPeriod(subject: String): Boolean {
        val cleaned = subject.trim().lowercase(Locale.US)
        if (cleaned.isEmpty()) return false
        return cleaned == "lunch" ||
            cleaned == "break" ||
            cleaned == "recess" ||
            cleaned.contains("lunch break") ||
            cleaned.contains("tea break") ||
            cleaned.contains("short break") ||
            BREAK_WORD_REGEX.containsMatchIn(cleaned)
    }

    fun isLeisurePeriod(subject: String): Boolean {
        val cleaned = subject.trim().lowercase(Locale.US)
        if (cleaned.isEmpty()) return true
        if (cleaned in LEISURE_KEYWORDS) return true
        return cleaned.contains("free period") ||
            cleaned.contains("leisure") ||
            isBreakPeriod(cleaned) ||
            cleaned == "free"
    }

    /**
     * Priority rule:
     * 1. If individual customReminderMinutes is set (> 0), use it (even on leisure/break cells).
     * 2. Else if leisure/free/break/lunch/empty, exclude from Global Reminder (null).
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

    /**
     * Ensures a multi-hour lab fires only ONE notification before it starts, even if
     * stored as consecutive split slots with the same subject name.
     * Explicit individual overrides (customReminderMinutes != null) always fire.
     */
    fun shouldSchedulePeriodAlarm(
        sortedDayPeriods: List<TimetablePeriod>,
        periodIndex: Int
    ): Boolean {
        val period = sortedDayPeriods.getOrNull(periodIndex) ?: return false
        if (period.customReminderMinutes != null && period.customReminderMinutes > 0) {
            return true
        }
        val startMin = timeToMinutes(period.startTime) ?: return true
        val prev = sortedDayPeriods.getOrNull(periodIndex - 1) ?: return true
        val prevStartMin = timeToMinutes(prev.startTime) ?: return true
        val prevEndMin = timeToMinutes(prev.endTime) ?: return true
        val sameSubject = !isLeisurePeriod(period.subject) &&
            prev.subject.trim().equals(period.subject.trim(), ignoreCase = true)
        if (!sameSubject) return true
        // Skip duplicate start times or contiguous continuation blocks of the same subject.
        return !(startMin == prevStartMin || startMin == prevEndMin || startMin in prevStartMin until prevEndMin)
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

    fun minutesToTime(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
        return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
    }

    fun normalizeTime(raw: String): String? {
        val trimmed = raw.trim()
        val match = TIME_REGEX.matchEntire(trimmed) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    fun formatDurationLabel(startTime: String, endTime: String): String? {
        val start = timeToMinutes(startTime) ?: return null
        val end = timeToMinutes(endTime) ?: return null
        val diff = end - start
        if (diff <= 0) return null
        val hours = diff / 60
        val mins = diff % 60
        return when {
            hours > 0 && mins == 0 -> "${hours}h"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }

    fun sortedPeriods(periods: List<TimetablePeriod>): List<TimetablePeriod> {
        return periods.sortedWith(
            compareBy(
                { timeToMinutes(it.startTime) ?: Int.MAX_VALUE },
                { timeToMinutes(it.endTime) ?: Int.MAX_VALUE }
            )
        )
    }

    /**
     * Builds the single deduplicated, chronologically sorted list of standard atomic time slots.
     * Composite spanning intervals (e.g. a 13:30-16:30 lab or rogue 13:30-15:30 block) are
     * excluded whenever shorter standard slots exist inside them, preventing duplicate or
     * overlapping rows in the weekly grid.
     */
    fun uniqueTimeSlots(timetable: Map<String, List<TimetablePeriod>>): List<TimetableTimeSlot> {
        data class Interval(val start: Int, val end: Int) {
            val duration: Int get() = end - start
        }

        val allIntervals = linkedSetOf<Interval>()
        TIMETABLE_DAYS.forEach { day ->
            timetable[day].orEmpty().forEach { p ->
                val s = timeToMinutes(p.startTime) ?: return@forEach
                val e = timeToMinutes(p.endTime) ?: return@forEach
                if (s < e) {
                    allIntervals.add(Interval(s, e))
                }
            }
        }
        if (allIntervals.isEmpty()) return emptyList()

        val sortedAll = allIntervals.sortedWith(compareBy({ it.start }, { it.duration }))
        val baseSlots = mutableListOf<Interval>()
        val compositeSlots = mutableListOf<Interval>()

        sortedAll.forEach { candidate ->
            val containsShorter = sortedAll.any { other ->
                other != candidate && other.start >= candidate.start && other.end <= candidate.end
            }
            if (containsShorter) {
                compositeSlots.add(candidate)
            } else {
                baseSlots.add(candidate)
            }
        }

        // Add any uncovered residual tails from composite intervals (rare case where a lab
        // extends beyond the last explicitly listed single-hour period on other days).
        compositeSlots.forEach { comp ->
            val overlappingBase = baseSlots
                .filter { it.start < comp.end && it.end > comp.start }
                .sortedBy { it.start }
            var cursor = comp.start
            overlappingBase.forEach { base ->
                if (base.start > cursor) {
                    baseSlots.add(Interval(cursor, base.start))
                }
                if (base.end > cursor) {
                    cursor = base.end
                }
            }
            if (cursor < comp.end) {
                baseSlots.add(Interval(cursor, comp.end))
            }
        }

        return baseSlots
            .distinct()
            .sortedWith(compareBy({ it.start }, { it.end }))
            .map { TimetableTimeSlot(minutesToTime(it.start), minutesToTime(it.end)) }
    }

    /**
     * Resolves a single day column into non-overlapping visual cells aligned strictly
     * against the master [timeSlots]. Spanning multi-hour periods receive rowSpan > 1;
     * uncovered slots receive tappable virtual "Free" placeholders so NO cell is dead.
     */
    fun resolveGridCells(
        dayPeriods: List<TimetablePeriod>,
        timeSlots: List<TimetableTimeSlot>
    ): List<GridCellEntry> {
        if (timeSlots.isEmpty()) return emptyList()
        val cells = mutableListOf<GridCellEntry>()
        val consumedPeriodIndices = mutableSetOf<Int>()
        var rowIdx = 0

        while (rowIdx < timeSlots.size) {
            val slot = timeSlots[rowIdx]
            val slotStart = timeToMinutes(slot.startTime)
            val slotEnd = timeToMinutes(slot.endTime)

            val matchIndex = if (slotStart != null && slotEnd != null) {
                dayPeriods.indices.firstOrNull { idx ->
                    if (idx in consumedPeriodIndices) return@firstOrNull false
                    val p = dayPeriods[idx]
                    val pStart = timeToMinutes(p.startTime) ?: return@firstOrNull false
                    val pEnd = timeToMinutes(p.endTime) ?: return@firstOrNull false
                    pStart <= slotStart && pEnd > slotStart
                } ?: -1
            } else {
                -1
            }

            if (matchIndex >= 0) {
                val period = dayPeriods[matchIndex]
                consumedPeriodIndices.add(matchIndex)
                val pEnd = timeToMinutes(period.endTime) ?: (slotEnd ?: 0)
                var span = 1
                while (rowIdx + span < timeSlots.size) {
                    val nextSlotStart = timeToMinutes(timeSlots[rowIdx + span].startTime) ?: break
                    if (nextSlotStart < pEnd) {
                        span++
                    } else {
                        break
                    }
                }
                cells.add(
                    GridCellEntry(
                        slotStartIndex = rowIdx,
                        rowSpan = span,
                        periodIndex = matchIndex,
                        period = period,
                        isVirtualPlaceholder = false
                    )
                )
                rowIdx += span
            } else {
                cells.add(
                    GridCellEntry(
                        slotStartIndex = rowIdx,
                        rowSpan = 1,
                        periodIndex = -1,
                        period = TimetablePeriod(
                            subject = "Free",
                            startTime = slot.startTime,
                            endTime = slot.endTime,
                            customReminderMinutes = null
                        ),
                        isVirtualPlaceholder = true
                    )
                )
                rowIdx += 1
            }
        }
        return cells
    }

    /**
     * Deduplicates exact duplicate slots and resolves overlaps within a single day.
     * When [mergeContiguousSameSubject] is true (fresh AI import), consecutive identical
     * non-leisure lab/class entries are merged into one spanning block so multi-hour labs
     * occupy a single continuous record and trigger only one reminder.
     */
    fun deduplicateAndMergeDay(
        periods: List<TimetablePeriod>,
        mergeContiguousSameSubject: Boolean
    ): List<TimetablePeriod> {
        val valid = sortedPeriods(
            periods.mapNotNull { p ->
                val s = normalizeTime(p.startTime) ?: return@mapNotNull null
                val e = normalizeTime(p.endTime) ?: return@mapNotNull null
                val sMin = timeToMinutes(s) ?: return@mapNotNull null
                val eMin = timeToMinutes(e) ?: return@mapNotNull null
                if (sMin >= eMin) return@mapNotNull null
                TimetablePeriod(
                    subject = p.subject.trim().take(80).ifEmpty { "Free" },
                    startTime = s,
                    endTime = e,
                    customReminderMinutes = p.customReminderMinutes?.takeIf { it in 1..180 }
                )
            }
        )
        if (valid.isEmpty()) return emptyList()

        // Step 1: Drop exact duplicates (keeping customReminderMinutes if present).
        val dedupedExact = mutableListOf<TimetablePeriod>()
        valid.forEach { current ->
            val existingIdx = dedupedExact.indexOfFirst {
                it.startTime == current.startTime &&
                    it.endTime == current.endTime &&
                    it.subject.equals(current.subject, ignoreCase = true)
            }
            if (existingIdx >= 0) {
                val existing = dedupedExact[existingIdx]
                if (existing.customReminderMinutes == null && current.customReminderMinutes != null) {
                    dedupedExact[existingIdx] = existing.copy(customReminderMinutes = current.customReminderMinutes)
                }
            } else {
                dedupedExact.add(current)
            }
        }

        // Step 2: Remove "Free"/empty entries overlapped by a real class or break, and collapse
        // overlapping narrower entries of the same subject into the wider spanning entry.
        val resolved = mutableListOf<TimetablePeriod>()
        dedupedExact.forEach { current ->
            val cStart = timeToMinutes(current.startTime) ?: return@forEach
            val cEnd = timeToMinutes(current.endTime) ?: return@forEach
            val currentIsFreeOnly = current.subject.trim().equals("Free", ignoreCase = true)

            val overlappingReal = resolved.any { other ->
                val oStart = timeToMinutes(other.startTime) ?: return@any false
                val oEnd = timeToMinutes(other.endTime) ?: return@any false
                val overlaps = cStart < oEnd && oStart < cEnd
                overlaps && !other.subject.trim().equals("Free", ignoreCase = true)
            }
            if (currentIsFreeOnly && overlappingReal) {
                return@forEach
            }

            if (!currentIsFreeOnly) {
                resolved.removeAll { other ->
                    val oStart = timeToMinutes(other.startTime) ?: return@removeAll false
                    val oEnd = timeToMinutes(other.endTime) ?: return@removeAll false
                    val overlaps = cStart < oEnd && oStart < cEnd
                    overlaps && other.subject.trim().equals("Free", ignoreCase = true)
                }
            }

            if (mergeContiguousSameSubject && !isLeisurePeriod(current.subject)) {
                val sameSubjectIdx = resolved.indexOfFirst { other ->
                    if (!other.subject.trim().equals(current.subject.trim(), ignoreCase = true)) {
                        return@indexOfFirst false
                    }
                    val oStart = timeToMinutes(other.startTime) ?: return@indexOfFirst false
                    val oEnd = timeToMinutes(other.endTime) ?: return@indexOfFirst false
                    // Overlapping or directly contiguous
                    cStart <= oEnd && oStart <= cEnd
                }
                if (sameSubjectIdx >= 0) {
                    val other = resolved[sameSubjectIdx]
                    val oStart = timeToMinutes(other.startTime) ?: cStart
                    val oEnd = timeToMinutes(other.endTime) ?: cEnd
                    resolved[sameSubjectIdx] = other.copy(
                        startTime = minutesToTime(minOf(oStart, cStart)),
                        endTime = minutesToTime(maxOf(oEnd, cEnd)),
                        customReminderMinutes = other.customReminderMinutes ?: current.customReminderMinutes
                    )
                    return@forEach
                }
            }

            resolved.add(current)
        }

        return sortedPeriods(resolved)
    }

    /**
     * Ensures every master standard time slot is represented on every day (MONDAY..SATURDAY):
     * - Automatically propagates vertical spanning break columns (e.g. Lunch Break 12:40-13:30)
     *   to any day missing that break slot.
     * - Fills every remaining uncovered slot (including blank Saturday cells) with "Free".
     */
    fun fillMissingGridCells(
        timetable: Map<String, List<TimetablePeriod>>
    ): Map<String, List<TimetablePeriod>> {
        val masterSlots = uniqueTimeSlots(timetable)
        if (masterSlots.isEmpty() || masterSlots.size > 24) {
            return timetable
        }

        // Detect common break slots (e.g. Lunch Break spanning vertically across days).
        val verticalBreaksBySlot = mutableMapOf<TimetableTimeSlot, String>()
        val activeDayCount = TIMETABLE_DAYS.count { day -> timetable[day].orEmpty().isNotEmpty() }
        masterSlots.forEach { slot ->
            val breakLabels = TIMETABLE_DAYS.mapNotNull { day ->
                timetable[day].orEmpty().firstOrNull { p ->
                    p.startTime == slot.startTime &&
                        p.endTime == slot.endTime &&
                        isBreakPeriod(p.subject)
                }?.subject?.trim()
            }
            if (breakLabels.isNotEmpty() && (breakLabels.size >= 2 || activeDayCount == 1)) {
                val canonicalLabel = breakLabels
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: "Lunch Break"
                verticalBreaksBySlot[slot] = canonicalLabel
            }
        }

        val filled = linkedMapOf<String, List<TimetablePeriod>>()
        TIMETABLE_DAYS.forEach { day ->
            val existing = timetable[day].orEmpty().toMutableList()
            masterSlots.forEach { slot ->
                val sStart = timeToMinutes(slot.startTime) ?: return@forEach
                val sEnd = timeToMinutes(slot.endTime) ?: return@forEach
                val isCovered = existing.any { p ->
                    val pStart = timeToMinutes(p.startTime) ?: return@any false
                    val pEnd = timeToMinutes(p.endTime) ?: return@any false
                    pStart < sEnd && sStart < pEnd
                }
                if (!isCovered) {
                    val subject = verticalBreaksBySlot[slot] ?: "Free"
                    existing.add(
                        TimetablePeriod(
                            subject = subject,
                            startTime = slot.startTime,
                            endTime = slot.endTime,
                            customReminderMinutes = null
                        )
                    )
                }
            }
            filled[day] = sortedPeriods(existing)
        }
        return filled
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
            normalized[day] = deduplicateAndMergeDay(
                periods = raw[day].orEmpty(),
                mergeContiguousSameSubject = false
            )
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
