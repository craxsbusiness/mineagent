package com.currychawal.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/**
 * Curry Chawal design tokens — light (warm ivory) and dark (espresso).
 *
 * The scheme is deliberately restrained: one deep coffee brown as the
 * primary ink, saffron as the accent, warm neutrals everywhere else.
 * No excessive gradients, cards or oversized radii.
 */
private val LightColors = lightColorScheme(
    primary = CoffeeBrown,
    onPrimary = WarmCream,
    primaryContainer = CurrySaffronMuted,
    onPrimaryContainer = EspressoBrown,
    secondary = MutedCurryOrange,
    onSecondary = WarmCream,
    secondaryContainer = SaffronTint,
    onSecondaryContainer = EspressoBrown,
    tertiary = SaffronAccent,
    onTertiary = EspressoBrown,
    tertiaryContainer = SaffronTint,
    onTertiaryContainer = EspressoBrown,
    background = IvoryBackground,
    onBackground = WarmText,
    surface = WarmSurface,
    onSurface = WarmText,
    surfaceVariant = BeigeVariant,
    onSurfaceVariant = WarmTextMuted,
    error = ChiliRed,
    onError = WarmCream,
    surfaceContainer = BeigeSurfaceContainer,
    surfaceContainerLow = WarmSurface,
    surfaceContainerHigh = BeigeSurfaceContainer,
)

/**
 * Dark theme: espresso background, dark warm brown surfaces, warm cream
 * text, saffron accents.
 */
private val DarkColors = darkColorScheme(
    primary = SaffronAccent,
    onPrimary = EspressoBrown,
    primaryContainer = CoffeeBrownDark,
    onPrimaryContainer = WarmCream,
    secondary = MutedCurryOrangeDark,
    onSecondary = EspressoBrown,
    secondaryContainer = CoffeeBrownDark,
    onSecondaryContainer = WarmCream,
    tertiary = SaffronAccent,
    onTertiary = EspressoBrown,
    tertiaryContainer = CoffeeBrownDark,
    onTertiaryContainer = WarmCream,
    background = EspressoBackground,
    onBackground = WarmCream,
    surface = DarkWarmBrownSurface,
    onSurface = WarmCream,
    surfaceVariant = CoffeeSurfaceVariant,
    onSurfaceVariant = MutedCream,
    error = ChiliRedDark,
    onError = EspressoBrown,
    surfaceContainer = DarkWarmBrownSurface,
    surfaceContainerLow = DarkWarmBrownSurface,
    surfaceContainerHigh = CoffeeSurfaceVariant,
)

/**
 * Typography is stock Material 3 defaults; the tokens live in
 * [Typography.kt] when we customize beyond the default scale.
 */
@Composable
fun CurryChawalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
