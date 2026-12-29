# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.biu.music.**$$serializer { *; }
-keepclassmembers class com.biu.music.** {
    *** Companion;
}
-keepclasseswithmembers class com.biu.music.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ZXing
-dontwarn com.google.zxing.**
