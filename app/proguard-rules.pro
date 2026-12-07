# Keep kotlinx.serialization generated serializers.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class com.roaringbear.shelfscan.** {
    *** Companion;
}
-keepclasseswithmembers class com.roaringbear.shelfscan.** {
    kotlinx.serialization.KSerializer serializer(...);
}
