# Project-specific R8 / ProGuard rules (R8 Full Mode enabled in gradle.properties).
# Firebase, Play Services, AdMob, Room, Coroutines, and Credential Manager AARs ship
# official consumer ProGuard rules; only keep entries needed for runtime reflection,
# manifest/provider entry points, callback safety, and readable crash diagnostics.

# Crash Deobfuscation Metadata (Play Console automatically reads embedded proguard.map)
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip Debug/Verbose/Info Logs in Release Builds (prevents token/sync leakage; keeps Log.w / Log.e)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Firebase App Check, Auth, Firestore & Play Integrity
# (AAR consumer rules handle protobuf & internal reflection; keep factory + exception names for telemetry/catch triage)
-keep class com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory { public *; }
-keepnames class * extends com.google.firebase.appcheck.FirebaseAppCheckException
-keepnames class * extends com.google.android.play.core.integrity.StandardIntegrityException
-keepnames class com.google.android.gms.common.api.ApiException
-keepnames class com.google.firebase.FirebaseApiNotAvailableException
-keepnames class com.google.firebase.FirebaseException
-keepnames class com.google.firebase.FirebaseNetworkException
-keepnames class * extends com.google.firebase.auth.FirebaseAuthException
-keepnames class com.google.firebase.firestore.FirebaseFirestoreException

# Room Database & Entities Protection (overtime_bd_database; allows DAO impl obfuscation)
-keep class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public abstract <methods>;
}
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * {
    @androidx.room.TypeConverter <methods>;
}

# Preserve Kotlin/Java Enum values() & valueOf() under R8 Full Mode
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Kotlin Coroutines (consumer rules in coroutines.pro handle volatile AFU fields & Dispatchers)
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler

# Google AdMob (play-services-ads / ads-lite consumer rules keep ClientApi, WorkManagerUtil, mediation & protos)
# Keep AdView constructors and callback overrides invoked across the GMS Ads boundary.
-keep public class com.google.android.gms.ads.AdView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keepclassmembers class * extends com.google.android.gms.ads.AdListener {
    public *;
}
-keepclassmembers class * extends com.google.android.gms.ads.AdLoadCallback {
    public *;
}
-keepclassmembers class * extends com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback {
    public *;
}
-keepclassmembers class * extends com.google.android.gms.ads.rewarded.RewardedAdLoadCallback {
    public *;
}
-keepclassmembers class * implements com.google.android.gms.ads.OnUserEarnedRewardListener {
    public *;
}
-keepclassmembers class * extends com.google.android.gms.ads.FullScreenContentCallback {
    public *;
}
-keepclassmembers class * implements com.google.android.gms.ads.initialization.OnInitializationCompleteListener {
    public *;
}
-keepclassmembers class * implements com.google.android.gms.ads.OnAdInspectorClosedListener {
    public *;
}

# Google User Messaging Platform (UMP) SDK — GDPR/EEA/UK Consent callbacks
-keepclassmembers class * implements com.google.android.ump.ConsentInformation$OnConsentInfoUpdateSuccessListener {
    public *;
}
-keepclassmembers class * implements com.google.android.ump.ConsentInformation$OnConsentInfoUpdateFailureListener {
    public *;
}
-keepclassmembers class * implements com.google.android.ump.ConsentForm$OnConsentFormDismissedListener {
    public *;
}
-keepclassmembers class * implements com.google.android.ump.UserMessagingPlatform$OnConsentFormLoadSuccessListener {
    public *;
}
-keepclassmembers class * implements com.google.android.ump.UserMessagingPlatform$OnConsentFormLoadFailureListener {
    public *;
}

# Jetpack Credential Manager & Google Identity Services
# Retained conservatively to avoid OEM / older Play Services reflective instantiation failures under R8 Full Mode.
-keep class androidx.credentials.CredentialManager { public *; }
-keep class androidx.credentials.CredentialProvider { public *; }
-keep class androidx.credentials.CredentialProviderFactory { *; }
-keep class androidx.credentials.CredentialOption { *; }
-keep class androidx.credentials.GetCustomCredentialOption { *; }
-keep class androidx.credentials.GetCredentialRequest { public *; }
-keep class androidx.credentials.GetCredentialRequest$Builder { public *; }
-keep class androidx.credentials.GetCredentialResponse { public *; }
-keep class androidx.credentials.GetCredentialResponse$* { *; }
-keep class androidx.credentials.ClearCredentialStateRequest { public *; }
-keep class androidx.credentials.Credential { *; }
-keep class androidx.credentials.CustomCredential { *; }
-keep class androidx.credentials.internal.** { *; }
-keep class androidx.credentials.exceptions.** { *; }
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.api.identity.** { *; }

# Application, App Check Installer, ViewModel & Background Entry Points
-keepclassmembers,allowobfuscation class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
}
-keep class com.example.data.auth.SilentSignInOutcome { *; }
-keep class com.example.data.auth.SilentSignInOutcome$* { *; }
-keep class com.example.OvertimeApp { <init>(); public *; }
-keep class com.example.AppCheckInstaller { public *; }
-keep class com.example.receiver.MyFirebaseMessagingService { <init>(); public *; }
-keep class com.example.receiver.BootReceiver { <init>(); public *; }
-keep class com.example.receiver.NotificationReceiver { <init>(); public *; }
-keep class com.example.receiver.TrashAutoDeleteReceiver { <init>(); public *; }
