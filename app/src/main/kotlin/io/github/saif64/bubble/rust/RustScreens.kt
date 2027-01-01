package io.github.saif64.bubble.rust

/**
 * The screens, which are in Rust (`rust/src/host.rs`, ADR-018). Everything is called on the main thread. Like
 * [RustLibrary] it uses nothing of Android's, so the JVM tests can share it between their class loaders.
 */
internal object RustScreens {
    init {
        System.loadLibrary("bubble")
    }

    /** New screens, which ask [host] for what only Android can do. The answer names them in every other call. */
    external fun open(host: ScreenHost): Long

    external fun close(screens: Long)

    /** Tells them something: its number, and its values as [pack] writes them. False when they make no sense. */
    external fun tell(
        screens: Long,
        what: Int,
        args: ByteArray,
    ): Boolean

    /** Makes the frame for [nanos]. Answers with how many numbers it is; they are in [into] when they fit. */
    external fun frame(
        screens: Long,
        nanos: Long,
        into: IntArray,
    ): Int

    /** The last frame once more, for when it didn't fit. */
    external fun read(
        screens: Long,
        into: IntArray,
    ): Int

    /** A finger: 0 down, 1 moves, 2 up, 3 taken away. Answers with the text field it came down on, or [Long.MIN_VALUE]. */
    external fun touch(
        screens: Long,
        nanos: Long,
        what: Int,
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
    ): Long

    /** Where every list and page was left, for new screens to be told once Android has thrown Bubble out of memory. */
    external fun keep(screens: Long): ByteArray?

    /** Everything on screen that says or does something, for screen readers. */
    external fun said(screens: Long): ByteArray?

    /** Does what a screen reader asks of piece [which]: 0 a tap, 1 a long one, 2 on, 3 back, 4 set, from 10 its own actions. */
    external fun wish(
        screens: Long,
        which: Int,
        wish: Int,
        value: Float,
    ): Boolean

    /** What was tapped since the last time, or null. */
    external fun events(screens: Long): ByteArray?
}

/** What the screens ask of Android while they make a frame. Called from Rust by name (`proguard-rules.pro`). */
internal interface ScreenHost {
    /**
     * Lays [text] out and keeps it as [id]. [numbers] brings size, line height, letter spacing, width (negative without a
     * limit), weight, family, alignment, most lines, which part to cut and whether figures are equally wide. It takes
     * back width, height, first baseline, lines and whether anything was cut.
     */
    fun lay(
        id: Int,
        text: String,
        spans: IntArray?,
        numbers: IntArray,
    )

    /** The letter of text [id] at a point, counted in UTF-16, or -1. */
    fun letterAt(
        id: Int,
        x: Float,
        y: Float,
    ): Int

    /** Starts loading a picture about [px] wide as [id]; its size (width above height, 32 bits each) when it is there already. */
    fun load(
        id: Int,
        from: String,
        px: Int,
    ): Long

    /** Sets text field [id] up, and answers with its height at the width in [numbers]. */
    fun field(
        id: Int,
        text: String,
        hint: String,
        numbers: IntArray,
    ): Float
}
