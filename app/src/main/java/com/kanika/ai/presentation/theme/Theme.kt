package com.kanika.ai.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kanika.ai.domain.model.KanikaThemePreset

data class KanikaThemePalette(
    val preset: KanikaThemePreset,
    val background: Color,
    val surfaceDark: Color,
    val cardDark: Color,
    val cardBorder: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val glowAccent: Color,
    val bullishGreen: Color = Color(0xFF10B981),
    val bearishRed: Color = Color(0xFFF43F5E),
    val amberWarn: Color = Color(0xFFF59E0B),
    val textPrimary: Color = Color(0xFFF8FAFC),
    val textSecondary: Color = Color(0xFF94A3B8)
)

object KanikaColors {
    val Background = Color(0xFF050814)
    val SurfaceDark = Color(0xFF0B1120)
    val CardDark = Color(0xFF10182C)
    val CardBorder = Color(0xFF1E2D4A)
    val CyanAccent = Color(0xFF38BDF8)
    val BlueAccent = Color(0xFF3B82F6)
    val IndigoGlow = Color(0xFF6366F1)
    val BullishGreen = Color(0xFF10B981)
    val BearishRed = Color(0xFFF43F5E)
    val AmberWarn = Color(0xFFF59E0B)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)

    fun paletteFor(preset: KanikaThemePreset): KanikaThemePalette = when (preset) {
        KanikaThemePreset.JARVIS_CYAN -> KanikaThemePalette(
            preset = preset,
            background = Color(0xFF030712),
            surfaceDark = Color(0xFF091224),
            cardDark = Color(0xFF0E1A30),
            cardBorder = Color(0xFF1E3A5F),
            primaryAccent = Color(0xFF00E5FF),
            secondaryAccent = Color(0xFF3B82F6),
            glowAccent = Color(0xFF6366F1)
        )
        KanikaThemePreset.ULTRON_CRIMSON -> KanikaThemePalette(
            preset = preset,
            background = Color(0xFF050508),
            surfaceDark = Color(0xFF0D0E13),
            cardDark = Color(0xFF14161E),
            cardBorder = Color(0xFF3E1822),
            primaryAccent = Color(0xFFFF1E3C),
            secondaryAccent = Color(0xFFB8C2D1),
            glowAccent = Color(0xFFD90429)
        )
        KanikaThemePreset.ALIEN_TECH -> KanikaThemePalette(
            preset = preset,
            background = Color(0xFF020B08),
            surfaceDark = Color(0xFF071914),
            cardDark = Color(0xFF0B241D),
            cardBorder = Color(0xFF154E3E),
            primaryAccent = Color(0xFF00FF9D),
            secondaryAccent = Color(0xFFA855F7),
            glowAccent = Color(0xFF10B981)
        )
    }
}

val LocalKanikaTheme = staticCompositionLocalOf {
    KanikaColors.paletteFor(KanikaThemePreset.ULTRON_CRIMSON)
}

private val KanikaTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = KanikaColors.TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = KanikaColors.TextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = KanikaColors.TextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = KanikaColors.TextSecondary),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = KanikaColors.TextSecondary)
)

@Composable
fun KanikaTheme(
    preset: KanikaThemePreset = KanikaThemePreset.ULTRON_CRIMSON,
    content: @Composable () -> Unit
) {
    val palette = KanikaColors.paletteFor(preset)
    val scheme = darkColorScheme(
        primary = palette.primaryAccent,
        onPrimary = palette.background,
        secondary = palette.secondaryAccent,
        onSecondary = Color.White,
        tertiary = palette.glowAccent,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surfaceDark,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.cardDark,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.cardBorder,
        error = palette.bearishRed
    )

    CompositionLocalProvider(LocalKanikaTheme provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = KanikaTypography,
            content = content
        )
    }
}
