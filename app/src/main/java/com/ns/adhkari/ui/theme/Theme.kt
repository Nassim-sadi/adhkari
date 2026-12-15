package com.ns.adhkari.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ns.adhkari.model.ThemeChoice

val LocalIsDarkTheme = staticCompositionLocalOf { false }

@Immutable
data class AdhkariExtendedColors(
    val morning: Color,
    val morningContainer: Color,
    val evening: Color,
    val eveningContainer: Color,
    val success: Color,
    val successContainer: Color,
    val successMuted: Color,
    val warning: Color,
    val warningContainer: Color,
    val cardBorder: Color,
    val companionGold: Color,
    val companionEmber: Color,
    val companionSmoke: Color,
    val companionCold: Color
)

private val LightExtendedColors = AdhkariExtendedColors(
    morning = MorningBrassLight,
    morningContainer = MorningContainerLight,
    evening = EveningSlateLight,
    eveningContainer = EveningContainerLight,
    success = DoneGreenLight,
    successContainer = DoneGreenLightContainer,
    successMuted = DoneGreenLightMuted,
    warning = WarningAmberLight,
    warningContainer = WarningContainerLight,
    cardBorder = LightOutlineVariant,
    companionGold = Color(0xFFB8862D),
    companionEmber = Color(0xFFD08C3E),
    companionSmoke = Color(0xFF7B8794),
    companionCold = Color(0xFF4B779B)
)

private val DarkExtendedColors = AdhkariExtendedColors(
    morning = MorningBrassDark,
    morningContainer = MorningContainerDark,
    evening = EveningSlateDark,
    eveningContainer = EveningContainerDark,
    success = DoneGreenDark,
    successContainer = DoneGreenDarkContainer,
    successMuted = DoneGreenDarkMuted,
    warning = WarningAmberDark,
    warningContainer = WarningContainerDark,
    cardBorder = DarkOutlineVariant,
    companionGold = Color(0xFFE7BD68),
    companionEmber = Color(0xFFE6A35C),
    companionSmoke = Color(0xFF94A3B8),
    companionCold = Color(0xFF7FAFD4)
)

private val OledExtendedColors = DarkExtendedColors.copy(
    cardBorder = OledOutlineVariant
)

val LocalAdhkariColors = staticCompositionLocalOf { LightExtendedColors }

val AdhkariShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object AdhkariThemeTokens {
    val colors: AdhkariExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAdhkariColors.current
}

@Composable
@ReadOnlyComposable
fun doneAccentColor(): Color = LocalAdhkariColors.current.success

@Composable
@ReadOnlyComposable
fun doneContainerColor(): Color = LocalAdhkariColors.current.successContainer

@Composable
@ReadOnlyComposable
fun doneMutedColor(): Color = LocalAdhkariColors.current.successMuted

private val LightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

private val OledBlackColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = OledBackground,
    onBackground = DarkOnBackground,
    surface = OledSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = OledSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = OledOutline,
    outlineVariant = OledOutlineVariant
)

@Composable
fun AdhkariTheme(
    themeChoice: ThemeChoice = ThemeChoice.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeChoice) {
        ThemeChoice.SYSTEM -> systemDark
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK, ThemeChoice.OLED_BLACK -> true
    }
    val colorScheme = when (themeChoice) {
        ThemeChoice.SYSTEM -> if (systemDark) DarkColors else LightColors
        ThemeChoice.LIGHT -> LightColors
        ThemeChoice.DARK -> DarkColors
        ThemeChoice.OLED_BLACK -> OledBlackColors
    }
    val extendedColors = when (themeChoice) {
        ThemeChoice.SYSTEM -> if (systemDark) DarkExtendedColors else LightExtendedColors
        ThemeChoice.LIGHT -> LightExtendedColors
        ThemeChoice.DARK -> DarkExtendedColors
        ThemeChoice.OLED_BLACK -> OledExtendedColors
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalIsDarkTheme provides isDark,
        LocalAdhkariColors provides extendedColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = AdhkariShapes,
            typography = Typography,
            content = content
        )
    }
}
