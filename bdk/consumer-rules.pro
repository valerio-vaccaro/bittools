# JNA and the bindings find each other by name at run time.
-keep class com.sun.jna.** { *; }
-keep class org.bitcoindevkit.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn java.awt.**
-dontwarn java.lang.ref.Cleaner**
