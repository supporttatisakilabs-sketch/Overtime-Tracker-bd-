package com.example.util

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.ui.viewmodel.computeMonthlySummary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class PdfReportScope {
    MONTHLY,
    DATE_RANGE,
    FULL_YEAR
}

data class MonthlyPdfPayload(
    val yearMonth: String,
    val summary: MonthlySummaryState,
    val otRecords: List<OvertimeRecord>,
    val pieceRecords: List<PieceRateRecord>,
    val deductions: List<DeductionRecord>
)

data class DateRangeStatementPayload(
    val startDate: String,
    val endDate: String,
    val dayCount: Int,
    val summary: MonthlySummaryState,
    val otRecords: List<OvertimeRecord>,
    val pieceRecords: List<PieceRateRecord>,
    val deductions: List<DeductionRecord>,
    val totalOtHours: Double,
    val totalOtAmount: Double,
    val nightBillCount: Int,
    val nightBillTotal: Double,
    val tiffinBillCount: Int,
    val tiffinBillTotal: Double,
    val totalPieceCount: Int,
    val totalPieceAmount: Double,
    val totalVariableEarnings: Double,
    val absentDays: Int,
    val absentDeduction: Double,
    val advanceDeduction: Double,
    val aponBazarDeduction: Double,
    val totalDeductions: Double,
    val netStatementTotal: Double,
    val totalDutyDays: Int
)

object PdfReportAggregator {

    fun stepYearMonth(yearMonth: String, deltaMonths: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
            val parsed = sdf.parse(yearMonth) ?: return yearMonth
            val cal = Calendar.getInstance(Locale.US).apply {
                time = parsed
                add(Calendar.MONTH, deltaMonths)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun resolveMonthToTodayRange(
        selectedMonth: String,
        todayDateStr: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ): Pair<String, String> {
        val parts = selectedMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull()
        val month = parts.getOrNull(1)?.toIntOrNull()
        if (year == null || month == null || month !in 1..12) {
            return ShareSummaryCardGenerator.resolveWeeklyDateRange(selectedMonth, todayDateStr)
        }
        val cal = Calendar.getInstance(Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val monthStart = sdf.format(cal.time)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, maxDay)
        val monthEnd = sdf.format(cal.time)

        val currentYm = todayDateStr.take(7)
        val endDate = if (selectedMonth == currentYm && todayDateStr in monthStart..monthEnd) {
            todayDateStr
        } else {
            monthEnd
        }
        return monthStart to endDate
    }

    fun countInclusiveDays(startDate: String, endDate: String): Int {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val s = sdf.parse(startDate) ?: return 1
            val e = sdf.parse(endDate) ?: return 1
            val diff = ((e.time - s.time) / (1000L * 60L * 60L * 24L)).toInt() + 1
            diff.coerceAtLeast(1)
        } catch (_: Exception) {
            1
        }
    }

    fun buildMonthlyPayload(
        targetYearMonth: String,
        currentCalendarYm: String,
        profile: UserProfile,
        allMonthSettings: List<MonthlySalarySettings>,
        allOtRecords: List<OvertimeRecord>,
        allPieceRecords: List<PieceRateRecord>,
        allDeductions: List<DeductionRecord>,
        festivalBonusesByMonth: Map<String, FestivalBonusEntry>
    ): MonthlyPdfPayload {
        val monthOt = allOtRecords.filter { it.yearMonth == targetYearMonth }
        val monthPiece = allPieceRecords.filter { it.yearMonth == targetYearMonth }
        val monthDed = allDeductions.filter { it.yearMonth == targetYearMonth }
        val snapshot = allMonthSettings.firstOrNull { it.yearMonth == targetYearMonth }
        val bonus = festivalBonusesByMonth[targetYearMonth]

        val summary = computeMonthlySummary(
            selectedYearMonth = targetYearMonth,
            currentCalendarYm = currentCalendarYm,
            profile = profile,
            monthSnapshot = snapshot,
            otList = monthOt,
            pieceList = monthPiece,
            deductionList = monthDed,
            festivalBonusEntry = bonus
        )
        return MonthlyPdfPayload(
            yearMonth = targetYearMonth,
            summary = summary,
            otRecords = monthOt,
            pieceRecords = monthPiece,
            deductions = monthDed
        )
    }

    fun buildDateRangeStatementPayload(
        startDate: String,
        endDate: String,
        selectedMonthFallback: String,
        profile: UserProfile,
        fallbackSummary: MonthlySummaryState,
        allMonthSettings: List<MonthlySalarySettings>,
        allOtRecords: List<OvertimeRecord>,
        allPieceRecords: List<PieceRateRecord>,
        allDeductions: List<DeductionRecord>
    ): DateRangeStatementPayload {
        val resolved = ShareSummaryCardGenerator.resolveCustomOrWeeklyDateRange(
            selectedMonth = selectedMonthFallback,
            customStartDate = startDate,
            customEndDate = endDate
        )
        val normStart = resolved.startDate
        val normEnd = resolved.endDate
        val dayCount = countInclusiveDays(normStart, normEnd)

        val rangeOt = allOtRecords.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            key.isNotEmpty() && key in normStart..normEnd
        }.sortedWith(compareBy<OvertimeRecord> { it.date }.thenBy { it.createdAt })

        val rangePiece = allPieceRecords.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            key.isNotEmpty() && key in normStart..normEnd
        }.sortedWith(compareBy<PieceRateRecord> { it.date }.thenBy { it.createdAt })

        val rangeDed = allDeductions.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            key.isNotEmpty() && key in normStart..normEnd
        }.sortedWith(compareBy<DeductionRecord> { it.date }.thenBy { it.createdAt })

        val settingsByYm = allMonthSettings.associateBy { it.yearMonth }

        var totalOtHours = 0.0
        var totalOtAmount = 0.0
        var nightBillCount = 0
        var nightBillTotal = 0.0
        var tiffinBillCount = 0
        var tiffinBillTotal = 0.0
        var regularDutyDays = 0
        var dayShiftDays = 0
        var nightShiftDays = 0
        var holidayDutyDays = 0
        var weeklyOffDays = 0
        var holidayOffDays = 0
        var leaveDays = 0
        var absentDays = 0
        var absentDeduction = 0.0

        val profileFallbackOtRate = when {
            fallbackSummary.hourlyOtRate > 0.0 -> fallbackSummary.hourlyOtRate
            profile.isCustomSalary && profile.customOtRate > 0.0 -> profile.customOtRate
            profile.basicSalary > 0.0 -> (profile.basicSalary / LaborLawCalculator.STANDARD_MONTHLY_HOURS) * 2.0
            else -> 0.0
        }
        val profileFallbackNightRate = if (fallbackSummary.effectiveNightRate > 0.0) {
            fallbackSummary.effectiveNightRate
        } else {
            profile.nightBillRate.coerceAtLeast(0.0)
        }
        val profileFallbackTiffinRate = if (fallbackSummary.effectiveTiffinRate > 0.0) {
            fallbackSummary.effectiveTiffinRate
        } else {
            profile.tiffinBillRate.coerceAtLeast(0.0)
        }
        val profileFallbackAbsentRate = if (fallbackSummary.dailyAbsentRate > 0.0) {
            fallbackSummary.dailyAbsentRate
        } else if (profile.basicSalary > 0.0) {
            profile.basicSalary / 30.0
        } else {
            0.0
        }

        rangeOt.forEach { rec ->
            val recYm = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
                .take(7)
                .ifBlank { rec.yearMonth }
            val snap = settingsByYm[recYm]
            val monthOtRate = when {
                rec.hourlyRateSnapshot > 0.0 -> rec.hourlyRateSnapshot
                snap != null && snap.isCustomSalary && snap.customOtRate > 0.0 -> snap.customOtRate
                snap != null && snap.hourlyOtRate > 0.0 -> snap.hourlyOtRate
                snap != null && snap.basicSalary > 0.0 -> (snap.basicSalary / LaborLawCalculator.STANDARD_MONTHLY_HOURS) * 2.0
                else -> profileFallbackOtRate
            }
            totalOtHours += rec.otHours.coerceAtLeast(0.0)
            totalOtAmount += rec.otHours.coerceAtLeast(0.0) * monthOtRate

            if (rec.hasNightBill) {
                nightBillCount += 1
                nightBillTotal += if (snap != null && snap.nightBillRate > 0.0) snap.nightBillRate else profileFallbackNightRate
            }
            if (rec.hasTiffinBill) {
                tiffinBillCount += 1
                tiffinBillTotal += if (snap != null && snap.tiffinBillRate > 0.0) snap.tiffinBillRate else profileFallbackTiffinRate
            }

            when (rec.shiftType.uppercase(Locale.US)) {
                "DAY" -> dayShiftDays += 1
                "NIGHT" -> nightShiftDays += 1
                "HOLIDAY" -> if (rec.otHours > 0.0) holidayDutyDays += 1 else holidayOffDays += 1
                "WEEKLY_OFF" -> weeklyOffDays += 1
                "LEAVE" -> leaveDays += 1
                "ABSENT" -> {
                    absentDays += 1
                    absentDeduction += if (snap != null && snap.basicSalary > 0.0) {
                        snap.basicSalary / 30.0
                    } else {
                        profileFallbackAbsentRate
                    }
                }
                else -> regularDutyDays += 1
            }
        }

        val totalPieceCount = rangePiece.sumOf { it.pieceCount.coerceAtLeast(0) }
        val totalPieceAmount = rangePiece.sumOf { it.totalAmount.coerceAtLeast(0.0) }
        val advanceDeduction = rangeDed
            .filter { !it.type.equals("APON_BAZAR", ignoreCase = true) }
            .sumOf { kotlin.math.abs(it.amount) }
        val aponBazarDeduction = rangeDed
            .filter { it.type.equals("APON_BAZAR", ignoreCase = true) }
            .sumOf { kotlin.math.abs(it.amount) }

        val totalVariableEarnings = totalOtAmount + nightBillTotal + tiffinBillTotal + totalPieceAmount
        val totalDeductions = absentDeduction + advanceDeduction + aponBazarDeduction
        val netStatementTotal = totalVariableEarnings - totalDeductions
        val totalDutyDays = regularDutyDays + dayShiftDays + nightShiftDays + holidayDutyDays

        val effectiveAvgOtRate = if (totalOtHours > 0.0) totalOtAmount / totalOtHours else profileFallbackOtRate
        val effectiveNightRate = if (nightBillCount > 0) nightBillTotal / nightBillCount else profileFallbackNightRate
        val effectiveTiffinRate = if (tiffinBillCount > 0) tiffinBillTotal / tiffinBillCount else profileFallbackTiffinRate
        val effectiveAbsentRate = if (absentDays > 0) absentDeduction / absentDays else profileFallbackAbsentRate

        val statementSummary = MonthlySummaryState(
            companyName = fallbackSummary.companyName.ifBlank { profile.companyName },
            userName = fallbackSummary.userName.ifBlank { profile.userName },
            designation = fallbackSummary.designation.ifBlank { profile.designation },
            workerId = fallbackSummary.workerId.ifBlank { profile.workerId },
            grade = fallbackSummary.grade.ifBlank { profile.grade },
            totalOtHours = totalOtHours,
            hourlyOtRate = effectiveAvgOtRate,
            totalOtAmount = totalOtAmount,
            nightBillCount = nightBillCount,
            nightBillTotal = nightBillTotal,
            tiffinBillCount = tiffinBillCount,
            tiffinBillTotal = tiffinBillTotal,
            effectiveNightRate = effectiveNightRate,
            effectiveTiffinRate = effectiveTiffinRate,
            totalPieceAmount = totalPieceAmount,
            dailyAbsentRate = effectiveAbsentRate,
            absentDeduction = absentDeduction,
            advanceDeduction = advanceDeduction,
            aponBazarDeduction = aponBazarDeduction,
            totalEstimatedEarnings = netStatementTotal,
            regularDutyDays = regularDutyDays,
            dayShiftDays = dayShiftDays,
            nightShiftDays = nightShiftDays,
            holidayDutyDays = holidayDutyDays,
            weeklyOffDays = weeklyOffDays,
            holidayOffDays = holidayOffDays,
            leaveDays = leaveDays,
            absentDays = absentDays,
            isCustomSalary = profile.isCustomSalary,
            isLocked = false
        )

        return DateRangeStatementPayload(
            startDate = normStart,
            endDate = normEnd,
            dayCount = dayCount,
            summary = statementSummary,
            otRecords = rangeOt,
            pieceRecords = rangePiece,
            deductions = rangeDed,
            totalOtHours = totalOtHours,
            totalOtAmount = totalOtAmount,
            nightBillCount = nightBillCount,
            nightBillTotal = nightBillTotal,
            tiffinBillCount = tiffinBillCount,
            tiffinBillTotal = tiffinBillTotal,
            totalPieceCount = totalPieceCount,
            totalPieceAmount = totalPieceAmount,
            totalVariableEarnings = totalVariableEarnings,
            absentDays = absentDays,
            absentDeduction = absentDeduction,
            advanceDeduction = advanceDeduction,
            aponBazarDeduction = aponBazarDeduction,
            totalDeductions = totalDeductions,
            netStatementTotal = netStatementTotal,
            totalDutyDays = totalDutyDays
        )
    }
}
