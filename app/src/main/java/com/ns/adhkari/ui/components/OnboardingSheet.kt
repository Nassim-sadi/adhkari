package com.ns.adhkari.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ns.adhkari.notifications.PermissionHealthHelper
import com.ns.adhkari.notifications.PermissionHealthState
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.doneAccentColor
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private val OnboardingWelcomeBullets = listOf(
    "أذكار الصباح والمساء، النوم، وبعد الصلاة",
    "إعادة ضبط يومية تلقائية الساعة 3:00 فجراً",
    "سلسلة مداومة لطيفة ومسبحة إلكترونية متكاملة"
)

private val OnboardingReadingBullets = listOf(
    "تبديل فوري بين القراءة العمودية وبطاقة واحدة",
    "خطوط عربية أصيلة (أميري، نسخ، شهرزاد)",
    "مظهر نهاري، ليلي، وأسود OLED مريح للفجر"
)

private val OnboardingReminderBullets = listOf(
    "تأجيل سريع (غفوة) من الإشعار مباشرة",
    "إلغاء تلقائي لتذكير اليوم عند إتمام الجلسة"
)

@Composable
fun OnboardingOverlay(
    permissionHealth: PermissionHealthState,
    onPermissionResult: () -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onPermissionResult()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("onboarding_overlay"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val currentPageProvider = remember(pagerState) { { pagerState.currentPage } }
                    val pageOffsetProvider = remember(pagerState) { { pagerState.currentPageOffsetFraction } }
                    val onDotClick = remember(scope, pagerState) {
                        { idx: Int ->
                            scope.launch { pagerState.animateScrollToPage(idx.coerceIn(0, 2)) }
                            Unit
                        }
                    }
                    OnboardingDots(
                        pageCount = 3,
                        currentPageProvider = currentPageProvider,
                        pageOffsetProvider = pageOffsetProvider,
                        onDotClick = onDotClick
                    )

                    TextButton(
                        onClick = onComplete,
                        modifier = Modifier.testTag("onboarding_skip_button")
                    ) {
                        Text("تخطي")
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val allowVerticalScroll = maxHeight < 520.dp
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        key = { it },
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.Top
                    ) { page ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (allowVerticalScroll) {
                                        Modifier.verticalScroll(rememberScrollState())
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                        when (page) {
                            0 -> OnboardingStepCard(
                                icon = Icons.Outlined.AutoAwesome,
                                title = "مرحباً بك في أذكاري",
                                body = "رفيقك اليومي للأذكار الصحيحة بتشكيلٍ كامل، دون إنترنت ودون إعلانات.",
                                bullets = OnboardingWelcomeBullets
                            )

                            1 -> OnboardingStepCard(
                                icon = Icons.Outlined.TouchApp,
                                title = "قراءة ومسبحة مريحة",
                                body = "صُمم كل تفصيل للهدوء والتركيز في أي وقت من اليوم أو الليل.",
                                bullets = OnboardingReadingBullets
                            )

                            else -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                OnboardingStepCard(
                                    icon = Icons.Outlined.NotificationsActive,
                                    title = "تذكيرات في وقتها تماماً",
                                    body = "اسمح بالإشعارات لتصلك مواعيد أذكار الصباح والمساء وأذكار اليوم الخفيفة.",
                                    bullets = OnboardingReminderBullets
                                )

                                if (permissionHealth.notificationsGranted) {
                                    val doneAccent = doneAccentColor()
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = doneAccent.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, doneAccent.copy(alpha = 0.45f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = doneAccent
                                            )
                                            Text(
                                                text = "تم تفعيل الإشعارات بنجاح",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = doneAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                PermissionHealthHelper.openNotificationSettings(context)
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("onboarding_grant_notifications_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("تفعيل إذن الإشعارات")
                                    }
                                }
                            }
                        }
                    }
                }
                }

                OnboardingBottomBar(
                    pagerState = pagerState,
                    onComplete = onComplete
                )
            }
        }
    }
}

@Composable
private fun OnboardingBottomBar(
    pagerState: PagerState,
    onComplete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentPage by remember(pagerState) {
        derivedStateOf { pagerState.currentPage }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (currentPage > 0) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                        pagerState.animateScrollToPage(prev)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Text("السابق")
            }
        }
        Button(
            onClick = {
                if (pagerState.currentPage < 2) {
                    scope.launch {
                        val next = (pagerState.currentPage + 1).coerceAtMost(2)
                        pagerState.animateScrollToPage(next)
                    }
                } else {
                    onComplete()
                }
            },
            modifier = Modifier
                .weight(1.4f)
                .height(52.dp)
                .testTag("onboarding_next_button")
        ) {
            Text(if (currentPage < 2) "التالي" else "ابدأ وردك الآن")
        }
    }
}

@Composable
private fun OnboardingDots(
    pageCount: Int,
    currentPageProvider: () -> Int,
    pageOffsetProvider: () -> Float,
    onDotClick: (Int) -> Unit
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.surfaceVariant
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dotHeightDp = 8.dp
    val dotSizeDp = 10.dp
    val activeDotWidthDp = 30.dp
    val cellWidthDp = 48.dp
    val totalWidthDp = cellWidthDp * pageCount.coerceAtLeast(1)

    Box(
        modifier = Modifier
            .width(totalWidthDp)
            .height(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .width(totalWidthDp)
                .height(dotHeightDp)
        ) {
            val minW = dotSizeDp.toPx()
            val maxW = activeDotWidthDp.toPx()
            val cellW = cellWidthDp.toPx()
            val radius = size.height / 2f
            val cur = currentPageProvider()
            val offset = pageOffsetProvider()

            for (idx in 0 until pageCount) {
                val pOffset = ((cur - idx) + offset).absoluteValue.coerceIn(0f, 1f)
                val dotW = maxW + (minW - maxW) * pOffset
                val color = lerpColor(activeColor, inactiveColor, pOffset)
                val cellCenter = if (isRtl) {
                    size.width - (idx + 0.5f) * cellW
                } else {
                    (idx + 0.5f) * cellW
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(cellCenter - dotW / 2f, 0f),
                    size = Size(dotW, size.height),
                    cornerRadius = CornerRadius(radius, radius)
                )
            }
        }

        Row(modifier = Modifier.fillMaxSize()) {
            repeat(pageCount) { idx ->
                val interactionSource = remember(idx) { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            contentDescription = "الشريحة ${idx + 1}"
                            role = Role.Tab
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onDotClick(idx) }
                )
            }
        }
    }
}

@Composable
private fun OnboardingStepCard(
    icon: ImageVector,
    title: String,
    body: String,
    bullets: List<String>
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground
        )

        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, AdhkariThemeTokens.colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                bullets.forEach { line ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary)
                        )
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
