package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.WarningOrange
import com.example.util.AppToastManager
import com.example.util.AppToastType
import com.example.util.InAppNoticeItem
import com.example.util.NoticeDisplayMode
import com.example.util.NoticePriorityResolver
import com.example.util.RemoteAppConfigManager
import com.example.util.RemoteAppConfigParser
import com.example.util.RemoteFlagsConfig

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
private fun rememberNoticeVisuals(severity: String, displayMode: NoticeDisplayMode): NoticeVisuals {
    if (displayMode == NoticeDisplayMode.FULLSCREEN_BLOCKING) {
        return NoticeVisuals(
            bgColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
            accentColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            badgeBgColor = MaterialTheme.colorScheme.errorContainer,
            icon = Icons.Rounded.Block
        )
    }
    return when (severity.lowercase(java.util.Locale.US)) {
        "critical" -> NoticeVisuals(
            bgColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
            accentColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            badgeBgColor = MaterialTheme.colorScheme.errorContainer,
            icon = Icons.Rounded.WarningAmber
        )
        "warning" -> NoticeVisuals(
            bgColor = WarningOrange.copy(alpha = 0.13f),
            borderColor = WarningOrange.copy(alpha = 0.42f),
            accentColor = WarningOrange,
            contentColor = MaterialTheme.colorScheme.onSurface,
            badgeBgColor = WarningOrange.copy(alpha = 0.18f),
            icon = Icons.Rounded.WarningAmber
        )
        else -> NoticeVisuals(
            bgColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
            accentColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            badgeBgColor = MaterialTheme.colorScheme.primaryContainer,
            icon = Icons.Rounded.Info
        )
    }
}

private fun contentLayoutDirectionFor(langTag: String): LayoutDirection {
    return if (langTag == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
}

/**
 * Renders inline banner notices strictly (`display_mode == "banner"`).
 * Dialog and fullscreen blocking notices are hosted at the root in MainActivity.
 */
@Composable
fun RemoteNoticesStack(
    effectiveLang: String,
    modifier: Modifier = Modifier,
    nowMs: Long = System.currentTimeMillis()
) {
    val context = LocalContext.current
    val flags by RemoteAppConfigManager.remoteFlags.collectAsStateWithLifecycle()
    val noticesConfig by RemoteAppConfigManager.inAppNotices.collectAsStateWithLifecycle()
    val dismissedIds by RemoteAppConfigManager.dismissedNoticeIds.collectAsStateWithLifecycle()

    val effectiveNowMs = remember(flags, noticesConfig, dismissedIds, nowMs) { nowMs }
    val showMaintenance = remember(flags, effectiveNowMs) {
        flags.isMaintenanceSoftBannerActive(effectiveNowMs)
    }
    val visibleBanners = remember(noticesConfig, dismissedIds, effectiveNowMs) {
        NoticePriorityResolver.resolve(
            notices = noticesConfig.notices,
            versionCode = BuildConfig.VERSION_CODE,
            nowMs = effectiveNowMs,
            dismissedIds = dismissedIds,
            isInternetActive = true
        ).bannerNotices
    }

    val hasAnyContent = showMaintenance || visibleBanners.isNotEmpty()

    AnimatedVisibility(
        visible = hasAnyContent,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showMaintenance) {
                val (msgLang, remoteText) = flags.resolveMaintenanceBannerTextWithLang(effectiveLang)
                val useRemote = remoteText.isNotBlank()
                MaintenanceNoticeBanner(
                    message = if (useRemote) remoteText else stringResource(R.string.remote_maintenance_fallback_body),
                    isMaintenanceMode = false,
                    contentLang = if (useRemote) msgLang else effectiveLang
                )
            }
            visibleBanners.forEach { notice ->
                InAppNoticeCard(
                    notice = notice,
                    effectiveLang = effectiveLang,
                    onDismiss = { id -> RemoteAppConfigManager.dismissNotice(context, id) }
                )
            }
        }
    }
}

@Composable
fun MaintenanceNoticeBanner(
    message: String,
    isMaintenanceMode: Boolean,
    modifier: Modifier = Modifier,
    contentLang: String = "en"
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
                imageVector = if (isMaintenanceMode) Icons.Default.Build else Icons.Rounded.WarningAmber,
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
                CompositionLocalProvider(LocalLayoutDirection provides contentLayoutDirectionFor(contentLang)) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = titleColor.copy(alpha = 0.92f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
    val contentDir = contentLayoutDirectionFor(notice.resolvedContentLanguage(effectiveLang))
    val visuals = rememberNoticeVisuals(notice.severity, NoticeDisplayMode.BANNER)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = visuals.bgColor,
        border = BorderStroke(1.dp, visuals.borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_notice_card_${notice.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = if (notice.effectiveDismissible) 4.dp else 12.dp,
                    top = 8.dp,
                    bottom = if (safeCtaUrl != null) 4.dp else 10.dp
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = visuals.icon,
                    contentDescription = null,
                    tint = visuals.accentColor,
                    modifier = Modifier
                        .padding(top = 4.dp, end = 10.dp)
                        .size(20.dp)
                )
                // Apply RTL ONLY inside the notice text container when resolved language is Arabic.
                CompositionLocalProvider(LocalLayoutDirection provides contentDir) {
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
                                color = visuals.contentColor
                            )
                        }
                        if (body.isNotBlank()) {
                            Text(
                                text = body,
                                style = MaterialTheme.typography.bodySmall,
                                color = visuals.contentColor.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
                if (notice.effectiveDismissible) {
                    IconButton(
                        onClick = { onDismiss(notice.id) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("remote_notice_dismiss_${notice.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.remote_notice_dismiss_cd),
                            tint = visuals.contentColor.copy(alpha = 0.78f),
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
                        color = visuals.accentColor
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = visuals.accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Priority 2: Modal dialog notice (`display_mode == "dialog"`).
 * Renders at most 1 dialog at a time. Always dismissible (close button, Got It,
 * Back press, and outside tap) so only `fullscreen_blocking` locks online entry.
 */
@Composable
fun InAppNoticeModalDialog(
    notice: InAppNoticeItem,
    effectiveLang: String,
    onDismiss: (String) -> Unit
) {
    val context = LocalContext.current
    val linkErrorText = stringResource(R.string.remote_link_open_error_toast)
    val safeCtaUrl = notice.safeCtaUrl()
    val title = notice.resolveTitle(effectiveLang)
    val body = notice.resolveBody(effectiveLang)
    val contentDir = contentLayoutDirectionFor(notice.resolvedContentLanguage(effectiveLang))
    val visuals = rememberNoticeVisuals(notice.severity, NoticeDisplayMode.DIALOG)

    Dialog(
        onDismissRequest = { onDismiss(notice.id) },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, visuals.borderColor.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 420.dp)
                .testTag("remote_notice_dialog_${notice.id}")
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                IconButton(
                    onClick = { onDismiss(notice.id) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(48.dp)
                        .testTag("remote_notice_dialog_close_${notice.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.remote_notice_dismiss_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = visuals.badgeBgColor,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = visuals.icon,
                                contentDescription = null,
                                tint = visuals.accentColor,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides contentDir) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (title.isNotBlank()) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (body.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    if (safeCtaUrl != null) {
                        Button(
                            onClick = { launchSafeHttpsUrl(context, safeCtaUrl, linkErrorText) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accentColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("remote_notice_dialog_cta_${notice.id}")
                        ) {
                            Text(
                                text = notice.ctaLabel.ifBlank { stringResource(R.string.remote_notice_open_link_default) },
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    OutlinedButton(
                        onClick = { onDismiss(notice.id) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("remote_notice_dialog_got_it_${notice.id}")
                    ) {
                        Text(
                            text = stringResource(R.string.remote_notice_got_it_btn),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Online-only full-screen maintenance lock (`maintenance_mode_enabled == true` within UTC window).
 * Bypassed 100% offline so local overtime data stays usable.
 */
@Composable
fun FullscreenMaintenanceOverlay(
    flags: RemoteFlagsConfig,
    effectiveLang: String,
    isChecking: Boolean,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) {
        // Block back navigation while online maintenance mode lock is active.
    }
    val (msgLang, remoteText) = remember(flags, effectiveLang) {
        flags.resolveMaintenanceBannerTextWithLang(effectiveLang)
    }
    val hasRemoteMessage = remoteText.isNotBlank()
    val fallbackBody = stringResource(R.string.remote_maintenance_fallback_body)
    val contentDir = if (hasRemoteMessage) contentLayoutDirectionFor(msgLang) else LocalLayoutDirection.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("remote_maintenance_fullscreen_lock"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.remote_maintenance_mode_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            CompositionLocalProvider(LocalLayoutDirection provides contentDir) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (hasRemoteMessage) remoteText else fallbackBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            CheckAgainActionButton(
                isChecking = isChecking,
                onClick = onCheckAgain,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("remote_maintenance_check_again_btn")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.remote_maintenance_local_safe_note),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.remote_notice_offline_bypass_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Priority 1: Opaque full-screen blocking notice (`display_mode == "fullscreen_blocking"`).
 * Only rendered when active validated internet is confirmed (`isInternetActive == true`).
 * Covers top bars, bottom nav, and all routes with zero dismiss/close affordances.
 */
@Composable
fun FullscreenBlockingNoticeOverlay(
    notice: InAppNoticeItem,
    effectiveLang: String,
    isChecking: Boolean,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) {
        // Strictly block back navigation while fullscreen blocking notice is active online.
    }
    val context = LocalContext.current
    val linkErrorText = stringResource(R.string.remote_link_open_error_toast)
    val safeCtaUrl = notice.safeCtaUrl()
    val title = notice.resolveTitle(effectiveLang)
    val body = notice.resolveBody(effectiveLang)
    val contentDir = contentLayoutDirectionFor(notice.resolvedContentLanguage(effectiveLang))
    val visuals = rememberNoticeVisuals(notice.severity, NoticeDisplayMode.FULLSCREEN_BLOCKING)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("remote_notice_fullscreen_blocking_${notice.id}"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = visuals.badgeBgColor,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = visuals.accentColor,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
            CompositionLocalProvider(LocalLayoutDirection provides contentDir) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (body.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            if (safeCtaUrl != null) {
                Button(
                    onClick = { launchSafeHttpsUrl(context, safeCtaUrl, linkErrorText) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accentColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("remote_notice_blocking_cta_${notice.id}")
                ) {
                    Text(
                        text = notice.ctaLabel.ifBlank { stringResource(R.string.remote_notice_open_link_default) },
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            CheckAgainActionButton(
                isChecking = isChecking,
                onClick = onCheckAgain,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("remote_notice_blocking_check_again_${notice.id}")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.remote_notice_offline_bypass_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun CheckAgainActionButton(
    isChecking: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !isChecking,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (isChecking) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.remote_notice_checking_label),
                fontWeight = FontWeight.SemiBold
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.remote_notice_check_again_btn),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private data class NoticeVisuals(
    val bgColor: Color,
    val borderColor: Color,
    val accentColor: Color,
    val contentColor: Color,
    val badgeBgColor: Color,
    val icon: ImageVector
)
