package com.ns.adhkari.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.ReminderSlot
import com.ns.adhkari.model.SnoozeEntry
import com.ns.adhkari.notifications.NotificationScheduler
import com.ns.adhkari.notifications.PermissionHealthHelper
import com.ns.adhkari.ui.AdhkariUiState
import com.ns.adhkari.ui.components.AdhkariCardSlice
import com.ns.adhkari.ui.components.CardSlicePosition
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.tabularNumbers
import java.util.Calendar
import java.util.Locale

private sealed interface SlotDialogRequest {
    data class AddMorning(val defaultHour: Int = 7, val defaultMinute: Int = 0) : SlotDialogRequest
    data class AddEvening(val defaultHour: Int = 18, val defaultMinute: Int = 30) : SlotDialogRequest
    data class AddMini(val defaultHour: Int = 13, val defaultMinute: Int = 0) : SlotDialogRequest
    data class EditSlot(val isMorning: Boolean, val slot: ReminderSlot) : SlotDialogRequest
    data class EditMini(val slot: ReminderSlot) : SlotDialogRequest
}

private val HOURLY_INTERVAL_OPTIONS = listOf(
    30 to "كل 30 د",
    60 to "كل ساعة",
    120 to "كل ساعتين",
    180 to "كل 3 ساعات"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemindersScreen(
    uiState: AdhkariUiState,
    onAddSlot: (isMorning: Boolean, hour: Int, minute: Int) -> Unit,
    onToggleSlot: (isMorning: Boolean, slotId: String) -> Unit,
    onUpdateSlotTime: (isMorning: Boolean, slotId: String, hour: Int, minute: Int) -> Unit,
    onDeleteSlot: (isMorning: Boolean, slotId: String) -> Unit,
    onToggleSmartAutoCancel: (Boolean) -> Unit,
    onToggleMiniReminders: (Boolean) -> Unit,
    onAddMiniSlot: (Int, Int) -> Unit,
    onToggleMiniSlot: (String) -> Unit,
    onUpdateMiniSlotTime: (String, Int, Int) -> Unit,
    onDeleteMiniSlot: (String) -> Unit,
    onToggleHourlyRandom: (Boolean) -> Unit,
    onHourlyIntervalChange: (Int) -> Unit,
    onHourlyWindowChange: (Int, Int) -> Unit,
    onToggleOverlayBubble: (Boolean) -> Boolean,
    onTestFloatingBubble: () -> Boolean,
    onCancelSnooze: (SnoozeEntry) -> Unit,
    onTestNotification: (AdhkarPeriod) -> Unit,
    onTestMiniNotification: () -> Unit,
    onPermissionResult: () -> Unit,
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    bottomNavReserve: Dp = 0.dp
) {
    val context = LocalContext.current
    var dialogRequest by remember { mutableStateOf<SlotDialogRequest?>(null) }
    var showOverlayPermissionDialog by remember { mutableStateOf(false) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onPermissionResult()
    }

    val openAddMorning = remember { { dialogRequest = SlotDialogRequest.AddMorning() } }
    val openAddEvening = remember { { dialogRequest = SlotDialogRequest.AddEvening() } }
    val openAddMini = remember { { dialogRequest = SlotDialogRequest.AddMini() } }
    val openOverlayDialog = remember { { showOverlayPermissionDialog = true } }
    val openExactAlarmSettings = remember(context) {
        { PermissionHealthHelper.openExactAlarmSettings(context) }
    }
    val openBatterySettings = remember(context) {
        { PermissionHealthHelper.openBatterySettings(context) }
    }
    val requestNotificationsPermission = remember(context, notificationPermLauncher) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                PermissionHealthHelper.openNotificationSettings(context)
            }
        }
    }
    val onOverlayBubbleCheckedChange = remember(onToggleOverlayBubble) {
        { checked: Boolean ->
            val applied = onToggleOverlayBubble(checked)
            if (!applied) {
                showOverlayPermissionDialog = true
            }
        }
    }
    val onTestBubbleClick = remember(onTestFloatingBubble) {
        {
            val launched = onTestFloatingBubble()
            if (!launched) {
                showOverlayPermissionDialog = true
            }
        }
    }
    val onSelectDayWindow = remember(onHourlyWindowChange) { { onHourlyWindowChange(8, 22) } }
    val onSelectFullDayWindow = remember(onHourlyWindowChange) { { onHourlyWindowChange(0, 24) } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("التنبيهات والغفوة", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("reminders_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع"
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            val tokens = AdhkariThemeTokens.colors
            val cfg = uiState.reminderConfig
            val permHealth = uiState.permissionHealth
            val overlayAllowed = permHealth.overlayAllowed
            val needsCorePerms = !permHealth.notificationsGranted || !permHealth.exactAlarmsAllowed
            val needsBatteryForOverlay = cfg.overlayBubbleEnabled && !permHealth.batteryUnrestricted

            val onTestMorningNotifClick = remember(permHealth.notificationsGranted, notificationPermLauncher, onTestNotification) {
                {
                    if (!permHealth.notificationsGranted &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onTestNotification(AdhkarPeriod.MORNING)
                    }
                }
            }
            val onTestMiniNotifClick = remember(permHealth.notificationsGranted, notificationPermLauncher, onTestMiniNotification) {
                {
                    if (!permHealth.notificationsGranted &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onTestMiniNotification()
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 16.dp,
                    end = 16.dp,
                    bottom = 28.dp + bottomNavReserve + navBarBottom
                ),
                verticalArrangement = Arrangement.Top
            ) {
                if (needsCorePerms || needsBatteryForOverlay) {
                    item(key = "perm_warning", contentType = "perm_warning") {
                        Box(modifier = Modifier.padding(bottom = 16.dp)) {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = tokens.warningContainer
                                ),
                                border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = tokens.warning
                                        )
                                        Text(
                                            text = if (needsCorePerms) {
                                                "تأكد من تفعيل أذونات التنبيه لضمان دقة المواعيد"
                                            } else {
                                                "استثنِ التطبيق من توفير البطارية لضمان ظهور الفقاعة في الخلفية"
                                            },
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (!permHealth.notificationsGranted) {
                                            FilledTonalButton(
                                                onClick = requestNotificationsPermission,
                                                modifier = Modifier.testTag("reminders_enable_notifications_button")
                                            ) {
                                                Text("تفعيل الإشعارات")
                                            }
                                        }
                                        if (!permHealth.exactAlarmsAllowed) {
                                            OutlinedButton(
                                                onClick = openExactAlarmSettings,
                                                modifier = Modifier.testTag("reminders_exact_alarms_button")
                                            ) {
                                                Text("المنبهات الدقيقة")
                                            }
                                        }
                                        if (needsBatteryForOverlay) {
                                            OutlinedButton(
                                                onClick = openBatterySettings,
                                                modifier = Modifier.testTag("reminders_battery_settings_button")
                                            ) {
                                                Text("استثناء البطارية")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Morning Slots
                item(key = "morning_header", contentType = "slot_group_header") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.TOP,
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 10.dp)
                    ) {
                        ReminderGroupHeader(
                            title = "تنبيهات الصباح",
                            subtitle = "يمكنك إضافة أكثر من موعد (تذكير أساسي + متابعة)",
                            icon = Icons.Outlined.WbSunny,
                            accent = tokens.morning,
                            accentContainer = tokens.morningContainer
                        )
                    }
                }

                items(
                    items = cfg.morningSlots,
                    key = { "morning_${it.id}" },
                    contentType = { "slot_row" }
                ) { slot ->
                    val canDelete = cfg.morningSlots.size > 1
                    val onToggle = remember(slot.id, onToggleSlot) { { onToggleSlot(true, slot.id) } }
                    val onEdit = remember(slot) { { dialogRequest = SlotDialogRequest.EditSlot(true, slot) } }
                    val onDelete = remember(slot.id, onDeleteSlot) { { onDeleteSlot(true, slot.id) } }
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp)
                    ) {
                        SlotRow(
                            slot = slot,
                            canDelete = canDelete,
                            onToggle = onToggle,
                            onEdit = onEdit,
                            onDelete = onDelete
                        )
                    }
                }

                item(key = "morning_add", contentType = "slot_add_button") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.BOTTOM,
                        contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 16.dp),
                        bottomSpacing = 16.dp
                    ) {
                        OutlinedButton(
                            onClick = openAddMorning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_morning_slot_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إضافة موعد جديد")
                        }
                    }
                }

                // Evening Slots
                item(key = "evening_header", contentType = "slot_group_header") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.TOP,
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 10.dp)
                    ) {
                        ReminderGroupHeader(
                            title = "تنبيهات المساء",
                            subtitle = "مواعيد مرنة لأذكار المساء وحفظ الورد اليومي",
                            icon = Icons.Outlined.NightsStay,
                            accent = tokens.evening,
                            accentContainer = tokens.eveningContainer
                        )
                    }
                }

                items(
                    items = cfg.eveningSlots,
                    key = { "evening_${it.id}" },
                    contentType = { "slot_row" }
                ) { slot ->
                    val canDelete = cfg.eveningSlots.size > 1
                    val onToggle = remember(slot.id, onToggleSlot) { { onToggleSlot(false, slot.id) } }
                    val onEdit = remember(slot) { { dialogRequest = SlotDialogRequest.EditSlot(false, slot) } }
                    val onDelete = remember(slot.id, onDeleteSlot) { { onDeleteSlot(false, slot.id) } }
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp)
                    ) {
                        SlotRow(
                            slot = slot,
                            canDelete = canDelete,
                            onToggle = onToggle,
                            onEdit = onEdit,
                            onDelete = onDelete
                        )
                    }
                }

                item(key = "evening_add", contentType = "slot_add_button") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.BOTTOM,
                        contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 16.dp),
                        bottomSpacing = 16.dp
                    ) {
                        OutlinedButton(
                            onClick = openAddEvening,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_evening_slot_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إضافة موعد جديد")
                        }
                    }
                }

                // Smart Same-Day Auto-Cancel
                item(key = "smart_auto_cancel", contentType = "switch_card") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.SINGLE,
                        contentPadding = PaddingValues(16.dp),
                        bottomSpacing = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "إلغاء تلقائي لباقي تنبيهات اليوم عند الإتمام",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "عند إتمامك لأذكار الصباح أو المساء يتم إلغاء تنبيهات المتابعة لنفس اليوم فقط دون المساس بالأيام القادمة.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = cfg.smartSameDayAutoCancel,
                                onCheckedChange = onToggleSmartAutoCancel,
                                modifier = Modifier.testTag("smart_autocancel_switch")
                            )
                        }
                    }
                }

                // Hourly Random Adhkar
                val hourlyEnabled = cfg.hourlyRandomEnabled
                item(key = "hourly_toggle", contentType = "hourly_toggle") {
                    AdhkariCardSlice(
                        position = if (hourlyEnabled) CardSlicePosition.TOP else CardSlicePosition.SINGLE,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 16.dp,
                            end = 16.dp,
                            bottom = if (hourlyEnabled) 12.dp else 16.dp
                        ),
                        bottomSpacing = if (hourlyEnabled) 0.dp else 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(8.dp)
                                            .size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "تذكير دوري بأذكار وآيات عشوائية",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "يعرض ذكراً أو آية قصيرة (الله أكبر، أستغفر الله، آيات قرآنية) تلقائياً خلال اليوم",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = hourlyEnabled,
                                onCheckedChange = onToggleHourlyRandom,
                                modifier = Modifier.testTag("hourly_random_switch")
                            )
                        }
                    }
                }

                if (hourlyEnabled) {
                    item(key = "hourly_interval", contentType = "hourly_chips") {
                        AdhkariCardSlice(
                            position = CardSlicePosition.MIDDLE,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            Text(
                                text = "التكرار الدوري",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HOURLY_INTERVAL_OPTIONS.forEach { (minutes, label) ->
                                    val onSelectInterval = remember(minutes, onHourlyIntervalChange) {
                                        { onHourlyIntervalChange(minutes) }
                                    }
                                    FilterChip(
                                        selected = cfg.hourlyIntervalMinutes == minutes,
                                        onClick = onSelectInterval,
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("hourly_interval_$minutes")
                                    )
                                }
                            }
                        }
                    }

                    item(key = "hourly_window", contentType = "hourly_chips") {
                        AdhkariCardSlice(
                            position = CardSlicePosition.BOTTOM,
                            contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            bottomSpacing = 16.dp
                        ) {
                            Text(
                                text = "ساعات النشاط",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = cfg.hourlyStartHour == 8 && cfg.hourlyEndHour == 22,
                                    onClick = onSelectDayWindow,
                                    label = { Text("نهاراً (08:00 - 22:00)") }
                                )
                                FilterChip(
                                    selected = cfg.hourlyStartHour == 0 && cfg.hourlyEndHour >= 24,
                                    onClick = onSelectFullDayWindow,
                                    label = { Text("طوال اليوم (24 ساعة)") }
                                )
                            }
                        }
                    }
                }

                // Daytime Mini-Reminders (Custom Fixed Times)
                val miniEnabled = cfg.miniRemindersEnabled
                item(key = "mini_toggle", contentType = "mini_toggle") {
                    AdhkariCardSlice(
                        position = if (miniEnabled) CardSlicePosition.TOP else CardSlicePosition.SINGLE,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 16.dp,
                            end = 16.dp,
                            bottom = if (miniEnabled) 12.dp else 16.dp
                        ),
                        bottomSpacing = if (miniEnabled) 0.dp else 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "أذكار وآيات عشوائية خلال اليوم",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "تظهر كإشعار علوي أو فقاعة عائمة عند تفعيلها (مثل: الله أكبر، أستغفر الله، وآيات قصيرة من القرآن)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = miniEnabled,
                                onCheckedChange = onToggleMiniReminders,
                                modifier = Modifier.testTag("mini_reminders_switch")
                            )
                        }
                    }
                }

                if (miniEnabled) {
                    item(key = "mini_divider", contentType = "slice_divider") {
                        AdhkariCardSlice(
                            position = CardSlicePosition.MIDDLE,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }

                    items(
                        items = cfg.miniReminderSlots,
                        key = { "mini_${it.id}" },
                        contentType = { "slot_row" }
                    ) { slot ->
                        val canDelete = cfg.miniReminderSlots.size > 1
                        val onToggle = remember(slot.id, onToggleMiniSlot) { { onToggleMiniSlot(slot.id) } }
                        val onEdit = remember(slot) { { dialogRequest = SlotDialogRequest.EditMini(slot) } }
                        val onDelete = remember(slot.id, onDeleteMiniSlot) { { onDeleteMiniSlot(slot.id) } }
                        AdhkariCardSlice(
                            position = CardSlicePosition.MIDDLE,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp)
                        ) {
                            SlotRow(
                                slot = slot,
                                canDelete = canDelete,
                                onToggle = onToggle,
                                onEdit = onEdit,
                                onDelete = onDelete
                            )
                        }
                    }

                    item(key = "mini_add", contentType = "slot_add_button") {
                        AdhkariCardSlice(
                            position = CardSlicePosition.BOTTOM,
                            contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 16.dp),
                            bottomSpacing = 16.dp
                        ) {
                            OutlinedButton(
                                onClick = openAddMini,
                                enabled = cfg.miniReminderSlots.size < NotificationScheduler.MAX_SLOTS_PER_GROUP,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("add_mini_slot_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إضافة وقت للذكر الخفيف")
                            }
                        }
                    }
                }

                // Floating Messenger-style Bubble (applies to both hourly and fixed-time mini reminders)
                item(key = "floating_bubble_card", contentType = "floating_bubble") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.SINGLE,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        bottomSpacing = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "فقاعة عائمة فوق التطبيقات",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (overlayAllowed) {
                                        "إذن الظهور فوق التطبيقات مفعّل ✓ — تنطبق على الأذكار الدورية والأوقات المحددة وتختفي بضغطة"
                                    } else {
                                        "تعرض الأذكار الدورية والأوقات المحددة فوق التطبيقات وتختفي بنقرة (يتطلب إذن الظهور فوق التطبيقات)"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = cfg.overlayBubbleEnabled && overlayAllowed,
                                onCheckedChange = onOverlayBubbleCheckedChange,
                                modifier = Modifier.testTag("overlay_bubble_switch")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!overlayAllowed) {
                                Button(
                                    onClick = openOverlayDialog,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("grant_overlay_button")
                                ) {
                                    Text("تفعيل إذن الفقاعة")
                                }
                            }
                            FilledTonalButton(
                                onClick = onTestBubbleClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("test_floating_bubble_button")
                            ) {
                                Text("تجربة الفقاعة الآن")
                            }
                        }
                    }
                }

                // Active Snoozes + Notification Drawer Actions Test
                item(key = "snooze_header", contentType = "snooze_header") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.TOP,
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Snooze,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "أزرار الغفوة السريعة في الإشعارات",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "كل تنبيه يصل مع أزرار غفوة مباشرة في الإشعار (إغفاء 15د، إغفاء 30د، إغفاء ساعة) للتأجيل دون فتح التطبيق.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (cfg.activeSnoozes.isNotEmpty()) {
                    item(key = "snooze_divider", contentType = "slice_divider") {
                        AdhkariCardSlice(
                            position = CardSlicePosition.MIDDLE,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }

                    items(
                        items = cfg.activeSnoozes,
                        key = { "snooze_${it.id}" },
                        contentType = { "snooze_row" }
                    ) { snooze ->
                        val onCancel = remember(snooze, onCancelSnooze) { { onCancelSnooze(snooze) } }
                        AdhkariCardSlice(
                            position = CardSlicePosition.MIDDLE,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)
                        ) {
                            ActiveSnoozeRow(
                                snooze = snooze,
                                onCancel = onCancel
                            )
                        }
                    }
                }

                item(key = "snooze_actions", contentType = "snooze_actions") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.BOTTOM,
                        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onTestMorningNotifClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_morning_notif_button")
                        ) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تجربة إشعار الصباح (مع أزرار الغفوة)")
                        }

                        OutlinedButton(
                            onClick = onTestMiniNotifClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_mini_notif_button")
                        ) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تجربة ذكر / آية عشوائية الآن")
                        }
                    }
                }
            }
        }
    }

    dialogRequest?.let { req ->
        val (initHour, initMin, dialogTitle) = when (req) {
            is SlotDialogRequest.AddMorning -> Triple(req.defaultHour, req.defaultMinute, "إضافة تنبيه صباحي")
            is SlotDialogRequest.AddEvening -> Triple(req.defaultHour, req.defaultMinute, "إضافة تنبيه مسائي")
            is SlotDialogRequest.AddMini -> Triple(req.defaultHour, req.defaultMinute, "إضافة ذكر خلال اليوم")
            is SlotDialogRequest.EditSlot -> Triple(req.slot.hour, req.slot.minute, "تعديل وقت التنبيه")
            is SlotDialogRequest.EditMini -> Triple(req.slot.hour, req.slot.minute, "تعديل وقت الذكر الخفيف")
        }
        val pickerState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMin,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { dialogRequest = null },
            title = { Text(dialogTitle) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (req) {
                            is SlotDialogRequest.AddMorning -> onAddSlot(true, pickerState.hour, pickerState.minute)
                            is SlotDialogRequest.AddEvening -> onAddSlot(false, pickerState.hour, pickerState.minute)
                            is SlotDialogRequest.AddMini -> onAddMiniSlot(pickerState.hour, pickerState.minute)
                            is SlotDialogRequest.EditSlot -> onUpdateSlotTime(
                                req.isMorning,
                                req.slot.id,
                                pickerState.hour,
                                pickerState.minute
                            )
                            is SlotDialogRequest.EditMini -> onUpdateMiniSlotTime(
                                req.slot.id,
                                pickerState.hour,
                                pickerState.minute
                            )
                        }
                        dialogRequest = null
                    }
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { dialogRequest = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showOverlayPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showOverlayPermissionDialog = false },
            title = { Text("إذن الظهور فوق التطبيقات") },
            text = {
                Text(
                    "لعرض فقاعة الذكر العائمة فوق التطبيقات الأخرى (مثل فقاعات المحادثة) والتي تختفي بمجرد النقر عليها، يرجى السماح لتطبيق أذكاري بالظهور فوق التطبيقات من إعدادات النظام."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOverlayPermissionDialog = false
                        PermissionHealthHelper.openOverlayPermissionSettings(context)
                    }
                ) {
                    Text("فتح الإعدادات ومنح الإذن")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverlayPermissionDialog = false }) {
                    Text("لاحقاً")
                }
            }
        )
    }
}

@Composable
private fun ReminderGroupHeader(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    accentContainer: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = accentContainer
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .padding(8.dp)
                    .size(22.dp)
            )
        }
        Column {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActiveSnoozeRow(
    snooze: SnoozeEntry,
    onCancel: () -> Unit
) {
    val timeStr = remember(snooze.triggerAtEpochMillis) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = snooze.triggerAtEpochMillis
        }
        String.format(
            Locale.US,
            "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "${snooze.period.titleAr} — الساعة $timeStr",
            style = MaterialTheme.typography.bodyLarge
        )
        IconButton(onClick = onCancel) {
            Icon(Icons.Outlined.Delete, contentDescription = "إلغاء الغفوة")
        }
    }
}

@Composable
private fun SlotRow(
    slot: ReminderSlot,
    canDelete: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val timeText = remember(slot.hour, slot.minute) {
        String.format(Locale.US, "%02d:%02d", slot.hour, slot.minute)
    }
    val onSwitchChange = remember(onToggle) { { _: Boolean -> onToggle() } }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEdit)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.titleLarge.tabularNumbers,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canDelete) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "حذف الموعد",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = slot.enabled,
                    onCheckedChange = onSwitchChange
                )
            }
        }
    }
}
