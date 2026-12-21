package com.example.domain.calculation

/**
 * Pure-Kotlin kernel for OT rates (Section 108), OT earnings, rate-resolution modes,
 * OT list totals, piece-rate totals, bill totals, and OT target projections.
 */
object OvertimeRateKernel {

    /**
     * Bangladesh Labor Act 2006 (Section 108):
     * Regular hourly rate = Basic / 208
     * Overtime hourly rate = (Basic / 208) * 2
     */
    fun calculateStatutoryHourlyOtRate(basicSalary: Double): Double {
        val safe = CalculationMath.finiteOrZero(basicSalary)
        if (safe <= 0.0) return 0.0
        return (safe / WagePolicy.STANDARD_MONTHLY_HOURS) * WagePolicy.OT_RATE_MULTIPLIER
    }

    fun getHourlyOtRate(profile: WageProfileInput): Double {
        return if (profile.isCustomSalary) {
            val safeOt = CalculationMath.finiteOrZero(profile.customOtRate)
            if (safeOt > 0.0) safeOt else 0.0
        } else {
            calculateStatutoryHourlyOtRate(profile.basicSalary)
        }
    }

    fun resolveEffectiveHourlyOtRate(
        profile: WageProfileInput,
        monthSnapshot: SalarySnapshotInput?
    ): Double {
        val snapRate = monthSnapshot?.let { CalculationMath.finiteOrZero(it.hourlyOtRate) } ?: 0.0
        return if (monthSnapshot != null && (snapRate > 0.0 || monthSnapshot.isCustomSalary || monthSnapshot.updatedAt > 0L)) {
            snapRate
        } else {
            getHourlyOtRate(profile)
        }
    }

    fun resolveHourlyRateForSnapshotOrFallback(
        monthSnapshot: SalarySnapshotInput?,
        fallbackRate: Double
    ): Double {
        val safeFallback = CalculationMath.finiteOrZero(fallbackRate)
        if (monthSnapshot == null) return safeFallback
        val customRate = CalculationMath.finiteOrZero(monthSnapshot.customOtRate)
        val hourlyRate = CalculationMath.finiteOrZero(monthSnapshot.hourlyOtRate)
        val basic = CalculationMath.finiteOrZero(monthSnapshot.basicSalary)
        return when {
            monthSnapshot.isCustomSalary && customRate > 0.0 -> customRate
            hourlyRate > 0.0 -> hourlyRate
            basic > 0.0 -> calculateStatutoryHourlyOtRate(basic)
            else -> safeFallback
        }
    }

    fun resolveRecordHourlyOtRate(
        isRunningOrFutureMonth: Boolean,
        monthHourlyOtRate: Double,
        recordHourlyRateSnapshot: Double
    ): Double {
        val safeMonthRate = CalculationMath.finiteOrZero(monthHourlyOtRate)
        val safeRecordRate = CalculationMath.finiteOrZero(recordHourlyRateSnapshot)
        return if (isRunningOrFutureMonth) {
            safeMonthRate
        } else if (safeRecordRate > 0.0) {
            safeRecordRate
        } else {
            safeMonthRate
        }
    }

    fun resolveDateRangeRecordOtRate(
        recordHourlyRateSnapshot: Double,
        monthSnapshot: SalarySnapshotInput?,
        profileFallbackRate: Double
    ): Double {
        val safeRecordRate = CalculationMath.finiteOrZero(recordHourlyRateSnapshot)
        return if (safeRecordRate > 0.0) {
            safeRecordRate
        } else {
            resolveHourlyRateForSnapshotOrFallback(monthSnapshot, profileFallbackRate)
        }
    }

    fun resolveSearchRecordOtRate(
        recordHourlyRateSnapshot: Double,
        hourlyRateFallback: Double
    ): Double {
        val safeRecordRate = CalculationMath.finiteOrZero(recordHourlyRateSnapshot)
        val safeFallback = CalculationMath.finiteOrZero(hourlyRateFallback)
        return if (safeRecordRate > 0.0) safeRecordRate else safeFallback
    }

    fun calculateOtAmount(hours: Double, hourlyRate: Double): Double {
        val safeHours = CalculationMath.finiteOrZero(hours)
        val safeRate = CalculationMath.finiteOrZero(hourlyRate)
        return safeHours * safeRate
    }

    fun calculateStatementRowOtAmount(
        isAbsent: Boolean,
        isLeaveOrOff: Boolean,
        isZeroOtHoliday: Boolean,
        otHours: Double,
        rate: Double,
        fallbackCalculatedAmount: Double
    ): Double {
        val safeHours = CalculationMath.finiteOrZero(otHours)
        val safeRate = CalculationMath.finiteOrZero(rate)
        val safeFallback = CalculationMath.finiteOrZero(fallbackCalculatedAmount)
        return if (isAbsent || ((isLeaveOrOff || isZeroOtHoliday) && safeHours <= 0.0)) {
            0.0
        } else if (safeRate > 0.0) {
            calculateOtAmount(safeHours, safeRate)
        } else {
            safeFallback
        }
    }

    fun sumOtHours(records: List<OtRecordCalcInput>): Double {
        var total = 0.0
        for (rec in records) {
            total += CalculationMath.finiteOrZero(rec.otHours)
        }
        return total
    }

    fun summarizeOtListTotals(
        records: List<OtRecordCalcInput>,
        isRunningOrFutureMonth: Boolean,
        monthHourlyOtRate: Double
    ): OtListTotals {
        var totalHours = 0.0
        var totalAmount = 0.0
        for (rec in records) {
            val h = CalculationMath.finiteOrZero(rec.otHours)
            totalHours += h
            val itemRate = resolveRecordHourlyOtRate(
                isRunningOrFutureMonth = isRunningOrFutureMonth,
                monthHourlyOtRate = monthHourlyOtRate,
                recordHourlyRateSnapshot = rec.hourlyRateSnapshot
            )
            totalAmount += calculateOtAmount(h, itemRate)
        }
        return OtListTotals(totalHours = totalHours, totalAmount = totalAmount)
    }

    fun calculatePieceRateAmount(pieceCount: Int, ratePerPiece: Double): Double {
        return pieceCount * CalculationMath.finiteOrZero(ratePerPiece)
    }

    fun summarizePieceRateTotals(
        records: List<PieceRateCalcInput>,
        clampNegativeValues: Boolean = false
    ): PieceRateTotals {
        var totalPieces = 0
        var totalAmount = 0.0
        for (rec in records) {
            val count = if (clampNegativeValues) rec.pieceCount.coerceAtLeast(0) else rec.pieceCount
            val amount = if (clampNegativeValues) {
                CalculationMath.finiteNonNegative(rec.totalAmount)
            } else {
                CalculationMath.finiteOrZero(rec.totalAmount)
            }
            totalPieces += count
            totalAmount += amount
        }
        return PieceRateTotals(totalPieces = totalPieces, totalAmount = totalAmount)
    }

    fun calculateBillTotal(count: Int, ratePerUnit: Double): Double {
        return count * CalculationMath.finiteOrZero(ratePerUnit)
    }

    fun calculateTargetBreakdown(
        targetHours: Double,
        currentOtHours: Double,
        totalOtAmount: Double,
        hourlyOtRate: Double
    ): TargetBreakdownResult {
        val safeTarget = CalculationMath.finiteOrZero(targetHours)
        val safeOtHours = CalculationMath.finiteNonNegative(currentOtHours)
        val safeTotalAmount = CalculationMath.finiteNonNegative(totalOtAmount)
        val safeRate = CalculationMath.finiteOrZero(hourlyOtRate)
        if (safeTarget <= 0.0) {
            return TargetBreakdownResult(
                isTargetCompleted = false,
                remainingTargetHours = 0.0,
                targetAchievedHours = safeOtHours,
                targetAchievedAmount = safeTotalAmount,
                extraOtHoursBeyondTarget = 0.0,
                extraOtAmountBeyondTarget = 0.0
            )
        }
        val eps = WagePolicy.TARGET_EPSILON
        val isCompleted = (safeTarget - safeOtHours) <= eps
        if (!isCompleted) {
            val remaining = (safeTarget - safeOtHours).coerceAtLeast(0.0)
            return TargetBreakdownResult(
                isTargetCompleted = false,
                remainingTargetHours = if (remaining <= eps) 0.0 else remaining,
                targetAchievedHours = safeOtHours,
                targetAchievedAmount = safeTotalAmount,
                extraOtHoursBeyondTarget = 0.0,
                extraOtAmountBeyondTarget = 0.0
            )
        }
        val cappedTargetAmount = if (safeRate > 0.0) {
            minOf(safeTarget * safeRate, safeTotalAmount)
        } else {
            0.0
        }
        val rawExtraHours = (safeOtHours - safeTarget).coerceAtLeast(0.0)
        val extraHours = if (rawExtraHours <= eps) 0.0 else rawExtraHours
        val rawExtraAmount = if (extraHours > 0.0) {
            (safeTotalAmount - cappedTargetAmount).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val extraAmount = if (rawExtraAmount <= eps) 0.0 else rawExtraAmount
        return TargetBreakdownResult(
            isTargetCompleted = true,
            remainingTargetHours = 0.0,
            targetAchievedHours = safeTarget,
            targetAchievedAmount = cappedTargetAmount,
            extraOtHoursBeyondTarget = extraHours,
            extraOtAmountBeyondTarget = extraAmount
        )
    }

    fun calculateProjectedTotalAtTarget(
        totalEstimatedEarnings: Double,
        targetHours: Double,
        currentOtHours: Double,
        hourlyOtRate: Double
    ): Double {
        val safeTotal = CalculationMath.finiteOrZero(totalEstimatedEarnings)
        val safeTarget = CalculationMath.finiteOrZero(targetHours)
        val safeHours = CalculationMath.finiteOrZero(currentOtHours)
        val safeRate = CalculationMath.finiteOrZero(hourlyOtRate)
        if (safeTarget <= 0.0) return safeTotal
        val remainingHours = (safeTarget - safeHours).coerceAtLeast(0.0)
        val remainingOtEarnings = if (safeRate > 0.0) remainingHours * safeRate else 0.0
        return safeTotal + remainingOtEarnings
    }
}
