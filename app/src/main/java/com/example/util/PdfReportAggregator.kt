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

    internal fun isDateRangeEntirelyCleared(
        startDate: String,
        endDate: String,
        clearedMonths: Set<String>
    ): Boolean {
        if (clearedMonths.isEmpty()) return false
        val startYm = startDate.take(7)
        val endYm = endDate.take(7)
        if (startYm.length != 7 || endYm.length != 7 || startYm > endYm) return false
        var cursor = startYm
        var steps = 0
        while (cursor <= endYm && steps < 240) {
            if (cursor !in clearedMonths) return false
            val next = stepYearMonth(cursor, 1)
            if (next == cursor) break
            cursor = next
            steps++
        }
        return true
    }

    fun buildMonthlyPayload(
        targetYearMonth: String,
        currentCalendarYm: String,
        profile: UserProfile,
        allMonthSettings: List<MonthlySalarySettings>,
        allOtRecords: List<OvertimeRecord>,
        allPieceRecords: List<PieceRateRecord>,
        allDeductions: List<DeductionRecord>,
        festivalBonusesByMonth: Map<String, FestivalBonusEntry>,
        clearedMonths: Set<String> = emptySet()
    ): MonthlyPdfPayload {
        val isCleared = targetYearMonth in clearedMonths
        val monthOt = if (isCleared) emptyList() else allOtRecords.filter { it.yearMonth == targetYearMonth }
        val monthPiece = if (isCleared) emptyList() else allPieceRecords.filter { it.yearMonth == targetYearMonth }
        val monthDed = if (isCleared) emptyList() else allDeductions.filter { it.yearMonth == targetYearMonth }
        val snapshot = if (isCleared) null else allMonthSettings.firstOrNull { it.yearMonth == targetYearMonth }
        val bonus = if (isCleared) null else festivalBonusesByMonth[targetYearMonth]

        val summary = computeMonthlySummary(
            selectedYearMonth = targetYearMonth,
            currentCalendarYm = currentCalendarYm,
            profile = profile,
            monthSnapshot = snapshot,
            otList = monthOt,
            pieceList = monthPiece,
            deductionList = monthDed,
            festivalBonusEntry = bonus,
            isMonthCleared = isCleared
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
        allDeductions: List<DeductionRecord>,
        clearedMonths: Set<String> = emptySet()
    ): DateRangeStatementPayload {
        val resolved = ShareSummaryCardGenerator.resolveCustomOrWeeklyDateRange(
            selectedMonth = selectedMonthFallback,
            customStartDate = startDate,
            customEndDate = endDate
        )
        val normStart = resolved.startDate
        val normEnd = resolved.endDate
        val dayCount = countInclusiveDays(normStart, normEnd)
        val rangeEntirelyCleared = isDateRangeEntirelyCleared(normStart, normEnd, clearedMonths)

        val rangeOt = allOtRecords.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            val recYm = key.take(7).ifBlank { rec.yearMonth }
            key.isNotEmpty() && key in normStart..normEnd && recYm !in clearedMonths
        }.sortedWith(compareBy<OvertimeRecord> { it.date }.thenBy { it.createdAt })

        val rangePiece = allPieceRecords.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            val recYm = key.take(7).ifBlank { rec.yearMonth }
            key.isNotEmpty() && key in normStart..normEnd && recYm !in clearedMonths
        }.sortedWith(compareBy<PieceRateRecord> { it.date }.thenBy { it.createdAt })

        val rangeDed = allDeductions.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            val recYm = key.take(7).ifBlank { rec.yearMonth }
            key.isNotEmpty() && key in normStart..normEnd && recYm !in clearedMonths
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

        val effectiveFallbackSummary = if (rangeEntirelyCleared || selectedMonthFallback in clearedMonths) {
            MonthlySummaryState(isMonthCleared = rangeEntirelyCleared)
        } else {
            fallbackSummary
        }
        val effectiveProfile = if (rangeEntirelyCleared) {
            profile.copy(
                basicSalary = 0.0,
                customOtRate = 0.0,
                nightBillRate = 0.0,
                tiffinBillRate = 0.0,
                isCustomSalary = false
            )
        } else {
            profile
        }

        val profileFallbackOtRate = when {
            effectiveFallbackSummary.hourlyOtRate > 0.0 -> effectiveFallbackSummary.hourlyOtRate
            else -> com.example.util.calculation.CalculationEngine.getHourlyOtRate(effectiveProfile)
        }
        val profileFallbackNightRate = if (effectiveFallbackSummary.effectiveNightRate > 0.0) {
            effectiveFallbackSummary.effectiveNightRate
        } else {
            effectiveProfile.nightBillRate.coerceAtLeast(0.0)
        }
        val profileFallbackTiffinRate = if (effectiveFallbackSummary.effectiveTiffinRate > 0.0) {
            effectiveFallbackSummary.effectiveTiffinRate
        } else {
            effectiveProfile.tiffinBillRate.coerceAtLeast(0.0)
        }
        val profileFallbackAbsentRate = if (effectiveFallbackSummary.dailyAbsentRate > 0.0) {
            effectiveFallbackSummary.dailyAbsentRate
        } else {
            com.example.util.calculation.CalculationEngine.calculateDailyBasicWage(effectiveProfile.basicSalary)
        }

        rangeOt.forEach { rec ->
            val recYm = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
                .take(7)
                .ifBlank { rec.yearMonth }
            val snap = settingsByYm[recYm]
            val monthOtRate = com.example.util.calculation.CalculationEngine.resolveDateRangeRecordOtRate(
                recordHourlyRateSnapshot = rec.hourlyRateSnapshot,
                monthSnapshot = snap,
                profileFallbackRate = profileFallbackOtRate
            )
            totalOtHours += rec.otHours.coerceAtLeast(0.0)
            totalOtAmount += com.example.util.calculation.CalculationEngine.calculateOtAmount(
                hours = rec.otHours.coerceAtLeast(0.0),
                hourlyRate = monthOtRate
            )

            when (rec.shiftType.uppercase(Locale.US)) {
                "DAY" -> dayShiftDays += 1
                "NIGHT" -> nightShiftDays += 1
                "HOLIDAY" -> if (rec.otHours > 0.0) holidayDutyDays += 1 else holidayOffDays += 1
                "WEEKLY_OFF" -> weeklyOffDays += 1
                "LEAVE" -> leaveDays += 1
                "ABSENT" -> {
                    absentDays += 1
                    absentDeduction += com.example.util.calculation.CalculationEngine.resolveAbsentDailyRateForMonth(
                        monthSnapshot = snap,
                        fallbackDailyRate = profileFallbackAbsentRate
                    )
                }
                else -> regularDutyDays += 1
            }
        }

        val billTotals = com.example.util.calculation.CalculationEngine.calculateNightTiffinBillTotals(
            records = rangeOt,
            monthlySnapshots = settingsByYm,
            fallbackNightRate = profileFallbackNightRate,
            fallbackTiffinRate = profileFallbackTiffinRate,
            resolveYearMonth = { rec ->
                LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
                    .take(7)
                    .ifBlank { rec.yearMonth }
            }
        )
        nightBillCount = billTotals.nightBillCount
        nightBillTotal = billTotals.nightBillTotal
        tiffinBillCount = billTotals.tiffinBillCount
        tiffinBillTotal = billTotals.tiffinBillTotal

        val pieceTotals = com.example.util.calculation.CalculationEngine.summarizePieceRateTotals(
            records = rangePiece,
            clampNegativeValues = true
        )
        val totalPieceCount = pieceTotals.totalPieces
        val totalPieceAmount = pieceTotals.totalAmount
        val statementDeductions = com.example.util.calculation.CalculationEngine.summarizeStatementDeductionsAbs(rangeDed)
        val advanceDeduction = statementDeductions.advanceDeduction
        val aponBazarDeduction = statementDeductions.aponBazarDeduction
        val otherDeduction = statementDeductions.otherDeduction

        val totalVariableEarnings = com.example.util.calculation.CalculationEngine.calculateVariableEarnings(
            totalOtAmount = totalOtAmount,
            nightBillTotal = nightBillTotal,
            tiffinBillTotal = tiffinBillTotal,
            totalPieceAmount = totalPieceAmount
        )
        val totalDeductions = com.example.util.calculation.CalculationEngine.calculateRawTotalDeductions(
            absentDeduction = absentDeduction,
            advanceDeduction = advanceDeduction,
            aponBazarDeduction = aponBazarDeduction,
            otherDeduction = otherDeduction
        )
        val netStatementTotal = com.example.util.calculation.CalculationEngine.calculateStatementNetTotal(
            totalVariableEarnings = totalVariableEarnings,
            totalDeductions = totalDeductions
        )
        val totalDutyDays = regularDutyDays + dayShiftDays + nightShiftDays + holidayDutyDays

        val effectiveAvgOtRate = com.example.util.calculation.CalculationEngine.calculateEffectiveAverageRate(totalOtAmount, totalOtHours, profileFallbackOtRate)
        val effectiveNightRate = com.example.util.calculation.CalculationEngine.calculateEffectiveAverageRate(nightBillTotal, nightBillCount.toDouble(), profileFallbackNightRate)
        val effectiveTiffinRate = com.example.util.calculation.CalculationEngine.calculateEffectiveAverageRate(tiffinBillTotal, tiffinBillCount.toDouble(), profileFallbackTiffinRate)
        val effectiveAbsentRate = com.example.util.calculation.CalculationEngine.calculateEffectiveAverageRate(absentDeduction, absentDays.toDouble(), profileFallbackAbsentRate)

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
            isCustomSalary = effectiveProfile.isCustomSalary,
            isLocked = false,
            isMonthCleared = rangeEntirelyCleared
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
