package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CampusFitLightColorScheme = lightColorScheme(
    primary = CampusDeepGreen,
    onPrimary = CampusOffWhite,
    primaryContainer = CampusLime,
    onPrimaryContainer = CampusDeepGreen,
    secondary = CampusGreenMuted,
    onSecondary = CampusSurface,
    secondaryContainer = CampusLimeSoft,
    onSecondaryContainer = CampusDeepGreen,
    tertiary = CampusWater,
    onTertiary = CampusSurface,
    tertiaryContainer = CampusWaterContainer,
    onTertiaryContainer = CampusDeepGreen,
    background = CampusOffWhite,
    onBackground = CampusDeepGreen,
    surface = CampusSurface,
    onSurface = CampusDeepGreen,
    surfaceVariant = CampusSurfaceMuted,
    onSurfaceVariant = CampusGreenMuted,
    outline = CampusBorder,
    outlineVariant = CampusTrack,
    error = CampusError,
    onError = CampusSurface,
    errorContainer = CampusErrorContainer,
    onErrorContainer = CampusError,
)

private val CampusFitShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CampusFitTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CampusFitLightColorScheme,
        typography = Typography,
        shapes = CampusFitShapes,
        content = content,
    )
}
