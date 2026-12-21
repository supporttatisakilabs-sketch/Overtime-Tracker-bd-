package com.example.domain.calculation

import java.util.Locale

/**
 * Pure-Kotlin kernel for daily wage deductions (Basic / 30, Gross / 30),
 * unified normalized deduction categorization (preserving legacy "DEDUCTION" and case variants),
 * unified absent-deduction capping at grossSalary (with explicit diagnostics),
 * and Personal Expense / Remittance / Savings aggregations.
 */
object DeductionExpenseKernel {

    fun calculateDailyBasicWage(basicSalary: Double): Double {
        val safeBasic = CalculationMath.finiteNonNegative(basicSalary)
        return if (safeBasic > 0.0) CalculationMath.finiteOrZero(safeBasic / WagePolicy.DAILY_WAGE_MONTH_DAYS) else 0.0
    }

    fun calculateDailyGrossWage(grossSalary: Double): Double {
        val safeGross = CalculationMath.finiteNonNegative(grossSalary)
        return if (safeGross > 0.0) CalculationMath.finiteOrZero(safeGross / WagePolicy.DAILY_WAGE_MONTH_DAYS) else 0.0
    }

    fun resolveAbsentDailyRateForMonth(
        monthSnapshot: SalarySnapshotInput?,
        fallbackDailyRate: Double
    ): Double {
        val safeBasic = monthSnapshot?.let { CalculationMath.finiteOrZero(it.basicSalary) } ?: 0.0
        return if (monthSnapshot != null && safeBasic > 0.0) {
            calculateDailyBasicWage(safeBasic)
        } else {
            CalculationMath.finiteNonNegative(fallbackDailyRate)
        }
    }

    fun calculateAbsentDeduction(dailyAbsentRate: Double, absentDays: Int): Double {
        val safeRate = CalculationMath.finiteNonNegative(dailyAbsentRate)
        return if (safeRate > 0.0 && absentDays > 0) {
            CalculationMath.finiteOrZero(safeRate * absentDays)
        } else {
            0.0
        }
    }

    fun capAbsentDeduction(
        absentDeduction: Double,
        grossSalary: Double,
        diagnostics: MutableList<CalculationDiagnostic>? = null
    ): Double {
        val safeGross = if (diagnostics != null) {
            CalculationMath.validateNonNegativeInput("grossSalary", grossSalary, diagnostics)
        } else {
            CalculationMath.finiteNonNegative(grossSalary)
        }
        val safeAbsent = if (diagnostics != null) {
            CalculationMath.validateNonNegativeInput("absentDeduction", absentDeduction, diagnostics)
        } else {
            CalculationMath.finiteNonNegative(absentDeduction)
        }
        return if (safeAbsent > safeGross) {
            diagnostics?.add(
                CalculationDiagnostic(
                    field = "absentDeduction",
                    kind = CalculationIssueKind.ABSENT_DEDUCTION_CAPPED,
                    rawValue = safeAbsent
                )
            )
            safeGross
        } else {
            safeAbsent
        }
    }

    fun normalizeDeductionType(rawType: String): String =
        rawType.trim().uppercase(Locale.US)

    /**
     * Unified deduction aggregation preserving 100% of legacy records:
     * - "ADVANCE", "advance", "Advance", " advance " -> advanceDeduction
     * - "APON_BAZAR", "apon_bazar", "Apon_Bazar" -> aponBazarDeduction
     * - legacy "DEDUCTION" or any unknown type -> otherDeduction (plus diagnostic, never silently lost)
     * - non-finite or negative amounts -> clamped to 0.0 with explicit diagnostics
     */
    fun auditDeductionsNormalized(
        deductions: List<DeductionCalcInput>
    ): ValidatedCalculationResult<DeductionTotals> {
        val diagnostics = mutableListOf<CalculationDiagnostic>()
        var advance = 0.0
        var aponBazar = 0.0
        var other = 0.0
        for (d in deductions) {
            val normalizedType = normalizeDeductionType(d.type)
            val amt = CalculationMath.validateNonNegativeInput("deduction.amount", d.amount, diagnostics)
            when (normalizedType) {
                "ADVANCE" -> advance += amt
                "APON_BAZAR" -> aponBazar += amt
                else -> {
                    other += amt
                    diagnostics.add(
                        CalculationDiagnostic(
                            field = "deduction.type",
                            kind = CalculationIssueKind.UNKNOWN_DEDUCTION_TYPE,
                            rawValue = amt,
                            rawText = normalizedType.ifBlank { "<BLANK>" }
                        )
                    )
                }
            }
        }
        val safeAdv = CalculationMath.validateFiniteResult("advanceDeduction", advance, diagnostics)
        val safeApon = CalculationMath.validateFiniteResult("aponBazarDeduction", aponBazar, diagnostics)
        val safeOther = CalculationMath.validateFiniteResult("otherDeduction", other, diagnostics)
        return ValidatedCalculationResult(
            value = DeductionTotals(
                advanceDeduction = safeAdv,
                aponBazarDeduction = safeApon,
                otherDeduction = safeOther
            ),
            diagnostics = diagnostics
        )
    }

    fun summarizeDeductionsNormalized(deductions: List<DeductionCalcInput>): DeductionTotals =
        auditDeductionsNormalized(deductions).value

    /**
     * Unified delegate preserving existing call sites while guaranteeing case-insensitive
     * normalization and zero silent loss of legacy "DEDUCTION" records.
     */
    fun summarizeMonthlyDeductionsStrict(deductions: List<DeductionCalcInput>): DeductionTotals =
        summarizeDeductionsNormalized(deductions)

    /**
     * Unified delegate preserving statement API compatibility without folding unknown types into ADVANCE.
     */
    fun summarizeStatementDeductionsAbs(deductions: List<DeductionCalcInput>): DeductionTotals =
        summarizeDeductionsNormalized(deductions)

    fun calculateStatementDeductionsTotal(deductions: List<DeductionCalcInput>): Double =
        summarizeDeductionsNormalized(deductions).total

    fun sumAllDeductionsRaw(deductions: List<DeductionCalcInput>): Double =
        summarizeDeductionsNormalized(deductions).total

    fun calculateRawTotalDeductions(
        absentDeduction: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double,
        otherDeduction: Double = 0.0
    ): Double = CalculationMath.finiteNonNegative(absentDeduction) +
        CalculationMath.finiteNonNegative(advanceDeduction) +
        CalculationMath.finiteNonNegative(aponBazarDeduction) +
        CalculationMath.finiteNonNegative(otherDeduction)

    fun calculateCappedTotalDeductions(
        grossSalary: Double,
        absentDeduction: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double,
        otherDeduction: Double = 0.0
    ): Double = capAbsentDeduction(absentDeduction, grossSalary) +
        CalculationMath.finiteNonNegative(advanceDeduction) +
        CalculationMath.finiteNonNegative(aponBazarDeduction) +
        CalculationMath.finiteNonNegative(otherDeduction)

    fun calculateTotalAllowancesAndExtras(
        attendanceBonus: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double,
        festivalBonus: Double
    ): Double = CalculationMath.finiteNonNegative(attendanceBonus) +
        CalculationMath.finiteNonNegative(nightBillTotal) +
        CalculationMath.finiteNonNegative(tiffinBillTotal) +
        CalculationMath.finiteNonNegative(totalPieceAmount) +
        CalculationMath.finiteNonNegative(festivalBonus)

    fun calculatePdfKpiTotalEarnings(
        totalEstimatedEarnings: Double,
        totalDeductionsKpi: Double
    ): Double = CalculationMath.finiteOrZero(totalEstimatedEarnings) +
        CalculationMath.finiteOrZero(totalDeductionsKpi)

    fun computePaySlipBreakdown(input: PaySlipBreakdownInput): PaySlipBreakdownResult {
        val safeGross = CalculationMath.finiteNonNegative(input.grossSalary)
        val effectiveAbsentDeduction = capAbsentDeduction(input.absentDeduction, safeGross)
        val totalDeductions = effectiveAbsentDeduction +
            CalculationMath.finiteNonNegative(input.advanceDeduction) +
            CalculationMath.finiteNonNegative(input.aponBazarDeduction) +
            CalculationMath.finiteNonNegative(input.otherDeduction)
        val grossEarnings = safeGross +
            CalculationMath.finiteNonNegative(input.totalOtAmount) +
            CalculationMath.finiteNonNegative(input.nightBillTotal) +
            CalculationMath.finiteNonNegative(input.tiffinBillTotal) +
            CalculationMath.finiteNonNegative(input.totalPieceAmount) +
            CalculationMath.finiteNonNegative(input.attendanceBonus) +
            CalculationMath.finiteNonNegative(input.festivalBonus)
        val totalDutyDays = input.regularDutyDays +
            input.dayShiftDays +
            input.nightShiftDays +
            input.holidayDutyDays
        return PaySlipBreakdownResult(
            grossEarnings = CalculationMath.finiteOrZero(grossEarnings),
            effectiveAbsentDeduction = effectiveAbsentDeduction,
            totalDeductions = CalculationMath.finiteOrZero(totalDeductions),
            netPayable = CalculationMath.finiteOrZero(input.totalEstimatedEarnings),
            totalDutyDays = totalDutyDays
        )
    }

    fun auditMonthlyDeductionsAndAbsentCap(
        grossSalary: Double,
        rawAbsentDeduction: Double,
        deductions: List<DeductionCalcInput>,
        totalOtAmount: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): ValidatedCalculationResult<MonthlyCalculationAudit> {
        val diagnostics = mutableListOf<CalculationDiagnostic>()
        val safeGross = CalculationMath.validateNonNegativeInput("grossSalary", grossSalary, diagnostics)
        val cappedAbsent = capAbsentDeduction(rawAbsentDeduction, safeGross, diagnostics)
        val dedAudit = auditDeductionsNormalized(deductions)
        diagnostics.addAll(dedAudit.diagnostics)
        val dTotals = dedAudit.value
        val totalDed = CalculationMath.validateFiniteResult(
            "totalDeductions",
            cappedAbsent + dTotals.advanceDeduction + dTotals.aponBazarDeduction + dTotals.otherDeduction,
            diagnostics
        )
        val rawNet = (safeGross - cappedAbsent) +
            CalculationMath.validateNonNegativeInput("totalOtAmount", totalOtAmount, diagnostics) +
            CalculationMath.validateNonNegativeInput("nightBillTotal", nightBillTotal, diagnostics) +
            CalculationMath.validateNonNegativeInput("tiffinBillTotal", tiffinBillTotal, diagnostics) +
            CalculationMath.validateNonNegativeInput("totalPieceAmount", totalPieceAmount, diagnostics) +
            CalculationMath.validateNonNegativeInput("attendanceBonus", attendanceBonus, diagnostics) +
            CalculationMath.validateNonNegativeInput("festivalBonus", festivalBonus, diagnostics) -
            dTotals.advanceDeduction -
            dTotals.aponBazarDeduction -
            dTotals.otherDeduction
        val safeNet = CalculationMath.validateFiniteResult("netEstimatedEarnings", rawNet, diagnostics)
        return ValidatedCalculationResult(
            value = MonthlyCalculationAudit(
                effectiveAbsentDeduction = cappedAbsent,
                deductionTotals = dTotals,
                totalDeductions = totalDed,
                netEstimatedEarnings = safeNet
            ),
            diagnostics = diagnostics
        )
    }

    fun calculatePersonalExpenseBreakdown(expenses: List<ExpenseEntryInput>): PersonalExpenseBreakdown {
        var total = 0.0
        var remittance = 0.0
        var savings = 0.0
        var living = 0.0
        for (e in expenses) {
            val amt = CalculationMath.finiteNonNegative(e.amount)
            total += amt
            when (e.category.trim().uppercase(Locale.US)) {
                "HOME_REMITTANCE" -> remittance += amt
                "SAVINGS" -> savings += amt
                else -> living += amt
            }
        }
        return PersonalExpenseBreakdown(
            totalAmount = CalculationMath.finiteOrZero(total),
            remittanceTotal = CalculationMath.finiteOrZero(remittance),
            savingsTotal = CalculationMath.finiteOrZero(savings),
            livingTotal = CalculationMath.finiteOrZero(living)
        )
    }

    fun calculateRemainingCash(
        factoryNetPay: Double,
        breakdown: PersonalExpenseBreakdown
    ): Double = CalculationMath.finiteOrZero(
        CalculationMath.finiteOrZero(factoryNetPay) -
            CalculationMath.finiteNonNegative(breakdown.remittanceTotal) -
            CalculationMath.finiteNonNegative(breakdown.savingsTotal) -
            CalculationMath.finiteNonNegative(breakdown.livingTotal)
    )
}
