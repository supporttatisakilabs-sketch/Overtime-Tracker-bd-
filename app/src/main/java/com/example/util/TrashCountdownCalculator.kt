package com.example.util

import java.util.Locale

data class TrashCountdownResult(
    val remainingMillis: Long,
    val hours: Int,
    val minutes: Int,
    val seconds: Int,
    val formattedHms: String,
    val isExpired: Boolean
)

object TrashCountdownCalculator {

    const val RETENTION_MILLIS: Long = 24L * 60L * 60L * 1000L // 24 hours in ms

    fun calculateRemaining(
        deletedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        isBnDigits: Boolean = false
    ): TrashCountdownResult {
        val rawRemaining = if (deletedAtMillis <= 0L) {
            0L
        } else {
            (deletedAtMillis + RETENTION_MILLIS) - nowMillis
        }
        val clampedRemaining = rawRemaining.coerceIn(0L, RETENTION_MILLIS)
        val isExpired = clampedRemaining <= 0L
        // Ceil partial seconds while > 0ms so the UI never shows 00:00:00 before expiration.
        val displaySecondsTotal = if (clampedRemaining <= 0L) {
            0L
        } else {
            (clampedRemaining + 999L) / 1000L
        }
        val hours = (displaySecondsTotal / 3600L).toInt()
        val minutes = ((displaySecondsTotal % 3600L) / 60L).toInt()
        val seconds = (displaySecondsTotal % 60L).toInt()
        val rawHms = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        val localizedHms = if (isBnDigits) LaborLawCalculator.toBengaliDigits(rawHms) else rawHms
        return TrashCountdownResult(
            remainingMillis = clampedRemaining,
            hours = hours,
            minutes = minutes,
            seconds = seconds,
            formattedHms = localizedHms,
            isExpired = isExpired
        )
    }
}
