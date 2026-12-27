# UpscaleX Pro - R8 / ProGuard Rules

# Preserve line numbers for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Kotlin & Coroutines
-dontwarn kotlin.**
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Jetpack Compose
-keepclassmembers class * extends androidx.compose.runtime.State { *; }
-dontwarn androidx.compose.**

# Android org.json (manual R8-safe parsing)
-keep class org.json.** { *; }
-dontwarn org.json.**

# Eclipse Core, Updater, Data & Engine models
-keep class com.example.remote.** { *; }
-keep class com.example.updater.** { *; }
-keep class com.example.data.** { *; }
-keep class com.example.engine.** { *; }

# ONNX Runtime Android (preserve JNI bindings under R8)
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# FileProvider & AndroidX Core
-keep class androidx.core.content.FileProvider { *; }

# WebView safety (no JS bridge exposed)
-dontwarn android.webkit.**

# Silence optional unused template dependency warnings under R8
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn com.squareup.moshi.**
-dontwarn com.google.firebase.**
-dontwarn androidx.room.**
