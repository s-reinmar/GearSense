# ==============================================================================
# GearSense — R8 / ProGuard Release Rules
# ==============================================================================
# Applied when isMinifyEnabled = true in release builds.

# ------------------------------------------------------------------------------
# 1. Clean stack traces for crash diagnostics without leaking local paths
# ------------------------------------------------------------------------------
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ------------------------------------------------------------------------------
# 2. Data models & enums used in Markdown report export and SharedPreferences
#    Protects DTOs in com.gearsense.app.data from aggressive R8 stripping/renaming
#    so report generation and persisted enum keys remain stable.
# ------------------------------------------------------------------------------
-keep class com.gearsense.app.data.DeviceReportGenerator {
    public *;
}

-keep class com.gearsense.app.data.** {
    public <fields>;
    public <methods>;
}

-keepclassmembers enum com.gearsense.app.data.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-keepclassmembers enum com.gearsense.app.ui.navigation.Screen {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ------------------------------------------------------------------------------
# 3. Reflective access to hidden Android SystemProperties (getprop fallback)
#    Used safely via Class.forName("android.os.SystemProperties") in
#    AndroidSystemRepository and SystemPropsRepository.
# ------------------------------------------------------------------------------
-dontwarn android.os.SystemProperties
-keep class android.os.SystemProperties {
    public static java.lang.String get(java.lang.String);
    public static java.lang.String get(java.lang.String, java.lang.String);
}

# Preserve helper methods performing reflection inside system property repositories
-keepclassmembers class com.gearsense.app.data.SystemPropsRepository {
    private void readFallbackSafeSystemProperties(...);
}
-keepclassmembers class com.gearsense.app.data.AndroidSystemRepository {
    private java.lang.String readSystemPropertySafely(java.lang.String);
}

# ------------------------------------------------------------------------------
# 4. Jetpack ViewModels instantiated via ViewModelProvider.Factory
# ------------------------------------------------------------------------------
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
