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
    val totalDurationMs: Long = MaskRevealController.DEFAULT_REVEAL_DURATION_MS,
    val isPassBacked: Boolean = false,
    val hasActivePass: Boolean = false,
    val isStrictGateActive: Boolean = false,
    val passRemainingMs: Long = 0L
) {
    val progressFraction: Float
        get() = when {
            isRevealed && totalDurationMs > 0L ->
                (remainingMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            !isRevealed && hasActivePass && passRemainingMs > 0L ->
                (passRemainingMs.toFloat() / UnlockPassPolicy.MAX_PASS_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val remainingSecondsCeil: Int
        get() = if (!isRevealed || remainingMs <= 0L) {
            0
        } else {
            ((remainingMs + 999L) / 1000L).toInt()
        }

    val remainingMinutesCeil: Int
        get() = if (!isRevealed || remainingMs <= 0L) {
            0
        } else {
            ((remainingMs + 59_999L) / 60_000L).toInt()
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
 * Keep disabled/no-op for free 3-second peeks; attach a dedicated Rewarded Ad unit
 * (separate from Banner/Interstitial IDs) granting a 30-minute shared unlock pass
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
 * Central, lifecycle-aware controller managing auto-hide reveal timers for sensitive Home cards.
 *
 * - When [isStrictGateActive] is `false` (default): grants an immediate 3-second free peek.
 * - When [isStrictGateActive] is `true`: requires an active 30-minute shared unlock pass
 *   (no free peek); if missing/expired, invokes [onUnlockRequired] to show the opt-in prompt
 *   (online only). `hideAll()` (`ON_PAUSE` / `ON_STOP`) immediately masks visible values
 *   while preserving the active 30-minute pass.
 */
class MaskRevealController(
    private val scope: CoroutineScope,
    val defaultRevealDurationMs: Long = DEFAULT_REVEAL_DURATION_MS,
    private val tickIntervalMs: Long = DEFAULT_TICK_INTERVAL_MS,
    private val unlockProvider: RewardedUnlockProvider = RewardedUnlockProvider.FreePeek,
    private val isStrictGateActive: Boolean = false,
    private val activePassRemainingProvider: (() -> Long)? = null,
    private val onUnlockRequired: ((MaskedCardKey) -> Unit)? = null
) {
    private val _states = MutableStateFlow(
        MaskedCardKey.entries.associateWith {
            buildMaskedState(passRemainingMs = currentPassRemainingMs())
        }
    )
    val states: StateFlow<Map<MaskedCardKey, MaskCardState>> = _states.asStateFlow()

    private val activeJobs = mutableMapOf<MaskedCardKey, Job>()

    private fun currentPassRemainingMs(): Long {
        return activePassRemainingProvider?.invoke()?.coerceAtLeast(0L) ?: 0L
    }

    private fun buildMaskedState(passRemainingMs: Long = currentPassRemainingMs()): MaskCardState {
        return MaskCardState(
            isRevealed = false,
            remainingMs = 0L,
            totalDurationMs = defaultRevealDurationMs,
            isPassBacked = false,
            hasActivePass = passRemainingMs > 0L,
            isStrictGateActive = isStrictGateActive,
            passRemainingMs = passRemainingMs
        )
    }

    /**
     * Synchronizes the active 30-minute pass badge/ring across all cards without forcing
     * masked values to reveal. If a pass expires while cards are open, re-masks them cleanly.
     */
    fun syncPassRemaining(passRemainingMs: Long) {
        val safeRem = passRemainingMs.coerceAtLeast(0L)
        if (isStrictGateActive && safeRem <= 0L) {
            val anyPassRevealed = _states.value.values.any { it.isRevealed && it.isPassBacked }
            if (anyPassRevealed) {
                hideAll()
                return
            }
        }
        _states.update { current ->
            current.mapValues { (_, cardState) ->
                if (cardState.isRevealed && cardState.isPassBacked) {
                    cardState.copy(
                        hasActivePass = safeRem > 0L,
                        passRemainingMs = safeRem,
                        remainingMs = minOf(cardState.remainingMs, safeRem)
                    )
                } else {
                    cardState.copy(
                        hasActivePass = safeRem > 0L,
                        passRemainingMs = safeRem,
                        isStrictGateActive = isStrictGateActive
                    )
                }
            }
        }
    }

    fun stateFor(key: MaskedCardKey): MaskCardState =
        _states.value[key] ?: buildMaskedState()

    fun isRevealed(key: MaskedCardKey): Boolean = stateFor(key).isRevealed

    /**
     * Toggles [key]: hides immediately if already revealed, reveals immediately if a 30-minute
     * pass is active, triggers [onUnlockRequired] in strict gated mode when no pass exists,
     * or falls back to [unlockProvider] (default 3-second free peek).
     */
    fun onToggle(key: MaskedCardKey) {
        if (isRevealed(key)) {
            hide(key)
            return
        }
        if (isStrictGateActive) {
            val passRem = currentPassRemainingMs()
            if (passRem > 0L) {
                reveal(
                    key = key,
                    durationMs = passRem,
                    isPassBacked = true,
                    ringTotalDurationMs = UnlockPassPolicy.MAX_PASS_DURATION_MS
                )
            } else {
                onUnlockRequired?.invoke(key)
            }
            return
        }
        cancelJob(key)
        activeJobs[key] = scope.launch {
            val decision = unlockProvider.requestUnlock(key)
            if (decision is MaskUnlockDecision.Allow) {
                val safeDuration = decision.durationMs.coerceAtLeast(tickIntervalMs)
                runCountdown(
                    key = key,
                    durationMs = safeDuration,
                    isPassBacked = false,
                    ringTotalDurationMs = safeDuration
                )
            } else {
                updateCardState(key, buildMaskedState())
                activeJobs.remove(key)
            }
        }
    }

    /**
     * Immediately reveals [key] for [durationMs], cancelling any prior timer for [key].
     */
    fun reveal(
        key: MaskedCardKey,
        durationMs: Long = defaultRevealDurationMs,
        isPassBacked: Boolean = false,
        ringTotalDurationMs: Long = if (isPassBacked) UnlockPassPolicy.MAX_PASS_DURATION_MS else durationMs
    ) {
        cancelJob(key)
        val safeDuration = durationMs.coerceAtLeast(tickIntervalMs)
        val safeTotal = ringTotalDurationMs.coerceAtLeast(safeDuration)
        activeJobs[key] = scope.launch {
            runCountdown(
                key = key,
                durationMs = safeDuration,
                isPassBacked = isPassBacked,
                ringTotalDurationMs = safeTotal
            )
        }
    }

    /**
     * Immediately re-masks [key] and cancels its active countdown job without clearing any 30m pass.
     */
    fun hide(key: MaskedCardKey) {
        cancelJob(key)
        updateCardState(key, buildMaskedState())
    }

    /**
     * Immediately re-masks every card and cancels all countdown jobs while preserving any
     * active 30-minute pass. Safe to invoke from `ON_PAUSE`, `ON_STOP`, or navigation teardown.
     */
    fun hideAll() {
        val keys = activeJobs.keys.toList()
        keys.forEach { cancelJob(it) }
        val passRem = currentPassRemainingMs()
        _states.value = MaskedCardKey.entries.associateWith {
            buildMaskedState(passRemainingMs = passRem)
        }
    }

    /**
     * Releases all active timers when the owning composable or ViewModel leaves scope.
     */
    fun release() {
        hideAll()
    }

    private suspend fun runCountdown(
        key: MaskedCardKey,
        durationMs: Long,
        isPassBacked: Boolean,
        ringTotalDurationMs: Long
    ) {
        val stepInterval = if (isPassBacked) PASS_TICK_INTERVAL_MS else tickIntervalMs
        var remaining = durationMs
        updateCardState(
            key,
            MaskCardState(
                isRevealed = true,
                remainingMs = remaining,
                totalDurationMs = ringTotalDurationMs,
                isPassBacked = isPassBacked,
                hasActivePass = isPassBacked || currentPassRemainingMs() > 0L,
                isStrictGateActive = isStrictGateActive,
                passRemainingMs = if (isPassBacked) remaining else currentPassRemainingMs()
            )
        )
        try {
            while (remaining > 0L && scope.isActive) {
                val step = minOf(stepInterval, remaining)
                delay(step)
                remaining = if (isPassBacked && activePassRemainingProvider != null) {
                    activePassRemainingProvider.invoke().coerceAtLeast(0L)
                } else {
                    (remaining - step).coerceAtLeast(0L)
                }
                if (remaining > 0L) {
                    updateCardState(
                        key,
                        MaskCardState(
                            isRevealed = true,
                            remainingMs = remaining,
                            totalDurationMs = ringTotalDurationMs,
                            isPassBacked = isPassBacked,
                            hasActivePass = isPassBacked || currentPassRemainingMs() > 0L,
                            isStrictGateActive = isStrictGateActive,
                            passRemainingMs = if (isPassBacked) remaining else currentPassRemainingMs()
                        )
                    )
                }
            }
        } finally {
            updateCardState(key, buildMaskedState())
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
        const val PASS_TICK_INTERVAL_MS = 1_000L
        const val DEBUG_REWARDED_TEST_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

        const val MASK_SHORT = "••"
        const val MASK_MEDIUM = "•••"
        const val MASK_CURRENCY = "৳ ••••"
    }
}
