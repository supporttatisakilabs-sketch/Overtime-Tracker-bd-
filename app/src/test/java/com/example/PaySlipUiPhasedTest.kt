package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import com.example.ui.components.PaySlipActionDock
import com.example.ui.components.PaySlipExecutiveCard
import com.example.ui.components.PaySlipLedgerLineType
import com.example.ui.components.computePaySlipBreakdown
import com.example.ui.components.computePaySlipLedgerModel
import com.example.ui.viewmodel.MonthlySummaryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PaySlipUiPhasedTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleSummary(
        isCustom: Boolean = false,
        isLocked: Boolean = false
    ): MonthlySummaryState {
        return if (isCustom) {
            // Custom mode: grossSalary == basicSalary = 18000, OT = 2500, Deduction = 1000 -> Net = 19500
            MonthlySummaryState(
                companyName = "Apex Knitwear",
                userName = "Rahim Uddin",
                designation = "Senior Operator",
                workerId = "EMP-402",
                grade = "Grade 4",
                basicSalary = 18000.0,
                grossSalary = 18000.0,
                totalOtHours = 20.0,
                hourlyOtRate = 125.0,
                totalOtAmount = 2500.0,
                advanceDeduction = 1000.0,
                totalEstimatedEarnings = 19500.0,
                regularDutyDays = 22,
                nightShiftDays = 4,
                isCustomSalary = true,
                isLocked = isLocked
            )
        } else {
            // Labor law mode: grossSalary = 14000, OT = 3000, Night = 400, Tiffin = 200, Piece = 800,
            // Attendance = 1000, Festival = 5000 -> Gross Earnings = 24400
            // Deductions: Absent = 400, Advance = 1000, Apon Bazar = 600 -> 2000
            // Net Payable = 22400
            MonthlySummaryState(
                companyName = "Delta Apparel Ltd",
                userName = "Karim Mia",
                designation = "Operator",
                workerId = "ID-109",
                grade = "Grade 3",
                basicSalary = 8000.0,
                houseRent = 4000.0,
                medicalAllowance = 750.0,
                conveyanceAllowance = 450.0,
                foodAllowance = 800.0,
                allowances = 6000.0,
                grossSalary = 14000.0,
                totalOtHours = 30.0,
                hourlyOtRate = 100.0,
                totalOtAmount = 3000.0,
                nightBillCount = 4,
                nightBillTotal = 400.0,
                tiffinBillCount = 4,
                tiffinBillTotal = 200.0,
                totalPieceAmount = 800.0,
                attendanceBonus = 1000.0,
                festivalBonus = 5000.0,
                dailyAbsentRate = 400.0,
                absentDeduction = 400.0,
                advanceDeduction = 1000.0,
                aponBazarDeduction = 600.0,
                totalEstimatedEarnings = 22400.0,
                regularDutyDays = 20,
                dayShiftDays = 2,
                nightShiftDays = 4,
                holidayDutyDays = 1,
                leaveDays = 1,
                absentDays = 1,
                isCustomSalary = false,
                isLocked = isLocked
            )
        }
    }

    @Test
    fun phase1_computePaySlipBreakdown_matchesMathInBothModes() {
        val labor = sampleSummary(isCustom = false)
        val laborBreakdown = computePaySlipBreakdown(labor)
        assertEquals(24400.0, laborBreakdown.grossEarnings, 0.01)
        assertEquals(2000.0, laborBreakdown.totalDeductions, 0.01)
        assertEquals(22400.0, laborBreakdown.netPayable, 0.01)
        assertEquals(27, laborBreakdown.totalDutyDays)
        assertEquals(
            laborBreakdown.netPayable,
            laborBreakdown.grossEarnings - laborBreakdown.totalDeductions,
            0.01
        )

        val custom = sampleSummary(isCustom = true)
        val customBreakdown = computePaySlipBreakdown(custom)
        assertEquals(20500.0, customBreakdown.grossEarnings, 0.01)
        assertEquals(1000.0, customBreakdown.totalDeductions, 0.01)
        assertEquals(19500.0, customBreakdown.netPayable, 0.01)
        assertEquals(26, customBreakdown.totalDutyDays)
    }

    @Test
    fun phase1_executiveCard_displaysHeader3KpisAndLockChipCallback() {
        var unlockClicked = false
        var lockClicked = false

        composeTestRule.setContent {
            MaterialTheme {
                PaySlipExecutiveCard(
                    selectedMonth = "2026-04",
                    summary = sampleSummary(isCustom = false, isLocked = true),
                    lang = "en",
                    isBnDigits = false,
                    isPastMonth = true,
                    onUnlockClick = { unlockClicked = true },
                    onLockClick = { lockClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("payslip_executive_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payslip_kpi_earnings").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payslip_kpi_deductions").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payslip_kpi_net_payable").assertIsDisplayed()
        composeTestRule.onNodeWithText("Delta Apparel Ltd", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("payslip_lock_status_chip").assertIsDisplayed().performClick()

        assertTrue(unlockClicked)
        assertTrue(!lockClicked)
    }

    @Test
    fun phase1_pieceRateScreen_rendersZeroPreviewPdfHubInsidePdfTab() {
        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.screens.PieceRateScreen(
                    selectedMonth = "2026-04",
                    pieceRecords = emptyList(),
                    profile = com.example.data.model.UserProfile(
                        companyName = "Delta Apparel Ltd",
                        userName = "Karim Mia",
                        basicSalary = 8000.0
                    ),
                    summary = sampleSummary(isCustom = false, isLocked = true),
                    lang = "en",
                    onAddPieceClick = {},
                    onDeletePieceClick = {},
                    requestedSubTab = 1,
                    requestedSubTabTriggerId = 1
                )
            }
        }

        // Zero-preview PDF Download Hub and 3 scopes are visible
        composeTestRule.onNodeWithTag("pdf_download_hub_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pdf_scope_monthly").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pdf_scope_date_range").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pdf_scope_full_year").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payslip_lock_status_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_pdf_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_summary_card_button").assertIsDisplayed()

        // Zero disclosure invariants: NO salary, profile, KPI, or ledger text on screen
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_executive_card").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_kpi_net_payable").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_ledger_toggle_row").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("share_slip_button").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Delta Apparel Ltd", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Karim Mia", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("22400", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun zeroPreviewHub_switchesScopesAndDispatchesDownloads() {
        var steppedMonth: String? = null
        var downloadedMonthly: String? = null
        var downloadedRange: Pair<String, String>? = null
        var downloadedYear: String? = null
        var shareCardOpened = false

        composeTestRule.setContent {
            MaterialTheme {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    com.example.ui.components.PdfDownloadHubCard(
                        selectedMonth = "2026-04",
                        isMonthLocked = false,
                        isPastMonth = true,
                        lang = "en",
                        isBnDigits = false,
                        isGeneratingPdf = false,
                        isPreparingPdfAd = false,
                        onSelectMonth = { steppedMonth = it },
                        onUnlockClick = {},
                        onLockClick = {},
                        onDownloadMonthlyPdf = { downloadedMonthly = it },
                        onDownloadDateRangePdf = { s, e -> downloadedRange = s to e },
                        onDownloadAnnualPdf = { downloadedYear = it },
                        onOpenShareCard = { shareCardOpened = true }
                    )
                }
            }
        }

        // Monthly scope: step previous month & download
        composeTestRule.onNodeWithTag("pdf_month_prev").performClick()
        assertEquals("2026-03", steppedMonth)
        composeTestRule.onNodeWithTag("download_pdf_button").performScrollTo().performClick()
        assertEquals("2026-04", downloadedMonthly)

        // Date range scope: start/end selectors + presets + download
        composeTestRule.onNodeWithTag("pdf_scope_date_range").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pdf_range_start_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pdf_range_end_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pdf_preset_7_days").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pdf_preset_this_month").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("download_pdf_button").performScrollTo().performClick()
        assertEquals("2026-04-01", downloadedRange?.first)
        assertTrue((downloadedRange?.second ?: "").startsWith("2026-04-"))

        // Full year scope: step previous year & download
        composeTestRule.onNodeWithTag("pdf_scope_full_year").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pdf_year_prev").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("download_pdf_button").performScrollTo().performClick()
        assertEquals("2025", downloadedYear)

        // Info toggle & secondary share card
        composeTestRule.onNodeWithTag("payslip_pdf_info_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payslip_pdf_info_note").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_summary_card_button").performScrollTo().performClick()
        assertTrue(shareCardOpened)
    }

    @Test
    fun phase2_computePaySlipLedgerModel_filtersCustomVsLaborLawAndSumsMatch() {
        val laborModel = computePaySlipLedgerModel(sampleSummary(isCustom = false))
        assertTrue(laborModel.earningLines.any { it.type == PaySlipLedgerLineType.BASIC_SALARY })
        assertTrue(laborModel.earningLines.any { it.type == PaySlipLedgerLineType.HOUSE_RENT })
        assertEquals(
            laborModel.breakdown.grossEarnings,
            laborModel.earningLines.sumOf { it.amount },
            0.01
        )
        assertEquals(
            laborModel.breakdown.totalDeductions,
            laborModel.deductionLines.sumOf { it.amount },
            0.01
        )

        val customModel = computePaySlipLedgerModel(sampleSummary(isCustom = true))
        assertTrue(customModel.earningLines.any { it.type == PaySlipLedgerLineType.CUSTOM_TOTAL_SALARY })
        assertTrue(customModel.earningLines.none { it.type == PaySlipLedgerLineType.HOUSE_RENT })
        assertEquals(
            customModel.breakdown.grossEarnings,
            customModel.earningLines.sumOf { it.amount },
            0.01
        )
        assertEquals(
            customModel.breakdown.totalDeductions,
            customModel.deductionLines.sumOf { it.amount },
            0.01
        )
    }

    @Test
    fun phase2_expandableLedger_isCollapsedByDefaultAndTogglesCleanly() {
        composeTestRule.setContent {
            MaterialTheme {
                PaySlipExecutiveCard(
                    selectedMonth = "2026-04",
                    summary = sampleSummary(isCustom = false, isLocked = false),
                    lang = "en",
                    isBnDigits = false,
                    isPastMonth = false,
                    onUnlockClick = {},
                    onLockClick = {}
                )
            }
        }

        // Default collapsed
        composeTestRule.onNodeWithTag("payslip_ledger_toggle_row").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_ledger_content").fetchSemanticsNodes().isEmpty())

        // Expand on tap
        composeTestRule.onNodeWithTag("payslip_ledger_toggle_row").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payslip_ledger_content").assertIsDisplayed()

        // Collapse on second tap
        composeTestRule.onNodeWithTag("payslip_ledger_toggle_row").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_ledger_content").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun phase3_actionDock_togglesPdfInfoAndInvokesButtons() {
        var pdfClicked = false
        var shareSlipClicked = false
        var shareCardClicked = false

        composeTestRule.setContent {
            MaterialTheme {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    PaySlipExecutiveCard(
                        selectedMonth = "2026-04",
                        summary = sampleSummary(isCustom = false, isLocked = false),
                        lang = "en",
                        isBnDigits = false,
                        isPastMonth = false,
                        onUnlockClick = {},
                        onLockClick = {},
                        actionDockContent = {
                            PaySlipActionDock(
                                isGeneratingPdf = false,
                                isPreparingPdfAd = false,
                                onDownloadPdfClick = { pdfClicked = true },
                                onShareSlipClick = { shareSlipClicked = true },
                                onOpenShareCard = { shareCardClicked = true }
                            )
                        }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("payslip_action_dock").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_pdf_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("share_slip_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("share_summary_card_button").performScrollTo().assertIsDisplayed().performClick()

        assertTrue(pdfClicked)
        assertTrue(shareSlipClicked)
        assertTrue(shareCardClicked)

        // PDF note hidden by default, expands on toggle
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_pdf_info_note").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("payslip_pdf_info_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payslip_pdf_info_note").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("payslip_pdf_info_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_pdf_info_note").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun phase4_paySlipTab_sectionHeadersAndCollapsibleCardsWorkCleanly() {
        val sampleExpenses = listOf(
            com.example.data.model.PersonalExpenseRecord(
                id = 1L,
                yearMonth = "2026-04",
                note = "Home",
                amount = 4000.0,
                category = "HOME_REMITTANCE",
                date = "2026-04-05"
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.screens.PieceRateScreen(
                    selectedMonth = "2026-04",
                    pieceRecords = emptyList(),
                    profile = com.example.data.model.UserProfile(
                        companyName = "Delta Apparel Ltd",
                        userName = "Karim Mia",
                        basicSalary = 8000.0
                    ),
                    summary = sampleSummary(isCustom = false, isLocked = false),
                    lang = "en",
                    onAddPieceClick = {},
                    onDeletePieceClick = {},
                    requestedSubTab = 1,
                    requestedSubTabTriggerId = 1,
                    personalExpenses = sampleExpenses
                )
            }
        }

        val listNode = composeTestRule.onNodeWithTag("payslip_lazy_column")

        // 1. Monthly add-ons section header & Festival Bonus collapsed by default
        listNode.performScrollToKey("pay_slip_section_addons_header")
        composeTestRule.onNodeWithTag("payslip_section_addons_header").assertIsDisplayed()

        listNode.performScrollToKey("pay_slip_festival_bonus")
        composeTestRule.onNodeWithTag("festival_bonus_card").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("festival_bonus_edit_btn").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("festival_bonus_toggle_header").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("festival_bonus_edit_btn").assertIsDisplayed()

        // 2. Personal Budget collapsed by default -> expands cleanly
        listNode.performScrollToKey("pay_slip_personal_budget")
        composeTestRule.onNodeWithTag("payslip_personal_budget_card").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_budget_expanded_body").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("payslip_budget_toggle_header").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payslip_budget_expanded_body").assertIsDisplayed()

        // 3. Annual section header & Annual Analytics collapsed by default -> expands cleanly
        listNode.performScrollToKey("pay_slip_section_annual_header")
        composeTestRule.onNodeWithTag("payslip_section_annual_header").assertIsDisplayed()

        listNode.performScrollToKey("pay_slip_annual_analytics")
        composeTestRule.onNodeWithTag("annual_analytics_card").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("annual_goal_tracker_card").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("annual_analytics_toggle_header").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("annual_goal_tracker_card").assertIsDisplayed()
    }
}
