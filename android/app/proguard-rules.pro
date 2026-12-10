# Strip verbose/debug logging calls in R8 release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

# Preserve Retrofit/OkHttp/JSON models and network serialization entry points
-keepclassmembers class com.safemess.app.network.** { *; }
-keep class com.safemess.app.crypto.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod

# OkHttp / Conscrypt optional classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
