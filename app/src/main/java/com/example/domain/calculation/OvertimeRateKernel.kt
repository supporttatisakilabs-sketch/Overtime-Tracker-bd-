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
        return auditOtAmount(hours, hourlyRate).value
    }

    /**
     * Diagnostic-aware OT amount calculation separating invalid inputs (NaN/±Infinity/negative)
     * from invalid calculation results (e.g. finite multiplication overflowing to +Infinity).
     */
    fun auditOtAmount(hours: Double, hourlyRate: Double): ValidatedCalculationResult<Double> {
        val diagnostics = mutableListOf<CalculationDiagnostic>()
        val safeHours = CalculationMath.validateFiniteInput("otHours", hours, diagnostics)
        val safeRate = CalculationMath.validateFiniteInput("hourlyRate", hourlyRate, diagnostics)
        if (diagnostics.isNotEmpty()) {
            return ValidatedCalculationResult(0.0, diagnostics)
        }
        val result = CalculationMath.validateFiniteResult("otAmount", safeHours * safeRate, diagnostics)
        return ValidatedCalculationResult(result, diagnostics)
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

    fun summarizeStatementOtTotals(rows: List<StatementOtRowCalcInput>): StatementOtTotals {
        var totalHours = 0.0
        var totalAmount = 0.0
        for (row in rows) {
            val safeHours = CalculationMath.finiteOrZero(row.otHours)
            val include = (!row.isAbsent && !row.isLeaveOrOff && !row.isZeroOtHoliday) ||
                (row.isLeaveOrOff && safeHours > 0.0)
            if (include) {
                totalHours += safeHours
                totalAmount += calculateStatementRowOtAmount(
                    isAbsent = row.isAbsent,
                    isLeaveOrOff = row.isLeaveOrOff,
                    isZeroOtHoliday = row.isZeroOtHoliday,
                    otHours = safeHours,
                    rate = row.rate,
                    fallbackCalculatedAmount = row.fallbackCalculatedAmount
                )
            }
        }
        return StatementOtTotals(
            totalOtHours = CalculationMath.finiteOrZero(totalHours),
            totalOtAmount = CalculationMath.finiteOrZero(totalAmount)
        )
    }

    fun calculateNightTiffinBillTotals(
        records: List<OtRecordCalcInput>,
        fallbackNightRate: Double,
        fallbackTiffinRate: Double
    ): NightTiffinBillTotals {
        val safeFallbackNight = CalculationMath.finiteNonNegative(fallbackNightRate)
        val safeFallbackTiffin = CalculationMath.finiteNonNegative(fallbackTiffinRate)
        var nightCount = 0
        var tiffinCount = 0
        var nightTotal = 0.0
        var tiffinTotal = 0.0
        for (rec in records) {
            val snap = rec.monthSnapshot
            if (rec.hasNightBill) {
                nightCount += 1
                val snapNight = snap?.let { CalculationMath.finiteNonNegative(it.nightBillRate) } ?: 0.0
                nightTotal += if (snap != null && snapNight > 0.0) snapNight else safeFallbackNight
            }
            if (rec.hasTiffinBill) {
                tiffinCount += 1
                val snapTiffin = snap?.let { CalculationMath.finiteNonNegative(it.tiffinBillRate) } ?: 0.0
                tiffinTotal += if (snap != null && snapTiffin > 0.0) snapTiffin else safeFallbackTiffin
            }
        }
        return NightTiffinBillTotals(
            nightBillCount = nightCount,
            nightBillTotal = CalculationMath.finiteOrZero(nightTotal),
            tiffinBillCount = tiffinCount,
            tiffinBillTotal = CalculationMath.finiteOrZero(tiffinTotal)
        )
    }

    fun calculatePunchOt(
        inMinutes: Int,
        outMinutes: Int,
        breakMinutes: Int,
        regularDutyMinutes: Int,
        isHolidayOrWeeklyOff: Boolean
    ): PunchOtCalcResult {
        val safeIn = inMinutes.coerceIn(0, WagePolicy.MAX_MINUTE_OF_DAY)
        val safeOut = outMinutes.coerceIn(0, WagePolicy.MAX_MINUTE_OF_DAY)
        val safeBreak = breakMinutes.coerceAtLeast(0)
        val safeDuty = if (isHolidayOrWeeklyOff) 0 else regularDutyMinutes.coerceAtLeast(0)

        val isCrossMidnight = safeOut < safeIn
        val totalSpan = when {
            safeOut > safeIn -> safeOut - safeIn
            safeOut < safeIn -> (WagePolicy.MINUTES_PER_DAY - safeIn) + safeOut
            else -> 0
        }

        val hasValidSpan = totalSpan > 0 && totalSpan > safeBreak
        val netWorked = (totalSpan - safeBreak).coerceAtLeast(0)
        val otMinutes = (netWorked - safeDuty).coerceAtLeast(0)
        val otHours = CalculationMath.round2(otMinutes / 60.0)

        val suggestNightShift = isCrossMidnight || safeIn >= WagePolicy.NIGHT_SHIFT_START_MINUTES
        val suggestNightBill = hasValidSpan && (
            suggestNightShift ||
                (isCrossMidnight && safeOut >= WagePolicy.NIGHT_BILL_CROSS_MIDNIGHT_OUT_MINUTES) ||
                safeOut >= WagePolicy.NIGHT_BILL_LATE_OUT_MINUTES
            )
        val endAbsoluteMinutes = safeIn + totalSpan
        val suggestTiffinBill = hasValidSpan && !suggestNightShift && (
            endAbsoluteMinutes >= WagePolicy.TIFFIN_END_ABSOLUTE_MINUTES ||
                otMinutes >= WagePolicy.TIFFIN_MIN_OT_MINUTES
            )

        return PunchOtCalcResult(
            inMinutes = safeIn,
            outMinutes = safeOut,
            breakMinutes = safeBreak,
            regularDutyMinutes = safeDuty,
            totalSpanMinutes = totalSpan,
            netWorkedMinutes = netWorked,
            otMinutes = otMinutes,
            otHours = otHours,
            isCrossMidnight = isCrossMidnight,
            suggestNightShift = suggestNightShift,
            suggestNightBill = suggestNightBill,
            suggestTiffinBill = suggestTiffinBill,
            hasValidSpan = hasValidSpan
        )
    }

    fun sumOtHours(records: List<OtRecordCalcInput>): Double {
        var total = 0.0
        for (rec in records) {
            total += CalculationMath.finiteOrZero(rec.otHours)
        }
        return CalculationMath.finiteOrZero(total)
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
        return OtListTotals(
            totalHours = CalculationMath.finiteOrZero(totalHours),
            totalAmount = CalculationMath.finiteOrZero(totalAmount)
        )
    }

    fun calculatePieceRateAmount(pieceCount: Int, ratePerPiece: Double): Double {
        val safeCount = pieceCount.coerceAtLeast(0)
        return CalculationMath.finiteOrZero(safeCount * CalculationMath.finiteNonNegative(ratePerPiece))
    }

    fun auditPieceRateTotals(
        records: List<PieceRateCalcInput>
    ): ValidatedCalculationResult<PieceRateTotals> {
        val diagnostics = mutableListOf<CalculationDiagnostic>()
        var totalPieces = 0
        var totalAmount = 0.0
        for (rec in records) {
            val count = if (rec.pieceCount < 0) {
                diagnostics.add(
                    CalculationDiagnostic(
                        field = "pieceCount",
                        kind = CalculationIssueKind.INVALID_INPUT_NEGATIVE,
                        rawValue = rec.pieceCount.toDouble()
                    )
                )
                0
            } else {
                rec.pieceCount
            }
            val amount = CalculationMath.validateNonNegativeInput("pieceTotalAmount", rec.totalAmount, diagnostics)
            totalPieces += count
            totalAmount += amount
        }
        val safeTotal = CalculationMath.validateFiniteResult("pieceTotalAmount", totalAmount, diagnostics)
        return ValidatedCalculationResult(
            value = PieceRateTotals(totalPieces = totalPieces, totalAmount = safeTotal),
            diagnostics = diagnostics
        )
    }

    fun summarizePieceRateTotals(
        records: List<PieceRateCalcInput>,
        clampNegativeValues: Boolean = true
    ): PieceRateTotals {
        if (clampNegativeValues) {
            return auditPieceRateTotals(records).value
        }
        var totalPieces = 0
        var totalAmount = 0.0
        for (rec in records) {
            totalPieces += rec.pieceCount
            totalAmount += CalculationMath.finiteOrZero(rec.totalAmount)
        }
        return PieceRateTotals(
            totalPieces = totalPieces,
            totalAmount = CalculationMath.finiteOrZero(totalAmount)
        )
    }

    fun calculateBillTotal(count: Int, ratePerUnit: Double): Double {
        return CalculationMath.finiteOrZero(count.coerceAtLeast(0) * CalculationMath.finiteNonNegative(ratePerUnit))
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
