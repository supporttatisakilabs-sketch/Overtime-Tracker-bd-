package com.example

import com.example.util.AppIdentity
import com.example.util.AppIdentity.BrandedTextSurface
import com.example.util.AppIdentity.SupportedLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated drift, Google Play title policy, metadata sync, and isolation guard suite.
 * Prevents hardcoded app names or accidental coupling of isolated identities in future edits.
 */
class AppIdentityGuardTest {

    private val localeFolders = linkedMapOf(
        "en" to "values",
        "bn" to "values-bn",
        "hi" to "values-hi",
        "ta" to "values-ta",
        "ar" to "values-ar",
    )

    private fun locateProjectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(dir, "app_identity.properties").exists()) return dir
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate project root containing app_identity.properties from ${System.getProperty("user.dir")}")
    }

    private fun loadIdentityConfig(root: File): Map<String, String> {
        val file = File(root, "app_identity.properties")
        assertTrue("Missing app_identity.properties at ${file.absolutePath}", file.exists())
        val map = linkedMapOf<String, String>()
        file.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { raw ->
                val line = raw.removePrefix("\uFEFF").trim()
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) return@forEach
                val sep = line.indexOf('=')
                if (sep > 0) {
                    map[line.substring(0, sep).trim()] = line.substring(sep + 1)
                }
            }
        }
        return map
    }

    private fun readXmlStringEntry(xmlFile: File, key: String): String? {
        val regex = Regex("""<string\s+name="${Regex.escape(key)}"[^>]*>(.*?)</string>""")
        return regex.find(xmlFile.readText(Charsets.UTF_8))?.groupValues?.get(1)
    }

    @Test
    fun centralConfig_hasValidSchema_matchesBuildConfig_andCompliesWithPlayPolicy() {
        val root = locateProjectRoot()
        val cfg = loadIdentityConfig(root)

        assertEquals("1", cfg["schemaVersion"]?.trim())

        val expectedPairs = listOf(
            "identity.canonicalName" to BuildConfig.APP_NAME,
            "identity.displayName.en" to BuildConfig.APP_DISPLAY_NAME_EN,
            "identity.displayName.bn" to BuildConfig.APP_DISPLAY_NAME_BN,
            "identity.displayName.hi" to BuildConfig.APP_DISPLAY_NAME_HI,
            "identity.displayName.ta" to BuildConfig.APP_DISPLAY_NAME_TA,
            "identity.displayName.ar" to BuildConfig.APP_DISPLAY_NAME_AR,
        )
        for ((key, buildConfigVal) in expectedPairs) {
            val value = cfg[key] ?: error("Missing '$key' in app_identity.properties")
            assertNull("Play policy validation failed for '$key'='$value'", AppIdentity.validateTitle(value))
            assertEquals("BuildConfig mismatch for '$key'", value, buildConfigVal)
        }
    }

    @Test
    fun metadataJson_staysSyncedWithCanonicalName_andPreservesMajorCapabilities() {
        val root = locateProjectRoot()
        val cfg = loadIdentityConfig(root)
        val canonical = cfg.getValue("identity.canonicalName")
        val metadataFile = File(root, "metadata.json")
        assertTrue("Missing metadata.json", metadataFile.exists())
        val content = metadataFile.readText(Charsets.UTF_8)

        val nameMatch = Regex(""""name"\s*:\s*"([^"]*)"""").find(content)
        assertEquals("metadata.json name must match identity.canonicalName", canonical, nameMatch?.groupValues?.get(1))
        assertTrue(
            "metadata.json must preserve MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API",
            content.contains("MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"),
        )
    }

    @Test
    fun noHardcodedAppNames_inMainSourcesOrHandEditedResources() {
        val root = locateProjectRoot()
        val cfg = loadIdentityConfig(root)
        val forbiddenLiterals = cfg.entries
            .filter { it.key == "identity.canonicalName" || it.key.startsWith("identity.displayName.") }
            .map { it.value }
            .distinct()

        val violations = mutableListOf<String>()

        val mainJavaDir = File(root, "app/src/main/java")
        mainJavaDir.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .forEach { file ->
                file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEachIndexed { idx, line ->
                        val trimmed = line.trim()
                        if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                        for (literal in forbiddenLiterals) {
                            if (line.contains(literal)) {
                                violations.add("${file.relativeTo(root).path}:${idx + 1} contains '$literal'")
                            }
                        }
                    }
                }
            }

        val mainResDir = File(root, "app/src/main/res")
        mainResDir.walkTopDown()
            .filter { it.isFile && it.extension == "xml" }
            .forEach { file ->
                val text = file.readText(Charsets.UTF_8)
                if (text.contains("""name="app_name"""") || text.contains("""name="app_display_name"""")) {
                    violations.add("${file.relativeTo(root).path} re-declares app_name or app_display_name manually")
                }
                file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEachIndexed { idx, line ->
                        val trimmed = line.trim()
                        if (trimmed.startsWith("<!--")) return@forEachIndexed
                        for (literal in forbiddenLiterals) {
                            if (line.contains(literal)) {
                                violations.add("${file.relativeTo(root).path}:${idx + 1} contains '$literal'")
                            }
                        }
                    }
                }
            }

        assertTrue(
            "Hardcoded app name drift detected:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun brandedTemplates_usePlaceholderAcrossAllFiveLocales() {
        val root = locateProjectRoot()
        val requiredKeys = listOf(
            "pdf_info_note",
            "slip_share_footer",
            "pdf_generated_by",
            "update_force_desc_fallback",
            "update_optional_desc_fallback",
            "notif_reminder_1_subtext",
            "notif_reminder_2_subtext",
        )
        for ((lang, folder) in localeFolders) {
            val xml = File(root, "app/src/main/res/$folder/strings.xml")
            for (key in requiredKeys) {
                val value = readXmlStringEntry(xml, key)
                    ?: error("Missing string '$key' in $folder/strings.xml")
                assertTrue(
                    "String '$key' in $lang ($folder) must contain %1\$s placeholder",
                    value.contains("%1\$s"),
                )
            }
            val privacyValue = readXmlStringEntry(xml, "privacy_security_dialog_desc")
                ?: error("Missing privacy_security_dialog_desc in $folder/strings.xml")
            if (lang == "en") {
                assertTrue("EN privacy_security_dialog_desc must contain %1\$s", privacyValue.contains("%1\$s"))
            }
        }
    }

    @Test
    fun isolatedIdentitiesAndData_remainCompletelyUntouched() {
        val root = locateProjectRoot()
        val cfg = loadIdentityConfig(root)
        val canonical = cfg.getValue("identity.canonicalName")

        // Application ID must remain unchanged
        assertEquals("com.overtime.bd", BuildConfig.APPLICATION_ID)

        // Room DB name & schema version 14 must remain intact
        val dbFile = File(root, "app/src/main/java/com/example/data/local/AppDatabase.kt")
        val dbContent = dbFile.readText(Charsets.UTF_8)
        assertTrue("Room DB name must remain overtime_bd_database", dbContent.contains("\"overtime_bd_database\""))
        assertTrue("Room DB version must remain 14", dbContent.contains("version = 14"))

        // AndroidManifest must use @string/app_name (no hardcoded label)
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue("Manifest must bind android:label to @string/app_name", manifest.contains("""android:label="@string/app_name""""))
        assertFalse("Manifest must not hardcode app name", manifest.contains(canonical))

        // settings.gradle.kts must read app_identity.properties dynamically
        val settings = File(root, "settings.gradle.kts").readText(Charsets.UTF_8)
        assertTrue("settings.gradle.kts must reference app_identity.properties", settings.contains("app_identity.properties"))
        assertFalse("settings.gradle.kts must not hardcode app name", settings.contains(canonical))

        // keep.xml must protect generated app_name and app_display_name
        val keepXml = File(root, "app/src/main/res/raw/keep.xml").readText(Charsets.UTF_8)
        assertTrue("keep.xml must keep @string/app_name", keepXml.contains("@string/app_name"))
        assertTrue("keep.xml must keep @string/app_display_name", keepXml.contains("@string/app_display_name"))

        // Stealth Cover names must exist in all 5 locales and remain distinct from app identity
        for ((lang, folder) in localeFolders) {
            val xml = File(root, "app/src/main/res/$folder/strings.xml")
            val display = cfg.getValue("identity.displayName.$lang")
            val calcName = readXmlStringEntry(xml, "app_name_calc")
                ?: error("Missing app_name_calc in $folder/strings.xml")
            val ledgerName = readXmlStringEntry(xml, "app_name_ledger")
                ?: error("Missing app_name_ledger in $folder/strings.xml")
            assertNotEquals("Stealth calc name must stay isolated in $lang", canonical, calcName)
            assertNotEquals("Stealth calc name must stay isolated from display name in $lang", display, calcName)
            assertNotEquals("Stealth ledger name must stay isolated in $lang", canonical, ledgerName)
            assertNotEquals("Stealth ledger name must stay isolated from display name in $lang", display, ledgerName)
        }
    }

    @Test
    fun inMemoryRenameSimulation_replacesEverySurfaceWithZeroOldNameResidue() {
        val root = locateProjectRoot()
        val oldCanonical = BuildConfig.APP_NAME
        val oldLocalized = listOf(
            BuildConfig.APP_DISPLAY_NAME_EN,
            BuildConfig.APP_DISPLAY_NAME_BN,
            BuildConfig.APP_DISPLAY_NAME_HI,
            BuildConfig.APP_DISPLAY_NAME_TA,
            BuildConfig.APP_DISPLAY_NAME_AR,
        )
        val simulated = AppIdentity.Config(
            canonicalName = "ShiftWage Pro",
            displayNames = mapOf(
                SupportedLocale.EN to "ShiftWage Pro",
                SupportedLocale.BN to "শিফটওয়েজ প্রো",
                SupportedLocale.HI to "शिफ्टवेज प्रो",
                SupportedLocale.TA to "ஷிஃப்ட்வேஜ் ப்ரோ",
                SupportedLocale.AR to "شيفت ويج برو",
            ),
        )
        val surfaceKeys = mapOf(
            BrandedTextSurface.PDF_INFO_NOTE to "pdf_info_note",
            BrandedTextSurface.SLIP_SHARE_FOOTER to "slip_share_footer",
            BrandedTextSurface.PDF_GENERATED_BY to "pdf_generated_by",
            BrandedTextSurface.UPDATE_FORCE_DESC_FALLBACK to "update_force_desc_fallback",
            BrandedTextSurface.UPDATE_OPTIONAL_DESC_FALLBACK to "update_optional_desc_fallback",
            BrandedTextSurface.NOTIF_REMINDER_1_SUBTEXT to "notif_reminder_1_subtext",
            BrandedTextSurface.NOTIF_REMINDER_2_SUBTEXT to "notif_reminder_2_subtext",
            BrandedTextSurface.PRIVACY_SECURITY_DIALOG_DESC to "privacy_security_dialog_desc",
        )
        for ((lang, folder) in localeFolders) {
            val xml = File(root, "app/src/main/res/$folder/strings.xml")
            for ((surface, key) in surfaceKeys) {
                val template = readXmlStringEntry(xml, key)
                    ?: error("Missing '$key' in $folder/strings.xml")
                val expectedBrand = AppIdentity.brandNameFor(surface, lang, simulated)
                val rendered = AppIdentity.formatTemplate(template, expectedBrand)
                if (template.contains("%1\$s")) {
                    assertTrue("Expected new brand '$expectedBrand' in $lang/$key", rendered.contains(expectedBrand))
                }
                assertFalse("Old canonical name leaked in $lang/$key", rendered.contains(oldCanonical))
                for (oldDisplay in oldLocalized) {
                    assertFalse("Old localized name leaked in $lang/$key", rendered.contains(oldDisplay))
                }
            }
        }
    }
}
