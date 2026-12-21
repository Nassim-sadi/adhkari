package com.ns.adhkari.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ns.adhkari.model.StreakState
import com.ns.adhkari.ui.CelebrationEvent
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private data class BurstParticleVector(
    val cos: Float,
    val sin: Float,
    val distFactor: Float
)

private val BurstParticleVectors: List<BurstParticleVector> = List(24) { i ->
    val angle = (i * (360f / 24f)) * (Math.PI / 180.0)
    BurstParticleVector(
        cos = cos(angle).toFloat(),
        sin = sin(angle).toFloat(),
        distFactor = 0.65f + (i % 3) * 0.15f
    )
}

@Composable
fun CelebrationOverlay(
    event: CelebrationEvent,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val burstProgress = remember(event) { Animatable(0f) }
    val cardScale = remember(event) { Animatable(0.84f) }
    LaunchedEffect(event) {
        launch {
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
            )
        }
        cardScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val tokens = AdhkariThemeTokens.colors
    val primaryColor = MaterialTheme.colorScheme.primary
    val burstColors = remember(tokens, primaryColor) {
        listOf(tokens.companionGold, tokens.morning, tokens.success, primaryColor)
    }

    val backdropInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(
                interactionSource = backdropInteraction,
                indication = null,
                onClick = {}
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        // Spark/fire burst particles behind card
        Canvas(modifier = Modifier.fillMaxSize()) {
            val progress = burstProgress.value
            val alpha = (1f - progress).coerceIn(0f, 1f)
            if (alpha <= 0f) return@Canvas
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val maxDist = size.minDimension * 0.45f * progress
            val radius = (12f - 6f * progress).coerceAtLeast(3f)
            val colorCount = burstColors.size
            for (i in BurstParticleVectors.indices) {
                val vec = BurstParticleVectors[i]
                val dist = maxDist * vec.distFactor
                drawCircle(
                    color = burstColors[i % colorCount],
                    alpha = alpha,
                    radius = radius,
                    center = Offset(centerX + vec.cos * dist, centerY + vec.sin * dist)
                )
            }
        }

        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val s = cardScale.value
                    scaleX = s
                    scaleY = s
                }
                .testTag("celebration_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = tokens.morningContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalFireDepartment,
                            contentDescription = null,
                            tint = tokens.companionGold,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "سلسلة ${StreakState.formatDaysAr(event.streakCount)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Text(
                    text = event.titleAr,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = event.subtitleAr,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("celebration_done_button")
                ) {
                    Text("العودة للرئيسية")
                }
            }
        }
    }
}
