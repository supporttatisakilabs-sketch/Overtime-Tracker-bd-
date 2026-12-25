package com.example.util

import com.example.data.model.DeductionRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord

/**
 * Pure helper to determine whether a requested PDF export scope contains real
 * user-authored records (OT, Piece Rate, Deduction, or positive Festival Bonus).
 *
 * Salary-only profile defaults, MonthlySalarySettings snapshots, and cleared months
 * intentionally do NOT count as exportable PDF data so empty/blank PDFs are never written.
 */
object PdfDataAvailabilityChecker {

    fun hasMonthlyData(
        isMonthCleared: Boolean,
        otRecords: List<OvertimeRecord>,
        pieceRecords: List<PieceRateRecord>,
        deductions: List<DeductionRecord>,
        festivalBonusAmount: Double
    ): Boolean {
        if (isMonthCleared) return false
        return otRecords.isNotEmpty() ||
            pieceRecords.isNotEmpty() ||
            deductions.isNotEmpty() ||
            festivalBonusAmount > 0.0
    }

    fun hasDateRangeData(payload: DateRangeStatementPayload): Boolean {
        if (payload.summary.isMonthCleared) return false
        return payload.otRecords.isNotEmpty() ||
            payload.pieceRecords.isNotEmpty() ||
            payload.deductions.isNotEmpty()
    }

    /**
     * Intentionally ignores [AnnualMonthMetric.hasActivity] because
     * [AnnualAnalyticsAggregator.aggregateYear] marks months active when only a
     * profile basicSalary or MonthlySalarySettings snapshot exists.
     */
    fun hasAnnualData(
        targetYear: String,
        allOtRecords: List<OvertimeRecord>,
        allPieceRecords: List<PieceRateRecord>,
        allDeductions: List<DeductionRecord>,
        annualMetrics: List<AnnualMonthMetric>,
        clearedMonths: Set<String>
    ): Boolean {
        val yearPrefix = "${targetYear.trim()}-"
        if (yearPrefix == "-") return false

        val hasOt = allOtRecords.any { rec ->
            val ym = resolveYearMonth(rec.date, rec.yearMonth)
            ym.startsWith(yearPrefix) && ym !in clearedMonths
        }
        if (hasOt) return true

        val hasPiece = allPieceRecords.any { rec ->
            val ym = resolveYearMonth(rec.date, rec.yearMonth)
            ym.startsWith(yearPrefix) && ym !in clearedMonths
        }
        if (hasPiece) return true

        val hasDeduction = allDeductions.any { rec ->
            val ym = resolveYearMonth(rec.date, rec.yearMonth)
            ym.startsWith(yearPrefix) && ym !in clearedMonths
        }
        if (hasDeduction) return true

        return annualMetrics.any { metric ->
            metric.yearMonth.startsWith(yearPrefix) &&
                metric.yearMonth !in clearedMonths &&
                metric.festivalBonus > 0.0
        }
    }

    private fun resolveYearMonth(date: String, fallbackYearMonth: String): String {
        val normalized = LeaveBalanceAndHolidayCalculator.normalizeDateKey(date)
        return normalized.take(7).ifBlank { fallbackYearMonth.trim() }
    }
}
