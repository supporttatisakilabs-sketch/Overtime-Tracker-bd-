package com.example.util.calculation

import com.example.data.model.MonthlySalarySettings
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.TargetBreakdown

/**
 * Pure-Kotlin kernel for OT rates (Section 108), OT earnings, rate-resolution policies,
 * piece-rate totals, night/tiffin bill totals, and OT target projections.
 * Preserves each caller's exact fallback priority via explicitly named functions.
 */
object OvertimeRateKernel {

    /**
     * Bangladesh Labor Act 2006 (Section 108):
     * Regular hourly rate = Basic / 208
     * Overtime hourly rate = (Basic / 208) * 2
     */
    fun calculateStatutoryHourlyOtRate(basicSalary: Double): Double {
        if (!basicSalary.isFinite() || basicSalary <= 0.0) return 0.0
        return (basicSalary / WagePolicy.STANDARD_MONTHLY_HOURS) * WagePolicy.OT_RATE_MULTIPLIER
    }

    fun getHourlyOtRate(profile: UserProfile): Double {
        return if (profile.isCustomSalary) {
            if (profile.customOtRate > 0.0) profile.customOtRate else 0.0
        } else {
            calculateStatutoryHourlyOtRate(profile.basicSalary)
        }
    }

    fun resolveEffectiveHourlyOtRate(
        profile: UserProfile,
        monthSnapshot: MonthlySalarySettings?
    ): Double {
        return if (monthSnapshot != null && (monthSnapshot.hourlyOtRate > 0.0 || monthSnapshot.isCustomSalary || monthSnapshot.updatedAt > 0L)) {
            monthSnapshot.hourlyOtRate
        } else {
            getHourlyOtRate(profile)
        }
    }

    fun resolveHourlyRateForSnapshotOrFallback(
        monthSnapshot: MonthlySalarySettings?,
        fallbackRate: Double
    ): Double {
        if (monthSnapshot == null) return fallbackRate
        return when {
            monthSnapshot.isCustomSalary && monthSnapshot.customOtRate > 0.0 -> monthSnapshot.customOtRate
            monthSnapshot.hourlyOtRate > 0.0 -> monthSnapshot.hourlyOtRate
            monthSnapshot.basicSalary > 0.0 -> calculateStatutoryHourlyOtRate(monthSnapshot.basicSalary)
            else -> fallbackRate
        }
    }

    fun resolveRecordHourlyOtRate(
        isRunningOrFutureMonth: Boolean,
        monthHourlyOtRate: Double,
        recordHourlyRateSnapshot: Double
    ): Double {
        return if (isRunningOrFutureMonth) {
            monthHourlyOtRate
        } else if (recordHourlyRateSnapshot > 0.0) {
            recordHourlyRateSnapshot
        } else {
            monthHourlyOtRate
        }
    }

    fun resolveDateRangeRecordOtRate(
        recordHourlyRateSnapshot: Double,
        monthSnapshot: MonthlySalarySettings?,
        profileFallbackRate: Double
    ): Double {
        return if (recordHourlyRateSnapshot > 0.0) {
            recordHourlyRateSnapshot
        } else {
            resolveHourlyRateForSnapshotOrFallback(monthSnapshot, profileFallbackRate)
        }
    }

    fun resolveSearchRecordOtRate(
        recordHourlyRateSnapshot: Double,
        hourlyRateFallback: Double
    ): Double {
        return if (recordHourlyRateSnapshot > 0.0) recordHourlyRateSnapshot else hourlyRateFallback
    }

    fun calculateOtAmount(hours: Double, hourlyRate: Double): Double {
        return hours * hourlyRate
    }

    fun calculateStatementRowOtAmount(
        isAbsent: Boolean,
        isLeaveOrOff: Boolean,
        isZeroOtHoliday: Boolean,
        otHours: Double,
        rate: Double,
        fallbackCalculatedAmount: Double
    ): Double {
        return if (isAbsent || ((isLeaveOrOff || isZeroOtHoliday) && otHours <= 0.0)) {
            0.0
        } else if (rate > 0.0) {
            calculateOtAmount(otHours, rate)
        } else {
            fallbackCalculatedAmount
        }
    }

    fun calculatePieceRateAmount(pieceCount: Int, ratePerPiece: Double): Double {
        return pieceCount * ratePerPiece
    }

    fun calculateBillTotal(count: Int, ratePerUnit: Double): Double {
        return count * ratePerUnit
    }

    fun calculateTargetBreakdown(
        targetHours: Double,
        currentOtHours: Double,
        totalOtAmount: Double,
        hourlyOtRate: Double
    ): TargetBreakdown {
        val safeOtHours = currentOtHours.coerceAtLeast(0.0)
        val safeTotalAmount = totalOtAmount.coerceAtLeast(0.0)
        if (targetHours <= 0.0) {
            return TargetBreakdown(
                isTargetCompleted = false,
                remainingTargetHours = 0.0,
                targetAchievedHours = safeOtHours,
                targetAchievedAmount = safeTotalAmount,
                extraOtHoursBeyondTarget = 0.0,
                extraOtAmountBeyondTarget = 0.0
            )
        }
        val eps = WagePolicy.TARGET_EPSILON
        val isCompleted = (targetHours - safeOtHours) <= eps
        if (!isCompleted) {
            val remaining = (targetHours - safeOtHours).coerceAtLeast(0.0)
            return TargetBreakdown(
                isTargetCompleted = false,
                remainingTargetHours = if (remaining <= eps) 0.0 else remaining,
                targetAchievedHours = safeOtHours,
                targetAchievedAmount = safeTotalAmount,
                extraOtHoursBeyondTarget = 0.0,
                extraOtAmountBeyondTarget = 0.0
            )
        }
        val cappedTargetAmount = if (hourlyOtRate > 0.0) {
            minOf(targetHours * hourlyOtRate, safeTotalAmount)
        } else {
            0.0
        }
        val rawExtraHours = (safeOtHours - targetHours).coerceAtLeast(0.0)
        val extraHours = if (rawExtraHours <= eps) 0.0 else rawExtraHours
        val rawExtraAmount = if (extraHours > 0.0) {
            (safeTotalAmount - cappedTargetAmount).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val extraAmount = if (rawExtraAmount <= eps) 0.0 else rawExtraAmount
        return TargetBreakdown(
            isTargetCompleted = true,
            remainingTargetHours = 0.0,
            targetAchievedHours = targetHours,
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
        if (targetHours <= 0.0) return totalEstimatedEarnings
        val remainingHours = (targetHours - currentOtHours).coerceAtLeast(0.0)
        val remainingOtEarnings = if (hourlyOtRate > 0.0) remainingHours * hourlyOtRate else 0.0
        return totalEstimatedEarnings + remainingOtEarnings
    }
}
