package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R

sealed class RewardedSheetUiState {
    data object Ready : RewardedSheetUiState()
    data object Loading : RewardedSheetUiState()
    data object Offline : RewardedSheetUiState()
    data class NoFillError(val debugHint: String? = null) : RewardedSheetUiState()
}

/**
 * Opt-in Material 3 ModalBottomSheet matching the exact approved wireframe:
 * - Drag handle
 * - Tonal pill (`◈ 30m`)
 * - Title (`Unlock Access`) & subtitle (`30 minutes of access`)
 * - 3-column equal-weight strip (`Leave Earned`, `Leave Balance`, `Sent / Spent`)
 * - 52dp primary CTA (`▶ Watch Ad to Unlock` / inline spinner / `Retry`)
 * - 48dp `Not now` text button
 * - Trust / error footer with `navigationBarsPadding()`
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RewardedUnlockSheet(
    uiState: RewardedSheetUiState,
    onWatchAdClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = Modifier.testTag("rewarded_unlock_sheet")
    ) {
        RewardedUnlockSheetContent(
            uiState = uiState,
            onWatchAdClick = onWatchAdClick,
            onDismiss = onDismiss
        )
    }
}

/**
 * Pure, directly testable sheet body implementing the exact minimal opt-in layout.
 * Safe across Dark/Light themes, 360dp compact screens, all 5 languages, and Arabic RTL.
 */
@Composable
fun RewardedUnlockSheetContent(
    uiState: RewardedSheetUiState,
    onWatchAdClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLoading = uiState is RewardedSheetUiState.Loading
    val isRetry = uiState is RewardedSheetUiState.Offline || uiState is RewardedSheetUiState.NoFillError

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 6.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Centered tonal duration pill: ◈ 30m
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.testTag("rewarded_sheet_duration_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.rewarded_duration_pill),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Title: Unlock Access
        Text(
            text = stringResource(R.string.rewarded_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("rewarded_sheet_title")
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Subtitle: 30 minutes of access
        Text(
            text = stringResource(R.string.rewarded_sheet_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Single rounded bordered 3-column strip (equal 1f / 1f / 1f weights)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rewarded_benefits_strip")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RewardedBenefitColumn(
                    icon = Icons.Rounded.Schedule,
                    label = stringResource(R.string.rewarded_benefit_earned_leave),
                    modifier = Modifier.weight(1f)
                )
                RewardedBenefitColumn(
                    icon = Icons.Rounded.ViewAgenda,
                    label = stringResource(R.string.rewarded_benefit_leave_balance),
                    modifier = Modifier.weight(1f)
                )
                RewardedBenefitColumn(
                    icon = Icons.Rounded.SwapHoriz,
                    label = stringResource(R.string.rewarded_benefit_sent_spent),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Full-width 52dp primary CTA with zero layout jump across Ready / Loading / Retry
        Button(
            onClick = onWatchAdClick,
            enabled = !isLoading,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("rewarded_watch_ad_button")
        ) {
            when {
                isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.rewarded_loading_ad),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 15.sp,
                        minFontSize = 11.sp
                    )
                }
                isRetry -> {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.rewarded_retry_btn),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 15.sp,
                        minFontSize = 11.sp
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.rewarded_watch_ad_btn),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 15.sp,
                        minFontSize = 11.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Secondary 48dp dismiss button: Not now
        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("rewarded_not_now_button")
        ) {
            Text(
                text = stringResource(R.string.rewarded_not_now),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Trust / status micro-copy
        val footerText = when (uiState) {
            RewardedSheetUiState.Offline -> stringResource(R.string.rewarded_offline_message)
            is RewardedSheetUiState.NoFillError -> stringResource(R.string.rewarded_no_fill_message)
            RewardedSheetUiState.Ready,
            RewardedSheetUiState.Loading -> stringResource(R.string.rewarded_footer_trust)
        }
        Text(
            text = footerText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .testTag("rewarded_footer_note")
        )

        if (BuildConfig.DEBUG && uiState is RewardedSheetUiState.NoFillError && !uiState.debugHint.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = uiState.debugHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun RewardedBenefitColumn(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        AutoFitSingleLineText(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxFontSize = 12.sp,
            minFontSize = 9.sp
        )
    }
}
