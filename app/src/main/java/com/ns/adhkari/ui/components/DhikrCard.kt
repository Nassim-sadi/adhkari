package com.ns.adhkari.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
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
) {
    val arabicTextStyle: TextStyle = TextStyle(
        fontFamily = arabicFont,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * lineHeightMultiplier).sp
    )
}

private val AyahOrPauseRegex = Regex("""\u0020?\uFD3F([٠-٩0-9]+)\uFD3E|\u0020?([\u06D6\u06D7\u06DA•])""")

private fun isOpeningLine(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.startsWith("بِسْمِ") ||
        trimmed.startsWith("بسم ") ||
        trimmed.startsWith("أَعُوذُ") ||
        trimmed.startsWith("أعوذ ")
}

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
    var hasToggledVirtue by remember(item.id) { mutableStateOf(false) }
    val toggleVirtue = remember(item.id) {
        {
            hasToggledVirtue = true
            showVirtueExpanded = !showVirtueExpanded
        }
    }

    val cardInteraction = remember { MutableInteractionSource() }
    val cardTapModifier = Modifier.clickable(
        enabled = style.tapAnywhereToCount && !isDone,
        interactionSource = cardInteraction,
        indication = ripple(),
        onClick = onTapCount
    )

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

            // Main Arabic Dhikr Text (with Mushaf-style verse medallions & clear verse separation)
            DhikrArabicText(
                text = displayArabic,
                style = style,
                isDone = isDone,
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
                                        .clickable(onClick = toggleVirtue)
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

                    if (hasVirtue && hasToggledVirtue) {
                        val virtueTransition = remember(item.id) { MutableTransitionState(false) }
                        virtueTransition.targetState = showVirtueExpanded
                        AnimatedVisibility(
                            visibleState = virtueTransition,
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

@Composable
private fun DhikrArabicText(
    text: String,
    style: DhikrCardStyle,
    isDone: Boolean,
    modifier: Modifier = Modifier
) {
    val bodyColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDone) 0.84f else 1f)
    val hasVerseMarkers = text.indexOf('\uFD3F') >= 0
    val hasWaqfMarks = text.any { it == '\u06D6' || it == '\u06D7' || it == '\u06DA' || it == '•' }
    val hasNewline = text.indexOf('\n') >= 0

    if (!hasVerseMarkers && !hasWaqfMarks && !hasNewline) {
        Text(
            text = text,
            style = style.arabicTextStyle,
            color = bodyColor,
            textAlign = TextAlign.Start,
            modifier = modifier
        )
        return
    }

    val tokens = AdhkariThemeTokens.colors
    val badgeBorderColor = if (isDone) tokens.success.copy(alpha = 0.55f) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
    val badgeFillColor = if (isDone) tokens.success.copy(alpha = 0.14f) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
    val badgeTextColor = if (isDone) tokens.successMuted else MaterialTheme.colorScheme.onSecondaryContainer
    val waqfColor = if (isDone) tokens.success else MaterialTheme.colorScheme.secondary
    val openingColor = if (isDone) tokens.successMuted else MaterialTheme.colorScheme.onSurfaceVariant

    val paragraphs = remember(text) {
        val rawLines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.size > 1 && isOpeningLine(rawLines.first())) {
            rawLines.first() to rawLines.drop(1)
        } else {
            null to rawLines
        }
    }

    val (openingLine, bodyLines) = paragraphs
    val digitTextStyle = remember(style.fontSizeSp) {
        TextStyle(
            fontSize = (style.fontSizeSp * 0.46f).coerceIn(10f, 16f).sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (openingLine != null) {
            Text(
                text = openingLine,
                style = style.arabicTextStyle.copy(
                    fontSize = (style.fontSizeSp * 0.80f).coerceAtLeast(15f).sp,
                    lineHeight = (style.fontSizeSp * 0.80f * 1.55f).sp
                ),
                color = openingColor,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
        }

        bodyLines.forEachIndexed { lineIdx, line ->
            val lineHasMarkers = line.indexOf('\uFD3F') >= 0 ||
                line.any { it == '\u06D6' || it == '\u06D7' || it == '\u06DA' || it == '•' }
            if (!lineHasMarkers) {
                Text(
                    text = line,
                    style = style.arabicTextStyle,
                    color = bodyColor,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val parsed = remember(line, style.fontSizeSp, badgeBorderColor, badgeFillColor, badgeTextColor, waqfColor) {
                    buildAyahAnnotatedText(
                        line = line,
                        idPrefix = "ayah_${lineIdx}_",
                        fontSizeSp = style.fontSizeSp,
                        digitTextStyle = digitTextStyle,
                        borderColor = badgeBorderColor,
                        fillColor = badgeFillColor,
                        textColor = badgeTextColor,
                        waqfColor = waqfColor
                    )
                }
                Text(
                    text = parsed.first,
                    inlineContent = parsed.second,
                    style = style.arabicTextStyle,
                    color = bodyColor,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun buildAyahAnnotatedText(
    line: String,
    idPrefix: String,
    fontSizeSp: Float,
    digitTextStyle: TextStyle,
    borderColor: Color,
    fillColor: Color,
    textColor: Color,
    waqfColor: Color
): Pair<AnnotatedString, Map<String, InlineTextContent>> {
    val inlineMap = mutableMapOf<String, InlineTextContent>()
    val waqfSpanStyle = SpanStyle(
        color = waqfColor,
        fontSize = (fontSizeSp * 1.1f).sp,
        fontWeight = FontWeight.Bold
    )
    val bulletSpanStyle = SpanStyle(
        color = waqfColor.copy(alpha = 0.85f),
        fontSize = (fontSizeSp * 0.88f).sp
    )
    val annotated = buildAnnotatedString {
        var lastIndex = 0
        var counter = 0
        for (match in AyahOrPauseRegex.findAll(line)) {
            if (match.range.first > lastIndex) {
                append(line.substring(lastIndex, match.range.first))
            }
            val digits = match.groupValues[1]
            if (digits.isNotEmpty()) {
                val id = "${idPrefix}${counter++}"
                val badgeHeightSp = (fontSizeSp * 1.04f).coerceIn(22f, 38f)
                val badgeWidthSp = when {
                    digits.length <= 1 -> badgeHeightSp
                    digits.length == 2 -> badgeHeightSp * 1.24f
                    else -> badgeHeightSp * 1.56f
                }
                val shape = if (digits.length <= 1) CircleShape else RoundedCornerShape(50)

                // Non-breaking space prevents the ayah badge from wrapping alone onto a new line
                append('\u00A0')
                appendInlineContent(id = id, alternateText = "﴿$digits﴾")
                inlineMap[id] = InlineTextContent(
                    placeholder = Placeholder(
                        width = (badgeWidthSp + 6f).sp,
                        height = badgeHeightSp.sp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = shape,
                            color = fillColor,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = digits,
                                    style = digitTextStyle,
                                    color = textColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            } else {
                val pause = match.groupValues[2]
                append('\u00A0')
                withStyle(if (pause == "•") bulletSpanStyle else waqfSpanStyle) {
                    append(pause)
                }
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < line.length) {
            append(line.substring(lastIndex))
        }
    }
    return annotated to inlineMap
}
