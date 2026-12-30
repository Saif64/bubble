package io.github.saif64.bubble

import android.os.Process
import android.os.SystemClock
import android.util.Log

/** Measuring only: when things happen after the process starts, or after the app comes back. */
object PerfLog {
    @Volatile var base = Process.getStartUptimeMillis()

    fun mark(what: String) = Log.i("bubbleperf", "@${SystemClock.uptimeMillis() - base} $what [${Thread.currentThread().name.take(18)}]")

    inline fun <T> time(
        what: String,
        block: () -> T,
    ): T {
        val a = SystemClock.uptimeMillis()
        val c = SystemClock.currentThreadTimeMillis()
        return block().also { mark("$what took ${SystemClock.uptimeMillis() - a} ms, cpu ${SystemClock.currentThreadTimeMillis() - c}") }
    }
}
