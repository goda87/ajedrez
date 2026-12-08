# Release shrinking rules for the Android app. Libraries ship their own consumer rules (kotlinx.serialization,
# Ktor, Compose); add app-specific keeps here.

# Ktor references JVM classes that do not exist on Android.
-dontwarn java.lang.management.**
-dontwarn org.slf4j.**
