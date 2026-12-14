package com.ns.adhkari.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ns.adhkari.model.AppSettings
import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.model.ThemeChoice
import com.ns.adhkari.ui.theme.DoneGreen
import com.ns.adhkari.ui.theme.DoneGreenContainer
import com.ns.adhkari.ui.theme.DoneGreenDarkContainer
import com.ns.adhkari.ui.theme.toFontFamily

@Composable
fun DhikrCard(
    item: DhikrItem,
    remaining: Int,
    settings: AppSettings,
    onTapCount: () -> Unit,
    modifier: Modifier = Modifier,
    isPagerCard: Boolean = false
) {
    val isDone = remaining <= 0
    val progress = if (item.targetCount > 0) {
        (item.targetCount - remaining).toFloat() / item.targetCount.toFloat()
    } else 1f
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dhikr_progress"
    )

    val doneContainer = if (settings.themeChoice == ThemeChoice.LIGHT) {
        DoneGreenContainer.copy(alpha = 0.45f)
    } else {
        DoneGreenDarkContainer.copy(alpha = 0.5f)
    }

    val containerColor by animateColorAsState(
        targetValue = if (isDone) doneContainer else MaterialTheme.colorScheme.surface,
        animationSpec = tween(durationMillis = 200),
        label = "card_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isDone) DoneGreen.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
        animationSpec = tween(durationMillis = 200),
        label = "card_border"
    )

    val cardInteraction = remember { MutableInteractionSource() }
    val isCardPressed by cardInteraction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isCardPressed && !isDone && settings.tapAnywhereToCount) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "dhikr_card_press"
    )

    val counterInteraction = remember { MutableInteractionSource() }
    val isCounterPressed by counterInteraction.collectIsPressedAsState()
    val counterScale by animateFloatAsState(
        targetValue = when {
            isCounterPressed -> 0.90f
            isDone -> 1.06f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "dhikr_counter_scale"
    )

    val context = LocalContext.current
    val arabicFont: FontFamily = settings.fontChoice.toFontFamily()
    val displayArabic = if (settings.showTashkeel) item.arabic else item.arabicPlain
    var showVirtueExpanded by remember(item.id) { mutableStateOf(false) }

    val onShareClick = remember(item.id, displayArabic) {
        {
            val shareBody = buildString {
                append(item.title)
                append("\n\n")
                append(displayArabic)
                if (item.reference.isNotBlank()) {
                    append("\n\n— ")
                    append(item.reference)
                }
                append("\n\nمن تطبيق أذكاري")
            }
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, item.title)
                putExtra(Intent.EXTRA_TEXT, shareBody)
            }
            context.startActivity(Intent.createChooser(sendIntent, "مشاركة الذكر"))
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .testTag("dhikr_card_${item.id}"),
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (settings.tapAnywhereToCount && !isDone) {
                        Modifier.clickable(
                            interactionSource = cardInteraction,
                            indication = ripple(),
                            onClick = onTapCount
                        )
                    } else {
                        Modifier
                    }
                )
                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card Header: Title + Share + Tap-to-count Ring Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isDone) DoneGreen else MaterialTheme.colorScheme.primary
                    )
                    if (item.targetCount > 1) {
                        Text(
                            text = if (isDone) "اكتمل العدد (${item.targetCount})" else "التكرار المطلوب: ${item.targetCount} مرة",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Counter Ring Button (>= 48dp touch target)
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .minimumInteractiveComponentSize()
                        .graphicsLayer {
                            scaleX = counterScale
                            scaleY = counterScale
                        }
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = counterInteraction,
                            indication = ripple(),
                            enabled = !isDone,
                            onClick = onTapCount
                        )
                        .testTag("dhikr_counter_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.size(54.dp),
                        color = if (isDone) DoneGreen else MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeWidth = 4.dp
                    )
                    if (isDone) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "مكتمل",
                            tint = DoneGreen,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Text(
                            text = remaining.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Main Arabic Dhikr Text
            Text(
                text = displayArabic,
                fontFamily = arabicFont,
                fontSize = settings.fontSizeSp.sp,
                lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDone) 0.72f else 1f),
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isPagerCard) Modifier.padding(vertical = 8.dp) else Modifier)
            )

            // Reference & Virtue collapsible footer
            if (settings.showReferences && (item.reference.isNotBlank() || item.virtue.isNotBlank())) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showVirtueExpanded = !showVirtueExpanded }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = item.reference.ifBlank { item.source },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.virtue.isNotBlank()) {
                            IconButton(
                                onClick = { showVirtueExpanded = !showVirtueExpanded },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (showVirtueExpanded) {
                                        Icons.Outlined.ExpandLess
                                    } else {
                                        Icons.Outlined.ExpandMore
                                    },
                                    contentDescription = "عرض الفضل",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showVirtueExpanded && item.virtue.isNotBlank(),
                        enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(150))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
