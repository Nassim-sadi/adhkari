package com.ns.adhkari.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ns.adhkari.logic.SessionTracker
import com.ns.adhkari.model.AdhkarCategory
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.model.ReaderViewMode
import com.ns.adhkari.model.SalatType
import com.ns.adhkari.ui.AdhkariUiState
import com.ns.adhkari.ui.CelebrationEvent
import com.ns.adhkari.ui.components.CelebrationOverlay
import com.ns.adhkari.ui.components.DhikrCard
import com.ns.adhkari.ui.components.DhikrCardStyle
import com.ns.adhkari.ui.theme.doneAccentColor
import com.ns.adhkari.ui.theme.tabularNumbers
import com.ns.adhkari.ui.theme.toFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    uiState: AdhkariUiState,
    period: AdhkarPeriod?,
    category: AdhkarCategory? = null,
    salat: SalatType? = null,
    isRecoveryMode: Boolean,
    activeCelebration: CelebrationEvent?,
    onDismissCelebration: () -> Unit,
    onClearCelebration: () -> Unit = {},
    onTapItem: (DhikrItem) -> Unit,
    onUndoItem: (DhikrItem) -> Unit = {},
    onMarkItemDone: (DhikrItem) -> Unit,
    onMarkRemainingDone: () -> Unit,
    onResetSession: () -> Unit,
    onToggleViewMode: (ReaderViewMode) -> Unit,
    onBack: () -> Unit,
    scrollToIncompleteTrigger: Int = 0
) {
    // Keep screen awake while reading Adhkar
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
        }
    }

    BackHandler(enabled = activeCelebration != null) {
        onDismissCelebration()
    }
    val currentOnClearCelebration by rememberUpdatedState(onClearCelebration)
    DisposableEffect(Unit) {
        onDispose { currentOnClearCelebration() }
    }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showResetDialog by remember { mutableStateOf(false) }

    val settings = uiState.settings
    val cardStyle = remember(
        settings.fontChoice,
        settings.fontSizeSp,
        settings.lineHeightMultiplier,
        settings.showTashkeel,
        settings.verseNumberStyle,
        settings.showReferences,
        settings.tapAnywhereToCount
    ) {
        DhikrCardStyle(
            arabicFont = settings.fontChoice.toFontFamily(),
            fontSizeSp = settings.fontSizeSp,
            lineHeightMultiplier = settings.lineHeightMultiplier,
            showTashkeel = settings.showTashkeel,
            verseNumberStyle = settings.verseNumberStyle,
            showReferences = settings.showReferences,
            tapAnywhereToCount = settings.tapAnywhereToCount
        )
    }

    val handleShareItem: (DhikrItem) -> Unit = remember(context, settings.showTashkeel, settings.verseNumberStyle) {
        { item ->
            val rawBody = if (settings.showTashkeel) item.arabic else item.arabicPlain
            val bodyText = settings.verseNumberStyle.formatVerseMarkers(rawBody)
            val shareBody = buildString {
                append(item.title)
                append("\n\n")
                append(bodyText)
                if (item.reference.isNotBlank()) {
                    append("\n\n— ")
                    append(settings.verseNumberStyle.formatVerseMarkers(item.reference))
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

    val items: List<DhikrItem> = when {
        isRecoveryMode -> uiState.recoveryItems
        salat != null -> uiState.salatItems[salat].orEmpty()
        category != null -> uiState.categoryItems[category].orEmpty()
        period == AdhkarPeriod.EVENING -> uiState.eveningItems
        else -> uiState.morningItems
    }

    val remainingMap: Map<String, Int> = when {
        isRecoveryMode -> uiState.recoveryRemaining
        salat != null -> uiState.salatRemaining
        category != null -> uiState.categoryRemaining
        period == AdhkarPeriod.EVENING -> uiState.progress.eveningRemaining
        else -> uiState.progress.morningRemaining
    }

    val alreadyComplete = when {
        isRecoveryMode || category != null || salat != null -> false
        period == AdhkarPeriod.EVENING -> uiState.progress.eveningCompleted
        else -> uiState.progress.morningCompleted
    }

    val effectiveRemainingMap = remember(items, remainingMap, alreadyComplete) {
        if (alreadyComplete) {
            items.associate { it.id to 0 }
        } else {
            remainingMap
        }
    }

    val doneCount = remember(items, effectiveRemainingMap) {
        SessionTracker.completedItemCount(items, effectiveRemainingMap)
    }
    val totalCount = items.size
    val progressFraction = remember(items, effectiveRemainingMap, alreadyComplete) {
        SessionTracker.progressFraction(items, effectiveRemainingMap, alreadyComplete)
    }
    val viewMode = if (isRecoveryMode) ReaderViewMode.SINGLE_CARD_SWIPE else settings.preferredViewMode

    val titleText = when {
        isRecoveryMode -> "استعادة الشعلة (3 أذكار)"
        salat != null -> "أذكار بعد ${salat.titleAr}"
        category != null -> category.titleAr
        period == AdhkarPeriod.EVENING -> "أذكار المساء"
        else -> "أذكار الصباح"
    }

    val sessionKey = when {
        isRecoveryMode -> "recovery"
        salat != null -> "salat_${salat.key}"
        category != null -> "cat_${category.key}"
        period != null -> "period_${period.key}"
        else -> "default"
    }
    val initialIncompleteIndex = remember(sessionKey) {
        SessionTracker.firstIncompleteIndex(items, effectiveRemainingMap, alreadyComplete) ?: 0
    }
    val clampedInitialIndex = initialIncompleteIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = clampedInitialIndex)
    val pagerState = rememberPagerState(
        initialPage = clampedInitialIndex,
        pageCount = { items.size.coerceAtLeast(1) }
    )
    var lastPage by remember(sessionKey) { mutableIntStateOf(pagerState.currentPage) }

    val currentRemainingMap by rememberUpdatedState(effectiveRemainingMap)
    val currentAlreadyComplete by rememberUpdatedState(alreadyComplete)
    val currentAutoAdvance by rememberUpdatedState(settings.autoAdvanceOnComplete)
    val currentHapticEnabled by rememberUpdatedState(settings.hapticOnTap)
    val currentOnTapItem by rememberUpdatedState(onTapItem)
    val currentOnUndoItem by rememberUpdatedState(onUndoItem)
    val currentOnMarkItemDone by rememberUpdatedState(onMarkItemDone)

    // Scroll to the first incomplete dhikr when opening the session or switching view modes.
    var lastScrolledMode by remember(sessionKey) { mutableStateOf<ReaderViewMode?>(null) }
    var lastHandledTrigger by remember(sessionKey) { mutableIntStateOf(scrollToIncompleteTrigger) }

    LaunchedEffect(sessionKey, viewMode, items.isNotEmpty()) {
        if (items.isEmpty()) return@LaunchedEffect
        if (lastScrolledMode != viewMode) {
            val target = SessionTracker.firstIncompleteIndex(items, currentRemainingMap, currentAlreadyComplete) ?: 0
            val clamped = target.coerceIn(0, items.lastIndex)
            lastScrolledMode = viewMode
            if (viewMode == ReaderViewMode.SINGLE_CARD_SWIPE) {
                lastPage = clamped
                if (pagerState.currentPage != clamped) {
                    pagerState.scrollToPage(clamped)
                }
            } else if (listState.firstVisibleItemIndex != clamped) {
                listState.scrollToItem(clamped)
            }
        }
    }

    // Re-scroll smoothly when a notification deep-link re-targets an already open Reader screen.
    LaunchedEffect(scrollToIncompleteTrigger, items.isNotEmpty(), viewMode) {
        if (items.isEmpty() || scrollToIncompleteTrigger == lastHandledTrigger) return@LaunchedEffect
        lastHandledTrigger = scrollToIncompleteTrigger
        val target = SessionTracker.firstIncompleteIndex(items, currentRemainingMap, currentAlreadyComplete) ?: 0
        val clamped = target.coerceIn(0, items.lastIndex)
        if (viewMode == ReaderViewMode.SINGLE_CARD_SWIPE) {
            lastPage = clamped
            pagerState.animateScrollToPage(clamped)
        } else {
            listState.animateScrollToItem(clamped)
        }
    }

    // Hybrid tracking in Single-Card Swipe mode: swiping deliberately past a 1x item marks it done
    LaunchedEffect(pagerState, items, viewMode) {
        if (viewMode == ReaderViewMode.SINGLE_CARD_SWIPE && !isRecoveryMode) {
            snapshotFlow { pagerState.currentPage }.collect { currentPage ->
                if (currentPage > lastPage && lastPage in items.indices) {
                    val prevItem = items[lastPage]
                    val rem = SessionTracker.remainingFor(prevItem, currentRemainingMap)
                    if (prevItem.targetCount == 1 && rem == 1) {
                        currentOnMarkItemDone(prevItem)
                    }
                }
                lastPage = currentPage
            }
        }
    }

    val handleTap: (Int, DhikrItem) -> Unit = remember(items, viewMode, haptic, scope, listState, pagerState) {
        { index, item ->
            if (currentHapticEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            val currentRem = SessionTracker.remainingFor(item, currentRemainingMap)
            val willCompleteCard = currentRem == 1
            currentOnTapItem(item)

            if (willCompleteCard && currentAutoAdvance) {
                scope.launch {
                    delay(220)
                    val nextIndex = SessionTracker.nextIncompleteIndex(items, currentRemainingMap, afterIndex = index)
                    if (nextIndex != null && nextIndex in items.indices) {
                        if (viewMode == ReaderViewMode.SINGLE_CARD_SWIPE) {
                            lastPage = nextIndex
                            pagerState.animateScrollToPage(nextIndex)
                        } else {
                            listState.animateScrollToItem(nextIndex)
                        }
                    }
                }
            }
        }
    }

    val handleUndo: (DhikrItem) -> Unit = remember(haptic) {
        { item ->
            if (currentHapticEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            currentOnUndoItem(item)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "$doneCount / $totalCount",
                                style = MaterialTheme.typography.labelMedium.tabularNumbers,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("reader_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع"
                            )
                        }
                    },
                    actions = {
                        if (!isRecoveryMode) {
                            IconButton(
                                onClick = {
                                    val next = if (viewMode == ReaderViewMode.VERTICAL_LIST) {
                                        ReaderViewMode.SINGLE_CARD_SWIPE
                                    } else {
                                        ReaderViewMode.VERTICAL_LIST
                                    }
                                    onToggleViewMode(next)
                                },
                                modifier = Modifier.testTag("reader_view_mode_toggle")
                            ) {
                                Icon(
                                    imageVector = if (viewMode == ReaderViewMode.VERTICAL_LIST) {
                                        Icons.Outlined.Swipe
                                    } else {
                                        Icons.Outlined.ViewAgenda
                                    },
                                    contentDescription = "تبديل طريقة العرض"
                                )
                            }

                            IconButton(
                                onClick = { showResetDialog = true },
                                modifier = Modifier.testTag("reader_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "إعادة ضبط الجلسة"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        ) { innerPadding ->
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                ReaderProgressBar(
                    progressFraction = progressFraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )

                if (items.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("لا توجد أذكار محملة")
                    }
                } else if (viewMode == ReaderViewMode.VERTICAL_LIST) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 16.dp,
                            end = 16.dp,
                            bottom = 32.dp + navBarBottom
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(
                            items = items,
                            key = { _, item -> item.id },
                            contentType = { _, item ->
                                if (item.targetCount > 1) "dhikr_card_multi" else "dhikr_card_single"
                            }
                        ) { index, item ->
                            val rem = SessionTracker.remainingFor(item, effectiveRemainingMap)
                            val onTapThisCard = remember(index, item.id, handleTap) {
                                { handleTap(index, item) }
                            }
                            val onUndoThisCard = remember(item.id, handleUndo) {
                                { handleUndo(item) }
                            }
                            val onShareThisCard = remember(item.id, handleShareItem) {
                                { handleShareItem(item) }
                            }
                            DhikrCard(
                                item = item,
                                remaining = rem,
                                style = cardStyle,
                                onTapCount = onTapThisCard,
                                onShareClick = onShareThisCard,
                                onUndoCount = onUndoThisCard
                            )
                        }

                        if (!isRecoveryMode && doneCount < totalCount) {
                            item(key = "mark_remaining_done", contentType = "action_button") {
                                FilledTonalButton(
                                    onClick = {
                                        if (uiState.settings.hapticOnTap) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        onMarkRemainingDone()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("mark_remaining_done_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DoneAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("أتممت الباقي غيباً (إتمام الجلسة)")
                                }
                            }
                        }
                    }
                } else {
                    // Single-Card Swipe Pager Mode
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                            .align(Alignment.CenterHorizontally)
                            .navigationBarsPadding()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            key = { page -> items.getOrNull(page)?.id ?: page },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            pageSpacing = 12.dp
                        ) { page ->
                            val item = items.getOrNull(page) ?: return@HorizontalPager
                            val rem = SessionTracker.remainingFor(item, effectiveRemainingMap)
                            val onTapPageCard = remember(page, item.id, handleTap) {
                                { handleTap(page, item) }
                            }
                            val onUndoPageCard = remember(item.id, handleUndo) {
                                { handleUndo(item) }
                            }
                            val onSharePageCard = remember(item.id, handleShareItem) {
                                { handleShareItem(item) }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.Center
                            ) {
                                DhikrCard(
                                    item = item,
                                    remaining = rem,
                                    style = cardStyle,
                                    onTapCount = onTapPageCard,
                                    onShareClick = onSharePageCard,
                                    isPagerCard = true,
                                    onUndoCount = onUndoPageCard
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        ReaderPagerControls(
                            pagerState = pagerState,
                            totalCount = totalCount,
                            isRecoveryMode = isRecoveryMode,
                            doneCount = doneCount,
                            onMarkRemainingDone = {
                                if (currentHapticEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onMarkRemainingDone()
                            }
                        )
                    }
                }
            }
        }

        var displayedCelebration by remember { mutableStateOf(activeCelebration) }
        LaunchedEffect(activeCelebration) {
            if (activeCelebration != null) {
                displayedCelebration = activeCelebration
            }
        }
        AnimatedVisibility(
            visible = activeCelebration != null,
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            displayedCelebration?.let { celebration ->
                CelebrationOverlay(
                    event = celebration,
                    onDismiss = onDismissCelebration
                )
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("إعادة ضبط العداد؟") },
            text = { Text("سيتم تصفير عدادات هذه الجلسة لتتمكن من قراءتها من جديد.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetSession()
                        showResetDialog = false
                        scope.launch {
                            if (viewMode == ReaderViewMode.SINGLE_CARD_SWIPE) {
                                lastPage = 0
                                pagerState.scrollToPage(0)
                            } else {
                                listState.scrollToItem(0)
                            }
                        }
                    }
                ) {
                    Text("إعادة ضبط")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun ReaderProgressBar(
    progressFraction: Float,
    modifier: Modifier = Modifier
) {
    val animatedHeaderProgress = animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "reader_header_progress"
    )
    val doneAccent = doneAccentColor()
    LinearProgressIndicator(
        progress = { animatedHeaderProgress.value },
        modifier = modifier,
        color = if (progressFraction >= 1f) doneAccent else MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        gapSize = 0.dp,
        drawStopIndicator = {}
    )
}

@Composable
private fun ReaderPagerControls(
    pagerState: PagerState,
    totalCount: Int,
    isRecoveryMode: Boolean,
    doneCount: Int,
    onMarkRemainingDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentPage by remember(pagerState) {
        derivedStateOf { pagerState.currentPage }
    }
    val lastIndex = (totalCount - 1).coerceAtLeast(0)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = {
                scope.launch {
                    val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                    pagerState.animateScrollToPage(prev)
                }
            },
            enabled = currentPage > 0,
            modifier = Modifier.height(48.dp)
        ) {
            Text("السابق")
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = "${currentPage + 1} من $totalCount",
                style = MaterialTheme.typography.labelLarge.tabularNumbers,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        if (currentPage < lastIndex) {
            Button(
                onClick = {
                    scope.launch {
                        val next = (pagerState.currentPage + 1).coerceAtMost(lastIndex)
                        pagerState.animateScrollToPage(next)
                    }
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text("التالي")
            }
        } else if (!isRecoveryMode && doneCount < totalCount) {
            Button(
                onClick = onMarkRemainingDone,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("mark_remaining_done_pager_button")
            ) {
                Text("إتمام الباقي")
            }
        } else {
            Spacer(modifier = Modifier.width(72.dp))
        }
    }
}
