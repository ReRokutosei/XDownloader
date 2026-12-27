# Keep readable stack traces while keeping R8 shrinking and optimization enabled.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

-dontwarn kotlin.annotations.jvm.**
-dontwarn okhttp3.**
-dontwarn okio.**
