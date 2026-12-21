package com.ns.adhkari.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ns.adhkari.logic.SequenceStageInfo
import com.ns.adhkari.logic.TasbihEngine
import com.ns.adhkari.model.TasbihPreset
import com.ns.adhkari.ui.AdhkariUiState
import com.ns.adhkari.ui.components.TasbihPresetDialog
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.doneAccentColor
import com.ns.adhkari.ui.theme.doneContainerColor
import com.ns.adhkari.ui.theme.tabularNumbers
import com.ns.adhkari.ui.theme.toFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MisbahaScreen(
    uiState: AdhkariUiState,
    onTapTasbih: () -> Unit,
    onUndoTap: () -> Unit,
    onResetCurrent: () -> Unit,
    onResetRounds: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onSetTargetForSelected: (Int) -> Unit,
    onAddCustomPreset: (phraseAr: String, subtitleAr: String, targetCount: Int) -> Unit,
    onUpdateCustomPreset: (presetId: String, phraseAr: String, subtitleAr: String, targetCount: Int) -> Unit,
    onDeleteCustomPreset: (presetId: String) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    bottomNavReserve: Dp = 0.dp,
    keepScreenOn: Boolean = true
) {
    // Keep screen awake only while Tasbih is the active/visible page
    val view = LocalView.current
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { if (keepScreenOn) view.keepScreenOn = false }
    }

    val haptic = LocalHapticFeedback.current
    val tasbih = uiState.tasbihState
    val activePreset = tasbih.activePreset
    val stageInfo = remember(activePreset, tasbih.currentCount) {
        TasbihEngine.resolveSequenceStage(activePreset, tasbih.currentCount)
    }

    var showPresetDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<TasbihPreset?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "المسبحة الإلكترونية",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "تسبيح اليوم: ${tasbih.todayCount}",
                            style = MaterialTheme.typography.labelMedium.tabularNumbers,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("misbaha_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع"
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onToggleHaptic(!tasbih.hapticEnabled) },
                        modifier = Modifier.testTag("misbaha_haptic_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Vibration,
                            contentDescription = if (tasbih.hapticEnabled) "إيقاف الاهتزاز" else "تفعيل الاهتزاز",
                            tint = if (tasbih.hapticEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            }
                        )
                    }
                    IconButton(
                        onClick = {
                            editingPreset = null
                            showPresetDialog = true
                        },
                        modifier = Modifier.testTag("misbaha_add_preset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "إضافة ذكر مخصص"
                        )
                    }
                    IconButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.testTag("misbaha_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "إعادة ضبط العداد"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            val isWide = maxWidth >= 620.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1040.dp)
                        .align(Alignment.Center)
                        .padding(
                            start = 20.dp,
                            top = 12.dp,
                            end = 20.dp,
                            bottom = 12.dp + bottomNavReserve + navBarBottom
                        ),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PresetSelectorStrip(
                            presets = tasbih.presets,
                            selectedPresetId = tasbih.selectedPresetId,
                            onSelectPreset = onSelectPreset,
                            onAddCustom = {
                                editingPreset = null
                                showPresetDialog = true
                            }
                        )
                        ActiveDhikrDisplayCard(
                            preset = activePreset,
                            stageInfo = stageInfo,
                            fontChoice = uiState.settings.fontChoice,
                            onEditCustom = if (activePreset.isCustom) {
                                {
                                    editingPreset = activePreset
                                    showPresetDialog = true
                                }
                            } else null,
                            onSetTarget = onSetTargetForSelected
                        )
                        TasbihStatsRow(
                            currentCount = tasbih.currentCount,
                            completedRounds = tasbih.completedRounds,
                            todayCount = tasbih.todayCount,
                            totalAllTime = tasbih.totalAllTimeCount,
                            onUndo = {
                                if (tasbih.hapticEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onUndoTap()
                            }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        TasbihBeadRingButton(
                            currentCount = tasbih.currentCount,
                            targetCount = activePreset.targetCount,
                            stageInfo = stageInfo,
                            completedRounds = tasbih.completedRounds,
                            hapticEnabled = tasbih.hapticEnabled,
                            onTap = onTapTasbih
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .align(Alignment.TopCenter)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PresetSelectorStrip(
                        presets = tasbih.presets,
                        selectedPresetId = tasbih.selectedPresetId,
                        onSelectPreset = onSelectPreset,
                        onAddCustom = {
                            editingPreset = null
                            showPresetDialog = true
                        }
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ActiveDhikrDisplayCard(
                            preset = activePreset,
                            stageInfo = stageInfo,
                            fontChoice = uiState.settings.fontChoice,
                            onEditCustom = if (activePreset.isCustom) {
                                {
                                    editingPreset = activePreset
                                    showPresetDialog = true
                                }
                            } else null,
                            onSetTarget = onSetTargetForSelected
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        TasbihBeadRingButton(
                            currentCount = tasbih.currentCount,
                            targetCount = activePreset.targetCount,
                            stageInfo = stageInfo,
                            completedRounds = tasbih.completedRounds,
                            hapticEnabled = tasbih.hapticEnabled,
                            onTap = onTapTasbih
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        TasbihStatsRow(
                            currentCount = tasbih.currentCount,
                            completedRounds = tasbih.completedRounds,
                            todayCount = tasbih.todayCount,
                            totalAllTime = tasbih.totalAllTimeCount,
                            onUndo = {
                                if (tasbih.hapticEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onUndoTap()
                            }
                        )

                        Spacer(modifier = Modifier.height(16.dp + bottomNavReserve + navBarBottom))
                    }
                }
            }
        }
    }

    if (showPresetDialog) {
        val targetEditing = editingPreset
        TasbihPresetDialog(
            editingPreset = targetEditing,
            onDismiss = {
                showPresetDialog = false
                editingPreset = null
            },
            onSave = { phrase, subtitle, target ->
                if (targetEditing == null) {
                    onAddCustomPreset(phrase, subtitle, target)
                } else {
                    onUpdateCustomPreset(targetEditing.id, phrase, subtitle, target)
                }
                showPresetDialog = false
                editingPreset = null
            },
            onDelete = if (targetEditing != null && targetEditing.isCustom) {
                {
                    onDeleteCustomPreset(targetEditing.id)
                    showPresetDialog = false
                    editingPreset = null
                }
            } else null
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("إعادة ضبط المسبحة") },
            text = { Text("هل تريد تصفير العداد الحالي فقط أم تصفير الدورات أيضاً؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetCurrent()
                        showResetConfirm = false
                    },
                    modifier = Modifier.testTag("misbaha_reset_current_confirm")
                ) {
                    Text("تصفير العداد الحالي")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            onResetRounds()
                            showResetConfirm = false
                        },
                        modifier = Modifier.testTag("misbaha_reset_rounds_confirm")
                    ) {
                        Text("تصفير العداد والدورات")
                    }
                    TextButton(onClick = { showResetConfirm = false }) {
                        Text("إلغاء")
                    }
                }
            }
        )
    }
}

@Composable
private fun PresetSelectorStrip(
    presets: List<TasbihPreset>,
    selectedPresetId: String,
    onSelectPreset: (String) -> Unit,
    onAddCustom: () -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(
            items = presets,
            key = { it.id },
            contentType = { "tasbih_preset_chip" }
        ) { preset ->
            val selected = preset.id == selectedPresetId
            val onSelectThisPreset = remember(preset.id, onSelectPreset) {
                { onSelectPreset(preset.id) }
            }
            FilterChip(
                selected = selected,
                onClick = onSelectThisPreset,
                leadingIcon = if (preset.isCustom) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "مخصص",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                } else null,
                label = {
                    Text(
                        text = preset.phraseAr,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 175.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("tasbih_preset_chip_${preset.id}")
            )
        }

        item(key = "add_custom_chip", contentType = "tasbih_add_chip") {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onAddCustom)
                    .testTag("tasbih_add_custom_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "ذكر مخصص",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

private val QuickTasbihTargets = listOf(33 to "33", 99 to "99", 100 to "100", 0 to "مفتوح ∞")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveDhikrDisplayCard(
    preset: TasbihPreset,
    stageInfo: SequenceStageInfo?,
    fontChoice: com.ns.adhkari.model.ArabicFontChoice,
    onEditCustom: (() -> Unit)?,
    onSetTarget: (Int) -> Unit
) {
    val activePhrase = stageInfo?.step?.phraseAr ?: preset.phraseAr
    val headerLabel = if (stageInfo != null) {
        "المرحلة ${stageInfo.stageIndex + 1} من ${stageInfo.totalStages} • ${preset.subtitleAr}"
    } else {
        preset.subtitleAr.ifBlank {
            if (preset.targetCount > 0) "الهدف: ${preset.targetCount} مرة" else "تسبيح مفتوح"
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, AdhkariThemeTokens.colors.cardBorder),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (onEditCustom != null) {
                    IconButton(
                        onClick = onEditCustom,
                        modifier = Modifier.testTag("tasbih_edit_custom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "تعديل الذكر المخصص",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            val doneAccent = doneAccentColor()
            val doneContainer = doneContainerColor()
            if (stageInfo != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    preset.sequenceSteps.forEachIndexed { idx, step ->
                        key(idx, step.shortLabelAr) {
                            val isPastStep = idx < stageInfo.stageIndex ||
                                (idx == stageInfo.stageIndex && stageInfo.isStepComplete)
                            val isCurrent = idx == stageInfo.stageIndex && !stageInfo.isStepComplete

                            val pillBg = when {
                                isPastStep -> doneContainer
                                isCurrent -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            val pillText = when {
                                isPastStep -> doneAccent
                                isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = pillBg,
                                border = if (isCurrent) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isPastStep) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = doneAccent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Text(
                                        text = step.shortLabelAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isCurrent || isPastStep) FontWeight.Bold else FontWeight.Normal,
                                        color = pillText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activePhrase,
                    fontFamily = fontChoice.toFontFamily(),
                    fontSize = if (activePhrase.length > 55) 19.sp else 23.sp,
                    lineHeight = if (activePhrase.length > 55) 33.sp else 38.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasbih_active_phrase")
                )
            }

            if (stageInfo != null) {
                val nextStep = stageInfo.nextStep
                if (stageInfo.isStepComplete && nextStep != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = doneContainer
                    ) {
                        Text(
                            text = "أحسنت! اضغط للانتقال إلى: ${nextStep.shortLabelAr}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = doneAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                // Quick target chips for single/custom presets
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QuickTasbihTargets.forEach { (value, label) ->
                        key(value) {
                            FilterChip(
                                selected = preset.targetCount == value,
                                onClick = { onSetTarget(value) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("tasbih_target_chip_$value")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasbihBeadRingButton(
    currentCount: Int,
    targetCount: Int,
    stageInfo: SequenceStageInfo?,
    completedRounds: Int,
    hapticEnabled: Boolean,
    onTap: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val tapPulse = remember { Animatable(1f) }
    var lastAnimatedCount by remember { mutableIntStateOf(currentCount) }
    LaunchedEffect(currentCount) {
        val shouldPulse = currentCount > lastAnimatedCount
        lastAnimatedCount = currentCount
        if (shouldPulse) {
            tapPulse.snapTo(0f)
            tapPulse.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        }
    }

    val ringCount = stageInfo?.stepCount ?: currentCount
    val ringTarget = stageInfo?.stepTarget ?: targetCount
    val isWholeRoundDone = targetCount > 0 && currentCount >= targetCount
    val isStepDone = stageInfo?.isStepComplete == true || isWholeRoundDone

    val visualBeadCount = when {
        ringTarget <= 0 -> 24
        ringTarget == 1 -> 1
        ringTarget <= 40 -> ringTarget
        else -> 36
    }
    val unitVectors = remember(visualBeadCount) {
        List(visualBeadCount) { i ->
            val angleRad = (-PI / 2.0) + (2.0 * PI * i / visualBeadCount)
            cos(angleRad).toFloat() to sin(angleRad).toFloat()
        }
    }

    val tokens = AdhkariThemeTokens.colors
    val doneAccent = tokens.success
    val doneContainer = tokens.successContainer
    val headBeadAccent = tokens.morning
    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveBeadColor = MaterialTheme.colorScheme.surfaceVariant
    val activeCenterBg by animateColorAsState(
        targetValue = if (isStepDone) {
            doneContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "center_orb_bg"
    )
    val activeRingStroke by animateColorAsState(
        targetValue = if (isStepDone) doneAccent else primaryColor,
        animationSpec = tween(durationMillis = 180),
        label = "center_orb_stroke"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(276.dp),
            contentAlignment = Alignment.Center
        ) {
            // Discrete Misbaha Beads Ring + subtle expanding tap halo
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val ringRadius = (size.minDimension / 2f) - 18.dp.toPx()

                val pulseProgress = tapPulse.value
                if (pulseProgress < 1f) {
                    val haloRadius = 102.dp.toPx() + (ringRadius - 102.dp.toPx()) * pulseProgress
                    val haloColor = if (isStepDone) doneAccent else primaryColor
                    drawCircle(
                        color = haloColor.copy(alpha = (1f - pulseProgress) * 0.35f),
                        radius = haloRadius,
                        center = center,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }

                val filledBeads = when {
                    ringTarget <= 0 -> 0
                    ringTarget == 1 -> ringCount.coerceIn(0, 1)
                    ringTarget <= 40 -> ringCount.coerceIn(0, visualBeadCount)
                    else -> ((ringCount.toFloat() / ringTarget.toFloat()) * visualBeadCount)
                        .toInt()
                        .coerceIn(0, visualBeadCount)
                }

                val activeBeadIndex = when {
                    ringTarget <= 0 && ringCount > 0 -> (ringCount - 1) % visualBeadCount
                    filledBeads > 0 -> filledBeads - 1
                    else -> -1
                }

                for (i in 0 until visualBeadCount) {
                    val (ux, uy) = unitVectors[i]
                    val bx = center.x + ringRadius * ux
                    val by = center.y + ringRadius * uy

                    val isHeadBead = i == activeBeadIndex
                    val isLit = if (ringTarget <= 0) isHeadBead else i < filledBeads
                    val beadRadius = when {
                        visualBeadCount == 1 -> 11.dp.toPx()
                        isHeadBead -> 8.5.dp.toPx()
                        visualBeadCount <= 28 -> 6.5.dp.toPx()
                        else -> 5.dp.toPx()
                    }
                    val beadColor = when {
                        isStepDone -> doneAccent
                        isHeadBead -> headBeadAccent
                        isLit -> primaryColor
                        else -> inactiveBeadColor
                    }

                    drawCircle(
                        color = beadColor,
                        radius = beadRadius,
                        center = Offset(bx, by)
                    )
                }
            }

            // Large Central Tactile Orb
            Surface(
                shape = CircleShape,
                color = activeCenterBg,
                border = BorderStroke(2.dp, activeRingStroke.copy(alpha = 0.7f)),
                modifier = Modifier
                    .size(204.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onTap
                    )
                    .testTag("tasbih_tap_button")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = ringCount.toString(),
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (isStepDone) doneAccent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .graphicsLayer {
                                val p = tapPulse.value
                                val bump = if (p < 1f) 1f + (1f - p) * 0.08f else 1f
                                scaleX = bump
                                scaleY = bump
                            }
                            .testTag("tasbih_count_text")
                    )

                    Text(
                        text = when {
                            stageInfo != null && isWholeRoundDone -> "تمت المائة (100/100) ✓"
                            stageInfo != null && stageInfo.isStepComplete -> "اكتمل (${stageInfo.stepTarget}/${stageInfo.stepTarget}) ✓"
                            stageInfo != null -> "من ${stageInfo.stepTarget} • (${stageInfo.overallCount}/${stageInfo.overallTarget})"
                            isWholeRoundDone -> "اكتملت الدورة ($targetCount) ✓"
                            targetCount > 0 -> "من $targetCount"
                            else -> "عدّاد مفتوح"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isStepDone) doneAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (completedRounds > 0) "الدورات: $completedRounds" else "اضغط للتسبيح",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = when {
                !hapticEnabled -> "الاهتزاز متوقف (يمكنك تفعيله من الأعلى)"
                stageInfo != null -> "اهتزاز لمسي عند كل حبة وتنبيه بالاهتزاز عند كل مرحلة (33)"
                else -> "اهتزاز لمسي خفيف مع كل تسبيحة"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TasbihStatsRow(
    currentCount: Int,
    completedRounds: Int,
    todayCount: Int,
    totalAllTime: Long,
    onUndo: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = currentCount > 0, onClick = onUndo)
                .testTag("misbaha_undo_button")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = "تراجع خطوة",
                    tint = if (currentCount > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    },
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "تراجع",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        StatBox(
            label = "دورات اليوم",
            value = completedRounds.toString(),
            modifier = Modifier.weight(1f)
        )
        StatBox(
            label = "اليوم",
            value = todayCount.toString(),
            modifier = Modifier.weight(1f)
        )
        StatBox(
            label = "الإجمالي",
            value = totalAllTime.toString(),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
