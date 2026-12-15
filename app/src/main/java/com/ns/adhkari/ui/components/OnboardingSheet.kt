package com.ns.adhkari.ui.components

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ns.adhkari.notifications.PermissionHealthHelper
import com.ns.adhkari.notifications.PermissionHealthState
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import com.ns.adhkari.ui.theme.doneAccentColor
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.lerp as lerpDp
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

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
                    OnboardingDots(
                        pageCount = 3,
                        currentPageProvider = { pagerState.currentPage },
                        pageOffsetProvider = { pagerState.currentPageOffsetFraction },
                        onDotClick = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } }
                    )

                    TextButton(
                        onClick = onComplete,
                        modifier = Modifier.testTag("onboarding_skip_button")
                    ) {
                        Text("تخطي")
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        when (page) {
                            0 -> OnboardingStepCard(
                                icon = Icons.Outlined.AutoAwesome,
                                title = "مرحباً بك في أذكاري",
                                body = "رفيقك اليومي للأذكار الصحيحة بتشكيلٍ كامل، دون إنترنت ودون إعلانات.",
                                bullets = listOf(
                                    "أذكار الصباح والمساء، النوم، وبعد الصلاة",
                                    "إعادة ضبط يومية تلقائية الساعة 3:00 فجراً",
                                    "سلسلة مداومة لطيفة ومسبحة إلكترونية متكاملة"
                                )
                            )

                            1 -> OnboardingStepCard(
                                icon = Icons.Outlined.TouchApp,
                                title = "قراءة ومسبحة مريحة",
                                body = "صُمم كل تفصيل للهدوء والتركيز في أي وقت من اليوم أو الليل.",
                                bullets = listOf(
                                    "تبديل فوري بين القراءة العمودية وبطاقة واحدة",
                                    "خطوط عربية أصيلة (أميري، نسخ، شهرزاد)",
                                    "مظهر نهاري، ليلي، وأسود OLED مريح للفجر"
                                )
                            )

                            else -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                OnboardingStepCard(
                                    icon = Icons.Outlined.NotificationsActive,
                                    title = "تذكيرات في وقتها تماماً",
                                    body = "اسمح بالإشعارات لتصلك مواعيد أذكار الصباح والمساء وأذكار اليوم الخفيفة.",
                                    bullets = listOf(
                                        "تأجيل سريع (غفوة) من الإشعار مباشرة",
                                        "إلغاء تلقائي لتذكير اليوم عند إتمام الجلسة"
                                    )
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (pagerState.currentPage > 0) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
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
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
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
                        Text(if (pagerState.currentPage < 2) "التالي" else "ابدأ وردك الآن")
                    }
                }
            }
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
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(pageCount) { idx ->
            val pageOffset = ((currentPageProvider() - idx) + pageOffsetProvider())
                .absoluteValue
                .coerceIn(0f, 1f)
            val dotWidth = lerpDp(26.dp, 8.dp, pageOffset)
            val color = lerpColor(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.surfaceVariant,
                pageOffset
            )
            Box(
                modifier = Modifier
                    .height(8.dp)
                    .width(dotWidth)
                    .clip(CircleShape)
                    .background(color)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDotClick(idx) }
            )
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
