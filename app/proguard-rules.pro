# --- Project Specific Rules ---

# Kotlin Serialization (Critical for ProcedureDetails)
-keepattributes *Annotation*, EnclosingMethod, Signature
-keep,allowobfuscation,allowshrinking class kotlinx.serialization.json.** { *; }
-keepclassmembers class com.aoclinic.domain.** {
    *** Companion;
}
-keep @kotlinx.serialization.Serializable class com.aoclinic.domain.** { *; }
-keepclassmembers class com.aoclinic.domain.** {
    <init>(...);
}

# Room Rules
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keep class com.aoclinic.data.db.** { *; }

# Firebase & Google Auth Rules
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*
-keep public class com.google.firebase.** { *; }
-keep public class com.google.android.gms.auth.api.signin.** { *; }
-keep public class com.google.android.gms.common.api.** { *; }
-keep class com.google.android.gms.common.internal.safeparcel.SafeParcelable { *; }
-keepnames class com.google.android.gms.auth.api.signin.**
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Credential Manager & Google ID (Critical for Release)
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**

# Keep models and domain classes from being obfuscated
-keep class com.aoclinic.domain.** { *; }
-keep class com.aoclinic.system.UserProfile { *; }
-keep class com.aoclinic.system.UserRole { *; }
-keepclassmembers class com.aoclinic.domain.** {
    <init>(...);
}

# Compose
-keepclassmembers class androidx.compose.runtime.Recomposer {
    private androidx.compose.runtime.Recomposer$Companion Companion;
}

# Coil & Image Loading
-keep class coil.** { *; }
-dontwarn coil.**

# Lottie
-keep class com.airbnb.lottie.** { *; }

# General
-dontwarn java.lang.instrument.Instrumentation
-dontwarn kotlin.Unit
