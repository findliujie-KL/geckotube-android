package com.harmotube.android

/** Counts completed taps. Only the opening pair needs Android's double-tap proximity. */
internal class SeekTapSeries(private val doubleTapMs: Long, private val doubleTapSlop: Int) {
    companion object { const val CONTINUE_MS = 800L }

    private var side = 0
    private var taps = 0
    private var lastUp = 0L
    private var firstX = 0f
    private var firstY = 0f

    fun continues(direction: Int, downTime: Long, x: Float, y: Float): Boolean {
        if (direction == 0 || direction != side || taps == 0) return false
        val limit = if (taps == 1) doubleTapMs else CONTINUE_MS
        if (downTime - lastUp !in 0..limit) return false
        val dx = x - firstX
        val dy = y - firstY
        return taps > 1 || dx * dx + dy * dy <= doubleTapSlop.toFloat() * doubleTapSlop
    }

    fun finish(direction: Int, upTime: Long, x: Float, y: Float): Int {
        taps++
        side = direction
        lastUp = upTime
        if (taps == 1) { firstX = x; firstY = y }
        return taps - 1
    }

    fun reset() { taps = 0; side = 0 }
}
