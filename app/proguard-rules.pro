# Cast options provider is referenced by name from the manifest.
-keep class androidx.media3.cast.DefaultCastOptionsProvider { *; }
-keep class * implements com.google.android.gms.cast.framework.OptionsProvider { *; }
# Glance action callbacks are created by reflection.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { *; }
# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.subbu.pocketwave.**$$serializer { *; }
-keepclassmembers class com.subbu.pocketwave.** { *** Companion; }
-keepclasseswithmembers class com.subbu.pocketwave.** { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
