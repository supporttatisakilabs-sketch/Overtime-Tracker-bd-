package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.OvertimeRecord
import com.example.data.model.TrashItem
import com.example.data.model.UserProfile
import com.example.ui.components.PaydayPickerDialog
import com.example.ui.screens.OtListScreen
import com.example.ui.screens.ProfileGoogleAccountSection
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QuickOtEntryDialog
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.TrashManagementDialog
import com.example.util.AppCustomizeManager
import com.example.util.GlobalSearchEngine
import com.example.util.LanguageManager
import com.example.util.OtEntryInputMode
import com.example.util.OtListDisplayMode
import com.example.util.PaydayCountdownCalculator
import com.example.util.PaydayDisplayMode
import com.example.util.TrashCountdownCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.text.SimpleDateFormat
import java.util.Locale
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppCustomizeAndOtListTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppCustomizeManager.resetToDefault(context)
    }

    @Test
    fun appCustomizeManager_persistsBothModesLocallyAndResetsSafely() {
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.getOtDisplayMode(context))
        assertEquals(OtEntryInputMode.QUICK_HOURS, AppCustomizeManager.getOtEntryInputMode(context))

        AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.CALENDAR)
        AppCustomizeManager.setOtEntryInputMode(context, OtEntryInputMode.PUNCH_TIME)

        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.getOtDisplayMode(context))
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.otDisplayModeFlow.value)
        assertEquals(OtEntryInputMode.PUNCH_TIME, AppCustomizeManager.getOtEntryInputMode(context))
        assertEquals(OtEntryInputMode.PUNCH_TIME, AppCustomizeManager.otEntryInputModeFlow.value)

        // Corrupt/unknown stored values safely fall back to defaults
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.parseOtDisplayMode("UNKNOWN_MODE"))
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.parseOtDisplayMode("calendar"))
        assertEquals(OtEntryInputMode.QUICK_HOURS, AppCustomizeManager.parseOtEntryInputMode("UNKNOWN_ENTRY"))
        assertEquals(OtEntryInputMode.PUNCH_TIME, AppCustomizeManager.parseOtEntryInputMode("punch_time"))

        AppCustomizeManager.resetToDefault(context)
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.getOtDisplayMode(context))
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.otDisplayModeFlow.value)
        assertEquals(OtEntryInputMode.QUICK_HOURS, AppCustomizeManager.getOtEntryInputMode(context))
        assertEquals(OtEntryInputMode.QUICK_HOURS, AppCustomizeManager.otEntryInputModeFlow.value)
    }

    @Test
    fun localizedStringsAndGlobalSearch_includeAppCustomizeAcrossAllFiveLocales() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            val title = lctx.getString(R.string.settings_app_customize_title)
            val listLabel = lctx.getString(R.string.ot_view_list)
            val quickLabel = lctx.getString(R.string.ot_mode_quick_hours)
            val punchLabel = lctx.getString(R.string.ot_mode_punch_time)
            assertTrue("Blank title for $tag", title.isNotBlank())
            assertTrue("Blank cd_back for $tag", lctx.getString(R.string.cd_back).isNotBlank())
            assertTrue("Blank sub for $tag", lctx.getString(R.string.settings_app_customize_sub_fmt, listLabel, quickLabel).isNotBlank())
            assertTrue("Blank screen sub for $tag", lctx.getString(R.string.app_customize_screen_subtitle).isNotBlank())
            assertTrue("Blank ot section for $tag", lctx.getString(R.string.app_customize_ot_section).isNotBlank())
            assertTrue("Blank list desc for $tag", lctx.getString(R.string.app_customize_list_desc).isNotBlank())
            assertTrue("Blank cal desc for $tag", lctx.getString(R.string.app_customize_calendar_desc).isNotBlank())
            assertTrue("Blank entry section for $tag", lctx.getString(R.string.app_customize_ot_entry_section).isNotBlank())
            assertTrue("Blank quick desc for $tag", lctx.getString(R.string.app_customize_quick_hours_desc).isNotBlank())
            assertTrue("Blank punch desc for $tag", lctx.getString(R.string.app_customize_punch_time_desc).isNotBlank())
            assertTrue("Blank instant toast for $tag", lctx.getString(R.string.app_customize_instant_saved_fmt, punchLabel).isNotBlank())
            assertTrue("Blank future note for $tag", lctx.getString(R.string.app_customize_future_note).isNotBlank())
        }

        val catalog = GlobalSearchEngine.buildCatalog(
            context = context,
            effectiveLang = "bn",
            profile = UserProfile(),
            otRecords = emptyList(),
            pieceRecords = emptyList(),
            deductions = emptyList(),
            hourlyRateFallback = 100.0
        )
        val customizeItem = catalog.firstOrNull { it.id == "setting_app_customize" }
        assertTrue(customizeItem != null)
        assertTrue(customizeItem!!.keywords.contains("পাঞ্চ টাইম"))
    }

    @Test
    fun otListScreen_hidesRemovedWidgets_keepsFilterChips_andFollowsAppCustomizeMode() {
        val sampleRecords = listOf(
            OvertimeRecord(
                id = 1L,
                date = "2026-04-05",
                yearMonth = "2026-04",
                otHours = 3.0,
                shiftType = "REGULAR"
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                OtListScreen(
                    selectedMonth = "2026-04",
                    records = sampleRecords,
                    hourlyRate = 100.0,
                    lang = "bn",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onAddClick = {},
                    onEditClick = {},
                    onDeleteClick = {}
                )
            }
        }

        // Removed elements must NOT be present in OT Ledger
        assertTrue(composeTestRule.onAllNodesWithTag("earned_leave_compact_card_ot_list").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_display_mode_switcher").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_list_share_card_btn").fetchSemanticsNodes().isEmpty())

        // Filter chips remain visible
        composeTestRule.onNodeWithTag("ot_filter_chips_row").assertIsDisplayed()

        // Default is LIST mode, so calendar grid is absent
        assertTrue(composeTestRule.onAllNodesWithTag("ot_calendar_grid_card").fetchSemanticsNodes().isEmpty())

        // Switching mode via AppCustomizeManager updates OtListScreen to CALENDAR reactively
        composeTestRule.runOnIdle {
            AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.CALENDAR)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ot_calendar_grid_card").assertIsDisplayed()

        // Switching back restores LIST mode
        composeTestRule.runOnIdle {
            AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.LIST)
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ot_calendar_grid_card").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun settingsSheet_appCustomizeRow_opensFullScreen_savesInstantlyOnTap_andReturnsOnBack() {
        composeTestRule.setContent {
            MaterialTheme {
                SettingsSheet(
                    profile = UserProfile(),
                    effectiveLang = "bn",
                    selectedSettingTag = "bn",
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
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("settings_app_customize_row")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        // Dedicated full screen opens (not popup dialog, no Save button)
        composeTestRule.onNodeWithTag("app_customize_screen").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("app_customize_dialog").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("app_customize_save_btn").fetchSemanticsNodes().isEmpty())

        // Tapping Calendar & Punch Time saves immediately
        composeTestRule.onNodeWithTag("app_customize_option_calendar")
            .performScrollTo()
            .performClick()
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.getOtDisplayMode(context))

        composeTestRule.onNodeWithTag("app_customize_entry_punch_time")
            .performScrollTo()
            .performClick()
        assertEquals(OtEntryInputMode.PUNCH_TIME, AppCustomizeManager.getOtEntryInputMode(context))

        // Back button returns to SettingsSheet showing updated subtitle
        composeTestRule.onNodeWithTag("app_customize_back_btn").performClick()
        composeTestRule.waitForIdle()

        assertFalse(composeTestRule.onAllNodesWithTag("app_customize_screen").fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithTag("settings_app_customize_row")
            .assertTextContains(context.getString(R.string.ot_view_calendar), substring = true)
        composeTestRule.onNodeWithTag("settings_app_customize_row")
            .assertTextContains(context.getString(R.string.ot_mode_punch_time), substring = true)
    }

    @Test
    fun quickOtEntryDialog_omitsModeSwitcher_andFollowsAppCustomizeEntryInputMode() {
        composeTestRule.setContent {
            MaterialTheme {
                QuickOtEntryDialog(
                    hourlyRate = 100.0,
                    profile = UserProfile(),
                    lang = "bn",
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _ -> }
                )
            }
        }

        // In-form switcher must no longer exist inside OT entry dialog
        assertTrue(composeTestRule.onAllNodesWithTag("ot_entry_mode_switcher", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_mode_quick_tab", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_mode_punch_tab", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Default is QUICK_HOURS -> preset chips + manual OT hours input visible, punch card absent
        composeTestRule.onNodeWithTag("quick_ot_preset_grid", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("ot_hours_input").performScrollTo().assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("punch_time_calculator_card", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Switching AppCustomizeManager to PUNCH_TIME updates QuickOtEntryDialog reactively
        composeTestRule.runOnIdle {
            AppCustomizeManager.setOtEntryInputMode(context, OtEntryInputMode.PUNCH_TIME)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("punch_time_calculator_card", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("ot_hours_input").performScrollTo().assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("quick_ot_preset_grid", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun settingsSheet_omitsRemindersRow_renamesPrivacySecuritySection_andClosesViaTopButton() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            assertTrue(
                "Blank settings_security_reminders_section for $tag",
                lctx.getString(R.string.settings_security_reminders_section).isNotBlank()
            )
        }
        assertEquals(
            "Privacy & Security",
            LanguageManager.getLocalizedContext(context, "en").getString(R.string.settings_security_reminders_section)
        )
        assertEquals(
            "গোপনীয়তা ও নিরাপত্তা",
            LanguageManager.getLocalizedContext(context, "bn").getString(R.string.settings_security_reminders_section)
        )

        var dismissed = false
        composeTestRule.setContent {
            MaterialTheme {
                SettingsSheet(
                    profile = UserProfile(),
                    effectiveLang = "bn",
                    selectedSettingTag = "bn",
                    currentUser = null,
                    isAuthLoading = false,
                    isSigningOut = false,
                    isOnline = true,
                    trashCount = 2,
                    hasBlockingDialogOpen = false,
                    onOpenLanguagePicker = {},
                    onSignInWithGoogle = {},
                    onRequestSignOut = {},
                    onOpenTrash = {},
                    onRequestDeleteAll = {},
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Removed reminders row must NOT exist
        assertTrue(
            composeTestRule.onAllNodesWithTag("settings_reminders_row", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Key compact Settings controls and version footer are present
        composeTestRule.onNodeWithTag("settings_language_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_customize_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_privacy_security_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("whatsapp_help_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_policy_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_all_data_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_version_text", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Top close button triggers dismiss cleanly
        composeTestRule.onNodeWithTag("settings_close_button").assertIsDisplayed().performClick()
        assertTrue(dismissed)

        // Account section is placed below Danger Zone and right above App Version
        composeTestRule.onNodeWithTag("settings_account_section", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_google_signin_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_version_text", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        val dangerTop = composeTestRule.onNodeWithTag("delete_all_data_button")
            .fetchSemanticsNode().boundsInRoot.top
        val accountBounds = composeTestRule.onNodeWithTag("settings_account_section", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val versionTop = composeTestRule.onNodeWithTag("settings_app_version_text", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue("Account section should sit below Danger Zone", accountBounds.top > dangerTop)
        assertTrue("Account section should sit above Version text", accountBounds.bottom <= versionTop)

        // Section renamed to "Account" / "অ্যাকাউন্ট" across all 5 locales
        assertEquals("Account", LanguageManager.getLocalizedContext(context, "en").getString(R.string.settings_account_backup_section))
        assertEquals("অ্যাকাউন্ট", LanguageManager.getLocalizedContext(context, "bn").getString(R.string.settings_account_backup_section))
        assertEquals("खाता", LanguageManager.getLocalizedContext(context, "hi").getString(R.string.settings_account_backup_section))
        assertEquals("கணக்கு", LanguageManager.getLocalizedContext(context, "ta").getString(R.string.settings_account_backup_section))
        assertEquals("الحساب", LanguageManager.getLocalizedContext(context, "ar").getString(R.string.settings_account_backup_section))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h1200dp")
    fun profileScreen_showsGoogleSignInBelowSalarySetup_withoutSyncText() {
        var signInClicked = false
        composeTestRule.setContent {
            MaterialTheme {
                ProfileScreen(
                    profile = UserProfile(),
                    effectiveLang = "bn",
                    selectedSettingTag = "bn",
                    currentUser = null,
                    onSignInWithGoogle = { signInClicked = true },
                    onSaveProfile = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_screen").performScrollToKey("profile_google_sign_in_item")
        composeTestRule.waitForIdle()

        val salaryBtnBottom = composeTestRule.onNodeWithTag("edit_profile_button")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot.bottom

        val googleBtnNode = composeTestRule.onNodeWithTag("profile_google_signin_button")
            .assertIsDisplayed()
        googleBtnNode.assertTextContains("Google Sign In")
        assertTrue(
            "Google Sign In must appear below Salary Setup button",
            googleBtnNode.fetchSemanticsNode().boundsInRoot.top > salaryBtnBottom
        )

        // Must NOT show any sync status/badge on ProfileScreen
        assertTrue(composeTestRule.onAllNodesWithText("সিঙ্ক", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Sync", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        googleBtnNode.performClick()
        assertTrue(signInClicked)
    }

    @Test
    fun profileGoogleAccountSection_collapsesToCalmEmailOnlyStripAfterSignIn() {
        var signedInEmail by mutableStateOf<String?>(null)
        var signOutRequested = false
        composeTestRule.setContent {
            MaterialTheme {
                ProfileGoogleAccountSection(
                    signedInLabel = signedInEmail,
                    isAuthLoading = false,
                    cardRadius = 14.dp,
                    onSignInWithGoogle = { signedInEmail = "worker@example.com" },
                    onRequestSignOut = { signOutRequested = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        assertTrue(composeTestRule.onAllNodesWithTag("profile_google_signout_button").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("profile_google_signin_button")
            .assertIsDisplayed()
            .assertTextContains("Google Sign In")
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(composeTestRule.onAllNodesWithTag("profile_google_signin_button").fetchSemanticsNodes().isEmpty())
        val emailStripNode = composeTestRule.onNodeWithTag("profile_google_signed_in_strip")
            .assertIsDisplayed()
        emailStripNode.assertTextContains("worker@example.com")

        val signOutBtnNode = composeTestRule.onNodeWithTag("profile_google_signout_button")
            .assertIsDisplayed()
        val emailStripBounds = emailStripNode.fetchSemanticsNode().boundsInRoot
        val signOutBounds = signOutBtnNode.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Sign out button should appear below the signed-in Gmail strip",
            signOutBounds.top >= emailStripBounds.bottom
        )
        assertTrue(
            "Sign out button should be compact and narrower than the full Gmail strip",
            signOutBounds.width < emailStripBounds.width
        )

        assertTrue(composeTestRule.onAllNodesWithText("সিঙ্ক", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Sync", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        signOutBtnNode.performClick()
        assertTrue(signOutRequested)
    }

    @Test
    fun profileGoogleAccountSection_disablesSignOutButtonWhileSigningOut() {
        var signOutClicks = 0
        composeTestRule.setContent {
            MaterialTheme {
                ProfileGoogleAccountSection(
                    signedInLabel = "worker@example.com",
                    isAuthLoading = false,
                    isSigningOut = true,
                    isOnline = true,
                    cardRadius = 14.dp,
                    onSignInWithGoogle = {},
                    onRequestSignOut = { signOutClicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_google_signout_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(0, signOutClicks)
    }

    @Test
    fun appCustomizeManager_featureTogglesDefaultTrue_persistAndResetSafely() {
        assertTrue(AppCustomizeManager.getShowPaydayCountdown(context))
        assertTrue(AppCustomizeManager.getShowLeaveBalanceCard(context))
        assertTrue(AppCustomizeManager.getShowPersonalExpenseCard(context))
        assertTrue(AppCustomizeManager.getShowBdHolidayHighlights(context))

        AppCustomizeManager.setShowPaydayCountdown(context, false)
        AppCustomizeManager.setShowLeaveBalanceCard(context, false)
        AppCustomizeManager.setShowPersonalExpenseCard(context, false)
        AppCustomizeManager.setShowBdHolidayHighlights(context, false)

        assertFalse(AppCustomizeManager.getShowPaydayCountdown(context))
        assertFalse(AppCustomizeManager.showPaydayCountdownFlow.value)
        assertFalse(AppCustomizeManager.getShowLeaveBalanceCard(context))
        assertFalse(AppCustomizeManager.showLeaveBalanceCardFlow.value)
        assertFalse(AppCustomizeManager.getShowPersonalExpenseCard(context))
        assertFalse(AppCustomizeManager.showPersonalExpenseCardFlow.value)
        assertFalse(AppCustomizeManager.getShowBdHolidayHighlights(context))
        assertFalse(AppCustomizeManager.showBdHolidayHighlightsFlow.value)

        AppCustomizeManager.resetToDefault(context)
        assertTrue(AppCustomizeManager.getShowPaydayCountdown(context))
        assertTrue(AppCustomizeManager.showPaydayCountdownFlow.value)
        assertTrue(AppCustomizeManager.getShowLeaveBalanceCard(context))
        assertTrue(AppCustomizeManager.showLeaveBalanceCardFlow.value)
        assertTrue(AppCustomizeManager.getShowPersonalExpenseCard(context))
        assertTrue(AppCustomizeManager.showPersonalExpenseCardFlow.value)
        assertTrue(AppCustomizeManager.getShowBdHolidayHighlights(context))
        assertTrue(AppCustomizeManager.showBdHolidayHighlightsFlow.value)
        assertEquals(PaydayDisplayMode.PAYDAY_WINDOW_ONLY, AppCustomizeManager.getPaydayDisplayMode(context))
        assertEquals(PaydayDisplayMode.PAYDAY_WINDOW_ONLY, AppCustomizeManager.paydayDisplayModeFlow.value)
    }

    @Test
    fun appCustomizeManager_paydayDisplayModeDefaultsWindowOnly_persistsAndResets() {
        assertEquals(PaydayDisplayMode.PAYDAY_WINDOW_ONLY, AppCustomizeManager.getPaydayDisplayMode(context))
        assertEquals(PaydayDisplayMode.PAYDAY_WINDOW_ONLY, AppCustomizeManager.paydayDisplayModeFlow.value)

        AppCustomizeManager.setPaydayDisplayMode(context, PaydayDisplayMode.FULL_MONTH)
        assertEquals(PaydayDisplayMode.FULL_MONTH, AppCustomizeManager.getPaydayDisplayMode(context))
        assertEquals(PaydayDisplayMode.FULL_MONTH, AppCustomizeManager.paydayDisplayModeFlow.value)

        AppCustomizeManager.resetToDefault(context)
        assertEquals(PaydayDisplayMode.PAYDAY_WINDOW_ONLY, AppCustomizeManager.getPaydayDisplayMode(context))
        assertEquals(PaydayDisplayMode.PAYDAY_WINDOW_ONLY, AppCustomizeManager.paydayDisplayModeFlow.value)
    }

    @Test
    fun appCustomizeScreen_rendersAndTogglesAllFourFeatureSwitchesAcrossLocales() {
        val forbiddenPaydayTerms = listOf(
            "123", "১২৩", "sec 123", "section 123", "labour act", "labor act", "statutory",
            "শ্রম আইন", "ধারা", "আইন অনুযায়ী", "कानूनी", "धारा", "பிரிவு", "சட்ட விதி", "مادة", "قانون"
        )
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            assertTrue(lctx.getString(R.string.app_customize_features_section).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_feature_payday_title).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_feature_payday_desc).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_feature_leave_title).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_feature_leave_desc).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_feature_expense_title).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_feature_expense_desc).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_feature_holiday_title).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_feature_holiday_desc).isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_toggle_on_fmt, "Test").isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_toggle_off_fmt, "Test").isNotBlank())
            assertTrue(lctx.getString(R.string.app_customize_data_safe_note).isNotBlank())

            val paydayStrings = listOf(
                lctx.getString(R.string.payday_strip_title_sec123),
                lctx.getString(R.string.payday_strip_title_custom_fmt, "10"),
                lctx.getString(R.string.payday_dialog_title),
                lctx.getString(R.string.payday_dialog_desc),
                lctx.getString(R.string.payday_schedule_section),
                lctx.getString(R.string.payday_option_statutory),
                lctx.getString(R.string.payday_option_custom),
                lctx.getString(R.string.payday_display_mode_section),
                lctx.getString(R.string.payday_mode_window_title),
                lctx.getString(R.string.payday_mode_window_desc),
                lctx.getString(R.string.payday_mode_full_title),
                lctx.getString(R.string.payday_mode_full_desc),
                lctx.getString(R.string.payday_current_schedule_auto_fmt, "2026-04-08"),
                lctx.getString(R.string.payday_current_schedule_custom_fmt, "10", "2026-04-10"),
                lctx.getString(R.string.payday_change_btn),
                lctx.getString(R.string.payday_hidden_until_next_month_fmt, "May 2026"),
                lctx.getString(R.string.payday_settings_saved_toast),
                lctx.getString(R.string.search_item_payday_title),
                lctx.getString(R.string.search_item_payday_sub)
            )
            paydayStrings.forEach { text ->
                assertTrue("Blank payday string for locale=$tag", text.isNotBlank())
                val lower = text.lowercase(Locale.US)
                forbiddenPaydayTerms.forEach { bad ->
                    assertFalse(
                        "Unexpected legal/section term '$bad' in locale=$tag text='$text'",
                        lower.contains(bad.lowercase(Locale.US))
                    )
                }
            }
        }

        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.screens.AppCustomizeScreen(
                    effectiveLang = "bn",
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        val tags = listOf(
            "app_customize_toggle_payday",
            "app_customize_toggle_leave",
            "app_customize_toggle_expense",
            "app_customize_toggle_holiday"
        )
        tags.forEach { tag ->
            composeTestRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsOn()
                .performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(tag).assertIsOff()
        }

        assertFalse(AppCustomizeManager.getShowPaydayCountdown(context))
        assertFalse(AppCustomizeManager.getShowLeaveBalanceCard(context))
        assertFalse(AppCustomizeManager.getShowPersonalExpenseCard(context))
        assertFalse(AppCustomizeManager.getShowBdHolidayHighlights(context))
    }

    @Test
    fun homeScreen_paydayAndLeaveBalanceToggles_hideAndRestoreWithoutLosingData() {
        val sampleProfile = UserProfile(
            userName = "Rahim",
            basicSalary = 10_000.0,
            customPayDayOfMonth = 12
        )
        val sampleSummary = com.example.ui.viewmodel.MonthlySummaryState()
        val sampleLeaveBalance = com.example.util.AnnualLeaveBalanceSummary(
            year = "2026",
            casualUsed = 2,
            sickUsed = 1,
            earnedAccrued = 4,
            earnedUsed = 1
        )
        val april10Date = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse("2026-04-10")!!
        val inWindowCountdown = PaydayCountdownCalculator.calculateCountdown(
            customPayDayOfMonth = 12,
            todayDate = april10Date,
            displayMode = PaydayDisplayMode.PAYDAY_WINDOW_ONLY
        )

        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.screens.HomeScreen(
                    selectedMonth = "2026-04",
                    summary = sampleSummary,
                    profile = sampleProfile,
                    recentRecords = emptyList(),
                    effectiveLang = "bn",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onOpenLanguagePicker = {},
                    onQuickAddOtClick = {},
                    onEditTargetClick = {},
                    onRecordClick = {},
                    onViewAllClick = {},
                    paydayCountdown = inWindowCountdown,
                    annualLeaveBalance = sampleLeaveBalance
                )
            }
        }
        composeTestRule.waitForIdle()

        // Default ON -> both visible
        composeTestRule.onNodeWithTag("payday_countdown_strip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_annual_leave_balance_card")
        composeTestRule.onNodeWithTag("annual_leave_balance_card").assertIsDisplayed()

        // Toggle OFF both
        composeTestRule.runOnIdle {
            AppCustomizeManager.setShowPaydayCountdown(context, false)
            AppCustomizeManager.setShowLeaveBalanceCard(context, false)
        }
        composeTestRule.waitForIdle()

        assertTrue(composeTestRule.onAllNodesWithTag("payday_countdown_strip").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("annual_leave_balance_card").fetchSemanticsNodes().isEmpty())

        // Underlying data intact
        assertEquals(12, sampleProfile.customPayDayOfMonth)
        assertEquals(2, sampleLeaveBalance.casualUsed)
        assertEquals(1, sampleLeaveBalance.sickUsed)

        // Toggle ON -> both restore immediately
        composeTestRule.runOnIdle {
            AppCustomizeManager.setShowPaydayCountdown(context, true)
            AppCustomizeManager.setShowLeaveBalanceCard(context, true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_payday_countdown_strip")
        composeTestRule.onNodeWithTag("payday_countdown_strip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_annual_leave_balance_card")
        composeTestRule.onNodeWithTag("annual_leave_balance_card").assertIsDisplayed()
    }

    @Test
    fun homeScreen_paydayDisplayMode_hidesAfterPaydayByDefaultAndShowsInFullMonth() {
        val sampleProfile = UserProfile(
            userName = "Karim",
            basicSalary = 12_000.0,
            customPayDayOfMonth = 10
        )
        val apr15 = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse("2026-04-15")!!
        val hiddenWindowResult = PaydayCountdownCalculator.calculateCountdown(10, apr15, PaydayDisplayMode.PAYDAY_WINDOW_ONLY)
        val fullMonthResult = PaydayCountdownCalculator.calculateCountdown(10, apr15, PaydayDisplayMode.FULL_MONTH)

        var activeCountdown by mutableStateOf(hiddenWindowResult)
        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.screens.HomeScreen(
                    selectedMonth = "2026-04",
                    summary = com.example.ui.viewmodel.MonthlySummaryState(),
                    profile = sampleProfile,
                    recentRecords = emptyList(),
                    effectiveLang = "bn",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onOpenLanguagePicker = {},
                    onQuickAddOtClick = {},
                    onEditTargetClick = {},
                    onRecordClick = {},
                    onViewAllClick = {},
                    paydayCountdown = activeCountdown
                )
            }
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("payday_countdown_strip").fetchSemanticsNodes().isEmpty())

        composeTestRule.runOnIdle {
            activeCountdown = fullMonthResult
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_payday_countdown_strip")
        composeTestRule.onNodeWithTag("payday_countdown_strip").assertIsDisplayed()
    }

    @Test
    fun appCustomizeScreen_paydayDisplayModeAndHiddenHelperNote_renderAndSwitchCleanly() {
        val apr15 = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse("2026-04-15")!!
        val postPaydayResult = PaydayCountdownCalculator.calculateCountdown(10, apr15, PaydayDisplayMode.PAYDAY_WINDOW_ONLY)

        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.screens.AppCustomizeScreen(
                    effectiveLang = "bn",
                    customPayDayOfMonth = 10,
                    paydayCountdown = postPaydayResult,
                    onUpdateCustomPayDay = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_customize_payday_change_btn")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_customize_payday_mode_window")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_customize_payday_hidden_note", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("app_customize_payday_mode_full")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(PaydayDisplayMode.FULL_MONTH, AppCustomizeManager.getPaydayDisplayMode(context))
        assertTrue(composeTestRule.onAllNodesWithTag("app_customize_payday_hidden_note", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun paydayPickerDialog_switchesScheduleAndDisplayMode() {
        var savedDay = -1
        var savedMode: PaydayDisplayMode? = null

        composeTestRule.setContent {
            MaterialTheme {
                PaydayPickerDialog(
                    currentCustomDay = 0,
                    currentDisplayMode = PaydayDisplayMode.PAYDAY_WINDOW_ONLY,
                    onDismiss = {},
                    onSaveSettings = { day, mode ->
                        savedDay = day
                        savedMode = mode
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payday_option_custom").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("payday_custom_day_input").performScrollTo().performTextReplacement("15")
        composeTestRule.onNodeWithTag("payday_mode_full_month").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("payday_save_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals(15, savedDay)
        assertEquals(PaydayDisplayMode.FULL_MONTH, savedMode)
    }

    @Test
    fun homeAndPaySlip_personalExpenseToggle_hidesAndRestoresBothCardsWithoutDataLoss() {
        val sampleExpenses = listOf(
            com.example.data.model.PersonalExpenseRecord(
                id = 10L,
                category = "HOME_REMITTANCE",
                date = "2026-04-08",
                yearMonth = "2026-04",
                amount = 4500.0,
                note = "Sent home"
            )
        )
        val sampleProfile = UserProfile(userName = "Salma", basicSalary = 10_000.0)
        val sampleSummary = com.example.ui.viewmodel.MonthlySummaryState(
            basicSalary = 10_000.0,
            totalEstimatedEarnings = 18_500.0
        )

        var showPaySlipInsteadOfHome by mutableStateOf(false)
        composeTestRule.setContent {
            MaterialTheme {
                if (!showPaySlipInsteadOfHome) {
                    com.example.ui.screens.HomeScreen(
                        selectedMonth = "2026-04",
                        summary = sampleSummary,
                        profile = sampleProfile,
                        recentRecords = emptyList(),
                        effectiveLang = "bn",
                        onPreviousMonth = {},
                        onNextMonth = {},
                        onOpenLanguagePicker = {},
                        onQuickAddOtClick = {},
                        onEditTargetClick = {},
                        onRecordClick = {},
                        onViewAllClick = {},
                        personalExpenses = sampleExpenses
                    )
                } else {
                    com.example.ui.screens.PieceRateScreen(
                        selectedMonth = "2026-04",
                        pieceRecords = emptyList(),
                        profile = sampleProfile,
                        summary = sampleSummary,
                        lang = "bn",
                        onAddPieceClick = {},
                        onDeletePieceClick = {},
                        requestedSubTab = 1,
                        requestedSubTabTriggerId = 1,
                        personalExpenses = sampleExpenses
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Default ON -> Home card visible
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_personal_expense_card")
        composeTestRule.onNodeWithTag("personal_expense_card").assertIsDisplayed()

        // Switch to Pay Slip -> Pay Slip budget card visible
        showPaySlipInsteadOfHome = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payslip_lazy_column").performScrollToKey("pay_slip_personal_budget")
        composeTestRule.onNodeWithTag("payslip_personal_budget_card").assertIsDisplayed()

        // Toggle OFF -> Pay Slip hides card & underlying data stays intact
        composeTestRule.runOnIdle {
            AppCustomizeManager.setShowPersonalExpenseCard(context, false)
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("payslip_personal_budget_card").fetchSemanticsNodes().isEmpty())
        assertEquals(1, sampleExpenses.size)
        assertEquals(4500.0, sampleExpenses.first().amount, 0.01)

        // Back to Home while OFF -> Home card also hidden
        showPaySlipInsteadOfHome = false
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("personal_expense_card").fetchSemanticsNodes().isEmpty())

        // Toggle ON -> Home card restores immediately
        composeTestRule.runOnIdle {
            AppCustomizeManager.setShowPersonalExpenseCard(context, true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_screen").performScrollToKey("home_personal_expense_card")
        composeTestRule.onNodeWithTag("personal_expense_card").assertIsDisplayed()

        // Pay Slip also restores immediately
        showPaySlipInsteadOfHome = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payslip_lazy_column").performScrollToKey("pay_slip_personal_budget")
        composeTestRule.onNodeWithTag("payslip_personal_budget_card").assertIsDisplayed()
    }

    @Test
    fun otListAndQuickOtDialog_bdHolidayToggle_controlsHolidayIndicatorsAndQuickBanner() {
        val mayDayRecord = OvertimeRecord(
            id = 5L,
            date = "2026-05-01",
            yearMonth = "2026-05",
            otHours = 2.0,
            shiftType = "REGULAR"
        )
        AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.CALENDAR)

        var showQuickDialogInsteadOfList by mutableStateOf(false)
        composeTestRule.setContent {
            MaterialTheme {
                if (!showQuickDialogInsteadOfList) {
                    OtListScreen(
                        selectedMonth = "2026-05",
                        records = listOf(mayDayRecord),
                        hourlyRate = 100.0,
                        lang = "bn",
                        onPreviousMonth = {},
                        onNextMonth = {},
                        onAddClick = {},
                        onEditClick = {},
                        onDeleteClick = {}
                    )
                } else {
                    QuickOtEntryDialog(
                        initialRecord = mayDayRecord,
                        hourlyRate = 100.0,
                        profile = UserProfile(),
                        lang = "bn",
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Default ON -> OT List holiday button and calendar legend dot visible
        composeTestRule.onNodeWithTag("open_bd_holiday_calendar_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey("ot_list_calendar_grid")
        composeTestRule.onNodeWithTag("calendar_legend_bd_holiday", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Quick OT Dialog on May Day -> holiday banner visible
        showQuickDialogInsteadOfList = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_ot_bd_holiday_banner", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Toggle OFF -> Quick OT banner hides immediately
        composeTestRule.runOnIdle {
            AppCustomizeManager.setShowBdHolidayHighlights(context, false)
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("quick_ot_bd_holiday_banner", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Back to OT List while OFF -> holiday button and calendar legend hidden
        showQuickDialogInsteadOfList = false
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("open_bd_holiday_calendar_btn").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey("ot_list_calendar_grid")
        assertTrue(
            composeTestRule.onAllNodesWithTag("calendar_legend_bd_holiday", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Toggle ON -> restores cleanly
        composeTestRule.runOnIdle {
            AppCustomizeManager.setShowBdHolidayHighlights(context, true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey("ot_list_filter_chips")
        composeTestRule.onNodeWithTag("open_bd_holiday_calendar_btn").assertIsDisplayed()
    }

    @Test
    fun globalSearchEngine_hidesDisabledShortcuts_whileKeepingAppCustomizeSearchable() {
        val disabledCatalog = GlobalSearchEngine.buildCatalog(
            context = context,
            effectiveLang = "bn",
            profile = UserProfile(),
            otRecords = emptyList(),
            pieceRecords = emptyList(),
            deductions = emptyList(),
            hourlyRateFallback = 100.0,
            showPaydayCountdown = false,
            showLeaveBalanceCard = false,
            showPersonalExpenseCard = false,
            showBdHolidayHighlights = false
        )

        assertTrue(disabledCatalog.none { it.id == "action_payday_countdown" })
        assertTrue(disabledCatalog.none { it.id == "action_leave_balance" })
        assertTrue(disabledCatalog.none { it.id == "action_personal_expense" })
        assertTrue(disabledCatalog.none { it.id == "action_bd_holiday_calendar" })

        val customizeItem = disabledCatalog.firstOrNull { it.id == "setting_app_customize" }
        assertTrue(customizeItem != null)
        assertTrue(customizeItem!!.keywords.contains("বেতন কাউন্টডাউন"))
        assertTrue(customizeItem.keywords.contains("সরকারি ছুটি"))
    }

    @Test
    fun otListScreen_listMode_showsDynamicBdHolidayBadgesOnlyForHolidayShift_andRespectsToggle() {
        val records = listOf(
            OvertimeRecord(
                id = 101L,
                date = "2026-03-26", // Independence & National Day -> HOLIDAY shift MUST show
                yearMonth = "2026-03",
                otHours = 4.0,
                shiftType = "HOLIDAY",
                isHoliday = true
            ),
            OvertimeRecord(
                id = 102L,
                date = "2026-03-21", // Eid-ul-Fitr (Est.) -> DAY shift MUST NOT show
                yearMonth = "2026-03",
                otHours = 3.0,
                shiftType = "DAY",
                isHoliday = true
            ),
            OvertimeRecord(
                id = 103L,
                date = "2026-03-15", // Regular workday (not a BD holiday) -> HOLIDAY shift MUST NOT show
                yearMonth = "2026-03",
                otHours = 2.0,
                shiftType = "HOLIDAY",
                isHoliday = true
            ),
            OvertimeRecord(
                id = 104L,
                date = "২০২৬-০৩-২১", // Localized Bengali digits Eid-ul-Fitr (Est.) -> HOLIDAY shift MUST show
                yearMonth = "2026-03",
                otHours = 2.5,
                shiftType = "HOLIDAY",
                isHoliday = true
            ),
            OvertimeRecord(
                id = 105L,
                date = "2026-03-26", // REGULAR shift even with isHoliday=true MUST NOT show
                yearMonth = "2026-03",
                otHours = 2.0,
                shiftType = "REGULAR",
                isHoliday = true
            ),
            OvertimeRecord(
                id = 106L,
                date = "2026-03-20", // WEEKLY_OFF on BD holiday MUST NOT show
                yearMonth = "2026-03",
                otHours = 0.0,
                shiftType = "WEEKLY_OFF",
                isHoliday = false
            ),
            OvertimeRecord(
                id = 107L,
                date = "2026-03-22", // LEAVE on BD holiday MUST NOT show
                yearMonth = "2026-03",
                otHours = 0.0,
                shiftType = "LEAVE",
                isHoliday = false
            ),
            OvertimeRecord(
                id = 108L,
                date = "2026-03-26", // ABSENT on BD holiday MUST NOT show
                yearMonth = "2026-03",
                otHours = 0.0,
                shiftType = "ABSENT",
                isHoliday = false
            ),
            OvertimeRecord(
                id = 109L,
                date = "2026-03-20", // NIGHT shift on BD holiday MUST NOT show
                yearMonth = "2026-03",
                otHours = 2.0,
                shiftType = "NIGHT",
                isHoliday = false
            )
        )

        var currentLang by mutableStateOf("bn")
        composeTestRule.setContent {
            MaterialTheme {
                OtListScreen(
                    selectedMonth = "2026-03",
                    records = records,
                    hourlyRate = 100.0,
                    lang = currentLang,
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onAddClick = {},
                    onEditClick = {},
                    onDeleteClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // National holiday badge appears on HOLIDAY shift with localized title + National chip
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(101L)
        composeTestRule.onNodeWithTag("ot_list_bd_holiday_badge_101")
            .assertIsDisplayed()
            .assertTextContains("স্বাধীনতা ও জাতীয় দিবস", substring = true)
            .assertTextContains(context.getString(R.string.bd_holiday_chip_national), substring = true)

        // DAY shift on BD holiday does NOT display any BD holiday badge (even with isHoliday=true)
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(102L)
        assertTrue(
            composeTestRule.onAllNodesWithTag("ot_list_bd_holiday_badge_102")
                .fetchSemanticsNodes().isEmpty()
        )

        // Non-holiday date with HOLIDAY shift does NOT display any BD holiday badge
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(103L)
        assertTrue(
            composeTestRule.onAllNodesWithTag("ot_list_bd_holiday_badge_103")
                .fetchSemanticsNodes().isEmpty()
        )

        // Record with Bengali digits + HOLIDAY shift resolves holiday badge & Festival chip
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(104L)
        composeTestRule.onNodeWithTag("ot_list_bd_holiday_badge_104")
            .assertIsDisplayed()
            .assertTextContains("ঈদুল ফিতর (সম্ভাব্য)", substring = true)
            .assertTextContains(context.getString(R.string.bd_holiday_chip_festival), substring = true)

        // REGULAR, WEEKLY_OFF, LEAVE, ABSENT, NIGHT shifts on BD holidays MUST NOT show badge
        listOf(105L, 106L, 107L, 108L, 109L).forEach { id ->
            composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(id)
            assertTrue(
                "Record $id must not show BD holiday badge",
                composeTestRule.onAllNodesWithTag("ot_list_bd_holiday_badge_$id")
                    .fetchSemanticsNodes().isEmpty()
            )
        }

        // Switching language dynamically updates badge title & chip without modifying saved records
        currentLang = "en"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(101L)
        composeTestRule.onNodeWithTag("ot_list_bd_holiday_badge_101")
            .assertIsDisplayed()
            .assertTextContains("Independence & National Day", substring = true)
            .assertTextContains(context.getString(R.string.bd_holiday_chip_national), substring = true)

        // Turning OFF BD Holiday Highlights hides badges immediately while keeping OT records intact
        composeTestRule.runOnIdle {
            AppCustomizeManager.setShowBdHolidayHighlights(context, false)
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ot_list_bd_holiday_badge_101").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_list_bd_holiday_badge_104").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(101L)
        composeTestRule.onAllNodesWithText("2026-03-26", useUnmergedTree = true).let {
            assertTrue(it.fetchSemanticsNodes().isNotEmpty())
        }

        // Turning ON restores badges immediately
        composeTestRule.runOnIdle {
            AppCustomizeManager.setShowBdHolidayHighlights(context, true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(101L)
        composeTestRule.onNodeWithTag("ot_list_bd_holiday_badge_101").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h640dp")
    fun otListScreen_compactWidth_rendersLongEstimatedHolidayNameAndChipWithoutClippingDate() {
        val longHolidayRecord = OvertimeRecord(
            id = 201L,
            date = "2026-10-21", // Durga Puja / Bijoya Dashami (Est.)
            yearMonth = "2026-10",
            otHours = 8.0,
            shiftType = "HOLIDAY",
            isHoliday = true
        )

        composeTestRule.setContent {
            MaterialTheme {
                OtListScreen(
                    selectedMonth = "2026-10",
                    records = listOf(longHolidayRecord),
                    hourlyRate = 120.0,
                    lang = "bn",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onAddClick = {},
                    onEditClick = {},
                    onDeleteClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ot_list_screen").performScrollToKey(201L)
        composeTestRule.onNodeWithTag("ot_list_bd_holiday_badge_201")
            .assertIsDisplayed()
            .assertTextContains("দুর্গাপূজা", substring = true)
            .assertTextContains(context.getString(R.string.bd_holiday_chip_festival), substring = true)
        assertTrue(
            composeTestRule.onAllNodesWithText("2026-10-21", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun otCalendarGrid_andQuickOtDialog_preserveEmptyAndQuickAlert_whileSuppressingNonHolidayRecordedDots() {
        val records = listOf(
            // Bengali-digit REGULAR record on Eid holiday -> MUST NOT show holiday dot
            OvertimeRecord(id = 1L, date = "২০২৬-০৩-২০", yearMonth = "2026-03", otHours = 2.0, shiftType = "REGULAR", isHoliday = true),
            // WEEKLY_OFF on Eid day -> MUST NOT show holiday dot
            OvertimeRecord(id = 2L, date = "2026-03-21", yearMonth = "2026-03", otHours = 0.0, shiftType = "WEEKLY_OFF", isHoliday = false),
            // HOLIDAY on Independence Day -> MUST show holiday dot
            OvertimeRecord(id = 3L, date = "2026-03-26", yearMonth = "2026-03", otHours = 8.0, shiftType = "HOLIDAY", isHoliday = true)
            // 2026-03-22 empty cell -> MUST show holiday dot
        )
        var showQuickOt by mutableStateOf(false)

        composeTestRule.setContent {
            MaterialTheme {
                if (!showQuickOt) {
                    com.example.ui.components.OtCalendarGridCard(
                        yearMonth = "2026-03",
                        records = records,
                        selectedFilter = com.example.util.OtFilterCategory.ALL,
                        isBnDigits = true,
                        showBdHolidays = true,
                        onDayCellClick = {}
                    )
                } else {
                    QuickOtEntryDialog(
                        initialRecord = OvertimeRecord(
                            id = 0L,
                            date = "2026-05-01",
                            yearMonth = "2026-05",
                            otHours = 0.0,
                            shiftType = "REGULAR"
                        ),
                        existingRecords = emptyList(),
                        hourlyRate = 100.0,
                        profile = UserProfile(basicSalary = 10000.0),
                        lang = "bn",
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Non-HOLIDAY recorded dates suppress dot
        assertTrue(composeTestRule.onAllNodesWithTag("calendar_holiday_dot_2026-03-20", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("calendar_holiday_dot_2026-03-21", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        // Empty holiday date & HOLIDAY shift date show dot
        composeTestRule.onNodeWithTag("calendar_holiday_dot_2026-03-22", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("calendar_holiday_dot_2026-03-26", useUnmergedTree = true).assertIsDisplayed()

        // Quick OT ("আজকের ওটি যোগ করুন") preserves BD holiday alert banner for all shifts
        showQuickOt = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_ot_bd_holiday_banner", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Selecting WEEKLY_OFF in Quick OT still preserves the holiday alert banner as before
        composeTestRule.onNodeWithText(context.getString(R.string.shift_weekly_off)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_ot_bd_holiday_banner", useUnmergedTree = true)
            .assertIsDisplayed()

        // All 5 locales define concise holiday type chip labels
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            assertTrue(lctx.getString(R.string.bd_holiday_chip_national).isNotBlank())
            assertTrue(lctx.getString(R.string.bd_holiday_chip_festival).isNotBlank())
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp")
    fun trashManagementDialog_rendersLiveHmsCountdownAcrossLocales_andAutoPurgesOnExpiry() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            val formatted = lctx.getString(R.string.trash_time_left_fmt, "23:59:45")
            assertTrue("Blank trash_time_left_fmt for $tag", formatted.isNotBlank())
            assertTrue("Missing formatted HMS for $tag", formatted.contains("23:59:45"))
        }

        var fakeNow = 1_700_000_000_000L
        val activeItem = TrashItem(
            id = 1L,
            itemType = "OT",
            originalId = 11L,
            title = "ওভারটাইম: 2026-04-01",
            subtitle = "2.0 ঘণ্টা • ৳200.00",
            date = "2026-04-01",
            jsonData = "{}",
            deletedAt = fakeNow - 15_000L // 23:59:45 left
        )
        val expiringItem = TrashItem(
            id = 2L,
            itemType = "OT",
            originalId = 12L,
            title = "ওভারটাইম: 2026-04-02",
            subtitle = "3.0 ঘণ্টা • ৳300.00",
            date = "2026-04-02",
            jsonData = "{}",
            deletedAt = fakeNow - (TrashCountdownCalculator.RETENTION_MILLIS - 1_500L) // 00:00:02 left
        )

        var purgeCallCount = 0
        var trashList by mutableStateOf(listOf(activeItem, expiringItem))

        val bnContext = LanguageManager.getLocalizedContext(context, "bn")
        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides bnContext) {
                MaterialTheme {
                    TrashManagementDialog(
                        trashItems = trashList,
                        effectiveLang = "bn",
                        onRestore = {},
                        onDeletePermanently = {},
                        onClearAll = {},
                        onPurgeExpired = {
                            purgeCallCount++
                            trashList = trashList.filterNot { it.id == 2L }
                        },
                        onDismiss = {},
                        nowProvider = { fakeNow }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Both cards initially show live HH:MM:SS in Bengali digits
        composeTestRule.onNodeWithTag("trash_countdown_1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("বাকি ২৩:৫৯:৪৫")
        composeTestRule.onNodeWithTag("trash_countdown_2", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("বাকি ০০:০০:০২")

        // Advance fake clock and Compose clock by 2 seconds -> item 1 ticks to 23:59:43, item 2 expires & purges
        fakeNow += 2_000L
        composeTestRule.mainClock.advanceTimeBy(2_100L)
        composeTestRule.waitForIdle()

        assertEquals(1, purgeCallCount)
        composeTestRule.onNodeWithTag("trash_countdown_1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("বাকি ২৩:৫৯:৪৩")
        assertTrue(composeTestRule.onAllNodesWithTag("trash_countdown_2", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Expiring remaining item transitions cleanly to empty state
        trashList = listOf(
            activeItem.copy(deletedAt = fakeNow - TrashCountdownCalculator.RETENTION_MILLIS)
        )
        composeTestRule.waitForIdle()
        assertEquals(2, purgeCallCount)
        assertTrue(composeTestRule.onAllNodesWithTag("trash_countdown_1", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeTestRule.onAllNodesWithText(
                bnContext.getString(R.string.trash_empty_title),
                useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty()
        )
    }
}

