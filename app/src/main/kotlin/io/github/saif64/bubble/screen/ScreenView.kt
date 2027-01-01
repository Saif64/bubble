package io.github.saif64.bubble.screen

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.Choreographer
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsAnimation
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.RustScreens
import io.github.saif64.bubble.rust.ScreenHost
import io.github.saif64.bubble.rust.pack

/** What the screens are told. The order is that of `Tell` in `rust/src/app/mod.rs`. */
internal enum class Tell { Window, Choices, Stack, State, Back, Typed, Entered, Focused, Picture, Tab, Kept }

/**
 * Bubble's screens, all of them in one view (ADR-018). Rust decides what is on them and how it moves; this gives it
 * the window, the fingers and the time, and draws what it writes down. Nothing runs while nothing changes.
 */
@SuppressLint("ViewConstructor")
internal class ScreenView(
    context: Context,
    /** What [keep] gave when Android threw Bubble out of memory. */
    kept: ByteArray? = null,
    /** Told what was tapped: the screen's key, what happened there, and its values. */
    private val onSaid: (String, Int, Answer) -> Unit,
) : ViewGroup(context) {
    private val faces = Typefaces(context)
    private val texts = TextLayouts(faces)
    private val pictures = Pictures(context.contentResolver) { id, bitmap -> tell(Tell.Picture, id, bitmap?.width, bitmap?.height) }
    private val fields = Fields(this, faces)
    private val drawing = Drawing(texts, pictures, fields::draw)
    private val reader = Reader(this, { screens }, fields::get)
    private val keys = Keys(this, reader, fields::get)
    private var screens =
        RustScreens.open(
            object : ScreenHost {
                override fun lay(
                    id: Int,
                    text: String,
                    spans: IntArray?,
                    numbers: IntArray,
                ) = texts.lay(id, text, spans, numbers)

                override fun letterAt(
                    id: Int,
                    x: Float,
                    y: Float,
                ) = texts.letterAt(id, x, y)

                override fun load(
                    id: Int,
                    from: String,
                    px: Int,
                ): Long {
                    pictures.load(id, from, px)
                    return 0
                }

                override fun field(
                    id: Int,
                    text: String,
                    hint: String,
                    numbers: IntArray,
                ) = fields.ask(id, text, hint, numbers)
            },
        )

    /** Whether Back does something on the screens; told when it changes. */
    var onWantsBack: (Boolean) -> Unit = {}
    private var wantsBack = false

    /** Told a part of a screen that Rust wanted as a picture. */
    var onDrawn: (Bitmap) -> Unit = {}

    private var frame = IntArray(FRAME)
    private var posted = false
    private var made = false
    private val onFrame =
        Choreographer.FrameCallback { nanos ->
            posted = false
            make(nanos)
        }
    private val wake = Runnable(::request)

    private val window = LongArray(11)
    private var keyboardMoves = false
    private var velocity: VelocityTracker? = null
    private val fastest = ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat()

    init {
        setWillNotDraw(false)
        // Made sense of in Rust, where anything unknown is left out.
        kept?.let { RustScreens.tell(screens, Tell.Kept.ordinal, it) }
        isFocusableInTouchMode = true
        // The ring Android draws round a focused view would be round the whole screen.
        defaultFocusHighlightEnabled = false
        setWindowInsetsAnimationCallback(
            object : WindowInsetsAnimation.Callback(DISPATCH_MODE_STOP) {
                override fun onPrepare(animation: WindowInsetsAnimation) {
                    if (animation.typeMask and WindowInsets.Type.ime() != 0) keyboardMoves = true
                }

                override fun onProgress(
                    insets: WindowInsets,
                    running: List<WindowInsetsAnimation>,
                ): WindowInsets {
                    keyboard(insets)
                    return insets
                }

                override fun onEnd(animation: WindowInsetsAnimation) {
                    if (animation.typeMask and WindowInsets.Type.ime() != 0) {
                        keyboardMoves = false
                        rootWindowInsets?.let(::keyboard)
                    }
                }
            },
        )
    }

    /** Tells the screens something. Values are texts, numbers, booleans, null, lists, and arrays of those one after another. */
    fun tell(
        what: Tell,
        vararg values: Any?,
    ) {
        if (screens == 0L) return
        val understood = RustScreens.tell(screens, what.ordinal, pack(*values))
        // Checked by the tests. On a phone, a screen that stays as it was beats one that closes.
        assert(understood) { "$what makes no sense" }
        request()
    }

    /** Shows the screens in the user's theme; [settings] may change at any time. [night] is the phone's own. */
    fun dress(
        settings: AppSettings,
        night: Boolean,
    ) {
        textScale = settings.textScale
        accent = settings.accent ?: Color.GRAY
        tell(
            Tell.Choices,
            night,
            settings.theme.ordinal,
            settings.accent,
            settings.theirBubble,
            settings.highContrast,
            (settings.textScale * 1000).toLong(),
        )
    }

    /** Asks for a frame, unless one is coming. */
    fun request() {
        if (posted || !isAttachedToWindow) return
        posted = true
        Choreographer.getInstance().postFrameCallback(onFrame)
    }

    private fun make(nanos: Long) {
        if (screens == 0L || width == 0) return
        val size = RustScreens.frame(screens, nanos, frame)
        if (size > frame.size) {
            frame = IntArray(size * 2)
            RustScreens.read(screens, frame)
        }
        made = true
        val changed = drawing.take(frame)
        var at = fields.place(frame, drawing.at)
        repeat(frame[at++]) { order(frame[at++], frame[at++]) }
        if (changed) {
            invalidate()
            reader.changed()
        }
        val back = frame[1] != 0
        if (back != wantsBack) {
            wantsBack = back
            onWantsBack(back)
        }
        removeCallbacks(wake)
        when (val next = frame[0]) {
            -1 -> Unit
            0 -> request()
            else -> postDelayed(wake, next.toLong())
        }
        hear()
    }

    private fun order(
        what: Int,
        value: Int,
    ) {
        when (what) {
            0 -> performHapticFeedback(value)
            1 -> fields.focus(value)
            2 -> fields.hideKeyboard()
            3 -> pictures.drop(value)
            4 -> drawing.copy(value)?.let(onDrawn)
        }
    }

    /** Passes on what was tapped. */
    private fun hear() {
        val events = RustScreens.events(screens) ?: return
        Answer(events).list { bytes() }.forEach { event ->
            val said = Answer(event)
            onSaid(said.text().orEmpty(), said.int() ?: 0, said)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        // The first frame is made for the first drawing, rather than one later.
        if (!made) make(System.nanoTime())
        drawing.draw(canvas)
        keys.draw(canvas, accent)
    }

    // The window.

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) = setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))

    /** The fields are put in their places by each frame. */
    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) = request()

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) = measured()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        measured()
    }

    /** The user's text size in Bubble, on top of the phone's. */
    var textScale = 1f
        set(value) {
            if (field == value) return
            field = value
            measured()
        }

    private fun measured() {
        val metrics = resources.displayMetrics
        val config = resources.configuration
        // The mockups are 300dp wide: everything is drawn bigger on a wider phone, and no more than 1.3 times.
        val scale = (config.smallestScreenWidthDp / MOCKUP_DP).coerceIn(1f, WIDEST)
        window[0] = width.toLong()
        window[1] = height.toLong()
        window[2] = (metrics.density * 1000).toLong()
        window[3] = (scale * 1000).toLong()
        window[4] = (config.fontScale * textScale * 1000).toLong()
        window[10] = if (android.animation.ValueAnimator.areAnimatorsEnabled()) 1 else 0
        tellWindow()
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        window[5] = bars.left.toLong()
        window[6] = bars.top.toLong()
        window[7] = bars.right.toLong()
        window[8] = bars.bottom.toLong()
        if (!keyboardMoves) window[9] = insets.getInsets(WindowInsets.Type.ime()).bottom.toLong()
        tellWindow()
        return insets
    }

    private fun keyboard(insets: WindowInsets) {
        val high = insets.getInsets(WindowInsets.Type.ime()).bottom.toLong()
        if (window[9] == high) return
        window[9] = high
        tellWindow()
    }

    private fun tellWindow() {
        if (width == 0) return
        // Thousandths; density, scale and text size are already.
        tell(Tell.Window, window.mapIndexed { i, v -> if (i in 2..4) v else v * 1000 }.toTypedArray())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestApplyInsets()
        request()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Choreographer.getInstance().removeFrameCallback(onFrame)
        removeCallbacks(wake)
        posted = false
    }

    /** Where every list and page is now, for the next view to start from. */
    fun keep(): ByteArray? = RustScreens.keep(screens)

    /** The screens are gone for good. */
    fun close() {
        pictures.close()
        RustScreens.close(screens)
        screens = 0
    }

    // Fingers.

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return false
        val field = touch(event, 0)
        // A text field handles its fingers itself: the cursor, a selection, its own scrolling.
        return fields[field.toInt()] == null || field == Long.MIN_VALUE
    }

    @SuppressLint("ClickableViewAccessibility") // Clicks are made by Rust; screen readers get theirs from [Reader].
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val tracker = velocity ?: VelocityTracker.obtain().also { velocity = it }
        tracker.addMovement(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                touch(event, 1)
            }

            // The first finger counts; when it leaves, that's the end of it.
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == 0) {
                    tracker.computeCurrentVelocity(1000, fastest)
                    touch(event, 2, tracker.getXVelocity(0), tracker.getYVelocity(0))
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                touch(event, 3)
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            tracker.recycle()
            velocity = null
        }
        return true
    }

    private fun touch(
        event: MotionEvent,
        what: Int,
        vx: Float = 0f,
        vy: Float = 0f,
    ): Long {
        val finger = event.findPointerIndex(0)
        if (finger < 0 && what == 1) return Long.MIN_VALUE
        val (x, y) = event.getX(finger.coerceAtLeast(0)) to event.getY(finger.coerceAtLeast(0))
        return RustScreens.touch(screens, event.eventTime * 1_000_000, what, x, y, vx, vy).also { request() }
    }

    // A keyboard with keys. The text fields come first.

    private var accent = Color.GRAY

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = super.dispatchKeyEvent(event) || keys.press(event)

    /** Puts [words] in the message being written, where its cursor is. */
    fun insert(words: String) = fields.insert(words)

    /** A back swipe or press: 0 it starts, 1 it goes on, 2 it is let go, 3 it is taken back. */
    fun back(
        phase: Int,
        share: Float = 0f,
    ) = tell(Tell.Back, phase, (share * 1000).toLong())

    // Text fields draw inside the screens: when one changes, so does the layer it is in.

    override fun onDescendantInvalidated(
        child: View,
        target: View,
    ) {
        super.onDescendantInvalidated(child, target)
        drawing.redrawFields()
        // Android only draws the field itself again, in a picture of its own that isn't used here.
        invalidate()
    }

    /** A field that grew or shrank asks for a layout; the next frame sees to it. */
    override fun requestLayout() {
        super.requestLayout()
        request()
    }

    // Screen readers.

    override fun getAccessibilityNodeProvider() = reader

    override fun dispatchHoverEvent(event: MotionEvent): Boolean = reader.hover(event) || super.dispatchHoverEvent(event)

    private companion object {
        /** Numbers in a frame; more room is made when one needs it. */
        const val FRAME = 16_384
        const val MOCKUP_DP = 300f
        const val WIDEST = 1.3f
    }
}
