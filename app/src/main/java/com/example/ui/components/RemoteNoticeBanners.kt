package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.WarningOrange
import com.example.util.AppToastManager
import com.example.util.AppToastType
import com.example.util.InAppNoticeItem
import com.example.util.LanguageManager
import com.example.util.RemoteAppConfigManager
import com.example.util.RemoteAppConfigParser

private fun launchSafeHttpsUrl(context: Context, rawUrl: String, errorMsg: String) {
    val safeUrl = RemoteAppConfigParser.sanitizeHttpsUrl(rawUrl)
    if (safeUrl == null) {
        AppToastManager.show(errorMsg, AppToastType.ERROR)
        return
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Log.w("RemoteNoticeBanners", "Failed to open remote URL: ${e.message}")
        AppToastManager.show(errorMsg, AppToastType.ERROR)
    }
}

@Composable
fun RemoteNoticesStack(
    effectiveLang: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val flags by RemoteAppConfigManager.remoteFlags.collectAsStateWithLifecycle()
    val noticesConfig by RemoteAppConfigManager.inAppNotices.collectAsStateWithLifecycle()
    val dismissedIds by RemoteAppConfigManager.dismissedNoticeIds.collectAsStateWithLifecycle()

    val nowMs = remember(flags, noticesConfig, dismissedIds) { System.currentTimeMillis() }
    val showMaintenance = remember(flags, nowMs) {
        flags.isMaintenanceBannerActive(nowMs)
    }
    val visibleNotices = remember(noticesConfig, dismissedIds, nowMs) {
        noticesConfig.notices.filter { notice ->
            notice.isVisibleFor(
                versionCode = BuildConfig.VERSION_CODE,
                nowMs = nowMs,
                dismissedIds = dismissedIds
            )
        }
    }

    val hasAnyContent = showMaintenance || visibleNotices.isNotEmpty()
    val layoutDirection = if (LanguageManager.resolveSupportedTag(effectiveLang) == "ar") {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    AnimatedVisibility(
        visible = hasAnyContent,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showMaintenance) {
                    val remoteText = flags.resolveMaintenanceBannerText(effectiveLang)
                    MaintenanceNoticeBanner(
                        message = remoteText.ifBlank { stringResource(R.string.remote_maintenance_fallback_body) },
                        isMaintenanceMode = flags.maintenanceModeEnabled
                    )
                }
                visibleNotices.forEach { notice ->
                    InAppNoticeCard(
                        notice = notice,
                        effectiveLang = effectiveLang,
                        onDismiss = { id -> RemoteAppConfigManager.dismissNotice(context, id) }
                    )
                }
            }
        }
    }
}

@Composable
fun MaintenanceNoticeBanner(
    message: String,
    isMaintenanceMode: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isMaintenanceMode) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
    } else {
        WarningOrange.copy(alpha = 0.14f)
    }
    val borderColor = if (isMaintenanceMode) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
    } else {
        WarningOrange.copy(alpha = 0.45f)
    }
    val accentColor = if (isMaintenanceMode) {
        MaterialTheme.colorScheme.error
    } else {
        WarningOrange
    }
    val titleColor = if (isMaintenanceMode) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val titleRes = if (isMaintenanceMode) {
        R.string.remote_maintenance_mode_title
    } else {
        R.string.remote_maintenance_banner_title
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_maintenance_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isMaintenanceMode) Icons.Default.Build else Icons.Default.WarningAmber,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = titleColor
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = titleColor.copy(alpha = 0.92f)
                )
                Text(
                    text = stringResource(R.string.remote_maintenance_local_safe_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = titleColor.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
fun InAppNoticeCard(
    notice: InAppNoticeItem,
    effectiveLang: String,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val linkErrorText = stringResource(R.string.remote_link_open_error_toast)
    val safeCtaUrl = notice.safeCtaUrl()
    val title = notice.resolveTitle(effectiveLang)
    val body = notice.resolveBody(effectiveLang)

    val (bgColor, borderColor, accentColor, contentColor, iconVector) = when (notice.severity) {
        "critical" -> NoticeVisuals(
            bgColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
            accentColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            icon = Icons.Default.ErrorOutline
        )
        "warning" -> NoticeVisuals(
            bgColor = WarningOrange.copy(alpha = 0.13f),
            borderColor = WarningOrange.copy(alpha = 0.42f),
            accentColor = WarningOrange,
            contentColor = MaterialTheme.colorScheme.onSurface,
            icon = Icons.Default.WarningAmber
        )
        else -> NoticeVisuals(
            bgColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
            accentColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = Icons.Default.Campaign
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_notice_card_${notice.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = if (notice.dismissible) 4.dp else 12.dp, top = 8.dp, bottom = if (safeCtaUrl != null) 4.dp else 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .padding(top = 4.dp, end = 10.dp)
                        .size(20.dp)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = contentColor
                        )
                    }
                    if (body.isNotBlank()) {
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor.copy(alpha = 0.9f)
                        )
                    }
                }
                if (notice.dismissible) {
                    IconButton(
                        onClick = { onDismiss(notice.id) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("remote_notice_dismiss_${notice.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.remote_notice_dismiss_cd),
                            tint = contentColor.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (safeCtaUrl != null) {
                Spacer(modifier = Modifier.height(2.dp))
                TextButton(
                    onClick = { launchSafeHttpsUrl(context, safeCtaUrl, linkErrorText) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("remote_notice_cta_${notice.id}")
                ) {
                    Text(
                        text = notice.ctaLabel.ifBlank { stringResource(R.string.remote_notice_open_link_default) },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private data class NoticeVisuals(
    val bgColor: androidx.compose.ui.graphics.Color,
    val borderColor: androidx.compose.ui.graphics.Color,
    val accentColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)
