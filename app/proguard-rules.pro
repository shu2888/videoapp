# Keep domain model classes
-keep class com.local.studyplayer.data.model.** { *; }

# Keep Media3 / ExoPlayer dynamically instantiated components
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
