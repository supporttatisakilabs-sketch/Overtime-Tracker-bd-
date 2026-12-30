import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

fun readAppIdentityProperties(file: File): Map<String, String> {
  if (!file.exists()) {
    throw GradleException("Missing centralized identity config: ${file.absolutePath}")
  }
  val map = linkedMapOf<String, String>()
  file.bufferedReader(Charsets.UTF_8).useLines { lines ->
    lines.forEachIndexed { idx, rawLine ->
      val line = rawLine.removePrefix("\uFEFF").trim()
      if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) return@forEachIndexed
      val sep = line.indexOf('=')
      if (sep <= 0) {
        throw GradleException("Invalid entry in ${file.name} at line ${idx + 1}: expected key=value")
      }
      val key = line.substring(0, sep).trim()
      val value = line.substring(sep + 1)
      map[key] = value
    }
  }
  return map
}

fun validateIdentityValue(key: String, value: String) {
  if (value.isBlank()) {
    throw GradleException("App identity key '$key' must not be blank.")
  }
  if (value != value.trim()) {
    throw GradleException("App identity key '$key' must not have leading or trailing whitespace.")
  }
  val codePoints = value.codePointCount(0, value.length)
  if (codePoints !in 1..30 || value.length > 30) {
    throw GradleException(
      "App identity key '$key' exceeds Google Play 30-character title limit (chars=${value.length}, codePoints=$codePoints): '$value'"
    )
  }
  var i = 0
  while (i < value.length) {
    val cp = value.codePointAt(i)
    if (Character.isISOControl(cp) || cp == '\n'.code || cp == '\r'.code || cp == '\t'.code) {
      throw GradleException("App identity key '$key' contains forbidden control character/newline.")
    }
    val type = Character.getType(cp)
    val isEmojiLike =
      type == Character.OTHER_SYMBOL.toInt() ||
        type == Character.SURROGATE.toInt() ||
        cp in 0x1F000..0x1FAFF ||
        cp in 0x2600..0x27BF ||
        cp in 0xFE00..0xFE0F ||
        cp == 0x200D
    if (isEmojiLike) {
      throw GradleException("App identity key '$key' contains forbidden emoji/symbol character.")
    }
    i += Character.charCount(cp)
  }
}

fun escapeJavaString(value: String): String =
  buildString(value.length + 4) {
    for (ch in value) {
      when (ch) {
        '\\' -> append("\\\\")
        '"' -> append("\\\"")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        else -> append(ch)
      }
    }
  }

@CacheableTask
abstract class GenerateAppIdentityResourcesTask : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val configFile: RegularFileProperty

  @get:OutputDirectory
  abstract val outputDir: DirectoryProperty

  @TaskAction
  fun generate() {
    val file = configFile.get().asFile
    if (!file.exists()) {
      throw GradleException("Missing centralized identity config: ${file.absolutePath}")
    }
    val map = linkedMapOf<String, String>()
    file.bufferedReader(Charsets.UTF_8).useLines { lines ->
      lines.forEachIndexed { idx, rawLine ->
        val line = rawLine.removePrefix("\uFEFF").trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) return@forEachIndexed
        val sep = line.indexOf('=')
        if (sep <= 0) {
          throw GradleException("Invalid entry in ${file.name} at line ${idx + 1}: expected key=value")
        }
        map[line.substring(0, sep).trim()] = line.substring(sep + 1)
      }
    }

    val schemaVersion = map["schemaVersion"]?.trim()
    if (schemaVersion != "1") {
      throw GradleException("Unsupported app_identity.properties schemaVersion='$schemaVersion' (expected '1').")
    }

    val canonicalName = map["identity.canonicalName"]
      ?: throw GradleException("Missing 'identity.canonicalName' in app_identity.properties.")
    validate("identity.canonicalName", canonicalName)

    val localeMap = linkedMapOf(
      "en" to "values",
      "bn" to "values-bn",
      "hi" to "values-hi",
      "ta" to "values-ta",
      "ar" to "values-ar",
    )

    val displayNames = linkedMapOf<String, String>()
    for ((lang, _) in localeMap) {
      val key = "identity.displayName.$lang"
      val value = map[key] ?: throw GradleException("Missing '$key' in app_identity.properties.")
      validate(key, value)
      displayNames[lang] = value
    }

    val outRoot = outputDir.get().asFile
    if (outRoot.exists()) {
      outRoot.deleteRecursively()
    }
    val escapedCanonical = escapeAndroidXml(canonicalName)
    for ((lang, folderName) in localeMap) {
      val dir = File(outRoot, folderName)
      dir.mkdirs()
      val escapedDisplay = escapeAndroidXml(displayNames.getValue(lang))
      val xml = buildString {
        appendLine("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
        appendLine("<!-- AUTO-GENERATED from app_identity.properties by GenerateAppIdentityResourcesTask. Do not edit. -->")
        appendLine("<resources>")
        appendLine("    <string name=\"app_name\" translatable=\"false\">$escapedCanonical</string>")
        appendLine("    <string name=\"app_display_name\" translatable=\"false\">$escapedDisplay</string>")
        appendLine("</resources>")
      }
      File(dir, "app_identity.xml").writeText(xml, Charsets.UTF_8)
    }
  }

  private fun validate(key: String, value: String) {
    if (value.isBlank()) {
      throw GradleException("App identity key '$key' must not be blank.")
    }
    if (value != value.trim()) {
      throw GradleException("App identity key '$key' must not have leading or trailing whitespace.")
    }
    val codePoints = value.codePointCount(0, value.length)
    if (codePoints !in 1..30 || value.length > 30) {
      throw GradleException(
        "App identity key '$key' exceeds Google Play 30-character title limit (chars=${value.length}, codePoints=$codePoints): '$value'"
      )
    }
    var i = 0
    while (i < value.length) {
      val cp = value.codePointAt(i)
      if (Character.isISOControl(cp) || cp == '\n'.code || cp == '\r'.code || cp == '\t'.code) {
        throw GradleException("App identity key '$key' contains forbidden control character/newline.")
      }
      val type = Character.getType(cp)
      val isEmojiLike =
        type == Character.OTHER_SYMBOL.toInt() ||
          type == Character.SURROGATE.toInt() ||
          cp in 0x1F000..0x1FAFF ||
          cp in 0x2600..0x27BF ||
          cp in 0xFE00..0xFE0F ||
          cp == 0x200D
      if (isEmojiLike) {
        throw GradleException("App identity key '$key' contains forbidden emoji/symbol character.")
      }
      i += Character.charCount(cp)
    }
  }

  private fun escapeAndroidXml(raw: String): String =
    buildString(raw.length + 8) {
      raw.forEachIndexed { idx, ch ->
        when {
          idx == 0 && (ch == '@' || ch == '?') -> {
            append('\\')
            append(ch)
          }
          ch == '&' -> append("&amp;")
          ch == '<' -> append("&lt;")
          ch == '>' -> append("&gt;")
          ch == '\'' -> append("\\'")
          ch == '"' -> append("\\\"")
          ch == '\\' -> append("\\\\")
          else -> append(ch)
        }
      }
    }
}

abstract class VerifyReleaseR8ReadinessTask : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val aabFile: RegularFileProperty

  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val mappingFile: RegularFileProperty

  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val seedsFile: RegularFileProperty

  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val proguardRulesFile: RegularFileProperty

  @get:Input
  abstract val requiredSeedClasses: ListProperty<String>

  @get:OutputFile
  abstract val reportFile: RegularFileProperty

  @TaskAction
  fun verify() {
    val mapping = mappingFile.get().asFile
    val missing = File(mapping.parentFile, "missing_rules.txt")
    if (missing.exists() && missing.readText(Charsets.UTF_8).isNotBlank()) {
      val preview = missing.readLines(Charsets.UTF_8).take(20).joinToString("\n")
      throw GradleException("R8 missing_rules.txt is non-empty:\n$preview")
    }
    if (!mapping.exists()) {
      throw GradleException("R8 mapping.txt not found: ${mapping.absolutePath}")
    }
    var pgMapId: String? = null
    var pgMapHash: String? = null
    mapping.bufferedReader(Charsets.UTF_8).use { reader ->
      repeat(30) {
        val line = reader.readLine() ?: return@use
        if (line.startsWith("# pg_map_id:")) pgMapId = line.substringAfter(":").trim()
        if (line.startsWith("# pg_map_hash:")) pgMapHash = line.substringAfter(":").trim()
      }
    }
    if (pgMapId.isNullOrBlank() || pgMapHash.isNullOrBlank()) {
      throw GradleException("R8 mapping.txt is missing pg_map_id or pg_map_hash metadata required by Play Console.")
    }

    val aab = aabFile.get().asFile
    if (!aab.exists()) {
      throw GradleException("Release AAB not found: ${aab.absolutePath}")
    }
    val hasEmbeddedMap: Boolean
    val totalDexBytes: Long
    ZipFile(aab).use { zip ->
      hasEmbeddedMap = zip.getEntry("BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map") != null
      totalDexBytes = zip.entries().asSequence()
        .filter { it.name.startsWith("base/dex/") && it.name.endsWith(".dex") }
        .sumOf { it.size.coerceAtLeast(0L) }
    }
    if (!hasEmbeddedMap) {
      throw GradleException("Release AAB does not embed BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map.")
    }

    val seedsText = seedsFile.get().asFile.readText(Charsets.UTF_8)
    val missingSeeds = requiredSeedClasses.get().filterNot { seedsText.contains(it) }
    if (missingSeeds.isNotEmpty()) {
      throw GradleException("Required entry points missing from seeds.txt: ${missingSeeds.joinToString(", ")}")
    }

    val keepDirectiveRegex = Regex("^\\s*-(keep|keepclassmembers|keepnames)\\b")
    val keepCount = proguardRulesFile.get().asFile.readLines(Charsets.UTF_8).count { keepDirectiveRegex.containsMatchIn(it) }

    val summary = buildString {
      appendLine("R8_READINESS=PASS")
      appendLine("AAB_BYTES=${aab.length()}")
      appendLine("DEX_BYTES=$totalDexBytes")
      appendLine("MAPPING_BYTES=${mapping.length()}")
      appendLine("KEEP_DIRECTIVES=$keepCount")
      appendLine("PG_MAP_ID=$pgMapId")
      appendLine("PG_MAP_HASH=$pgMapHash")
      appendLine("MISSING_RULES=EMPTY")
      appendLine("EMBEDDED_PROGUARD_MAP=TRUE")
      appendLine("REQUIRED_SEEDS_OK=${requiredSeedClasses.get().size}")
    }
    val out = reportFile.get().asFile
    out.parentFile?.mkdirs()
    out.writeText(summary, Charsets.UTF_8)
    logger.lifecycle(
      "R8 readiness verified: AAB=${"%.2f".format(aab.length() / 1_048_576.0)}MB, " +
        "DEX=${"%.2f".format(totalDexBytes / 1_048_576.0)}MB, " +
        "MAPPING=${"%.2f".format(mapping.length() / 1_048_576.0)}MB, " +
        "KEEP_DIRECTIVES=$keepCount, MISSING_RULES=EMPTY, EMBEDDED_MAP=TRUE, PG_MAP_ID=$pgMapId"
    )
  }
}

val appIdentityConfigFile = rootProject.layout.projectDirectory.file("app_identity.properties").asFile
val appIdentityValues = readAppIdentityProperties(appIdentityConfigFile)
if (appIdentityValues["schemaVersion"]?.trim() != "1") {
  throw GradleException("Unsupported app_identity.properties schemaVersion (expected '1').")
}
val appCanonicalName = appIdentityValues["identity.canonicalName"]
  ?: throw GradleException("Missing 'identity.canonicalName' in app_identity.properties.")
val appDisplayNameEn = appIdentityValues["identity.displayName.en"]
  ?: throw GradleException("Missing 'identity.displayName.en' in app_identity.properties.")
val appDisplayNameBn = appIdentityValues["identity.displayName.bn"]
  ?: throw GradleException("Missing 'identity.displayName.bn' in app_identity.properties.")
val appDisplayNameHi = appIdentityValues["identity.displayName.hi"]
  ?: throw GradleException("Missing 'identity.displayName.hi' in app_identity.properties.")
val appDisplayNameTa = appIdentityValues["identity.displayName.ta"]
  ?: throw GradleException("Missing 'identity.displayName.ta' in app_identity.properties.")
val appDisplayNameAr = appIdentityValues["identity.displayName.ar"]
  ?: throw GradleException("Missing 'identity.displayName.ar' in app_identity.properties.")
validateIdentityValue("identity.canonicalName", appCanonicalName)
validateIdentityValue("identity.displayName.en", appDisplayNameEn)
validateIdentityValue("identity.displayName.bn", appDisplayNameBn)
validateIdentityValue("identity.displayName.hi", appDisplayNameHi)
validateIdentityValue("identity.displayName.ta", appDisplayNameTa)
validateIdentityValue("identity.displayName.ar", appDisplayNameAr)

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.overtime.bd"
    minSdk = 24
    targetSdk = 36
    versionCode = 48
    versionName = "1.1.16"

    buildConfigField("String", "APP_NAME", "\"${escapeJavaString(appCanonicalName)}\"")
    buildConfigField("String", "APP_DISPLAY_NAME_EN", "\"${escapeJavaString(appDisplayNameEn)}\"")
    buildConfigField("String", "APP_DISPLAY_NAME_BN", "\"${escapeJavaString(appDisplayNameBn)}\"")
    buildConfigField("String", "APP_DISPLAY_NAME_HI", "\"${escapeJavaString(appDisplayNameHi)}\"")
    buildConfigField("String", "APP_DISPLAY_NAME_TA", "\"${escapeJavaString(appDisplayNameTa)}\"")
    buildConfigField("String", "APP_DISPLAY_NAME_AR", "\"${escapeJavaString(appDisplayNameAr)}\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      if (file(keystorePath).exists()) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
    debug { signingConfig = signingConfigs.getByName("debugConfig") }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  androidResources {
    generateLocaleConfig = true
    localeFilters += listOf("en", "bn", "hi", "ta", "ar")
  }
  bundle {
    language {
      enableSplit = false
    }
  }
}

androidComponents {
  onVariants { variant ->
    val taskName = "generate${variant.name.replaceFirstChar { it.uppercase() }}AppIdentityResources"
    val identityTask = tasks.register<GenerateAppIdentityResourcesTask>(taskName) {
      configFile.set(rootProject.layout.projectDirectory.file("app_identity.properties"))
    }
    variant.sources.res?.addGeneratedSourceDirectory(
      identityTask,
      GenerateAppIdentityResourcesTask::outputDir,
    )
  }
}

tasks.register<VerifyReleaseR8ReadinessTask>("verifyReleaseR8Readiness") {
  group = "verification"
  description = "Verifies R8 missing_rules, Play Console crash mapping metadata, embedded proguard.map, and critical seeds."
  dependsOn("bundleRelease")
  aabFile.set(layout.buildDirectory.file("outputs/bundle/release/app-release.aab"))
  mappingFile.set(layout.buildDirectory.file("outputs/mapping/release/mapping.txt"))
  seedsFile.set(layout.buildDirectory.file("outputs/mapping/release/seeds.txt"))
  proguardRulesFile.set(layout.projectDirectory.file("proguard-rules.pro"))
  requiredSeedClasses.set(
    listOf(
      "com.example.OvertimeApp",
      "com.example.AppCheckInstaller",
      "com.example.receiver.MyFirebaseMessagingService",
      "com.example.receiver.BootReceiver",
      "com.example.receiver.NotificationReceiver",
      "com.example.receiver.TrashAutoDeleteReceiver",
      "com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory",
    )
  )
  reportFile.set(layout.buildDirectory.file("outputs/r8-verification/r8-readiness-report.txt"))
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // Firestore for cloud sync:
  implementation(libs.firebase.firestore)

  // Firebase Auth and Google Sign-In via Credential Manager:
  implementation(libs.firebase.auth)
  implementation(libs.firebase.messaging)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.playintegrity)
  debugImplementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  implementation(libs.play.services.ads)
  implementation(libs.user.messaging.platform)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
