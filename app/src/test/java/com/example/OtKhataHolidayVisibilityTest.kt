package com.example

import com.example.data.model.OvertimeRecord
import com.example.util.BdHolidayType
import com.example.util.LeaveBalanceAndHolidayCalculator
import com.example.util.OtCalendarHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtKhataHolidayVisibilityTest {

    @Test
    fun otListResolution_allowsHolidayShiftOnly_andBlocksAllOtherShiftsEvenWithIsHolidayCheckbox() {
        val monthHolidays = LeaveBalanceAndHolidayCalculator.getHolidaysForMonth("2026-03")

        val holidayShiftRecord = OvertimeRecord(
            id = 1L,
            date = "2026-03-26", // Independence & National Day
            yearMonth = "2026-03",
            otHours = 4.0,
            shiftType = "HOLIDAY",
            isHoliday = true
        )
        val lowercaseWhitespaceHoliday = holidayShiftRecord.copy(
            id = 2L,
            date = "২০২৬-০৩-২১", // Eid-ul-Fitr (Est.) in Bengali digits
            shiftType = " holiday "
        )
        val holidayShiftOnNonHolidayDate = holidayShiftRecord.copy(
            id = 3L,
            date = "2026-03-15", // Not in BD govt calendar
            shiftType = "HOLIDAY"
        )

        val resolvedNational = OtCalendarHelper.resolveBdHolidayForOtListRecord(
            record = holidayShiftRecord,
            showBdHolidayHighlights = true,
            monthHolidays = monthHolidays
        )
        assertNotNull(resolvedNational)
        assertEquals(BdHolidayType.NATIONAL, resolvedNational!!.type)

        val resolvedFest = OtCalendarHelper.resolveBdHolidayForOtListRecord(
            record = lowercaseWhitespaceHoliday,
            showBdHolidayHighlights = true,
            monthHolidays = monthHolidays
        )
        assertNotNull(resolvedFest)
        assertEquals(BdHolidayType.FESTIVAL_ESTIMATED, resolvedFest!!.type)

        // Toggle OFF hides even HOLIDAY shift
        assertNull(
            OtCalendarHelper.resolveBdHolidayForOtListRecord(
                record = holidayShiftRecord,
                showBdHolidayHighlights = false,
                monthHolidays = monthHolidays
            )
        )

        // Non-calendar date with HOLIDAY shift does not invent a BD holiday
        assertNull(
            OtCalendarHelper.resolveBdHolidayForOtListRecord(
                record = holidayShiftOnNonHolidayDate,
                showBdHolidayHighlights = true,
                monthHolidays = monthHolidays
            )
        )

        // All non-HOLIDAY shifts (even with isHoliday=true) MUST suppress BD holiday in OT Khata
        val nonHolidayShifts = listOf("REGULAR", "DAY", "NIGHT", "WEEKLY_OFF", "LEAVE", "ABSENT", "")
        nonHolidayShifts.forEachIndexed { idx, shift ->
            val rec = OvertimeRecord(
                id = 10L + idx,
                date = "2026-03-26",
                yearMonth = "2026-03",
                otHours = if (shift in setOf("LEAVE", "ABSENT")) 0.0 else 2.0,
                shiftType = shift,
                isHoliday = true
            )
            assertFalse("Shift '$shift' must not satisfy isHolidayShift", OtCalendarHelper.isHolidayShift(rec.shiftType))
            assertNull(
                "Shift '$shift' must never show BD holiday in OT Khata",
                OtCalendarHelper.resolveBdHolidayForOtListRecord(
                    record = rec,
                    showBdHolidayHighlights = true,
                    monthHolidays = monthHolidays
                )
            )
        }
    }

    @Test
    fun calendarGridCells_normalizeBengaliAndUnpaddedDates_andShowBdHolidayOnlyOnEmptyOrHolidayCells() {
        val monthHolidays = LeaveBalanceAndHolidayCalculator.getHolidaysForMonth("2026-03")
        val records = listOf(
            // Bengali-digit date recorded as REGULAR on Eid-ul-Fitr Holiday (2026-03-20)
            OvertimeRecord(id = 1L, date = "২০২৬-০৩-২০", yearMonth = "2026-03", otHours = 2.0, shiftType = "REGULAR", isHoliday = false),
            // Unpadded date recorded as WEEKLY_OFF on Eid-ul-Fitr (2026-03-21)
            OvertimeRecord(id = 2L, date = "2026-3-21", yearMonth = "2026-03", otHours = 0.0, shiftType = "WEEKLY_OFF", isHoliday = false),
            // HOLIDAY shift on Independence Day (2026-03-26)
            OvertimeRecord(id = 3L, date = "2026-03-26", yearMonth = "2026-03", otHours = 8.0, shiftType = "HOLIDAY", isHoliday = true)
            // 2026-03-22 (Eid-ul-Fitr Holiday Est.) left empty (unrecorded)
        )

        val cells = OtCalendarHelper.buildMonthGridCells(
            yearMonth = "2026-03",
            records = records,
            todayDateStr = "2026-03-10"
        ).filterNotNull()

        val mar20Cell = cells.first { it.dateStr == "2026-03-20" }
        val mar21Cell = cells.first { it.dateStr == "2026-03-21" }
        val mar22Cell = cells.first { it.dateStr == "2026-03-22" }
        val mar26Cell = cells.first { it.dateStr == "2026-03-26" }

        // Normalized records matched properly into cells (never leaked as empty cells)
        assertNotNull(mar20Cell.record)
        assertNotNull(mar21Cell.record)
        assertNull(mar22Cell.record)
        assertNotNull(mar26Cell.record)

        // REGULAR and WEEKLY_OFF cells suppress BD holiday dot/tint
        assertNull(OtCalendarHelper.resolveBdHolidayForCalendarCell(mar20Cell, true, monthHolidays))
        assertNull(OtCalendarHelper.resolveBdHolidayForCalendarCell(mar21Cell, true, monthHolidays))

        // Empty cell and HOLIDAY shift cell show BD holiday dot/tint when enabled
        assertNotNull(OtCalendarHelper.resolveBdHolidayForCalendarCell(mar22Cell, true, monthHolidays))
        assertNotNull(OtCalendarHelper.resolveBdHolidayForCalendarCell(mar26Cell, true, monthHolidays))

        // Disabled toggle suppresses all cells
        assertNull(OtCalendarHelper.resolveBdHolidayForCalendarCell(mar22Cell, false, monthHolidays))
        assertNull(OtCalendarHelper.resolveBdHolidayForCalendarCell(mar26Cell, false, monthHolidays))
    }
}
