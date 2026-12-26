# Keep source file and line numbers so Play Console deobfuscates crashes cleanly and
# AppLogs.safeFrames keeps readable file/line locations. Do not repackage classes,
# because AppLogs.safeFrames filters stack frames by the app.recall.pods package prefix.
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# LiteRT-LM native JNI callbacks and internal Gson serialization
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# ML Kit GenAI Prompt API
-keep class com.google.mlkit.genai.** { *; }
-dontwarn com.google.mlkit.genai.**

# Keep ML Kit / Firebase ComponentRegistrar constructors under R8 full mode
# (firebase-components:16.1.0 ships a class-only keep rule, dropping CommonComponentRegistrar.<init>())
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
    java.util.List getComponents();
}

# Quiet optional platform TLS classes referenced by OkHttp
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
