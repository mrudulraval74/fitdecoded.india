# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.fitdecoded.india.** { *** Companion; }
-keepclasseswithmembers class com.fitdecoded.india.** { kotlinx.serialization.KSerializer serializer(...); }
-keep class com.fitdecoded.india.ai.AiService$CoachAction** { *; }
-keep class com.fitdecoded.india.backup.BackupManifest** { *; }
-keep class com.fitdecoded.india.auth.** { *; }

# Widget & BroadcastReceivers
-keep class com.fitdecoded.india.widget.FitDecodedWidgetProvider { *; }
-keep class com.fitdecoded.india.notify.AlertReceiver { *; }

# Health Connect & CameraX
-keep class androidx.health.connect.client.records.** { *; }
-keep class androidx.camera.** { *; }

# Guava / SLF4J / compile-time annotation warnings under R8
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
