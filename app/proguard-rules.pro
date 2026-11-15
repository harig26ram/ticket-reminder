# R8 rules for the release build (full mode: android.enableR8.fullMode=true).
#
# Ordering: log stripping, serialization keeps, OkHttp/Okio dontwarns.

# ---------------------------------------------------------------------------
# Debug log stripping — Log.v()/Log.d() calls are removed from release code.
# (Log.i/w/e are kept intentionally so release crash reports stay readable.)
# ---------------------------------------------------------------------------
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# ---------------------------------------------------------------------------
# kotlinx.serialization — official R8 rules
# (https://github.com/Kotlin/kotlinx.serialization#rendering-application)
# ---------------------------------------------------------------------------
-keepattributes *Annotation*, InnerClasses

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Generated serializers and their Companion for the app's own data classes.
-keep,includedescriptorclasses class com.ticketreminder.**$$serializer { *; }
-keepclassmembers class com.ticketreminder.** {
    *** Companion;
}
-keepclasseswithmembers class com.ticketreminder.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---------------------------------------------------------------------------
# OkHttp 4.x / Okio — only dontwarns are needed for the shaded/conscrypt-free
# case; the library ships its own consumer rules.
# ---------------------------------------------------------------------------
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn org.codehaus.mojo.animal_sniffer.*
