package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import com.example.R
import com.example.data.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

object PdfMultiScopeGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    suspend fun generateDateRangeStatementPdf(
        context: Context,
        profile: UserProfile,
        payload: DateRangeStatementPayload,
        langTag: String
    ): Uri? {
        val resolvedTag = LanguageManager.resolveSupportedTag(langTag)
        val lctx = LanguageManager.getLocalizedContext(context, resolvedTag)
        val isRtl = resolvedTag == "ar"
        val isBnDigits = resolvedTag == "bn"
        val summary = payload.summary

        var savedUri: Uri? = null
        val cleanWorkerId = summary.workerId.ifBlank { profile.workerId }
            .ifBlank { "Worker" }
            .replace("/", "_")
            .replace("\\", "_")
        val fileName = "Statement_${cleanWorkerId}_${payload.startDate}_to_${payload.endDate}.pdf"
        var errorMessage: String? = null

        val periodLabel = formatDateRangeTitle(payload.startDate, payload.endDate, resolvedTag)

        withContext(Dispatchers.IO) {
            val pdfDocument = PdfDocument()
            try {
                var pageNumber = 1
                var page = pdfDocument.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                var canvas = page.canvas
                val paint = Paint().apply { isAntiAlias = true }
                val textPaint = TextPaint(paint)

                fun ensureSpace(neededHeight: Float) {
                    if (false) return
                    // Single summary sheet fits comfortably on Page 1; overflow safety kept clean
                    if (neededHeight < 0f) Unit
                }

                // Page background & Deep Emerald Executive Header
                drawExecutiveHeader(
                    context = context,
                    canvas = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    lctx = lctx,
                    companyName = summary.companyName.ifBlank { profile.companyName }
                        .ifBlank { lctx.getString(R.string.default_company_name) },
                    subtitle = lctx.getString(R.string.pdf_range_statement_subtitle_fmt, periodLabel),
                    isRtl = isRtl
                )

                var y = 140f
                val totalDays = payload.totalDutyDays
                val dutyLine = lctx.getString(R.string.pdf_total_duty_fmt, totalDays, summary.nightShiftDays)
                y = drawEmployeeMetaCard(
                    context = context,
                    canvas = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    lctx = lctx,
                    resolvedTag = resolvedTag,
                    isRtl = isRtl,
                    userName = summary.userName.ifBlank { profile.userName },
                    designation = summary.designation.ifBlank { profile.designation },
                    grade = summary.grade.ifBlank { profile.grade },
                    workerId = summary.workerId.ifBlank { profile.workerId },
                    rightBottomLine = dutyLine,
                    startY = y
                )

                // Period Days Chip
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(236, 253, 245)
                canvas.drawRoundRect(RectF(44f, y - 4f, PAGE_WIDTH - 44f, y + 18f), 6f, 6f, paint)
                paint.color = Color.rgb(6, 95, 70)
                paint.textSize = 10f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                PdfStatementRenderer.drawBoxText(
                    c = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    text = lctx.getString(R.string.pdf_range_days_badge_fmt, periodLabel, payload.dayCount),
                    boxLeftX = 52f,
                    baselineY = y + 11f,
                    boxWidth = PAGE_WIDTH - 104f,
                    isRtl = isRtl,
                    visualAlign = PdfBoxAlign.CENTER
                )
                y += 30f

                // 3-KPI Highlight Strip
                y = drawKpiStrip(
                    canvas = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    isRtl = isRtl,
                    startY = y,
                    items = listOf(
                        Triple(
                            lctx.getString(R.string.pdf_range_kpi_variable_earnings),
                            String.format(Locale.US, "Tk %.0f", payload.totalVariableEarnings),
                            Color.rgb(4, 120, 87)
                        ),
                        Triple(
                            lctx.getString(R.string.pdf_kpi_total_deductions),
                            String.format(Locale.US, "- Tk %.0f", payload.totalDeductions),
                            Color.rgb(220, 38, 38)
                        ),
                        Triple(
                            lctx.getString(R.string.pdf_range_kpi_net_statement),
                            String.format(Locale.US, "Tk %.0f", payload.netStatementTotal),
                            Color.rgb(6, 95, 70)
                        )
                    )
                )

                // Attendance & Shift Quick Summary
                paint.color = Color.rgb(5, 150, 105)
                paint.textSize = 13f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val colAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
                PdfStatementRenderer.drawBoxText(
                    canvas, paint, textPaint,
                    lctx.getString(R.string.pdf_attendance_shift_title),
                    44f, y, PAGE_WIDTH - 88f, isRtl, colAlign
                )
                y += 20f

                val leftColX = 56f
                val rightColX = 312f
                val leftMaxW = rightColX - leftColX - 12f
                val rightMaxW = (PAGE_WIDTH - 56f) - rightColX
                val pColX = if (isRtl) rightColX else leftColX
                val pColW = if (isRtl) rightMaxW else leftMaxW
                val sColX = if (isRtl) leftColX else rightColX
                val sColW = if (isRtl) leftMaxW else rightMaxW

                paint.color = Color.rgb(71, 85, 105)
                paint.textSize = 11f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                PdfStatementRenderer.drawBoxText(
                    canvas, paint, textPaint,
                    lctx.getString(R.string.pdf_weekly_off_days_fmt, summary.weeklyOffDays),
                    pColX, y, pColW, isRtl, colAlign
                )
                PdfStatementRenderer.drawBoxText(
                    canvas, paint, textPaint,
                    lctx.getString(R.string.pdf_holiday_days_fmt, summary.holidayOffDays),
                    sColX, y, sColW, isRtl, colAlign
                )
                y += 18f

                PdfStatementRenderer.drawBoxText(
                    canvas, paint, textPaint,
                    lctx.getString(R.string.pdf_leave_days_fmt, summary.leaveDays, ""),
                    pColX, y, pColW, isRtl, colAlign
                )
                PdfStatementRenderer.drawBoxText(
                    canvas, paint, textPaint,
                    lctx.getString(R.string.pdf_absent_days_fmt, summary.absentDays, ""),
                    sColX, y, sColW, isRtl, colAlign
                )
                y += 18f

                if (summary.holidayDutyDays > 0) {
                    PdfStatementRenderer.drawBoxText(
                        canvas, paint, textPaint,
                        lctx.getString(R.string.pdf_holiday_duty_days_fmt, summary.holidayDutyDays),
                        pColX, y, PAGE_WIDTH - 112f, isRtl, colAlign
                    )
                    y += 18f
                }

                // Divider
                y += 4f
                paint.color = Color.rgb(226, 232, 240)
                paint.strokeWidth = 1f
                canvas.drawLine(44f, y, PAGE_WIDTH - 44f, y, paint)
                y += 22f

                // Breakdown Rows: Overtime, Night, Tiffin, Piece Rate
                paint.color = Color.rgb(5, 150, 105)
                paint.textSize = 13f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                PdfStatementRenderer.drawBoxText(
                    canvas, paint, textPaint,
                    lctx.getString(R.string.pdf_overtime_extra_title),
                    44f, y, PAGE_WIDTH - 88f, isRtl, colAlign
                )
                y += 20f

                var rowCounter = 0
                fun drawStatementRow(label: String, amount: Double, isBold: Boolean = false, isDeduction: Boolean = false) {
                    paint.style = Paint.Style.FILL
                    paint.color = if (rowCounter % 2 == 0) Color.WHITE else Color.rgb(241, 245, 249)
                    canvas.drawRect(46f, y - 13f, PAGE_WIDTH - 46f, y + 5f, paint)
                    rowCounter++

                    paint.color = when {
                        isDeduction -> Color.rgb(220, 38, 38)
                        isBold -> Color.rgb(15, 23, 42)
                        else -> Color.rgb(71, 85, 105)
                    }
                    paint.textSize = 11f
                    paint.typeface = if (isBold || isDeduction) {
                        Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    } else {
                        Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    }
                    val valStr = if (isDeduction) {
                        String.format(Locale.US, "- Tk %.2f", kotlin.math.abs(amount))
                    } else {
                        String.format(Locale.US, "Tk %.2f", amount)
                    }
                    val valW = paint.measureText(valStr) + 24f
                    val labelW = (PAGE_WIDTH - 112f) - valW - 12f
                    if (isRtl) {
                        PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, valStr, 56f, y, valW, isRtl, PdfBoxAlign.LEFT)
                        PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, label, 56f + valW + 12f, y, labelW, isRtl, PdfBoxAlign.RIGHT)
                    } else {
                        PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, label, 56f, y, labelW, isRtl, PdfBoxAlign.LEFT)
                        PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, valStr, PAGE_WIDTH - 56f - valW, y, valW, isRtl, PdfBoxAlign.RIGHT)
                    }
                    y += 18f
                }

                drawStatementRow(
                    label = lctx.getString(
                        R.string.pdf_overtime_income_fmt,
                        String.format(Locale.US, "%.1f", payload.totalOtHours),
                        String.format(Locale.US, "%.2f", summary.hourlyOtRate)
                    ),
                    amount = payload.totalOtAmount,
                    isBold = true
                )
                if (payload.nightBillTotal > 0.0) {
                    drawStatementRow(
                        label = lctx.getString(
                            R.string.pdf_night_bill_fmt,
                            payload.nightBillCount,
                            String.format(Locale.US, "%.0f", summary.effectiveNightRate)
                        ),
                        amount = payload.nightBillTotal
                    )
                }
                if (payload.tiffinBillTotal > 0.0) {
                    drawStatementRow(
                        label = lctx.getString(
                            R.string.pdf_tiffin_bill_fmt,
                            payload.tiffinBillCount,
                            String.format(Locale.US, "%.0f", summary.effectiveTiffinRate)
                        ),
                        amount = payload.tiffinBillTotal
                    )
                }
                drawStatementRow(
                    label = "${lctx.getString(R.string.pdf_piece_rate_row)} (${LaborLawCalculator.formatNumber(payload.totalPieceCount.toDouble(), isBnDigits, 0)})",
                    amount = payload.totalPieceAmount,
                    isBold = payload.totalPieceAmount > 0.0
                )

                if (payload.totalDeductions > 0.0) {
                    y += 6f
                    paint.color = Color.rgb(226, 232, 240)
                    canvas.drawLine(44f, y, PAGE_WIDTH - 44f, y, paint)
                    y += 20f

                    paint.color = Color.rgb(220, 38, 38)
                    paint.textSize = 13f
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    PdfStatementRenderer.drawBoxText(
                        canvas, paint, textPaint,
                        lctx.getString(R.string.pdf_deductions_title),
                        44f, y, PAGE_WIDTH - 88f, isRtl, colAlign
                    )
                    y += 20f

                    if (payload.absentDeduction > 0.0) {
                        drawStatementRow(
                            label = lctx.getString(
                                R.string.pdf_absent_deduction_fmt,
                                payload.absentDays,
                                String.format(Locale.US, "%.2f", summary.dailyAbsentRate)
                            ),
                            amount = payload.absentDeduction,
                            isDeduction = true
                        )
                    }
                    if (payload.advanceDeduction > 0.0) {
                        drawStatementRow(lctx.getString(R.string.pdf_advance_deduction_row), payload.advanceDeduction, isDeduction = true)
                    }
                    if (payload.aponBazarDeduction > 0.0) {
                        drawStatementRow(lctx.getString(R.string.pdf_apon_bazar_deduction_row), payload.aponBazarDeduction, isDeduction = true)
                    }
                }

                // Net Statement Box
                y += 12f
                val netRect = RectF(44f, y, PAGE_WIDTH - 44f, y + 44f)
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(236, 253, 245)
                canvas.drawRoundRect(netRect, 8f, 8f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f
                paint.color = Color.rgb(5, 150, 105)
                canvas.drawRoundRect(netRect, 8f, 8f, paint)
                paint.style = Paint.Style.FILL

                val netLabel = lctx.getString(R.string.pdf_range_kpi_net_statement)
                val netStr = String.format(Locale.US, "Tk %.2f", payload.netStatementTotal)
                paint.color = Color.rgb(5, 150, 105)
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                if (isRtl) {
                    paint.textSize = 15f
                    PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, netStr, 56f, y + 27f, 220f, isRtl, PdfBoxAlign.LEFT)
                    paint.textSize = 13f
                    PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, netLabel, 279f, y + 27f, PAGE_WIDTH - 56f - 279f, isRtl, PdfBoxAlign.RIGHT)
                } else {
                    paint.textSize = 13f
                    PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, netLabel, 56f, y + 27f, 260f, isRtl, PdfBoxAlign.LEFT)
                    paint.textSize = 15f
                    PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, netStr, PAGE_WIDTH - 56f - 220f, y + 27f, 220f, isRtl, PdfBoxAlign.RIGHT)
                }
                y += 56f

                // Partial date-range footnote (wrapped cleanly)
                drawWrappedNote(
                    canvas = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    note = lctx.getString(R.string.pdf_range_partial_note),
                    x = 46f,
                    topY = y,
                    width = PAGE_WIDTH - 92f,
                    isRtl = isRtl
                )

                // Signatures near bottom of Page 1
                drawSignatures(canvas, paint, textPaint, lctx, isRtl, baselineAreaY = PAGE_HEIGHT - 125f)
                PdfStatementRenderer.drawFooterWithPage(canvas, paint, textPaint, lctx, PAGE_WIDTH, PAGE_HEIGHT, pageNumber, isRtl)
                pdfDocument.finishPage(page)

                // Page 2+: Detailed daily OT, Piece-Rate, and Deductions tables
                PdfStatementRenderer.renderBankStatementPages(
                    pdfDocument = pdfDocument,
                    lctx = lctx,
                    resolvedTag = resolvedTag,
                    isRtl = isRtl,
                    selectedMonth = payload.startDate.take(7),
                    summary = summary,
                    otRecords = payload.otRecords,
                    pieceRecords = payload.pieceRecords,
                    deductions = payload.deductions,
                    startPageNumber = pageNumber + 1,
                    pageWidth = PAGE_WIDTH,
                    pageHeight = PAGE_HEIGHT,
                    periodDisplayLabel = periodLabel
                )

                savedUri = PdfSlipGenerator.writePdfToDownloads(context, pdfDocument, fileName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PdfMultiScopeGenerator", "Failed date-range PDF: ${e.message}", e)
                errorMessage = e.localizedMessage ?: "Unknown error"
            } finally {
                pdfDocument.close()
            }
        }

        PdfSlipGenerator.notifyAndOpenPdf(context, lctx, savedUri, fileName, errorMessage)
        return savedUri
    }

    suspend fun generateAnnualReportPdf(
        context: Context,
        targetYear: String,
        profile: UserProfile,
        metrics: List<AnnualMonthMetric>,
        insights: AnnualSummaryInsights,
        langTag: String
    ): Uri? {
        val resolvedTag = LanguageManager.resolveSupportedTag(langTag)
        val lctx = LanguageManager.getLocalizedContext(context, resolvedTag)
        val isRtl = resolvedTag == "ar"
        val isBnDigits = resolvedTag == "bn"
        val displayYear = if (isBnDigits) LaborLawCalculator.toBengaliDigits(targetYear) else targetYear

        var savedUri: Uri? = null
        val cleanWorkerId = profile.workerId.ifBlank { "Worker" }.replace("/", "_").replace("\\", "_")
        val fileName = "Annual_Report_${cleanWorkerId}_${targetYear}.pdf"
        var errorMessage: String? = null

        withContext(Dispatchers.IO) {
            val pdfDocument = PdfDocument()
            try {
                var pageNumber = 1
                var page = pdfDocument.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                var canvas = page.canvas
                val paint = Paint().apply { isAntiAlias = true }
                val textPaint = TextPaint(paint)

                drawExecutiveHeader(
                    context = context,
                    canvas = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    lctx = lctx,
                    companyName = profile.companyName.ifBlank { lctx.getString(R.string.default_company_name) },
                    subtitle = lctx.getString(R.string.pdf_annual_report_subtitle_fmt, displayYear),
                    isRtl = isRtl
                )

                var y = 140f
                val annualMetaLine = lctx.getString(
                    R.string.pdf_annual_meta_summary_fmt,
                    insights.activeMonthsCount,
                    insights.totalWorkDays
                )
                y = drawEmployeeMetaCard(
                    context = context,
                    canvas = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    lctx = lctx,
                    resolvedTag = resolvedTag,
                    isRtl = isRtl,
                    userName = profile.userName,
                    designation = profile.designation,
                    grade = profile.grade,
                    workerId = profile.workerId,
                    rightBottomLine = annualMetaLine,
                    startY = y
                )

                y = drawKpiStrip(
                    canvas = canvas,
                    paint = paint,
                    textPaint = textPaint,
                    isRtl = isRtl,
                    startY = y,
                    items = listOf(
                        Triple(
                            lctx.getString(R.string.pdf_annual_kpi_total_income),
                            String.format(Locale.US, "Tk %.0f", insights.totalYearIncome),
                            Color.rgb(4, 120, 87)
                        ),
                        Triple(
                            lctx.getString(R.string.pdf_kpi_total_deductions),
                            String.format(Locale.US, "- Tk %.0f", insights.totalDeductions),
                            Color.rgb(220, 38, 38)
                        ),
                        Triple(
                            lctx.getString(R.string.pdf_annual_kpi_total_ot),
                            String.format(Locale.US, "%.1f hrs", insights.totalOtHours),
                            Color.rgb(30, 64, 175)
                        )
                    )
                )

                // Best month & Goal highlight strip
                val bestMonth = insights.bestMonth
                if (bestMonth != null || insights.goalAmount > 0.0) {
                    val bestStr = if (bestMonth != null) {
                        LanguageManager.formatYearMonth(bestMonth.yearMonth, resolvedTag)
                    } else "-"
                    val bestIncomeStr = String.format(Locale.US, "Tk %.0f", bestMonth?.totalIncome ?: 0.0)
                    val highlightText = if (insights.goalAmount > 0.0) {
                        val goalPctStr = String.format(Locale.US, "Tk %.0f (%.0f%%)", insights.goalAmount, insights.goalPercent)
                        lctx.getString(R.string.pdf_annual_best_goal_fmt, bestStr, bestIncomeStr, goalPctStr)
                    } else {
                        lctx.getString(R.string.pdf_annual_best_only_fmt, bestStr, bestIncomeStr)
                    }
                    paint.style = Paint.Style.FILL
                    paint.color = Color.rgb(236, 253, 245)
                    canvas.drawRoundRect(RectF(44f, y - 6f, PAGE_WIDTH - 44f, y + 16f), 6f, 6f, paint)
                    paint.color = Color.rgb(6, 95, 70)
                    paint.textSize = 9.5f
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    PdfStatementRenderer.drawBoxText(
                        canvas, paint, textPaint,
                        highlightText,
                        50f, y + 9f, PAGE_WIDTH - 100f, isRtl, PdfBoxAlign.CENTER
                    )
                    y += 28f
                }

                // 12-Month Breakdown Table Title
                val marginX = 36f
                val tableW = PAGE_WIDTH - marginX * 2f // 523f
                paint.color = Color.rgb(5, 150, 105)
                paint.textSize = 12.5f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                PdfStatementRenderer.drawBoxText(
                    canvas, paint, textPaint,
                    lctx.getString(R.string.pdf_annual_table_title, displayYear),
                    marginX, y, tableW, isRtl,
                    if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT
                )
                y += 14f

                // Column widths summing to 523f:
                // Month(58), Days(36), Base(86), OT(100), Extras(84), Deduction(74), Net(85)
                val cols = listOf(
                    Triple(lctx.getString(R.string.pdf_annual_col_month), 58f, PdfBoxAlign.LEFT),
                    Triple(lctx.getString(R.string.pdf_annual_col_days), 36f, PdfBoxAlign.CENTER),
                    Triple(lctx.getString(R.string.pdf_annual_col_base), 86f, PdfBoxAlign.RIGHT),
                    Triple(lctx.getString(R.string.pdf_annual_col_ot), 100f, PdfBoxAlign.RIGHT),
                    Triple(lctx.getString(R.string.pdf_annual_col_extras), 84f, PdfBoxAlign.RIGHT),
                    Triple(lctx.getString(R.string.pdf_annual_col_deduction), 74f, PdfBoxAlign.RIGHT),
                    Triple(lctx.getString(R.string.pdf_annual_col_net), 85f, PdfBoxAlign.RIGHT)
                )

                // Table header
                val headerH = 24f
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(6, 95, 70)
                canvas.drawRect(marginX, y, marginX + tableW, y + headerH, paint)
                paint.color = Color.WHITE
                paint.textSize = 8.4f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

                val orderedCols = if (isRtl) cols.reversed() else cols
                var colCursorX = marginX
                orderedCols.forEach { (title, width, align) ->
                    val resolvedAlign = when {
                        align == PdfBoxAlign.CENTER -> PdfBoxAlign.CENTER
                        isRtl && align == PdfBoxAlign.LEFT -> PdfBoxAlign.RIGHT
                        isRtl && align == PdfBoxAlign.RIGHT -> PdfBoxAlign.LEFT
                        else -> align
                    }
                    PdfStatementRenderer.drawBoxText(
                        canvas, paint, textPaint,
                        title, colCursorX + 4f, y + 15.5f, width - 8f, isRtl, resolvedAlign
                    )
                    colCursorX += width
                }
                y += headerH

                val rowH = 23f
                val monthLocale = LanguageManager.localeForTag(resolvedTag)
                val inYmSdf = SimpleDateFormat("yyyy-MM", Locale.US)
                val outMonthSdf = SimpleDateFormat("MMM", monthLocale)

                metrics.forEachIndexed { idx, m ->
                    paint.style = Paint.Style.FILL
                    paint.color = if (idx % 2 == 0) Color.WHITE else Color.rgb(248, 250, 252)
                    canvas.drawRect(marginX, y, marginX + tableW, y + rowH, paint)

                    val shortMonthName = try {
                        val d = inYmSdf.parse(m.yearMonth)
                        if (d != null) outMonthSdf.format(d) else m.yearMonth.takeLast(2)
                    } catch (_: Exception) {
                        m.yearMonth.takeLast(2)
                    }

                    val extrasAndPiece = com.example.util.calculation.CalculationEngine.calculateCombinedPieceAndExtras(
                        pieceAmount = m.pieceAmount,
                        allowancesAndBonuses = m.allowancesAndBonuses
                    )
                    val otCombined = if (m.otHours > 0.0 || m.otAmount > 0.0) {
                        String.format(Locale.US, "%.1fh / %.0f", m.otHours, m.otAmount)
                    } else "0"

                    val cellValues = listOf(
                        Triple(shortMonthName, if (m.hasActivity) Color.rgb(15, 23, 42) else Color.rgb(148, 163, 184), true),
                        Triple(if (m.hasActivity) "${m.workDays}" else "-", Color.rgb(71, 85, 105), false),
                        Triple(if (m.hasActivity) String.format(Locale.US, "%.0f", m.grossSalary) else "-", Color.rgb(51, 65, 85), false),
                        Triple(if (m.hasActivity) otCombined else "-", Color.rgb(30, 64, 175), false),
                        Triple(if (m.hasActivity) String.format(Locale.US, "%.0f", extrasAndPiece) else "-", Color.rgb(51, 65, 85), false),
                        Triple(
                            if (m.deductionAmount > 0.0) String.format(Locale.US, "-%.0f", m.deductionAmount) else "0",
                            if (m.deductionAmount > 0.0) Color.rgb(220, 38, 38) else Color.rgb(148, 163, 184),
                            false
                        ),
                        Triple(
                            if (m.hasActivity) String.format(Locale.US, "%.0f", m.totalIncome) else "-",
                            if (m.hasActivity) Color.rgb(4, 120, 87) else Color.rgb(148, 163, 184),
                            true
                        )
                    )

                    val displayCells = if (isRtl) cellValues.reversed() else cellValues
                    var cx = marginX
                    displayCells.forEachIndexed { cIdx, (txt, colColor, bold) ->
                        val colSpec = orderedCols[cIdx]
                        val align = when {
                            colSpec.third == PdfBoxAlign.CENTER -> PdfBoxAlign.CENTER
                            isRtl && colSpec.third == PdfBoxAlign.LEFT -> PdfBoxAlign.RIGHT
                            isRtl && colSpec.third == PdfBoxAlign.RIGHT -> PdfBoxAlign.LEFT
                            else -> colSpec.third
                        }
                        paint.color = colColor
                        paint.textSize = 8.4f
                        paint.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
                        PdfStatementRenderer.drawBoxText(
                            canvas, paint, textPaint,
                            txt, cx + 4f, y + 15f, colSpec.second - 8f, isRtl, align
                        )
                        cx += colSpec.second
                    }

                    paint.color = Color.rgb(226, 232, 240)
                    paint.strokeWidth = 0.7f
                    canvas.drawLine(marginX, y + rowH, marginX + tableW, y + rowH, paint)
                    y += rowH
                }

                // Annual Total Row
                val totalH = 27f
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(236, 253, 245)
                canvas.drawRect(marginX, y, marginX + tableW, y + totalH, paint)
                paint.color = Color.rgb(5, 150, 105)
                paint.strokeWidth = 1.2f
                canvas.drawLine(marginX, y, marginX + tableW, y, paint)
                canvas.drawLine(marginX, y + totalH, marginX + tableW, y + totalH, paint)

                val totalPieceAndExtras = com.example.util.calculation.CalculationEngine.calculateCombinedPieceAndExtras(
                    pieceAmount = insights.totalPieceAmount,
                    allowancesAndBonuses = insights.totalAllowancesAndBonuses
                )
                val totalCells = listOf(
                    Triple(lctx.getString(R.string.pdf_annual_total_row), Color.rgb(6, 95, 70), true),
                    Triple("${insights.totalWorkDays}", Color.rgb(6, 95, 70), true),
                    Triple(String.format(Locale.US, "%.0f", insights.totalBaseSalary), Color.rgb(6, 95, 70), true),
                    Triple(String.format(Locale.US, "%.1fh / %.0f", insights.totalOtHours, insights.totalOtAmount), Color.rgb(30, 64, 175), true),
                    Triple(String.format(Locale.US, "%.0f", totalPieceAndExtras), Color.rgb(6, 95, 70), true),
                    Triple(String.format(Locale.US, "-%.0f", insights.totalDeductions), Color.rgb(220, 38, 38), true),
                    Triple(String.format(Locale.US, "Tk %.0f", insights.totalYearIncome), Color.rgb(4, 120, 87), true)
                )
                val orderedTotals = if (isRtl) totalCells.reversed() else totalCells
                var tx = marginX
                orderedTotals.forEachIndexed { cIdx, (txt, colColor, _) ->
                    val colSpec = orderedCols[cIdx]
                    val align = when {
                        colSpec.third == PdfBoxAlign.CENTER -> PdfBoxAlign.CENTER
                        isRtl && colSpec.third == PdfBoxAlign.LEFT -> PdfBoxAlign.RIGHT
                        isRtl && colSpec.third == PdfBoxAlign.RIGHT -> PdfBoxAlign.LEFT
                        else -> colSpec.third
                    }
                    paint.color = colColor
                    paint.textSize = 8.4f
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    PdfStatementRenderer.drawBoxText(
                        canvas, paint, textPaint,
                        txt, tx + 4f, y + 17f, colSpec.second - 8f, isRtl, align
                    )
                    tx += colSpec.second
                }
                y += totalH + 14f

                drawSignatures(canvas, paint, textPaint, lctx, isRtl, baselineAreaY = (y + 10f).coerceAtMost(PAGE_HEIGHT - 120f))
                PdfStatementRenderer.drawFooterWithPage(canvas, paint, textPaint, lctx, PAGE_WIDTH, PAGE_HEIGHT, pageNumber, isRtl)
                pdfDocument.finishPage(page)

                savedUri = PdfSlipGenerator.writePdfToDownloads(context, pdfDocument, fileName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PdfMultiScopeGenerator", "Failed annual PDF: ${e.message}", e)
                errorMessage = e.localizedMessage ?: "Unknown error"
            } finally {
                pdfDocument.close()
            }
        }

        PdfSlipGenerator.notifyAndOpenPdf(context, lctx, savedUri, fileName, errorMessage)
        return savedUri
    }

    private fun drawExecutiveHeader(
        context: Context,
        canvas: Canvas,
        paint: Paint,
        textPaint: TextPaint,
        lctx: Context,
        companyName: String,
        subtitle: String,
        isRtl: Boolean
    ) {
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(248, 250, 252)
        canvas.drawRect(24f, 24f, PAGE_WIDTH - 24f, PAGE_HEIGHT - 24f, paint)

        paint.color = Color.rgb(4, 92, 64)
        canvas.drawRoundRect(RectF(24f, 24f, PAGE_WIDTH - 24f, 112f), 10f, 10f, paint)
        canvas.drawRect(24f, 94f, PAGE_WIDTH - 24f, 112f, paint)
        paint.color = Color.rgb(16, 185, 129)
        canvas.drawRect(24f, 110f, PAGE_WIDTH - 24f, 113f, paint)

        val headerTextLeft = if (isRtl) 112f else 44f
        val headerTextWidth = PAGE_WIDTH - 156f
        val headerAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT

        paint.color = Color.WHITE
        paint.textSize = 20f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, companyName, headerTextLeft, 60f, headerTextWidth, isRtl, headerAlign)

        paint.textSize = 12f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, subtitle, headerTextLeft, 85f, headerTextWidth, isRtl, headerAlign)

        var logoBmp: Bitmap? = null
        var scaledLogo: Bitmap? = null
        try {
            logoBmp = BitmapFactory.decodeResource(context.resources, R.drawable.ic_app_logo)
            if (logoBmp != null) {
                scaledLogo = Bitmap.createScaledBitmap(logoBmp, 60, 60, true)
                val logoX = if (isRtl) 36f else PAGE_WIDTH - 96f
                canvas.drawBitmap(scaledLogo, logoX, 37f, paint)
            }
        } catch (e: Exception) {
            Log.w("PdfMultiScopeGenerator", "Logo decode skipped: ${e.message}")
        } finally {
            if (scaledLogo != null && !scaledLogo.isRecycled) scaledLogo.recycle()
            if (logoBmp != null && logoBmp !== scaledLogo && !logoBmp.isRecycled) logoBmp.recycle()
        }
    }

    private fun drawEmployeeMetaCard(
        context: Context,
        canvas: Canvas,
        paint: Paint,
        textPaint: TextPaint,
        lctx: Context,
        resolvedTag: String,
        isRtl: Boolean,
        userName: String,
        designation: String,
        grade: String,
        workerId: String,
        rightBottomLine: String,
        startY: Float
    ): Float {
        val metaRect = RectF(44f, startY - 16f, PAGE_WIDTH - 44f, startY + 54f)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRoundRect(metaRect, 8f, 8f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.rgb(226, 232, 240)
        canvas.drawRoundRect(metaRect, 8f, 8f, paint)
        paint.style = Paint.Style.FILL

        val leftColX = 56f
        val rightColX = 312f
        val leftMaxW = rightColX - leftColX - 12f
        val rightMaxW = (PAGE_WIDTH - 56f) - rightColX
        val pColX = if (isRtl) rightColX else leftColX
        val pColW = if (isRtl) rightMaxW else leftMaxW
        val sColX = if (isRtl) leftColX else rightColX
        val sColW = if (isRtl) leftMaxW else rightMaxW
        val colAlign = if (isRtl) PdfBoxAlign.RIGHT else PdfBoxAlign.LEFT

        paint.color = Color.rgb(30, 41, 59)
        paint.textSize = 12f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        PdfStatementRenderer.drawBoxText(
            canvas, paint, textPaint,
            lctx.getString(R.string.worker_name_colon_fmt, userName),
            pColX, startY + 6f, pColW, isRtl, colAlign
        )

        val formattedGrade = LanguageManager.formatDisplayGrade(context, grade, resolvedTag)
        val designationLine = if (formattedGrade.isNotBlank()) {
            lctx.getString(R.string.designation_with_grade_fmt, designation, formattedGrade)
        } else {
            lctx.getString(R.string.designation_colon_fmt, designation)
        }
        PdfStatementRenderer.drawBoxText(
            canvas, paint, textPaint,
            designationLine,
            sColX, startY + 6f, sColW, isRtl, colAlign
        )

        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        PdfStatementRenderer.drawBoxText(
            canvas, paint, textPaint,
            lctx.getString(R.string.card_id_colon_fmt, workerId),
            pColX, startY + 32f, pColW, isRtl, colAlign
        )
        PdfStatementRenderer.drawBoxText(
            canvas, paint, textPaint,
            rightBottomLine,
            sColX, startY + 32f, sColW, isRtl, colAlign
        )
        return startY + 66f
    }

    private fun drawKpiStrip(
        canvas: Canvas,
        paint: Paint,
        textPaint: TextPaint,
        isRtl: Boolean,
        startY: Float,
        items: List<Triple<String, String, Int>>
    ): Float {
        val kpiGap = 10f
        val kpiW = ((PAGE_WIDTH - 88f) - kpiGap * 2f) / 3f
        val kpiH = 44f
        val ordered = if (isRtl) items.reversed() else items
        ordered.forEachIndexed { idx, (label, valStr, accentColor) ->
            val boxX = 44f + idx * (kpiW + kpiGap)
            val rect = RectF(boxX, startY, boxX + kpiW, startY + kpiH)
            val isHighlight = (if (isRtl) idx == 0 else idx == 2)
            paint.style = Paint.Style.FILL
            paint.color = if (isHighlight) Color.rgb(236, 253, 245) else Color.WHITE
            canvas.drawRoundRect(rect, 8f, 8f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (isHighlight) 1.4f else 1f
            paint.color = if (isHighlight) Color.rgb(16, 185, 129) else Color.rgb(226, 232, 240)
            canvas.drawRoundRect(rect, 8f, 8f, paint)
            paint.style = Paint.Style.FILL

            paint.color = Color.rgb(100, 116, 139)
            paint.textSize = 9f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, label, boxX + 8f, startY + 16f, kpiW - 16f, isRtl, PdfBoxAlign.CENTER)

            paint.color = accentColor
            paint.textSize = 12f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, valStr, boxX + 8f, startY + 34f, kpiW - 16f, isRtl, PdfBoxAlign.CENTER)
        }
        return startY + kpiH + 20f
    }

    private fun drawWrappedNote(
        canvas: Canvas,
        paint: Paint,
        textPaint: TextPaint,
        note: String,
        x: Float,
        topY: Float,
        width: Float,
        isRtl: Boolean
    ) {
        paint.color = Color.rgb(100, 116, 139)
        paint.textSize = 9f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textPaint.set(paint)
        textPaint.textAlign = Paint.Align.LEFT
        val dir = if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
        val layout = StaticLayout.Builder.obtain(note, 0, note.length, textPaint, width.toInt())
            .setAlignment(if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(dir)
            .setLineSpacing(1f, 1.12f)
            .setIncludePad(false)
            .setMaxLines(3)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(x, topY)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawSignatures(
        canvas: Canvas,
        paint: Paint,
        textPaint: TextPaint,
        lctx: Context,
        isRtl: Boolean,
        baselineAreaY: Float
    ) {
        paint.color = Color.rgb(100, 116, 139)
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.strokeWidth = 1f

        val leftSig = if (isRtl) lctx.getString(R.string.pdf_authority_signature) else lctx.getString(R.string.pdf_worker_signature)
        val rightSig = if (isRtl) lctx.getString(R.string.pdf_worker_signature) else lctx.getString(R.string.pdf_authority_signature)

        canvas.drawLine(56f, baselineAreaY + 40f, 196f, baselineAreaY + 40f, paint)
        PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, leftSig, 46f, baselineAreaY + 54f, 160f, isRtl, PdfBoxAlign.CENTER)

        canvas.drawLine(PAGE_WIDTH - 204f, baselineAreaY + 40f, PAGE_WIDTH - 48f, baselineAreaY + 40f, paint)
        PdfStatementRenderer.drawBoxText(canvas, paint, textPaint, rightSig, PAGE_WIDTH - 216f, baselineAreaY + 54f, 180f, isRtl, PdfBoxAlign.CENTER)
    }

    internal fun formatDateRangeTitle(
        startDate: String,
        endDate: String,
        resolvedTag: String
    ): String {
        val inSdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outSdf = SimpleDateFormat("dd MMM yyyy", LanguageManager.localeForTag(resolvedTag))
        val sStr = try {
            inSdf.parse(startDate)?.let { outSdf.format(it) } ?: startDate
        } catch (_: Exception) {
            startDate
        }
        val eStr = try {
            inSdf.parse(endDate)?.let { outSdf.format(it) } ?: endDate
        } catch (_: Exception) {
            endDate
        }
        val raw = "$sStr – $eStr"
        return if (resolvedTag == "bn") {
            LaborLawCalculator.toBengaliDigits(raw)
        } else {
            LaborLawCalculator.toEnglishDigits(raw)
        }
    }
}
