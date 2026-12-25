package com.example

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.model.UserProfile
import com.example.data.repository.MonthDataCounts
import com.example.ui.screens.ClearMonthAccountDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.viewmodel.MonthlySummaryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ClearMonthUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun settingsSheet_dangerZone_clearMonth_twoStepConfirmation_invokesClearCallback() {
        var clearedYm: String? = null
        val requestedPreviewYms = mutableListOf<String>()

        composeTestRule.setContent {
            MaterialTheme {
                SettingsSheet(
                    profile = UserProfile(userName = "Worker", basicSalary = 12000.0),
                    effectiveLang = "en",
                    selectedSettingTag = "en",
                    currentUser = null,
                    isAuthLoading = false,
                    isSigningOut = false,
                    isOnline = true,
                    trashCount = 0,
                    hasBlockingDialogOpen = false,
                    onOpenLanguagePicker = {},
                    onSignInWithGoogle = {},
                    onRequestSignOut = {},
                    onOpenTrash = {},
                    onRequestDeleteAll = {},
                    selectedYearMonth = "2026-03",
                    clearedMonths = emptySet(),
                    onLoadMonthDataCounts = { ym ->
                        requestedPreviewYms += ym
                        MonthDataCounts(
                            yearMonth = ym,
                            otCount = 5,
                            pieceCount = 2,
                            deductionCount = 1,
                            personalExpenseCount = 3,
                            trashCount = 1,
                            hasMonthlySnapshot = true,
                            hasFestivalBonus = false
                        )
                    },
                    onClearMonthData = { ym, cb ->
                        clearedYm = ym
                        cb(true)
                    },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_clear_month_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("clear_month_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear_month_preview_card")
            .performScrollTo()
            .assertIsDisplayed()

        // Switch from March (03) to February (02)
        composeTestRule.onNodeWithTag("clear_month_tile_02")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(requestedPreviewYms.contains("2026-02"))

        // Step 1: Confirm
        composeTestRule.onNodeWithTag("clear_month_confirm_step1_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        // Step 2: Final AlertDialog confirmation
        composeTestRule.onNodeWithTag("clear_month_final_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear_month_final_delete_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("2026-02", clearedYm)
    }

    @Test
    fun clearMonthDialog_alreadyClearedMonth_showsRestoreButton_andInvokesRestore() {
        var restoredYm: String? = null

        composeTestRule.setContent {
            MaterialTheme {
                ClearMonthAccountDialog(
                    initialYearMonth = "2026-02",
                    effectiveLang = "en",
                    clearedMonths = setOf("2026-02"),
                    onLoadMonthDataCounts = { MonthDataCounts(it) },
                    onClearMonthData = { _, cb -> cb(true) },
                    onRestoreMonthFromProfile = { ym, cb ->
                        restoredYm = ym
                        cb(true)
                    },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("clear_month_dialog_restore_button").assertIsDisplayed()
        assertTrue(
            "Step-1 confirm delete button should not show for already cleared month",
            composeTestRule.onAllNodesWithTag("clear_month_confirm_step1_button").fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithTag("clear_month_dialog_restore_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("2026-02", restoredYm)
    }

    @Test
    fun homeScreen_clearedPastMonth_displaysWarningBannerAndRestoreButton_andHidesLockBanner() {
        var restoreClicked = false

        composeTestRule.setContent {
            MaterialTheme {
                HomeScreen(
                    selectedMonth = "2026-02",
                    summary = MonthlySummaryState(
                        isMonthCleared = true,
                        isLocked = false,
                        totalEstimatedEarnings = 0.0,
                        totalOtHours = 0.0,
                        hourlyOtRate = 0.0
                    ),
                    profile = UserProfile(userName = "Worker", basicSalary = 12000.0),
                    recentRecords = emptyList(),
                    effectiveLang = "en",
                    selectedSettingTag = "en",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onOpenLanguagePicker = {},
                    onQuickAddOtClick = {},
                    onEditTargetClick = {},
                    onRecordClick = {},
                    onViewAllClick = {},
                    onRestoreMonthFromProfile = { restoreClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_cleared_month_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_restore_month_button").assertIsDisplayed()
        assertTrue(
            "PastMonthLockBanner must not clash with cleared-month warning banner",
            composeTestRule.onAllNodesWithTag("home_locked_banner").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Target edit button should remain hidden while month is cleared",
            composeTestRule.onAllNodesWithTag("edit_target_button").fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithTag("home_restore_month_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(restoreClicked)
    }

    @Test
    fun otListScreen_clearedPastMonth_hidesFabAndLockBanner_showsWarningAndRestoreButton() {
        var restoreClicked = false

        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.screens.OtListScreen(
                    selectedMonth = "2026-02",
                    records = emptyList(),
                    hourlyRate = 0.0,
                    isLocked = false,
                    isMonthCleared = true,
                    lang = "en",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onAddClick = {},
                    onEditClick = {},
                    onDeleteClick = {},
                    onRestoreMonthFromProfile = { restoreClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ot_list_cleared_month_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ot_list_restore_month_button").assertIsDisplayed()
        assertTrue(
            "Add OT FAB must be hidden on cleared months",
            composeTestRule.onAllNodesWithTag("add_ot_fab").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "PastMonthLockBanner must not render on cleared months",
            composeTestRule.onAllNodesWithTag("ot_list_locked_banner").fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithTag("ot_list_restore_month_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(restoreClicked)
    }

    @Test
    fun pieceRateScreen_clearedPastMonth_showsBannersOnBothTabs_keepsZeroPdfEnabled_andBlocksBonusEditor() {
        var restoreClicks = 0
        var showPdfHub by mutableStateOf(false)

        composeTestRule.setContent {
            MaterialTheme {
                if (!showPdfHub) {
                    com.example.ui.screens.PieceRateScreen(
                        selectedMonth = "2026-02",
                        pieceRecords = emptyList(),
                        profile = UserProfile(userName = "Worker", basicSalary = 12000.0),
                        summary = MonthlySummaryState(
                            isMonthCleared = true,
                            isLocked = false,
                            totalEstimatedEarnings = 0.0
                        ),
                        lang = "en",
                        onAddPieceClick = {},
                        onDeletePieceClick = {},
                        clearedMonths = setOf("2026-02"),
                        onRestoreMonthFromProfile = { restoreClicks += 1 }
                    )
                } else {
                    com.example.ui.screens.PdfDownloadHubScreen(
                        selectedMonth = "2026-02",
                        profile = UserProfile(userName = "Worker", basicSalary = 12000.0),
                        summary = MonthlySummaryState(
                            isMonthCleared = true,
                            isLocked = false,
                            totalEstimatedEarnings = 0.0
                        ),
                        lang = "en",
                        clearedMonths = setOf("2026-02"),
                        onRestoreMonthFromProfile = { restoreClicks += 1 }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Pure Piece Rate Screen (no top TabRow)
        assertTrue(
            "PieceRateScreen must not render obsolete slip_tab_button",
            composeTestRule.onAllNodesWithTag("slip_tab_button").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "PieceRateScreen must not render obsolete piece_tab_button",
            composeTestRule.onAllNodesWithTag("piece_tab_button").fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("piece_cleared_month_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("piece_restore_month_button").assertIsDisplayed()
        assertTrue(
            "Add Piece FAB must remain hidden on cleared months",
            composeTestRule.onAllNodesWithTag("add_piece_fab").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Piece PastMonthLockBanner must remain hidden on cleared months",
            composeTestRule.onAllNodesWithTag("piece_locked_banner").fetchSemanticsNodes().isEmpty()
        )

        // Switch to standalone PDF Download Hub
        showPdfHub = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payslip_cleared_month_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payslip_lazy_column")
            .performScrollToKey("pay_slip_executive_hero")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payslip_cleared_status_chip")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_pdf_button")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("payslip_lazy_column")
            .performScrollToKey("pay_slip_festival_bonus")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("festival_bonus_toggle_header")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("festival_bonus_cleared_notice")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("festival_bonus_restore_month_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(
            "Festival bonus editor button must remain hidden on cleared months",
            composeTestRule.onAllNodesWithTag("festival_bonus_edit_btn").fetchSemanticsNodes().isEmpty()
        )
        assertEquals(1, restoreClicks)
    }
}
