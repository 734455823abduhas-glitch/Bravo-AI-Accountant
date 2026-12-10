package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BravoLightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = PureWhite,
    primaryContainer = NavyContainer,
    onPrimaryContainer = OnNavyContainer,
    secondary = CrimsonAccent,
    onSecondary = PureWhite,
    secondaryContainer = CrimsonContainer,
    onSecondaryContainer = OnCrimsonContainer,
    tertiary = NavySecondary,
    onTertiary = PureWhite,
    background = LedgerPaper,
    onBackground = NavyPrimary,
    surface = PureWhite,
    onSurface = NavyPrimary,
    surfaceVariant = LedgerSurfaceVariant,
    onSurfaceVariant = SlateTextMuted,
    outline = SlateBorder,
    error = CrimsonAccent,
    onError = PureWhite,
    errorContainer = CrimsonContainer,
    onErrorContainer = OnCrimsonContainer
)

private val BravoDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = NavyPrimary,
    primaryContainer = NavySecondary,
    onPrimaryContainer = PureWhite,
    secondary = DarkCrimson,
    onSecondary = NavyPrimary,
    secondaryContainer = CrimsonDark,
    onSecondaryContainer = PureWhite,
    tertiary = NavyContainer,
    onTertiary = NavyPrimary,
    background = DarkBackground,
    onBackground = PureWhite,
    surface = DarkSurface,
    onSurface = PureWhite,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = SlateBorder,
    outline = DarkBorder,
    error = DarkCrimson,
    onError = NavyPrimary,
    errorContainer = CrimsonDark,
    onErrorContainer = PureWhite
)

private val BravoShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BravoAccountantTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) BravoDarkColorScheme else BravoLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BravoTypography,
        shapes = BravoShapes,
        content = content
    )
}
