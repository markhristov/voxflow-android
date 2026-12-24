# Keep Sherpa-ONNX native JNI callbacks
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Keep LiteRT-LM classes
-keep class com.google.ai.edge.litertlm.** { *; }

# Keep Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
