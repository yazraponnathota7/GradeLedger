package com.example

import com.example.data.TimetablePeriod
import com.example.data.TimetableScheduleHelper
import com.example.data.TimetableSettings
import com.example.reminder.TimetableAiParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TimetableUnitTest {

    @Test
    fun effectiveReminder_respectsIndividualPriorityAndLeisureExclusion() {
        val global15 = TimetableSettings(globalReminderMinutes = 15)

        val normalFallback = TimetablePeriod("Maths", "09:00", "10:00", customReminderMinutes = null)
        assertEquals(15, TimetableScheduleHelper.effectiveReminderMinutes(normalFallback, global15))

        val normalOverride = TimetablePeriod("Maths", "09:00", "10:00", customReminderMinutes = 5)
        assertEquals(5, TimetableScheduleHelper.effectiveReminderMinutes(normalOverride, global15))

        val leisureGlobalExcluded = TimetablePeriod("Free", "10:00", "11:00", customReminderMinutes = null)
        assertNull(TimetableScheduleHelper.effectiveReminderMinutes(leisureGlobalExcluded, global15))

        val breakGlobalExcluded = TimetablePeriod("Lunch Break", "12:00", "13:00", customReminderMinutes = null)
        assertNull(TimetableScheduleHelper.effectiveReminderMinutes(breakGlobalExcluded, global15))

        val emptyGlobalExcluded = TimetablePeriod("", "13:00", "14:00", customReminderMinutes = null)
        assertNull(TimetableScheduleHelper.effectiveReminderMinutes(emptyGlobalExcluded, global15))

        val leisureManualOverride = TimetablePeriod("Leisure", "14:00", "15:00", customReminderMinutes = 10)
        assertEquals(10, TimetableScheduleHelper.effectiveReminderMinutes(leisureManualOverride, global15))

        val globalOff = TimetableSettings(globalReminderMinutes = null)
        assertNull(TimetableScheduleHelper.effectiveReminderMinutes(normalFallback, globalOff))
        assertEquals(20, TimetableScheduleHelper.effectiveReminderMinutes(normalFallback.copy(customReminderMinutes = 20), globalOff))
    }

    @Test
    fun computeNowAndNext_handlesActiveGapAfterClassesAndSunday() {
        val timetable = mapOf(
            "MONDAY" to listOf(
                TimetablePeriod("Maths", "09:00", "10:00"),
                TimetablePeriod("Free", "10:00", "11:00"),
                TimetablePeriod("Physics", "11:00", "12:00")
            )
        )

        fun millisAt(dayOfWeek: Int, hour: Int, minute: Int): Long {
            return Calendar.getInstance().apply {
                set(Calendar.DAY_OF_WEEK, dayOfWeek)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        // During Maths (09:20 -> 40m left, next non-leisure is Physics at 11:00)
        val duringClass = TimetableScheduleHelper.computeNowAndNext(timetable, millisAt(Calendar.MONDAY, 9, 20))
        assertTrue(duringClass.isCurrentlyInClass)
        assertEquals("Maths", duringClass.nowTitle)
        assertEquals("40m left", duringClass.nowSubtitle)
        assertEquals("Physics", duringClass.nextTitle)
        assertEquals("11:00", duringClass.nextSubtitle)

        // During Free slot (10:15)
        val duringFree = TimetableScheduleHelper.computeNowAndNext(timetable, millisAt(Calendar.MONDAY, 10, 15))
        assertFalse(duringFree.isCurrentlyInClass)
        assertEquals("Free / Leisure Period", duringFree.nowTitle)
        assertEquals("Physics", duringFree.nextTitle)
        assertEquals("11:00", duringFree.nextSubtitle)

        // After last class (15:00)
        val afterLast = TimetableScheduleHelper.computeNowAndNext(timetable, millisAt(Calendar.MONDAY, 15, 0))
        assertFalse(afterLast.isCurrentlyInClass)
        assertEquals("Free / Leisure Period", afterLast.nowTitle)
        assertFalse(afterLast.hasUpcomingClass)
        assertEquals("No more classes today", afterLast.nextTitle)

        // Sunday
        val sunday = TimetableScheduleHelper.computeNowAndNext(timetable, millisAt(Calendar.SUNDAY, 10, 0))
        assertFalse(sunday.isCurrentlyInClass)
        assertEquals("Free / Leisure Period", sunday.nowTitle)
        assertFalse(sunday.hasUpcomingClass)
        assertEquals("No more classes today", sunday.nextTitle)
    }

    @Test
    fun parseTimetableJson_normalizesTimesAndSortsPeriods() {
        val rawJson = """
            {
              "MONDAY": [
                {"subject": "Physics", "startTime": "10:00", "endTime": "11:00"},
                {"subject": "Maths", "startTime": "9:00", "endTime": "10:00"}
              ],
              "TUESDAY": [],
              "WEDNESDAY": [],
              "THURSDAY": [],
              "FRIDAY": [],
              "SATURDAY": []
            }
        """.trimIndent()
        val parsed = TimetableAiParser.parseTimetableJson(rawJson)
        val mon = parsed["MONDAY"].orEmpty()
        assertEquals(2, mon.size)
        assertEquals("Maths", mon[0].subject)
        assertEquals("09:00", mon[0].startTime)
        assertEquals("Physics", mon[1].subject)
        assertNull(mon[0].customReminderMinutes)
        // Empty days are filled with "Free" placeholders aligned to the master slots
        val sat = parsed["SATURDAY"].orEmpty()
        assertEquals(2, sat.size)
        assertTrue(sat.all { it.subject == "Free" })
    }

    @Test
    fun collegeSectionBTimetable_handlesMergedLabsVerticalBreakAndBlankSaturday() {
        val rawJson = """
            {
              "MONDAY": [
                {"subject": "M-III", "startTime": "08:30", "endTime": "09:30"},
                {"subject": "EDC", "startTime": "09:30", "endTime": "10:30"},
                {"subject": "DLD", "startTime": "10:40", "endTime": "11:40"},
                {"subject": "ECS", "startTime": "11:40", "endTime": "12:40"},
                {"subject": "Lunch Break", "startTime": "12:40", "endTime": "13:30"},
                {"subject": "DLD-Lab", "startTime": "13:30", "endTime": "16:30"}
              ],
              "TUESDAY": [
                {"subject": "DLD", "startTime": "08:30", "endTime": "09:30"},
                {"subject": "ECS", "startTime": "09:30", "endTime": "10:30"},
                {"subject": "Lunch Break", "startTime": "12:40", "endTime": "13:30"},
                {"subject": "EDC", "startTime": "13:30", "endTime": "14:30"},
                {"subject": "DLD", "startTime": "14:30", "endTime": "15:30"},
                {"subject": "M-III", "startTime": "15:30", "endTime": "16:30"}
              ],
              "WEDNESDAY": [
                {"subject": "EDC", "startTime": "08:30", "endTime": "09:30"},
                {"subject": "Seminar", "startTime": "13:30", "endTime": "15:30"},
                {"subject": "ECS-Lab-I", "startTime": "13:30", "endTime": "14:30"},
                {"subject": "ECS-Lab-I", "startTime": "14:30", "endTime": "15:30"},
                {"subject": "ECS-Lab-I", "startTime": "15:30", "endTime": "16:30"}
              ],
              "THURSDAY": [
                {"subject": "DLD-Lab", "startTime": "13:30", "endTime": "16:30"},
                {"subject": "DLD-Lab", "startTime": "13:30", "endTime": "14:30"}
              ],
              "FRIDAY": [],
              "SATURDAY": []
            }
        """.trimIndent()

        val parsed = TimetableAiParser.parseTimetableJson(rawJson)
        val masterSlots = TimetableScheduleHelper.uniqueTimeSlots(parsed)

        // Exact 8 non-overlapping standard slots (no rogue 13:30-15:30 or 13:30-16:30 row!)
        assertEquals(
            listOf(
                "08:30-09:30",
                "09:30-10:30",
                "10:40-11:40",
                "11:40-12:40",
                "12:40-13:30",
                "13:30-14:30",
                "14:30-15:30",
                "15:30-16:30"
            ),
            masterSlots.map { "${it.startTime}-${it.endTime}" }
        )

        // Monday DLD-Lab is a single spanning block (13:30-16:30) covering rowSpan = 3
        val mon = parsed["MONDAY"].orEmpty()
        assertEquals(6, mon.size)
        val monLab = mon.last()
        assertEquals("DLD-Lab", monLab.subject)
        assertEquals("13:30", monLab.startTime)
        assertEquals("16:30", monLab.endTime)

        val monCells = TimetableScheduleHelper.resolveGridCells(mon, masterSlots)
        assertEquals(8, monCells.sumOf { it.rowSpan })
        assertEquals(3, monCells.last().rowSpan)
        assertEquals("DLD-Lab", monCells.last().period.subject)

        // Split consecutive ECS-Lab-I entries merged into one 13:30-16:30 entry
        val wedLabs = parsed["WEDNESDAY"].orEmpty().filter { it.subject == "ECS-Lab-I" }
        assertEquals(1, wedLabs.size)
        assertEquals("13:30", wedLabs[0].startTime)
        assertEquals("16:30", wedLabs[0].endTime)

        // Duplicate narrower DLD-Lab on Thursday collapsed into the wider 13:30-16:30 block
        val thuLabs = parsed["THURSDAY"].orEmpty().filter { it.subject == "DLD-Lab" }
        assertEquals(1, thuLabs.size)
        assertEquals("13:30", thuLabs[0].startTime)
        assertEquals("16:30", thuLabs[0].endTime)

        // Lunch Break propagated to all days including empty Saturday
        val sat = parsed["SATURDAY"].orEmpty()
        assertEquals(8, sat.size)
        assertEquals("Lunch Break", sat.first { it.startTime == "12:40" }.subject)
        assertEquals(7, sat.count { it.subject == "Free" })
        val satCells = TimetableScheduleHelper.resolveGridCells(sat, masterSlots)
        assertEquals(8, satCells.size)
        assertTrue(satCells.none { it.isVirtualPlaceholder })

        // Global reminder excludes Free, Leisure, and Lunch Break
        val global12 = TimetableSettings(globalReminderMinutes = 12)
        assertEquals(12, TimetableScheduleHelper.effectiveReminderMinutes(monLab, global12))
        assertNull(TimetableScheduleHelper.effectiveReminderMinutes(sat.first { it.startTime == "12:40" }, global12))
        assertNull(TimetableScheduleHelper.effectiveReminderMinutes(sat.first { it.subject == "Free" }, global12))
        assertEquals(
            5,
            TimetableScheduleHelper.effectiveReminderMinutes(
                sat.first { it.startTime == "12:40" }.copy(customReminderMinutes = 5),
                global12
            )
        )
    }

    @Test
    fun shouldSchedulePeriodAlarm_firesOnlyOnceForSplitMultiHourLab() {
        val splitLab = listOf(
            TimetablePeriod("ECS-Lab-I", "13:30", "14:30"),
            TimetablePeriod("ECS-Lab-I", "14:30", "15:30"),
            TimetablePeriod("ECS-Lab-I", "15:30", "16:30")
        )
        assertTrue(TimetableScheduleHelper.shouldSchedulePeriodAlarm(splitLab, 0))
        assertFalse(TimetableScheduleHelper.shouldSchedulePeriodAlarm(splitLab, 1))
        assertFalse(TimetableScheduleHelper.shouldSchedulePeriodAlarm(splitLab, 2))

        // Explicit manual override on a continuation slot still fires
        val withOverride = listOf(
            TimetablePeriod("ECS-Lab-I", "13:30", "14:30"),
            TimetablePeriod("ECS-Lab-I", "14:30", "15:30", customReminderMinutes = 5)
        )
        assertTrue(TimetableScheduleHelper.shouldSchedulePeriodAlarm(withOverride, 0))
        assertTrue(TimetableScheduleHelper.shouldSchedulePeriodAlarm(withOverride, 1))
    }

    @Test
    fun resolveGridCells_fillsUncoveredLegacySlotsWithTappableFreePlaceholders() {
        val slots = listOf(
            com.example.data.TimetableTimeSlot("09:00", "10:00"),
            com.example.data.TimetableTimeSlot("10:00", "11:00")
        )
        val legacySaturday = emptyList<TimetablePeriod>()
        val cells = TimetableScheduleHelper.resolveGridCells(legacySaturday, slots)
        assertEquals(2, cells.size)
        assertTrue(cells.all { it.isVirtualPlaceholder && it.period.subject == "Free" && it.periodIndex == -1 })
    }
}
