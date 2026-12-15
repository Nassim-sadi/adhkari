package com.ns.adhkari.ui.screens

import android.Manifest
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ns.adhkari.model.ArabicFontChoice
import com.ns.adhkari.model.StreakRule
import com.ns.adhkari.model.ThemeChoice
import com.ns.adhkari.notifications.PermissionHealthHelper
import com.ns.adhkari.ui.AdhkariUiState
import com.ns.adhkari.ui.components.AdhkariSectionCard
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.toFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: AdhkariUiState,
    onFontChange: (ArabicFontChoice) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onLineHeightChange: (Float) -> Unit,
    onShowTashkeelChange: (Boolean) -> Unit,
    onShowReferencesChange: (Boolean) -> Unit,
    onTapAnywhereChange: (Boolean) -> Unit,
    onAutoAdvanceChange: (Boolean) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onChimeChange: (Boolean) -> Unit,
    onStreakRuleChange: (StreakRule) -> Unit,
    onThemeChange: (ThemeChoice) -> Unit,
    onPermissionResult: () -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onOpenPerformanceTests: () -> Unit = {},
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    bottomNavReserve: Dp = 0.dp
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val health = uiState.permissionHealth

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onPermissionResult()
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("الإعدادات", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("settings_back_button")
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
        var draftFontSize by remember(settings.fontSizeSp) { mutableFloatStateOf(settings.fontSizeSp) }
        var draftLineHeight by remember(settings.lineHeightMultiplier) {
            mutableFloatStateOf(settings.lineHeightMultiplier)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 16.dp,
                    end = 16.dp,
                    bottom = 16.dp + bottomNavReserve
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Typography & Live Arabic Preview
                item(key = "typography_section", contentType = "settings_section") {
                    SettingsSectionCard(title = "الخط والقراءة") {
                    Text(
                        text = "نوع الخط العربي",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ArabicFontChoice.entries.forEach { font ->
                            FilterChip(
                                selected = settings.fontChoice == font,
                                onClick = { onFontChange(font) },
                                label = { Text(font.displayNameAr) },
                                modifier = Modifier.testTag("font_chip_${font.id}")
                            )
                        }
                    }

                    // Live Arabic Preview Box
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val sampleText = if (settings.showTashkeel) {
                            "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ"
                        } else {
                            "سبحان الله وبحمده، سبحان الله العظيم"
                        }
                        Text(
                            text = sampleText,
                            fontFamily = settings.fontChoice.toFontFamily(),
                            fontSize = draftFontSize.sp,
                            lineHeight = (draftFontSize * draftLineHeight).sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }

                    // Font Size Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("حجم الخط", style = MaterialTheme.typography.bodyLarge)
                            Text("${draftFontSize.roundToInt()}", fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = draftFontSize,
                            onValueChange = { draftFontSize = it },
                            onValueChangeFinished = { onFontSizeChange(draftFontSize) },
                            valueRange = 16f..34f,
                            steps = 8
                        )
                    }

                    // Line Height Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("تباعد الأسطر", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                String.format("%.2fx", draftLineHeight),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = draftLineHeight,
                            onValueChange = { draftLineHeight = it },
                            onValueChangeFinished = { onLineHeightChange(draftLineHeight) },
                            valueRange = 1.35f..2.25f,
                            steps = 8
                        )
                    }

                    SettingsSwitchRow(
                        title = "إظهار التشكيل",
                        subtitle = "عرض الحركات والتشكيل الكامل على نصوص الأذكار",
                        checked = settings.showTashkeel,
                        onCheckedChange = onShowTashkeelChange
                    )
                    SettingsSwitchRow(
                        title = "إظهار المصدر والفضل",
                        subtitle = "عرض تخريج الحديث وفضل الذكر أسفل كل بطاقة",
                        checked = settings.showReferences,
                        onCheckedChange = onShowReferencesChange
                    )
                }
            }

            // Behavior & Streak Rule
            item(key = "behavior_section", contentType = "settings_section") {
                SettingsSectionCard(title = "السلوك والتفاعل") {
                    SettingsSwitchRow(
                        title = "النقر في أي مكان بالبطاقة للعد",
                        subtitle = "عند إيقافه يتم العد من زر الدائرة فقط",
                        checked = settings.tapAnywhereToCount,
                        onCheckedChange = onTapAnywhereChange
                    )
                    SettingsSwitchRow(
                        title = "الانتقال التلقائي بعد الإتمام",
                        subtitle = "التمرير للذكر التالي تلقائياً فور انتهاء العداد",
                        checked = settings.autoAdvanceOnComplete,
                        onCheckedChange = onAutoAdvanceChange
                    )
                    SettingsSwitchRow(
                        title = "اهتزاز خفيف عند العد",
                        subtitle = "استجابة لمسية لطيفة مع كل تسبيحة",
                        checked = settings.hapticOnTap,
                        onCheckedChange = onHapticChange
                    )
                    SettingsSwitchRow(
                        title = "تنبيه صوتي عند إتمام الجلسة",
                        subtitle = "نغمة هادئة عند الوصول إلى 100%",
                        checked = settings.completionChime,
                        onCheckedChange = onChimeChange
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    Text(
                        text = "قاعدة احتساب السلسلة اليومية",
                        style = MaterialTheme.typography.titleMedium
                    )
                    StreakRule.entries.forEach { rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onStreakRuleChange(rule) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.streakRule == rule,
                                onClick = { onStreakRuleChange(rule) }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(rule.displayNameAr, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    rule.descriptionAr,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Appearance (Light / Dark / Pure OLED Black)
            item(key = "appearance_section", contentType = "settings_section") {
                SettingsSectionCard(title = "المظهر") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeChoice.entries.forEach { theme ->
                            FilterChip(
                                selected = settings.themeChoice == theme,
                                onClick = { onThemeChange(theme) },
                                label = { Text(theme.displayNameAr) },
                                modifier = Modifier.testTag("theme_chip_${theme.id}")
                            )
                        }
                    }
                }
            }

            // Android System & Permissions Health Check
            item(key = "health_section", contentType = "settings_section") {
                SettingsSectionCard(title = "فحص صحة النظام والأذونات") {
                    Text(
                        text = "تحقق من إعدادات أندرويد لضمان وصول التذكيرات في وقتها الدقيق حتى في وضع السكون.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    PermissionHealthTile(
                        icon = Icons.Outlined.Notifications,
                        title = "إذن الإشعارات",
                        subtitle = if (health.notificationsGranted) {
                            "مفعّل — تصل التنبيهات بشكل طبيعي"
                        } else {
                            "معطّل — اضغط للسماح بالإشعارات"
                        },
                        isHealthy = health.notificationsGranted,
                        onClick = {
                            if (!health.notificationsGranted &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                            ) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                PermissionHealthHelper.openNotificationSettings(context)
                            }
                        },
                        testTag = "health_notifications_tile"
                    )

                    PermissionHealthTile(
                        icon = Icons.Outlined.Alarm,
                        title = "المنبهات الدقيقة",
                        subtitle = if (health.exactAlarmsAllowed) {
                            "مفعّل — دقة تامة لمواعيد الصباح والمساء"
                        } else {
                            "غير مفعّل — قد تتأخر التنبيهات قليلاً"
                        },
                        isHealthy = health.exactAlarmsAllowed,
                        onClick = { PermissionHealthHelper.openExactAlarmSettings(context) },
                        testTag = "health_exact_alarm_tile"
                    )

                    PermissionHealthTile(
                        icon = Icons.Outlined.BatterySaver,
                        title = "استثناء توفير البطارية",
                        subtitle = if (health.batteryUnrestricted) {
                            "غير مقيد — يعمل بشكل موثوق في الخلفية"
                        } else {
                            "مقيّد — يُنصح باختيار (غير مقيد) للتطبيق"
                        },
                        isHealthy = health.batteryUnrestricted,
                        onClick = { PermissionHealthHelper.openBatterySettings(context) },
                        testTag = "health_battery_tile"
                    )

                    PermissionHealthTile(
                        icon = Icons.Outlined.Notifications,
                        title = "الظهور فوق التطبيقات (فقاعات الذكر)",
                        subtitle = if (health.overlayAllowed) {
                            "مفعّل — يمكن عرض فقاعة الذكر العائمة فوق التطبيقات"
                        } else {
                            "اختياري — اضغط للسماح بعرض فقاعات الذكر العائمة"
                        },
                        isHealthy = health.overlayAllowed,
                        onClick = { PermissionHealthHelper.openOverlayPermissionSettings(context) },
                        testTag = "health_overlay_tile"
                    )
                }
            }

            // Local Backup & Restore (Zero-Permission SAF)
            item(key = "backup_section", contentType = "settings_section") {
                SettingsSectionCard(title = "النسخ الاحتياطي والاستعادة") {
                    Text(
                        text = "احفظ نسخة محلية من سلسلتك اليومية وأذكار المسبحة المخصصة وإعداداتك لاستعادتها على أي جهاز.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { exportBackupLauncher.launch("adhkari_backup.json") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Upload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تصدير نسخة")
                        }
                        OutlinedButton(
                            onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("استعادة")
                        }
                    }
                }
            }

                item(key = "perf_section") {
                    SettingsSectionCard(title = "الأداء وسلاسة الإطارات") {
                        Text(
                            text = "اختبر عدد الإطارات (FPS) وزمن معالجة الواجهة (UI Thread) على المحاكي أو الجهاز أثناء التمرير والنقر السريع.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = onOpenPerformanceTests,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_perf_tests_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Speed,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("فتح مختبر الأداء ومراقب FPS")
                        }
                    }
                }

                item(key = "settings_bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    AdhkariSectionCard(title = title) {
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionHealthTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isHealthy: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tokens = AdhkariThemeTokens.colors
    val badgeColor = if (isHealthy) tokens.success else tokens.warning
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isHealthy) tokens.successContainer else tokens.warningContainer,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = if (isHealthy) Icons.Filled.CheckCircle else Icons.Outlined.WarningAmber,
                contentDescription = if (isHealthy) "مفعّل" else "يحتاج ضبط",
                tint = badgeColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
