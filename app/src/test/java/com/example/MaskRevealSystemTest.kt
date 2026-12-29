package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.PersonalExpenseRecord
import com.example.ui.components.AnnualLeaveBalanceCard
import com.example.ui.components.EarnedLeaveCompactCard
import com.example.ui.components.PersonalExpenseSummaryCard
import com.example.util.AnnualLeaveBalanceSummary
import com.example.util.EarnedLeaveSummary
import com.example.util.MaskRevealController
import com.example.util.MaskUnlockDecision
import com.example.util.MaskedCardKey
import com.example.util.RewardedUnlockProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MaskRevealSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun controller_defaultsAllCardsMasked_andRevealsIndependently() = runTest {
        val controller = MaskRevealController(scope = backgroundScope)
        MaskedCardKey.entries.forEach { key ->
            assertFalse(controller.isRevealed(key))
        }

        controller.onToggle(MaskedCardKey.EARNED_LEAVE)
        runCurrent()

        assertTrue(controller.isRevealed(MaskedCardKey.EARNED_LEAVE))
        assertFalse(controller.isRevealed(MaskedCardKey.LEAVE_BALANCE))
        assertFalse(controller.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        controller.release()
    }

    @Test
    fun controller_autoHidesAfterThreeSeconds_andCancelsOnManualHide() = runTest {
        val controller = MaskRevealController(scope = backgroundScope)

        controller.onToggle(MaskedCardKey.PERSONAL_EXPENSE)
        runCurrent()
        assertTrue(controller.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        assertEquals(3, controller.stateFor(MaskedCardKey.PERSONAL_EXPENSE).remainingSecondsCeil)

        advanceTimeBy(1_500L)
        runCurrent()
        assertTrue(controller.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        assertEquals(2, controller.stateFor(MaskedCardKey.PERSONAL_EXPENSE).remainingSecondsCeil)

        advanceTimeBy(1_600L)
        runCurrent()
        assertFalse(controller.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))

        // Manual hide cancels timer immediately
        controller.onToggle(MaskedCardKey.LEAVE_BALANCE)
        runCurrent()
        assertTrue(controller.isRevealed(MaskedCardKey.LEAVE_BALANCE))
        controller.onToggle(MaskedCardKey.LEAVE_BALANCE)
        runCurrent()
        assertFalse(controller.isRevealed(MaskedCardKey.LEAVE_BALANCE))
        controller.release()
    }

    @Test
    fun controller_hideAllAndRapidRetriggerResetSafely() = runTest {
        val controller = MaskRevealController(scope = backgroundScope)

        controller.reveal(MaskedCardKey.EARNED_LEAVE)
        runCurrent()
        advanceTimeBy(2_000L)
        runCurrent()
        // Re-trigger fresh 3s timer before the previous one ends
        controller.reveal(MaskedCardKey.EARNED_LEAVE)
        runCurrent()
        advanceTimeBy(2_000L)
        runCurrent()
        assertTrue("Re-triggered timer should still be active", controller.isRevealed(MaskedCardKey.EARNED_LEAVE))

        controller.reveal(MaskedCardKey.LEAVE_BALANCE)
        runCurrent()
        assertTrue(controller.isRevealed(MaskedCardKey.LEAVE_BALANCE))

        controller.hideAll()
        runCurrent()
        MaskedCardKey.entries.forEach { key ->
            assertFalse(controller.isRevealed(key))
        }
        controller.release()
    }

    @Test
    fun controller_respectsOptionalRewardedUnlockProviderHook() = runTest {
        val denyProvider = RewardedUnlockProvider { MaskUnlockDecision.Deny }
        val denyController = MaskRevealController(scope = backgroundScope, unlockProvider = denyProvider)
        denyController.onToggle(MaskedCardKey.PERSONAL_EXPENSE)
        runCurrent()
        assertFalse(denyController.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        denyController.release()

        val customDurationProvider = RewardedUnlockProvider { MaskUnlockDecision.Allow(durationMs = 5_000L) }
        val allowController = MaskRevealController(scope = backgroundScope, unlockProvider = customDurationProvider)
        allowController.onToggle(MaskedCardKey.PERSONAL_EXPENSE)
        runCurrent()
        assertTrue(allowController.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        advanceTimeBy(3_500L)
        runCurrent()
        assertTrue("Custom rewarded unlock duration must stay open past 3s", allowController.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        advanceTimeBy(1_600L)
        runCurrent()
        assertFalse(allowController.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        allowController.release()
    }

    @Test
    fun earnedLeaveCardAndDialog_maskValuesByDefault_andRevealViaEyeToggle() {
        val dispatcher = StandardTestDispatcher()
        val testScope = TestScope(dispatcher)
        val controller = MaskRevealController(scope = testScope)
        val summary = EarnedLeaveSummary(
            year = "2026",
            regularAndShiftDays = 109,
            holidayWorkedDays = 17,
            holidayZeroOtDays = 8,
            absentDays = 3,
            leaveDays = 4,
            weeklyOffDays = 20,
            presentDays = 126,
            earnedLeaveDays = 7,
            progressDaysInCycle = 0,
            daysUntilNextLeave = 18
        )

        composeTestRule.setContent {
            MaterialTheme {
                EarnedLeaveCompactCard(
                    summary = summary,
                    isBnDigits = false,
                    maskController = controller
                )
            }
        }

        // Default masked: real numbers must not appear and TalkBack hears safe hidden description
        assertTrue(composeTestRule.onAllNodesWithText("7 days earned", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("126", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("earned_leave_badge", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithContentDescription(
                "Hidden value. Tap the eye icon to view.",
                useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty()
        )

        // Tap eye icon -> reveals values
        composeTestRule.onNodeWithTag("earned_leave_mask_toggle").performClick()
        dispatcher.scheduler.runCurrent()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("7 days earned", substring = true, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("126", substring = true, useUnmergedTree = true).assertIsDisplayed()

        // Advance past 3s -> automatically re-masks
        dispatcher.scheduler.advanceTimeBy(3_100L)
        dispatcher.scheduler.runCurrent()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("7 days earned", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Open dialog while masked -> breakdown values remain masked
        composeTestRule.onNodeWithTag("earned_leave_compact_card").performClick()
        composeTestRule.onNodeWithTag("earned_leave_breakdown_dialog").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithText("109 days", substring = true).fetchSemanticsNodes().isEmpty())

        // Reveal via dialog eye icon -> breakdown numbers appear
        composeTestRule.onNodeWithTag("earned_leave_dialog_mask_toggle").performClick()
        dispatcher.scheduler.runCurrent()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("109 days", substring = true).assertIsDisplayed()
        controller.release()
    }

    @Test
    fun annualLeaveBalanceCard_masksValuesByDefault_andTogglesCleanly() {
        val dispatcher = StandardTestDispatcher()
        val testScope = TestScope(dispatcher)
        val controller = MaskRevealController(scope = testScope)
        val balance = AnnualLeaveBalanceSummary(
            year = "2026",
            casualUsed = 3,
            casualLimit = 10,
            casualRemaining = 7,
            sickUsed = 2,
            sickLimit = 14,
            sickRemaining = 12,
            earnedAccrued = 7,
            earnedUsed = 1,
            earnedRemaining = 6,
            maternityUsed = 4,
            unspecifiedUsed = 1
        )

        composeTestRule.setContent {
            MaterialTheme {
                AnnualLeaveBalanceCard(
                    balance = balance,
                    isBnDigits = false,
                    maskController = controller
                )
            }
        }

        // Masked by default
        assertTrue(composeTestRule.onAllNodesWithText("3 / 10", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("2 / 14", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Earned: 6", substring = true).fetchSemanticsNodes().isEmpty())

        // Reveal
        composeTestRule.onNodeWithTag("leave_balance_mask_toggle").performClick()
        dispatcher.scheduler.runCurrent()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("3 / 10", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("2 / 14", substring = true).assertIsDisplayed()

        // Tap again -> hides immediately
        composeTestRule.onNodeWithTag("leave_balance_mask_toggle").performClick()
        dispatcher.scheduler.runCurrent()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("3 / 10", substring = true).fetchSemanticsNodes().isEmpty())
        controller.release()
    }

    @Test
    fun personalExpenseCard_masksAmountsByDefault_keepsActionsUsable_andRevealsOnTap() {
        val dispatcher = StandardTestDispatcher()
        val testScope = TestScope(dispatcher)
        val controller = MaskRevealController(scope = testScope)
        var addClicked = false
        val expenses = listOf(
            PersonalExpenseRecord(
                id = 1L,
                date = "2026-12-10",
                yearMonth = "2026-12",
                category = "HOME_REMITTANCE",
                amount = 15000.0,
                note = "Sent to mother"
            ),
            PersonalExpenseRecord(
                id = 2L,
                date = "2026-12-12",
                yearMonth = "2026-12",
                category = "SAVINGS",
                amount = 5000.0,
                note = "Monthly DPS"
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                PersonalExpenseSummaryCard(
                    expenses = expenses,
                    isBnDigits = false,
                    onAddClick = { addClicked = true },
                    onEditClick = {},
                    onDeleteClick = {},
                    maskController = controller
                )
            }
        }

        // Masked by default; notes and + Add stay visible and usable
        assertTrue(composeTestRule.onAllNodesWithText("15,000", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("20,000", substring = true).fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithText("Sent to mother", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_personal_expense_btn").performClick()
        assertTrue("Add button must remain usable while masked", addClicked)

        // Tap eye icon -> reveals KPI totals and individual row amounts
        composeTestRule.onNodeWithTag("personal_expense_mask_toggle").performClick()
        dispatcher.scheduler.runCurrent()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("15,000", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("20,000", substring = true).fetchSemanticsNodes().isNotEmpty())

        // hideAll() (like ON_PAUSE) re-masks immediately
        controller.hideAll()
        dispatcher.scheduler.runCurrent()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText("15,000", substring = true).fetchSemanticsNodes().isEmpty())
        controller.release()
    }
}
