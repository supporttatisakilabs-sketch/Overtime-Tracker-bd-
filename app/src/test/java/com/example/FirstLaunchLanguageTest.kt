package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.screens.FirstLaunchLanguageScreen
import com.example.util.LanguageManager
import com.example.util.SalaryOnboardingPolicy
import com.example.util.StartupPopupAction
import com.example.util.StartupPopupGateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class FirstLaunchLanguageTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("overtime_locale_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val dbFile = context.getDatabasePath("overtime_bd_database")
        if (dbFile.exists()) {
            dbFile.delete()
        }
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    @Test
    fun shouldShowFirstLaunchLanguageSelection_truthTable() {
        // Brand-new install -> MUST show
        assertTrue(
            LanguageManager.shouldShowFirstLaunchLanguageSelection(
                hasConfirmedFlag = false,
                currentAppSetting = LanguageManager.SYSTEM_TAG,
                hasDefaultInitializedFlag = false,
                hasLegacyV2MigratedFlag = false,
                hasExistingDatabase = false
            )
        )
        // Already confirmed -> NEVER show
        assertFalse(
            LanguageManager.shouldShowFirstLaunchLanguageSelection(
                hasConfirmedFlag = true,
                currentAppSetting = LanguageManager.SYSTEM_TAG,
                hasDefaultInitializedFlag = false,
                hasLegacyV2MigratedFlag = false,
                hasExistingDatabase = false
            )
        )
        // Existing explicit language -> NEVER show
        assertFalse(
            LanguageManager.shouldShowFirstLaunchLanguageSelection(
                hasConfirmedFlag = false,
                currentAppSetting = "bn",
                hasDefaultInitializedFlag = false,
                hasLegacyV2MigratedFlag = false,
                hasExistingDatabase = false
            )
        )
        // Existing default init flag -> NEVER show
        assertFalse(
            LanguageManager.shouldShowFirstLaunchLanguageSelection(
                hasConfirmedFlag = false,
                currentAppSetting = LanguageManager.SYSTEM_TAG,
                hasDefaultInitializedFlag = true,
                hasLegacyV2MigratedFlag = false,
                hasExistingDatabase = false
            )
        )
        // Existing v2 migration flag -> NEVER show
        assertFalse(
            LanguageManager.shouldShowFirstLaunchLanguageSelection(
                hasConfirmedFlag = false,
                currentAppSetting = LanguageManager.SYSTEM_TAG,
                hasDefaultInitializedFlag = false,
                hasLegacyV2MigratedFlag = true,
                hasExistingDatabase = false
            )
        )
        // Existing database -> NEVER show
        assertFalse(
            LanguageManager.shouldShowFirstLaunchLanguageSelection(
                hasConfirmedFlag = false,
                currentAppSetting = LanguageManager.SYSTEM_TAG,
                hasDefaultInitializedFlag = false,
                hasLegacyV2MigratedFlag = false,
                hasExistingDatabase = true
            )
        )
    }

    @Test
    fun freshInstallPendingLatch_survivesRoomDbCreation_untilUserConfirms() {
        // 1. OvertimeApp.onCreate() runs first on fresh install
        LanguageManager.ensureDefaultLanguageOnFirstInstall(context)
        assertFalse(LanguageManager.isFirstLaunchLanguageConfirmed(context))

        // 2. Room initializes overtime_bd_database before MainActivity checks confirmation
        val dbFile = context.getDatabasePath("overtime_bd_database")
        dbFile.parentFile?.mkdirs()
        dbFile.writeBytes(ByteArray(128) { 1 })
        assertTrue(dbFile.exists() && dbFile.length() > 0L)

        // Still MUST show welcome screen because pending was latched before Room opened!
        assertFalse(LanguageManager.isFirstLaunchLanguageConfirmed(context))

        // 3. User confirms Hindi
        val saved = LanguageManager.confirmFirstLaunchLanguage(context, "hi")
        assertEquals("hi", saved)
        assertTrue(LanguageManager.isFirstLaunchLanguageConfirmed(context))
    }

    @Test
    fun existingUserWithDatabase_silentlySkipsWelcomeScreen() {
        val dbFile = context.getDatabasePath("overtime_bd_database")
        dbFile.parentFile?.mkdirs()
        dbFile.writeBytes(ByteArray(256) { 2 })

        LanguageManager.ensureDefaultLanguageOnFirstInstall(context)
        assertTrue(LanguageManager.isFirstLaunchLanguageConfirmed(context))
    }

    @Test
    fun startupPopupsAndNotificationPermission_waitUntilLanguageConfirmed() {
        val unconfirmedState = StartupPopupGateState(
            isAppReady = true,
            isProfileLoaded = true,
            isInitialUpdateCheckSettled = true,
            isAuthLoading = false,
            isSigningOut = false,
            hasUpdateDialog = false,
            hasConsentDialog = false,
            hasQuickOtTrigger = false,
            isAnySheetOrDialogOpen = false,
            currentTab = 0,
            isSalaryConfigured = false,
            hasCheckedMissingSalaryThisSession = false,
            hasCheckedMissingOtThisSession = false,
            isCloudRestoreReady = true,
            isPostSignInRestoring = false,
            isRunningMonthCleared = false,
            isFirstLaunchLanguageConfirmed = false
        )
        assertEquals(
            StartupPopupAction.NONE,
            SalaryOnboardingPolicy.evaluateStartupPopupAction(unconfirmedState)
        )
        assertEquals(
            StartupPopupAction.SHOW_SALARY_GUIDE,
            SalaryOnboardingPolicy.evaluateStartupPopupAction(
                unconfirmedState.copy(isFirstLaunchLanguageConfirmed = true)
            )
        )

        assertFalse(
            SalaryOnboardingPolicy.shouldRequestNotificationPermission(
                isAppReady = true,
                isInitialUpdateCheckSettled = true,
                isCloudRestoreReady = true,
                isCoverActive = false,
                isAuthBusy = false,
                hasBlockingDialogOrSheet = false,
                hasRequestedThisSession = false,
                isFirstLaunchLanguageConfirmed = false
            )
        )
        assertTrue(
            SalaryOnboardingPolicy.shouldRequestNotificationPermission(
                isAppReady = true,
                isInitialUpdateCheckSettled = true,
                isCloudRestoreReady = true,
                isCoverActive = false,
                isAuthBusy = false,
                hasBlockingDialogOrSheet = false,
                hasRequestedThisSession = false,
                isFirstLaunchLanguageConfirmed = true
            )
        )
    }

    @Test
    fun welcomeLanguageScreen_defaultsToBengali_previewsAllLanguages_blocksBack_andConfirmsOnce() {
        val confirmedTags = mutableListOf<String>()

        composeTestRule.setContent {
            MaterialTheme {
                FirstLaunchLanguageScreen(
                    onConfirmLanguage = { tag -> confirmedTags += tag }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Bengali pre-selected by default with Bengali heading & Continue label
        composeTestRule.onNodeWithTag("first_launch_language_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("first_launch_lang_option_bn").assertIsSelected()
        composeTestRule.onNodeWithTag("first_launch_lang_title").assertTextEquals("আপনার ভাষা নির্বাচন করুন")
        composeTestRule.onNodeWithTag("first_launch_lang_continue_button").assertIsDisplayed()

        // Back button must NOT dismiss or confirm
        composeTestRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("first_launch_language_screen").assertIsDisplayed()
        assertTrue(confirmedTags.isEmpty())

        // Tap English -> live preview updates
        composeTestRule.onNodeWithTag("first_launch_lang_option_en").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("first_launch_lang_option_en").assertIsSelected()
        composeTestRule.onNodeWithTag("first_launch_lang_title").assertTextEquals("Choose Your Language")

        // Tap Arabic -> live preview updates
        composeTestRule.onNodeWithTag("first_launch_lang_option_ar").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("first_launch_lang_option_ar").assertIsSelected()
        composeTestRule.onNodeWithTag("first_launch_lang_title").assertTextEquals("اختر لغتك")

        // Tap Hindi and press Continue twice -> triggers exactly once
        composeTestRule.onNodeWithTag("first_launch_lang_option_hi").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("first_launch_lang_title").assertTextEquals("अपनी भाषा चुनें")
        composeTestRule.onNodeWithTag("first_launch_lang_continue_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("hi"), confirmedTags)
    }
}
