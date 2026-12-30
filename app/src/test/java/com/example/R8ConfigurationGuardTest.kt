package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class R8ConfigurationGuardTest {

    private fun projectRoot(): File {
        var current: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (current != null) {
            if (File(current, "settings.gradle.kts").exists() && File(current, "app").isDirectory) {
                return current
            }
            current = current.parentFile
        }
        error("Could not locate project root from user.dir=${System.getProperty("user.dir")}")
    }

    @Test
    fun gradleEnablesR8FullModeMinifyAndResourceShrinking() {
        val root = projectRoot()
        val gradleProps = File(root, "gradle.properties").readText(Charsets.UTF_8)
        assertTrue(
            "android.enableR8.fullMode=true must remain enabled",
            gradleProps.lineSequence().any { it.trim() == "android.enableR8.fullMode=true" }
        )

        val appBuild = File(root, "app/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue("release isMinifyEnabled must remain true", appBuild.contains("isMinifyEnabled = true"))
        assertTrue("release isShrinkResources must remain true", appBuild.contains("isShrinkResources = true"))
        assertTrue(
            "release must use proguard-android-optimize.txt and proguard-rules.pro",
            appBuild.contains("getDefaultProguardFile(\"proguard-android-optimize.txt\"), \"proguard-rules.pro\"")
        )
    }

    @Test
    fun resourceKeepXmlUsesSafeShrinkModeAndRetainsAppIdentity() {
        val keepXml = File(projectRoot(), "app/src/main/res/raw/keep.xml").readText(Charsets.UTF_8)
        assertTrue("keep.xml must use safe shrinkMode", keepXml.contains("tools:shrinkMode=\"safe\""))
        listOf(
            "@string/app_name",
            "@string/app_display_name",
            "@drawable/ic_notification",
            "@mipmap/ic_launcher",
            "@xml/file_paths"
        ).forEach { entry ->
            assertTrue("keep.xml must preserve $entry", keepXml.contains(entry))
        }
    }

    @Test
    fun proguardRulesProtectCrashMetadataLogStrippingRoomAuthAdsAndEntryPoints() {
        val rules = File(projectRoot(), "app/proguard-rules.pro").readText(Charsets.UTF_8)

        // Crash deobfuscation metadata for Play Console
        assertTrue("SourceFile,LineNumberTable must be kept", rules.contains("-keepattributes SourceFile,LineNumberTable"))
        assertTrue("SourceFile rename must stay active", rules.contains("-renamesourcefileattribute SourceFile"))

        // Release log stripping (v/d/i stripped, w/e preserved)
        assertTrue("Log stripping block missing", rules.contains("-assumenosideeffects class android.util.Log"))
        assertTrue("Log.v must be stripped", rules.contains("public static int v(...)"))
        assertTrue("Log.d must be stripped", rules.contains("public static int d(...)"))
        assertTrue("Log.i must be stripped", rules.contains("public static int i(...)"))
        assertFalse("Log.e must NOT be stripped in release builds", rules.contains("public static int e(...)"))
        assertFalse("Log.w must NOT be stripped in release builds", rules.contains("public static int w(...)"))

        // Room database safety
        assertTrue("RoomDatabase rule missing", rules.contains("extends androidx.room.RoomDatabase"))
        assertTrue("Room @Entity rule missing", rules.contains("-keep @androidx.room.Entity"))
        assertTrue("Room @Dao rule missing", rules.contains("-keep @androidx.room.Dao"))
        assertTrue("Room @TypeConverter rule missing", rules.contains("@androidx.room.TypeConverter"))

        // Core app, FCM & receiver entry points
        listOf(
            "com.example.OvertimeApp",
            "com.example.AppCheckInstaller",
            "com.example.receiver.MyFirebaseMessagingService",
            "com.example.receiver.BootReceiver",
            "com.example.receiver.NotificationReceiver",
            "com.example.receiver.TrashAutoDeleteReceiver",
            "com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory",
            "com.google.android.gms.ads.AdView",
            "com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback",
            "com.google.android.gms.ads.rewarded.RewardedAdLoadCallback",
            "com.google.android.gms.ads.OnUserEarnedRewardListener",
            "com.google.android.gms.ads.FullScreenContentCallback",
            "com.google.android.ump.ConsentInformation\$OnConsentInfoUpdateSuccessListener",
            "com.google.android.ump.ConsentInformation\$OnConsentInfoUpdateFailureListener",
            "com.google.android.ump.ConsentForm\$OnConsentFormDismissedListener",
            "com.google.android.ump.UserMessagingPlatform\$OnConsentFormLoadSuccessListener",
            "com.google.android.ump.UserMessagingPlatform\$OnConsentFormLoadFailureListener",
            "androidx.credentials.CredentialManager",
            "com.google.android.libraries.identity.googleid.**"
        ).forEach { protectedSymbol ->
            assertTrue("proguard-rules.pro must protect $protectedSymbol", rules.contains(protectedSymbol))
        }
    }

    @Test
    fun sourceCodeAvoidsUnprotectedDynamicReflection() {
        val srcRoot = File(projectRoot(), "app/src/main/java")
        val forbidden = listOf("Class.forName(", "getIdentifier(", "Gson(", "Moshi(", "toObject(")
        val hits = mutableListOf<String>()
        srcRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText(Charsets.UTF_8)
                forbidden.forEach { token ->
                    if (text.contains(token)) {
                        hits.add("${file.relativeTo(srcRoot)} contains $token")
                    }
                }
            }
        assertTrue("Unexpected dynamic reflection found without R8 guard review:\n${hits.joinToString("\n")}", hits.isEmpty())
    }
}
