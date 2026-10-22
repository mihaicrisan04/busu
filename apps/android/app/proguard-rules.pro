# convex-mobile uses JNA over its Rust core; keep bindings
-keep class com.sun.jna.** { *; }
-keep class dev.convex.** { *; }

# JNA's desktop AWT helpers reference java.awt, which Android doesn't have
-dontwarn java.awt.Component
-dontwarn java.awt.GraphicsEnvironment
-dontwarn java.awt.HeadlessException
-dontwarn java.awt.Window
