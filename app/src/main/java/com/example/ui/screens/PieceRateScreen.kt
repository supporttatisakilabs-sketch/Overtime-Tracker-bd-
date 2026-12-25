package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.ClearedMonthWarningBanner
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils
import com.example.util.calculation.CalculationEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PieceRateScreen(
    selectedMonth: String,
    pieceRecords: List<PieceRateRecord>,
    profile: UserProfile,
    summary: MonthlySummaryState,
    lang: String,
    onAddPieceClick: () -> Unit,
    onDeletePieceClick: (Long) -> Unit,
    onSetMonthLock: (Boolean) -> Unit = {},
    clearedMonths: Set<String> = emptySet(),
    onRestoreMonthFromProfile: () -> Unit = {}
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isBnDigits = LanguageManager.isBengaliDigits(lang)
    var showLockedInfoDialog by remember { mutableStateOf(false) }
    var showUnlockConfirmDialog by remember { mutableStateOf(false) }
    val currentCalendarYm = remember {
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }
    val isPastMonth = selectedMonth < currentCalendarYm
    val isCurrentSelectionCleared = summary.isMonthCleared || (selectedMonth in clearedMonths)

    val pieceTotals = CalculationEngine.summarizePieceRateTotals(pieceRecords)
    val totalPieces = pieceTotals.totalPieces
    val totalPieceAmount = pieceTotals.totalAmount
    var itemToDelete by remember { mutableStateOf<PieceRateRecord?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (!summary.isLocked && !isCurrentSelectionCleared) {
                FloatingActionButton(
                    onClick = onAddPieceClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_piece_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add_piece))
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("piece_rate_screen")
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = spacing.screenContentWithFab,
                verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
            ) {
                item(key = "piece_rate_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(spacing.iconLg)
                        )
                        AutoFitSingleLineText(
                            text = stringResource(R.string.tab_piece_rate_ledger),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxFontSize = spacing.adaptiveSp(20f, 18f, 16f),
                            minFontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (isCurrentSelectionCleared) {
                    item(key = "piece_cleared_month_banner") {
                        ClearedMonthWarningBanner(
                            onRestoreMonthFromProfile = onRestoreMonthFromProfile,
                            bannerTestTag = "piece_cleared_month_banner",
                            restoreButtonTestTag = "piece_restore_month_button"
                        )
                    }
                } else if (isPastMonth) {
                    item {
                        PastMonthLockBanner(
                            selectedMonth = selectedMonth,
                            isLocked = summary.isLocked,
                            onUnlockClick = { showUnlockConfirmDialog = true },
                            onLockClick = { onSetMonthLock(true) },
                            modifier = Modifier.testTag("piece_locked_banner")
                        )
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(spacing.heroRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(spacing.cardPadding)) {
                            AutoFitSingleLineText(
                                text = stringResource(R.string.piece_rate_summary_fmt, selectedMonth),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                maxFontSize = spacing.adaptiveSp(17f, 15f, 13.5f),
                                minFontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(spacing.rowGapSm))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    AutoFitSingleLineText(
                                        text = stringResource(R.string.total_produced_pieces),
                                        maxFontSize = spacing.adaptiveSp(12.5f, 11f, 10f),
                                        minFontSize = 8.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                    AutoFitSingleLineText(
                                        text = "${LaborLawCalculator.formatNumber(totalPieces.toDouble(), isBnDigits, 0)} ${stringResource(R.string.pieces_unit)}",
                                        fontWeight = FontWeight.Bold,
                                        maxFontSize = spacing.adaptiveSp(18f, 16f, 14.5f),
                                        minFontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    AutoFitSingleLineText(
                                        text = stringResource(R.string.total_piece_income),
                                        maxFontSize = spacing.adaptiveSp(12.5f, 11f, 10f),
                                        minFontSize = 8.sp,
                                        textAlign = TextAlign.End,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                    AutoFitSingleLineText(
                                        text = LaborLawCalculator.formatCurrency(totalPieceAmount, isBnDigits),
                                        fontWeight = FontWeight.Bold,
                                        maxFontSize = spacing.adaptiveSp(18f, 16f, 14.5f),
                                        minFontSize = 10.sp,
                                        textAlign = TextAlign.End,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                if (pieceRecords.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.emptyStateVertical),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.Layers,
                                    contentDescription = null,
                                    modifier = Modifier.size(spacing.avatarSize),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                                Spacer(modifier = Modifier.height(spacing.rowGapMd))
                                Text(
                                    text = stringResource(R.string.no_piece_records_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(spacing.rowGapSm))
                                Text(
                                    text = stringResource(R.string.no_piece_records_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(pieceRecords, key = { it.id }) { item ->
                        Card(
                            shape = RoundedCornerShape(spacing.cardRadius),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.listItemPadding),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = spacing.rowGapSm)) {
                                    AutoFitSingleLineText(
                                        text = item.itemName,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxFontSize = spacing.adaptiveSp(16.5f, 14.5f, 13.5f),
                                        minFontSize = 10.sp
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.piece_item_meta_fmt,
                                            item.date,
                                            LaborLawCalculator.formatNumber(item.pieceCount.toDouble(), isBnDigits, 0),
                                            LaborLawCalculator.formatCurrency(item.ratePerPiece, isBnDigits)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.note.isNotBlank()) {
                                        Text(
                                            text = item.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AutoFitSingleLineText(
                                        text = LaborLawCalculator.formatCurrency(item.totalAmount, isBnDigits),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxFontSize = spacing.adaptiveSp(16.5f, 14.5f, 13.5f),
                                        minFontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (!summary.isLocked) {
                                        IconButton(onClick = { itemToDelete = item }) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_delete),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(spacing.iconLg)
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.width(spacing.rowGapSm))
                                        Surface(
                                            shape = RoundedCornerShape(spacing.badgeRadius),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(spacing.iconSm)
                                                )
                                                Spacer(modifier = Modifier.width(2.dp))
                                                AutoFitSingleLineText(
                                                    text = stringResource(R.string.locked),
                                                    maxFontSize = 10.sp,
                                                    minFontSize = 7.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (itemToDelete != null) {
        val deleting = itemToDelete!!
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text(stringResource(R.string.delete_piece_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.delete_piece_message_fmt,
                        deleting.itemName,
                        deleting.date
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePieceClick(deleting.id)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    MonthLockedInfoAndUnlockDialogs(
        showLockedInfo = showLockedInfoDialog,
        showUnlockConfirm = showUnlockConfirmDialog,
        onDismissLockedInfo = { showLockedInfoDialog = false },
        onRequestUnlock = {
            showLockedInfoDialog = false
            showUnlockConfirmDialog = true
        },
        onDismissUnlockConfirm = { showUnlockConfirmDialog = false },
        onConfirmUnlock = {
            showUnlockConfirmDialog = false
            onSetMonthLock(false)
        }
    )
}
