package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.model.UserProfile
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsSheet
import com.example.util.SalaryOnboardingPolicy
import com.example.util.SignInRestoreGateStage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class StartupGateAndGuestUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun phase3_settingsSheet_guestWithStaleD2dSyncTime_showsLocalOnlyBadge_notActiveSync() {
        composeTestRule.setContent {
            MaterialTheme {
                SettingsSheet(
                    profile = UserProfile(
                        userName = "Rahim",
                        lastCloudSyncTime = 1_760_000_000_000L,
                        cloudSyncStatus = "Auto Backup Active (Synced)"
                    ),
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
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_google_signin_button")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("settings_guest_local_badge", useUnmergedTree = true)
            .assertIsDisplayed()

        assertTrue(
            "Sign-out button must not appear in Guest mode",
            composeTestRule.onAllNodesWithTag("sign_out_button").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun phase4_startupLoadingGateScreen_rendersCleanlyWithoutBottomBar_andShowsAuthHintWhenInFlight() {
        var authInFlight by androidx.compose.runtime.mutableStateOf(true)

        composeTestRule.setContent {
            MaterialTheme {
                StartupLoadingGateScreen(isSilentAuthInFlight = authInFlight)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_initial_loading_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_initial_loading_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_initial_loading_auth_hint").assertIsDisplayed()
        assertTrue(
            "Bottom navigation bar must NOT render behind the startup gate",
            composeTestRule.onAllNodesWithTag("bottom_navigation_bar").fetchSemanticsNodes().isEmpty()
        )

        authInFlight = false
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_initial_loading_screen").assertIsDisplayed()
        assertTrue(
            "Auth hint should hide once silent auth picker is no longer in flight",
            composeTestRule.onAllNodesWithTag("app_initial_loading_auth_hint").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun phase3_postSignInLoadingGateOverlay_coversUnderlyingScreen_andYieldsForConsentDialog() {
        var stage by mutableStateOf(SignInRestoreGateStage.VERIFYING_ACCOUNT)
        var hasConsentPending by mutableStateOf(false)

        composeTestRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "Underlying Tab Content",
                        modifier = Modifier.testTag("underlying_tab_content")
                    )
                    if (SalaryOnboardingPolicy.shouldShowPostSignInLoadingGate(
                            stage = stage,
                            hasPendingConsentUser = hasConsentPending,
                            isCoverActive = false,
                            hasForceUpdate = false
                        )
                    ) {
                        StartupLoadingGateScreen(
                            isSilentAuthInFlight = false,
                            postSignInStage = stage
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // Verifying account stage shows auth hint on top-level gate
        composeTestRule.onNodeWithTag("app_initial_loading_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_initial_loading_auth_hint").assertIsDisplayed()

        // If user needs Privacy Consent, gate steps aside immediately
        hasConsentPending = true
        composeTestRule.waitForIdle()
        assertTrue(
            "Post-sign-in gate must step aside when Privacy Consent dialog is shown",
            composeTestRule.onAllNodesWithTag("app_initial_loading_screen").fetchSemanticsNodes().isEmpty()
        )

        // Confirming consent returns directly to RESTORING_CLOUD_DATA stage
        hasConsentPending = false
        stage = SignInRestoreGateStage.RESTORING_CLOUD_DATA
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_initial_loading_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_post_signin_restoring_hint").assertIsDisplayed()

        // Once restore finishes, gate disappears revealing underlying tab intact
        stage = SignInRestoreGateStage.IDLE
        composeTestRule.waitForIdle()
        assertTrue(
            composeTestRule.onAllNodesWithTag("app_initial_loading_screen").fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("underlying_tab_content").assertIsDisplayed()
    }

    @Test
    fun phase3_profileScreen_closesSettingsSheetOnlyWhenSignInRestoreCompletedTickAdvances() {
        var completedTick by mutableIntStateOf(0)

        composeTestRule.setContent {
            MaterialTheme {
                ProfileScreen(
                    profile = UserProfile(userName = "Guest Worker"),
                    effectiveLang = "en",
                    selectedSettingTag = "en",
                    onSaveProfile = {},
                    signInRestoreCompletedTick = completedTick
                )
            }
        }
        composeTestRule.waitForIdle()

        // Open Settings Sheet manually
        composeTestRule.onNodeWithTag("settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sheet").assertIsDisplayed()

        // Advance tick when sign-in + cloud restore succeeds -> Settings Sheet auto-dismisses
        completedTick += 1
        composeTestRule.waitForIdle()
        assertTrue(
            "SettingsSheet must auto-dismiss after post-sign-in cloud restore succeeds",
            composeTestRule.onAllNodesWithTag("settings_sheet").fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("profile_screen").assertIsDisplayed()
    }
}
