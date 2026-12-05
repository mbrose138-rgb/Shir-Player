# Shir Player release build rules.
# Keep the app's own classes as-is (reflection: serialization, Room, WorkManager, Media3 session callbacks).
# Library code (Compose, Media3, Coil...) is still shrunk and optimised, which is where the speed comes from.
-keep class app.luma.music.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable

# jaudiotagger uses reflection and refers to desktop Java classes that don't exist on Android
-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
-dontwarn java.beans.**

# FFmpeg decoder is loaded through JNI
-keep class androidx.media3.decoder.ffmpeg.** { *; }

# Anything else missing on Android only matters on desktop
-dontwarn javax.**
-dontwarn org.slf4j.**
