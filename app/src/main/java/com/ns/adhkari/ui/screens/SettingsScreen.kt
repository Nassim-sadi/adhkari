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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ns.adhkari.model.ArabicFontChoice
import com.ns.adhkari.model.StreakRule
import com.ns.adhkari.model.ThemeChoice
import com.ns.adhkari.model.VerseNumberStyle
import com.ns.adhkari.notifications.PermissionHealthHelper
import com.ns.adhkari.ui.AdhkariUiState
import com.ns.adhkari.ui.components.AdhkariCardSlice
import com.ns.adhkari.ui.components.CardSlicePosition
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.toFontFamily
import java.util.Locale
import kotlin.math.roundToInt

private val BackupMimeTypes = arrayOf("application/json", "*/*")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: AdhkariUiState,
    onFontChange: (ArabicFontChoice) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onLineHeightChange: (Float) -> Unit,
    onShowTashkeelChange: (Boolean) -> Unit,
    onVerseNumberStyleChange: (VerseNumberStyle) -> Unit,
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
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    bottomNavReserve: Dp = 0.dp
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val health = uiState.permissionHealth

    var draftFontSize by remember(settings.fontSizeSp) { mutableFloatStateOf(settings.fontSizeSp) }
    var draftLineHeight by remember(settings.lineHeightMultiplier) { mutableFloatStateOf(settings.lineHeightMultiplier) }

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

    val onFontSizeValueChange = remember { { value: Float -> draftFontSize = value } }
    val onFontSizeFinished = remember(onFontSizeChange) { { onFontSizeChange(draftFontSize) } }
    val onLineHeightValueChange = remember { { value: Float -> draftLineHeight = value } }
    val onLineHeightFinished = remember(onLineHeightChange) { { onLineHeightChange(draftLineHeight) } }

    val onNotificationsTileClick = remember(health.notificationsGranted, notifPermLauncher, context) {
        {
            if (!health.notificationsGranted &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                PermissionHealthHelper.openNotificationSettings(context)
            }
        }
    }
    val onExactAlarmTileClick = remember(context) {
        { PermissionHealthHelper.openExactAlarmSettings(context) }
    }
    val onBatteryTileClick = remember(context) {
        { PermissionHealthHelper.openBatterySettings(context) }
    }
    val onOverlayTileClick = remember(context) {
        { PermissionHealthHelper.openOverlayPermissionSettings(context) }
    }
    val onExportClick = remember(exportBackupLauncher) {
        { exportBackupLauncher.launch("adhkari_backup.json") }
    }
    val onImportClick = remember(importBackupLauncher) {
        { importBackupLauncher.launch(BackupMimeTypes) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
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
                    bottom = 28.dp + bottomNavReserve + navBarBottom
                ),
                verticalArrangement = Arrangement.Top
            ) {
                // Typography Section (split into lightweight LazyColumn slices)
                item(key = "typo_header", contentType = "section_header_chips") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.TOP,
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "الخط والقراءة",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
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
                                val onSelectFont = remember(font, onFontChange) {
                                    { onFontChange(font) }
                                }
                                FilterChip(
                                    selected = settings.fontChoice == font,
                                    onClick = onSelectFont,
                                    label = { Text(font.displayNameAr) },
                                    modifier = Modifier.testTag("font_chip_${font.id}")
                                )
                            }
                        }
                    }
                }

                item(key = "typo_preview", contentType = "typo_preview") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val samplePhrase = if (settings.showTashkeel) {
                                "وَهُوَ الْعَلِيُّ الْعَظِيمُ"
                            } else {
                                "وهو العلي العظيم"
                            }
                            val sampleMarker = settings.verseNumberStyle.formatVerseMarkers("﴿255﴾")
                            val markerColor = MaterialTheme.colorScheme.secondary
                            val annotatedSample = remember(samplePhrase, sampleMarker, draftFontSize, markerColor) {
                                buildAnnotatedString {
                                    append(samplePhrase)
                                    append('\u202F')
                                    withStyle(
                                        SpanStyle(
                                            color = markerColor,
                                            fontSize = (draftFontSize * 0.72f).coerceAtLeast(13f).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    ) {
                                        append(sampleMarker)
                                    }
                                }
                            }
                            Text(
                                text = annotatedSample,
                                fontFamily = settings.fontChoice.toFontFamily(),
                                fontSize = draftFontSize.sp,
                                lineHeight = (draftFontSize * draftLineHeight).sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                item(key = "typo_font_size", contentType = "slider_row") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("حجم الخط", style = MaterialTheme.typography.bodyLarge)
                            Text("${draftFontSize.roundToInt()}", fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = draftFontSize,
                            onValueChange = onFontSizeValueChange,
                            onValueChangeFinished = onFontSizeFinished,
                            valueRange = 16f..34f,
                            steps = 8
                        )
                    }
                }

                item(key = "typo_line_height", contentType = "slider_row") {
                    val lineHeightLabel = remember(draftLineHeight) {
                        String.format(Locale.US, "%.2fx", draftLineHeight)
                    }
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("تباعد الأسطر", style = MaterialTheme.typography.bodyLarge)
                            Text(lineHeightLabel, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = draftLineHeight,
                            onValueChange = onLineHeightValueChange,
                            onValueChangeFinished = onLineHeightFinished,
                            valueRange = 1.35f..2.25f,
                            steps = 8
                        )
                    }
                }

                item(key = "typo_tashkeel", contentType = "switch_row") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "إظهار التشكيل",
                            subtitle = "عرض الحركات والتشكيل الكامل على نصوص الأذكار",
                            checked = settings.showTashkeel,
                            onCheckedChange = onShowTashkeelChange
                        )
                    }
                }

                item(key = "typo_verse_numbers", contentType = "section_header_chips") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "أرقام الآيات",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VerseNumberStyle.entries.forEach { numStyle ->
                                val onSelectStyle = remember(numStyle, onVerseNumberStyleChange) {
                                    { onVerseNumberStyleChange(numStyle) }
                                }
                                FilterChip(
                                    selected = settings.verseNumberStyle == numStyle,
                                    onClick = onSelectStyle,
                                    label = { Text(numStyle.displayNameAr) },
                                    modifier = Modifier.testTag("verse_number_chip_${numStyle.id}")
                                )
                            }
                        }
                    }
                }

                item(key = "typo_references", contentType = "switch_row") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.BOTTOM,
                        contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 14.dp),
                        bottomSpacing = 16.dp
                    ) {
                        SettingsSwitchRow(
                            title = "إظهار المصدر والفضل",
                            subtitle = "عرض تخريج الحديث وفضل الذكر أسفل كل بطاقة",
                            checked = settings.showReferences,
                            onCheckedChange = onShowReferencesChange
                        )
                    }
                }

                // Behavior & Streak Rule
                item(key = "behavior_header", contentType = "section_header") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.TOP,
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 6.dp)
                    ) {
                        Text(
                            text = "السلوك والتفاعل",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                item(key = "behavior_tap_anywhere", contentType = "switch_row") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "النقر في أي مكان بالبطاقة للعد",
                            subtitle = "عند إيقافه يتم العد من زر الدائرة فقط",
                            checked = settings.tapAnywhereToCount,
                            onCheckedChange = onTapAnywhereChange
                        )
                    }
                }

                item(key = "behavior_auto_advance", contentType = "switch_row") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "الانتقال التلقائي بعد الإتمام",
                            subtitle = "التمرير للذكر التالي تلقائياً فور انتهاء العداد",
                            checked = settings.autoAdvanceOnComplete,
                            onCheckedChange = onAutoAdvanceChange
                        )
                    }
                }

                item(key = "behavior_haptic", contentType = "switch_row") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "اهتزاز خفيف عند العد",
                            subtitle = "استجابة لمسية لطيفة مع كل تسبيحة",
                            checked = settings.hapticOnTap,
                            onCheckedChange = onHapticChange
                        )
                    }
                }

                item(key = "behavior_chime", contentType = "switch_row") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "تنبيه صوتي عند إتمام الجلسة",
                            subtitle = "نغمة هادئة عند الوصول إلى 100%",
                            checked = settings.completionChime,
                            onCheckedChange = onChimeChange
                        )
                    }
                }

                item(key = "behavior_streak_header", contentType = "section_subheader") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        Text(
                            text = "قاعدة احتساب السلسلة اليومية",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                itemsIndexed(
                    items = StreakRule.entries,
                    key = { _, rule -> "streak_rule_${rule.name}" },
                    contentType = { _, _ -> "radio_row" }
                ) { index, rule ->
                    val isLast = index == StreakRule.entries.lastIndex
                    val onSelectRule = remember(rule, onStreakRuleChange) {
                        { onStreakRuleChange(rule) }
                    }
                    AdhkariCardSlice(
                        position = if (isLast) CardSlicePosition.BOTTOM else CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 4.dp,
                            end = 16.dp,
                            bottom = if (isLast) 14.dp else 4.dp
                        ),
                        bottomSpacing = if (isLast) 16.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onSelectRule)
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.streakRule == rule,
                                onClick = onSelectRule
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

                // Appearance (Light / Dark / Pure OLED Black)
                item(key = "appearance_section", contentType = "section_header_chips") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.SINGLE,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        bottomSpacing = 16.dp
                    ) {
                        Text(
                            text = "المظهر",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ThemeChoice.entries.forEach { theme ->
                                val onSelectTheme = remember(theme, onThemeChange) {
                                    { onThemeChange(theme) }
                                }
                                FilterChip(
                                    selected = settings.themeChoice == theme,
                                    onClick = onSelectTheme,
                                    label = { Text(theme.displayNameAr) },
                                    modifier = Modifier.testTag("theme_chip_${theme.id}")
                                )
                            }
                        }
                    }
                }

                // Android System & Permissions Health Check
                item(key = "health_header", contentType = "section_header") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.TOP,
                        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "فحص صحة النظام والأذونات",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "تحقق من إعدادات أندرويد لضمان وصول التذكيرات في وقتها الدقيق حتى في وضع السكون.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item(key = "health_notifications", contentType = "health_tile") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp)
                    ) {
                        PermissionHealthTile(
                            icon = Icons.Outlined.Notifications,
                            title = "إذن الإشعارات",
                            subtitle = if (health.notificationsGranted) {
                                "مفعّل — تصل التنبيهات بشكل طبيعي"
                            } else {
                                "معطّل — اضغط للسماح بالإشعارات"
                            },
                            isHealthy = health.notificationsGranted,
                            onClick = onNotificationsTileClick,
                            testTag = "health_notifications_tile"
                        )
                    }
                }

                item(key = "health_exact_alarm", contentType = "health_tile") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp)
                    ) {
                        PermissionHealthTile(
                            icon = Icons.Outlined.Alarm,
                            title = "المنبهات الدقيقة",
                            subtitle = if (health.exactAlarmsAllowed) {
                                "مفعّل — دقة تامة لمواعيد الصباح والمساء"
                            } else {
                                "غير مفعّل — قد تتأخر التنبيهات قليلاً"
                            },
                            isHealthy = health.exactAlarmsAllowed,
                            onClick = onExactAlarmTileClick,
                            testTag = "health_exact_alarm_tile"
                        )
                    }
                }

                item(key = "health_battery", contentType = "health_tile") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.MIDDLE,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp)
                    ) {
                        PermissionHealthTile(
                            icon = Icons.Outlined.BatterySaver,
                            title = "استثناء توفير البطارية",
                            subtitle = if (health.batteryUnrestricted) {
                                "غير مقيد — يعمل بشكل موثوق في الخلفية"
                            } else {
                                "مقيّد — يُنصح باختيار (غير مقيد) للتطبيق"
                            },
                            isHealthy = health.batteryUnrestricted,
                            onClick = onBatteryTileClick,
                            testTag = "health_battery_tile"
                        )
                    }
                }

                item(key = "health_overlay", contentType = "health_tile") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.BOTTOM,
                        contentPadding = PaddingValues(start = 16.dp, top = 5.dp, end = 16.dp, bottom = 16.dp),
                        bottomSpacing = 16.dp
                    ) {
                        PermissionHealthTile(
                            icon = Icons.Outlined.Notifications,
                            title = "الظهور فوق التطبيقات (فقاعات الذكر)",
                            subtitle = if (health.overlayAllowed) {
                                "مفعّل — يمكن عرض فقاعة الذكر العائمة فوق التطبيقات"
                            } else {
                                "اختياري — اضغط للسماح بعرض فقاعات الذكر العائمة"
                            },
                            isHealthy = health.overlayAllowed,
                            onClick = onOverlayTileClick,
                            testTag = "health_overlay_tile"
                        )
                    }
                }

                // Local Backup & Restore (Zero-Permission SAF)
                item(key = "backup_section", contentType = "backup_section") {
                    AdhkariCardSlice(
                        position = CardSlicePosition.SINGLE,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "النسخ الاحتياطي والاستعادة",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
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
                                onClick = onExportClick,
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
                                onClick = onImportClick,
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
            }
        }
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
