# ProGuard / R8 rules for MathSprint20 (口算速算20) release APK & Play App Bundle

# Preserve @Keep annotated Firestore models and their no-arg constructors/fields
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}

# Preserve Firestore data models, enums, and annotations in com.example.model
-keepattributes Signature,RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class com.example.model.** {
    public <init>(...);
    <fields>;
    public <methods>;
}
-keep class com.example.model.** { *; }

# Preserve Room entities and generated database/DAO classes
-keep class com.example.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase

# Preserve Jetpack Credential Manager & Google Identity Services
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Keep stack trace line numbers for clean crash diagnostics
-keepattributes SourceFile,LineNumberTable
