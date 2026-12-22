# Room, DataStore, Navigation and kotlinx.serialization ship their own consumer rules.
# The rules below are explicit safety nets for the release (R8) build.

# Keep @Serializable classes (type-safe Navigation Compose routes and backup models in
# data.backup.BackupModels) together with their generated serializers.
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers @kotlinx.serialization.Serializable class com.bodymist.openbudgetbook.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.bodymist.openbudgetbook.**$$serializer { *; }
-keepclassmembers class com.bodymist.openbudgetbook.** {
    *** Companion;
}
-keepclasseswithmembers class com.bodymist.openbudgetbook.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entities and DAOs (generated *_Impl classes reference them directly).
-keep @androidx.room.Entity class com.bodymist.openbudgetbook.** { *; }
-keep @androidx.room.Dao interface com.bodymist.openbudgetbook.** { *; }
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Notification listener service is instantiated by the system from the manifest.
-keep class com.bodymist.openbudgetbook.notification.BudgetNotificationListenerService { <init>(); }
