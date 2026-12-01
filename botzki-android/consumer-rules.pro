# Botzki Android SDK Consumer ProGuard / R8 Rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Keep kotlinx.serialization models
-keepclassmembers class com.botzki.android.model.** {
    *;
}
-keep @kotlinx.serialization.Serializable class com.botzki.android.model.** {
    *;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep public SDK entry points
-keep class com.botzki.android.Botzki { *; }
-keep class com.botzki.android.BotzkiClient { *; }
-keep class com.botzki.android.BotzkiConfig { *; }
-keep class com.botzki.android.BotzkiException { *; }
-keep class com.botzki.android.BotzkiSecurityException { *; }
-keep class com.botzki.android.voice.** { *; }
-keep class org.webrtc.** { *; }
-keep class com.microsoft.signalr.** { *; }
