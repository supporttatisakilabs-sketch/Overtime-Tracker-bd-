package com.example.util

import com.example.util.calculation.CalculationEngine
import com.example.util.calculation.WagePolicy
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class MaternityBenefitResult(
    val isEligibleForPaidBenefit: Boolean,
    val leaveStartDate: String,      // EDD - 56 days (8 weeks pre-delivery)
    val expectedDeliveryDate: String,
    val rejoinDate: String,          // EDD + 56 days (8 weeks post-delivery)
    val totalLeaveDays: Int = WagePolicy.MATERNITY_TOTAL_DAYS,
    val dailyAverageWage: Double,
    val firstInstallmentAmount: Double,  // 8 weeks (56 days) pre-delivery
    val secondInstallmentAmount: Double, // 8 weeks (56 days) post-delivery
    val totalBenefitAmount: Double
)

/**
 * Bangladesh Labour Act, 2006 (Sections 45-50) Maternity Benefit Calculator.
 * Monetary calculations delegate directly to [CalculationEngine.calculateMaternityMonetary].
 */
object MaternityBenefitCalculator {

    const val PRE_DELIVERY_DAYS = WagePolicy.MATERNITY_PRE_DELIVERY_DAYS
    const val POST_DELIVERY_DAYS = WagePolicy.MATERNITY_POST_DELIVERY_DAYS
    const val TOTAL_MATERNITY_DAYS = WagePolicy.MATERNITY_TOTAL_DAYS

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

        val monetary = CalculationEngine.calculateMaternityMonetary(
            threeMonthsTotalWages = threeMonthsTotalWages,
            threeMonthsActualWorkedDays = threeMonthsActualWorkedDays,
            hasSixMonthsService = hasSixMonthsService
        )

        return MaternityBenefitResult(
            isEligibleForPaidBenefit = hasSixMonthsService,
            leaveStartDate = sdf.format(startCal.time),
            expectedDeliveryDate = cleanEdd,
            rejoinDate = sdf.format(rejoinCal.time),
            totalLeaveDays = TOTAL_MATERNITY_DAYS,
            dailyAverageWage = monetary.dailyAverageWage,
            firstInstallmentAmount = monetary.firstInstallmentAmount,
            secondInstallmentAmount = monetary.secondInstallmentAmount,
            totalBenefitAmount = monetary.totalBenefitAmount
        )
    }
}
