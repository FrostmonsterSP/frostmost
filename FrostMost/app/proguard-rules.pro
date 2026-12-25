# R8 rules of the release build. A debug build is not shrunk, so a missing rule shows up only in
# a release APK: after a change here or in a class named below, check the release APK itself.

# Only unused code is removed. The names stay, because they are read outside the code: WorkManager
# stores worker class names, Gson writes field names to storage, and crash logs reach users.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# Gson creates these objects and fills their fields by reflection. R8 does not see that and would
# drop fields the code only reads. Stored profiles, backups and the core config depend on them.
-keep class pro.depworks.frostmost.dto.** { *; }
-keep class pro.depworks.frostmost.enums.** { *; }

# libhev-socks5-tunnel.so registers all four native methods by name in JNI_OnLoad. If even an unused
# one is missing, the library does not load and VPN mode does not start.
-keep class pro.depworks.frostmost.service.TProxyService {
    native <methods>;
}
