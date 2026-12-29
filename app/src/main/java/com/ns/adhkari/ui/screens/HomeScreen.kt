package com.ns.adhkari.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ns.adhkari.model.AdhkarCategory
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.SessionStatus
import com.ns.adhkari.model.SnoozeEntry
import com.ns.adhkari.notifications.PermissionHealthHelper
import com.ns.adhkari.ui.AdhkariUiState
import com.ns.adhkari.ui.components.AdhkariStatusPill
import com.ns.adhkari.ui.components.AdhkariWarningBanner
import com.ns.adhkari.ui.components.StreakCompanionBanner
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.doneAccentColor
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: AdhkariUiState,
    onOpenReader: (AdhkarPeriod) -> Unit,
    onOpenCategory: (AdhkarCategory) -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenMisbaha: () -> Unit,
    onSnoozeMinutes: (AdhkarPeriod, Int) -> Unit,
    onSnoozePickTime: (AdhkarPeriod, Int, Int) -> Unit,
    onCancelSnooze: (SnoozeEntry) -> Unit,
    onPermissionResult: () -> Unit,
    bottomNavReserve: Dp = 0.dp,
    misbahaCardContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    var timePickerPeriod by remember { mutableStateOf<AdhkarPeriod?>(null) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onPermissionResult()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "أذكاري",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "حِصنك اليومي بدون إعلانات",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
            val isWide = maxWidth >= 600.dp
            val categoryRows = remember { AdhkarCategory.entries.chunked(2) }
            val morningSnooze = remember(uiState.reminderConfig.activeSnoozes) {
                uiState.reminderConfig.activeSnoozes.firstOrNull { it.period == AdhkarPeriod.MORNING }
            }
            val eveningSnooze = remember(uiState.reminderConfig.activeSnoozes) {
                uiState.reminderConfig.activeSnoozes.firstOrNull { it.period == AdhkarPeriod.EVENING }
            }
            val openMorningReader = remember(onOpenReader) { { onOpenReader(AdhkarPeriod.MORNING) } }
            val openEveningReader = remember(onOpenReader) { { onOpenReader(AdhkarPeriod.EVENING) } }
            val snoozeMorningMinutes = remember(onSnoozeMinutes) {
                { mins: Int -> onSnoozeMinutes(AdhkarPeriod.MORNING, mins) }
            }
            val snoozeEveningMinutes = remember(onSnoozeMinutes) {
                { mins: Int -> onSnoozeMinutes(AdhkarPeriod.EVENING, mins) }
            }
            val openMorningTimePicker = remember { { timePickerPeriod = AdhkarPeriod.MORNING } }
            val openEveningTimePicker = remember { { timePickerPeriod = AdhkarPeriod.EVENING } }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 900.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 12.dp,
                    end = 16.dp,
                    bottom = 24.dp + bottomNavReserve + navBarBottom
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "companion_banner", contentType = "companion_banner") {
                    StreakCompanionBanner(
                        effectiveStreak = uiState.effectiveStreak,
                        bestStreak = uiState.streakState.bestStreak,
                        companionStatus = uiState.companionStatus,
                        morningStatus = uiState.morningStatus,
                        eveningStatus = uiState.eveningStatus,
                        onStartRecovery = onOpenRecovery,
                        lastSevenDays = uiState.lastSevenDays
                    )
                }

                if (!uiState.permissionHealth.notificationsGranted) {
                    item(key = "notif_warning", contentType = "notif_warning") {
                        AdhkariWarningBanner(
                            icon = Icons.Outlined.NotificationsActive,
                            message = "فعّل الإشعارات لتصلك مواعيد الأذكار والآيات اليومية",
                            actionLabel = "تفعيل",
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    PermissionHealthHelper.openNotificationSettings(context)
                                }
                            },
                            actionTestTag = "home_enable_notifications_button"
                        )
                    }
                }

                if (isWide) {
                    item(key = "sessions_row_wide", contentType = "sessions_row_wide") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            SessionActionCard(
                                period = AdhkarPeriod.MORNING,
                                itemCount = uiState.morningItems.size,
                                minutesLeft = uiState.morningMinutesLeft,
                                progressFraction = uiState.morningProgressFraction,
                                status = uiState.morningStatus,
                                activeSnooze = morningSnooze,
                                onOpenReader = openMorningReader,
                                onSnoozeMinutes = snoozeMorningMinutes,
                                onOpenTimePicker = openMorningTimePicker,
                                onCancelSnooze = onCancelSnooze,
                                modifier = Modifier.weight(1f)
                            )
                            SessionActionCard(
                                period = AdhkarPeriod.EVENING,
                                itemCount = uiState.eveningItems.size,
                                minutesLeft = uiState.eveningMinutesLeft,
                                progressFraction = uiState.eveningProgressFraction,
                                status = uiState.eveningStatus,
                                activeSnooze = eveningSnooze,
                                onOpenReader = openEveningReader,
                                onSnoozeMinutes = snoozeEveningMinutes,
                                onOpenTimePicker = openEveningTimePicker,
                                onCancelSnooze = onCancelSnooze,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    item(key = "session_card_morning", contentType = "session_card") {
                        SessionActionCard(
                            period = AdhkarPeriod.MORNING,
                            itemCount = uiState.morningItems.size,
                            minutesLeft = uiState.morningMinutesLeft,
                            progressFraction = uiState.morningProgressFraction,
                            status = uiState.morningStatus,
                            activeSnooze = morningSnooze,
                            onOpenReader = openMorningReader,
                            onSnoozeMinutes = snoozeMorningMinutes,
                            onOpenTimePicker = openMorningTimePicker,
                            onCancelSnooze = onCancelSnooze
                        )
                    }
                    item(key = "session_card_evening", contentType = "session_card") {
                        SessionActionCard(
                            period = AdhkarPeriod.EVENING,
                            itemCount = uiState.eveningItems.size,
                            minutesLeft = uiState.eveningMinutesLeft,
                            progressFraction = uiState.eveningProgressFraction,
                            status = uiState.eveningStatus,
                            activeSnooze = eveningSnooze,
                            onOpenReader = openEveningReader,
                            onSnoozeMinutes = snoozeEveningMinutes,
                            onOpenTimePicker = openEveningTimePicker,
                            onCancelSnooze = onCancelSnooze
                        )
                    }
                }

                item(key = "misbaha_card", contentType = "misbaha_card") {
                    if (misbahaCardContent != null) {
                        misbahaCardContent()
                    } else {
                        MisbahaHomeCard(
                            activePhrase = uiState.tasbihState.activePreset.phraseAr,
                            todayCount = uiState.tasbihState.todayCount,
                            totalAllTime = uiState.tasbihState.totalAllTimeCount,
                            onOpenMisbaha = onOpenMisbaha
                        )
                    }
                }

                item(key = "categories_header", contentType = "section_header") {
                    Text(
                        text = "أذكار وأدعية يومية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                items(
                    items = categoryRows,
                    key = { rowItems -> "category_row_${rowItems.joinToString("_") { it.key }}" },
                    contentType = { "category_row" }
                ) { rowItems ->
                    CategoryRow(
                        rowItems = rowItems,
                        categoryCounts = uiState.categoryCounts,
                        onOpenCategory = onOpenCategory
                    )
                }
            }
        }
    }

    timePickerPeriod?.let { targetPeriod ->
        val timeState = rememberTimePickerState(
            initialHour = if (targetPeriod == AdhkarPeriod.MORNING) 8 else 20,
            initialMinute = 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { timePickerPeriod = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSnoozePickTime(targetPeriod, timeState.hour, timeState.minute)
                        timePickerPeriod = null
                    }
                ) {
                    Text("تحديد")
                }
            },
            dismissButton = {
                TextButton(onClick = { timePickerPeriod = null }) {
                    Text("إلغاء")
                }
            },
            title = { Text("تذكيري لاحقاً (${targetPeriod.titleAr})") },
            text = { TimePicker(state = timeState) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionActionCard(
    period: AdhkarPeriod,
    itemCount: Int,
    minutesLeft: Int,
    progressFraction: Float,
    status: SessionStatus,
    activeSnooze: SnoozeEntry?,
    onOpenReader: () -> Unit,
    onSnoozeMinutes: (Int) -> Unit,
    onOpenTimePicker: () -> Unit,
    onCancelSnooze: (SnoozeEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val isMorning = period == AdhkarPeriod.MORNING
    val tokens = AdhkariThemeTokens.colors
    val accent = if (isMorning) tokens.morning else tokens.evening
    val accentContainer = if (isMorning) tokens.morningContainer else tokens.eveningContainer
    val doneAccent = doneAccentColor()
    val interactionSource = remember { MutableInteractionSource() }
    val clampedProgress = progressFraction.coerceIn(0f, 1f)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("session_card_${period.key}")
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onOpenReader
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (status == SessionStatus.DONE) {
                doneAccent.copy(alpha = 0.50f)
            } else {
                tokens.cardBorder
            }
        )
    ) {
        Column {
            // Soft Tinted Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentContainer)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accent
                    ) {
                        Icon(
                            imageVector = if (isMorning) Icons.Filled.WbSunny else Icons.Filled.NightsStay,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = period.titleAr,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (status == SessionStatus.DONE) {
                                "$itemCount ذكراً • مكتملة اليوم"
                            } else {
                                "$itemCount ذكراً • قرابة $minutesLeft د متبقية"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (status == SessionStatus.DONE) {
                    AdhkariStatusPill(
                        label = "مكتملة",
                        containerColor = doneAccent,
                        contentColor = Color.White,
                        icon = Icons.Filled.CheckCircle
                    )
                }
            }

            // Progress & Quick Snooze Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = status.labelAr,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (status == SessionStatus.DONE) doneAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${(progressFraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                LinearProgressIndicator(
                    progress = { clampedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = if (status == SessionStatus.DONE) doneAccent else accent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )

                // Quick Snooze Chips on incomplete cards
                if (status != SessionStatus.DONE) {
                    if (activeSnooze != null) {
                        val timeFormatted = remember(activeSnooze.triggerAtEpochMillis) {
                            val cal = Calendar.getInstance().apply {
                                timeInMillis = activeSnooze.triggerAtEpochMillis
                            }
                            String.format(
                                Locale.US,
                                "%02d:%02d",
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = accent.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Snooze,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "غفوة مجدولة الساعة $timeFormatted",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = { onCancelSnooze(activeSnooze) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "إلغاء الغفوة",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    val snooze15 = remember(onSnoozeMinutes) { { onSnoozeMinutes(15) } }
                    val snooze30 = remember(onSnoozeMinutes) { { onSnoozeMinutes(30) } }
                    val snooze60 = remember(onSnoozeMinutes) { { onSnoozeMinutes(60) } }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Snooze,
                            contentDescription = "غفوة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .align(Alignment.CenterVertically)
                        )
                        QuickSnoozeChip(label = "+15د", onClick = snooze15)
                        QuickSnoozeChip(label = "+30د", onClick = snooze30)
                        QuickSnoozeChip(label = "+1س", onClick = snooze60)
                        QuickSnoozeChip(label = "اختر وقتاً", onClick = onOpenTimePicker)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSnoozeChip(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
internal fun MisbahaHomeCard(
    activePhrase: String,
    todayCount: Int,
    totalAllTime: Long,
    onOpenMisbaha: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val tokens = AdhkariThemeTokens.colors
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_misbaha_card")
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onOpenMisbaha
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tokens.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(11.dp)
                            .size(24.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "المسبحة الإلكترونية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = activePhrase,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text(
                        text = "تسبيح اليوم: $todayCount • الإجمالي: $totalAllTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "تسبيح",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    rowItems: List<AdhkarCategory>,
    categoryCounts: Map<AdhkarCategory, Int>,
    onOpenCategory: (AdhkarCategory) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val tokens = AdhkariThemeTokens.colors
        rowItems.forEach { category ->
            val count = categoryCounts[category] ?: 0
            val (icon, accent, iconBg) = when (category) {
                AdhkarCategory.SLEEP -> Triple(Icons.Outlined.Bedtime, tokens.evening, tokens.eveningContainer)
                AdhkarCategory.POST_PRAYER -> Triple(
                    Icons.Outlined.Mosque,
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.primaryContainer
                )
                AdhkarCategory.WAKING -> Triple(Icons.Outlined.WbTwilight, tokens.morning, tokens.morningContainer)
                AdhkarCategory.DUAS -> Triple(
                    Icons.Outlined.AutoAwesome,
                    MaterialTheme.colorScheme.secondary,
                    MaterialTheme.colorScheme.secondaryContainer
                )
            }
            val interactionSource = remember(category.key) { MutableInteractionSource() }
            val onCategoryClick = remember(category, onOpenCategory) {
                { onOpenCategory(category) }
            }
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("category_card_${category.key}")
                    .clip(MaterialTheme.shapes.large)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onCategoryClick
                    ),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, tokens.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = iconBg
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(20.dp)
                            )
                        }
                        Text(
                            text = if (category == AdhkarCategory.POST_PRAYER) "5 صلوات" else "$count أذكار",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = category.titleAr,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = category.subtitleAr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
