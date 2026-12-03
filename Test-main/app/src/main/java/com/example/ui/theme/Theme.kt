package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LedgerDarkColorScheme = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = DarkEmeraldOnPrimary,
    primaryContainer = DarkEmeraldContainer,
    onPrimaryContainer = DarkEmeraldOnContainer,
    secondary = DarkSlateSecondary,
    onSecondary = DarkSlateOnSecondary,
    secondaryContainer = DarkSlateContainer,
    onSecondaryContainer = DarkSlateOnContainer,
    tertiary = DarkAmberTertiary,
    onTertiary = DarkAmberOnTertiary,
    tertiaryContainer = DarkAmberContainer,
    onTertiaryContainer = DarkAmberOnContainer,
    background = ObsidianBackground,
    onBackground = CrispOffWhiteInk,
    surface = ObsidianSurface,
    onSurface = CrispOffWhiteInk,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = MutedSageInk,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = CrimsonContainer,
    onError = CrimsonOnContainer,
    errorContainer = CrimsonError,
    onErrorContainer = CrimsonContainer
)

private val LedgerLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = SlateSecondary,
    onSecondary = SlateOnSecondary,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = SlateOnContainer,
    tertiary = AmberTertiary,
    onTertiary = AmberOnTertiary,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberOnContainer,
    background = AlabasterBackground,
    onBackground = CharcoalInk,
    surface = PurePaperSurface,
    onSurface = CharcoalInk,
    surfaceVariant = WarmStoneSurfaceVariant,
    onSurfaceVariant = MutedSlateInk,
    outline = HairlineOutline,
    outlineVariant = SubtleOutlineVariant,
    error = CrimsonError,
    onError = EmeraldOnPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonOnContainer
)

val LedgerShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LedgerPOSTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> LedgerDarkColorScheme
        else -> LedgerLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LedgerTypography,
        shapes = LedgerShapes,
        content = content
    )
}
