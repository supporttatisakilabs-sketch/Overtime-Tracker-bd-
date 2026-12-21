package com.example.domain.calculation

// -----------------------------------------------------------------------------
// Wage Structure & Snapshot Pure Domain Models
// -----------------------------------------------------------------------------

data class WageProfileInput(
    val basicSalary: Double,
    val isCustomSalary: Boolean,
    val customOtRate: Double
)

data class SalarySnapshotInput(
    val basicSalary: Double = 0.0,
    val houseRent: Double = 0.0,
    val medicalAllowance: Double = 0.0,
    val conveyanceAllowance: Double = 0.0,
    val foodAllowance: Double = 0.0,
    val grossSalary: Double = 0.0,
    val hourlyOtRate: Double = 0.0,
    val customOtRate: Double = 0.0,
    val isCustomSalary: Boolean = false,
    val nightBillRate: Double = 0.0,
    val tiffinBillRate: Double = 0.0,
    val updatedAt: Long = 0L
)

data class AllowanceBreakdown(
    val basicSalary: Double,
    val houseRent: Double,
    val medicalAllowance: Double,
    val conveyanceAllowance: Double,
    val foodAllowance: Double,
    val grossSalary: Double,
    val otHourlyRate: Double
)

data class SnapshotWageBreakdown(
    val basicSalary: Double,
    val houseRent: Double,
    val medicalAllowance: Double,
    val conveyanceAllowance: Double,
    val foodAllowance: Double,
    val allowancesTotal: Double,
    val grossSalary: Double,
    val hourlyOtRate: Double,
    val isCustomSalary: Boolean,
    val customOtRate: Double
)

// -----------------------------------------------------------------------------
// Overtime, Piece-Rate, Deduction & Expense Pure Domain Models
// -----------------------------------------------------------------------------

data class OtRecordCalcInput(
    val otHours: Double,
    val hourlyRateSnapshot: Double,
    val hasNightBill: Boolean = false,
    val hasTiffinBill: Boolean = false,
    val shiftType: String = "",
    val monthSnapshot: SalarySnapshotInput? = null
)

data class OtListTotals(
    val totalHours: Double,
    val totalAmount: Double
)

data class PieceRateCalcInput(
    val pieceCount: Int,
    val totalAmount: Double
)

data class PieceRateTotals(
    val totalPieces: Int,
    val totalAmount: Double
)

data class DeductionCalcInput(
    val type: String,
    val amount: Double
)

data class DeductionTotals(
    val advanceDeduction: Double,
    val aponBazarDeduction: Double,
    val otherDeduction: Double = 0.0
) {
    val total: Double get() = advanceDeduction + aponBazarDeduction + otherDeduction
}

data class ExpenseEntryInput(
    val category: String,
    val amount: Double
)

data class PersonalExpenseBreakdown(
    val totalAmount: Double,
    val remittanceTotal: Double,
    val savingsTotal: Double,
    val livingTotal: Double
)

data class PaySlipBreakdownInput(
    val grossSalary: Double,
    val absentDeduction: Double,
    val advanceDeduction: Double,
    val aponBazarDeduction: Double,
    val totalOtAmount: Double,
    val nightBillTotal: Double,
    val tiffinBillTotal: Double,
    val totalPieceAmount: Double,
    val attendanceBonus: Double,
    val festivalBonus: Double,
    val totalEstimatedEarnings: Double,
    val regularDutyDays: Int,
    val dayShiftDays: Int,
    val nightShiftDays: Int,
    val holidayDutyDays: Int,
    val otherDeduction: Double = 0.0
)

data class PaySlipBreakdownResult(
    val grossEarnings: Double,
    val effectiveAbsentDeduction: Double,
    val totalDeductions: Double,
    val netPayable: Double,
    val totalDutyDays: Int
)

data class PunchOtCalcResult(
    val inMinutes: Int,
    val outMinutes: Int,
    val breakMinutes: Int,
    val regularDutyMinutes: Int,
    val totalSpanMinutes: Int,
    val netWorkedMinutes: Int,
    val otMinutes: Int,
    val otHours: Double,
    val isCrossMidnight: Boolean,
    val suggestNightShift: Boolean,
    val suggestNightBill: Boolean,
    val suggestTiffinBill: Boolean,
    val hasValidSpan: Boolean
)

data class StatementOtRowCalcInput(
    val isAbsent: Boolean,
    val isLeaveOrOff: Boolean,
    val isZeroOtHoliday: Boolean,
    val otHours: Double,
    val rate: Double,
    val fallbackCalculatedAmount: Double
)

data class StatementOtTotals(
    val totalOtHours: Double,
    val totalOtAmount: Double
)

data class NightTiffinBillTotals(
    val nightBillCount: Int,
    val nightBillTotal: Double,
    val tiffinBillCount: Int,
    val tiffinBillTotal: Double
)

data class MonthlyCalculationAudit(
    val effectiveAbsentDeduction: Double,
    val deductionTotals: DeductionTotals,
    val totalDeductions: Double,
    val netEstimatedEarnings: Double
)

data class TargetBreakdownResult(
    val isTargetCompleted: Boolean = false,
    val remainingTargetHours: Double = 0.0,
    val targetAchievedHours: Double = 0.0,
    val targetAchievedAmount: Double = 0.0,
    val extraOtHoursBeyondTarget: Double = 0.0,
    val extraOtAmountBeyondTarget: Double = 0.0
)

// -----------------------------------------------------------------------------
// Bonus, Increment, Pay-Slip Comparison, Service & Maternity Pure Domain Models
// -----------------------------------------------------------------------------

data class AttendanceBonusEvaluation(
    val effectiveBonus: Double,
    val isCancelledDueToAbsent: Boolean,
    val isCancelledDueToLeave: Boolean
)

enum class DomainBonusBaseType {
    BASIC,
    GROSS,
    CUSTOM
}

data class FestivalBonusCalcInput(
    val isEnabled: Boolean,
    val baseType: DomainBonusBaseType,
    val percentage: Int,
    val serviceMonths: Int,
    val customAmount: Double
)

data class IncrementCalcResult(
    val incrementPercent: Double,
    val currentBasic: Double,
    val newBasic: Double,
    val basicIncrease: Double,
    val currentHouseRent: Double,
    val newHouseRent: Double,
    val currentGross: Double,
    val newGross: Double,
    val grossIncrease: Double,
    val currentOtRate: Double,
    val newOtRate: Double,
    val otRateIncrease: Double,
    val isCustomSalary: Boolean
)

enum class DomainPaySlipMatchStatus {
    EMPTY,
    MATCH,
    UNDERPAID,
    OVERPAID
}

data class PaySlipComparisonCalcResult(
    val expectedHourlyOtRate: Double,
    val expectedOtAmount: Double,
    val expectedGross: Double,
    val expectedNetPayable: Double,
    val paidNetAmount: Double,
    val differenceAmount: Double,
    val otDifferenceAmount: Double,
    val status: DomainPaySlipMatchStatus
)

enum class DomainSeparationType {
    RESIGNATION,
    TERMINATION
}

data class ServiceBenefitCalcResult(
    val dailyBasicRate: Double,
    val dailyGrossRate: Double,
    val benefitDaysPerYear: Int,
    val serviceBenefitAmount: Double,
    val earnedLeaveEncashment: Double,
    val totalEstimatedReceivable: Double,
    val noticePeriodDays: Int
)

data class MaternityMonetaryCalcResult(
    val dailyAverageWage: Double,
    val firstInstallmentAmount: Double,
    val secondInstallmentAmount: Double,
    val totalBenefitAmount: Double
)

// -----------------------------------------------------------------------------
// Share, Statement & Annual Analytics Pure Domain Models
// -----------------------------------------------------------------------------

data class ShareMonthlyExtras(
    val allowancesAndExtras: Double,
    val bonuses: Double
)

data class SharePeriodCalcResult(
    val otHours: Double,
    val otAmount: Double,
    val nightCount: Int,
    val tiffinCount: Int,
    val extras: Double,
    val pieceAmount: Double,
    val totalDeductions: Double,
    val netPeriodEarnings: Double
)

data class AnnualMonthCalcInput(
    val monthNumber: Int,
    val hasActivity: Boolean,
    val totalIncome: Double,
    val otHours: Double,
    val grossSalary: Double,
    val otAmount: Double,
    val pieceAmount: Double,
    val allowancesAndBonuses: Double,
    val deductionAmount: Double,
    val workDays: Int
)

data class AnnualTotalsAndAverages(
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
    val bestMonthNumber: Int?
)

data class AnnualGoalMetrics(
    val goalAmount: Double,
    val goalProgressFraction: Float,
    val goalPercent: Double,
    val goalRemainingAmount: Double,
    val isGoalReached: Boolean
)
