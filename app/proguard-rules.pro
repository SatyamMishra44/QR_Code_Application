# ProGuard / R8 rules for SafeQR (release builds)

# Preserve Room entities, DAOs, and generated database classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Preserve ML Kit Barcode Scanning reflection hooks
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Preserve ZXing core encoder internals
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# Preserve Quick Settings TileService entry point
-keep class com.satyam.qrapp.service.QrScanTileService { *; }

# Keep source file and line numbers for readable crash stack traces (obfuscated)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
