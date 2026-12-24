package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SamiaColorScheme = darkColorScheme(
    primary = AuroraCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = MidnightElevated,
    onPrimaryContainer = AuroraCyanBright,
    secondary = IrisViolet,
    onSecondary = ObsidianVoid,
    secondaryContainer = IrisVioletContainer,
    onSecondaryContainer = PearlWhite,
    tertiary = MintSafe,
    onTertiary = ObsidianVoid,
    tertiaryContainer = MintSafeContainer,
    onTertiaryContainer = MintSafe,
    background = ObsidianVoid,
    onBackground = PearlWhite,
    surface = MidnightBase,
    onSurface = PearlWhite,
    surfaceVariant = MidnightSurface,
    onSurfaceVariant = MistSlate,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = MidnightBase,
    surfaceContainer = MidnightSurface,
    surfaceContainerHigh = MidnightElevated,
    surfaceContainerHighest = SubtleBorder,
    outline = SubtleBorder,
    outlineVariant = HairlineGlow,
    error = RoseActiveMic,
    onError = ObsidianVoid,
    errorContainer = RoseContainer,
    onErrorContainer = PearlWhite,
)

val SamiaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun SamiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SamiaColorScheme,
        typography = SamiaTypography,
        shapes = SamiaShapes,
        content = content,
    )
}
