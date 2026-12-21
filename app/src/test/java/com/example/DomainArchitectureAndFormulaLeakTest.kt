package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated JVM architecture & Formula-Leak Guard.
 *
 * Runs automatically as part of `:app:testDebugUnitTest` to enforce:
 *  1. Pure Domain boundary: `com.example.domain.calculation` has zero Android, Compose, Room, UI, or ViewModel imports.
 *  2. Single copy of formulas: superseded kernels do not exist in `com.example.util.calculation`.
 *  3. Formula-Leak Guard: financial formulas & known duplicate aggregations do not leak outside
 *     `com.example.domain.calculation` — while ignoring comments, string literals, and UI layout arithmetic.
 */
class DomainArchitectureAndFormulaLeakTest {

    private fun resolveMainJavaRoot(): File {
        val candidates = listOf(
            File("src/main/java"),
            File("app/src/main/java")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main/java from working dir ${File(".").absolutePath}")
    }

    private fun stripComments(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        var inString = false
        var inChar = false
        while (i < source.length) {
            val c = source[i]
            val next = if (i + 1 < source.length) source[i + 1] else '\u0000'
            when {
                inString -> {
                    out.append(c)
                    if (c == '\\' && i + 1 < source.length) {
                        out.append(next)
                        i += 2
                        continue
                    }
                    if (c == '"') inString = false
                    i++
                }
                inChar -> {
                    out.append(c)
                    if (c == '\\' && i + 1 < source.length) {
                        out.append(next)
                        i += 2
                        continue
                    }
                    if (c == '\'') inChar = false
                    i++
                }
                c == '/' && next == '/' -> {
                    while (i < source.length && source[i] != '\n') i++
                }
                c == '/' && next == '*' -> {
                    i += 2
                    while (i + 1 < source.length && !(source[i] == '*' && source[i + 1] == '/')) {
                        if (source[i] == '\n') out.append('\n')
                        i++
                    }
                    i += 2
                }
                c == '"' -> {
                    inString = true
                    out.append(c)
                    i++
                }
                c == '\'' -> {
                    inChar = true
                    out.append(c)
                    i++
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun stripCommentsAndStrings(source: String): String {
        val noComments = stripComments(source)
        val out = StringBuilder(noComments.length)
        var i = 0
        var inString = false
        var inChar = false
        while (i < noComments.length) {
            val c = noComments[i]
            when {
                inString -> {
                    if (c == '\\' && i + 1 < noComments.length) {
                        i += 2
                        continue
                    }
                    if (c == '"') {
                        inString = false
                        out.append("\"\"")
                    } else if (c == '\n') {
                        out.append('\n')
                    }
                    i++
                }
                inChar -> {
                    if (c == '\\' && i + 1 < noComments.length) {
                        i += 2
                        continue
                    }
                    if (c == '\'') inChar = false
                    i++
                }
                c == '"' -> {
                    inString = true
                    i++
                }
                c == '\'' -> {
                    inChar = true
                    i++
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private val forbiddenCodePatterns: List<Pair<String, Regex>> = listOf(
        "Direct / 30.0 daily wage divisor" to Regex("""/\s*30\.0\b"""),
        "Direct / 208.0 statutory hours divisor" to Regex("""/\s*208\.0\b"""),
        "Direct / 1.5 gross-to-basic divisor" to Regex("""/\s*1\.5\b"""),
        "Direct otHours multiplication" to Regex("""\botHours\s*\*"""),
        "Direct pieceCount multiplication" to Regex("""\bpieceCount\s*\*"""),
        "Direct dailyAbsentRate multiplication" to Regex("""\bdailyAbsentRate\s*\*"""),
        "Inline absent + advance deduction sum" to Regex("""\babsentDeduction\s*\+\s*advanceDeduction\b"""),
        "Inline advance + aponBazar deduction sum" to Regex("""\badvanceDeduction\s*\+\s*aponBazarDeduction\b"""),
        "Inline advance + aponBazar + absent deduction sum" to Regex("""\b[A-Za-z0-9_.]*advanceDeduction\s*\+\s*[A-Za-z0-9_.]*aponBazarDeduction\s*\+\s*[A-Za-z0-9_.]*absentDeduction\b"""),
        "Inline Quick OT gross + otTotal" to Regex("""\bgrossSalary\s*\+\s*otTotal\b"""),
        "Inline pieceRecords.sumOf" to Regex("""\bpieceRecords\.sumOf\b"""),
        "Inline rangePiece.sumOf" to Regex("""\brangePiece\.sumOf\b"""),
        "Inline weeklyPiece.sumOf" to Regex("""\bweeklyPiece\.sumOf\b"""),
        "Inline weeklyDed.sumOf" to Regex("""\bweeklyDed\.sumOf\b"""),
        "Inline filteredRecords.sumOf { it.otHours }" to Regex("""\bfilteredRecords\.sumOf\s*\{\s*it\.otHours\s*\}"""),
        "Inline pieceAmount + allowancesAndBonuses" to Regex("""\bpieceAmount\s*\+\s*[A-Za-z0-9_.]*allowancesAndBonuses\b"""),
        "Inline allowancesAndExtras + pieceAmount" to Regex("""\ballowancesAndExtras\s*\+\s*[A-Za-z0-9_.]*pieceAmount\b"""),
        "Inline punch-time OT rounding outside domain" to Regex("""\.roundToInt\(\)\s*/\s*100\.0\b"""),
        "Inline PDF statement OT/piece/deduction running sum" to Regex("""\b(computedOtHoursSum|computedOtAmountSum|totalPieceEarnings|totalDeductionsAmt)\s*\+="""),
        "Inline night/tiffin bill accumulator outside domain" to Regex("""\b(nightBillTotal|tiffinBillTotal)\s*\+=""")
    )

    private val forbiddenLiteralPatterns: List<Pair<String, Regex>> = listOf(
        "Inline ADVANCE deduction sumOf" to Regex("""type\s*==\s*"ADVANCE"\s*\}\s*\.sumOf"""),
        "Inline APON_BAZAR deduction sumOf" to Regex("""type\s*==\s*"APON_BAZAR"\s*\}\s*\.sumOf"""),
        "Inline HOME_REMITTANCE expense sumOf" to Regex("""category\s*==\s*"HOME_REMITTANCE"\s*\}\s*\.sumOf""")
    )

    private fun scanSourceForLeaks(source: String): List<String> {
        val findings = mutableListOf<String>()
        val noComments = stripComments(source)
        val noCommentsOrStrings = stripCommentsAndStrings(source)

        noCommentsOrStrings.lines().forEachIndexed { idx, line ->
            val lineNo = idx + 1
            for ((label, regex) in forbiddenCodePatterns) {
                if (regex.containsMatchIn(line)) {
                    findings.add("L$lineNo [$label]: ${line.trim()}")
                }
            }
        }
        for ((label, regex) in forbiddenLiteralPatterns) {
            if (regex.containsMatchIn(noComments)) {
                findings.add("[$label]")
            }
        }
        return findings
    }

    @Test
    fun pureDomainPackage_hasNoOutwardImports() {
        val domainDir = File(resolveMainJavaRoot(), "com/example/domain/calculation")
        assertTrue("Pure domain directory must exist: ${domainDir.path}", domainDir.isDirectory)

        val files = domainDir.listFiles { f -> f.isFile && f.extension == "kt" }?.sortedBy { it.name }.orEmpty()
        assertTrue("Pure domain package must contain Kotlin source files", files.isNotEmpty())

        val forbiddenPrefixes = listOf(
            "import android.",
            "import androidx.",
            "import com.example.data.",
            "import com.example.ui.",
            "import com.example.util."
        )
        val violations = mutableListOf<String>()
        for (file in files) {
            file.readLines().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (forbiddenPrefixes.any { trimmed.startsWith(it) }) {
                    violations.add("${file.name}:${idx + 1} -> $trimmed")
                }
            }
        }
        assertTrue(
            "Pure domain package must have zero outward dependencies, found:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun utilCalculation_containsOnlyThinAdapterAndMappers() {
        val utilCalcDir = File(resolveMainJavaRoot(), "com/example/util/calculation")
        assertTrue("util/calculation adapter dir must exist", utilCalcDir.isDirectory)

        val actualFiles = utilCalcDir.listFiles { f -> f.isFile && f.extension == "kt" }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()
        assertTrue(
            "Superseded kernels must be removed from util/calculation; found $actualFiles",
            actualFiles == listOf("CalculationEngine.kt", "CalculationMappers.kt")
        )
    }

    @Test
    fun utilCalculationAdapter_hasZeroArithmeticOperators() {
        val utilCalcDir = File(resolveMainJavaRoot(), "com/example/util/calculation")
        val files = utilCalcDir.listFiles { f -> f.isFile && f.extension == "kt" }?.sortedBy { it.name }.orEmpty()
        val arithmeticRegex = Regex("""(\s[+\-*/]\s|\+=|-=|\*=|/=)""")
        val violations = mutableListOf<String>()

        for (file in files) {
            val cleaned = stripCommentsAndStrings(file.readText())
            cleaned.lines().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("package ") || trimmed.startsWith("import ")) return@forEachIndexed
                if (arithmeticRegex.containsMatchIn(line)) {
                    violations.add("${file.name}:${idx + 1} -> $trimmed")
                }
            }
        }
        assertTrue(
            "Adapter and mapper files must contain zero arithmetic operators:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun productionCode_hasNoFinancialFormulaLeaksOutsidePureDomain() {
        val root = resolveMainJavaRoot()
        val domainPath = File(root, "com/example/domain/calculation").canonicalPath
        val violations = mutableListOf<String>()

        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { !it.canonicalPath.startsWith(domainPath) }
            .sortedBy { it.path }
            .forEach { file ->
                val leaks = scanSourceForLeaks(file.readText())
                if (leaks.isNotEmpty()) {
                    val rel = file.relativeTo(root).path
                    leaks.forEach { violations.add("$rel: $it") }
                }
            }

        assertTrue(
            "Financial formula leaks detected outside com.example.domain.calculation:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun formulaLeakGuard_catchesRealLeaks_andIgnoresCommentsAndUiLayoutMath() {
        val cleanUiAndComments = """
            // pieceCount * ratePerPiece
            /* basic / 208.0 and gross / 30.0 */
            val title = "otHours * rate"
            val canvasWidth = size.width / 2f
            val cardHeight = (totalHeight - paddingPx * 2f) / 3f
            val offsetY = topPadding + itemHeight * index
            val ratio = (progress * 100f).coerceIn(0f, 100f)
            val corner = 16.dp
        """.trimIndent()
        assertTrue(
            "UI layout arithmetic and comments must never trigger false positives",
            scanSourceForLeaks(cleanUiAndComments).isEmpty()
        )

        val realLeak = """
            val rate = (basic / 208.0) * 2.0
            val daily = basic / 30.0
            val total = pieceRecords.sumOf { it.totalAmount }
            val adv = deductions.filter { it.type == "ADVANCE" }.sumOf { it.amount }
        """.trimIndent()
        val detected = scanSourceForLeaks(realLeak)
        assertFalse("Guard must detect real formula leaks", detected.isEmpty())
        assertTrue("Expected at least 4 leak detections, got ${detected.size}: $detected", detected.size >= 4)
    }
}
