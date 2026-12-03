# MedDesk Release Optimization & R8 / ProGuard Keep Rules

# Preserve source file & line numbers for readable Firebase Crashlytics stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Room Database, Entities, DAOs, and TypeConverters
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers @androidx.room.Entity class * {
    <init>(...);
    *;
}
-keepclassmembers class com.example.data.local.** {
    *;
}
-dontwarn androidx.room.paging.**

# Moshi & Kotlinx Serialization / Backup Models
-keep @com.squareup.moshi.JsonClass class * {
    *;
}
-keepclassmembers @com.squareup.moshi.JsonClass class * {
    <init>(...);
}
-keep class com.example.data.backup.** { *; }
-keep class com.example.util.PhotoAttachment { *; }
-keep class com.example.util.PhotoAttachmentJsonAdapter { *; }
-keep class com.example.updater.UpdateManifest { *; }
-keep class com.example.updater.UpdateManifestJsonAdapter { *; }
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-dontwarn com.squareup.moshi.**
-dontwarn okio.**

# Gson (if transitively referenced)
-keepattributes *Annotation*
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Firebase Firestore, Auth, Crashlytics & Credential Manager
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.Exclude <fields>;
}
-keep @androidx.annotation.Keep class * { *; }
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keep class com.example.data.remote.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn androidx.credentials.**

# WorkManager
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.CoroutineWorker
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.data.sync.** { *; }

# Excel (.xlsx) Pure-Kotlin OOXML Exporter
-keep class com.example.util.ExcelExporter { *; }
-keep class com.example.util.ExcelExporter$* { *; }
-keep class com.example.util.EmbeddedThumbnail { *; }
-keep class com.example.util.SavedExcelResult { *; }
