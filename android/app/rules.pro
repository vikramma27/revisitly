# R8 makes everything smaller; these must keep their names or their shape.
-keep,allowoptimization class com.revisitly.app.** { *; }
# Google's small model on the phone: its libraries find each other by name.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions,*Annotation*,SourceFile,LineNumberTable
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.**
