package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.MonthlySummaryState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ShareCardPeriod {
    MONTHLY,
    WEEKLY_7_DAYS
}

data class ResolvedWeeklyRange(
    val startDate: String,
    val endDate: String,
    val wasSwapped: Boolean = false,
    val isCustomRange: Boolean = false
)

data class ShareSummaryCardData(
    val period: ShareCardPeriod,
    val companyName: String,
    val workerName: String,
    val designation: String,
    val periodLabel: String,
    val workDays: Int,
    val otHours: Double,
    val otAmount: Double,
    val nightCount: Int,
    val tiffinCount: Int,
    val allowancesAndExtras: Double,
    val pieceAmount: Double,
    val bonusAmount: Double,
    val deductionAmount: Double,
    val headlineAmount: Double,
    val hasEntries: Boolean,
    val startDate: String = "",
    val endDate: String = "",
    val isCustomRange: Boolean = false
)

object ShareSummaryCardGenerator {

    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun resolveWeeklyDateRange(
        selectedMonth: String,
        todayDateStr: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ): Pair<String, String> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val endDate = try {
            val cleanToday = LeaveBalanceAndHolidayCalculator.normalizeDateKey(todayDateStr)
            val todayYm = if (cleanToday.length >= 7) cleanToday.substring(0, 7) else ""
            if (selectedMonth == todayYm) {
                sdf.parse(cleanToday) ?: Date()
            } else {
                val ymParts = selectedMonth.split("-")
                val year = ymParts.getOrNull(0)?.toIntOrNull()
                val month = ymParts.getOrNull(1)?.toIntOrNull()
                if (year != null && month != null) {
                    Calendar.getInstance(Locale.US).apply {
                        clear()
                        set(Calendar.YEAR, year)
                        set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
                        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                    }.time
                } else {
                    Date()
                }
            }
        } catch (_: Exception) {
            Date()
        }

        val startCal = Calendar.getInstance(Locale.US).apply {
            time = endDate
            add(Calendar.DAY_OF_MONTH, -6)
        }
        return sdf.format(startCal.time) to sdf.format(endDate)
    }

    fun isValidIsoDate(rawDate: String?): Boolean {
        if (rawDate.isNullOrBlank()) return false
        val norm = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rawDate)
        if (!ISO_DATE_REGEX.matches(norm)) return false
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            sdf.parse(norm) != null
        } catch (_: Exception) {
            false
        }
    }

    fun resolveCustomOrWeeklyDateRange(
        selectedMonth: String,
        customStartDate: String? = null,
        customEndDate: String? = null,
        todayDateStr: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ): ResolvedWeeklyRange {
        val (defaultStart, defaultEnd) = resolveWeeklyDateRange(selectedMonth, todayDateStr)
        val normStart = customStartDate?.let { LeaveBalanceAndHolidayCalculator.normalizeDateKey(it) }.orEmpty()
        val normEnd = customEndDate?.let { LeaveBalanceAndHolidayCalculator.normalizeDateKey(it) }.orEmpty()

        if (!isValidIsoDate(normStart) || !isValidIsoDate(normEnd)) {
            return ResolvedWeeklyRange(
                startDate = defaultStart,
                endDate = defaultEnd,
                wasSwapped = false,
                isCustomRange = false
            )
        }

        val wasSwapped = normStart > normEnd
        val finalStart = if (wasSwapped) normEnd else normStart
        val finalEnd = if (wasSwapped) normStart else normEnd
        val isCustom = finalStart != defaultStart || finalEnd != defaultEnd
        return ResolvedWeeklyRange(
            startDate = finalStart,
            endDate = finalEnd,
            wasSwapped = wasSwapped,
            isCustomRange = isCustom
        )
    }

    private fun resolveHourlyRateForMonth(
        yearMonth: String,
        settingsByYm: Map<String, com.example.data.model.MonthlySalarySettings>,
        fallbackRate: Double
    ): Double = com.example.util.calculation.CalculationEngine.resolveHourlyRateForSnapshotOrFallback(
        monthSnapshot = settingsByYm[yearMonth],
        fallbackRate = fallbackRate
    )

    fun buildSummaryData(
        period: ShareCardPeriod,
        selectedMonth: String,
        profile: UserProfile,
        summary: MonthlySummaryState,
        otRecords: List<OvertimeRecord>,
        pieceRecords: List<PieceRateRecord>,
        deductions: List<DeductionRecord>,
        langTag: String,
        defaultCompanyName: String,
        todayDateStr: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
        customStartDate: String? = null,
        customEndDate: String? = null,
        allMonthSettings: List<com.example.data.model.MonthlySalarySettings> = emptyList(),
        clearedMonths: Set<String> = emptySet()
    ): ShareSummaryCardData {
        val company = summary.companyName.ifBlank { profile.companyName }.ifBlank { defaultCompanyName }
        val worker = summary.userName.ifBlank { profile.userName }
        val designation = summary.designation.ifBlank { profile.designation }

        if (period == ShareCardPeriod.MONTHLY) {
            val isMonthCleared = selectedMonth in clearedMonths || summary.isMonthCleared
            if (isMonthCleared) {
                return ShareSummaryCardData(
                    period = period,
                    companyName = company,
                    workerName = worker,
                    designation = designation,
                    periodLabel = LanguageManager.formatYearMonth(selectedMonth, langTag),
                    workDays = 0,
                    otHours = 0.0,
                    otAmount = 0.0,
                    nightCount = 0,
                    tiffinCount = 0,
                    allowancesAndExtras = 0.0,
                    pieceAmount = 0.0,
                    bonusAmount = 0.0,
                    deductionAmount = 0.0,
                    headlineAmount = 0.0,
                    hasEntries = false
                )
            }
            val workDays = otRecords.count { it.shiftType != "ABSENT" && it.shiftType != "LEAVE" }
            val shareExtras = com.example.util.calculation.CalculationEngine.calculateShareMonthlyExtras(
                nightBillTotal = summary.nightBillTotal,
                tiffinBillTotal = summary.tiffinBillTotal,
                attendanceBonus = summary.attendanceBonus,
                festivalBonus = summary.festivalBonus
            )
            val extras = shareExtras.allowancesAndExtras
            val bonuses = shareExtras.bonuses
            val totalDed = com.example.util.calculation.CalculationEngine.calculateCappedTotalDeductions(
                grossSalary = summary.grossSalary,
                absentDeduction = summary.absentDeduction,
                advanceDeduction = summary.advanceDeduction,
                aponBazarDeduction = summary.aponBazarDeduction,
                otherDeduction = summary.otherDeduction
            )
            val hasEntries = otRecords.isNotEmpty() || pieceRecords.isNotEmpty() || deductions.isNotEmpty() || summary.grossSalary > 0.0
            return ShareSummaryCardData(
                period = period,
                companyName = company,
                workerName = worker,
                designation = designation,
                periodLabel = LanguageManager.formatYearMonth(selectedMonth, langTag),
                workDays = workDays,
                otHours = summary.totalOtHours,
                otAmount = summary.totalOtAmount,
                nightCount = summary.nightBillCount,
                tiffinCount = summary.tiffinBillCount,
                allowancesAndExtras = extras,
                pieceAmount = summary.totalPieceAmount,
                bonusAmount = bonuses,
                deductionAmount = totalDed,
                headlineAmount = summary.totalEstimatedEarnings,
                hasEntries = hasEntries
            )
        }

        val resolvedRange = resolveCustomOrWeeklyDateRange(
            selectedMonth = selectedMonth,
            customStartDate = customStartDate,
            customEndDate = customEndDate,
            todayDateStr = todayDateStr
        )
        val startStr = resolvedRange.startDate
        val endStr = resolvedRange.endDate

        val weeklyOt = otRecords.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            val recYm = key.take(7).ifBlank { rec.yearMonth }
            key.isNotEmpty() && key in startStr..endStr && recYm !in clearedMonths
        }
        val weeklyPiece = pieceRecords.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            val recYm = key.take(7).ifBlank { rec.yearMonth }
            key.isNotEmpty() && key in startStr..endStr && recYm !in clearedMonths
        }
        val weeklyDed = deductions.filter { rec ->
            val key = LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date)
            val recYm = key.take(7).ifBlank { rec.yearMonth }
            key.isNotEmpty() && key in startStr..endStr && recYm !in clearedMonths
        }

        val settingsByYm = allMonthSettings.associateBy { it.yearMonth }

        val workDays = weeklyOt.count { it.shiftType != "ABSENT" && it.shiftType != "LEAVE" }
        val periodSummary = com.example.util.calculation.CalculationEngine.calculateSharePeriodSummary(
            otRecords = weeklyOt,
            pieceRecords = weeklyPiece,
            deductions = weeklyDed,
            monthlySnapshots = settingsByYm,
            fallbackHourlyRate = summary.hourlyOtRate,
            fallbackNightRate = summary.effectiveNightRate,
            fallbackTiffinRate = summary.effectiveTiffinRate,
            fallbackDailyAbsentRate = summary.dailyAbsentRate,
            resolveYearMonth = { rec ->
                LeaveBalanceAndHolidayCalculator.normalizeDateKey(rec.date).take(7).ifBlank { rec.yearMonth }
            }
        )
        val otHours = periodSummary.otHours
        val otAmount = periodSummary.otAmount
        val nightCount = periodSummary.nightCount
        val tiffinCount = periodSummary.tiffinCount
        val extras = periodSummary.extras
        val pieceAmount = periodSummary.pieceAmount
        val totalDed = periodSummary.totalDeductions
        val netPeriodEarnings = periodSummary.netPeriodEarnings
        val hasEntries = weeklyOt.isNotEmpty() || weeklyPiece.isNotEmpty() || weeklyDed.isNotEmpty()

        return ShareSummaryCardData(
            period = period,
            companyName = company,
            workerName = worker,
            designation = designation,
            periodLabel = "$startStr – $endStr",
            workDays = workDays,
            otHours = otHours,
            otAmount = otAmount,
            nightCount = nightCount,
            tiffinCount = tiffinCount,
            allowancesAndExtras = extras,
            pieceAmount = pieceAmount,
            bonusAmount = 0.0,
            deductionAmount = totalDed,
            headlineAmount = netPeriodEarnings,
            hasEntries = hasEntries,
            startDate = startStr,
            endDate = endStr,
            isCustomRange = resolvedRange.isCustomRange
        )
    }

    fun formatSharePlainText(
        context: Context,
        data: ShareSummaryCardData,
        langTag: String
    ): String {
        val lctx = LanguageManager.getLocalizedContext(context, langTag)
        val isBnDigits = LanguageManager.isBengaliDigits(langTag)
        val subtitle = when {
            data.period == ShareCardPeriod.MONTHLY -> lctx.getString(R.string.share_card_subtitle_monthly)
            data.isCustomRange -> lctx.getString(R.string.share_card_subtitle_custom)
            else -> lctx.getString(R.string.share_card_subtitle_weekly)
        }
        val displayPeriodLabel = if (isBnDigits) {
            LaborLawCalculator.toBengaliDigits(data.periodLabel)
        } else {
            data.periodLabel
        }
        val lines = mutableListOf(
            "📊 *${data.companyName}*",
            "$subtitle ($displayPeriodLabel)",
            "-------------------------------"
        )
        if (data.workerName.isNotBlank()) {
            lines.add(lctx.getString(R.string.worker_name_colon_fmt, data.workerName))
        }
        lines.add(
            "${lctx.getString(R.string.total_days_label)}: ${LaborLawCalculator.formatNumber(data.workDays.toDouble(), isBnDigits, 0)} ${lctx.getString(R.string.days_unit)}"
        )
        lines.add(
            lctx.getString(
                R.string.slip_share_ot_fmt,
                LaborLawCalculator.formatNumber(data.otHours, isBnDigits),
                LaborLawCalculator.formatCurrency(data.otAmount, isBnDigits)
            )
        )
        if (data.allowancesAndExtras > 0.0) {
            lines.add(
                lctx.getString(
                    R.string.slip_share_night_tiffin_fmt,
                    LaborLawCalculator.formatCurrency(data.allowancesAndExtras, isBnDigits)
                )
            )
        }
        if (data.pieceAmount > 0.0) {
            lines.add(
                lctx.getString(
                    R.string.slip_share_piece_fmt,
                    LaborLawCalculator.formatCurrency(data.pieceAmount, isBnDigits)
                )
            )
        }
        if (data.bonusAmount > 0.0) {
            lines.add(
                lctx.getString(
                    R.string.slip_share_bonus_fmt,
                    LaborLawCalculator.formatCurrency(data.bonusAmount, isBnDigits)
                )
            )
        }
        if (data.deductionAmount > 0.0) {
            lines.add(
                "${lctx.getString(R.string.pdf_kpi_total_deductions)}: - ${LaborLawCalculator.formatCurrency(data.deductionAmount, isBnDigits)}"
            )
        }
        lines.add("-------------------------------")
        val headlineLabel = if (data.period == ShareCardPeriod.MONTHLY) {
            lctx.getString(R.string.net_payable_salary)
        } else {
            lctx.getString(R.string.pdf_kpi_total_earnings)
        }
        lines.add("*$headlineLabel:* ${LaborLawCalculator.formatCurrency(data.headlineAmount, isBnDigits)}")
        lines.add(
            AppIdentity.resolveString(
                lctx,
                R.string.slip_share_footer,
                AppIdentity.BrandedTextSurface.SLIP_SHARE_FOOTER
            )
        )
        return lines.joinToString("\n")
    }

    suspend fun renderCardBitmapAndGetUri(
        context: Context,
        data: ShareSummaryCardData,
        langTag: String
    ): Uri? = withContext(Dispatchers.IO) {
        val resolvedTag = LanguageManager.resolveSupportedTag(langTag)
        val lctx = LanguageManager.getLocalizedContext(context, resolvedTag)
        val isBnDigits = LanguageManager.isBengaliDigits(resolvedTag)
        val isRtl = resolvedTag == "ar"

        val width = 1080
        val height = 1160
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val textPaint = TextPaint(paint)

            fun drawTextBox(
                text: String,
                x: Float,
                baselineY: Float,
                boxW: Float,
                align: Layout.Alignment
            ) {
                if (text.isEmpty()) return
                textPaint.set(paint)
                val safeW = boxW.coerceAtLeast(30f).toInt()
                val ellipsized = TextUtils.ellipsize(text, textPaint, safeW.toFloat(), TextUtils.TruncateAt.END)
                val dir = if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
                val layout = StaticLayout.Builder.obtain(ellipsized, 0, ellipsized.length, textPaint, safeW)
                    .setAlignment(align)
                    .setTextDirection(dir)
                    .setMaxLines(1)
                    .setIncludePad(false)
                    .build()
                val base = layout.getLineBaseline(0).toFloat()
                canvas.save()
                canvas.translate(x, baselineY - base)
                layout.draw(canvas)
                canvas.restore()
            }

            // Outer soft background
            paint.color = Color.rgb(241, 245, 249)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

            // Main rounded card
            paint.color = Color.WHITE
            canvas.drawRoundRect(RectF(40f, 40f, width - 40f, height - 40f), 36f, 36f, paint)

            // Header gradient banner
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    40f, 40f, width - 40f, 260f,
                    Color.rgb(4, 57, 39), Color.rgb(10, 92, 64),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(RectF(40f, 40f, width - 40f, 256f), 36f, 36f, headerPaint)
            canvas.drawRect(40f, 210f, width - 40f, 256f, headerPaint)

            val normalAlign = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            paint.color = Color.WHITE
            paint.textSize = 44f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            drawTextBox(data.companyName, 84f, 118f, width - 168f, normalAlign)

            val subtitle = when {
                data.period == ShareCardPeriod.MONTHLY -> lctx.getString(R.string.share_card_subtitle_monthly)
                data.isCustomRange -> lctx.getString(R.string.share_card_subtitle_custom)
                else -> lctx.getString(R.string.share_card_subtitle_weekly)
            }
            val displayPeriodLabel = if (isBnDigits) {
                LaborLawCalculator.toBengaliDigits(data.periodLabel)
            } else {
                data.periodLabel
            }
            paint.textSize = 28f
            paint.color = Color.rgb(209, 250, 229)
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            drawTextBox(subtitle, 84f, 166f, width - 168f, normalAlign)

            paint.textSize = 25f
            paint.color = Color.WHITE
            drawTextBox(lctx.getString(R.string.share_card_date_range_fmt, displayPeriodLabel), 84f, 214f, width - 168f, normalAlign)

            // Worker Identity Row
            var y = 324f
            if (data.workerName.isNotBlank()) {
                paint.color = Color.rgb(15, 23, 42)
                paint.textSize = 34f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val workerLine = if (data.designation.isNotBlank()) "${data.workerName} • ${data.designation}" else data.workerName
                drawTextBox(workerLine, 84f, y, width - 168f, normalAlign)
                y += 48f
            }

            // 2x2 KPI Tiles
            val tileW = (width - 168f - 28f) / 2f
            val tileH = 176f
            fun drawKpiTile(left: Float, top: Float, label: String, value: String, accentColor: Int) {
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(248, 250, 252)
                canvas.drawRoundRect(RectF(left, top, left + tileW, top + tileH), 24f, 24f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                paint.color = Color.rgb(226, 232, 240)
                canvas.drawRoundRect(RectF(left, top, left + tileW, top + tileH), 24f, 24f, paint)
                paint.style = Paint.Style.FILL

                paint.color = Color.rgb(100, 116, 139)
                paint.textSize = 25f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                drawTextBox(label, left + 28f, top + 58f, tileW - 56f, normalAlign)

                paint.color = accentColor
                paint.textSize = 38f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                drawTextBox(value, left + 28f, top + 126f, tileW - 56f, normalAlign)
            }

            val daysText = "${LaborLawCalculator.formatNumber(data.workDays.toDouble(), isBnDigits, 0)} ${lctx.getString(R.string.days_unit)}"
            val otHrsText = "${LaborLawCalculator.formatNumber(data.otHours, isBnDigits)} ${lctx.getString(R.string.hours_unit)}"
            val otAmtText = LaborLawCalculator.formatCurrency(data.otAmount, isBnDigits)
            val dedText = if (data.deductionAmount > 0) "- ${LaborLawCalculator.formatCurrency(data.deductionAmount, isBnDigits)}" else LaborLawCalculator.formatCurrency(0.0, isBnDigits)

            drawKpiTile(84f, y, lctx.getString(R.string.total_days_label), daysText, Color.rgb(15, 23, 42))
            drawKpiTile(84f + tileW + 28f, y, lctx.getString(R.string.total_ot_hours), otHrsText, Color.rgb(37, 99, 235))
            y += tileH + 24f

            drawKpiTile(84f, y, lctx.getString(R.string.ot_amount_label), otAmtText, Color.rgb(5, 150, 105))
            drawKpiTile(84f + tileW + 28f, y, lctx.getString(R.string.pdf_kpi_total_deductions), dedText, Color.rgb(220, 38, 38))
            y += tileH + 28f

            // Optional Extras & Bonus Line
            val extrasTotal = com.example.util.calculation.CalculationEngine.calculateShareCardExtrasTotal(
                allowancesAndExtras = data.allowancesAndExtras,
                pieceAmount = data.pieceAmount,
                bonusAmount = data.bonusAmount
            )
            if (extrasTotal > 0.0) {
                paint.color = Color.rgb(248, 250, 252)
                canvas.drawRoundRect(RectF(84f, y, width - 84f, y + 96f), 20f, 20f, paint)
                paint.color = Color.rgb(51, 65, 85)
                paint.textSize = 27f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val extrasLabel = lctx.getString(R.string.home_section_earnings_allowances)
                val extrasVal = "+ ${LaborLawCalculator.formatCurrency(extrasTotal, isBnDigits)}"
                drawTextBox(extrasLabel, 112f, y + 58f, 520f, normalAlign)
                paint.color = Color.rgb(5, 150, 105)
                drawTextBox(extrasVal, width - 420f, y + 58f, 310f, Layout.Alignment.ALIGN_OPPOSITE)
                y += 120f
            }

            // Bottom Highlighted Net / Total Card
            val highlightTop = (height - 250f).coerceAtLeast(y + 12f)
            paint.color = Color.rgb(236, 253, 245)
            canvas.drawRoundRect(RectF(84f, highlightTop, width - 84f, highlightTop + 132f), 24f, 24f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = Color.rgb(5, 150, 105)
            canvas.drawRoundRect(RectF(84f, highlightTop, width - 84f, highlightTop + 132f), 24f, 24f, paint)
            paint.style = Paint.Style.FILL

            val headlineLabel = if (data.period == ShareCardPeriod.MONTHLY) {
                lctx.getString(R.string.net_payable_salary)
            } else {
                lctx.getString(R.string.pdf_kpi_total_earnings)
            }
            paint.color = Color.rgb(4, 120, 87)
            paint.textSize = 28f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            drawTextBox(headlineLabel, 116f, highlightTop + 52f, width - 232f, normalAlign)

            paint.textSize = 46f
            drawTextBox(
                LaborLawCalculator.formatCurrency(data.headlineAmount, isBnDigits),
                116f,
                highlightTop + 106f,
                width - 232f,
                normalAlign
            )

            // Footer attribution
            paint.color = Color.rgb(100, 116, 139)
            paint.textSize = 23f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            drawTextBox(
                AppIdentity.resolveString(
                    lctx,
                    R.string.pdf_generated_by,
                    AppIdentity.BrandedTextSurface.PDF_GENERATED_BY
                ),
                84f,
                height - 66f,
                width - 168f,
                Layout.Alignment.ALIGN_CENTER
            )

            // Cleanup stale share cards from cache
            context.cacheDir.listFiles { _, name -> name.startsWith("share_card_") && name.endsWith(".png") }
                ?.forEach { it.delete() }

            val outFile = File(context.cacheDir, "share_card_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}
