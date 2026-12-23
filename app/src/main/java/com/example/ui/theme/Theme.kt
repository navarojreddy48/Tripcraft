package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val TravelLightColorScheme = lightColorScheme(
    primary = PrimaryIndigo,
    onPrimary = Color.White,
    primaryContainer = PrimaryIndigoSoft,
    onPrimaryContainer = PrimaryIndigoDark,
    secondary = SecondarySlate,
    onSecondary = Color.White,
    secondaryContainer = SurfaceSubtle,
    onSecondaryContainer = MainText,
    tertiary = SuccessGreen,
    onTertiary = Color.White,
    tertiaryContainer = SuccessSoft,
    onTertiaryContainer = SuccessGreen,
    background = PrimaryBackground,
    onBackground = MainText,
    surface = CardBackground,
    onSurface = MainText,
    surfaceVariant = SurfaceSubtle,
    onSurfaceVariant = SecondaryText,
    surfaceContainerLowest = CardBackground,
    surfaceContainerLow = PrimaryBackground,
    surfaceContainer = SurfaceSubtle,
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFCBD5E1),
    outline = BorderSlate,
    outlineVariant = BorderSlate,
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerSoft,
    onErrorContainer = DangerRed
)

val TravelShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * Strictly Light Theme per Travel Planner design guidelines.
 * Never activates dark mode or dark surfaces.
 */
@Composable
fun TravelPlannerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TravelLightColorScheme,
        typography = Typography,
        shapes = TravelShapes,
        content = content
    )
}
