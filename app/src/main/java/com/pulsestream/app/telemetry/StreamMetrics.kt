package com.pulsestream.app.telemetry

/**
 * Per-response streaming & rendering performance telemetry.
 */
data class StreamMetrics(
    val ttftMs: Long? = null,
    val totalDurationMs: Long = 0L,
    val chunkCount: Int = 0,
    val estimatedTokens: Int = 0,
    val tokensPerSecond: Double = 0.0,
    val totalFrames: Int = 0,
    val jankFrames: Int = 0,
    val severeJankFrames: Int = 0,
    val p95FrameMs: Double = 0.0,
    val coalescingEnabled: Boolean = true,
    val modeLabel: String = "Simulated SSE"
) {
    val jankRatePercent: Double
        get() = if (totalFrames == 0) 0.0 else (jankFrames * 100.0) / totalFrames
}

interface FrameTracker {
    fun start()
    fun snapshot(): FrameStatsSnapshot
    fun stop(): FrameStatsSnapshot
}

object NoOpFrameTracker : FrameTracker {
    override fun start() = Unit
    override fun snapshot(): FrameStatsSnapshot = FrameStatsSnapshot()
    override fun stop(): FrameStatsSnapshot = FrameStatsSnapshot()
}
