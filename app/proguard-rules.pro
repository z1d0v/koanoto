# Koanoto R8 / ProGuard rules

-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# Keep Koanoto enums & model valueOf methods
-keepclassmembers enum com.koanoto.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Android service / widget entrypoints
-keep class com.koanoto.app.playback.** { *; }
-keep class com.koanoto.app.widget.** { *; }

# OkHttp / Okio optional JVM-only providers
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# Strip verbose debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
