# PatchCart R8 / ProGuard keep rules (Google Play release optimization)

# Keep JNI native bridge methods & class signatures intact
-keep class org.patchcart.android.NativeDsp {
    native <methods>;
}
-keep class org.patchcart.android.MainActivity { *; }
-keep class org.patchcart.android.PatchCartFileProvider { *; }

# Keep kotlinx.serialization models, generated serializers & companions for JSON patches/autosave
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class org.patchcart.core.**$$serializer { *; }
-keepclassmembers class org.patchcart.core.** {
    *** Companion;
}
-keepclasseswithmembers class org.patchcart.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep enum names/values used in persisted prefs & JSON serialization
-keepclassmembers enum org.patchcart.core.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers enum org.cartridgeui.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
