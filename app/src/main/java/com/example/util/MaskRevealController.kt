package com.example.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Cards whose sensitive totals, day counts, and currency amounts are masked by default
 * and temporarily revealed for [MaskRevealController.DEFAULT_REVEAL_DURATION_MS] via an eye toggle.
 */
enum class MaskedCardKey {
    EARNED_LEAVE,
    LEAVE_BALANCE,
    PERSONAL_EXPENSE
}

/**
 * Immutable UI state for a single masked card.
 */
data class MaskCardState(
    val isRevealed: Boolean = false,
    val remainingMs: Long = 0L,
    val totalDurationMs: Long = MaskRevealController.DEFAULT_REVEAL_DURATION_MS
) {
    val progressFraction: Float
        get() = if (!isRevealed || totalDurationMs <= 0L) {
            0f
        } else {
            (remainingMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
        }

    val remainingSecondsCeil: Int
        get() = if (!isRevealed || remainingMs <= 0L) {
            0
        } else {
            ((remainingMs + 999L) / 1000L).toInt()
        }
}

/**
 * Result returned by an optional future [RewardedUnlockProvider].
 * Today the default provider allows an immediate free 3-second peek with zero ads.
 */
sealed class MaskUnlockDecision {
    data class Allow(val durationMs: Long = MaskRevealController.DEFAULT_REVEAL_DURATION_MS) : MaskUnlockDecision()
    data object Deny : MaskUnlockDecision()
}

/**
 * Future-ready pluggable gate for OT Admin `RemoteFlagsConfig.rewardedAdsEnabled`.
 * Keep disabled/no-op for free 3-second peeks; later attach a dedicated Rewarded Ad unit
 * (separate from Banner/Interstitial IDs) granting a longer session/30-minute unlock
 * only after `onUserEarnedReward` fires.
 */
fun interface RewardedUnlockProvider {
    suspend fun requestUnlock(key: MaskedCardKey): MaskUnlockDecision

    companion object {
        val FreePeek = RewardedUnlockProvider {
            MaskUnlockDecision.Allow(MaskRevealController.DEFAULT_REVEAL_DURATION_MS)
        }
    }
}

/**
 * Central, lifecycle-aware controller managing independent 3-second auto-hide reveal timers
 * for sensitive Home cards. Cancels any prior timer on rapid taps to prevent race conditions
 * and clears every active reveal immediately when [hideAll] is invoked (e.g. `ON_PAUSE` / `ON_STOP`).
 */
class MaskRevealController(
    private val scope: CoroutineScope,
    val defaultRevealDurationMs: Long = DEFAULT_REVEAL_DURATION_MS,
    private val tickIntervalMs: Long = DEFAULT_TICK_INTERVAL_MS,
    private val unlockProvider: RewardedUnlockProvider = RewardedUnlockProvider.FreePeek
) {
    private val _states = MutableStateFlow(
        MaskedCardKey.entries.associateWith {
            MaskCardState(totalDurationMs = defaultRevealDurationMs)
        }
    )
    val states: StateFlow<Map<MaskedCardKey, MaskCardState>> = _states.asStateFlow()

    private val activeJobs = mutableMapOf<MaskedCardKey, Job>()

    fun stateFor(key: MaskedCardKey): MaskCardState =
        _states.value[key] ?: MaskCardState(totalDurationMs = defaultRevealDurationMs)

    fun isRevealed(key: MaskedCardKey): Boolean = stateFor(key).isRevealed

    /**
     * Toggles [key]: hides immediately if already revealed, otherwise requests reveal via
     * [unlockProvider] and starts a fresh auto-hide countdown.
     */
    fun onToggle(key: MaskedCardKey) {
        if (isRevealed(key)) {
            hide(key)
            return
        }
        cancelJob(key)
        activeJobs[key] = scope.launch {
            val decision = unlockProvider.requestUnlock(key)
            if (decision is MaskUnlockDecision.Allow) {
                val safeDuration = decision.durationMs.coerceAtLeast(tickIntervalMs)
                runCountdown(key, safeDuration)
            } else {
                updateCardState(key, MaskCardState(totalDurationMs = defaultRevealDurationMs))
                activeJobs.remove(key)
            }
        }
    }

    /**
     * Immediately reveals [key] for [durationMs], cancelling any prior timer for [key].
     */
    fun reveal(key: MaskedCardKey, durationMs: Long = defaultRevealDurationMs) {
        cancelJob(key)
        val safeDuration = durationMs.coerceAtLeast(tickIntervalMs)
        activeJobs[key] = scope.launch {
            runCountdown(key, safeDuration)
        }
    }

    /**
     * Immediately re-masks [key] and cancels its active countdown job.
     */
    fun hide(key: MaskedCardKey) {
        cancelJob(key)
        updateCardState(key, MaskCardState(totalDurationMs = defaultRevealDurationMs))
    }

    /**
     * Immediately re-masks every card and cancels all countdown jobs.
     * Safe to invoke from `ON_PAUSE`, `ON_STOP`, or navigation teardown.
     */
    fun hideAll() {
        val keys = activeJobs.keys.toList()
        keys.forEach { cancelJob(it) }
        _states.value = MaskedCardKey.entries.associateWith {
            MaskCardState(totalDurationMs = defaultRevealDurationMs)
        }
    }

    /**
     * Releases all active timers when the owning composable or ViewModel leaves scope.
     */
    fun release() {
        hideAll()
    }

    private suspend fun runCountdown(key: MaskedCardKey, durationMs: Long) {
        var remaining = durationMs
        updateCardState(
            key,
            MaskCardState(
                isRevealed = true,
                remainingMs = remaining,
                totalDurationMs = durationMs
            )
        )
        try {
            while (remaining > 0L && scope.isActive) {
                val step = minOf(tickIntervalMs, remaining)
                delay(step)
                remaining = (remaining - step).coerceAtLeast(0L)
                if (remaining > 0L) {
                    updateCardState(
                        key,
                        MaskCardState(
                            isRevealed = true,
                            remainingMs = remaining,
                            totalDurationMs = durationMs
                        )
                    )
                }
            }
        } finally {
            updateCardState(key, MaskCardState(totalDurationMs = defaultRevealDurationMs))
            activeJobs.remove(key)
        }
    }

    private fun cancelJob(key: MaskedCardKey) {
        activeJobs.remove(key)?.cancel()
    }

    private fun updateCardState(key: MaskedCardKey, newState: MaskCardState) {
        _states.update { current ->
            current + (key to newState)
        }
    }

    companion object {
        const val DEFAULT_REVEAL_DURATION_MS = 3_000L
        const val DEFAULT_TICK_INTERVAL_MS = 100L
        const val DEBUG_REWARDED_TEST_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

        const val MASK_SHORT = "••"
        const val MASK_MEDIUM = "•••"
        const val MASK_CURRENCY = "৳ ••••"
    }
}
