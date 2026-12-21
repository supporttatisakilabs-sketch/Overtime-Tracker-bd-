package com.example.domain.calculation

/**
 * Pure-Kotlin kernel for Basic <-> Gross wage structures, statutory allowances, and salary-configuration checks.
 */
object WageStructureKernel {

    fun calculateAutoAllowances(basicSalary: Double): AllowanceBreakdown {
        val safe = CalculationMath.finiteOrZero(basicSalary)
        if (safe <= 0.0) {
            return AllowanceBreakdown(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val houseRent = safe * WagePolicy.HOUSE_RENT_RATE
        val medical = WagePolicy.STANDARD_MEDICAL_ALLOWANCE
        val conveyance = WagePolicy.STANDARD_CONVEYANCE_ALLOWANCE
        val food = WagePolicy.STANDARD_FOOD_ALLOWANCE
        val gross = safe + houseRent + medical + conveyance + food
        val otRate = OvertimeRateKernel.calculateStatutoryHourlyOtRate(safe)

        return AllowanceBreakdown(
            basicSalary = safe,
            houseRent = houseRent,
            medicalAllowance = medical,
            conveyanceAllowance = conveyance,
            foodAllowance = food,
            grossSalary = gross,
            otHourlyRate = otRate
        )
    }

    fun calculateFromGrossSalary(grossSalary: Double): AllowanceBreakdown {
        val safe = CalculationMath.finiteOrZero(grossSalary)
        if (safe <= 0.0) {
            return AllowanceBreakdown(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val fixedAllowances = WagePolicy.STANDARD_FIXED_ALLOWANCES
        val basic = if (safe > fixedAllowances) {
            (safe - fixedAllowances) / WagePolicy.GROSS_BASIC_DIVISOR
        } else {
            safe / WagePolicy.GROSS_BASIC_DIVISOR
        }
        val houseRent = basic * WagePolicy.HOUSE_RENT_RATE
        val medical = WagePolicy.STANDARD_MEDICAL_ALLOWANCE
        val conveyance = WagePolicy.STANDARD_CONVEYANCE_ALLOWANCE
        val food = WagePolicy.STANDARD_FOOD_ALLOWANCE
        val otRate = OvertimeRateKernel.calculateStatutoryHourlyOtRate(basic)

        return AllowanceBreakdown(
            basicSalary = basic,
            houseRent = houseRent,
            medicalAllowance = medical,
            conveyanceAllowance = conveyance,
            foodAllowance = food,
            grossSalary = safe,
            otHourlyRate = otRate
        )
    }

    fun sumAllowances(
        houseRent: Double,
        medicalAllowance: Double,
        conveyanceAllowance: Double,
        foodAllowance: Double
    ): Double = CalculationMath.finiteOrZero(houseRent) +
        CalculationMath.finiteOrZero(medicalAllowance) +
        CalculationMath.finiteOrZero(conveyanceAllowance) +
        CalculationMath.finiteOrZero(foodAllowance)

    fun resolveGrossSalaryOrAuto(
        grossSalary: Double,
        basicSalary: Double
    ): Double {
        val safeGross = CalculationMath.finiteOrZero(grossSalary)
        val safeBasic = CalculationMath.finiteNonNegative(basicSalary)
        return when {
            safeGross > 0.0 -> safeGross
            safeBasic > 0.0 -> calculateAutoAllowances(safeBasic).grossSalary
            else -> 0.0
        }
    }

    fun resolveMonthlyAllowances(
        baseBasic: Double,
        isCustomSalary: Boolean,
        monthSnapshot: SalarySnapshotInput?
    ): AllowanceBreakdown {
        val safeBasic = CalculationMath.finiteOrZero(baseBasic)
        if (safeBasic <= 0.0 || isCustomSalary) {
            return AllowanceBreakdown(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        if (monthSnapshot != null && CalculationMath.finiteOrZero(monthSnapshot.houseRent) > 0.0) {
            val hr = CalculationMath.finiteOrZero(monthSnapshot.houseRent)
            val med = CalculationMath.finiteOrZero(monthSnapshot.medicalAllowance)
            val conv = CalculationMath.finiteOrZero(monthSnapshot.conveyanceAllowance)
            val food = CalculationMath.finiteOrZero(monthSnapshot.foodAllowance)
            val totalAllowances = sumAllowances(hr, med, conv, food)
            return AllowanceBreakdown(
                basicSalary = safeBasic,
                houseRent = hr,
                medicalAllowance = med,
                conveyanceAllowance = conv,
                foodAllowance = food,
                grossSalary = safeBasic + totalAllowances,
                otHourlyRate = CalculationMath.finiteOrZero(monthSnapshot.hourlyOtRate)
            )
        }
        return calculateAutoAllowances(safeBasic)
    }

    fun resolveMonthlyGrossSalary(
        baseBasic: Double,
        allowancesTotal: Double,
        monthSnapshot: SalarySnapshotInput?
    ): Double {
        val safeBasic = CalculationMath.finiteOrZero(baseBasic)
        val safeAllowances = CalculationMath.finiteOrZero(allowancesTotal)
        val snapGross = monthSnapshot?.let { CalculationMath.finiteOrZero(it.grossSalary) } ?: 0.0
        return when {
            snapGross > 0.0 -> snapGross
            safeBasic > 0.0 -> safeBasic + safeAllowances
            else -> 0.0
        }
    }

    fun computeSnapshotWageBreakdown(profile: WageProfileInput): SnapshotWageBreakdown {
        val safeBasic = CalculationMath.finiteOrZero(profile.basicSalary)
        val safeCustomOt = CalculationMath.finiteOrZero(profile.customOtRate)
        val otRate = OvertimeRateKernel.getHourlyOtRate(profile)
        val autoResult = if (!profile.isCustomSalary && safeBasic > 0.0) {
            calculateAutoAllowances(safeBasic)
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
        val gross = if (safeBasic > 0.0) safeBasic + allowancesTotal else 0.0
        val includeAllowances = !profile.isCustomSalary && safeBasic > 0.0
        return SnapshotWageBreakdown(
            basicSalary = safeBasic,
            houseRent = if (includeAllowances) (autoResult?.houseRent ?: 0.0) else 0.0,
            medicalAllowance = if (includeAllowances) (autoResult?.medicalAllowance ?: 0.0) else 0.0,
            conveyanceAllowance = if (includeAllowances) (autoResult?.conveyanceAllowance ?: 0.0) else 0.0,
            foodAllowance = if (includeAllowances) (autoResult?.foodAllowance ?: 0.0) else 0.0,
            allowancesTotal = allowancesTotal,
            grossSalary = gross,
            hourlyOtRate = otRate,
            isCustomSalary = profile.isCustomSalary,
            customOtRate = safeCustomOt
        )
    }

    fun computeDisplayGross(profile: WageProfileInput): Double {
        val safeBasic = CalculationMath.finiteOrZero(profile.basicSalary)
        return when {
            profile.isCustomSalary -> safeBasic
            safeBasic > 0.0 -> calculateAutoAllowances(safeBasic).grossSalary
            else -> 0.0
        }
    }

    fun isSalaryConfigured(profile: WageProfileInput): Boolean {
        val displayGross = computeDisplayGross(profile)
        val effectiveHourlyOtRate = if (profile.isCustomSalary) {
            CalculationMath.finiteOrZero(profile.customOtRate)
        } else if (CalculationMath.finiteOrZero(profile.basicSalary) > 0.0) {
            calculateAutoAllowances(profile.basicSalary).otHourlyRate
        } else {
            0.0
        }
        return displayGross > 0.0 || effectiveHourlyOtRate > 0.0
    }

    fun isSnapshotSalaryConfigured(snapshot: SalarySnapshotInput): Boolean {
        return CalculationMath.finiteOrZero(snapshot.basicSalary) > 0.0 ||
            CalculationMath.finiteOrZero(snapshot.hourlyOtRate) > 0.0 ||
            CalculationMath.finiteOrZero(snapshot.customOtRate) > 0.0
    }
}
