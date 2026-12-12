package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.util.AppToastManager
import com.example.util.AppToastMessage
import com.example.util.AppToastType
import kotlinx.coroutines.delay

/**
 * Floating pill toast host designed for Material 3 Scaffold's snackbarHost slot.
 * Always floats safely above AdmobBanner + bottom NavigationBar with generous clearance.
 */
@Composable
fun AppToastHost(
    modifier: Modifier = Modifier
) {
    val activeToast by AppToastManager.currentToast.collectAsStateWithLifecycle()

    LaunchedEffect(activeToast?.id) {
        val current = activeToast ?: return@LaunchedEffect
        delay(current.durationMs)
        AppToastManager.dismiss(current.id)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 14.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = activeToast != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 }
        ) {
            activeToast?.let { toast ->
                AppToastPill(
                    toast = toast,
                    onDismiss = { AppToastManager.dismiss(toast.id) }
                )
            }
        }
    }
}

@Composable
private fun AppToastPill(
    toast: AppToastMessage,
    onDismiss: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val visuals = AppToastPalette.resolve(type = toast.type, isDarkTheme = isDarkTheme)
    val iconVector = when (toast.type) {
        AppToastType.SUCCESS -> Icons.Default.CheckCircle
        AppToastType.ERROR -> Icons.Default.ErrorOutline
        AppToastType.INFO -> Icons.Default.Info
    }

    Surface(
        shape = shape,
        color = visuals.containerColor,
        contentColor = visuals.contentColor,
        border = BorderStroke(1.25.dp, visuals.borderColor),
        shadowElevation = 10.dp,
        tonalElevation = 0.dp,
        modifier = Modifier
            .widthIn(min = 180.dp, max = 460.dp)
            .clip(shape)
            .testTag("app_toast_pill")
            .pointerInput(toast.id) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount > 12f) {
                        onDismiss()
                    }
                }
            }
            .clickable(onClick = onDismiss)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(visuals.badgeBackgroundColor, CircleShape)
                    .testTag("app_toast_icon_${toast.type.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = visuals.accentColor,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = toast.message,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = visuals.contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.close),
                tint = visuals.closeTintColor,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
