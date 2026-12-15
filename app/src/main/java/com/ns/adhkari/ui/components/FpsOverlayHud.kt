package com.ns.adhkari.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ns.adhkari.perf.FrameStatsSnapshot
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

@Composable
fun FpsOverlayHud(
    statsFlow: StateFlow<FrameStatsSnapshot>,
    onOpenPerfScreen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stats by statsFlow.collectAsStateWithLifecycle()
    val tokens = AdhkariThemeTokens.colors
    val doneAccent = tokens.success
    val statusColor = when {
        stats.isIdle -> doneAccent
        stats.p95TotalMs <= stats.budgetMs * 1.1f -> doneAccent
        stats.p95TotalMs <= stats.budgetMs * 1.75f -> tokens.warning
        else -> MaterialTheme.colorScheme.error
    }

    val fpsLabel = if (stats.isIdle) {
        "${stats.refreshRateHz.toInt()}Hz (ثابت)"
    } else {
        "${stats.liveFps} FPS"
    }

    Surface(
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 8.dp, start = 12.dp, end = 12.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onOpenPerfScreen)
            .testTag("live_fps_hud"),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Speed,
                contentDescription = "مراقب الإطارات",
                tint = statusColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = fpsLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = statusColor
            )
            Text(
                text = String.format(Locale.US, "UI %.1fms", stats.avgUiMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Jank ${stats.jankyFrames}",
                style = MaterialTheme.typography.labelSmall,
                color = if (stats.jankyFrames > 0) tokens.warning else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "إخفاء مراقب الأداء",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onClose)
                    .testTag("close_fps_hud_button")
            )
        }
    }
}
