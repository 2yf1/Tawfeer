package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * ألوان دلالية تُستخدم في كل الشاشات، مشتقة من BrandPalette.
 * راجع ملف ui/theme/BrandPalette.kt لتغيير الهوية البصرية بالكامل.
 */
@Immutable
data class TawfeerSemanticColors(
    val income: Color = TawfeerPalettes.BANKING_NAVY.income,
    val expense: Color = TawfeerPalettes.BANKING_NAVY.expense,
    val transfer: Color = TawfeerPalettes.BANKING_NAVY.transfer,
    val gold: Color = TawfeerPalettes.BANKING_NAVY.gold,
    val warning: Color = TawfeerPalettes.BANKING_NAVY.warning,
    val cardBorder: Color = TawfeerPalettes.BANKING_NAVY.lightBorder,
    val mutedAccent: Color = TawfeerPalettes.BANKING_NAVY.lightMuted,
    val heroGradientStart: Color = TawfeerPalettes.BANKING_NAVY.heroGradientStart,
    val heroGradientMid: Color = TawfeerPalettes.BANKING_NAVY.heroGradientMid,
    val heroGradientEnd: Color = TawfeerPalettes.BANKING_NAVY.heroGradientEnd,
    val heroContent: Color = TawfeerPalettes.BANKING_NAVY.heroContent,
    val heroMuted: Color = TawfeerPalettes.BANKING_NAVY.heroMuted,
    val paletteId: TawfeerPaletteId = TawfeerPaletteId.BANKING_NAVY,
    val isDark: Boolean = false
)

val LocalTawfeerColors = staticCompositionLocalOf { TawfeerSemanticColors() }

enum class ThemePreference {
    SYSTEM, LIGHT, DARK
}

private fun lightScheme(palette: BrandPalette): ColorScheme = lightColorScheme(
    primary = palette.lightPrimary,
    onPrimary = palette.lightOnPrimary,
    primaryContainer = palette.lightSurfaceVariant,
    onPrimaryContainer = palette.lightPrimary,
    secondary = palette.lightSecondary,
    onSecondary = Color.White,
    secondaryContainer = palette.lightMuted.copy(alpha = 0.28f),
    onSecondaryContainer = palette.lightTextPrimary,
    tertiary = palette.gold,
    onTertiary = Color.White,
    background = palette.lightBackground,
    onBackground = palette.lightTextPrimary,
    surface = palette.lightSurface,
    onSurface = palette.lightTextPrimary,
    surfaceVariant = palette.lightSurfaceVariant,
    onSurfaceVariant = palette.lightTextSecondary,
    outline = palette.lightBorder,
    outlineVariant = palette.lightMuted,
    error = palette.expense,
    onError = Color.White,
    errorContainer = palette.expense.copy(alpha = 0.12f),
    onErrorContainer = palette.expense
)

private fun darkScheme(palette: BrandPalette): ColorScheme = darkColorScheme(
    primary = palette.darkPrimary,
    onPrimary = palette.darkOnPrimary,
    primaryContainer = palette.darkSurfaceVariant,
    onPrimaryContainer = palette.darkTextPrimary,
    secondary = palette.darkSecondary,
    onSecondary = palette.darkBackground,
    secondaryContainer = palette.darkMuted,
    onSecondaryContainer = palette.darkTextPrimary,
    tertiary = palette.gold,
    onTertiary = palette.darkBackground,
    background = palette.darkBackground,
    onBackground = palette.darkTextPrimary,
    surface = palette.darkSurface,
    onSurface = palette.darkTextPrimary,
    surfaceVariant = palette.darkSurfaceVariant,
    onSurfaceVariant = palette.darkTextSecondary,
    outline = palette.darkBorder,
    outlineVariant = palette.darkMuted,
    error = palette.expense,
    onError = Color.White,
    errorContainer = palette.expense.copy(alpha = 0.24f),
    onErrorContainer = palette.darkTextPrimary
)

val TawfeerShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
private fun animateScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(durationMillis = 320)
    return target.copy(
        primary = animateColorAsState(target.primary, spec, label = "primary").value,
        onPrimary = animateColorAsState(target.onPrimary, spec, label = "onPrimary").value,
        primaryContainer = animateColorAsState(target.primaryContainer, spec, label = "primaryContainer").value,
        onPrimaryContainer = animateColorAsState(target.onPrimaryContainer, spec, label = "onPrimaryContainer").value,
        secondary = animateColorAsState(target.secondary, spec, label = "secondary").value,
        background = animateColorAsState(target.background, spec, label = "background").value,
        onBackground = animateColorAsState(target.onBackground, spec, label = "onBackground").value,
        surface = animateColorAsState(target.surface, spec, label = "surface").value,
        onSurface = animateColorAsState(target.onSurface, spec, label = "onSurface").value,
        surfaceVariant = animateColorAsState(target.surfaceVariant, spec, label = "surfaceVariant").value,
        onSurfaceVariant = animateColorAsState(target.onSurfaceVariant, spec, label = "onSurfaceVariant").value,
        outline = animateColorAsState(target.outline, spec, label = "outline").value
    )
}

@Composable
fun TawfeerTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    paletteId: TawfeerPaletteId = TawfeerPaletteId.BANKING_NAVY,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val palette = TawfeerPalettes.of(paletteId)
    val colorScheme = animateScheme(if (useDark) darkScheme(palette) else lightScheme(palette))
    val semanticColors = TawfeerSemanticColors(
        income = if (useDark) palette.incomeDark else palette.income,
        expense = if (useDark) palette.expenseDark else palette.expense,
        transfer = if (useDark) palette.transferDark else palette.transfer,
        gold = if (useDark) palette.goldDark else palette.gold,
        warning = if (useDark) palette.warningDark else palette.warning,
        cardBorder = if (useDark) palette.darkBorder else palette.lightBorder,
        mutedAccent = if (useDark) palette.darkMuted else palette.lightMuted,
        heroGradientStart = palette.heroGradientStart,
        heroGradientMid = palette.heroGradientMid,
        heroGradientEnd = palette.heroGradientEnd,
        heroContent = palette.heroContent,
        heroMuted = palette.heroMuted,
        paletteId = palette.id,
        isDark = useDark
    )

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalTawfeerColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TawfeerTypography,
            shapes = TawfeerShapes,
            content = content
        )
    }
}
