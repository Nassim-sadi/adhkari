package com.ns.adhkari.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ns.adhkari.model.CompanionMood
import com.ns.adhkari.model.CompanionStatus
import com.ns.adhkari.model.SessionStatus
import com.ns.adhkari.model.StreakState
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import kotlin.math.sin

@Composable
fun StreakCompanionBanner(
    effectiveStreak: Int,
    bestStreak: Int,
    companionStatus: CompanionStatus,
    morningStatus: SessionStatus,
    eveningStatus: SessionStatus,
    onStartRecovery: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = false
) {
    val tokens = AdhkariThemeTokens.colors
    val targetAccent = when (companionStatus.mood) {
        CompanionMood.SUPER_FLAME -> tokens.companionGold
        CompanionMood.HAPPY_FLAME -> tokens.companionEmber
        CompanionMood.GRACE_EMBER -> MaterialTheme.colorScheme.secondary
        CompanionMood.SAD_SMOKE -> tokens.companionSmoke
        CompanionMood.TEARY_ASH -> tokens.companionSmoke
        CompanionMood.CRYING_COLD -> tokens.companionCold
    }
    val accentColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 300),
        label = "companion_accent"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("streak_companion_banner")
            .clip(MaterialTheme.shapes.large)
            .then(
                if (companionStatus.canStartQuickRecovery) {
                    Modifier.clickable(onClick = onStartRecovery)
                } else {
                    Modifier
                }
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (companionStatus.canStartQuickRecovery) {
                accentColor.copy(alpha = 0.55f)
            } else {
                tokens.cardBorder
            }
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CompanionIllustration(
                        mood = companionStatus.mood,
                        modifier = Modifier.size(76.dp),
                        animate = animate
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accentColor.copy(alpha = 0.18f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocalFireDepartment,
                                        contentDescription = "أيام السلسلة",
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = StreakState.formatDaysAr(effectiveStreak),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (bestStreak > 0) {
                                Text(
                                    text = "الأفضل: $bestStreak",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = companionStatus.headlineAr,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = companionStatus.subtitleAr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Today's Morning & Evening status pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatusBadgePill(
                        label = "الصباح",
                        status = morningStatus,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadgePill(
                        label = "المساء",
                        status = eveningStatus,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (companionStatus.canStartQuickRecovery) {
                    FilledTonalButton(
                        onClick = onStartRecovery,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_recovery_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accentColor.copy(alpha = 0.2f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إشعال الشعلة السريع (3 أذكار فقط)")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadgePill(
    label: String,
    status: SessionStatus,
    modifier: Modifier = Modifier
) {
    val tokens = AdhkariThemeTokens.colors
    val doneAccent = tokens.success
    val bgColor = when (status) {
        SessionStatus.DONE -> tokens.successContainer
        SessionStatus.IN_PROGRESS -> tokens.morningContainer
        SessionStatus.PENDING -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    }
    val fgColor = when (status) {
        SessionStatus.DONE -> doneAccent
        SessionStatus.IN_PROGRESS -> tokens.morning
        SessionStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (status == SessionStatus.DONE) {
                    Icons.Filled.CheckCircle
                } else {
                    Icons.Outlined.AccessTime
                },
                contentDescription = status.labelAr,
                tint = fgColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = status.labelAr,
                style = MaterialTheme.typography.labelMedium,
                color = fgColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun CompanionIllustration(
    mood: CompanionMood,
    modifier: Modifier = Modifier,
    animate: Boolean = true
) {
    val pulseValue = if (animate) {
        val infinite = rememberInfiniteTransition(label = "companion_anim")
        val pulse = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        );
        { pulse.value }
    } else {
        { 0.5f }
    }

    val tokens = AdhkariThemeTokens.colors
    val bgCircle = when (mood) {
        CompanionMood.SUPER_FLAME -> tokens.companionGold.copy(alpha = 0.18f)
        CompanionMood.HAPPY_FLAME -> tokens.companionEmber.copy(alpha = 0.18f)
        CompanionMood.GRACE_EMBER -> tokens.morningContainer
        CompanionMood.SAD_SMOKE -> tokens.companionSmoke.copy(alpha = 0.16f)
        CompanionMood.TEARY_ASH -> tokens.companionSmoke.copy(alpha = 0.18f)
        CompanionMood.CRYING_COLD -> tokens.companionCold.copy(alpha = 0.16f)
    }

    val flamePath = remember { Path() }
    val innerPath = remember { Path() }
    val auxPath = remember { Path() }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bgCircle),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(64.dp)) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val flicker = (pulseValue() - 0.5f) * (w * 0.05f)

            when (mood) {
                CompanionMood.SUPER_FLAME, CompanionMood.HAPPY_FLAME -> {
                    val isDouble = mood == CompanionMood.SUPER_FLAME
                    val scale = if (isDouble) 1.06f else 0.94f
                    if (isDouble) {
                        // Radiant golden aura behind twin flames
                        drawCircle(
                            color = Color(0xFFFBBF24).copy(alpha = 0.22f + (pulseValue() - 0.5f) * 0.08f),
                            radius = w * 0.44f,
                            center = Offset(cx, h * 0.54f)
                        )
                        // Left secondary flame tongue
                        auxPath.rewind()
                        auxPath.moveTo(w * 0.22f, h * 0.22f - flicker * 0.8f)
                        auxPath.cubicTo(
                            w * 0.42f, h * 0.44f,
                            w * 0.44f, h * 0.82f,
                            w * 0.24f, h * 0.82f
                        )
                        auxPath.cubicTo(
                            w * 0.05f, h * 0.82f,
                            w * 0.06f, h * 0.46f,
                            w * 0.22f, h * 0.22f - flicker * 0.8f
                        )
                        auxPath.close()
                        drawPath(auxPath, Color(0xFFEA580C))

                        // Right secondary flame tongue
                        auxPath.rewind()
                        auxPath.moveTo(w * 0.78f, h * 0.22f + flicker * 0.8f)
                        auxPath.cubicTo(
                            w * 0.94f, h * 0.46f,
                            w * 0.95f, h * 0.82f,
                            w * 0.76f, h * 0.82f
                        )
                        auxPath.cubicTo(
                            w * 0.56f, h * 0.82f,
                            w * 0.58f, h * 0.44f,
                            w * 0.78f, h * 0.22f + flicker * 0.8f
                        )
                        auxPath.close()
                        drawPath(auxPath, Color(0xFFEA580C))
                    }
                    val outerColor = if (isDouble) {
                        Color(0xFFF59E0B)
                    } else {
                        Color(0xFFFB923C)
                    }
                    flamePath.rewind()
                    flamePath.moveTo(cx, h * (0.10f / scale) + flicker)
                    flamePath.cubicTo(
                        w * 0.88f, h * 0.42f,
                        w * 0.84f, h * 0.88f,
                        cx, h * 0.88f
                    )
                    flamePath.cubicTo(
                        w * 0.16f, h * 0.88f,
                        w * 0.12f, h * 0.42f,
                        cx, h * (0.10f / scale) + flicker
                    )
                    flamePath.close()
                    drawPath(flamePath, outerColor)

                    innerPath.rewind()
                    innerPath.moveTo(cx, h * (if (isDouble) 0.30f else 0.36f) + flicker * 0.6f)
                    innerPath.cubicTo(w * 0.70f, h * 0.56f, w * 0.68f, h * 0.84f, cx, h * 0.84f)
                    innerPath.cubicTo(w * 0.32f, h * 0.84f, w * 0.30f, h * 0.56f, cx, h * (if (isDouble) 0.30f else 0.36f) + flicker * 0.6f)
                    innerPath.close()
                    drawPath(innerPath, if (isDouble) Color(0xFFFDE047) else Color(0xFFFEF08A))

                    drawCircle(Color(0xFF451A03), radius = w * 0.038f, center = Offset(w * 0.40f, h * 0.62f))
                    drawCircle(Color(0xFF451A03), radius = w * 0.038f, center = Offset(w * 0.60f, h * 0.62f))
                    auxPath.rewind()
                    auxPath.moveTo(w * 0.40f, h * 0.70f)
                    auxPath.quadraticTo(cx, h * 0.79f, w * 0.60f, h * 0.70f)
                    drawPath(auxPath, Color(0xFF451A03), style = Stroke(width = w * 0.04f, cap = StrokeCap.Round))
                }

                CompanionMood.GRACE_EMBER -> {
                    flamePath.rewind()
                    flamePath.moveTo(cx, h * 0.32f + flicker * 0.8f)
                    flamePath.cubicTo(w * 0.74f, h * 0.54f, w * 0.72f, h * 0.86f, cx, h * 0.86f)
                    flamePath.cubicTo(w * 0.28f, h * 0.86f, w * 0.26f, h * 0.54f, cx, h * 0.32f + flicker * 0.8f)
                    flamePath.close()
                    drawPath(flamePath, Color(0xFFF59E0B).copy(alpha = 0.85f))
                    drawCircle(Color(0xFF451A03), radius = w * 0.035f, center = Offset(w * 0.41f, h * 0.63f))
                    drawCircle(Color(0xFF451A03), radius = w * 0.035f, center = Offset(w * 0.59f, h * 0.63f))
                    drawLine(
                        Color(0xFF451A03),
                        start = Offset(w * 0.42f, h * 0.74f),
                        end = Offset(w * 0.58f, h * 0.73f),
                        strokeWidth = w * 0.038f,
                        cap = StrokeCap.Round
                    )
                }

                CompanionMood.SAD_SMOKE, CompanionMood.TEARY_ASH -> {
                    val bodyColor = if (mood == CompanionMood.SAD_SMOKE) Color(0xFF94A3B8) else Color(0xFF64748B)
                    val wispOffset = sin(pulseValue() * Math.PI).toFloat() * (w * 0.05f)
                    drawArc(
                        color = bodyColor.copy(alpha = 0.6f),
                        startAngle = 210f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(w * 0.36f + wispOffset, h * 0.14f),
                        size = androidx.compose.ui.geometry.Size(w * 0.26f, h * 0.22f),
                        style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
                    )
                    drawCircle(bodyColor, radius = w * 0.28f, center = Offset(cx, h * 0.62f))
                    drawCircle(Color(0xFF1E293B), radius = w * 0.036f, center = Offset(w * 0.41f, h * 0.58f))
                    drawCircle(Color(0xFF1E293B), radius = w * 0.036f, center = Offset(w * 0.59f, h * 0.58f))
                    if (mood == CompanionMood.TEARY_ASH) {
                        drawCircle(Color(0xFF38BDF8), radius = w * 0.032f, center = Offset(w * 0.38f, h * 0.66f))
                    }
                    auxPath.rewind()
                    auxPath.moveTo(w * 0.41f, h * 0.74f)
                    auxPath.quadraticTo(cx, h * 0.66f, w * 0.59f, h * 0.74f)
                    drawPath(auxPath, Color(0xFF1E293B), style = Stroke(width = w * 0.04f, cap = StrokeCap.Round))
                }

                CompanionMood.CRYING_COLD -> {
                    drawCircle(Color(0xFF7DD3FC).copy(alpha = 0.8f), radius = w * 0.29f, center = Offset(cx, h * 0.58f))
                    drawCircle(Color(0xFF0F172A), radius = w * 0.038f, center = Offset(w * 0.40f, h * 0.54f))
                    drawCircle(Color(0xFF0F172A), radius = w * 0.038f, center = Offset(w * 0.60f, h * 0.54f))
                    drawCircle(Color(0xFF0284C7), radius = w * 0.034f, center = Offset(w * 0.37f, h * 0.63f + flicker))
                    drawCircle(Color(0xFF0284C7), radius = w * 0.034f, center = Offset(w * 0.63f, h * 0.63f + flicker))
                    auxPath.rewind()
                    auxPath.moveTo(w * 0.40f, h * 0.72f)
                    auxPath.quadraticTo(cx, h * 0.62f, w * 0.60f, h * 0.72f)
                    drawPath(auxPath, Color(0xFF0F172A), style = Stroke(width = w * 0.042f, cap = StrokeCap.Round))
                }
            }
        }
    }
}
