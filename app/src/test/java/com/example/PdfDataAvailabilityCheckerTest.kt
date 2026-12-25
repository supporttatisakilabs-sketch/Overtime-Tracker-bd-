package com.example

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusEntry
import com.example.util.PdfDataAvailabilityChecker
import com.example.util.PdfReportAggregator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PdfDataAvailabilityCheckerTest {

    private val salaryConfiguredProfile = UserProfile(
        userName = "Worker",
        companyName = "Factory Ltd",
        basicSalary = 12000.0,
        customOtRate = 90.0,
        nightBillRate = 100.0,
        tiffinBillRate = 60.0
    )

    private fun ot(date: String = "2026-04-10", ym: String = "2026-04") = OvertimeRecord(
        date = date,
        yearMonth = ym,
        otHours = 2.0
    )

    private fun piece(date: String = "2026-04-10", ym: String = "2026-04") = PieceRateRecord(
        date = date,
        yearMonth = ym,
        itemName = "Collar",
        pieceCount = 50,
        ratePerPiece = 4.0,
        totalAmount = 200.0
    )

    private fun deduction(date: String = "2026-04-10", ym: String = "2026-04") = DeductionRecord(
        type = "ADVANCE",
        date = date,
        yearMonth = ym,
        amount = 500.0
    )

    private fun snapshot(ym: String = "2026-04") = MonthlySalarySettings(
        yearMonth = ym,
        basicSalary = 12000.0,
        grossSalary = 18000.0,
        hourlyOtRate = 115.38
    )

    // --- Monthly ---

    @Test
    fun monthly_salaryOnlyAndSnapshotWithoutEntries_returnsFalse() {
        val payload = PdfReportAggregator.buildMonthlyPayload(
            targetYearMonth = "2026-04",
            currentCalendarYm = "2026-04",
            profile = salaryConfiguredProfile,
            allMonthSettings = listOf(snapshot("2026-04")),
            allOtRecords = emptyList(),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = emptyMap(),
            clearedMonths = emptySet()
        )
        assertTrue(payload.summary.basicSalary > 0.0)
        assertFalse(
            PdfDataAvailabilityChecker.hasMonthlyData(
                isMonthCleared = payload.summary.isMonthCleared,
                otRecords = payload.otRecords,
                pieceRecords = payload.pieceRecords,
                deductions = payload.deductions,
                festivalBonusAmount = payload.summary.festivalBonus
            )
        )
    }

    @Test
    fun monthly_clearedMonthEvenWithStaleData_returnsFalse() {
        assertFalse(
            PdfDataAvailabilityChecker.hasMonthlyData(
                isMonthCleared = true,
                otRecords = listOf(ot()),
                pieceRecords = listOf(piece()),
                deductions = listOf(deduction()),
                festivalBonusAmount = 5000.0
            )
        )
    }

    @Test
    fun monthly_zeroAmountEnabledBonus_returnsFalse() {
        val zeroBonus = FestivalBonusEntry(
            yearMonth = "2026-04",
            isEnabled = true,
            baseType = FestivalBonusBaseType.CUSTOM,
            customAmount = 0.0
        )
        val payload = PdfReportAggregator.buildMonthlyPayload(
            targetYearMonth = "2026-04",
            currentCalendarYm = "2026-04",
            profile = salaryConfiguredProfile,
            allMonthSettings = emptyList(),
            allOtRecords = emptyList(),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = mapOf("2026-04" to zeroBonus)
        )
        assertFalse(
            PdfDataAvailabilityChecker.hasMonthlyData(
                isMonthCleared = payload.summary.isMonthCleared,
                otRecords = payload.otRecords,
                pieceRecords = payload.pieceRecords,
                deductions = payload.deductions,
                festivalBonusAmount = payload.summary.festivalBonus
            )
        )
    }

    @Test
    fun monthly_singleEntryOrPositiveFestivalBonus_returnsTrue() {
        assertTrue(
            PdfDataAvailabilityChecker.hasMonthlyData(
                isMonthCleared = false,
                otRecords = listOf(ot()),
                pieceRecords = emptyList(),
                deductions = emptyList(),
                festivalBonusAmount = 0.0
            )
        )
        assertTrue(
            PdfDataAvailabilityChecker.hasMonthlyData(
                isMonthCleared = false,
                otRecords = emptyList(),
                pieceRecords = listOf(piece()),
                deductions = emptyList(),
                festivalBonusAmount = 0.0
            )
        )
        assertTrue(
            PdfDataAvailabilityChecker.hasMonthlyData(
                isMonthCleared = false,
                otRecords = emptyList(),
                pieceRecords = emptyList(),
                deductions = listOf(deduction()),
                festivalBonusAmount = 0.0
            )
        )
        assertTrue(
            PdfDataAvailabilityChecker.hasMonthlyData(
                isMonthCleared = false,
                otRecords = emptyList(),
                pieceRecords = emptyList(),
                deductions = emptyList(),
                festivalBonusAmount = 3500.0
            )
        )
    }

    // --- Date Range ---

    @Test
    fun dateRange_emptyOrOutOfRangeOrCleared_returnsFalse() {
        val emptyPayload = PdfReportAggregator.buildDateRangeStatementPayload(
            startDate = "2026-04-01",
            endDate = "2026-04-15",
            selectedMonthFallback = "2026-04",
            profile = salaryConfiguredProfile,
            fallbackSummary = MonthlySummaryState(basicSalary = 12000.0),
            allMonthSettings = listOf(snapshot("2026-04")),
            allOtRecords = listOf(ot(date = "2026-03-25", ym = "2026-03")),
            allPieceRecords = emptyList(),
            allDeductions = emptyList()
        )
        assertFalse(PdfDataAvailabilityChecker.hasDateRangeData(emptyPayload))

        val clearedRangePayload = PdfReportAggregator.buildDateRangeStatementPayload(
            startDate = "2026-03-01",
            endDate = "2026-04-15",
            selectedMonthFallback = "2026-04",
            profile = salaryConfiguredProfile,
            fallbackSummary = MonthlySummaryState(),
            allMonthSettings = emptyList(),
            allOtRecords = listOf(ot(date = "2026-03-10", ym = "2026-03")),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            clearedMonths = setOf("2026-03")
        )
        assertFalse(PdfDataAvailabilityChecker.hasDateRangeData(clearedRangePayload))
    }

    @Test
    fun dateRange_recordInNonClearedPartOfRange_returnsTrue() {
        val payload = PdfReportAggregator.buildDateRangeStatementPayload(
            startDate = "2026-03-01",
            endDate = "2026-04-15",
            selectedMonthFallback = "2026-04",
            profile = salaryConfiguredProfile,
            fallbackSummary = MonthlySummaryState(),
            allMonthSettings = emptyList(),
            allOtRecords = listOf(ot(date = "2026-03-10", ym = "2026-03")),
            allPieceRecords = listOf(piece(date = "2026-04-05", ym = "2026-04")),
            allDeductions = emptyList(),
            clearedMonths = setOf("2026-03")
        )
        assertTrue(PdfDataAvailabilityChecker.hasDateRangeData(payload))
    }

    // --- Full Year ---

    @Test
    fun annual_profileSalaryAndSnapshotOnly_returnsFalseEvenWhenAggregatorMarksMonthActive() {
        val metrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-04",
            profile = salaryConfiguredProfile,
            allMonthSettings = listOf(snapshot("2026-04")),
            allOtRecords = emptyList(),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = emptyMap(),
            clearedMonths = emptySet()
        )
        assertTrue(
            "Sanity check: AnnualAnalyticsAggregator marks current month active from profile salary",
            metrics.any { it.hasActivity }
        )
        assertFalse(
            PdfDataAvailabilityChecker.hasAnnualData(
                targetYear = "2026",
                allOtRecords = emptyList(),
                allPieceRecords = emptyList(),
                allDeductions = emptyList(),
                annualMetrics = metrics,
                clearedMonths = emptySet()
            )
        )
    }

    @Test
    fun annual_otherYearOrClearedMonthRecords_returnsFalse() {
        val ot2025 = listOf(ot(date = "2025-11-10", ym = "2025-11"))
        val pieceCleared = listOf(piece(date = "2026-02-10", ym = "2026-02"))
        val bonusCleared = mapOf(
            "2026-02" to FestivalBonusEntry(
                yearMonth = "2026-02",
                isEnabled = true,
                baseType = FestivalBonusBaseType.CUSTOM,
                customAmount = 5000.0
            )
        )
        val metrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-04",
            profile = salaryConfiguredProfile,
            allMonthSettings = emptyList(),
            allOtRecords = ot2025,
            allPieceRecords = pieceCleared,
            allDeductions = emptyList(),
            festivalBonusesByMonth = bonusCleared,
            clearedMonths = setOf("2026-02")
        )
        assertFalse(
            PdfDataAvailabilityChecker.hasAnnualData(
                targetYear = "2026",
                allOtRecords = ot2025,
                allPieceRecords = pieceCleared,
                allDeductions = emptyList(),
                annualMetrics = metrics,
                clearedMonths = setOf("2026-02")
            )
        )
        assertFalse(
            PdfDataAvailabilityChecker.hasAnnualData(
                targetYear = "   ",
                allOtRecords = listOf(ot()),
                allPieceRecords = emptyList(),
                allDeductions = emptyList(),
                annualMetrics = metrics,
                clearedMonths = emptySet()
            )
        )
    }

    @Test
    fun annual_positiveFestivalBonusOrAnyEntryInTargetYear_returnsTrue() {
        val bonus = mapOf(
            "2026-03" to FestivalBonusEntry(
                yearMonth = "2026-03",
                isEnabled = true,
                baseType = FestivalBonusBaseType.CUSTOM,
                customAmount = 4000.0
            )
        )
        val bonusMetrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-04",
            profile = salaryConfiguredProfile,
            allMonthSettings = emptyList(),
            allOtRecords = emptyList(),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = bonus
        )
        assertTrue(
            PdfDataAvailabilityChecker.hasAnnualData(
                targetYear = "2026",
                allOtRecords = emptyList(),
                allPieceRecords = emptyList(),
                allDeductions = emptyList(),
                annualMetrics = bonusMetrics,
                clearedMonths = emptySet()
            )
        )

        assertTrue(
            PdfDataAvailabilityChecker.hasAnnualData(
                targetYear = "2026",
                allOtRecords = emptyList(),
                allPieceRecords = emptyList(),
                allDeductions = listOf(deduction(date = "2026-06-12", ym = "2026-06")),
                annualMetrics = emptyList(),
                clearedMonths = emptySet()
            )
        )
    }

    @Test
    fun annual_zeroAmountEnabledBonus_returnsFalse() {
        val zeroBonus = mapOf(
            "2026-03" to FestivalBonusEntry(
                yearMonth = "2026-03",
                isEnabled = true,
                baseType = FestivalBonusBaseType.CUSTOM,
                customAmount = 0.0
            )
        )
        val metrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-04",
            profile = salaryConfiguredProfile,
            allMonthSettings = emptyList(),
            allOtRecords = emptyList(),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = zeroBonus
        )
        assertFalse(
            PdfDataAvailabilityChecker.hasAnnualData(
                targetYear = "2026",
                allOtRecords = emptyList(),
                allPieceRecords = emptyList(),
                allDeductions = emptyList(),
                annualMetrics = metrics,
                clearedMonths = emptySet()
            )
        )
    }

    // --- Contract & Localization Checks ---

    @Test
    fun allFiveLocales_defineNonBlankNoDataToastString() {
        val localeDirs = listOf("values", "values-bn", "values-hi", "values-ta", "values-ar")
        val regex = Regex("""<string name="pdf_no_data_found_toast">([^<]+)</string>""")
        localeDirs.forEach { dir ->
            val file = File("src/main/res/$dir/strings.xml").let {
                if (it.exists()) it else File("app/src/main/res/$dir/strings.xml")
            }
            assertTrue("Missing strings.xml for $dir", file.exists())
            val match = regex.find(file.readText())
            assertTrue("Missing pdf_no_data_found_toast in $dir", match != null)
            assertTrue("Blank pdf_no_data_found_toast in $dir", match!!.groupValues[1].isNotBlank())
        }
    }

    @Test
    fun pdfDownloadHubScreen_checksAdFirstThenDataAvailabilityBeforeEveryGenerator() {
        val sourceFile = File("src/main/java/com/example/ui/screens/PdfDownloadHubScreen.kt").let {
            if (it.exists()) it else File("app/src/main/java/com/example/ui/screens/PdfDownloadHubScreen.kt")
        }
        assertTrue("PdfDownloadHubScreen.kt not found", sourceFile.exists())
        val src = sourceFile.readText()

        val monthlySection = src.substringAfter("onDownloadMonthlyPdf = {").substringBefore("onDownloadDateRangePdf = {")
        val rangeSection = src.substringAfter("onDownloadDateRangePdf = {").substringBefore("onDownloadAnnualPdf = {")
        val annualSection = src.substringAfter("onDownloadAnnualPdf = {").substringBefore("onOpenShareCard = ")

        listOf(
            Triple("monthly", monthlySection, "PdfDataAvailabilityChecker.hasMonthlyData"),
            Triple("dateRange", rangeSection, "PdfDataAvailabilityChecker.hasDateRangeData"),
            Triple("annual", annualSection, "PdfDataAvailabilityChecker.hasAnnualData")
        ).forEach { (name, section, checkerCall) ->
            val adIdx = section.indexOf("showIfEligibleAndAwaitDismiss")
            val checkIdx = section.indexOf(checkerCall)
            val toastIdx = section.indexOf("R.string.pdf_no_data_found_toast")
            val genIdx = listOf(
                section.indexOf("generateAndDownloadPdf"),
                section.indexOf("generateDateRangeStatementPdf"),
                section.indexOf("generateAnnualReportPdf")
            ).firstOrNull { it >= 0 } ?: -1

            assertTrue("$name must await interstitial ad first", adIdx >= 0)
            assertTrue("$name must check $checkerCall after ad", checkIdx > adIdx)
            assertTrue("$name must show pdf_no_data_found_toast after check", toastIdx > checkIdx)
            assertTrue("$name must guard generator call after check", genIdx > toastIdx)
        }
    }
}
