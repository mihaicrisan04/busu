# convex-mobile uses JNA over its Rust core; keep bindings
-keep class com.sun.jna.** { *; }
-keep class dev.convex.** { *; }

# JNA's desktop AWT helpers reference java.awt, which Android doesn't have
-dontwarn java.awt.Component
-dontwarn java.awt.GraphicsEnvironment
-dontwarn java.awt.HeadlessException
-dontwarn java.awt.Window

# Glance draws widgets through WorkManager, which creates its input merger by class name; WorkManager 2.7's
# own rule keeps only the class, and since AGP 9 that drops the constructor: widgets never draw
-keepclassmembers class * extends androidx.work.InputMerger { <init>(); }
