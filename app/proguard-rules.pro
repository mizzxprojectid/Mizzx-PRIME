# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Shizuku UserService berjalan di proses terpisah dan dimuat lewat nama kelas.
# Jangan sampai di-obfuscate / dibuang kalau minify diaktifkan.
-keep class com.example.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }

# Conscrypt (TLS 1.3 Wireless ADB & exportKeyingMaterial)
-keep class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**

# BouncyCastle (Ed25519 LicenseVerifier & X.509 AdbKeyManager)
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# Kotlinx Serialization (PrimeStore JSON & Navigation Routes)
-keepattributes *Annotation*,InnerClasses,Signature
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}
