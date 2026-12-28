# Nova Chat / Calculator — Release R8 / ProGuard Rules

# Preserve sanitized stack trace line numbers for crash triage without leaking file paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve generic signatures and annotations used by Firestore & Kotlin reflection
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Honor AndroidX @Keep annotations
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
    @androidx.annotation.Keep <fields>;
}

# Keep Firestore POJO/data model classes and their getters/setters/no-arg constructors
-keep class com.example.data.model.** { *; }

# Keep Firebase Firestore & Auth reflection-based adapters safe
-keepclassmembers class * implements com.google.firebase.firestore.DocumentSnapshot$ServerTimestampBehavior { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}

# Strip debug/verbose/info Android logs from release bytecode (never strips Log.w / Log.e)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
