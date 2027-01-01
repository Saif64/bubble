# Called from Rust by name (rust/src/host.rs).
-keepclassmembers class * implements io.github.saif64.bubble.rust.ScreenHost {
    void lay(int, java.lang.String, int[], int[]);
    int letterAt(int, float, float);
    long load(int, java.lang.String, int);
    float field(int, java.lang.String, java.lang.String, int[]);
}
-keepnames class io.github.saif64.bubble.rust.ScreenHost
