package com.example.util

import androidx.annotation.StringRes
import com.example.R
import kotlin.math.abs

enum class InfoHubWorkspace {
    HUB,
    CALCULATOR,
    GRADES,
    LABOR_LAW,
    SLIP_AND_SERVICE
}

enum class HelplineCategory {
    LABOR,
    LEGAL
}

data class WorkerHelpline(
    val id: String,
    val dialNumber: String,
    val category: HelplineCategory,
    @StringRes val titleRes: Int,
    @StringRes val departmentRes: Int,
    @StringRes val descriptionRes: Int,
    val isTollFree: Boolean,
    val is24x7: Boolean
)

data class RmgGradeInfo(
    val gradeNumber: Int,
    @StringRes val titleRes: Int,
    @StringRes val rolesRes: Int,
    val basicSalary: Double,
    val houseRent: Double,
    val medicalAllowance: Double,
    val conveyanceAllowance: Double,
    val foodAllowance: Double,
    val grossSalary: Double,
    val otHourlyRate: Double
)

data class LaborLawTopic(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val sectionRefRes: Int,
    @StringRes val summaryRes: Int,
    @StringRes val pointsRes: List<Int>
)

enum class SeparationType {
    RESIGNATION,
    TERMINATION
}

enum class PaySlipMatchStatus {
    EMPTY,
    MATCH,
    UNDERPAID,
    OVERPAID
}

data class PaySlipComparisonResult(
    val expectedHourlyOtRate: Double,
    val expectedOtAmount: Double,
    val expectedGross: Double,
    val expectedNetPayable: Double,
    val paidNetAmount: Double,
    val differenceAmount: Double,
    val otDifferenceAmount: Double,
    val status: PaySlipMatchStatus
)

data class ServiceBenefitResult(
    val dailyBasicRate: Double,
    val dailyGrossRate: Double,
    val benefitDaysPerYear: Int,
    val serviceBenefitAmount: Double,
    val earnedLeaveEncashment: Double,
    val totalEstimatedReceivable: Double,
    val noticePeriodDays: Int
)

object RmgInfoCatalog {

    // Focused strictly on Bangladesh RMG / Factory Labor Rights & Legal Aid
    val helplines: List<WorkerHelpline> = listOf(
        WorkerHelpline(
            id = "dife_16357",
            dialNumber = "16357",
            category = HelplineCategory.LABOR,
            titleRes = R.string.helpline_dife_title,
            departmentRes = R.string.helpline_dife_dept,
            descriptionRes = R.string.helpline_dife_desc,
            isTollFree = true,
            is24x7 = true
        ),
        WorkerHelpline(
            id = "nlaso_16430",
            dialNumber = "16430",
            category = HelplineCategory.LEGAL,
            titleRes = R.string.helpline_legal_title,
            departmentRes = R.string.helpline_legal_dept,
            descriptionRes = R.string.helpline_legal_desc,
            isTollFree = true,
            is24x7 = false
        )
    )

    val rmgGrades: List<RmgGradeInfo> = listOf(
        createGrade(1, R.string.rmg_grade_1_title, R.string.rmg_grade_1_roles, 12180.0),
        createGrade(2, R.string.rmg_grade_2_title, R.string.rmg_grade_2_roles, 11180.0),
        createGrade(3, R.string.rmg_grade_3_title, R.string.rmg_grade_3_roles, 10648.0),
        createGrade(4, R.string.rmg_grade_4_title, R.string.rmg_grade_4_roles, 9180.0),
        createGrade(0, R.string.rmg_grade_apprentice_title, R.string.rmg_grade_apprentice_roles, 6850.0)
    )

    private fun createGrade(
        number: Int,
        @StringRes titleRes: Int,
        @StringRes rolesRes: Int,
        basic: Double
    ): RmgGradeInfo {
        val calc = com.example.util.calculation.CalculationEngine.calculateAutoAllowances(basic)
        return RmgGradeInfo(
            gradeNumber = number,
            titleRes = titleRes,
            rolesRes = rolesRes,
            basicSalary = calc.basicSalary,
            houseRent = calc.houseRent,
            medicalAllowance = calc.medicalAllowance,
            conveyanceAllowance = calc.conveyanceAllowance,
            foodAllowance = calc.foodAllowance,
            grossSalary = calc.grossSalary,
            otHourlyRate = calc.otHourlyRate
        )
    }

    val laborLawTopics: List<LaborLawTopic> = listOf(
        LaborLawTopic(
            id = "ot_hours",
            titleRes = R.string.law_topic_ot_title,
            sectionRefRes = R.string.law_topic_ot_ref,
            summaryRes = R.string.law_topic_ot_summary,
            pointsRes = listOf(
                R.string.law_topic_ot_p1,
                R.string.law_topic_ot_p2,
                R.string.law_topic_ot_p3
            )
        ),
        LaborLawTopic(
            id = "leaves",
            titleRes = R.string.law_topic_leave_title,
            sectionRefRes = R.string.law_topic_leave_ref,
            summaryRes = R.string.law_topic_leave_summary,
            pointsRes = listOf(
                R.string.law_topic_leave_p1,
                R.string.law_topic_leave_p2,
                R.string.law_topic_leave_p3,
                R.string.law_topic_leave_p4
            )
        ),
        LaborLawTopic(
            id = "maternity",
            titleRes = R.string.law_topic_maternity_title,
            sectionRefRes = R.string.law_topic_maternity_ref,
            summaryRes = R.string.law_topic_maternity_summary,
            pointsRes = listOf(
                R.string.law_topic_maternity_p1,
                R.string.law_topic_maternity_p2,
                R.string.law_topic_maternity_p3
            )
        ),
        LaborLawTopic(
            id = "bonus",
            titleRes = R.string.law_topic_bonus_title,
            sectionRefRes = R.string.law_topic_bonus_ref,
            summaryRes = R.string.law_topic_bonus_summary,
            pointsRes = listOf(
                R.string.law_topic_bonus_p1,
                R.string.law_topic_bonus_p2,
                R.string.law_topic_bonus_p3
            )
        ),
        LaborLawTopic(
            id = "notice_separation",
            titleRes = R.string.law_topic_notice_title,
            sectionRefRes = R.string.law_topic_notice_ref,
            summaryRes = R.string.law_topic_notice_summary,
            pointsRes = listOf(
                R.string.law_topic_notice_p1,
                R.string.law_topic_notice_p2,
                R.string.law_topic_notice_p3
            )
        )
    )
}

object InfoHubCalculator {

    fun comparePaySlip(
        basicSalary: Double,
        grossSalary: Double,
        otHours: Double,
        bonusAmount: Double,
        deductionsAmount: Double,
        paidOtAmount: Double,
        paidNetSalary: Double,
        customOtRate: Double? = null
    ): PaySlipComparisonResult = com.example.util.calculation.CalculationEngine.comparePaySlip(
        basicSalary = basicSalary,
        grossSalary = grossSalary,
        otHours = otHours,
        bonusAmount = bonusAmount,
        deductionsAmount = deductionsAmount,
        paidOtAmount = paidOtAmount,
        paidNetSalary = paidNetSalary,
        customOtRate = customOtRate
    )

    fun calculateServiceBenefit(
        basicSalary: Double,
        grossSalary: Double,
        completedYears: Int,
        earnedLeaveDays: Double,
        separationType: SeparationType
    ): ServiceBenefitResult = com.example.util.calculation.CalculationEngine.calculateServiceBenefit(
        basicSalary = basicSalary,
        grossSalary = grossSalary,
        completedYears = completedYears,
        earnedLeaveDays = earnedLeaveDays,
        separationType = separationType
    )

    fun matchesLaborLawSearch(
        searchableChunks: List<String>,
        query: String
    ): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        val normalizedQuery = LaborLawCalculator.toEnglishDigits(trimmed).lowercase()
        return searchableChunks.any { chunk ->
            val normalizedChunk = LaborLawCalculator.toEnglishDigits(chunk).lowercase()
            normalizedChunk.contains(normalizedQuery)
        }
    }
}

object InfoHubShareFormatter {

    fun formatQuickOtSummary(
        isBengali: Boolean,
        basicSalary: Double,
        grossSalary: Double,
        otHours: Double,
        otRate: Double,
        otTotal: Double,
        grandTotal: Double
    ): String {
        val hrsText = LaborLawCalculator.formatEditableNumber(otHours).let {
            if (isBengali) LaborLawCalculator.toBengaliDigits(it) else it
        }
        return if (isBengali) {
            buildString {
                appendLine("কুইক ওটি ও মজুরি হিসাব")
                appendLine("--------------------")
                appendLine("মূল বেতন (বেসিক): ${LaborLawCalculator.formatCurrency(basicSalary, true)}")
                appendLine("মোট গ্রস বেতন: ${LaborLawCalculator.formatCurrency(grossSalary, true)}")
                appendLine("ওটি রেট/ঘণ্টা: ${LaborLawCalculator.formatCurrency(otRate, true)}")
                appendLine("ওটি সময়: $hrsText ঘণ্টা")
                appendLine("মোট ওটি আয়: ${LaborLawCalculator.formatCurrency(otTotal, true)}")
                append("গ্রস + ওটি মোট: ${LaborLawCalculator.formatCurrency(grandTotal, true)}")
            }
        } else {
            buildString {
                appendLine("Quick OT & Wage Summary")
                appendLine("--------------------")
                appendLine("Basic Salary: ${LaborLawCalculator.formatCurrency(basicSalary, false)}")
                appendLine("Gross Salary: ${LaborLawCalculator.formatCurrency(grossSalary, false)}")
                appendLine("Legal OT Rate/hr: ${LaborLawCalculator.formatCurrency(otRate, false)}")
                appendLine("OT Hours: ${hrsText}h")
                appendLine("Total OT Earnings: ${LaborLawCalculator.formatCurrency(otTotal, false)}")
                append("Gross + OT Total: ${LaborLawCalculator.formatCurrency(grandTotal, false)}")
            }
        }
    }

    fun formatPaySlipSummary(
        isBengali: Boolean,
        basicSalary: Double,
        otHours: Double,
        comparison: PaySlipComparisonResult
    ): String {
        val hrsText = LaborLawCalculator.formatEditableNumber(otHours).let {
            if (isBengali) LaborLawCalculator.toBengaliDigits(it) else it
        }
        val statusLine = when (comparison.status) {
            PaySlipMatchStatus.MATCH -> if (isBengali) "অবস্থা: হিসাব সঠিক আছে" else "Status: Matches Expected Amount"
            PaySlipMatchStatus.UNDERPAID -> {
                val diff = LaborLawCalculator.formatCurrency(abs(comparison.differenceAmount), isBengali)
                if (isBengali) "অবস্থা: প্রাপ্যের চেয়ে $diff কম দেওয়া হয়েছে" else "Status: Short by $diff vs Expected"
            }
            PaySlipMatchStatus.OVERPAID -> {
                val diff = LaborLawCalculator.formatCurrency(abs(comparison.differenceAmount), isBengali)
                if (isBengali) "অবস্থা: প্রাপ্যের চেয়ে $diff বেশি হয়েছে" else "Status: Higher by $diff vs Expected"
            }
            PaySlipMatchStatus.EMPTY -> if (isBengali) "অবস্থা: তুলনামূলক তথ্য অসম্পূর্ণ" else "Status: Pending Paid Amount"
        }
        return if (isBengali) {
            buildString {
                appendLine("বেতন-স্লিপ যাচাই সারাংশ")
                appendLine("--------------------")
                appendLine("মূল বেতন: ${LaborLawCalculator.formatCurrency(basicSalary, true)}")
                appendLine("মোট ওটি: $hrsText ঘণ্টা")
                appendLine("প্রাপ্য ওটি: ${LaborLawCalculator.formatCurrency(comparison.expectedOtAmount, true)}")
                appendLine("প্রাপ্য নিট বেতন: ${LaborLawCalculator.formatCurrency(comparison.expectedNetPayable, true)}")
                if (comparison.paidNetAmount > 0.0) {
                    appendLine("কারখানা প্রদত্ত নিট: ${LaborLawCalculator.formatCurrency(comparison.paidNetAmount, true)}")
                }
                append(statusLine)
            }
        } else {
            buildString {
                appendLine("Pay Slip Audit Summary")
                appendLine("--------------------")
                appendLine("Basic Salary: ${LaborLawCalculator.formatCurrency(basicSalary, false)}")
                appendLine("OT Hours: ${hrsText}h")
                appendLine("Expected Legal OT: ${LaborLawCalculator.formatCurrency(comparison.expectedOtAmount, false)}")
                appendLine("Expected Net Payable: ${LaborLawCalculator.formatCurrency(comparison.expectedNetPayable, false)}")
                if (comparison.paidNetAmount > 0.0) {
                    appendLine("Factory Paid Net: ${LaborLawCalculator.formatCurrency(comparison.paidNetAmount, false)}")
                }
                append(statusLine)
            }
        }
    }
}
