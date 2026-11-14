# R8 rules. Release minification is off by default; the test-only `releaseDebugSigned` variant enables it with
# `-Phaymaker.minify=true` (device-verified 2026-11-13, see docs/STATUS.md).
# MediaPipe: JNI calls into Java by name, and its graph/packet classes are created reflectively.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.**
# Flogger (MediaPipe logging) walks the stack to find its caller class; obfuscating it breaks Graph.<clinit>
# ("no caller found on the stack").
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**
# Guava/AutoValue annotations referenced by MediaPipe.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.auto.value.**
# kotlinx.serialization (save files).
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keep,includedescriptorclasses class com.agorevski.haymaker.**$$serializer { *; }
-keepclassmembers class com.agorevski.haymaker.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
