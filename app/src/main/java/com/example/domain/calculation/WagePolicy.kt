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
}

/**
 * Pure numeric helpers:
 * - Valid finite inputs remain bit-identical to original formulas.
 * - Non-finite inputs (NaN, +Infinity, -Infinity) safely return 0.0 so invalid numbers never propagate.
 */
object CalculationMath {
    fun finiteOrZero(value: Double): Double = if (value.isFinite()) value else 0.0

    fun finiteNonNegative(value: Double): Double = finiteOrZero(value).coerceAtLeast(0.0)

    fun round2(value: Double): Double {
        val safe = finiteOrZero(value)
        return round(safe * 100.0) / 100.0
    }
}
