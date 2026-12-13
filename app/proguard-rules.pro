# Keep JNA & UniFFI FFI structs/interfaces intact under R8
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * implements com.sun.jna.Callback { *; }
-keep class * extends com.sun.jna.Structure {
    <fields>;
    <methods>;
}
-keepclassmembers class * extends com.sun.jna.Structure {
    @com.sun.jna.Structure$FieldOrder <fields>;
}

-keep class dlxs.cloude.r50i.UniffiLib { *; }
-keep class dlxs.cloude.r50i.UniffiLib$** { *; }
-keep class dlxs.cloude.r50i.RustBuffer { *; }
-keep class dlxs.cloude.r50i.RustBuffer$** { *; }
-keep class dlxs.cloude.r50i.RustBufferByReference { *; }
-keep class dlxs.cloude.r50i.UniffiRustCallStatus { *; }
-keep class dlxs.cloude.r50i.UniffiRustCallStatus$** { *; }
-keep class dlxs.cloude.r50i.ForeignBytes { *; }
-keep class dlxs.cloude.r50i.ForeignBytes$** { *; }
-keep class dlxs.cloude.r50i.UniffiForeignFuture* { *; }

-dontwarn java.awt.**
-dontwarn javax.naming.**
-dontwarn com.sun.jna.**
