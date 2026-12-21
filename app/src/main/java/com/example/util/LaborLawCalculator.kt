package com.example.util

import com.example.data.model.UserProfile
import com.example.util.calculation.CalculationEngine
import com.example.util.calculation.WagePolicy
import java.text.DecimalFormat
import java.util.Locale

/**
 * Backward-compatible facade preserving formatting/parsing helpers and delegating
 * ALL financial formulas directly to [CalculationEngine] (SSOT).
 */
object LaborLawCalculator {

    const val STANDARD_MONTHLY_HOURS = WagePolicy.STANDARD_MONTHLY_HOURS
    const val HOUSE_RENT_RATE = WagePolicy.HOUSE_RENT_RATE
    const val STANDARD_MEDICAL_ALLOWANCE = WagePolicy.STANDARD_MEDICAL_ALLOWANCE
    const val STANDARD_CONVEYANCE_ALLOWANCE = WagePolicy.STANDARD_CONVEYANCE_ALLOWANCE
    const val STANDARD_FOOD_ALLOWANCE = WagePolicy.STANDARD_FOOD_ALLOWANCE
    const val STANDARD_FIXED_ALLOWANCES = WagePolicy.STANDARD_FIXED_ALLOWANCES

    fun getHourlyOtRate(profile: UserProfile): Double =
        CalculationEngine.getHourlyOtRate(profile)

    fun calculateAutoAllowances(basicSalary: Double): AutoAllowanceResult =
        CalculationEngine.calculateAutoAllowances(basicSalary)

    fun calculateFromGrossSalary(grossSalary: Double): AutoAllowanceResult =
        CalculationEngine.calculateFromGrossSalary(grossSalary)

    fun calculateOtAmount(hours: Double, hourlyRate: Double): Double =
        CalculationEngine.calculateOtAmount(hours, hourlyRate)

    /**
     * Format number to Bengali or English string with currency symbol
     */
    fun formatCurrency(amount: Double, isBengali: Boolean = true): String {
        val df = DecimalFormat("#,##0.00", java.text.DecimalFormatSymbols(Locale.US))
        val formatted = df.format(amount)
        val withSymbol = "৳ $formatted"
        return if (isBengali) toBengaliDigits(withSymbol) else withSymbol
    }

    fun formatNumber(number: Double, isBengali: Boolean = true, decimalPlaces: Int = 1): String {
        val pattern = if (decimalPlaces == 0) "#,##0" else "#,##0.${"#".repeat(decimalPlaces)}"
        val df = DecimalFormat(pattern, java.text.DecimalFormatSymbols(Locale.US))
        val formatted = df.format(number)
        return if (isBengali) toBengaliDigits(formatted) else formatted
    }

    fun toBengaliDigits(input: String): String {
        val banglaDigits = mapOf(
            '0' to '০', '1' to '১', '2' to '২', '3' to '৩', '4' to '৪',
            '5' to '৫', '6' to '৬', '7' to '৭', '8' to '৮', '9' to '৯'
        )
        val sb = StringBuilder()
        for (ch in input) {
            sb.append(banglaDigits[ch] ?: ch)
        }
        return sb.toString()
    }

    /**
     * Convert localized numerals (Bengali ০-৯, Arabic-Indic ٠-٩ / ۰-۹, Devanagari ०-९) to English ASCII digits (0-9)
     */
    fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '০'..'৯' -> sb.append(('0'.code + (ch.code - '০'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '०'..'९' -> sb.append(('0'.code + (ch.code - '०'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Safely parse Double from either English or Bengali numeral inputs
     */
    fun parseLocalizedDouble(input: String?, default: Double = 0.0): Double {
        if (input.isNullOrBlank()) return default
        val normalized = toEnglishDigits(input).replace(",", "").trim()
        return normalized.toDoubleOrNull() ?: default
    }

    fun parseLocalizedDoubleOrNull(input: String?): Double? {
        if (input.isNullOrBlank()) return null
        val normalized = toEnglishDigits(input).replace(",", "").trim()
        return normalized.toDoubleOrNull()
    }

    /**
     * Safely parse Int from either English or Bengali numeral inputs
     */
    fun parseLocalizedInt(input: String?, default: Int = 0): Int {
        if (input.isNullOrBlank()) return default
        val normalized = toEnglishDigits(input).replace(",", "").trim()
        return normalized.toIntOrNull() ?: default
    }

    fun parseLocalizedIntOrNull(input: String?): Int? {
        if (input.isNullOrBlank()) return null
        val normalized = toEnglishDigits(input).replace(",", "").trim()
        return normalized.toIntOrNull()
    }

    /**
     * Format a positive number cleanly for editable text fields without trailing .0;
     * returns empty string when value is zero or negative so users never have to erase "0" or "0.0".
     */
    fun formatEditableNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite() || value <= 1e-9) return ""
        val df = DecimalFormat("0.##", java.text.DecimalFormatSymbols(Locale.US))
        val formatted = df.format(value)
        return if (formatted == "0") "" else formatted
    }

    /**
     * Filter numeric text input (supporting English 0-9 and Bengali ০-৯ digits)
     * and collapse redundant leading zeros (e.g. "05" -> "5", "00" -> "0") while preserving "0.5".
     */
    fun normalizeNumericInput(input: String, allowDecimal: Boolean = true): String {
        val sb = StringBuilder()
        var hasDot = false
        for (ch in input) {
            when {
                ch in '0'..'9' || ch in '০'..'৯' -> sb.append(ch)
                allowDecimal && ch == '.' && !hasDot -> {
                    sb.append(ch)
                    hasDot = true
                }
            }
        }
        var cleaned = sb.toString()
        while (cleaned.length > 1 && (cleaned[0] == '0' || cleaned[0] == '০')) {
            val second = cleaned[1]
            if (second == '0' || second == '০' || second in '1'..'9' || second in '১'..'৯') {
                cleaned = cleaned.substring(1)
            } else {
                break
            }
        }
        return cleaned
    }
}

data class AutoAllowanceResult(
    val basicSalary: Double,
    val houseRent: Double,
    val medicalAllowance: Double,
    val conveyanceAllowance: Double,
    val foodAllowance: Double,
    val grossSalary: Double,
    val otHourlyRate: Double
)
