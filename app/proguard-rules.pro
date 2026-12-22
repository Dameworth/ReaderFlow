# Keep Firestore DTOs (@Keep) and Room entities for reflective deserialization
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
-keep @androidx.room.Entity class com.example.model.** { *; }

# Preserve generic signatures and runtime annotations used by Firestore/Room/Window
-keepattributes Signature, RuntimeVisibleAnnotations, AnnotationDefault

# Ignore optional compile-time annotations missing at runtime
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
