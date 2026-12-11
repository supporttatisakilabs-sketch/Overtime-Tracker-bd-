package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.round

data class MaternityBenefitResult(
    val isEligibleForPaidBenefit: Boolean,
    val leaveStartDate: String,      // EDD - 56 days (8 weeks pre-delivery)
    val expectedDeliveryDate: String,
    val rejoinDate: String,          // EDD + 56 days (8 weeks post-delivery)
    val totalLeaveDays: Int = 112,   // 16 weeks
    val dailyAverageWage: Double,
    val firstInstallmentAmount: Double,  // 8 weeks (56 days) pre-delivery
    val secondInstallmentAmount: Double, // 8 weeks (56 days) post-delivery
    val totalBenefitAmount: Double
)

/**
 * Bangladesh Labour Act, 2006 (Sections 45-50) Maternity Benefit Calculator:
 * - Total maternity leave: 16 weeks (112 days) = 8 weeks (56 days) before delivery + 8 weeks (56 days) after delivery.
 * - Section 46(2): Paid maternity benefit requires at least 6 months of continuous service immediately preceding delivery.
 * - Section 48: Daily average wage = Total wages earned in the last 3 months / Actual days worked in those 3 months.
 * - Payable in 2 equal installments: 56 days before delivery + 56 days after delivery.
 */
object MaternityBenefitCalculator {

    const val PRE_DELIVERY_DAYS = 56
    const val POST_DELIVERY_DAYS = 56
    const val TOTAL_MATERNITY_DAYS = PRE_DELIVERY_DAYS + POST_DELIVERY_DAYS

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0

    fun calculate(
        expectedDeliveryDate: String,
        threeMonthsTotalWages: Double,
        threeMonthsActualWorkedDays: Int,
        hasSixMonthsService: Boolean
    ): MaternityBenefitResult? {
        val cleanEdd = expectedDeliveryDate.trim()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val parsedEdd = try {
            sdf.parse(cleanEdd)
        } catch (_: Exception) {
            null
        } ?: return null

        val startCal = Calendar.getInstance().apply {
            time = parsedEdd
            add(Calendar.DAY_OF_MONTH, -PRE_DELIVERY_DAYS)
        }
        val rejoinCal = Calendar.getInstance().apply {
            time = parsedEdd
            add(Calendar.DAY_OF_MONTH, POST_DELIVERY_DAYS)
        }

        val safeWages = threeMonthsTotalWages.coerceAtLeast(0.0)
        val safeWorkedDays = threeMonthsActualWorkedDays.coerceIn(0, 93)
        val dailyWage = if (safeWorkedDays > 0 && safeWages > 0.0) {
            round2(safeWages / safeWorkedDays.toDouble())
        } else {
            0.0
        }

        val firstInstallment = if (hasSixMonthsService) round2(dailyWage * PRE_DELIVERY_DAYS) else 0.0
        val secondInstallment = if (hasSixMonthsService) round2(dailyWage * POST_DELIVERY_DAYS) else 0.0
        val total = round2(firstInstallment + secondInstallment)

        return MaternityBenefitResult(
            isEligibleForPaidBenefit = hasSixMonthsService,
            leaveStartDate = sdf.format(startCal.time),
            expectedDeliveryDate = cleanEdd,
            rejoinDate = sdf.format(rejoinCal.time),
            totalLeaveDays = TOTAL_MATERNITY_DAYS,
            dailyAverageWage = dailyWage,
            firstInstallmentAmount = firstInstallment,
            secondInstallmentAmount = secondInstallment,
            totalBenefitAmount = total
        )
    }
}
