package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.UserProfile
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PdfDownloadHubScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.GlobalSearchDestination
import com.example.util.GlobalSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class PdfHubNavigationIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun homeTopBarButton_invokesOnOpenPdfHub_andLowerCardIsRemoved() {
        var openCount = 0

        composeTestRule.setContent {
            MyApplicationTheme {
                HomeScreen(
                    selectedMonth = "2026-12",
                    summary = MonthlySummaryState(basicSalary = 10400.0, grossSalary = 18000.0),
                    profile = UserProfile(userName = "Worker", basicSalary = 10400.0),
                    recentRecords = emptyList(),
                    effectiveLang = "en",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onOpenLanguagePicker = {},
                    onQuickAddOtClick = {},
                    onEditTargetClick = {},
                    onRecordClick = {},
                    onViewAllClick = {},
                    onOpenPdfHub = { openCount++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("home_topbar_pdf_hub_btn")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, openCount)

        assertTrue(
            "Duplicate home_pdf_hub_card must stay removed",
            composeTestRule.onAllNodesWithTag("home_pdf_hub_card").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun globalSearchCatalog_routesPaySlipPdfDirectlyToOpenPdfHub() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val catalog = GlobalSearchEngine.buildCatalog(
            context = context,
            effectiveLang = "en",
            profile = UserProfile(userName = "Worker", basicSalary = 10400.0),
            otRecords = emptyList(),
            pieceRecords = emptyList(),
            deductions = emptyList(),
            hourlyRateFallback = 100.0
        )

        val pdfItem = catalog.find { it.id == "action_pay_slip_pdf" }
        assertTrue("Expected action_pay_slip_pdf item in global search catalog", pdfItem != null)
        assertTrue(
            "Expected OpenPdfHub destination, got ${pdfItem?.destination}",
            pdfItem?.destination is GlobalSearchDestination.OpenPdfHub
        )
        assertEquals("PDF Download", pdfItem?.breadcrumb)
    }

    @Test
    fun pdfDownloadHub_systemBackPress_invokesOnBackClick() {
        var backClicks = 0

        composeTestRule.setContent {
            MyApplicationTheme {
                PdfDownloadHubScreen(
                    selectedMonth = "2026-12",
                    profile = UserProfile(userName = "Worker", basicSalary = 10400.0),
                    summary = MonthlySummaryState(basicSalary = 10400.0, grossSalary = 18000.0),
                    lang = "en",
                    onBackClick = { backClicks++ }
                )
            }
        }

        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
        assertEquals(1, backClicks)
    }

    @Test
    fun unusedHomePdfCardStrings_areRemovedAcrossAllLocales() {
        var root: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (root != null && !File(root, "settings.gradle.kts").exists()) {
            root = root.parentFile
        }
        val projectRoot = requireNotNull(root) { "Could not locate project root" }
        val removedKeys = listOf("pdf_hub_card_title", "pdf_hub_card_subtitle", "pdf_hub_open_btn")
        val localeDirs = listOf("values", "values-bn", "values-hi", "values-ta", "values-ar")
        for (dir in localeDirs) {
            val content = File(projectRoot, "app/src/main/res/$dir/strings.xml").readText(Charsets.UTF_8)
            for (key in removedKeys) {
                assertTrue("Expected $key removed from $dir/strings.xml", !content.contains("name=\"$key\""))
            }
        }
    }

    @Test
    fun mainActivity_hostsPdfHubAboveUnoccludedSharedBanner_andHidesBottomTabs() {
        var root: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (root != null && !File(root, "settings.gradle.kts").exists()) {
            root = root.parentFile
        }
        val projectRoot = requireNotNull(root) { "Could not locate project root" }
        val mainActivity = File(projectRoot, "app/src/main/java/com/example/MainActivity.kt").readText(Charsets.UTF_8)

        val occludingBlock = mainActivity.substringAfter("val isAnyOverlayOccludingBanner =").substringBefore("val topLevelGateKey")
        assertTrue(
            "showPdfHubScreen must NOT occlude the shared AdmobBanner",
            !occludingBlock.contains("showPdfHubScreen")
        )
        assertTrue(
            "Bottom NavigationBar must hide when PDF Hub is open",
            mainActivity.contains("visible = !isImeVisible && !showPdfHubScreen")
        )
        val pdfHubCall = mainActivity
            .substringAfter("PdfDownloadHubScreen(")
            .substringBefore("// Android 13-Style Universal Global App Search Overlay")
        assertTrue(
            "Hosted PDF Hub must disable duplicate top insets",
            pdfHubCall.contains("applyTopStatusBarInsets = false")
        )
        assertTrue(
            "Hosted PDF Hub must disable duplicate bottom insets",
            pdfHubCall.contains("applyBottomNavInsets = false")
        )
        assertTrue(
            "PDF Hub must be hosted strictly before GlobalSearchOverlay inside the main Scaffold",
            mainActivity.indexOf("PdfDownloadHubScreen(") < mainActivity.indexOf("GlobalSearchOverlay(")
        )
    }
}
