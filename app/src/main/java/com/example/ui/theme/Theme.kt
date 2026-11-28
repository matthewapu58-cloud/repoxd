package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val GlowDarkColorScheme = darkColorScheme(
    primary = ElectricCoral,
    onPrimary = ObsidianBg,
    primaryContainer = CoralContainer,
    onPrimaryContainer = CoralSoft,
    secondary = LuminousMint,
    onSecondary = ObsidianBg,
    secondaryContainer = MintContainer,
    onSecondaryContainer = LuminousMint,
    tertiary = WarmAmber,
    onTertiary = ObsidianBg,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = WarmAmber,
    background = ObsidianBg,
    onBackground = PearlText,
    surface = CharcoalSurface,
    onSurface = PearlText,
    surfaceVariant = SlateCard,
    onSurfaceVariant = MistText,
    surfaceContainer = SlateCard,
    surfaceContainerHigh = SlateElevated,
    outline = OutlineSubtle,
    error = ErrorCoral,
    onError = ObsidianBg
)

private val GlowLightColorScheme = lightColorScheme(
    primary = DeepCoral,
    onPrimary = AlabasterSurface,
    primaryContainer = LightCoralContainer,
    onPrimaryContainer = DeepCoral,
    secondary = DeepEmerald,
    onSecondary = AlabasterSurface,
    secondaryContainer = LightMintContainer,
    onSecondaryContainer = DeepEmerald,
    tertiary = DeepAmber,
    onTertiary = AlabasterSurface,
    tertiaryContainer = LightAmberContainer,
    onTertiaryContainer = DeepAmber,
    background = IvoryBg,
    onBackground = InkText,
    surface = AlabasterSurface,
    onSurface = InkText,
    surfaceVariant = WarmMistSurface,
    onSurfaceVariant = SlateSecondaryText,
    surfaceContainer = AlabasterSurface,
    surfaceContainerHigh = WarmMistSurface,
    outline = LightOutline,
    error = ErrorCoral,
    onError = AlabasterSurface
)

val GlowShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun GlowFitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) GlowDarkColorScheme else GlowLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = GlowFitTypography,
        shapes = GlowShapes,
        content = content
    )
}
