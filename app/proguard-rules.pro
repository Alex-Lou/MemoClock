# kotlinx.serialization: keep the generated serializers of our @Serializable classes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class app.memoclock.** {
    *** Companion;
}
-keepclasseswithmembers class app.memoclock.** {
    kotlinx.serialization.KSerializer serializer(...);
}
