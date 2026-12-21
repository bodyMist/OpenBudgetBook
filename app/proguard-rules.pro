# Room, DataStore, Navigation and kotlinx.serialization ship their own consumer rules.
# Keep @Serializable navigation route classes (type-safe Navigation Compose).
-keepclassmembers @kotlinx.serialization.Serializable class com.bodymist.openbudgetbook.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
