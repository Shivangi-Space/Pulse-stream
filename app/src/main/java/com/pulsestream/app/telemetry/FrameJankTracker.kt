package com.pulsestream.app.telemetry

import android.view.Choreographer
import kotlin.math.ceil

data class FrameStatsSnapshot(
    val totalFrames: Int = 0,
    val jankFrames: Int = 0,
    val severeJankFrames: Int = 0,
    val p95FrameMs: Double = 0.0
)

/**
 * Measures UI frame intervals via [Choreographer.FrameCallback] during active token streaming.
 *
 * Counts frames exceeding 16.67ms (60Hz budget) as jank and >33.33ms (2+ dropped frames)
 * as severe jank, and computes the p95 frame duration.
 */
class FrameJankTracker(
    private val jankThresholdMs: Double = 16.67,
    private val severeJankThresholdMs: Double = 33.33
) : FrameTracker {
    private var running = false
    private var lastFrameNanos: Long = 0L
    private val frameDurationsMs = ArrayList<Double>(256)
    private var jankCount = 0
    private var severeJankCount = 0

    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (lastFrameNanos != 0L) {
                val deltaMs = (frameTimeNanos - lastFrameNanos) / 1_000_000.0
                frameDurationsMs.add(deltaMs)
                if (deltaMs > jankThresholdMs) jankCount++
                if (deltaMs > severeJankThresholdMs) severeJankCount++
            }
            lastFrameNanos = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun start() {
        stop()
        frameDurationsMs.clear()
        jankCount = 0
        severeJankCount = 0
        lastFrameNanos = 0L
        running = true
        Choreographer.getInstance().postFrameCallback(callback)
    }

    override fun snapshot(): FrameStatsSnapshot {
        val total = frameDurationsMs.size
        if (total == 0) return FrameStatsSnapshot()
        val sorted = frameDurationsMs.sorted()
        val p95Index = (ceil(total * 0.95).toInt() - 1).coerceIn(0, total - 1)
        return FrameStatsSnapshot(
            totalFrames = total,
            jankFrames = jankCount,
            severeJankFrames = severeJankCount,
            p95FrameMs = sorted[p95Index]
        )
    }

    override fun stop(): FrameStatsSnapshot {
        val finalSnapshot = snapshot()
        running = false
        Choreographer.getInstance().removeFrameCallback(callback)
        return finalSnapshot
    }
}
