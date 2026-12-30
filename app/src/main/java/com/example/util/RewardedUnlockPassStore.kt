package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Clock abstraction allowing deterministic dual-clock anti-tamper unit testing.
 */
interface UnlockPassClock {
    fun wallTimeMs(): Long
    fun elapsedRealtimeMs(): Long

    object SystemClockImpl : UnlockPassClock {
        override fun wallTimeMs(): Long = System.currentTimeMillis()
        override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
    }
}

/**
 * Persisted snapshot for the shared 30-minute Rewarded unlock pass.
 */
data class UnlockPassSnapshot(
    val grantWallMs: Long = 0L,
    val grantElapsedMs: Long = 0L,
    val durationMs: Long = 0L
)

/**
 * Pure, testable dual-clock anti-tamper evaluator for the 30-minute shared unlock pass.
 *
 * Defends against:
 * - Turning the device clock backward to gain free extra unlock time.
 * - Corrupting/extending duration past [MAX_PASS_DURATION_MS].
 * - Divergent wall-clock vs monotonic `elapsedRealtime()` adjustments while awake.
 *
 * Allows:
 * - Normal NTP adjustments within [CLOCK_SKEW_TOLERANCE_MS].
 * - Legitimate sleep/doze (`elapsedRealtime()` continues advancing during sleep).
 * - Device reboot (`elapsedRealtime()` resets below `grantElapsedMs`; wall-clock guard still enforces expiry).
 */
object UnlockPassPolicy {
    const val MAX_PASS_DURATION_MS = 30L * 60L * 1000L // 30 minutes
    const val CLOCK_SKEW_TOLERANCE_MS = 120_000L // 2 minutes tolerance for NTP sync

    sealed class Evaluation {
        data class Active(val remainingMs: Long) : Evaluation()
        data class Expired(val shouldClear: Boolean) : Evaluation()
    }

    fun evaluate(
        snapshot: UnlockPassSnapshot,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Evaluation {
        if (snapshot.grantWallMs <= 0L || snapshot.durationMs <= 0L) {
            return Evaluation.Expired(shouldClear = snapshot.grantWallMs != 0L || snapshot.durationMs != 0L)
        }
        // Never accept persisted durations exceeding the 30-minute hard cap
        if (snapshot.durationMs > MAX_PASS_DURATION_MS) {
            return Evaluation.Expired(shouldClear = true)
        }

        val wallElapsed = nowWallMs - snapshot.grantWallMs
        // Wall clock moved behind grant timestamp -> clear immediately (tamper or invalid state)
        if (wallElapsed < 0L) {
            return Evaluation.Expired(shouldClear = true)
        }

        val monoElapsed = if (snapshot.grantElapsedMs > 0L && nowElapsedMs >= snapshot.grantElapsedMs) {
            nowElapsedMs - snapshot.grantElapsedMs
        } else {
            -1L
        }

        if (monoElapsed >= 0L) {
            // While monotonic clock hasn't rebooted, reject backward wall-clock skew past tolerance
            if (wallElapsed + CLOCK_SKEW_TOLERANCE_MS < monoElapsed) {
                return Evaluation.Expired(shouldClear = true)
            }
            val effectiveElapsed = maxOf(wallElapsed, monoElapsed)
            val remaining = snapshot.durationMs - effectiveElapsed
            return if (remaining > 0L) {
                Evaluation.Active(remaining.coerceAtMost(MAX_PASS_DURATION_MS))
            } else {
                Evaluation.Expired(shouldClear = true)
            }
        }

        // Reboot fallback: elapsedRealtime reset, enforce strict wall-clock bounds
        val remaining = snapshot.durationMs - wallElapsed
        return if (remaining > 0L) {
            Evaluation.Active(remaining.coerceAtMost(MAX_PASS_DURATION_MS))
        } else {
            Evaluation.Expired(shouldClear = true)
        }
    }
}

/**
 * Shared 30-minute unlock pass store backed by a dedicated non-backed-up `SharedPreferences`
 * file (`rewarded_unlock_pass_prefs.xml`), intentionally excluded from `backup_rules.xml`
 * and `data_extraction_rules.xml` strict allowlists so restored backups never grant free access.
 */
class RewardedUnlockPassStore internal constructor(
    private val prefs: SharedPreferences,
    private val clock: UnlockPassClock = UnlockPassClock.SystemClockImpl
) {
    private val _remainingMs = MutableStateFlow(computeRemainingAndCleanIfNeeded())
    val remainingMs: StateFlow<Long> = _remainingMs.asStateFlow()

    private fun readSnapshot(): UnlockPassSnapshot {
        return try {
            UnlockPassSnapshot(
                grantWallMs = prefs.getLong(KEY_GRANT_WALL_MS, 0L),
                grantElapsedMs = prefs.getLong(KEY_GRANT_ELAPSED_MS, 0L),
                durationMs = prefs.getLong(KEY_DURATION_MS, 0L)
            )
        } catch (_: Exception) {
            UnlockPassSnapshot()
        }
    }

    private fun writeSnapshot(snapshot: UnlockPassSnapshot) {
        try {
            prefs.edit()
                .putLong(KEY_GRANT_WALL_MS, snapshot.grantWallMs)
                .putLong(KEY_GRANT_ELAPSED_MS, snapshot.grantElapsedMs)
                .putLong(KEY_DURATION_MS, snapshot.durationMs)
                .apply()
        } catch (_: Exception) {
            // Non-fatal: in-memory flow still reflects the current pass state safely
        }
    }

    fun clearPass() {
        try {
            prefs.edit()
                .remove(KEY_GRANT_WALL_MS)
                .remove(KEY_GRANT_ELAPSED_MS)
                .remove(KEY_DURATION_MS)
                .apply()
        } catch (_: Exception) {
            // Ignore storage errors
        }
        _remainingMs.value = 0L
    }

    fun grantPass(durationMs: Long = UnlockPassPolicy.MAX_PASS_DURATION_MS): Long {
        val clampedDuration = durationMs.coerceIn(0L, UnlockPassPolicy.MAX_PASS_DURATION_MS)
        if (clampedDuration <= 0L) {
            clearPass()
            return 0L
        }
        val snapshot = UnlockPassSnapshot(
            grantWallMs = clock.wallTimeMs(),
            grantElapsedMs = clock.elapsedRealtimeMs(),
            durationMs = clampedDuration
        )
        writeSnapshot(snapshot)
        _remainingMs.value = clampedDuration
        return clampedDuration
    }

    fun getRemainingMs(): Long {
        val rem = computeRemainingAndCleanIfNeeded()
        _remainingMs.value = rem
        return rem
    }

    fun hasActivePass(): Boolean = getRemainingMs() > 0L

    private fun computeRemainingAndCleanIfNeeded(): Long {
        val snapshot = readSnapshot()
        return when (
            val eval = UnlockPassPolicy.evaluate(
                snapshot = snapshot,
                nowWallMs = clock.wallTimeMs(),
                nowElapsedMs = clock.elapsedRealtimeMs()
            )
        ) {
            is UnlockPassPolicy.Evaluation.Active -> eval.remainingMs
            is UnlockPassPolicy.Evaluation.Expired -> {
                if (eval.shouldClear) {
                    try {
                        prefs.edit()
                            .remove(KEY_GRANT_WALL_MS)
                            .remove(KEY_GRANT_ELAPSED_MS)
                            .remove(KEY_DURATION_MS)
                            .apply()
                    } catch (_: Exception) {
                        // Ignore
                    }
                }
                0L
            }
        }
    }

    companion object {
        const val PREFS_NAME = "rewarded_unlock_pass_prefs"
        private const val KEY_GRANT_WALL_MS = "grant_wall_ms"
        private const val KEY_GRANT_ELAPSED_MS = "grant_elapsed_ms"
        private const val KEY_DURATION_MS = "duration_ms"

        @Volatile
        private var instance: RewardedUnlockPassStore? = null

        fun get(context: Context): RewardedUnlockPassStore {
            return instance ?: synchronized(this) {
                instance ?: RewardedUnlockPassStore(
                    prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ).also { instance = it }
            }
        }
    }
}
