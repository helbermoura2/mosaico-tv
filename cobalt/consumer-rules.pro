# TizenTube Cobalt v2.0.2 embutido: nomes que o JNI da
# libchrobalt.so, o manifest e os META-INF/services chamam
# por nome nao podem ser ofuscados nem removidos pelo R8.
-keep class dev.cobalt.** { *; }
-keep class org.chromium.** { *; }
-keep class io.gh.reisxd.tizentube.cobalt.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class androidx.xr.** { *; }
-keep class * extends android.app.Activity { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends android.content.ContentProvider { *; }
-keep class * extends android.app.Application { *; }
-dontwarn dev.cobalt.**
-dontwarn org.chromium.**
-dontwarn com.google.android.gms.**
-dontwarn androidx.xr.**
-dontwarn kotlin.**
-dontwarn kotlinx.**
