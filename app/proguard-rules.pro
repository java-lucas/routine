# kotlinx.serialization (backup files)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.cuda.routine.** {
    *** Companion;
}
-keepclasseswithmembers class com.cuda.routine.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.cuda.routine.**$$serializer { *; }

# osmdroid
-dontwarn org.osmdroid.**
-keep class org.osmdroid.** { *; }
