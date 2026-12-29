# Keep the extractor and its runtime helpers: they are used through reflection-heavy libraries.
-keep class org.schabi.newpipe.** { *; }
-keep class com.grack.nanojson.** { *; }
-keep class org.jsoup.** { *; }
-keep class org.mozilla.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.googlecode.mp4parser.** { *; }
-keep class com.coremedia.** { *; }

-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn javax.**
-dontwarn java.**
-dontwarn org.slf4j.**
-dontwarn com.google.protobuf.**
-dontwarn org.aspectj.**
-dontwarn org.tukaani.**
-dontwarn net.jpountz.**
-dontwarn org.jspecify.**
-dontwarn com.google.errorprone.**
-dontwarn org.checkerframework.**
-dontwarn org.jetbrains.**
-dontwarn org.intellij.**
-dontwarn javax.annotation.**
-dontwarn kotlin.**
-dontwarn kotlinx.**

-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
