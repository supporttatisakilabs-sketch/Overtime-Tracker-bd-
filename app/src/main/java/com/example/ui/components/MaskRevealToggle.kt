package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.util.LaborLawCalculator
import com.example.util.MaskCardState
import com.example.util.MaskRevealController
import com.example.util.MaskedCardKey
import com.example.util.RewardedUnlockProvider

/**
 * Remembers a [MaskRevealController] bound to the current composition scope and lifecycle.
 * Automatically re-masks all sensitive cards whenever the host moves to `ON_PAUSE` or `ON_STOP`
 * (while preserving any active 30-minute shared unlock pass).
 */
@Composable
fun rememberMaskRevealController(
    revealDurationMs: Long = MaskRevealController.DEFAULT_REVEAL_DURATION_MS,
    unlockProvider: RewardedUnlockProvider = RewardedUnlockProvider.FreePeek,
    isStrictGateActive: Boolean = false,
    activePassRemainingProvider: (() -> Long)? = null,
    onUnlockRequired: ((MaskedCardKey) -> Unit)? = null
): MaskRevealController {
    val scope = rememberCoroutineScope()
    val controller = remember(scope, revealDurationMs, unlockProvider, isStrictGateActive, activePassRemainingProvider, onUnlockRequired) {
        MaskRevealController(
            scope = scope,
            defaultRevealDurationMs = revealDurationMs,
            unlockProvider = unlockProvider,
            isStrictGateActive = isStrictGateActive,
            activePassRemainingProvider = activePassRemainingProvider,
            onUnlockRequired = onUnlockRequired
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                controller.hideAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.release()
        }
    }
    return controller
}

/**
 * Accessible 48dp eye-icon toggle button with a subtle circular countdown ring when revealed
 * or when a 30-minute Rewarded unlock pass is active. Never shrinks its interactive touch target
 * below Material 3's 48dp minimum.
 */
@Composable
fun MaskRevealEyeButton(
    state: MaskCardState,
    isBnDigits: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val contentDesc = when {
        state.isRevealed && state.remainingMs > 60_000L -> {
            val minsStr = LaborLawCalculator.formatNumber(state.remainingMinutesCeil.toDouble(), isBnDigits, 0)
            stringResource(R.string.mask_hide_cd_min_fmt, minsStr)
        }
        state.isRevealed -> {
            val secsStr = LaborLawCalculator.formatNumber(state.remainingSecondsCeil.toDouble(), isBnDigits, 0)
            stringResource(R.string.mask_hide_cd_fmt, secsStr)
        }
        state.hasActivePass -> stringResource(R.string.mask_reveal_pass_active_cd)
        state.isStrictGateActive -> stringResource(R.string.mask_reveal_locked_cd)
        else -> stringResource(R.string.mask_reveal_cd)
    }
    val showRing = state.isRevealed || state.hasActivePass
    val ringColor = if (state.isRevealed) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    }
    val trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val iconTint = when {
        state.isRevealed -> MaterialTheme.colorScheme.primary
        state.hasActivePass -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    IconButton(
        onClick = onToggle,
        modifier = modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center
        ) {
            if (showRing) {
                Canvas(modifier = Modifier.size(30.dp)) {
                    val strokePx = 2.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * state.progressFraction,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
            Icon(
                imageVector = if (state.isRevealed) {
                    Icons.Rounded.Visibility
                } else {
                    Icons.Rounded.VisibilityOff
                },
                contentDescription = contentDesc,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

/**
 * Replaces the TalkBack semantics with a safe hidden-value announcement while masked
 * so screen readers never speak real hidden amounts or day counts.
 */
@Composable
fun Modifier.maskedAccessibility(
    isRevealed: Boolean,
    hiddenDescription: String = stringResource(R.string.mask_hidden_value_cd)
): Modifier = if (isRevealed) {
    this
} else {
    this.clearAndSetSemantics {
        contentDescription = hiddenDescription
    }
}

/**
 * Smooth, layout-safe crossfade between masked placeholders and revealed values (< 200ms).
 */
@Composable
fun MaskedTextTransition(
    isRevealed: Boolean,
    maskedText: String,
    revealedText: String,
    modifier: Modifier = Modifier,
    content: @Composable (displayText: String, revealed: Boolean) -> Unit
) {
    AnimatedContent(
        targetState = isRevealed,
        transitionSpec = {
            fadeIn(animationSpec = tween(durationMillis = 160)) togetherWith
                fadeOut(animationSpec = tween(durationMillis = 120))
        },
        modifier = modifier,
        label = "masked_text_transition"
    ) { revealed ->
        content(if (revealed) revealedText else maskedText, revealed)
    }
}
