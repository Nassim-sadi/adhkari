package com.ns.adhkari.perf

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

@Immutable
data class FrameSample(
    val totalMs: Float,
    val uiMs: Float,
    val renderMs: Float,
    val isJanky: Boolean,
    val isSevere: Boolean
)

@Immutable
data class FrameStatsSnapshot(
    val refreshRateHz: Float = 60f,
    val budgetMs: Float = 16.67f,
    val liveFps: Int = 0,
    val isIdle: Boolean = true,
    val totalFrames: Int = 0,
    val jankyFrames: Int = 0,
    val severeJankFrames: Int = 0,
    val avgTotalMs: Float = 0f,
    val p95TotalMs: Float = 0f,
    val avgUiMs: Float = 0f,
    val avgRenderMs: Float = 0f,
    val maxTotalMs: Float = 0f,
    val recentSamples: List<FrameSample> = emptyList()
) {
    val jankPercent: Float
        get() = if (totalFrames == 0) 0f else (jankyFrames * 100f) / totalFrames
}

@Immutable
data class BenchmarkSummary(
    val id: String,
    val titleAr: String,
    val durationSeconds: Float,
    val refreshRateHz: Float,
    val budgetMs: Float,
    val totalFrames: Int,
    val effectiveFps: Float,
    val jankyFrames: Int,
    val severeJankFrames: Int,
    val p50TotalMs: Float,
    val p95TotalMs: Float,
    val avgUiMs: Float,
    val p95UiMs: Float,
    val avgRenderMs: Float,
    val maxTotalMs: Float,
    val samples: List<FrameSample>
) {
    val jankPercent: Float
        get() = if (totalFrames == 0) 0f else (jankyFrames * 100f) / totalFrames

    val bottleneckLabelAr: String
        get() = when {
            jankPercent < 5f && p95TotalMs <= budgetMs * 1.15f -> "سلس ومستقر"
            avgUiMs >= avgRenderMs * 1.35f -> "ضغط على معالجة الواجهة (UI Thread)"
            avgRenderMs > avgUiMs * 1.35f -> "ضغط على الرسم/المحاكي (RenderThread/GPU)"
            else -> "ضغط مشترك بين الواجهة والرسم"
        }
}

/**
 * Thread-safe pure Kotlin aggregator for Android FrameMetrics timings.
 * Separated from Android Window APIs so it can be unit-tested deterministically on JVM.
 */
class FrameTimingAccumulator(
    refreshRateHz: Float = 60f,
    private val maxHistorySamples: Int = 48
) {
    val refreshRateHz: Float = if (refreshRateHz in 30f..240f) refreshRateHz else 60f
    val budgetMs: Float = 1000f / this.refreshRateHz

    private val lock = Any()
    private val recentTimestampsNs = ArrayDeque<Long>(128)
    private val recentHistory = ArrayDeque<FrameSample>(maxHistorySamples + 1)
    private val benchmarkSamples = mutableListOf<FrameSample>()
    private var recordingBenchmark = false
    private var benchmarkStartNs = 0L

    private var totalFrames = 0
    private var jankyFrames = 0
    private var severeJankFrames = 0
    private var maxTotalMs = 0f
    private var lastFrameNs = 0L

    fun recordFrame(
        totalNs: Long,
        uiNs: Long,
        renderNs: Long,
        timestampNs: Long
    ) {
        val safeUiNs = uiNs.coerceAtLeast(0L)
        val safeRenderNs = renderNs.coerceAtLeast(0L)
        val safeTotalNs = if (totalNs > 0L) totalNs else (safeUiNs + safeRenderNs)
        if (safeTotalNs <= 0L) return

        val totalMs = safeTotalNs / 1_000_000f
        val uiMs = safeUiNs / 1_000_000f
        val renderMs = safeRenderNs / 1_000_000f
        val isJanky = totalMs > budgetMs
        val isSevere = totalMs > budgetMs * 2f
        val sample = FrameSample(
            totalMs = totalMs,
            uiMs = uiMs,
            renderMs = renderMs,
            isJanky = isJanky,
            isSevere = isSevere
        )

        synchronized(lock) {
            totalFrames++
            if (isJanky) jankyFrames++
            if (isSevere) severeJankFrames++
            if (totalMs > maxTotalMs) maxTotalMs = totalMs
            lastFrameNs = timestampNs

            recentTimestampsNs.addLast(timestampNs)
            val cutoff = timestampNs - 1_000_000_000L
            while (recentTimestampsNs.isNotEmpty() && recentTimestampsNs.first() < cutoff) {
                recentTimestampsNs.removeFirst()
            }

            if (recentHistory.size >= maxHistorySamples) {
                recentHistory.removeFirst()
            }
            recentHistory.addLast(sample)

            if (recordingBenchmark) {
                benchmarkSamples.add(sample)
            }
        }
    }

    fun startBenchmark(nowNs: Long) {
        synchronized(lock) {
            benchmarkSamples.clear()
            benchmarkStartNs = nowNs
            recordingBenchmark = true
        }
    }

    fun stopBenchmark(id: String, titleAr: String, nowNs: Long): BenchmarkSummary {
        val captured: List<FrameSample>
        val durationNs: Long
        synchronized(lock) {
            recordingBenchmark = false
            captured = benchmarkSamples.toList()
            durationNs = (nowNs - benchmarkStartNs).coerceAtLeast(1_000_000L)
            benchmarkSamples.clear()
        }
        return summarizeBenchmark(
            id = id,
            titleAr = titleAr,
            durationSeconds = durationNs / 1_000_000_000f,
            samples = captured
        )
    }

    fun summarizeBenchmark(
        id: String,
        titleAr: String,
        durationSeconds: Float,
        samples: List<FrameSample>
    ): BenchmarkSummary {
        val safeDuration = durationSeconds.coerceAtLeast(0.05f)
        if (samples.isEmpty()) {
            return BenchmarkSummary(
                id = id,
                titleAr = titleAr,
                durationSeconds = safeDuration,
                refreshRateHz = refreshRateHz,
                budgetMs = budgetMs,
                totalFrames = 0,
                effectiveFps = 0f,
                jankyFrames = 0,
                severeJankFrames = 0,
                p50TotalMs = 0f,
                p95TotalMs = 0f,
                avgUiMs = 0f,
                p95UiMs = 0f,
                avgRenderMs = 0f,
                maxTotalMs = 0f,
                samples = emptyList()
            )
        }

        val sortedTotals = samples.map { it.totalMs }.sorted()
        val sortedUi = samples.map { it.uiMs }.sorted()
        val jankCount = samples.count { it.isJanky }
        val severeCount = samples.count { it.isSevere }
        val avgUi = samples.sumOf { it.uiMs.toDouble() }.toFloat() / samples.size
        val avgRender = samples.sumOf { it.renderMs.toDouble() }.toFloat() / samples.size
        val downsampled = if (samples.size <= 48) {
            samples
        } else {
            val step = samples.size.toFloat() / 48f
            List(48) { idx -> samples[(idx * step).toInt().coerceIn(0, samples.lastIndex)] }
        }

        return BenchmarkSummary(
            id = id,
            titleAr = titleAr,
            durationSeconds = safeDuration,
            refreshRateHz = refreshRateHz,
            budgetMs = budgetMs,
            totalFrames = samples.size,
            effectiveFps = (samples.size / safeDuration).coerceAtMost(refreshRateHz),
            jankyFrames = jankCount,
            severeJankFrames = severeCount,
            p50TotalMs = percentile(sortedTotals, 0.50f),
            p95TotalMs = percentile(sortedTotals, 0.95f),
            avgUiMs = avgUi,
            p95UiMs = percentile(sortedUi, 0.95f),
            avgRenderMs = avgRender,
            maxTotalMs = sortedTotals.last(),
            samples = downsampled
        )
    }

    fun snapshot(nowNs: Long): FrameStatsSnapshot {
        synchronized(lock) {
            val cutoff = nowNs - 1_000_000_000L
            while (recentTimestampsNs.isNotEmpty() && recentTimestampsNs.first() < cutoff) {
                recentTimestampsNs.removeFirst()
            }
            val isIdle = lastFrameNs == 0L || (nowNs - lastFrameNs) > 500_000_000L
            val liveFps = if (isIdle || recentTimestampsNs.isEmpty()) {
                0
            } else {
                val spanNs = (nowNs - recentTimestampsNs.first()).coerceAtLeast(250_000_000L)
                val computed = (recentTimestampsNs.size * 1_000_000_000.0 / spanNs).roundToInt()
                computed.coerceIn(1, refreshRateHz.roundToInt())
            }

            val historyList = recentHistory.toList()
            val avgTotal = if (historyList.isEmpty()) 0f else historyList.sumOf { it.totalMs.toDouble() }.toFloat() / historyList.size
            val avgUi = if (historyList.isEmpty()) 0f else historyList.sumOf { it.uiMs.toDouble() }.toFloat() / historyList.size
            val avgRender = if (historyList.isEmpty()) 0f else historyList.sumOf { it.renderMs.toDouble() }.toFloat() / historyList.size
            val p95Total = if (historyList.isEmpty()) 0f else percentile(historyList.map { it.totalMs }.sorted(), 0.95f)

            return FrameStatsSnapshot(
                refreshRateHz = refreshRateHz,
                budgetMs = budgetMs,
                liveFps = liveFps,
                isIdle = isIdle,
                totalFrames = totalFrames,
                jankyFrames = jankyFrames,
                severeJankFrames = severeJankFrames,
                avgTotalMs = avgTotal,
                p95TotalMs = p95Total,
                avgUiMs = avgUi,
                avgRenderMs = avgRender,
                maxTotalMs = maxTotalMs,
                recentSamples = historyList
            )
        }
    }

    fun resetSession() {
        synchronized(lock) {
            recentTimestampsNs.clear()
            recentHistory.clear()
            totalFrames = 0
            jankyFrames = 0
            severeJankFrames = 0
            maxTotalMs = 0f
            lastFrameNs = 0L
        }
    }

    private fun percentile(sorted: List<Float>, p: Float): Float {
        if (sorted.isEmpty()) return 0f
        val index = ((sorted.size - 1) * p).roundToInt().coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }
}

/**
 * Attaches a Window.OnFrameMetricsAvailableListener on a dedicated background HandlerThread
 * so frame timing diagnostics never contend with the main UI thread.
 */
class FrameMetricsSession(private val activity: Activity) {
    private val accumulator = FrameTimingAccumulator(refreshRateHz = resolveRefreshRate(activity))
    private val _stats = MutableStateFlow(accumulator.snapshot(System.nanoTime()))
    val stats: StateFlow<FrameStatsSnapshot> = _stats.asStateFlow()

    private var handlerThread: HandlerThread? = null
    private var listener: Window.OnFrameMetricsAvailableListener? = null
    private var attached = false

    fun start() {
        if (attached) return
        val thread = HandlerThread("AdhkariFrameMetrics").apply { start() }
        val handler = Handler(thread.looper)
        val frameListener = Window.OnFrameMetricsAvailableListener { _, frameMetrics, _ ->
            val totalNs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
            val uiNs = frameMetrics.getMetric(FrameMetrics.INPUT_HANDLING_DURATION).coerceAtLeast(0L) +
                frameMetrics.getMetric(FrameMetrics.ANIMATION_DURATION).coerceAtLeast(0L) +
                frameMetrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION).coerceAtLeast(0L) +
                frameMetrics.getMetric(FrameMetrics.DRAW_DURATION).coerceAtLeast(0L)
            val renderNs = frameMetrics.getMetric(FrameMetrics.SYNC_DURATION).coerceAtLeast(0L) +
                frameMetrics.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION).coerceAtLeast(0L) +
                frameMetrics.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION).coerceAtLeast(0L)
            accumulator.recordFrame(
                totalNs = totalNs,
                uiNs = uiNs,
                renderNs = renderNs,
                timestampNs = System.nanoTime()
            )
        }
        activity.window.addOnFrameMetricsAvailableListener(frameListener, handler)
        handlerThread = thread
        listener = frameListener
        attached = true
    }

    fun refreshSnapshot() {
        _stats.value = accumulator.snapshot(System.nanoTime())
    }

    fun startBenchmark() {
        accumulator.startBenchmark(System.nanoTime())
    }

    fun stopBenchmark(id: String, titleAr: String): BenchmarkSummary {
        val summary = accumulator.stopBenchmark(id, titleAr, System.nanoTime())
        refreshSnapshot()
        return summary
    }

    fun resetStats() {
        accumulator.resetSession()
        refreshSnapshot()
    }

    fun stop() {
        if (!attached) return
        listener?.let {
            runCatching { activity.window.removeOnFrameMetricsAvailableListener(it) }
        }
        handlerThread?.quitSafely()
        listener = null
        handlerThread = null
        attached = false
    }

    companion object {
        fun resolveRefreshRate(activity: Activity): Float {
            val rate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display?.refreshRate ?: 60f
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay?.refreshRate ?: 60f
            }
            return if (rate in 30f..240f) rate else 60f
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
