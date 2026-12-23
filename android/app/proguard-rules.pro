# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.museai.assistant.data.model.**$$serializer { *; }
-keepclassmembers class com.museai.assistant.data.model.** {
    *** Companion;
}
