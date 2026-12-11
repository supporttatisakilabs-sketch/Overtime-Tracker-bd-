package com.example.util

import com.example.data.model.OvertimeRecord
import java.util.Locale

enum class LeaveCategory(val code: String) {
    UNSPECIFIED(""),
    CASUAL("CASUAL"),
    SICK("SICK"),
    EARNED("EARNED"),
    MATERNITY("MATERNITY");

    companion object {
        fun fromCode(raw: String?): LeaveCategory {
            val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.code == clean } ?: UNSPECIFIED
        }
    }
}

data class AnnualLeaveBalanceSummary(
    val year: String = "",
    val casualUsed: Int = 0,
    val casualLimit: Int = LeaveBalanceAndHolidayCalculator.CASUAL_LEAVE_ANNUAL_LIMIT,
    val casualRemaining: Int = LeaveBalanceAndHolidayCalculator.CASUAL_LEAVE_ANNUAL_LIMIT,
    val sickUsed: Int = 0,
    val sickLimit: Int = LeaveBalanceAndHolidayCalculator.SICK_LEAVE_ANNUAL_LIMIT,
    val sickRemaining: Int = LeaveBalanceAndHolidayCalculator.SICK_LEAVE_ANNUAL_LIMIT,
    val earnedAccrued: Int = 0,
    val earnedUsed: Int = 0,
    val earnedRemaining: Int = 0,
    val maternityUsed: Int = 0,
    val unspecifiedUsed: Int = 0,
    val totalLeaveDays: Int = 0
)

enum class BdHolidayType {
    NATIONAL,
    FESTIVAL_ESTIMATED
}

data class BdHolidayEntry(
    val date: String,           // "YYYY-MM-DD"
    val titleEn: String,
    val titleBn: String,
    val titleHi: String,
    val titleTa: String,
    val titleAr: String,
    val type: BdHolidayType
) {
    fun localizedTitle(languageTag: String): String {
        return when (languageTag.trim().lowercase(Locale.US)) {
            "bn" -> titleBn
            "hi" -> titleHi
            "ta" -> titleTa
            "ar" -> titleAr
            else -> titleEn
        }
    }
}

object LeaveBalanceAndHolidayCalculator {

    const val CASUAL_LEAVE_ANNUAL_LIMIT = 10 // BD Labour Act Sec 115
    const val SICK_LEAVE_ANNUAL_LIMIT = 14   // BD Labour Act Sec 116

    fun calculateAnnualLeaveBalance(
        allRecords: List<OvertimeRecord>,
        targetYear: String,
        earnedSummary: EarnedLeaveSummary = EarnedLeaveCalculator.calculateAnnualEarnedLeave(allRecords, targetYear)
    ): AnnualLeaveBalanceSummary {
        val resolvedYear = EarnedLeaveCalculator.extractTargetYear(targetYear)
        val yearRecords = allRecords.filter { EarnedLeaveCalculator.isRecordInCalendarYear(it, resolvedYear) }

        val deduplicatedByDate = LinkedHashMap<String, OvertimeRecord>(yearRecords.size)
        for ((index, record) in yearRecords.withIndex()) {
            val key = record.date.trim().ifEmpty { "noid_${record.id}_$index" }
            val existing = deduplicatedByDate[key]
            if (existing == null || record.id >= existing.id) {
                deduplicatedByDate[key] = record
            }
        }

        var casual = 0
        var sick = 0
        var earned = 0
        var maternity = 0
        var unspecified = 0

        for (record in deduplicatedByDate.values) {
            if (!record.shiftType.trim().equals("LEAVE", ignoreCase = true)) continue
            when (LeaveCategory.fromCode(record.leaveCategory)) {
                LeaveCategory.CASUAL -> casual++
                LeaveCategory.SICK -> sick++
                LeaveCategory.EARNED -> earned++
                LeaveCategory.MATERNITY -> maternity++
                LeaveCategory.UNSPECIFIED -> unspecified++
            }
        }

        val total = casual + sick + earned + maternity + unspecified
        val accrued = earnedSummary.earnedLeaveDays.coerceAtLeast(0)

        return AnnualLeaveBalanceSummary(
            year = resolvedYear,
            casualUsed = casual,
            casualLimit = CASUAL_LEAVE_ANNUAL_LIMIT,
            casualRemaining = (CASUAL_LEAVE_ANNUAL_LIMIT - casual).coerceAtLeast(0),
            sickUsed = sick,
            sickLimit = SICK_LEAVE_ANNUAL_LIMIT,
            sickRemaining = (SICK_LEAVE_ANNUAL_LIMIT - sick).coerceAtLeast(0),
            earnedAccrued = accrued,
            earnedUsed = earned,
            earnedRemaining = (accrued - earned).coerceAtLeast(0),
            maternityUsed = maternity,
            unspecifiedUsed = unspecified,
            totalLeaveDays = total
        )
    }

    private data class FixedMdHoliday(
        val monthDay: String,
        val titleEn: String,
        val titleBn: String,
        val titleHi: String,
        val titleTa: String,
        val titleAr: String
    )

    private val FIXED_BD_HOLIDAYS = listOf(
        FixedMdHoliday(
            monthDay = "02-21",
            titleEn = "Shaheed Day & Int'l Mother Language Day",
            titleBn = "শহীদ দিবস ও আন্তর্জাতিক মাতৃভাষা দিবস",
            titleHi = "शहीद दिवस व अंतर्राष्ट्रीय मातृभाषा दिवस",
            titleTa = "தியாகிகள் தினம் & சர்வதேச தாய்மொழி தினம்",
            titleAr = "يوم الشهداء واليوم العالمي للغة الأم"
        ),
        FixedMdHoliday(
            monthDay = "03-26",
            titleEn = "Independence & National Day",
            titleBn = "স্বাধীনতা ও জাতীয় দিবস",
            titleHi = "स्वतंत्रता और राष्ट्रीय दिवस",
            titleTa = "சுதந்திர மற்றும் தேசிய தினம்",
            titleAr = "عيد الاستقلال واليوم الوطني"
        ),
        FixedMdHoliday(
            monthDay = "04-14",
            titleEn = "Pohela Boishakh (Bengali New Year)",
            titleBn = "পহেলা বৈশাখ (বাংলা নববর্ষ)",
            titleHi = "पहेला बैशाख (बंगाली नव वर्ष)",
            titleTa = "பொஹெலா போயிஷாக் (வங்காளப் புத்தாண்டு)",
            titleAr = "رأس السنة البنغالية (بوهيلا بويشاخ)"
        ),
        FixedMdHoliday(
            monthDay = "05-01",
            titleEn = "May Day (Int'l Workers' Day)",
            titleBn = "মহান মে দিবস (আন্তর্জাতিক শ্রমিক দিবস)",
            titleHi = "मई दिवस (अंतर्राष्ट्रीय श्रमिक दिवस)",
            titleTa = "மே தினம் (சர்வதேச தொழிலாளர் தினம்)",
            titleAr = "عيد العمال العالمي"
        ),
        FixedMdHoliday(
            monthDay = "08-05",
            titleEn = "July Mass Uprising Day",
            titleBn = "জুলাই গণ-অভ্যুত্থান দিবস",
            titleHi = "जुलाई जन-आंदोलन दिवस",
            titleTa = "ஜூலை மக்கள் எழுச்சி தினம்",
            titleAr = "يوم الانتفاضة الشعبية في يوليو"
        ),
        FixedMdHoliday(
            monthDay = "12-16",
            titleEn = "Victory Day",
            titleBn = "মহান বিজয় দিবস",
            titleHi = "विजय दिवस",
            titleTa = "வெற்றி தினம்",
            titleAr = "يوم النصر"
        ),
        FixedMdHoliday(
            monthDay = "12-25",
            titleEn = "Christmas Day",
            titleBn = "বড়দিন (ক্রিসমাস)",
            titleHi = "क्रिसमस दिवस",
            titleTa = "கிறிஸ்துமஸ் தினம்",
            titleAr = "عيد الميلاد"
        )
    )

    private val YEAR_SPECIFIC_ESTIMATED_HOLIDAYS: Map<Int, List<BdHolidayEntry>> = mapOf(
        2026 to listOf(
            BdHolidayEntry("2026-02-04", "Shab-e-Barat (Est.)", "শবে বরাত (সম্ভাব্য)", "शब-ए-बारात (अनुमानित)", "ஷப்-இ-பராத் (உத்தேசம்)", "ليلة النصف من شعبان (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-03-20", "Eid-ul-Fitr Holiday (Est.)", "ঈদুল ফিতরের ছুটি (সম্ভাব্য)", "ईद-उल-फ़ित्र अवकाश (अनुमानित)", "ஈத்-உல்-பித்ர் விடுமுறை (உத்தேசம்)", "عطلة عيد الفطر (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-03-21", "Eid-ul-Fitr (Est.)", "ঈদুল ফিতর (সম্ভাব্য)", "ईद-उल-फ़ित्र (अनुमानित)", "ஈத்-உல்-பித்ர் (உத்தேசம்)", "عيد الفطر المبارك (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-03-22", "Eid-ul-Fitr Holiday (Est.)", "ঈদুল ফিতরের ছুটি (সম্ভাব্য)", "ईद-उल-फ़ित्र अवकाश (अनुमानित)", "ஈத்-உல்-பித்ர் விடுமுறை (உத்தேசம்)", "عطلة عيد الفطر (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-05-02", "Buddha Purnima (Est.)", "বুদ্ধ পূর্ণিমা (সম্ভাব্য)", "बुद्ध पूर्णिमा (अनुमानित)", "புத்த பூர்ணிமா (உத்தேசம்)", "عيد بوذا (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-05-27", "Eid-ul-Adha Holiday (Est.)", "ঈদুল আযহার ছুটি (সম্ভাব্য)", "ईद-उल-अज़हा अवकाश (अनुमानित)", "ஈத்-உல்-அதா விடுமுறை (உத்தேசம்)", "عطلة عيد الأضحى (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-05-28", "Eid-ul-Adha (Est.)", "ঈদুল আযহা (সম্ভাব্য)", "ईद-उल-अज़हा (अनुमानित)", "ஈத்-உல்-அதா (உத்தேசம்)", "عيد الأضحى المبارك (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-05-29", "Eid-ul-Adha Holiday (Est.)", "ঈদুল আযহার ছুটি (সম্ভাব্য)", "ईद-उल-अज़हा अवकाश (अनुमानित)", "ஈத்-உல்-அதா விடுமுறை (உத்தேசம்)", "عطلة عيد الأضحى (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-06-26", "Ashura (Est.)", "পবিত্র আশুরা (সম্ভাব্য)", "आशूरा (अनुमानित)", "ஆஷுரா (உத்தேசம்)", "يوم عاشوراء (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-08-26", "Eid-e-Miladunnabi (Est.)", "ঈদে মিলাদুন্নবী (সম্ভাব্য)", "ईद-ए-मिलादुन्नबी (अनुमानित)", "மீலாதுன் நபி (உத்தேசம்)", "المولد النبوي الشريف (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-09-04", "Janmashtami (Est.)", "জন্মাষ্টমী (সম্ভাব্য)", "जन्माष्टमी (अनुमानित)", "கிருஷ்ண ஜெயந்தி (உத்தேசம்)", "جانماشتامي (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2026-10-21", "Durga Puja / Bijoya Dashami (Est.)", "দুর্গাপূজা / বিজয়া দশমী (সম্ভাব্য)", "दुर्गा पूजा / विजया दशमी (अनुमानित)", "துர்கா பூஜை / விஜயதசமி (உத்தேசம்)", "دورغا بوجا / فيجايا داشامي (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED)
        ),
        2027 to listOf(
            BdHolidayEntry("2027-01-24", "Shab-e-Barat (Est.)", "শবে বরাত (সম্ভাব্য)", "शब-ए-बारात (अनुमानित)", "ஷப்-இ-பராத் (உத்தேசம்)", "ليلة النصف من شعبان (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-03-09", "Eid-ul-Fitr Holiday (Est.)", "ঈদুল ফিতরের ছুটি (সম্ভাব্য)", "ईद-उल-फ़ित्र अवकाश (अनुमानित)", "ஈத்-உல்-பித்ர் விடுமுறை (உத்தேசம்)", "عطلة عيد الفطر (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-03-10", "Eid-ul-Fitr (Est.)", "ঈদুল ফিতর (সম্ভাব্য)", "ईद-उल-फ़ित्र (अनुमानित)", "ஈத்-உல்-பித்ர் (உத்தேசம்)", "عيد الفطر المبارك (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-03-11", "Eid-ul-Fitr Holiday (Est.)", "ঈদুল ফিতরের ছুটি (সম্ভাব্য)", "ईद-उल-फ़ित्र अवकाश (अनुमानित)", "ஈத்-உல்-பித்ர் விடுமுறை (உத்தேசம்)", "عطلة عيد الفطر (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-05-16", "Eid-ul-Adha Holiday (Est.)", "ঈদুল আযহার ছুটি (সম্ভাব্য)", "ईद-उल-अज़हा अवकाश (अनुमानित)", "ஈத்-உல்-அதா விடுமுறை (உத்தேசம்)", "عطلة عيد الأضحى (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-05-17", "Eid-ul-Adha (Est.)", "ঈদুল আযহা (সম্ভাব্য)", "ईद-उल-अज़हा (अनुमानित)", "ஈத்-உல்-அதா (உத்தேசம்)", "عيد الأضحى المبارك (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-05-18", "Eid-ul-Adha Holiday (Est.)", "ঈদুল আযহার ছুটি (সম্ভাব্য)", "ईद-उल-अज़हा अवकाश (अनुमानित)", "ஈத்-உல்-அதா விடுமுறை (உத்தேசம்)", "عطلة عيد الأضحى (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-06-15", "Ashura (Est.)", "পবিত্র আশুরা (সম্ভাব্য)", "आशूरा (अनुमानित)", "ஆஷுரா (உத்தேசம்)", "يوم عاشوراء (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-08-15", "Eid-e-Miladunnabi (Est.)", "ঈদে মিলাদুন্নবী (সম্ভাব্য)", "ईद-ए-मिलादुन्नबी (अनुमानित)", "மீலாதுன் நபி (உத்தேசம்)", "المولد النبوي الشريف (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED),
            BdHolidayEntry("2027-10-10", "Durga Puja / Bijoya Dashami (Est.)", "দুর্গাপূজা / বিজয়া দশমী (সম্ভাব্য)", "दुर्गा पूजा / विजया दशमी (अनुमानित)", "துர்கா பூஜை / விஜயதசமி (உத்தேசம்)", "دورغا بوجا / فيجايا داشامي (تقديري)", BdHolidayType.FESTIVAL_ESTIMATED)
        )
    )

    fun getHolidaysForYear(year: Int): List<BdHolidayEntry> {
        val yStr = year.toString().padStart(4, '0')
        val fixed = FIXED_BD_HOLIDAYS.map {
            BdHolidayEntry(
                date = "$yStr-${it.monthDay}",
                titleEn = it.titleEn,
                titleBn = it.titleBn,
                titleHi = it.titleHi,
                titleTa = it.titleTa,
                titleAr = it.titleAr,
                type = BdHolidayType.NATIONAL
            )
        }
        val variable = YEAR_SPECIFIC_ESTIMATED_HOLIDAYS[year].orEmpty()
        return (fixed + variable).sortedBy { it.date }
    }

    fun normalizeDateKey(rawDate: String): String {
        val clean = LaborLawCalculator.toEnglishDigits(rawDate).trim()
        if (clean.isEmpty()) return ""
        val parts = clean.split("-")
        if (parts.size != 3) return clean
        val year = parts[0].trim().padStart(4, '0')
        val month = parts[1].trim().padStart(2, '0')
        val day = parts[2].trim().padStart(2, '0')
        return if (year.length == 4 && month.length == 2 && day.length == 2 &&
            year.all { it.isDigit() } && month.all { it.isDigit() } && day.all { it.isDigit() }
        ) {
            "$year-$month-$day"
        } else {
            clean
        }
    }

    fun getHolidaysForMonth(yearMonth: String): Map<String, BdHolidayEntry> {
        val cleanYm = LaborLawCalculator.toEnglishDigits(yearMonth).trim()
        val parts = cleanYm.split("-")
        val year = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return emptyMap()
        val monthStr = parts.getOrNull(1)?.trim()?.padStart(2, '0') ?: return emptyMap()
        val normalizedYm = "${year.toString().padStart(4, '0')}-$monthStr"
        return getHolidaysForYear(year)
            .filter { it.date.startsWith(normalizedYm) }
            .associateBy { it.date }
    }

    fun getHolidayForDate(date: String): BdHolidayEntry? {
        val clean = normalizeDateKey(date)
        val year = clean.take(4).toIntOrNull() ?: return null
        return getHolidaysForYear(year).firstOrNull { it.date == clean }
    }

    fun findHolidayForRecordDate(
        rawDate: String,
        monthHolidays: Map<String, BdHolidayEntry> = emptyMap()
    ): BdHolidayEntry? {
        val key = normalizeDateKey(rawDate)
        if (key.isEmpty()) return null
        return monthHolidays[key] ?: getHolidayForDate(key)
    }
}
