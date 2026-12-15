package com.ns.adhkari.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ns.adhkari.model.AppSettings
import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.perf.BenchmarkSummary
import com.ns.adhkari.perf.FrameMetricsSession
import com.ns.adhkari.perf.FrameSample
import com.ns.adhkari.perf.FrameStatsSnapshot
import com.ns.adhkari.ui.components.DhikrCard
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.tabularNumbers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.sin

private enum class ActiveBenchmarkType(val id: String, val titleAr: String) {
    SCROLL("scroll_dhikr_list", "تمرير قائمة الأذكار (30 بطاقة)"),
    TAP("rapid_dhikr_tap", "النقر السريع وتحديث العداد"),
    MOTION("continuous_motion", "الحركة المستمرة ومؤشر التقدم")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerformanceTestScreen(
    sampleItems: List<DhikrItem>,
    settings: AppSettings,
    frameSession: FrameMetricsSession?,
    statsFlow: StateFlow<FrameStatsSnapshot>,
    hudEnabled: Boolean,
    onToggleHud: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val stats by statsFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val scrollBenchmarkListState = rememberLazyListState()

    var activeBenchmark by remember { mutableStateOf<ActiveBenchmarkType?>(null) }
    var benchmarkResults by remember { mutableStateOf<List<BenchmarkSummary>>(emptyList()) }
    var tapTestRemaining by remember { mutableIntStateOf(60) }
    var motionProgress by remember { mutableFloatStateOf(0f) }

    val stageItems = remember(sampleItems) {
        if (sampleItems.isNotEmpty()) {
            sampleItems
        } else {
            List(15) { idx ->
                DhikrItem(
                    id = "perf_item_$idx",
                    period = "morning",
                    title = "ذكر اختباري ${idx + 1}",
                    arabic = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
                    arabicPlain = "سبحان الله وبحمده سبحان الله العظيم",
                    reference = "متفق عليه",
                    targetCount = 3,
                    sortOrder = idx + 1
                )
            }
        }
    }

    val tapSampleItem = remember(stageItems) {
        stageItems.first().copy(id = "perf_tap_card", targetCount = 60, title = "اختبار استجابة النقر السريع")
    }

    fun recordResult(summary: BenchmarkSummary) {
        benchmarkResults = listOf(summary) + benchmarkResults.filterNot { it.id == summary.id }
    }

    fun runScrollBenchmark() {
        if (activeBenchmark != null) return
        scope.launch {
            activeBenchmark = ActiveBenchmarkType.SCROLL
            frameSession?.startBenchmark()
            scrollBenchmarkListState.scrollToItem(0)

            val startNs = System.nanoTime()
            var lastNs = startNs
            val durationNs = 3_600_000_000L
            var direction = 1f

            while (System.nanoTime() - startNs < durationNs) {
                withFrameNanos { frameNs ->
                    val dtSec = ((frameNs - lastNs).coerceIn(1_000_000L, 50_000_000L)) / 1_000_000_000f
                    lastNs = frameNs
                    val deltaPx = 1150f * dtSec * direction
                    val consumed = scrollBenchmarkListState.dispatchRawDelta(deltaPx)
                    if (kotlin.math.abs(consumed) < 0.5f) {
                        direction = -direction
                    }
                }
            }

            val summary = frameSession?.stopBenchmark(
                id = ActiveBenchmarkType.SCROLL.id,
                titleAr = ActiveBenchmarkType.SCROLL.titleAr
            )
            if (summary != null) recordResult(summary)
            activeBenchmark = null
        }
    }

    fun runTapBenchmark() {
        if (activeBenchmark != null) return
        scope.launch {
            activeBenchmark = ActiveBenchmarkType.TAP
            tapTestRemaining = 60
            frameSession?.startBenchmark()

            repeat(55) {
                withFrameNanos { }
                tapTestRemaining = (tapTestRemaining - 1).coerceAtLeast(1)
                delay(48)
            }

            val summary = frameSession?.stopBenchmark(
                id = ActiveBenchmarkType.TAP.id,
                titleAr = ActiveBenchmarkType.TAP.titleAr
            )
            if (summary != null) recordResult(summary)
            activeBenchmark = null
        }
    }

    fun runMotionBenchmark() {
        if (activeBenchmark != null) return
        scope.launch {
            activeBenchmark = ActiveBenchmarkType.MOTION
            frameSession?.startBenchmark()

            val startNs = System.nanoTime()
            val durationNs = 3_200_000_000L
            while (System.nanoTime() - startNs < durationNs) {
                withFrameNanos { frameNs ->
                    val elapsedSec = (frameNs - startNs) / 1_000_000_000f
                    motionProgress = ((sin(elapsedSec * 3.5) + 1.0) / 2.0).toFloat()
                }
            }

            val summary = frameSession?.stopBenchmark(
                id = ActiveBenchmarkType.MOTION.id,
                titleAr = ActiveBenchmarkType.MOTION.titleAr
            )
            if (summary != null) recordResult(summary)
            activeBenchmark = null
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("مختبر الأداء والسلاسة", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "قياس حقيقي للإطارات وزمن المعالجة",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("perf_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            frameSession?.resetStats()
                            benchmarkResults = emptyList()
                        },
                        modifier = Modifier.testTag("perf_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "تصفير القياسات"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "live_metrics_card") {
                LiveFrameStatsCard(
                    stats = stats,
                    hudEnabled = hudEnabled,
                    onToggleHud = onToggleHud
                )
            }

            item(key = "benchmark_controls_card") {
                BenchmarkControlsCard(
                    activeBenchmark = activeBenchmark,
                    onRunScroll = ::runScrollBenchmark,
                    onRunTap = ::runTapBenchmark,
                    onRunMotion = ::runMotionBenchmark
                )
            }

            item(key = "benchmark_stage_card") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, AdhkariThemeTokens.colors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = activeBenchmark?.titleAr ?: "منصة الاختبار التفاعلية",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        when (activeBenchmark) {
                            ActiveBenchmarkType.TAP -> {
                                DhikrCard(
                                    item = tapSampleItem,
                                    remaining = tapTestRemaining,
                                    settings = settings,
                                    onTapCount = {
                                        tapTestRemaining = (tapTestRemaining - 1).coerceAtLeast(0)
                                    }
                                )
                            }

                            ActiveBenchmarkType.MOTION -> {
                                val translateOffset = (motionProgress - 0.5f) * 140f
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .size(120.dp)
                                            .graphicsLayer {
                                                translationX = translateOffset
                                                val scale = 0.92f + (motionProgress * 0.16f)
                                                scaleX = scale
                                                scaleY = scale
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(
                                                progress = { motionProgress },
                                                modifier = Modifier.size(84.dp),
                                                strokeWidth = 6.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "${(motionProgress * 100).toInt()}%",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            else -> {
                                LazyColumn(
                                    state = scrollBenchmarkListState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(270.dp)
                                        .testTag("perf_scroll_stage"),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    itemsIndexed(
                                        items = stageItems,
                                        key = { idx, item -> "${item.id}_$idx" },
                                        contentType = { _, _ -> "perf_dhikr_card" }
                                    ) { _, item ->
                                        DhikrCard(
                                            item = item,
                                            remaining = item.targetCount,
                                            settings = settings,
                                            onTapCount = {}
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (benchmarkResults.isNotEmpty()) {
                item(key = "results_header") {
                    Text(
                        text = "نتائج الاختبارات",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                itemsIndexed(
                    items = benchmarkResults,
                    key = { _, item -> item.id }
                ) { _, result ->
                    BenchmarkResultCard(summary = result)
                }
            }
        }
    }
}

@Composable
private fun LiveFrameStatsCard(
    stats: FrameStatsSnapshot,
    hudEnabled: Boolean,
    onToggleHud: (Boolean) -> Unit
) {
    val tokens = AdhkariThemeTokens.colors
    val doneAccent = tokens.success
    val fpsColor = when {
        stats.isIdle -> doneAccent
        stats.p95TotalMs <= stats.budgetMs * 1.1f -> doneAccent
        stats.p95TotalMs <= stats.budgetMs * 1.75f -> tokens.warning
        else -> MaterialTheme.colorScheme.error
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tokens.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Speed,
                        contentDescription = null,
                        tint = fpsColor
                    )
                    Column {
                        Text(
                            text = if (stats.isIdle) "الشاشة ثابتة (Idle)" else "${stats.liveFps} FPS",
                            style = MaterialTheme.typography.titleLarge.tabularNumbers,
                            fontWeight = FontWeight.Bold,
                            color = fpsColor
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "الشاشة: %.0f Hz • الحد المثالي: %.1f ms",
                                stats.refreshRateHz,
                                stats.budgetMs
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (stats.jankyFrames == 0) tokens.successContainer else tokens.warningContainer
                ) {
                    Text(
                        text = String.format(Locale.US, "Jank %.1f%%", stats.jankPercent),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (stats.jankyFrames == 0) doneAccent else tokens.warning,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            FrameTimingBarsChart(
                samples = stats.recentSamples,
                budgetMs = stats.budgetMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "معالجة الواجهة (UI)",
                    value = String.format(Locale.US, "%.1f ms", stats.avgUiMs),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "الرسم (GPU/Render)",
                    value = String.format(Locale.US, "%.1f ms", stats.avgRenderMs),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "إطارات متأخرة (P95)",
                    value = String.format(Locale.US, "%.1f ms", stats.p95TotalMs),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "إجمالي الإطارات",
                    value = "${stats.totalFrames}",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "إطارات متساقطة",
                    value = "${stats.jankyFrames}",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "أعلى تأخير",
                    value = String.format(Locale.US, "%.1f ms", stats.maxTotalMs),
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إظهار مؤشر FPS العائم في كل الشاشات",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = "راقب الإطارات وزمن UI أثناء التصفح والتسبيح",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = hudEnabled,
                    onCheckedChange = onToggleHud,
                    modifier = Modifier.testTag("toggle_live_fps_hud_switch")
                )
            }
        }
    }
}

@Composable
private fun BenchmarkControlsCard(
    activeBenchmark: ActiveBenchmarkType?,
    onRunScroll: () -> Unit,
    onRunTap: () -> Unit,
    onRunMotion: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, AdhkariThemeTokens.colors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "تشغيل اختبارات الضغط التلقائية",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "تقيس هذه الاختبارات استجابة Compose الفعلية على المحاكي أو الهاتف وتحدد إن كان التأخير من UI Thread أو RenderThread.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            BenchmarkActionButton(
                icon = Icons.Outlined.SwipeVertical,
                label = "اختبار تمرير قائمة الأذكار (3.6 ث)",
                isRunning = activeBenchmark == ActiveBenchmarkType.SCROLL,
                enabled = activeBenchmark == null,
                onClick = onRunScroll,
                testTag = "run_scroll_benchmark_button"
            )
            BenchmarkActionButton(
                icon = Icons.Outlined.TouchApp,
                label = "اختبار النقر السريع وتحديث العداد (3 ث)",
                isRunning = activeBenchmark == ActiveBenchmarkType.TAP,
                enabled = activeBenchmark == null,
                onClick = onRunTap,
                testTag = "run_tap_benchmark_button"
            )
            BenchmarkActionButton(
                icon = Icons.Outlined.Animation,
                label = "اختبار الحركة والانتقال المستمر (3.2 ث)",
                isRunning = activeBenchmark == ActiveBenchmarkType.MOTION,
                enabled = activeBenchmark == null,
                onClick = onRunMotion,
                testTag = "run_motion_benchmark_button"
            )
        }
    }
}

@Composable
private fun BenchmarkActionButton(
    icon: ImageVector,
    label: String,
    isRunning: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Icon(
            imageVector = if (isRunning) Icons.Outlined.Speed else icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = if (isRunning) "جاري القياس..." else label, modifier = Modifier.weight(1f))
        if (!isRunning) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun BenchmarkResultCard(summary: BenchmarkSummary) {
    val tokens = AdhkariThemeTokens.colors
    val doneAccent = tokens.success
    val isSmooth = summary.jankPercent < 5f && summary.p95TotalMs <= summary.budgetMs * 1.25f
    val statusColor = if (isSmooth) doneAccent else tokens.warning

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.titleAr,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f FPS", summary.effectiveFps),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }
                }
            }

            Text(
                text = "التشخيص: ${summary.bottleneckLabelAr}",
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                fontWeight = FontWeight.SemiBold
            )

            FrameTimingBarsChart(
                samples = summary.samples,
                budgetMs = summary.budgetMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "P50 / P95",
                    value = String.format(Locale.US, "%.1f / %.1f ms", summary.p50TotalMs, summary.p95TotalMs),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "UI / GPU avg",
                    value = String.format(Locale.US, "%.1f / %.1f ms", summary.avgUiMs, summary.avgRenderMs),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "المتساقط",
                    value = "${summary.jankyFrames}/${summary.totalFrames}",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FrameTimingBarsChart(
    samples: List<FrameSample>,
    budgetMs: Float,
    modifier: Modifier = Modifier
) {
    val tokens = AdhkariThemeTokens.colors
    val doneAccent = tokens.success
    val warningAccent = tokens.warning
    val errorColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val guideColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val maxScaleMs = (budgetMs * 2.5f).coerceAtLeast(36f)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = trackColor
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val budgetY = size.height * (1f - (budgetMs / maxScaleMs).coerceIn(0f, 1f))
            drawLine(
                color = guideColor,
                start = Offset(0f, budgetY),
                end = Offset(size.width, budgetY),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )

            if (samples.isEmpty()) return@Canvas

            val slotCount = 48
            val slotWidth = size.width / slotCount
            val barWidth = (slotWidth * 0.68f).coerceAtLeast(2f)
            val startSlot = (slotCount - samples.size).coerceAtLeast(0)

            samples.forEachIndexed { idx, sample ->
                val x = (startSlot + idx) * slotWidth
                val norm = (sample.totalMs / maxScaleMs).coerceIn(0.06f, 1f)
                val barHeight = size.height * norm
                val barColor: Color = when {
                    sample.isSevere -> errorColor
                    sample.isJanky -> warningAccent
                    else -> doneAccent
                }
                drawRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - barHeight),
                    size = Size(barWidth, barHeight)
                )
            }
        }
    }
}
