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

@Immutable
data class TawfeerSemanticColors(
    val income: Color = IncomeLight,
    val expense: Color = ExpenseLight,
    val transfer: Color = TransferLight,
    val gold: Color = GoldAccentLight,
    val warning: Color = WarningLight,
    val cardBorder: Color = TawfeerLightBorder,
    val mutedAccent: Color = TawfeerLightMuted,
    val isDark: Boolean = false
)

val LocalTawfeerColors = staticCompositionLocalOf { TawfeerSemanticColors() }

enum class ThemePreference {
    SYSTEM, LIGHT, DARK
}

private val LightColorScheme = lightColorScheme(
    primary = TawfeerLightPrimary,
    onPrimary = Color.White,
    primaryContainer = TawfeerLightBorder,
    onPrimaryContainer = TawfeerLightTextPrimary,
    secondary = TawfeerLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = TawfeerLightMuted,
    onSecondaryContainer = TawfeerLightTextPrimary,
    tertiary = TawfeerLightSoft,
    onTertiary = Color.White,
    background = TawfeerLightBg,
    onBackground = TawfeerLightTextPrimary,
    surface = TawfeerLightSurface,
    onSurface = TawfeerLightTextPrimary,
    surfaceVariant = TawfeerLightSurfaceVariant,
    onSurfaceVariant = TawfeerLightTextSecondary,
    outline = TawfeerLightBorder,
    outlineVariant = TawfeerLightMuted,
    error = ExpenseLight,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = TawfeerDarkPrimary,
    onPrimary = TawfeerDarkBg,
    primaryContainer = TawfeerDarkBorder,
    onPrimaryContainer = TawfeerDarkTextPrimary,
    secondary = TawfeerDarkSecondary,
    onSecondary = TawfeerDarkBg,
    secondaryContainer = TawfeerDarkMuted,
    onSecondaryContainer = TawfeerDarkTextPrimary,
    tertiary = TawfeerDarkSecondary,
    onTertiary = TawfeerDarkBg,
    background = TawfeerDarkBg,
    onBackground = TawfeerDarkTextPrimary,
    surface = TawfeerDarkSurface,
    onSurface = TawfeerDarkTextPrimary,
    surfaceVariant = TawfeerDarkSurfaceVariant,
    onSurfaceVariant = TawfeerDarkTextSecondary,
    outline = TawfeerDarkBorder,
    outlineVariant = TawfeerDarkMuted,
    error = ExpenseDark,
    onError = TawfeerDarkBg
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
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = animateScheme(if (useDark) DarkColorScheme else LightColorScheme)
    val semanticColors = if (useDark) {
        TawfeerSemanticColors(
            income = IncomeDark,
            expense = ExpenseDark,
            transfer = TransferDark,
            gold = GoldAccentDark,
            warning = WarningDark,
            cardBorder = TawfeerDarkBorder,
            mutedAccent = TawfeerDarkMuted,
            isDark = true
        )
    } else {
        TawfeerSemanticColors(
            income = IncomeLight,
            expense = ExpenseLight,
            transfer = TransferLight,
            gold = GoldAccentLight,
            warning = WarningLight,
            cardBorder = TawfeerLightBorder,
            mutedAccent = TawfeerLightMuted,
            isDark = false
        )
    }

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
