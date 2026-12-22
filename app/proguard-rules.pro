# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Firebase App Check, Core, Auth, Firestore, Tasks & Google Play Integrity
# (Firebase/Play Services AARs ship consumer ProGuard rules; keep targeted public APIs & exception names)
-keep class com.google.firebase.appcheck.FirebaseAppCheck { public *; }
-keep class com.google.firebase.appcheck.AppCheckToken { public *; }
-keep class com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory { public *; }
-keep class * extends com.google.firebase.appcheck.FirebaseAppCheckException { *; }
-keep class * extends com.google.android.play.core.integrity.StandardIntegrityException { *; }
-keepnames class com.google.android.gms.common.api.ApiException
-keepnames class com.google.firebase.FirebaseApiNotAvailableException
-keep class com.google.firebase.FirebaseApp { public *; }
-keep class com.google.firebase.FirebaseException { public *; }
-keep class com.google.firebase.FirebaseNetworkException { public *; }
-keep class com.google.firebase.auth.FirebaseAuth { public *; }
-keep class com.google.firebase.auth.FirebaseUser { public *; }
-keep class com.google.firebase.auth.GoogleAuthProvider { public *; }
-keep class com.google.firebase.auth.AuthResult { public *; }
-keep class com.google.firebase.auth.AuthCredential { public *; }
-keep class * extends com.google.firebase.auth.FirebaseAuthException { public *; }
-keep class com.google.firebase.firestore.FirebaseFirestore { public *; }
-keep class com.google.firebase.firestore.FirebaseFirestoreException { public *; }
-keep class com.google.firebase.firestore.Source { public *; }

# Room Database & Entities Protection (R8 Full Mode Safe — allows DAO impl obfuscation; models use org.json, not reflection)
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

# Annotations, Generic Signatures & Deobfuscation Metadata (Play Console Crash Mapping)
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip Debug/Verbose/Info Logs in Release Builds (prevents token/sync info leakage; keeps Log.w / Log.e)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Kotlin Coroutines (consumer rules in coroutines.pro handle volatile AFU fields & Dispatchers)
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler

# Google AdMob (Google Mobile Ads SDK) - Targeted API & Callbacks for R8 Full Mode
-keep public class com.google.android.gms.ads.AdView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
    public *;
}
-keep public class com.google.android.gms.ads.MobileAds { public *; }
-keep public class com.google.android.gms.ads.AdRequest { public *; }
-keep public class com.google.android.gms.ads.AdRequest$Builder { public *; }
-keep public class com.google.android.gms.ads.AdSize { public *; }
-keep public class com.google.android.gms.ads.AdError { public *; }
-keep public class com.google.android.gms.ads.LoadAdError { public *; }
-keep public class com.google.android.gms.ads.ResponseInfo { public *; }
-keep public class com.google.android.gms.ads.AdapterResponseInfo { public *; }
-keep public class com.google.android.gms.ads.AdInspectorError { public *; }
-keep public class com.google.android.gms.ads.interstitial.InterstitialAd { public *; }
-keep public class com.google.android.gms.ads.initialization.InitializationStatus { public *; }
-keep public class com.google.android.gms.ads.initialization.AdapterStatus { public *; }
-keep public class com.google.android.gms.ads.initialization.AdapterStatus$State { public *; }
-keepclassmembers class * extends com.google.android.gms.ads.AdListener {
    public *;
}
-keepclassmembers class * extends com.google.android.gms.ads.AdLoadCallback {
    public *;
}
-keepclassmembers class * extends com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback {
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

# Jetpack Credential Manager & Google Identity Services (R8 Full Mode Safe)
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

# R8 Full Mode ViewModel, Auth State & Startup Entry Points
-keepclassmembers,allowobfuscation class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
}
-keep class com.example.data.auth.SilentSignInOutcome { *; }
-keep class com.example.data.auth.SilentSignInOutcome$* { *; }
-keep class com.example.OvertimeApp { <init>(); public *; }
-keep class com.example.AppCheckInstaller { public *; }

# Firebase Cloud Messaging & Background Alarm/Boot Entry Points
-keep class com.google.firebase.messaging.FirebaseMessaging { public *; }
-keep class com.google.firebase.messaging.RemoteMessage { public *; }
-keep class com.example.receiver.MyFirebaseMessagingService { <init>(); public *; }
-keep class com.example.receiver.BootReceiver { <init>(); public *; }
-keep class com.example.receiver.NotificationReceiver { <init>(); public *; }
-keep class com.example.receiver.TrashAutoDeleteReceiver { <init>(); public *; }
