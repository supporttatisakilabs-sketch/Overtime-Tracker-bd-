package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PaydayCountdownResult(
    val targetPayDate: String,      // "YYYY-MM-DD"
    val targetWageYearMonth: String,// "YYYY-MM" (salary month being paid)
    val workingDaysRemaining: Int,  // excluding Fridays
    val calendarDaysRemaining: Int,
    val isPaydayToday: Boolean,
    val isCustomDay: Boolean,
    val effectiveDayOfMonth: Int
)

/**
 * Bangladesh Labour Act, 2006 (Section 123) payday countdown calculator:
 * - Statutory deadline: before the expiry of the 7th working day after the last day of the wage period
 *   (skipping Fridays as weekly holidays).
 * - Custom factory payday: supports user-configured day of month (1..31), clamped to the month's length
 *   (e.g., 31 -> 28/29 in February, 30 in April).
 */
object PaydayCountdownCalculator {

    const val STATUTORY_WORKING_DAY_LIMIT = 7

    fun calculateCountdown(
        customPayDayOfMonth: Int = 0,
        todayDate: Date = Date()
    ): PaydayCountdownResult {
        val today = Calendar.getInstance().apply {
            time = todayDate
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val currentYear = today.get(Calendar.YEAR)
        val currentMonth = today.get(Calendar.MONTH)
        val isCustom = customPayDayOfMonth in 1..31

        val currentMonthPayCal = resolvePayDateInCalendarMonth(
            year = currentYear,
            monthZeroBased = currentMonth,
            customPayDayOfMonth = customPayDayOfMonth
        )

        val targetPayCal = if (today.timeInMillis <= currentMonthPayCal.timeInMillis) {
            currentMonthPayCal
        } else {
            val nextMonthCal = (today.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, 1)
            }
            resolvePayDateInCalendarMonth(
                year = nextMonthCal.get(Calendar.YEAR),
                monthZeroBased = nextMonthCal.get(Calendar.MONTH),
                customPayDayOfMonth = customPayDayOfMonth
            )
        }

        val wageMonthCal = (targetPayCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -1)
        }

        val isToday = today.get(Calendar.YEAR) == targetPayCal.get(Calendar.YEAR) &&
            today.get(Calendar.DAY_OF_YEAR) == targetPayCal.get(Calendar.DAY_OF_YEAR)

        var workingDays = 0
        var calendarDays = 0
        if (!isToday && today.before(targetPayCal)) {
            val cursor = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
            while (!cursor.after(targetPayCal)) {
                calendarDays++
                if (cursor.get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY) {
                    workingDays++
                }
                cursor.add(Calendar.DAY_OF_MONTH, 1)
            }
        }

        val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val sdfYm = SimpleDateFormat("yyyy-MM", Locale.US)
        return PaydayCountdownResult(
            targetPayDate = sdfDate.format(targetPayCal.time),
            targetWageYearMonth = sdfYm.format(wageMonthCal.time),
            workingDaysRemaining = workingDays,
            calendarDaysRemaining = calendarDays,
            isPaydayToday = isToday,
            isCustomDay = isCustom,
            effectiveDayOfMonth = targetPayCal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun resolvePayDateInCalendarMonth(
        year: Int,
        monthZeroBased: Int,
        customPayDayOfMonth: Int
    ): Calendar {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        if (customPayDayOfMonth in 1..31) {
            cal.set(Calendar.DAY_OF_MONTH, customPayDayOfMonth.coerceAtMost(maxDay))
            return cal
        }

        // Statutory 7th working day (excluding Fridays)
        var workingCount = 0
        for (day in 1..maxDay) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            if (cal.get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY) {
                workingCount++
                if (workingCount == STATUTORY_WORKING_DAY_LIMIT) {
                    return cal
                }
            }
        }
        return cal
    }
}
