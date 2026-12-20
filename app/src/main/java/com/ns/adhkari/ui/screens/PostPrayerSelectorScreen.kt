package com.ns.adhkari.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ns.adhkari.model.SalatType
import com.ns.adhkari.ui.components.AdhkariStatusPill
import com.ns.adhkari.ui.theme.AdhkariThemeTokens
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostPrayerSelectorScreen(
    salatCounts: Map<SalatType, Int>,
    onSelectSalat: (SalatType) -> Unit,
    onBack: () -> Unit
) {
    val suggestedSalat = remember { suggestCurrentSalat() }
    val prayers = remember { SalatType.entries }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "أذكار بعد الصلاة",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "اختر الصلاة المكتوبة",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("post_prayer_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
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
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 12.dp,
                    end = 16.dp,
                    bottom = 28.dp + navBarBottom
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "intro_card", contentType = "intro_card") {
                    PostPrayerIntroCard()
                }

                items(
                    items = prayers,
                    key = { it.key },
                    contentType = { "salat_card" }
                ) { salat ->
                    val count = salatCounts[salat] ?: 0
                    val onClick = remember(salat, onSelectSalat) {
                        { onSelectSalat(salat) }
                    }
                    SalatOptionCard(
                        salat = salat,
                        itemCount = count,
                        isSuggested = salat == suggestedSalat,
                        onClick = onClick
                    )
                }
            }
        }
    }
}

@Composable
private fun PostPrayerIntroCard() {
    val tokens = AdhkariThemeTokens.colors
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, tokens.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mosque,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "الأذكار المسنونة عقب السلام",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "الأذكار الأساسية مشتركة بين الصلوات الخمس، وتُزاد أذكار مخصوصة بعد الفجر والمغرب.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SalatOptionCard(
    salat: SalatType,
    itemCount: Int,
    isSuggested: Boolean,
    onClick: () -> Unit
) {
    val tokens = AdhkariThemeTokens.colors
    val style = salatVisualStyle(salat)
    val interactionSource = remember(salat.key) { MutableInteractionSource() }
    val borderColor = if (isSuggested) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    } else {
        tokens.cardBorder
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("salat_card_${salat.key}")
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (isSuggested) 1.5.dp else 1.dp, borderColor)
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
                    color = style.containerColor
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = null,
                        tint = style.accentColor,
                        modifier = Modifier
                            .padding(11.dp)
                            .size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = salat.titleAr,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isSuggested) {
                            AdhkariStatusPill(
                                label = "الوقت الأقرب",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Text(
                        text = salat.subtitleAr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "$itemCount ذكراً",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (salat.hasExtraAdhkar) {
                            AdhkariStatusPill(
                                label = "أذكار إضافية",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "فتح أذكار ${salat.titleAr}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private data class SalatVisualStyle(
    val icon: ImageVector,
    val accentColor: Color,
    val containerColor: Color
)

@Composable
private fun salatVisualStyle(salat: SalatType): SalatVisualStyle {
    val tokens = AdhkariThemeTokens.colors
    return when (salat) {
        SalatType.FAJR -> SalatVisualStyle(
            icon = Icons.Outlined.WbTwilight,
            accentColor = tokens.morning,
            containerColor = tokens.morningContainer
        )
        SalatType.DHUHR -> SalatVisualStyle(
            icon = Icons.Filled.WbSunny,
            accentColor = tokens.morning,
            containerColor = tokens.morningContainer
        )
        SalatType.ASR -> SalatVisualStyle(
            icon = Icons.Outlined.LightMode,
            accentColor = MaterialTheme.colorScheme.secondary,
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
        SalatType.MAGHRIB -> SalatVisualStyle(
            icon = Icons.Outlined.NightsStay,
            accentColor = tokens.evening,
            containerColor = tokens.eveningContainer
        )
        SalatType.ISHA -> SalatVisualStyle(
            icon = Icons.Outlined.Bedtime,
            accentColor = tokens.evening,
            containerColor = tokens.eveningContainer
        )
    }
}

private fun suggestCurrentSalat(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): SalatType =
    when (hour) {
        in 4..10 -> SalatType.FAJR
        in 11..14 -> SalatType.DHUHR
        in 15..17 -> SalatType.ASR
        in 18..19 -> SalatType.MAGHRIB
        else -> SalatType.ISHA
    }
