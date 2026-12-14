package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = CoralPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF421223),
    onPrimaryContainer = Color(0xFFFFD9E1),
    secondary = CyanSecondary,
    onSecondary = Color(0xFF002026),
    secondaryContainer = Color(0xFF0A2E38),
    onSecondaryContainer = Color(0xFFB3F7FF),
    tertiary = VioletTertiary,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF281B4D),
    onTertiaryContainer = Color(0xFFE5DCFF),
    background = StudioObsidian,
    onBackground = IvoryText,
    surface = StudioSlate,
    onSurface = IvoryText,
    surfaceVariant = StudioCard,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSlate,
    surfaceContainer = StudioCard,
    surfaceContainerHigh = StudioCardElevated,
    outline = StudioBorder,
    error = RoseError,
    onError = Color(0xFF3E0614)
)

private val DaylightColorScheme = lightColorScheme(
    primary = CoralPrimaryDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4EA),
    onPrimaryContainer = Color(0xFF5D081E),
    secondary = CyanSecondaryDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F6FA),
    onSecondaryContainer = Color(0xFF053B47),
    tertiary = VioletTertiary,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDE8FF),
    onTertiaryContainer = Color(0xFF2E1266),
    background = DaylightBackground,
    onBackground = DaylightText,
    surface = DaylightSurface,
    onSurface = DaylightText,
    surfaceVariant = DaylightCard,
    onSurfaceVariant = DaylightMutedText,
    surfaceContainerLowest = DaylightBackground,
    surfaceContainerLow = DaylightSurface,
    surfaceContainer = DaylightCard,
    surfaceContainerHigh = Color(0xFFE2E6F2),
    outline = Color(0xFFD0D6E6),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val ShortAppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShortAppTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else DaylightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ShortAppTypography,
        shapes = ShortAppShapes,
        content = content
    )
}
