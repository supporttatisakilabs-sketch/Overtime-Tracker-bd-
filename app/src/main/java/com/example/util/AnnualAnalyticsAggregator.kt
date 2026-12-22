package com.example.util

import android.content.Context
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.computeMonthlySummary
import java.util.Locale

data class AnnualMonthMetric(
    val monthNumber: Int,
    val yearMonth: String,
    val otHours: Double,
    val otAmount: Double,
    val totalIncome: Double,
    val festivalBonus: Double,
    val workDays: Int,
    val hasActivity: Boolean,
    val grossSalary: Double = 0.0,
    val pieceAmount: Double = 0.0,
    val allowancesAndBonuses: Double = 0.0,
    val deductionAmount: Double = 0.0
)

data class AnnualSummaryInsights(
    val activeMonthsCount: Int,
    val totalYearIncome: Double,
    val totalOtHours: Double,
    val totalBaseSalary: Double,
    val totalOtAmount: Double,
    val totalPieceAmount: Double,
    val totalAllowancesAndBonuses: Double,
    val totalDeductions: Double,
    val totalWorkDays: Int,
    val averageMonthlyIncome: Double,
    val averageMonthlyOtHours: Double,
    val bestMonth: AnnualMonthMetric?,
    val latestActiveMonth: AnnualMonthMetric?,
    val latestMomChangePercent: Double?,
    val goalAmount: Double,
    val goalProgressFraction: Float,
    val goalPercent: Double,
    val goalRemainingAmount: Double,
    val isGoalReached: Boolean
)

object AnnualAnalyticsAggregator {

    fun aggregateYear(
        targetYear: String,
        currentCalendarYm: String,
        profile: UserProfile,
        allMonthSettings: List<MonthlySalarySettings>,
        allOtRecords: List<OvertimeRecord>,
        allPieceRecords: List<PieceRateRecord>,
        allDeductions: List<DeductionRecord>,
        festivalBonusesByMonth: Map<String, FestivalBonusEntry>,
        clearedMonths: Set<String> = emptySet()
    ): List<AnnualMonthMetric> {
        val settingsByYm = allMonthSettings.associateBy { it.yearMonth }
        val otByYm = allOtRecords.groupBy { it.yearMonth }
        val pieceByYm = allPieceRecords.groupBy { it.yearMonth }
        val dedByYm = allDeductions.groupBy { it.yearMonth }

        return (1..12).map { monthNum ->
            val ym = String.format(Locale.US, "%s-%02d", targetYear, monthNum)
            if (ym in clearedMonths) {
                return@map AnnualMonthMetric(
                    monthNumber = monthNum,
                    yearMonth = ym,
                    otHours = 0.0,
                    otAmount = 0.0,
                    totalIncome = 0.0,
                    festivalBonus = 0.0,
                    workDays = 0,
                    hasActivity = false
                )
            }
            val otList = otByYm[ym].orEmpty()
            val pieceList = pieceByYm[ym].orEmpty()
            val dedList = dedByYm[ym].orEmpty()
            val snapshot = settingsByYm[ym]
            val bonusEntry = festivalBonusesByMonth[ym]

            val hasActivity = otList.isNotEmpty() ||
                pieceList.isNotEmpty() ||
                dedList.isNotEmpty() ||
                (bonusEntry?.isEnabled == true) ||
                snapshot != null ||
                (ym == currentCalendarYm && (profile.basicSalary > 0.0 || profile.customOtRate > 0.0))

            if (!hasActivity) {
                AnnualMonthMetric(
                    monthNumber = monthNum,
                    yearMonth = ym,
                    otHours = 0.0,
                    otAmount = 0.0,
                    totalIncome = 0.0,
                    festivalBonus = 0.0,
                    workDays = 0,
                    hasActivity = false
                )
            } else {
                val summary = computeMonthlySummary(
                    selectedYearMonth = ym,
                    currentCalendarYm = currentCalendarYm,
                    profile = profile,
                    monthSnapshot = snapshot,
                    otList = otList,
                    pieceList = pieceList,
                    deductionList = dedList,
                    festivalBonusEntry = bonusEntry,
                    isMonthCleared = false
                )
                val workDays = otList.count {
                    it.shiftType != "ABSENT" && it.shiftType != "LEAVE"
                }
                val extrasAndBonuses = com.example.util.calculation.CalculationEngine.calculateAnnualExtrasAndBonuses(
                    nightBillTotal = summary.nightBillTotal,
                    tiffinBillTotal = summary.tiffinBillTotal,
                    attendanceBonus = summary.attendanceBonus,
                    festivalBonus = summary.festivalBonus
                )
                val totalDeductions = com.example.util.calculation.CalculationEngine.calculateCappedTotalDeductions(
                    grossSalary = summary.grossSalary,
                    absentDeduction = summary.absentDeduction,
                    advanceDeduction = summary.advanceDeduction,
                    aponBazarDeduction = summary.aponBazarDeduction,
                    otherDeduction = summary.otherDeduction
                )
                AnnualMonthMetric(
                    monthNumber = monthNum,
                    yearMonth = ym,
                    otHours = summary.totalOtHours,
                    otAmount = summary.totalOtAmount,
                    totalIncome = summary.totalEstimatedEarnings,
                    festivalBonus = summary.festivalBonus,
                    workDays = workDays,
                    hasActivity = true,
                    grossSalary = summary.grossSalary,
                    pieceAmount = summary.totalPieceAmount,
                    allowancesAndBonuses = extrasAndBonuses,
                    deductionAmount = totalDeductions
                )
            }
        }
    }

    fun computeMomChangePercent(currentValue: Double, previousValue: Double?): Double? =
        com.example.util.calculation.CalculationEngine.calculateMomChangePercent(currentValue, previousValue)

    fun getMomChangeForMonth(
        metrics: List<AnnualMonthMetric>,
        monthNumber: Int
    ): Double? {
        val current = metrics.firstOrNull { it.monthNumber == monthNumber } ?: return null
        if (!current.hasActivity) return null
        val prevActive = metrics
            .filter { it.monthNumber < monthNumber && it.hasActivity && it.totalIncome > 0.0 }
            .maxByOrNull { it.monthNumber }
            ?: return null
        return computeMomChangePercent(current.totalIncome, prevActive.totalIncome)
    }

    fun computeInsights(
        metrics: List<AnnualMonthMetric>,
        annualGoalAmount: Double = 0.0
    ): AnnualSummaryInsights {
        val annualTotals = com.example.util.calculation.CalculationEngine.aggregateAnnualTotalsAndAverages(metrics)
        val activeMonths = metrics.filter {
            it.hasActivity && (it.totalIncome > 0.0 || it.otHours > 0.0 || it.deductionAmount > 0.0)
        }
        val activeCount = annualTotals.activeMonthsCount
        val totalIncome = annualTotals.totalYearIncome
        val totalOtHours = annualTotals.totalOtHours
        val totalBaseSalary = annualTotals.totalBaseSalary
        val totalOtAmount = annualTotals.totalOtAmount
        val totalPieceAmount = annualTotals.totalPieceAmount
        val totalAllowancesAndBonuses = annualTotals.totalAllowancesAndBonuses
        val totalDeductions = annualTotals.totalDeductions
        val totalWorkDays = annualTotals.totalWorkDays

        val avgIncome = annualTotals.averageMonthlyIncome
        val avgOtHours = annualTotals.averageMonthlyOtHours

        val bestMonth = annualTotals.bestMonthNumber?.let { bestNo ->
            activeMonths.firstOrNull { it.monthNumber == bestNo }
        }
        val latestActive = activeMonths.maxByOrNull { it.monthNumber }
        val prevForLatest = if (latestActive != null) {
            activeMonths
                .filter { it.monthNumber < latestActive.monthNumber && it.totalIncome > 0.0 }
                .maxByOrNull { it.monthNumber }
        } else null
        val latestMom = if (latestActive != null) {
            computeMomChangePercent(latestActive.totalIncome, prevForLatest?.totalIncome)
        } else null

        val goalMetrics = com.example.util.calculation.CalculationEngine.calculateGoalMetrics(
            totalIncome = totalIncome,
            annualGoalAmount = annualGoalAmount
        )
        val safeGoal = goalMetrics.goalAmount
        val goalFraction = goalMetrics.goalProgressFraction
        val goalPct = goalMetrics.goalPercent
        val goalRemaining = goalMetrics.goalRemainingAmount
        val goalReached = goalMetrics.isGoalReached

        return AnnualSummaryInsights(
            activeMonthsCount = activeCount,
            totalYearIncome = totalIncome,
            totalOtHours = totalOtHours,
            totalBaseSalary = totalBaseSalary,
            totalOtAmount = totalOtAmount,
            totalPieceAmount = totalPieceAmount,
            totalAllowancesAndBonuses = totalAllowancesAndBonuses,
            totalDeductions = totalDeductions,
            totalWorkDays = totalWorkDays,
            averageMonthlyIncome = avgIncome,
            averageMonthlyOtHours = avgOtHours,
            bestMonth = bestMonth,
            latestActiveMonth = latestActive,
            latestMomChangePercent = latestMom,
            goalAmount = safeGoal,
            goalProgressFraction = goalFraction,
            goalPercent = goalPct,
            goalRemainingAmount = goalRemaining,
            isGoalReached = goalReached
        )
    }

    fun formatAnnualReportPlainText(
        context: Context,
        targetYear: String,
        profile: UserProfile,
        insights: AnnualSummaryInsights,
        langTag: String
    ): String {
        val lctx = LanguageManager.getLocalizedContext(context, langTag)
        val isBnDigits = LanguageManager.isBengaliDigits(langTag)
        val displayYear = if (isBnDigits) LaborLawCalculator.toBengaliDigits(targetYear) else targetYear
        val company = profile.companyName.ifBlank { lctx.getString(R.string.default_company_name) }

        val lines = mutableListOf(
            "📊 *${lctx.getString(R.string.annual_share_title_fmt, displayYear)}*",
            company,
            "-------------------------------"
        )
        if (profile.userName.isNotBlank()) {
            lines.add(lctx.getString(R.string.worker_name_colon_fmt, profile.userName))
        }
        lines.add(
            lctx.getString(
                R.string.annual_share_summary_line_fmt,
                LaborLawCalculator.formatCurrency(insights.totalYearIncome, isBnDigits),
                LaborLawCalculator.formatNumber(insights.totalOtHours, isBnDigits)
            )
        )
        lines.add(
            lctx.getString(
                R.string.annual_share_avg_line_fmt,
                LaborLawCalculator.formatCurrency(insights.averageMonthlyIncome, isBnDigits),
                LaborLawCalculator.formatNumber(insights.averageMonthlyOtHours, isBnDigits)
            )
        )
        insights.bestMonth?.let { best ->
            lines.add(
                lctx.getString(
                    R.string.annual_share_best_line_fmt,
                    LanguageManager.formatYearMonth(best.yearMonth, langTag),
                    LaborLawCalculator.formatCurrency(best.totalIncome, isBnDigits)
                )
            )
        }
        lines.add("-------------------------------")
        lines.add("${lctx.getString(R.string.annual_breakdown_base_salary)}: ${LaborLawCalculator.formatCurrency(insights.totalBaseSalary, isBnDigits)}")
        lines.add("${lctx.getString(R.string.annual_breakdown_ot_pay)}: ${LaborLawCalculator.formatCurrency(insights.totalOtAmount, isBnDigits)}")
        if (insights.totalPieceAmount > 0.0) {
            lines.add("${lctx.getString(R.string.annual_breakdown_piece_rate)}: ${LaborLawCalculator.formatCurrency(insights.totalPieceAmount, isBnDigits)}")
        }
        if (insights.totalAllowancesAndBonuses > 0.0) {
            lines.add("${lctx.getString(R.string.annual_breakdown_extras_bonus)}: ${LaborLawCalculator.formatCurrency(insights.totalAllowancesAndBonuses, isBnDigits)}")
        }
        if (insights.totalDeductions > 0.0) {
            lines.add("${lctx.getString(R.string.annual_breakdown_deductions)}: - ${LaborLawCalculator.formatCurrency(insights.totalDeductions, isBnDigits)}")
        }
        if (insights.goalAmount > 0.0) {
            lines.add("-------------------------------")
            lines.add(
                lctx.getString(
                    R.string.annual_share_goal_line_fmt,
                    LaborLawCalculator.formatCurrency(insights.goalAmount, isBnDigits),
                    LaborLawCalculator.formatNumber(insights.goalPercent, isBnDigits, 1)
                )
            )
        }
        lines.add("-------------------------------")
        lines.add(
            AppIdentity.resolveString(
                lctx,
                R.string.slip_share_footer,
                AppIdentity.BrandedTextSurface.SLIP_SHARE_FOOTER
            )
        )
        return lines.joinToString("\n")
    }
}
