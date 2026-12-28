package com.metrolist.music.lyrics

import kotlin.math.abs

/**
 * DESKTOP: the engine reports its position only every 200 ms, in uneven steps. This clock runs on
 * between two reports, follows small corrections forward gently and never steps back for them, so
 * words light up on time and sweep instead of jumping. Seeks and stalls are taken over at once.
 */
class LyricsClock(playerPos: Long, nowNanos: Long) {
    private var position = playerPos.toDouble()
    private var lastPlayerPos = playerPos
    private var lastNanos = nowNanos

    fun update(playerPos: Long, playing: Boolean, speed: Float, nowNanos: Long): Long {
        val passed = ((nowNanos - lastNanos) / 1_000_000.0).coerceIn(0.0, 100.0)
        lastNanos = nowNanos
        if (playing) position += passed * speed.coerceAtLeast(0.1f)
        if (playerPos != lastPlayerPos) {
            val diff = playerPos - position
            if (playerPos < lastPlayerPos - 50L || abs(diff) > 300.0 || diff > 50.0) {
                position = playerPos.toDouble()
            } else if (diff > 0.0) {
                position += diff * 0.25
            }
            lastPlayerPos = playerPos
        } else if (!playing) {
            position = playerPos.toDouble()
        }
        return position.toLong()
    }

    /** The user drags the seek bar: follow it exactly. */
    fun jumpTo(position: Long, nowNanos: Long) {
        this.position = position.toDouble()
        lastPlayerPos = position
        lastNanos = nowNanos
    }
}
