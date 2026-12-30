# Keep the JNI bridge's native methods; R8 is off for this demo, but be explicit.
-keepclasseswithmembernames class com.example.neuttsdemo.** { native <methods>; }