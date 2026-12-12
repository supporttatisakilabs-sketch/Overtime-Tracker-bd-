package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.ui.theme.ToastDarkContainer
import com.example.ui.theme.ToastErrorAccentDark
import com.example.ui.theme.ToastErrorAccentLight
import com.example.ui.theme.ToastErrorBorderLight
import com.example.ui.theme.ToastErrorContainerDark
import com.example.ui.theme.ToastErrorContainerLight
import com.example.ui.theme.ToastInfoAccentDark
import com.example.ui.theme.ToastInfoAccentLight
import com.example.ui.theme.ToastLightContainer
import com.example.ui.theme.ToastOnDarkContent
import com.example.ui.theme.ToastOnErrorDark
import com.example.ui.theme.ToastOnErrorLight
import com.example.ui.theme.ToastOnLightContent
import com.example.ui.theme.ToastSuccessAccentDark
import com.example.ui.theme.ToastSuccessAccentLight
import com.example.util.AppToastType
import kotlin.math.max
import kotlin.math.min

data class AppToastVisuals(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color,
    val accentColor: Color,
    val badgeBackgroundColor: Color,
    val closeTintColor: Color
)

object AppToastPalette {

    fun resolve(type: AppToastType, isDarkTheme: Boolean): AppToastVisuals {
        return if (!isDarkTheme) {
            when (type) {
                AppToastType.SUCCESS -> AppToastVisuals(
                    containerColor = ToastDarkContainer,
                    contentColor = ToastOnDarkContent,
                    borderColor = ToastSuccessAccentLight.copy(alpha = 0.72f),
                    accentColor = ToastSuccessAccentLight,
                    badgeBackgroundColor = ToastSuccessAccentLight.copy(alpha = 0.22f),
                    closeTintColor = ToastOnDarkContent.copy(alpha = 0.78f)
                )
                AppToastType.INFO -> AppToastVisuals(
                    containerColor = ToastDarkContainer,
                    contentColor = ToastOnDarkContent,
                    borderColor = ToastInfoAccentLight.copy(alpha = 0.70f),
                    accentColor = ToastInfoAccentLight,
                    badgeBackgroundColor = ToastInfoAccentLight.copy(alpha = 0.22f),
                    closeTintColor = ToastOnDarkContent.copy(alpha = 0.78f)
                )
                AppToastType.ERROR -> AppToastVisuals(
                    containerColor = ToastErrorContainerLight,
                    contentColor = ToastOnErrorLight,
                    borderColor = ToastErrorBorderLight.copy(alpha = 0.85f),
                    accentColor = ToastErrorAccentLight,
                    badgeBackgroundColor = ToastOnErrorLight.copy(alpha = 0.18f),
                    closeTintColor = ToastOnErrorLight.copy(alpha = 0.85f)
                )
            }
        } else {
            when (type) {
                AppToastType.SUCCESS -> AppToastVisuals(
                    containerColor = ToastLightContainer,
                    contentColor = ToastOnLightContent,
                    borderColor = ToastSuccessAccentDark.copy(alpha = 0.65f),
                    accentColor = ToastSuccessAccentDark,
                    badgeBackgroundColor = ToastSuccessAccentDark.copy(alpha = 0.16f),
                    closeTintColor = ToastOnLightContent.copy(alpha = 0.72f)
                )
                AppToastType.INFO -> AppToastVisuals(
                    containerColor = ToastLightContainer,
                    contentColor = ToastOnLightContent,
                    borderColor = ToastInfoAccentDark.copy(alpha = 0.65f),
                    accentColor = ToastInfoAccentDark,
                    badgeBackgroundColor = ToastInfoAccentDark.copy(alpha = 0.16f),
                    closeTintColor = ToastOnLightContent.copy(alpha = 0.72f)
                )
                AppToastType.ERROR -> AppToastVisuals(
                    containerColor = ToastErrorContainerDark,
                    contentColor = ToastOnErrorDark,
                    borderColor = ToastErrorAccentDark.copy(alpha = 0.75f),
                    accentColor = ToastErrorAccentDark,
                    badgeBackgroundColor = ToastErrorAccentDark.copy(alpha = 0.14f),
                    closeTintColor = ToastOnErrorDark.copy(alpha = 0.78f)
                )
            }
        }
    }

    /**
     * Computes WCAG 2.1 contrast ratio between two opaque colors (1.0 .. 21.0).
     */
    fun contrastRatio(first: Color, second: Color): Double {
        val l1 = first.luminance().toDouble()
        val l2 = second.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
