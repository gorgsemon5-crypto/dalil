# Keep line numbers, so a crash report still points to a line. mapping.txt restores the names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The ONNX Runtime native library looks up its Java classes by name.
-keep class ai.onnxruntime.** { *; }

# org.webrtc is kept by the rules inside stream-webrtc-android.

# The tinyasr bridge resolves its methods by name from libtinyasr_jni.so.
-keep class com.youssefhossam.dalil.TinyAsr { *; }
-keepclasseswithmembernames class com.youssefhossam.dalil.TinyAsr { native <methods>; }
