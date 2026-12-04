# Curry Chawal — app-level ProGuard/R8 rules.
#
# R8 is disabled in this project (isMinifyEnabled = false on both build
# types) so these rules are inert today; they are kept so enabling
# minification later does not strip anything.
#
# The native engine is reached only through JNI:
-keep class com.currychawal.engine.InferenceEngineImpl {
    public static synchronized * getInstance(android.content.Context);
    *;
}
# JNI method signatures must stay resolvable (the C++ side links against
# explicit Java_... symbols, so the class + method names cannot move).
-keepclasseswithmembers class com.currychawal.engine.InferenceEngineImpl {
    native <methods>;
}

# Coroutines / OkHttp ship their own consumer rules via META-INF; nothing
# extra is required.
