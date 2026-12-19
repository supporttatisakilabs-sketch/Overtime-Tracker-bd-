package com.example.util

import kotlin.math.round

data class IncrementCalculationResult(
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

/**
 * Annual RMG Salary Increment Calculator:
 * - Supports statutory 5% (BD Labour Act / Minimum Wage Gazette), 9% tripartite RMG annual increment,
 *   or any custom percentage (0..100%).
 * - In Standard mode, auto-computes 50% House Rent, 1000 Medical, 730 Conveyance, 1500 Food, Gross, and Basic/104 OT rate.
 */
object IncrementCalculator {

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0

    fun calculate(
        currentBasicSalary: Double,
        incrementPercent: Double,
        isCustomSalary: Boolean = false,
        currentCustomOtRate: Double = 0.0
    ): IncrementCalculationResult {
        val safeBasic = currentBasicSalary.coerceAtLeast(0.0)
        val safePct = incrementPercent.coerceIn(0.0, 200.0)
        val multiplier = 1.0 + (safePct / 100.0)

        if (isCustomSalary) {
            val newBasic = round2(safeBasic * multiplier)
            val safeCustomOt = currentCustomOtRate.coerceAtLeast(0.0)
            val newOt = if (safeCustomOt > 0.0) round2(safeCustomOt * multiplier) else 0.0
            return IncrementCalculationResult(
                incrementPercent = safePct,
                currentBasic = safeBasic,
                newBasic = newBasic,
                basicIncrease = round2(newBasic - safeBasic),
                currentHouseRent = 0.0,
                newHouseRent = 0.0,
                currentGross = safeBasic,
                newGross = newBasic,
                grossIncrease = round2(newBasic - safeBasic),
                currentOtRate = safeCustomOt,
                newOtRate = newOt,
                otRateIncrease = round2(newOt - safeCustomOt),
                isCustomSalary = true
            )
        }

        val currentAuto = LaborLawCalculator.calculateAutoAllowances(safeBasic)
        val newBasic = round2(safeBasic * multiplier)
        val newAuto = LaborLawCalculator.calculateAutoAllowances(newBasic)

        return IncrementCalculationResult(
            incrementPercent = safePct,
            currentBasic = safeBasic,
            newBasic = newBasic,
            basicIncrease = round2(newBasic - safeBasic),
            currentHouseRent = round2(currentAuto.houseRent),
            newHouseRent = round2(newAuto.houseRent),
            currentGross = round2(currentAuto.grossSalary),
            newGross = round2(newAuto.grossSalary),
            grossIncrease = round2(newAuto.grossSalary - currentAuto.grossSalary),
            currentOtRate = round2(currentAuto.otHourlyRate),
            newOtRate = round2(newAuto.otHourlyRate),
            otRateIncrease = round2(newAuto.otHourlyRate - currentAuto.otHourlyRate),
            isCustomSalary = false
        )
    }
}
