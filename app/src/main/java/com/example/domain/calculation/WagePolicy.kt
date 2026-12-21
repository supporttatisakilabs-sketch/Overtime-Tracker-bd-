package com.example.domain.calculation

import kotlin.math.round

/**
 * Policy-as-Data: single immutable registry of statutory & financial constants used across the app.
 * Matches Bangladesh Labour Act 2006 (Sections 26, 27, 45-50, 108) and RMG Minimum Wage Draft 2026.
 */
object WagePolicy {
    const val STANDARD_MONTHLY_HOURS = 208.0 // 26 days * 8 hours
    const val OT_RATE_MULTIPLIER = 2.0       // Section 108: (Basic / 208) * 2
    const val HOUSE_RENT_RATE = 0.50         // 50% of Basic
    const val STANDARD_MEDICAL_ALLOWANCE = 1000.0
    const val STANDARD_CONVEYANCE_ALLOWANCE = 730.0
    const val STANDARD_FOOD_ALLOWANCE = 1500.0
    const val STANDARD_FIXED_ALLOWANCES =
        STANDARD_MEDICAL_ALLOWANCE + STANDARD_CONVEYANCE_ALLOWANCE + STANDARD_FOOD_ALLOWANCE // 3230.0
    const val GROSS_BASIC_DIVISOR = 1.0 + HOUSE_RENT_RATE // 1.5

    const val DAILY_WAGE_MONTH_DAYS = 30.0
    const val PERCENT_BASE = 100.0
    const val MONTHS_IN_YEAR = 12.0

    const val PAY_SLIP_MATCH_TOLERANCE = 5.0
    const val TARGET_EPSILON = 1e-6

    const val RESIGNATION_MIN_YEARS_SHORT = 5
    const val RESIGNATION_MIN_YEARS_LONG = 10
    const val RESIGNATION_DAYS_PER_YEAR_SHORT = 14
    const val RESIGNATION_DAYS_PER_YEAR_LONG = 30
    const val TERMINATION_MIN_YEARS = 1
    const val TERMINATION_DAYS_PER_YEAR = 30
    const val RESIGNATION_NOTICE_DAYS = 60
    const val TERMINATION_NOTICE_DAYS = 30

    const val MATERNITY_PRE_DELIVERY_DAYS = 56
    const val MATERNITY_POST_DELIVERY_DAYS = 56
    const val MATERNITY_TOTAL_DAYS = MATERNITY_PRE_DELIVERY_DAYS + MATERNITY_POST_DELIVERY_DAYS // 112
    const val MATERNITY_MAX_WORKED_DAYS_WINDOW = 93
    const val MAX_INCREMENT_PERCENT = 200.0
    const val MAX_BONUS_PERCENT = 200
    const val MAX_BONUS_SERVICE_MONTHS = 12

    // Punch-time OT policy constants
    const val MINUTES_PER_DAY = 1440
    const val MAX_MINUTE_OF_DAY = 1439
    const val NIGHT_SHIFT_START_MINUTES = 19 * 60
    const val NIGHT_BILL_CROSS_MIDNIGHT_OUT_MINUTES = 2 * 60
    const val NIGHT_BILL_LATE_OUT_MINUTES = 23 * 60
    const val TIFFIN_END_ABSOLUTE_MINUTES = 21 * 60
    const val TIFFIN_MIN_OT_MINUTES = 120
}

/**
 * Structured diagnostic kinds that explicitly distinguish invalid inputs
 * from invalid calculation results (e.g. finite overflow to Infinity) and policy adjustments.
 */
enum class CalculationIssueKind {
    INVALID_INPUT_NON_FINITE,
    INVALID_INPUT_NEGATIVE,
    INVALID_RESULT_NON_FINITE,
    UNKNOWN_DEDUCTION_TYPE,
    ABSENT_DEDUCTION_CAPPED
}

data class CalculationDiagnostic(
    val field: String,
    val kind: CalculationIssueKind,
    val rawValue: Double? = null,
    val rawText: String? = null
)

data class ValidatedCalculationResult<T>(
    val value: T,
    val diagnostics: List<CalculationDiagnostic> = emptyList()
) {
    val hasIssues: Boolean get() = diagnostics.isNotEmpty()
}

/**
 * Pure numeric helpers:
 * - Normalizes IEEE-754 negative zero (-0.0) to positive zero (+0.0).
 * - Valid finite inputs remain bit-identical to original formulas.
 * - Optional diagnostic collectors explicitly distinguish invalid inputs from invalid results.
 */
object CalculationMath {
    fun normalizeZero(value: Double): Double = if (value == 0.0) 0.0 else value

    fun finiteOrZero(value: Double): Double =
        if (value.isFinite()) normalizeZero(value) else 0.0

    fun finiteNonNegative(value: Double): Double =
        normalizeZero(finiteOrZero(value).coerceAtLeast(0.0))

    fun round2(value: Double): Double {
        val safe = finiteOrZero(value)
        val rounded = round(safe * 100.0) / 100.0
        return if (rounded.isFinite()) normalizeZero(rounded) else 0.0
    }

    fun validateFiniteInput(
        field: String,
        value: Double,
        diagnostics: MutableList<CalculationDiagnostic>
    ): Double {
        if (!value.isFinite()) {
            diagnostics.add(
                CalculationDiagnostic(
                    field = field,
                    kind = CalculationIssueKind.INVALID_INPUT_NON_FINITE,
                    rawValue = value
                )
            )
            return 0.0
        }
        return normalizeZero(value)
    }

    fun validateNonNegativeInput(
        field: String,
        value: Double,
        diagnostics: MutableList<CalculationDiagnostic>
    ): Double {
        val finite = validateFiniteInput(field, value, diagnostics)
        if (finite < 0.0) {
            diagnostics.add(
                CalculationDiagnostic(
                    field = field,
                    kind = CalculationIssueKind.INVALID_INPUT_NEGATIVE,
                    rawValue = finite
                )
            )
            return 0.0
        }
        return finite
    }

    fun validateFiniteResult(
        field: String,
        rawResult: Double,
        diagnostics: MutableList<CalculationDiagnostic>
    ): Double {
        if (!rawResult.isFinite()) {
            diagnostics.add(
                CalculationDiagnostic(
                    field = field,
                    kind = CalculationIssueKind.INVALID_RESULT_NON_FINITE,
                    rawValue = rawResult
                )
            )
            return 0.0
        }
        return normalizeZero(rawResult)
    }
}
