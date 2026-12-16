package com.ns.adhkari.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.tabularNumbers

@Immutable
data class DhikrCardStyle(
    val arabicFont: FontFamily,
    val fontSizeSp: Float,
    val lineHeightMultiplier: Float,
    val showTashkeel: Boolean,
    val showReferences: Boolean,
    val tapAnywhereToCount: Boolean
)

@Composable
fun DhikrCard(
    item: DhikrItem,
    remaining: Int,
    style: DhikrCardStyle,
    onTapCount: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPagerCard: Boolean = false
) {
    val isDone = remaining <= 0
    val targetProgress = if (item.targetCount > 0) {
        ((item.targetCount - remaining).toFloat() / item.targetCount.toFloat()).coerceIn(0f, 1f)
    } else 1f

    val tokens = AdhkariThemeTokens.colors
    val doneAccent = tokens.success
    val doneContainer = tokens.successContainer
    val doneMuted = tokens.successMuted

    val containerColor = if (isDone) doneContainer else MaterialTheme.colorScheme.surface
    val borderColor = if (isDone) doneAccent.copy(alpha = 0.45f) else tokens.cardBorder
    val displayArabic = if (style.showTashkeel) item.arabic else item.arabicPlain
    var showVirtueExpanded by remember(item.id) { mutableStateOf(false) }

    val cardTapModifier = if (style.tapAnywhereToCount && !isDone) {
        val cardInteraction = remember { MutableInteractionSource() }
        Modifier.clickable(
            interactionSource = cardInteraction,
            indication = ripple(),
            onClick = onTapCount
        )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dhikr_card_${item.id}"),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(cardTapModifier)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card Header: Title + Share + Lightweight Canvas Counter Ring
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isDone) doneAccent else MaterialTheme.colorScheme.primary
                    )
                    if (item.targetCount > 1) {
                        Text(
                            text = if (isDone) "اكتمل العدد (${item.targetCount})" else "التكرار المطلوب: ${item.targetCount} مرة",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isDone) doneMuted else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onShareClick,
                    modifier = Modifier.testTag("dhikr_share_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "مشاركة الذكر",
                        tint = if (isDone) doneMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                val activeColor = if (isDone) doneAccent else MaterialTheme.colorScheme.secondary
                val trackColor = if (isDone) doneAccent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(
                            enabled = !isDone,
                            onClick = onTapCount
                        )
                        .testTag("dhikr_counter_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    DhikrCounterRing(
                        itemId = item.id,
                        animateChanges = item.targetCount > 1,
                        targetProgress = targetProgress,
                        trackColor = trackColor,
                        activeColor = activeColor,
                        modifier = Modifier.size(54.dp)
                    )
                    if (isDone) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "مكتمل",
                            tint = doneAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Text(
                            text = remaining.toString(),
                            style = MaterialTheme.typography.titleMedium.tabularNumbers,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Main Arabic Dhikr Text
            Text(
                text = displayArabic,
                fontFamily = style.arabicFont,
                fontSize = style.fontSizeSp.sp,
                lineHeight = (style.fontSizeSp * style.lineHeightMultiplier).sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDone) 0.84f else 1f),
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isPagerCard) Modifier.padding(vertical = 8.dp) else Modifier)
            )

            // Reference & Virtue collapsible footer
            val hasVirtue = item.virtue.isNotBlank()
            if (style.showReferences && (item.reference.isNotBlank() || hasVirtue)) {
                val footerColor = if (isDone) doneMuted else MaterialTheme.colorScheme.onSurfaceVariant
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (hasVirtue) {
                                    Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showVirtueExpanded = !showVirtueExpanded }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                } else {
                                    Modifier.padding(vertical = 4.dp)
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                contentDescription = null,
                                tint = footerColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = item.reference.ifBlank { item.source },
                                style = MaterialTheme.typography.labelMedium,
                                color = footerColor
                            )
                        }
                        if (hasVirtue) {
                            Icon(
                                imageVector = if (showVirtueExpanded) {
                                    Icons.Outlined.ExpandLess
                                } else {
                                    Icons.Outlined.ExpandMore
                                },
                                contentDescription = if (showVirtueExpanded) "إخفاء الفضل" else "عرض الفضل",
                                tint = footerColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (hasVirtue) {
                        AnimatedVisibility(
                            visible = showVirtueExpanded,
                            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(150))
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDone) {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "الفضل: ${item.virtue}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DhikrCounterRing(
    itemId: String,
    animateChanges: Boolean,
    targetProgress: Float,
    trackColor: Color,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val progressAnim = if (animateChanges) {
        remember(itemId) { Animatable(targetProgress) }.also { anim ->
            LaunchedEffect(itemId, targetProgress) {
                if (anim.targetValue != targetProgress) {
                    anim.animateTo(targetProgress, animationSpec = tween(durationMillis = 150))
                }
            }
        }
    } else {
        null
    }

    Box(
        modifier = modifier.drawWithCache {
            val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            onDrawBehind {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke
                )
                val sweep = (progressAnim?.value ?: targetProgress) * 360f
                if (sweep > 0f) {
                    drawArc(
                        color = activeColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = stroke
                    )
                }
            }
        }
    )
}
