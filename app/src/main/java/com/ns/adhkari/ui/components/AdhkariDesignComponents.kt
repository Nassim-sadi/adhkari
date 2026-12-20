package com.ns.adhkari.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ns.adhkari.ui.theme.AdhkariThemeTokens

enum class CardSlicePosition {
    TOP,
    MIDDLE,
    BOTTOM,
    SINGLE
}

@Composable
fun AdhkariCardSlice(
    position: CardSlicePosition,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = AdhkariThemeTokens.colors.cardBorder,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    bottomSpacing: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = remember(position, cornerRadius) {
        when (position) {
            CardSlicePosition.TOP -> RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius)
            CardSlicePosition.MIDDLE -> RoundedCornerShape(0.dp)
            CardSlicePosition.BOTTOM -> RoundedCornerShape(bottomStart = cornerRadius, bottomEnd = cornerRadius)
            CardSlicePosition.SINGLE -> RoundedCornerShape(cornerRadius)
        }
    }

    val surfaceModifier = when (position) {
        CardSlicePosition.SINGLE -> Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .border(1.dp, borderColor, shape)

        CardSlicePosition.TOP,
        CardSlicePosition.MIDDLE,
        CardSlicePosition.BOTTOM -> Modifier
            .fillMaxWidth()
            .then(if (position != CardSlicePosition.MIDDLE) Modifier.clip(shape) else Modifier)
            .background(containerColor)
            .drawWithCache {
                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f
                val maxR = (minOf(size.width, size.height) - strokePx).coerceAtLeast(0f) / 2f
                val ir = (cornerRadius.toPx() - half).coerceIn(0f, maxR)
                val path = Path()
                when (position) {
                    CardSlicePosition.TOP -> {
                        path.moveTo(half, size.height)
                        path.lineTo(half, half + ir)
                        if (ir > 0f) {
                            path.arcTo(
                                Rect(half, half, half + 2f * ir, half + 2f * ir),
                                startAngleDegrees = 180f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false
                            )
                        }
                        path.lineTo(size.width - half - ir, half)
                        if (ir > 0f) {
                            path.arcTo(
                                Rect(size.width - half - 2f * ir, half, size.width - half, half + 2f * ir),
                                startAngleDegrees = 270f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false
                            )
                        }
                        path.lineTo(size.width - half, size.height)
                    }

                    CardSlicePosition.BOTTOM -> {
                        path.moveTo(size.width - half, 0f)
                        path.lineTo(size.width - half, size.height - half - ir)
                        if (ir > 0f) {
                            path.arcTo(
                                Rect(
                                    size.width - half - 2f * ir,
                                    size.height - half - 2f * ir,
                                    size.width - half,
                                    size.height - half
                                ),
                                startAngleDegrees = 0f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false
                            )
                        }
                        path.lineTo(half + ir, size.height - half)
                        if (ir > 0f) {
                            path.arcTo(
                                Rect(half, size.height - half - 2f * ir, half + 2f * ir, size.height - half),
                                startAngleDegrees = 90f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false
                            )
                        }
                        path.lineTo(half, 0f)
                    }

                    CardSlicePosition.MIDDLE,
                    CardSlicePosition.SINGLE -> Unit
                }
                val stroke = Stroke(width = strokePx)
                onDrawBehind {
                    if (position == CardSlicePosition.MIDDLE) {
                        drawLine(
                            color = borderColor,
                            start = Offset(half, 0f),
                            end = Offset(half, size.height),
                            strokeWidth = strokePx
                        )
                        drawLine(
                            color = borderColor,
                            start = Offset(size.width - half, 0f),
                            end = Offset(size.width - half, size.height),
                            strokeWidth = strokePx
                        )
                    } else {
                        drawPath(path = path, color = borderColor, style = stroke)
                    }
                }
            }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (bottomSpacing > 0.dp) Modifier.padding(bottom = bottomSpacing) else Modifier)
    ) {
        Column(
            modifier = surfaceModifier.padding(contentPadding),
            verticalArrangement = verticalArrangement,
            content = content
        )
    }
}

@Composable
fun AdhkariSectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    shape: Shape = MaterialTheme.shapes.large,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = AdhkariThemeTokens.colors.cardBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
fun AdhkariWarningBanner(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null
) {
    val tokens = AdhkariThemeTokens.colors
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = tokens.warningContainer),
        border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.warning
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onAction,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = tokens.warning.copy(alpha = 0.16f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun AdhkariStatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
