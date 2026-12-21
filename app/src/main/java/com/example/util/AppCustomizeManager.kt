package com.example.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OtEntryInputMode {
    QUICK_HOURS,
    PUNCH_TIME
}

object AppCustomizeManager {

    private const val PREFS_NAME = "app_customize_prefs"
    private const val KEY_OT_DISPLAY_MODE = "ot_list_display_mode"
    private const val KEY_OT_ENTRY_INPUT_MODE = "ot_entry_input_mode"
    private const val KEY_SHOW_PAYDAY_COUNTDOWN = "show_payday_countdown"
    private const val KEY_SHOW_LEAVE_BALANCE_CARD = "show_leave_balance_card"
    private const val KEY_SHOW_PERSONAL_EXPENSE_CARD = "show_personal_expense_card"
    private const val KEY_SHOW_BD_HOLIDAY_HIGHLIGHTS = "show_bd_holiday_highlights"
    private const val KEY_PAYDAY_DISPLAY_MODE = "payday_display_mode"

    private val _otDisplayModeFlow = MutableStateFlow(OtListDisplayMode.LIST)
    val otDisplayModeFlow: StateFlow<OtListDisplayMode> = _otDisplayModeFlow.asStateFlow()

    private val _otEntryInputModeFlow = MutableStateFlow(OtEntryInputMode.QUICK_HOURS)
    val otEntryInputModeFlow: StateFlow<OtEntryInputMode> = _otEntryInputModeFlow.asStateFlow()

    private val _showPaydayCountdownFlow = MutableStateFlow(true)
    val showPaydayCountdownFlow: StateFlow<Boolean> = _showPaydayCountdownFlow.asStateFlow()

    private val _showLeaveBalanceCardFlow = MutableStateFlow(true)
    val showLeaveBalanceCardFlow: StateFlow<Boolean> = _showLeaveBalanceCardFlow.asStateFlow()

    private val _showPersonalExpenseCardFlow = MutableStateFlow(true)
    val showPersonalExpenseCardFlow: StateFlow<Boolean> = _showPersonalExpenseCardFlow.asStateFlow()

    private val _showBdHolidayHighlightsFlow = MutableStateFlow(true)
    val showBdHolidayHighlightsFlow: StateFlow<Boolean> = _showBdHolidayHighlightsFlow.asStateFlow()

    private val _paydayDisplayModeFlow = MutableStateFlow(PaydayDisplayMode.PAYDAY_WINDOW_ONLY)
    val paydayDisplayModeFlow: StateFlow<PaydayDisplayMode> = _paydayDisplayModeFlow.asStateFlow()

    @Volatile
    private var isInitialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun parseOtDisplayMode(raw: String?): OtListDisplayMode {
        val normalized = raw?.trim().orEmpty()
        return OtListDisplayMode.entries.firstOrNull {
            it.name.equals(normalized, ignoreCase = true)
        } ?: OtListDisplayMode.LIST
    }

    fun parseOtEntryInputMode(raw: String?): OtEntryInputMode {
        val normalized = raw?.trim().orEmpty()
        return OtEntryInputMode.entries.firstOrNull {
            it.name.equals(normalized, ignoreCase = true)
        } ?: OtEntryInputMode.QUICK_HOURS
    }

    fun parsePaydayDisplayMode(raw: String?): PaydayDisplayMode {
        val normalized = raw?.trim().orEmpty()
        return PaydayDisplayMode.entries.firstOrNull {
            it.name.equals(normalized, ignoreCase = true)
        } ?: PaydayDisplayMode.PAYDAY_WINDOW_ONLY
    }

    fun getOtDisplayMode(context: Context): OtListDisplayMode {
        val loaded = parseOtDisplayMode(prefs(context).getString(KEY_OT_DISPLAY_MODE, OtListDisplayMode.LIST.name))
        if (!isInitialized || _otDisplayModeFlow.value != loaded) {
            _otDisplayModeFlow.value = loaded
            isInitialized = true
        }
        return loaded
    }

    fun setOtDisplayMode(context: Context, mode: OtListDisplayMode) {
        prefs(context).edit()
            .putString(KEY_OT_DISPLAY_MODE, mode.name)
            .apply()
        _otDisplayModeFlow.value = mode
        isInitialized = true
    }

    fun getOtEntryInputMode(context: Context): OtEntryInputMode {
        val loaded = parseOtEntryInputMode(
            prefs(context).getString(KEY_OT_ENTRY_INPUT_MODE, OtEntryInputMode.QUICK_HOURS.name)
        )
        if (_otEntryInputModeFlow.value != loaded) {
            _otEntryInputModeFlow.value = loaded
        }
        return loaded
    }

    fun setOtEntryInputMode(context: Context, mode: OtEntryInputMode) {
        prefs(context).edit()
            .putString(KEY_OT_ENTRY_INPUT_MODE, mode.name)
            .apply()
        _otEntryInputModeFlow.value = mode
    }

    fun getShowPaydayCountdown(context: Context): Boolean {
        val loaded = prefs(context).getBoolean(KEY_SHOW_PAYDAY_COUNTDOWN, true)
        if (_showPaydayCountdownFlow.value != loaded) {
            _showPaydayCountdownFlow.value = loaded
        }
        return loaded
    }

    fun setShowPaydayCountdown(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_SHOW_PAYDAY_COUNTDOWN, enabled)
            .apply()
        _showPaydayCountdownFlow.value = enabled
    }

    fun getShowLeaveBalanceCard(context: Context): Boolean {
        val loaded = prefs(context).getBoolean(KEY_SHOW_LEAVE_BALANCE_CARD, true)
        if (_showLeaveBalanceCardFlow.value != loaded) {
            _showLeaveBalanceCardFlow.value = loaded
        }
        return loaded
    }

    fun setShowLeaveBalanceCard(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_SHOW_LEAVE_BALANCE_CARD, enabled)
            .apply()
        _showLeaveBalanceCardFlow.value = enabled
    }

    fun getShowPersonalExpenseCard(context: Context): Boolean {
        val loaded = prefs(context).getBoolean(KEY_SHOW_PERSONAL_EXPENSE_CARD, true)
        if (_showPersonalExpenseCardFlow.value != loaded) {
            _showPersonalExpenseCardFlow.value = loaded
        }
        return loaded
    }

    fun setShowPersonalExpenseCard(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_SHOW_PERSONAL_EXPENSE_CARD, enabled)
            .apply()
        _showPersonalExpenseCardFlow.value = enabled
    }

    fun getShowBdHolidayHighlights(context: Context): Boolean {
        val loaded = prefs(context).getBoolean(KEY_SHOW_BD_HOLIDAY_HIGHLIGHTS, true)
        if (_showBdHolidayHighlightsFlow.value != loaded) {
            _showBdHolidayHighlightsFlow.value = loaded
        }
        return loaded
    }

    fun setShowBdHolidayHighlights(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_SHOW_BD_HOLIDAY_HIGHLIGHTS, enabled)
            .apply()
        _showBdHolidayHighlightsFlow.value = enabled
    }

    fun getPaydayDisplayMode(context: Context): PaydayDisplayMode {
        val loaded = parsePaydayDisplayMode(
            prefs(context).getString(KEY_PAYDAY_DISPLAY_MODE, PaydayDisplayMode.PAYDAY_WINDOW_ONLY.name)
        )
        if (_paydayDisplayModeFlow.value != loaded) {
            _paydayDisplayModeFlow.value = loaded
        }
        return loaded
    }

    fun setPaydayDisplayMode(context: Context, mode: PaydayDisplayMode) {
        prefs(context).edit()
            .putString(KEY_PAYDAY_DISPLAY_MODE, mode.name)
            .apply()
        _paydayDisplayModeFlow.value = mode
    }

    fun hydrateAll(context: Context) {
        getOtDisplayMode(context)
        getOtEntryInputMode(context)
        getShowPaydayCountdown(context)
        getShowLeaveBalanceCard(context)
        getShowPersonalExpenseCard(context)
        getShowBdHolidayHighlights(context)
        getPaydayDisplayMode(context)
    }

    fun resetToDefault(context: Context) {
        prefs(context).edit()
            .remove(KEY_OT_DISPLAY_MODE)
            .remove(KEY_OT_ENTRY_INPUT_MODE)
            .remove(KEY_SHOW_PAYDAY_COUNTDOWN)
            .remove(KEY_SHOW_LEAVE_BALANCE_CARD)
            .remove(KEY_SHOW_PERSONAL_EXPENSE_CARD)
            .remove(KEY_SHOW_BD_HOLIDAY_HIGHLIGHTS)
            .remove(KEY_PAYDAY_DISPLAY_MODE)
            .apply()
        _otDisplayModeFlow.value = OtListDisplayMode.LIST
        _otEntryInputModeFlow.value = OtEntryInputMode.QUICK_HOURS
        _showPaydayCountdownFlow.value = true
        _showLeaveBalanceCardFlow.value = true
        _showPersonalExpenseCardFlow.value = true
        _showBdHolidayHighlightsFlow.value = true
        _paydayDisplayModeFlow.value = PaydayDisplayMode.PAYDAY_WINDOW_ONLY
        isInitialized = true
    }

    private const val ANNUAL_GOAL_PREFS_NAME = "annual_analytics_prefs"
    private const val KEY_ANNUAL_GOAL_PREFIX = "annual_income_goal_"

    private val _annualGoalsByYearFlow = MutableStateFlow<Map<String, Double>>(emptyMap())
    val annualGoalsByYearFlow: StateFlow<Map<String, Double>> = _annualGoalsByYearFlow.asStateFlow()

    private fun annualGoalPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(ANNUAL_GOAL_PREFS_NAME, Context.MODE_PRIVATE)

    fun getAnnualIncomeGoal(context: Context, year: String): Double {
        val cleanYear = LaborLawCalculator.toEnglishDigits(year).trim()
        if (cleanYear.isEmpty()) return 0.0
        val raw = annualGoalPrefs(context).getString("$KEY_ANNUAL_GOAL_PREFIX$cleanYear", null)
        val parsed = raw?.toDoubleOrNull()?.let { com.example.domain.calculation.CalculationMath.finiteNonNegative(it) } ?: 0.0
        val currentMap = _annualGoalsByYearFlow.value
        if (currentMap[cleanYear] != parsed) {
            _annualGoalsByYearFlow.value = currentMap + (cleanYear to parsed)
        }
        return parsed
    }

    fun setAnnualIncomeGoal(context: Context, year: String, amount: Double) {
        val cleanYear = LaborLawCalculator.toEnglishDigits(year).trim()
        if (cleanYear.isEmpty()) return
        val safeAmount = com.example.domain.calculation.CalculationMath.finiteNonNegative(amount)
        val editor = annualGoalPrefs(context).edit()
        if (safeAmount <= 0.0) {
            editor.remove("$KEY_ANNUAL_GOAL_PREFIX$cleanYear")
        } else {
            editor.putString("$KEY_ANNUAL_GOAL_PREFIX$cleanYear", safeAmount.toString())
        }
        editor.apply()
        _annualGoalsByYearFlow.value = _annualGoalsByYearFlow.value + (cleanYear to safeAmount)
    }
}
