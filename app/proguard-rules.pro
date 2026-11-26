# Keep TFLite interpreter bindings
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# Keep ML Kit face detection
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Keep CameraX
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**

# Keep Room-less SQLite helper entry points used reflectively by framework
-keep class com.facealarm.data.db.** { *; }

# Coroutines
-dontwarn kotlinx.coroutines.**

# Line numbers for crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile