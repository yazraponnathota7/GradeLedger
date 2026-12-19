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
    }
}
