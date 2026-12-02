# El motor LiteRT-LM usa JNI: no ofuscar sus clases si algún día se activa minify.
-keep class com.google.ai.edge.litertlm.** { *; }
