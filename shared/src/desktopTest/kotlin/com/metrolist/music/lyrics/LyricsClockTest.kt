package com.metrolist.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LyricsClockTest {
    private val frame = 16_666_667L

    /** The engine is polled every 200 ms and its own time moves in 250 ms steps, like libVLC's. */
    @Test
    fun followsAnEngineThatReportsInSteps() {
        val clock = LyricsClock(0L, 0L)
        var last = 0L
        for (i in 1L..1200L) {
            val now = i * frame
            val real = now / 1_000_000
            val reported = (real / 200 * 200) / 250 * 250
            val shown = clock.update(reported, playing = true, speed = 1f, nowNanos = now)
            assertTrue("never steps back: $last -> $shown", shown >= last)
            assertTrue("no jumps: $last -> $shown", shown - last < 60)
            assertTrue("on time at $real: $shown", abs(shown - real) < 60)
            last = shown
        }
    }

    @Test
    fun seeksAndPausesAreTakenOverAtOnce() {
        val clock = LyricsClock(60_000L, 0L)
        assertEquals(10_000L, clock.update(10_000L, playing = true, speed = 1f, nowNanos = frame))
        assertEquals(90_000L, clock.update(90_000L, playing = true, speed = 1f, nowNanos = 2 * frame))
        assertEquals(90_000L, clock.update(90_000L, playing = false, speed = 1f, nowNanos = 3 * frame))
        clock.jumpTo(5_000L, 4 * frame)
        assertEquals(5_033L, clock.update(5_000L, playing = true, speed = 2f, nowNanos = 5 * frame))
    }
}
