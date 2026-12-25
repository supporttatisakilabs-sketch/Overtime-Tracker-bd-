package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import com.example.data.model.PersonalExpenseRecord
import com.example.data.model.UserProfile
import com.example.ui.screens.PdfDownloadHubScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.AppCustomizeManager
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class PdfDownloadHubScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rendersAllFourCards_andBackButtonInvokesCallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppCustomizeManager.setShowPersonalExpenseCard(context, true)
        var backClicks = 0

        composeTestRule.setContent {
            MyApplicationTheme {
                PdfDownloadHubScreen(
                    selectedMonth = "2026-12",
                    profile = UserProfile(userName = "Worker", basicSalary = 10400.0),
                    summary = MonthlySummaryState(
                        basicSalary = 10400.0,
                        grossSalary = 18000.0,
                        totalEstimatedEarnings = 19500.0
                    ),
                    lang = "en",
                    personalExpenses = listOf(
                        PersonalExpenseRecord(
                            id = 1L,
                            category = "HOME_REMITTANCE",
                            date = "2026-12-10",
                            yearMonth = "2026-12",
                            amount = 5000.0,
                            note = "Home"
                        )
                    ),
                    onBackClick = { backClicks++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("pdf_download_hub_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pdf_hub_back_button").assertIsDisplayed().performClick()
        assertEquals(1, backClicks)

        val listNode = composeTestRule.onNodeWithTag("payslip_lazy_column")
        listNode.performScrollToKey("pay_slip_executive_hero")
        composeTestRule.onNodeWithTag("pdf_download_hub_card").assertIsDisplayed()

        listNode.performScrollToKey("pay_slip_festival_bonus")
        composeTestRule.onNodeWithTag("festival_bonus_card").assertIsDisplayed()

        listNode.performScrollToKey("pay_slip_personal_budget")
        composeTestRule.onNodeWithTag("payslip_personal_budget_card").assertIsDisplayed()

        listNode.performScrollToKey("pay_slip_annual_analytics")
        composeTestRule.onNodeWithTag("annual_analytics_card").assertIsDisplayed()
    }

    @Test
    fun showsClearedMonthBanner_whenMonthIsCleared() {
        composeTestRule.setContent {
            MyApplicationTheme {
                PdfDownloadHubScreen(
                    selectedMonth = "2026-11",
                    profile = UserProfile(userName = "Worker", basicSalary = 10400.0),
                    summary = MonthlySummaryState(isMonthCleared = true),
                    lang = "en",
                    clearedMonths = setOf("2026-11")
                )
            }
        }

        composeTestRule.onNodeWithTag("payslip_cleared_month_banner").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "ar-w360dp-h780dp")
    fun rendersCleanlyInArabicRtlCompactScreen() {
        composeTestRule.setContent {
            MyApplicationTheme {
                PdfDownloadHubScreen(
                    selectedMonth = "2026-12",
                    profile = UserProfile(userName = "Worker", basicSalary = 10400.0),
                    summary = MonthlySummaryState(basicSalary = 10400.0, grossSalary = 18000.0),
                    lang = "ar"
                )
            }
        }

        composeTestRule.onNodeWithTag("pdf_download_hub_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pdf_hub_back_button").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("تنزيل PDF").onFirst().assertIsDisplayed()
    }
}
