package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.model.UserProfile
import com.example.ui.screens.SettingsSheet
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
}
