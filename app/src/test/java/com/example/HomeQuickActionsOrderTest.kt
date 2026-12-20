package com.example

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.model.UserProfile
import com.example.ui.screens.HomeScreen
import com.example.ui.viewmodel.MonthlySummaryState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class HomeQuickActionsOrderTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun quickActionsDock_ltr_ordersAponBazarAdvanceTodaysOt_andWiresExactActions() {
        var quickOtClicked = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                MaterialTheme {
                    HomeScreen(
                        selectedMonth = "2026-12",
                        summary = MonthlySummaryState(
                            isMonthCleared = false,
                            isLocked = false,
                            basicSalary = 11180.0,
                            grossSalary = 20000.0
                        ),
                        profile = UserProfile(userName = "Worker", basicSalary = 11180.0),
                        recentRecords = emptyList(),
                        effectiveLang = "bn",
                        selectedSettingTag = "bn",
                        onPreviousMonth = {},
                        onNextMonth = {},
                        onOpenLanguagePicker = {},
                        onQuickAddOtClick = { quickOtClicked = true },
                        onEditTargetClick = {},
                        onRecordClick = {},
                        onViewAllClick = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_quick_actions_dock")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_quick_actions_dock").assertIsDisplayed()
        val aponBounds = composeTestRule.onNodeWithTag("add_apon_bazar_button").getUnclippedBoundsInRoot()
        val advanceBounds = composeTestRule.onNodeWithTag("add_advance_button").getUnclippedBoundsInRoot()
        val otBounds = composeTestRule.onNodeWithTag("quick_add_ot_button").getUnclippedBoundsInRoot()

        assertTrue("Apon Bazar must be left of Advance in LTR", aponBounds.left < advanceBounds.left)
        assertTrue("Advance must be left of Today's OT in LTR", advanceBounds.left < otBounds.left)
        assertTrue("Apon Bazar touch height must be >= 48dp", (aponBounds.bottom - aponBounds.top) >= 48.dp)
        assertTrue("Advance touch height must be >= 48dp", (advanceBounds.bottom - advanceBounds.top) >= 48.dp)
        assertTrue("Today's OT touch height must be >= 48dp", (otBounds.bottom - otBounds.top) >= 48.dp)

        // Verify Apon Bazar opens Apon Bazar sheet
        composeTestRule.onNodeWithTag("add_apon_bazar_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("apon_bazar_sheet").assertIsDisplayed()
        composeTestRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        // Verify Advance opens Advance sheet
        composeTestRule.onNodeWithTag("add_advance_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("advance_deduction_sheet").assertIsDisplayed()
        composeTestRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        // Verify Today's OT invokes quick OT callback
        composeTestRule.onNodeWithTag("quick_add_ot_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue("Today's OT button must trigger onQuickAddOtClick", quickOtClicked)
    }

    @Test
    fun quickActionsDock_rtl_mirrorsOrderNaturally() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    HomeScreen(
                        selectedMonth = "2026-12",
                        summary = MonthlySummaryState(
                            isMonthCleared = false,
                            isLocked = false,
                            basicSalary = 11180.0,
                            grossSalary = 20000.0
                        ),
                        profile = UserProfile(userName = "Worker", basicSalary = 11180.0),
                        recentRecords = emptyList(),
                        effectiveLang = "ar",
                        selectedSettingTag = "ar",
                        onPreviousMonth = {},
                        onNextMonth = {},
                        onOpenLanguagePicker = {},
                        onQuickAddOtClick = {},
                        onEditTargetClick = {},
                        onRecordClick = {},
                        onViewAllClick = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_quick_actions_dock")
        composeTestRule.waitForIdle()

        val aponBounds = composeTestRule.onNodeWithTag("add_apon_bazar_button").getUnclippedBoundsInRoot()
        val advanceBounds = composeTestRule.onNodeWithTag("add_advance_button").getUnclippedBoundsInRoot()
        val otBounds = composeTestRule.onNodeWithTag("quick_add_ot_button").getUnclippedBoundsInRoot()

        assertTrue("Today's OT must mirror to the left in RTL", otBounds.left < advanceBounds.left)
        assertTrue("Advance must stay center of Apon Bazar in RTL", advanceBounds.left < aponBounds.left)
    }

    @Test
    fun quickActionsDock_lockedMonth_blocksAllThreeActions() {
        var quickOtClicked = false

        composeTestRule.setContent {
            MaterialTheme {
                HomeScreen(
                    selectedMonth = "2026-01",
                    summary = MonthlySummaryState(
                        isMonthCleared = false,
                        isLocked = true,
                        basicSalary = 11180.0,
                        grossSalary = 20000.0
                    ),
                    profile = UserProfile(userName = "Worker", basicSalary = 11180.0),
                    recentRecords = emptyList(),
                    effectiveLang = "en",
                    selectedSettingTag = "en",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onOpenLanguagePicker = {},
                    onQuickAddOtClick = { quickOtClicked = true },
                    onEditTargetClick = {},
                    onRecordClick = {},
                    onViewAllClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_quick_actions_dock")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_apon_bazar_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("apon_bazar_sheet").fetchSemanticsNodes().isEmpty())
        composeTestRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_advance_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("advance_deduction_sheet").fetchSemanticsNodes().isEmpty())
        composeTestRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("quick_add_ot_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse("Locked month must block Today's OT callback", quickOtClicked)
    }
}
