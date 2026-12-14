package com.ns.adhkari.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Alarm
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
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.ns.adhkari.ui.components.StreakCompanionBanner
import com.ns.adhkari.ui.theme.AmberWarning
import com.ns.adhkari.ui.theme.DoneGreen
import com.ns.adhkari.ui.theme.EveningTeal
import com.ns.adhkari.ui.theme.MorningGold
import java.text.SimpleDateFormat
import java.util.Date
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
    bottomNavReserve: Dp = 0.dp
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val categoryRows = remember { AdhkarCategory.entries.chunked(2) }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 900.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 12.dp,
                    end = 16.dp,
                    bottom = 16.dp + bottomNavReserve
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
                        onStartRecovery = onOpenRecovery
                    )
                }

                if (!uiState.permissionHealth.notificationsGranted) {
                    item(key = "notif_warning", contentType = "notif_warning") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = AmberWarning.copy(alpha = 0.14f)
                            ),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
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
                                        imageVector = Icons.Outlined.NotificationsActive,
                                        contentDescription = null,
                                        tint = AmberWarning
                                    )
                                    Text(
                                        text = "فعّل الإشعارات لتصلك مواعيد الأذكار والآيات اليومية",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                FilledTonalButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            PermissionHealthHelper.openNotificationSettings(context)
                                        }
                                    },
                                    modifier = Modifier.testTag("home_enable_notifications_button")
                                ) {
                                    Text("تفعيل")
                                }
                            }
                        }
                    }
                }

                item(key = "sessions_section", contentType = "sessions_section") {
                    val morningSnooze = remember(uiState.reminderConfig.activeSnoozes) {
                        uiState.reminderConfig.activeSnoozes.firstOrNull { it.period == AdhkarPeriod.MORNING }
                    }
                    val eveningSnooze = remember(uiState.reminderConfig.activeSnoozes) {
                        uiState.reminderConfig.activeSnoozes.firstOrNull { it.period == AdhkarPeriod.EVENING }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isWide = maxWidth >= 600.dp
                        if (isWide) {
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
                                    onOpenReader = { onOpenReader(AdhkarPeriod.MORNING) },
                                    onSnoozeMinutes = { onSnoozeMinutes(AdhkarPeriod.MORNING, it) },
                                    onOpenTimePicker = { timePickerPeriod = AdhkarPeriod.MORNING },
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
                                    onOpenReader = { onOpenReader(AdhkarPeriod.EVENING) },
                                    onSnoozeMinutes = { onSnoozeMinutes(AdhkarPeriod.EVENING, it) },
                                    onOpenTimePicker = { timePickerPeriod = AdhkarPeriod.EVENING },
                                    onCancelSnooze = onCancelSnooze,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                SessionActionCard(
                                    period = AdhkarPeriod.MORNING,
                                    itemCount = uiState.morningItems.size,
                                    minutesLeft = uiState.morningMinutesLeft,
                                    progressFraction = uiState.morningProgressFraction,
                                    status = uiState.morningStatus,
                                    activeSnooze = morningSnooze,
                                    onOpenReader = { onOpenReader(AdhkarPeriod.MORNING) },
                                    onSnoozeMinutes = { onSnoozeMinutes(AdhkarPeriod.MORNING, it) },
                                    onOpenTimePicker = { timePickerPeriod = AdhkarPeriod.MORNING },
                                    onCancelSnooze = onCancelSnooze
                                )
                                SessionActionCard(
                                    period = AdhkarPeriod.EVENING,
                                    itemCount = uiState.eveningItems.size,
                                    minutesLeft = uiState.eveningMinutesLeft,
                                    progressFraction = uiState.eveningProgressFraction,
                                    status = uiState.eveningStatus,
                                    activeSnooze = eveningSnooze,
                                    onOpenReader = { onOpenReader(AdhkarPeriod.EVENING) },
                                    onSnoozeMinutes = { onSnoozeMinutes(AdhkarPeriod.EVENING, it) },
                                    onOpenTimePicker = { timePickerPeriod = AdhkarPeriod.EVENING },
                                    onCancelSnooze = onCancelSnooze
                                )
                            }
                        }
                    }
                }

                item(key = "misbaha_card", contentType = "misbaha_card") {
                    MisbahaHomeCard(
                        activePhrase = uiState.tasbihState.activePreset.phraseAr,
                        todayCount = uiState.tasbihState.todayCount,
                        totalAllTime = uiState.tasbihState.totalAllTimeCount,
                        onOpenMisbaha = onOpenMisbaha
                    )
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

                itemsIndexed(
                    items = categoryRows,
                    key = { idx, _ -> "category_row_$idx" },
                    contentType = { _, _ -> "category_row" }
                ) { _, rowItems ->
                    CategoryRow(
                        rowItems = rowItems,
                        categoryCounts = uiState.categoryCounts,
                        onOpenCategory = onOpenCategory
                    )
                }

                item(key = "bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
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
    val accent = if (isMorning) MorningGold else EveningTeal
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "session_card_scale"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "session_progress"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .testTag("session_card_${period.key}")
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onOpenReader
            ),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (status == SessionStatus.DONE) {
                DoneGreen.copy(alpha = 0.65f)
            } else {
                accent.copy(alpha = 0.45f)
            }
        )
    ) {
        Column {
            // Flat Solid Color-Blocked Header (No Gradients)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 16.dp, vertical = 18.dp),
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
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = DoneGreen
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "مكتمل",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "تم",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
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
                        color = if (status == SessionStatus.DONE) DoneGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${(progressFraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = if (status == SessionStatus.DONE) DoneGreen else accent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                // Quick Snooze Chips on incomplete cards
                if (status != SessionStatus.DONE) {
                    if (activeSnooze != null) {
                        val timeFormatted = remember(activeSnooze.triggerAtEpochMillis) {
                            SimpleDateFormat("HH:mm", Locale.US).format(Date(activeSnooze.triggerAtEpochMillis))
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
                                    onClick = { onCancelSnooze(activeSnooze) },
                                    modifier = Modifier.size(32.dp)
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

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Snooze,
                            contentDescription = "تأجيل",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .align(Alignment.CenterVertically)
                        )
                        QuickSnoozeChip(label = "+15د", onClick = { onSnoozeMinutes(15) })
                        QuickSnoozeChip(label = "+30د", onClick = { onSnoozeMinutes(30) })
                        QuickSnoozeChip(label = "+1س", onClick = { onSnoozeMinutes(60) })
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
private fun MisbahaHomeCard(
    activePhrase: String,
    todayCount: Int,
    totalAllTime: Long,
    onOpenMisbaha: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "misbaha_home_scale"
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .testTag("home_misbaha_card")
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onOpenMisbaha
            ),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f))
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
        rowItems.forEach { category ->
            val count = categoryCounts[category] ?: 0
            val (icon, accent) = when (category) {
                AdhkarCategory.SLEEP -> Icons.Outlined.Bedtime to EveningTeal
                AdhkarCategory.POST_PRAYER -> Icons.Outlined.Mosque to MaterialTheme.colorScheme.primary
                AdhkarCategory.WAKING -> Icons.Outlined.WbTwilight to MorningGold
                AdhkarCategory.DUAS -> Icons.Outlined.AutoAwesome to MaterialTheme.colorScheme.secondary
            }
            val interactionSource = remember(category.key) { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val cardScale by animateFloatAsState(
                targetValue = if (isPressed) 0.975f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "cat_scale_${category.key}"
            )
            Card(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                    }
                    .testTag("category_card_${category.key}")
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = { onOpenCategory(category) }
                    ),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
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
                            color = accent.copy(alpha = 0.14f)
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
                            text = "$count أذكار",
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
