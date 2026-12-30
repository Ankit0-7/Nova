package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaElectricBlue,
    onPrimary = NovaOnPrimaryDark,
    primaryContainer = NovaPrimaryContainerDark,
    onPrimaryContainer = NovaOnPrimaryContainerDark,
    secondary = NovaPurple,
    onSecondary = NovaOnSecondaryDark,
    secondaryContainer = NovaSecondaryContainerDark,
    onSecondaryContainer = NovaOnSecondaryContainerDark,
    tertiary = NovaMagenta,
    onTertiary = NovaOnTertiaryDark,
    tertiaryContainer = NovaTertiaryContainerDark,
    onTertiaryContainer = NovaOnTertiaryContainerDark,
    background = CosmicBackground,
    onBackground = StarlightText,
    surface = CosmicSurface,
    onSurface = StarlightText,
    surfaceVariant = CosmicSurfaceHigh,
    onSurfaceVariant = StardustMuted,
    surfaceContainerLowest = CosmicBackground,
    surfaceContainerLow = CosmicSurfaceLow,
    surfaceContainer = CosmicSurfaceContainer,
    surfaceContainerHigh = CosmicSurfaceHigh,
    surfaceContainerHighest = CosmicSurfaceHighest,
    outline = CosmicOutline,
    outlineVariant = CosmicOutlineVariant,
    error = NovaErrorDark,
    onError = Color(0xFF2D040E),
    errorContainer = NovaErrorContainerDark,
    onErrorContainer = NovaOnErrorContainerDark,
)

private val NovaLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
)

private val NovaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

data class NovaExtendedColors(
    val isDark: Boolean,
    val codeBackground: Color,
    val codeHeader: Color,
    val codeBorder: Color,
    val glowBlue: Color,
    val glowPurple: Color,
    val noticeBackground: Color,
    val noticeBorder: Color,
    val noticeContent: Color,
)

val LocalNovaColors = staticCompositionLocalOf {
    NovaExtendedColors(
        isDark = true,
        codeBackground = NovaCodeSurface,
        codeHeader = NovaCodeHeader,
        codeBorder = CosmicOutline,
        glowBlue = NovaElectricBlue,
        glowPurple = NovaPurple,
        noticeBackground = Color(0xFF1F1808),
        noticeBorder = Color(0xFF6B4F0A),
        noticeContent = NovaAmberWarning,
    )
}

@Composable
fun NovaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) NovaDarkColorScheme else NovaLightColorScheme
    val extendedColors = if (darkTheme) {
        NovaExtendedColors(
            isDark = true,
            codeBackground = NovaCodeSurface,
            codeHeader = NovaCodeHeader,
            codeBorder = CosmicOutline,
            glowBlue = NovaElectricBlue,
            glowPurple = NovaPurple,
            noticeBackground = Color(0xFF1F1809),
            noticeBorder = Color(0xFF70520B),
            noticeContent = Color(0xFFFCD34D),
        )
    } else {
        NovaExtendedColors(
            isDark = false,
            codeBackground = Color(0xFF0F172A),
            codeHeader = Color(0xFF1E293B),
            codeBorder = Color(0xFF334155),
            glowBlue = LightPrimary,
            glowPurple = LightSecondary,
            noticeBackground = Color(0xFFFFFBEB),
            noticeBorder = Color(0xFFF59E0B),
            noticeContent = Color(0xFF92400E),
        )
    }

    CompositionLocalProvider(LocalNovaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NovaTypography,
            shapes = NovaShapes,
            content = content,
        )
    }
}
