# Framework components identified by the manifest (no name changes).
-keep class dev.arkcon.llm.Ark { public <init>(); }
-keep class dev.arkcon.llm.Chat { public <init>(); }
-keep class dev.arkcon.llm.Transfer { public <init>(); }

# Platform BiometricPrompt invokes AuthenticationCallback overrides from native UI.
-keep class * extends android.hardware.biometrics.BiometricPrompt$AuthenticationCallback { *; }
-keepclassmembers class * extends android.hardware.biometrics.BiometricPrompt$AuthenticationCallback {
    public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt$AuthenticationResult);
    public void onAuthenticationError(int, java.lang.CharSequence);
    public void onAuthenticationFailed();
    public void onAuthenticationHelp(int, java.lang.CharSequence);
}

# Stable Gson schema for pre-existing encrypted JSON books and saved lessons.
# Do not rename or remove persisted fields, including nested generic element types.
-keep class dev.arkcon.llm.Book { *; }
-keep class dev.arkcon.llm.Options { *; }
-keep class dev.arkcon.llm.ThreadLog { *; }
-keep class dev.arkcon.llm.Turn { *; }
-keep class dev.arkcon.llm.TurnStamp { *; }
-keep class dev.arkcon.llm.Lesson { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable

# Native JNI names/signatures and the callback looked up with GetMethodID.
-keep class dev.arkcon.llm.GgufNative { *; }
-keep interface dev.arkcon.llm.TokenSink { *; }
-keepclassmembers class * implements dev.arkcon.llm.TokenSink {
    public boolean onPiece(byte[]);
}
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# LiteRT/LiteRT-LM use native code and reflective lookup. Conservative on first
# optimized release; vendor AAR consumer rules are also passed separately.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class !com.google.ai.edge.litert.ModelProvider*,!com.google.ai.edge.litert.ModelSelector*,com.google.ai.edge.litert.** { *; }
-keep class org.tensorflow.lite.** { *; }

# META-INF/services is copied into the APK by the standalone build script.
# Preserve referenced providers, including reflective Kotlin builtins.
-keep class ** implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class ** implements kotlinx.coroutines.CoroutineExceptionHandler { *; }
-keep class ** implements kotlin.reflect.jvm.internal.impl.builtins.BuiltInsLoader { *; }
-keep class ** implements kotlin.reflect.jvm.internal.impl.km.internal.extensions.MetadataExtensions { *; }
-keep class ** implements kotlin.reflect.jvm.internal.impl.resolve.ExternalOverridabilityCondition { *; }

# Vendor's optional AndroidX/Guava download bridge is not used: ARK ONE uses
# its own verified Transfer service. Require that unused code to be discarded.
-checkdiscard class com.google.ai.edge.litert.ModelProvider*
-checkdiscard class com.google.ai.edge.litert.ModelSelector*
-dontwarn androidx.lifecycle.Lifecycle
-dontwarn androidx.lifecycle.LifecycleCoroutineScope
-dontwarn androidx.lifecycle.LifecycleKt
-dontwarn androidx.lifecycle.LifecycleOwner
-dontwarn com.google.common.util.concurrent.ListenableFuture
-dontwarn kotlinx.coroutines.guava.ListenableFutureKt
# Optional source-level annotations; neither is a runtime dependency.
-dontwarn androidx.annotation.VisibleForTesting
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue

# ServiceLoader interface names (resource names) and retained providers.
-keep interface kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep interface kotlinx.coroutines.CoroutineExceptionHandler { *; }
-keep interface kotlin.reflect.jvm.internal.impl.builtins.BuiltInsLoader { *; }
-keep interface kotlin.reflect.jvm.internal.impl.km.internal.extensions.MetadataExtensions { *; }
-keep interface kotlin.reflect.jvm.internal.impl.resolve.ExternalOverridabilityCondition { *; }
