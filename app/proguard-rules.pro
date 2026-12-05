# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.fitdecoded.india.** { *** Companion; }
-keepclasseswithmembers class com.fitdecoded.india.** { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn org.slf4j.**
