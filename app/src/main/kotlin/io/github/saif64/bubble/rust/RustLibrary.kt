package io.github.saif64.bubble.rust

/**
 * The one door to the Rust code in `rust/` (ADR-017). It uses nothing of Android's or Bubble's, so the JVM tests can
 * share it between their class loaders: a native library loads into only one.
 */
internal object RustLibrary {
    init {
        System.loadLibrary("bubble")
    }

    /** Null when [args] are malformed or the reading failed. Never throws. */
    external fun call(
        call: Int,
        args: ByteArray,
    ): ByteArray?
}
