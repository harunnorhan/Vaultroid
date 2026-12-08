package io.github.harunnorhan.vaultroid.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily

internal val VaultroidDarkColorScheme = with(VaultroidColors) {
    darkColorScheme(
        primary = Primary,
        onPrimary = OnPrimary,
        primaryContainer = PrimaryPressed,
        onPrimaryContainer = OnPrimary,
        inversePrimary = Background,
        secondary = TextSecondary,
        onSecondary = OnPrimary,
        secondaryContainer = SurfaceAlt,
        onSecondaryContainer = TextSecondary,
        tertiary = TextPrimary,
        onTertiary = OnPrimary,
        tertiaryContainer = Border,
        onTertiaryContainer = TextPrimary,
        background = Background,
        onBackground = TextPrimary,
        surface = Surface,
        onSurface = TextPrimary,
        surfaceVariant = SurfaceAlt,
        onSurfaceVariant = TextSecondary,
        surfaceTint = Primary,
        inverseSurface = TextPrimary,
        inverseOnSurface = OnPrimary,
        error = Error,
        onError = OnPrimary,
        errorContainer = Error,
        onErrorContainer = OnPrimary,
        outline = TextSecondary,
        outlineVariant = Border,
        scrim = Background,
        surfaceBright = Border,
        surfaceDim = Background,
        surfaceContainerLowest = Background,
        surfaceContainerLow = Surface,
        surfaceContainer = Surface,
        surfaceContainerHigh = Surface,
        surfaceContainerHighest = Border,
        primaryFixed = Primary,
        primaryFixedDim = PrimaryPressed,
        onPrimaryFixed = OnPrimary,
        onPrimaryFixedVariant = OnPrimary,
        secondaryFixed = TextPrimary,
        secondaryFixedDim = TextSecondary,
        onSecondaryFixed = OnPrimary,
        onSecondaryFixedVariant = OnPrimary,
        tertiaryFixed = TextPrimary,
        tertiaryFixedDim = TextSecondary,
        onTertiaryFixed = OnPrimary,
        onTertiaryFixedVariant = OnPrimary,
    )
}

private val VaultroidShapes = Shapes(
    extraSmall = RoundedCornerShape(VaultroidRadius.R4),
    small = RoundedCornerShape(VaultroidRadius.R8),
    medium = RoundedCornerShape(VaultroidRadius.R12),
    large = RoundedCornerShape(VaultroidRadius.R16),
    extraLarge = RoundedCornerShape(VaultroidRadius.R24),
)

/** Applies the Vaultroid dark theme. Pass [FontFamily.SansSerif] to use the system font. */
@Composable
fun VaultroidTheme(
    fontFamily: FontFamily = VaultroidInter,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = VaultroidDarkColorScheme,
        typography = remember(fontFamily) { vaultroidTypography(fontFamily) },
        shapes = VaultroidShapes,
    ) {
        CompositionLocalProvider(LocalContentColor provides VaultroidDarkColorScheme.onBackground, content = content)
    }
}
