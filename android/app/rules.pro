# R8 makes everything smaller; these must keep their names or their shape.
-keep,allowoptimization class com.revisitly.app.** { *; }
# Google's small model on the phone: its libraries find each other by name.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
# The engine of the model in a file: its native part calls these by name.
-keep class com.google.ai.edge.litertlm.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions,*Annotation*,SourceFile,LineNumberTable
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.**
-dontwarn com.google.ai.edge.litert.**
