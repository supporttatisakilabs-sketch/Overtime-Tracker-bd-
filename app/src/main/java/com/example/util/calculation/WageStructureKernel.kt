package com.example.util.calculation

import com.example.data.model.MonthlySalarySettings
import com.example.data.model.UserProfile
import com.example.util.AutoAllowanceResult

/**
 * Shared immutable financial breakdown when building a MonthlySalarySettings snapshot from a UserProfile.
 */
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

/**
 * Pure-Kotlin kernel for Basic <-> Gross wage structures, statutory allowances, and salary-configuration checks.
 * Zero Android, Compose, Room, or Firestore dependencies.
 */
object WageStructureKernel {

    fun calculateAutoAllowances(basicSalary: Double): AutoAllowanceResult {
        if (!basicSalary.isFinite() || basicSalary <= 0.0) {
            return AutoAllowanceResult(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val houseRent = basicSalary * WagePolicy.HOUSE_RENT_RATE
        val medical = WagePolicy.STANDARD_MEDICAL_ALLOWANCE
        val conveyance = WagePolicy.STANDARD_CONVEYANCE_ALLOWANCE
        val food = WagePolicy.STANDARD_FOOD_ALLOWANCE
        val gross = basicSalary + houseRent + medical + conveyance + food
        val otRate = OvertimeRateKernel.calculateStatutoryHourlyOtRate(basicSalary)

        return AutoAllowanceResult(
            basicSalary = basicSalary,
            houseRent = houseRent,
            medicalAllowance = medical,
            conveyanceAllowance = conveyance,
            foodAllowance = food,
            grossSalary = gross,
            otHourlyRate = otRate
        )
    }

    fun calculateFromGrossSalary(grossSalary: Double): AutoAllowanceResult {
        if (!grossSalary.isFinite() || grossSalary <= 0.0) {
            return AutoAllowanceResult(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val fixedAllowances = WagePolicy.STANDARD_FIXED_ALLOWANCES
        val basic = if (grossSalary > fixedAllowances) {
            (grossSalary - fixedAllowances) / WagePolicy.GROSS_BASIC_DIVISOR
        } else {
            grossSalary / WagePolicy.GROSS_BASIC_DIVISOR
        }
        val houseRent = basic * WagePolicy.HOUSE_RENT_RATE
        val medical = WagePolicy.STANDARD_MEDICAL_ALLOWANCE
        val conveyance = WagePolicy.STANDARD_CONVEYANCE_ALLOWANCE
        val food = WagePolicy.STANDARD_FOOD_ALLOWANCE
        val otRate = OvertimeRateKernel.calculateStatutoryHourlyOtRate(basic)

        return AutoAllowanceResult(
            basicSalary = basic,
            houseRent = houseRent,
            medicalAllowance = medical,
            conveyanceAllowance = conveyance,
            foodAllowance = food,
            grossSalary = grossSalary,
            otHourlyRate = otRate
        )
    }

    fun sumAllowances(
        houseRent: Double,
        medicalAllowance: Double,
        conveyanceAllowance: Double,
        foodAllowance: Double
    ): Double = houseRent + medicalAllowance + conveyanceAllowance + foodAllowance

    fun resolveGrossSalaryOrAuto(
        grossSalary: Double,
        basicSalary: Double
    ): Double {
        val safeBasic = CalculationMath.nonNegative(basicSalary)
        return when {
            grossSalary > 0.0 -> grossSalary
            safeBasic > 0.0 -> calculateAutoAllowances(safeBasic).grossSalary
            else -> 0.0
        }
    }

    fun resolveMonthlyAllowances(
        baseBasic: Double,
        isCustomSalary: Boolean,
        monthSnapshot: MonthlySalarySettings?
    ): AutoAllowanceResult {
        if (baseBasic <= 0.0 || isCustomSalary) {
            return AutoAllowanceResult(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        if (monthSnapshot != null && monthSnapshot.houseRent > 0.0) {
            val totalAllowances = sumAllowances(
                monthSnapshot.houseRent,
                monthSnapshot.medicalAllowance,
                monthSnapshot.conveyanceAllowance,
                monthSnapshot.foodAllowance
            )
            return AutoAllowanceResult(
                basicSalary = baseBasic,
                houseRent = monthSnapshot.houseRent,
                medicalAllowance = monthSnapshot.medicalAllowance,
                conveyanceAllowance = monthSnapshot.conveyanceAllowance,
                foodAllowance = monthSnapshot.foodAllowance,
                grossSalary = baseBasic + totalAllowances,
                otHourlyRate = monthSnapshot.hourlyOtRate
            )
        }
        return calculateAutoAllowances(baseBasic)
    }

    fun resolveMonthlyGrossSalary(
        baseBasic: Double,
        allowancesTotal: Double,
        monthSnapshot: MonthlySalarySettings?
    ): Double {
        return when {
            monthSnapshot != null && monthSnapshot.grossSalary > 0.0 -> monthSnapshot.grossSalary
            baseBasic > 0.0 -> baseBasic + allowancesTotal
            else -> 0.0
        }
    }

    fun computeSnapshotWageBreakdown(profile: UserProfile): SnapshotWageBreakdown {
        val otRate = OvertimeRateKernel.getHourlyOtRate(profile)
        val autoResult = if (!profile.isCustomSalary && profile.basicSalary > 0.0) {
            calculateAutoAllowances(profile.basicSalary)
        } else {
            null
        }
        val allowancesTotal = if (autoResult != null) {
            sumAllowances(
                autoResult.houseRent,
                autoResult.medicalAllowance,
                autoResult.conveyanceAllowance,
                autoResult.foodAllowance
            )
        } else {
            0.0
        }
        val gross = if (profile.basicSalary > 0.0) profile.basicSalary + allowancesTotal else 0.0
        val includeAllowances = !profile.isCustomSalary && profile.basicSalary > 0.0
        return SnapshotWageBreakdown(
            basicSalary = profile.basicSalary,
            houseRent = if (includeAllowances) (autoResult?.houseRent ?: 0.0) else 0.0,
            medicalAllowance = if (includeAllowances) (autoResult?.medicalAllowance ?: 0.0) else 0.0,
            conveyanceAllowance = if (includeAllowances) (autoResult?.conveyanceAllowance ?: 0.0) else 0.0,
            foodAllowance = if (includeAllowances) (autoResult?.foodAllowance ?: 0.0) else 0.0,
            allowancesTotal = allowancesTotal,
            grossSalary = gross,
            hourlyOtRate = otRate,
            isCustomSalary = profile.isCustomSalary,
            customOtRate = profile.customOtRate
        )
    }

    fun computeDisplayGross(profile: UserProfile): Double {
        return when {
            profile.isCustomSalary -> profile.basicSalary
            profile.basicSalary > 0.0 -> calculateAutoAllowances(profile.basicSalary).grossSalary
            else -> 0.0
        }
    }

    fun isSalaryConfigured(profile: UserProfile): Boolean {
        val displayGross = computeDisplayGross(profile)
        val effectiveHourlyOtRate = if (profile.isCustomSalary) {
            profile.customOtRate
        } else if (profile.basicSalary > 0.0) {
            calculateAutoAllowances(profile.basicSalary).otHourlyRate
        } else {
            0.0
        }
        return displayGross > 0.0 || effectiveHourlyOtRate > 0.0
    }

    fun isSnapshotSalaryConfigured(snapshot: MonthlySalarySettings): Boolean {
        return snapshot.basicSalary > 0.0 || snapshot.hourlyOtRate > 0.0 || snapshot.customOtRate > 0.0
    }
}
