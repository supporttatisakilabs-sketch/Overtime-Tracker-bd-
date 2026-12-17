package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.repository.MonthDataCounts
import com.example.ui.components.AutoFitSingleLineText
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import java.util.Calendar
import java.util.Locale

@Composable
fun ClearMonthAccountDialog(
    initialYearMonth: String,
    effectiveLang: String,
    clearedMonths: Set<String>,
    onLoadMonthDataCounts: suspend (String) -> MonthDataCounts,
    onClearMonthData: (yearMonth: String, onResult: (Boolean) -> Unit) -> Unit,
    onRestoreMonthFromProfile: (yearMonth: String, onResult: (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val calendarNow = remember { Calendar.getInstance() }
    val defaultYear = remember(initialYearMonth) {
        initialYearMonth.substringBefore("-").toIntOrNull()?.coerceIn(2020, 2035)
            ?: calendarNow.get(Calendar.YEAR)
    }
    val defaultMonth = remember(initialYearMonth) {
        initialYearMonth.substringAfter("-", "").toIntOrNull()?.coerceIn(1, 12)
            ?: (calendarNow.get(Calendar.MONTH) + 1)
    }

    var selectedYear by remember { mutableIntStateOf(defaultYear) }
    var selectedMonth by remember { mutableIntStateOf(defaultMonth) }
    var previewCounts by remember { mutableStateOf<MonthDataCounts?>(null) }
    var isLoadingCounts by remember { mutableStateOf(true) }
    var showFinalConfirmDialog by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val pickerYm = remember(selectedYear, selectedMonth) {
        String.format(Locale.US, "%04d-%02d", selectedYear, selectedMonth)
    }
    val isPickerCleared = pickerYm in clearedMonths
    val formattedPickerYm = remember(pickerYm, effectiveLang) {
        LanguageManager.formatYearMonth(pickerYm, effectiveLang)
    }
    val isBnDigits = remember(effectiveLang) {
        LanguageManager.isBengaliDigits(effectiveLang)
    }

    LaunchedEffect(pickerYm, clearedMonths) {
        isLoadingCounts = true
        previewCounts = onLoadMonthDataCounts(pickerYm)
        isLoadingCounts = false
    }

    BackHandler(enabled = !isSubmitting) {
        if (showFinalConfirmDialog) {
            showFinalConfirmDialog = false
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 540.dp)
                .testTag("clear_month_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.EventBusy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        AutoFitSingleLineText(
                            text = stringResource(R.string.clear_month_dialog_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = 17.sp,
                            minFontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { if (!isSubmitting) onDismiss() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("clear_month_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.clear_month_dialog_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )

                    // Year Stepper
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.clear_month_year_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(
                                    onClick = { if (selectedYear > 2020) selectedYear -= 1 },
                                    enabled = selectedYear > 2020 && !isSubmitting,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("clear_month_prev_year_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.cd_previous_month)
                                    )
                                }
                                val displayYear = if (isBnDigits) {
                                    LaborLawCalculator.toBengaliDigits(selectedYear.toString())
                                } else {
                                    selectedYear.toString()
                                }
                                Text(
                                    text = displayYear,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("clear_month_selected_year_text")
                                )
                                IconButton(
                                    onClick = { if (selectedYear < 2035) selectedYear += 1 },
                                    enabled = selectedYear < 2035 && !isSubmitting,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("clear_month_next_year_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.cd_next_month)
                                    )
                                }
                            }
                        }
                    }

                    // 3x4 Month Grid
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.clear_month_month_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val rows = (1..12).chunked(3)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { rowMonths ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowMonths.forEach { m ->
                                        val mm = String.format(Locale.US, "%02d", m)
                                        val candidateYm = String.format(Locale.US, "%04d-%02d", selectedYear, m)
                                        val isSelected = selectedMonth == m
                                        val isClearedTile = candidateYm in clearedMonths
                                        val monthName = remember(candidateYm, effectiveLang) {
                                            LanguageManager.formatYearMonth(candidateYm, effectiveLang)
                                                .substringBeforeLast(' ')
                                                .ifBlank { mm }
                                        }

                                        val containerColor = when {
                                            isSelected && isClearedTile -> MaterialTheme.colorScheme.errorContainer
                                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                                            isClearedTile -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                        }
                                        val borderColor = when {
                                            isSelected && isClearedTile -> MaterialTheme.colorScheme.error
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            isClearedTile -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        }
                                        val contentColor = when {
                                            isSelected && isClearedTile -> MaterialTheme.colorScheme.onErrorContainer
                                            isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                            isClearedTile -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = containerColor,
                                            border = BorderStroke(if (isSelected) 1.5.dp else 0.8.dp, borderColor),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = !isSubmitting) { selectedMonth = m }
                                                .testTag("clear_month_tile_$mm")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    if (isClearedTile) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(6.dp)
                                                                .background(MaterialTheme.colorScheme.error, CircleShape)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                    }
                                                    Text(
                                                        text = monthName,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = contentColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                                if (isClearedTile) {
                                                    Text(
                                                        text = stringResource(R.string.clear_month_badge_cleared_short),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.error,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Impact Preview / Already Cleared Status Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isPickerCleared) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                        },
                        border = BorderStroke(
                            0.8.dp,
                            if (isPickerCleared) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_month_preview_card")
                    ) {
                        if (isLoadingCounts) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            }
                        } else if (isPickerCleared) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(20.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.clear_month_already_cleared_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = stringResource(R.string.clear_month_already_cleared_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        } else {
                            val counts = previewCounts ?: MonthDataCounts(pickerYm)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.clear_month_preview_title_fmt, formattedPickerYm),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!counts.hasAnyData) {
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(15.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.clear_month_preview_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 16.sp
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.clear_month_preview_ot_fmt, counts.otCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = stringResource(R.string.clear_month_preview_piece_fmt, counts.pieceCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.clear_month_preview_deduction_fmt, counts.deductionCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = stringResource(R.string.clear_month_preview_expense_fmt, counts.personalExpenseCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (counts.trashCount > 0) {
                                        Text(
                                            text = stringResource(R.string.clear_month_preview_trash_fmt, counts.trashCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (counts.hasMonthlySnapshot || counts.hasFestivalBonus) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.clear_month_preview_snapshot_bonus_yes),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Action Footer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (isPickerCleared) {
                        Button(
                            onClick = {
                                if (!isSubmitting) {
                                    isSubmitting = true
                                    onRestoreMonthFromProfile(pickerYm) {
                                        isSubmitting = false
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("clear_month_dialog_restore_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.restore_month_from_profile_btn),
                                    fontWeight = FontWeight.Bold,
                                    maxFontSize = 14.sp,
                                    minFontSize = 10.sp
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { if (!isSubmitting) onDismiss() },
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_month_cancel_button")
                            ) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.cancel),
                                    fontWeight = FontWeight.SemiBold,
                                    maxFontSize = 13.5.sp,
                                    minFontSize = 10.sp
                                )
                            }
                            Button(
                                onClick = { showFinalConfirmDialog = true },
                                enabled = !isSubmitting && !isLoadingCounts,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_month_confirm_step1_button")
                            ) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.clear_month_confirm_btn),
                                    fontWeight = FontWeight.Bold,
                                    maxFontSize = 13.5.sp,
                                    minFontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFinalConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showFinalConfirmDialog = false },
            modifier = Modifier.testTag("clear_month_final_confirm_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.clear_month_final_title_fmt, formattedPickerYm),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.clear_month_final_message_fmt, formattedPickerYm),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isSubmitting) showFinalConfirmDialog = false },
                    enabled = !isSubmitting,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!isSubmitting) {
                            isSubmitting = true
                            onClearMonthData(pickerYm) {
                                isSubmitting = false
                                showFinalConfirmDialog = false
                            }
                        }
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_month_final_delete_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = stringResource(R.string.clear_month_final_delete_btn),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }
}
