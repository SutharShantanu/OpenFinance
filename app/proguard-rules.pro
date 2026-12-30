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

# ── OpenFinance release (R8) ─────────────────────────────────────────────────
# Keep line numbers so crash reports stay readable.
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Room entities / DAO and the backup JSON (kotlinx.serialization) use these classes by name.
-keep class com.example.data.local.** { *; }
-keepclassmembers class com.example.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }

# PdfBox-Android loads fonts, CMaps and encryption handlers reflectively.
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
-keep class org.bouncycastle.** { *; }

# OkHttp / Moshi / Retrofit platform probes.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# SQLCipher JNI bridge (must not be stripped by R8 in release builds).
-keep class net.zetetic.** { *; }
-dontwarn net.zetetic.**

# Sprint 0-5 kotlinx.serialization models stored in Room / .ofbak headers.
-keep class com.example.core.security.OfbakHeader { *; }
-keep class com.example.domain.engine.SalaryComponent { *; }
-keep class com.example.domain.engine.SalaryComponentKind { *; }
-keep class com.example.domain.engine.SalaryComponentPeriod { *; }
