package com.example

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.data.model.UserProfile
import com.example.ui.screens.AppCustomizeScreen
import com.example.ui.screens.DailyLedgerCoverScreen
import com.example.ui.screens.GlobalSearchOverlay
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.StealthCoverHost
import com.example.ui.theme.MyApplicationTheme
import com.example.util.GlobalSearchDestination
import com.example.util.GlobalSearchIcon
import com.example.util.GlobalSearchItem
import com.example.util.PrivacySecurityConfig
import com.example.util.SearchCategory
import com.example.util.SecretCodeHasher
import com.example.util.SecurityQuestionPreset
import com.example.util.StealthCoverType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class EdgeToEdgeInsetsTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun dispatchSimulatedInsets(
        composeView: View,
        statusTop: Int = 84,
        navBottom: Int = 96,
        cutoutLeft: Int = 48,
        cutoutTop: Int = 84,
        cutoutRight: Int = 36,
        imeBottom: Int = 0
    ) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusTop, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navBottom))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(cutoutLeft, cutoutTop, cutoutRight, 0))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeBottom))
            .build()

        composeTestRule.runOnUiThread {
            val targetParent = composeView.parent as? View
            if (targetParent != null) {
                ViewCompat.dispatchApplyWindowInsets(targetParent, insets)
            }
            ViewCompat.dispatchApplyWindowInsets(composeView, insets)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun mainActivity_enablesTransparentEdgeToEdge_andDisablesContrastScrim() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        try {
            val activity = controller.setup().get()
            @Suppress("DEPRECATION")
            assertEquals(AndroidColor.TRANSPARENT, activity.window.statusBarColor)
            @Suppress("DEPRECATION")
            assertEquals(AndroidColor.TRANSPARENT, activity.window.navigationBarColor)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertFalse(
                    "Navigation bar contrast scrim must remain disabled for transparent edge-to-edge",
                    activity.window.isNavigationBarContrastEnforced
                )
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun theme_syncsLightAndDarkSystemBarContrast_dynamically() {
        var darkTheme by mutableStateOf(false)
        lateinit var hostView: View

        composeTestRule.setContent {
            hostView = LocalView.current
            MyApplicationTheme(darkTheme = darkTheme) {
                Box(modifier = Modifier.fillMaxSize())
            }
        }
        composeTestRule.waitForIdle()

        val window = composeTestRule.activity.window
        val insetsController = WindowCompat.getInsetsController(window, hostView)
        assertTrue(
            "Light theme must use dark status bar icons",
            insetsController.isAppearanceLightStatusBars
        )
        assertTrue(
            "Light theme must use dark navigation bar icons",
            insetsController.isAppearanceLightNavigationBars
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertFalse(window.isNavigationBarContrastEnforced)
        }

        darkTheme = true
        composeTestRule.waitForIdle()

        assertFalse(
            "Dark theme must switch to light status bar icons",
            insetsController.isAppearanceLightStatusBars
        )
        assertFalse(
            "Dark theme must switch to light navigation bar icons",
            insetsController.isAppearanceLightNavigationBars
        )
    }

    @Test
    fun settingsSheet_keepsBackgroundFullBleed_andHeaderInsideStatusAndCutoutBounds() {
        lateinit var hostView: View
        composeTestRule.setContent {
            hostView = LocalView.current
            MaterialTheme {
                SettingsSheet(
                    profile = UserProfile(userName = "Rahim"),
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

        dispatchSimulatedInsets(hostView, statusTop = 80, navBottom = 90, cutoutLeft = 40, cutoutTop = 80, cutoutRight = 40)

        val rootBounds = composeTestRule.onNodeWithTag("settings_sheet").fetchSemanticsNode().boundsInRoot
        val closeBounds = composeTestRule.onNodeWithTag("settings_close_button").fetchSemanticsNode().boundsInRoot

        assertEquals(0f, rootBounds.top, 1f)
        assertTrue("Close button top (${closeBounds.top}) must clear status/cutout inset", closeBounds.top >= 79f)
        assertTrue("Close button right (${closeBounds.right}) must clear right cutout inset", closeBounds.right <= rootBounds.right - 39f)
    }

    @Test
    fun appCustomizeScreen_keepsBackgroundFullBleed_andBackButtonInsideCutoutBounds() {
        lateinit var hostView: View
        composeTestRule.setContent {
            hostView = LocalView.current
            MaterialTheme {
                AppCustomizeScreen(
                    effectiveLang = "bn",
                    customPayDayOfMonth = 0,
                    paydayCountdown = null,
                    onUpdateCustomPayDay = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        dispatchSimulatedInsets(hostView, statusTop = 88, navBottom = 96, cutoutLeft = 44, cutoutTop = 88, cutoutRight = 32)

        val rootBounds = composeTestRule.onNodeWithTag("app_customize_screen").fetchSemanticsNode().boundsInRoot
        val backBounds = composeTestRule.onNodeWithTag("app_customize_back_btn").fetchSemanticsNode().boundsInRoot

        assertEquals(0f, rootBounds.top, 1f)
        assertTrue("Back button top (${backBounds.top}) must clear top status/cutout inset", backBounds.top >= 87f)
        assertTrue("Back button left (${backBounds.left}) must clear left cutout inset", backBounds.left >= 43f)
    }

    @Test
    fun globalSearchOverlay_keepsInputBelowStatusCutout_andListAboveNavAndIme() {
        lateinit var hostView: View
        val items = listOf(
            GlobalSearchItem(
                id = "search_1",
                category = SearchCategory.RECORDS,
                icon = GlobalSearchIcon.OT_LIST,
                title = "OT Record",
                subtitle = "2026-12-01",
                breadcrumb = "Records",
                keywords = listOf("ot"),
                destination = GlobalSearchDestination.OpenTab(1)
            )
        )
        composeTestRule.setContent {
            hostView = LocalView.current
            MaterialTheme {
                GlobalSearchOverlay(
                    catalogItems = items,
                    effectiveLang = "en",
                    onResultClick = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        dispatchSimulatedInsets(
            hostView,
            statusTop = 76,
            navBottom = 90,
            cutoutLeft = 42,
            cutoutTop = 76,
            cutoutRight = 36,
            imeBottom = 320
        )

        val rootBounds = composeTestRule.onNodeWithTag("global_search_overlay").fetchSemanticsNode().boundsInRoot
        val backBounds = composeTestRule.onNodeWithTag("global_search_back_btn").fetchSemanticsNode().boundsInRoot
        val listBounds = composeTestRule.onNodeWithTag("global_search_results_list").fetchSemanticsNode().boundsInRoot

        assertEquals(0f, rootBounds.top, 1f)
        assertTrue("Search back button top (${backBounds.top}) must clear status/cutout", backBounds.top >= 75f)
        assertTrue("Search back button left (${backBounds.left}) must clear left cutout", backBounds.left >= 41f)
        assertTrue(
            "Results list bottom (${listBounds.bottom}) must stay above IME+nav (${rootBounds.bottom - 319f})",
            listBounds.bottom <= rootBounds.bottom - 319f
        )
    }

    @Test
    fun stealthCalculatorAndRecovery_respectSafeDrawingCutoutAndSingleImePadding() {
        lateinit var hostView: View
        val config = PrivacySecurityConfig(
            isEnabled = true,
            coverType = StealthCoverType.CALCULATOR,
            secretCodeHash = SecretCodeHasher.hashCode("1234"),
            securityQuestionCode = SecurityQuestionPreset.MOTHERS_NICKNAME.code,
            securityAnswerHash = "hash"
        )

        composeTestRule.setContent {
            hostView = LocalView.current
            MaterialTheme {
                StealthCoverHost(
                    config = config,
                    effectiveLang = "en",
                    onUnlockSuccess = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        dispatchSimulatedInsets(hostView, statusTop = 80, navBottom = 96, cutoutLeft = 40, cutoutTop = 80, cutoutRight = 40)

        val rootBounds = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val headerTrigger = composeTestRule.onNodeWithTag("stealth_cover_header_trigger").fetchSemanticsNode().boundsInRoot
        val eqBtn = composeTestRule.onNodeWithTag("calc_btn_eq").fetchSemanticsNode().boundsInRoot

        assertTrue("Calculator header top (${headerTrigger.top}) must clear status/cutout", headerTrigger.top >= 79f)
        assertTrue("Calculator equals button bottom (${eqBtn.bottom}) must clear nav bar (${rootBounds.bottom - 95f})", eqBtn.bottom <= rootBounds.bottom - 95f)

        // Open AccessRecoveryOverlay via long-press on cover header
        composeTestRule.onNodeWithTag("stealth_cover_header_trigger").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        dispatchSimulatedInsets(
            hostView,
            statusTop = 80,
            navBottom = 96,
            cutoutLeft = 40,
            cutoutTop = 80,
            cutoutRight = 40,
            imeBottom = 300
        )

        val recoveryOverlay = composeTestRule.onNodeWithTag("access_recovery_overlay").fetchSemanticsNode().boundsInRoot
        val recoveryClose = composeTestRule.onNodeWithTag("recovery_close_btn").fetchSemanticsNode().boundsInRoot
        composeTestRule.onNodeWithTag("recovery_answer_input").assertIsDisplayed()

        assertTrue("Recovery close top (${recoveryClose.top}) must clear status/cutout", recoveryClose.top >= 79f)
        assertTrue(
            "Recovery close top (${recoveryClose.top}) must not receive double top padding",
            recoveryClose.top < 150f
        )
        assertTrue(
            "Recovery close right (${recoveryClose.right}) must clear right cutout",
            recoveryClose.right <= recoveryOverlay.right - 39f
        )
    }

    @Test
    fun dailyLedgerCover_keepsHeaderAndInputsInsideSafeDrawingInsets() {
        lateinit var hostView: View
        composeTestRule.setContent {
            hostView = LocalView.current
            MaterialTheme {
                DailyLedgerCoverScreen(
                    secretCodeHash = SecretCodeHasher.hashCode("1234"),
                    effectiveLang = "en",
                    onUnlockSuccess = {},
                    onOpenRecovery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        dispatchSimulatedInsets(
            hostView,
            statusTop = 80,
            navBottom = 96,
            cutoutLeft = 40,
            cutoutTop = 80,
            cutoutRight = 40,
            imeBottom = 310
        )

        val rootBounds = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val headerBounds = composeTestRule.onNodeWithTag("stealth_cover_header_trigger").fetchSemanticsNode().boundsInRoot
        val quickInputBounds = composeTestRule.onNodeWithTag("ledger_quick_input").fetchSemanticsNode().boundsInRoot
        val addBtnBounds = composeTestRule.onNodeWithTag("ledger_add_btn").fetchSemanticsNode().boundsInRoot

        assertTrue("Ledger header top (${headerBounds.top}) must clear status/cutout", headerBounds.top >= 79f)
        assertTrue("Ledger header left (${headerBounds.left}) must clear left cutout", headerBounds.left >= 39f)
        assertTrue(
            "Ledger quick input (${quickInputBounds.bottom}) must stay above IME (${rootBounds.bottom - 309f})",
            quickInputBounds.bottom <= rootBounds.bottom - 309f
        )
        assertTrue(
            "Ledger add button (${addBtnBounds.bottom}) must stay above IME (${rootBounds.bottom - 309f})",
            addBtnBounds.bottom <= rootBounds.bottom - 309f
        )
    }
}
