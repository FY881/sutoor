# لوحة سطور (Sutoor Admin) — R8 rules for the minified release (1.0.0-rc3).
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# --- Tink (Ed25519 device key). Shaded protobuf-lite reads message fields reflectively.
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite { <fields>; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**

# Enums persisted by name.
-keepclassmembers enum app.sutoor.admin.** { public static **[] values(); public static ** valueOf(java.lang.String); }
