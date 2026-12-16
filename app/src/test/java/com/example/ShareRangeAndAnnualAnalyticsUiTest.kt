package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DeductionRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.components.AnnualAnalyticsChartCard
import com.example.ui.components.ShareSummaryCardBottomSheet
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.AppCustomizeManager
import com.example.util.ShareCardPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareRangeAndAnnualAnalyticsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppCustomizeManager.setAnnualIncomeGoal(context, "2026", 0.0)
    }

    @Test
    fun shareSummaryCardSheet_weeklyShowsDateRangePickerAndPreset() {
        val profile = UserProfile(basicSalary = 12000.0, companyName = "Delta Garments")
        val ot = listOf(
            OvertimeRecord(id = 1, date = "2026-11-29", yearMonth = "2026-11", otHours = 3.0),
            OvertimeRecord(id = 2, date = "2026-12-03", yearMonth = "2026-12", otHours = 2.0)
        )
        val summary = MonthlySummaryState(basicSalary = 12000.0, grossSalary = 18000.0, totalEstimatedEarnings = 18000.0)

        composeTestRule.setContent {
            MaterialTheme {
                ShareSummaryCardBottomSheet(
                    initialPeriod = ShareCardPeriod.MONTHLY,
                    selectedMonth = "2026-12",
                    profile = profile,
                    summary = summary,
                    otRecords = ot.filter { it.yearMonth == "2026-12" },
                    pieceRecords = emptyList(),
                    deductions = emptyList(),
                    langTag = "en",
                    allOtRecords = ot,
                    onDismiss = {}
                )
            }
        }

        // Hidden in Monthly mode
        assertTrue(composeTestRule.onAllNodesWithTag("share_weekly_range_panel").fetchSemanticsNodes().isEmpty())

        // Switch to Weekly / Custom mode
        composeTestRule.onNodeWithTag("share_period_weekly_btn").performClick()
        composeTestRule.onNodeWithTag("share_weekly_range_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_range_preset_7_days").assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_range_start_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_range_end_btn").assertIsDisplayed()

        // Tapping Start Date opens DatePicker dialog (2nd "From Date" node is dialog title)
        composeTestRule.onNodeWithTag("share_range_start_btn").performClick()
        assertEquals(2, composeTestRule.onAllNodesWithText("From Date").fetchSemanticsNodes().size)
        composeTestRule.onAllNodesWithText("From Date").onLast().assertIsDisplayed()
    }

    @Test
    fun annualAnalyticsCard_displaysKpiCombinedModeInspectorShareAndPersistsGoal() {
        val profile = UserProfile(basicSalary = 10000.0, attendanceBonus = 500.0, companyName = "BD Apparel")
        val ot = listOf(
            OvertimeRecord(id = 1, date = "2026-01-10", yearMonth = "2026-01", otHours = 8.0),
            OvertimeRecord(id = 2, date = "2026-02-14", yearMonth = "2026-02", otHours = 16.0)
        )
        val piece = listOf(
            PieceRateRecord(id = 1, date = "2026-02-16", yearMonth = "2026-02", itemName = "Collar", pieceCount = 25, ratePerPiece = 20.0, totalAmount = 500.0)
        )
        val ded = listOf(
            DeductionRecord(id = 1, type = "ADVANCE", date = "2026-02-20", yearMonth = "2026-02", amount = 300.0)
        )

        composeTestRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AnnualAnalyticsChartCard(
                        selectedMonth = "2026-02",
                        currentCalendarYm = "2026-02",
                        profile = profile,
                        allMonthSettings = emptyList(),
                        allOtRecords = ot,
                        allPieceRecords = piece,
                        allDeductions = ded,
                        festivalBonusesByMonth = emptyMap(),
                        lang = "en",
                        isBnDigits = false,
                        onOpenMonth = {}
                    )
                }
            }
        }

        // Goal tracker, KPIs, Inspector & Share button visible (scroll to lower cards in viewport)
        composeTestRule.onNodeWithTag("annual_goal_tracker_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("annual_kpi_insights_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("annual_month_inspector_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("annual_analytics_share_btn").performScrollTo().assertIsDisplayed()

        // Switch to Combined chart mode and verify legend appears
        composeTestRule.onNodeWithTag("annual_chart_mode_combined").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("annual_combined_legend").performScrollTo().assertIsDisplayed()

        // Set annual income goal and verify SharedPreferences persistence
        composeTestRule.onNodeWithTag("annual_goal_set_btn").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("annual_goal_input").performTextReplacement("250000")
        composeTestRule.onNodeWithTag("annual_goal_save_btn").performClick()

        assertEquals(250000.0, AppCustomizeManager.getAnnualIncomeGoal(context, "2026"), 0.001)
    }

    @Test
    fun annualReportPlainText_formatsLocalizedSummaryWithGoal() {
        val profile = UserProfile(basicSalary = 10000.0, userName = "Karim", companyName = "Green Garments")
        val ot = listOf(
            OvertimeRecord(id = 1, date = "2026-01-12", yearMonth = "2026-01", otHours = 12.0)
        )
        val metrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-01",
            profile = profile,
            allMonthSettings = emptyList(),
            allOtRecords = ot,
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = emptyMap()
        )
        val insights = AnnualAnalyticsAggregator.computeInsights(metrics, annualGoalAmount = 200000.0)
        val reportEn = AnnualAnalyticsAggregator.formatAnnualReportPlainText(
            context = context,
            targetYear = "2026",
            profile = profile,
            insights = insights,
            langTag = "en"
        )
        assertTrue(reportEn.contains("Annual Income & OT Report (2026)"))
        assertTrue(reportEn.contains("Green Garments"))
        assertTrue(reportEn.contains("Annual Target:"))
    }
}
