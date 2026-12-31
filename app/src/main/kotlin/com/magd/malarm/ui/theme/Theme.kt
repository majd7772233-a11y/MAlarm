package com.magd.malarm.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.magd.malarm.data.AppLanguage
import com.magd.malarm.data.AppSettings
import com.magd.malarm.data.ThemeMode
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.Strings

@Immutable
data class MAlarmPalette(
    val dark: Boolean,
    val bgStart: Color,
    val bgMid: Color,
    val bgEnd: Color,
    val glow: Color,
    val card: Color,
    val cardStrong: Color,
    val border: Color,
    val inputBorder: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val points: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val navSurface: Color,
    val overlay: Color
)

val DarkPalette = MAlarmPalette(
    dark = true,
    bgStart = Color(0xFF24114F),
    bgMid = Color(0xFF120D2B),
    bgEnd = Color(0xFF07060F),
    glow = Color(0xFF6D3BE8),
    card = Color.White.copy(alpha = 0.06f),
    cardStrong = Color.White.copy(alpha = 0.11f),
    border = Color.White.copy(alpha = 0.15f),
    inputBorder = Color.White.copy(alpha = 0.26f),
    text = Color.White,
    textMuted = Color(0xFFAEB8D0),
    accent = Color(0xFF5AA2F5),
    accentSoft = Color(0x335AA2F5),
    onAccent = Color(0xFF06101F),
    points = Color(0xFFFFD21E),
    danger = Color(0xFFFF6B6B),
    success = Color(0xFF58D68D),
    warning = Color(0xFFFFB74D),
    navSurface = Color(0xFF0E0A22),
    overlay = Color(0xCC07060F)
)

val LightPalette = MAlarmPalette(
    dark = false,
    bgStart = Color(0xFFF8F6FF),
    bgMid = Color(0xFFF1EDFF),
    bgEnd = Color(0xFFFFFFFF),
    glow = Color(0xFFC8B6FF),
    card = Color.White.copy(alpha = 0.92f),
    cardStrong = Color(0xFFF3EFFF),
    border = Color(0xFFDED5F5),
    inputBorder = Color(0xFF8A80AD),
    text = Color(0xFF1A1438),
    textMuted = Color(0xFF5E587A),
    accent = Color(0xFF286BBB),
    accentSoft = Color(0x1F286BBB),
    onAccent = Color.White,
    points = Color(0xFF8A6400),
    danger = Color(0xFFC62828),
    success = Color(0xFF1B7F4D),
    warning = Color(0xFF945B00),
    navSurface = Color(0xFFFFFFFF),
    overlay = Color(0xCC1A1438)
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }
val LocalFontScale = staticCompositionLocalOf { 1f }

/** Sp value scaled by the app font-size setting instead of the system font scale. */
@Composable
fun fsp(base: Float): TextUnit = (base * LocalFontScale.current).sp

private fun buildTypography(scale: Float): Typography {
    val family = FontFamily.SansSerif
    fun style(size: Float, line: Float, weight: FontWeight) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = (size * scale).sp,
        lineHeight = (line * scale).sp,
        letterSpacing = 0.sp
    )
    return Typography(
        displayLarge = style(44f, 50f, FontWeight.ExtraBold),
        displayMedium = style(38f, 44f, FontWeight.ExtraBold),
        displaySmall = style(32f, 38f, FontWeight.ExtraBold),
        headlineLarge = style(26f, 34f, FontWeight.ExtraBold),
        headlineMedium = style(22f, 28f, FontWeight.ExtraBold),
        headlineSmall = style(19f, 26f, FontWeight.Bold),
        titleLarge = style(17f, 24f, FontWeight.Bold),
        titleMedium = style(15f, 21f, FontWeight.Bold),
        titleSmall = style(13f, 18f, FontWeight.Bold),
        bodyLarge = style(14f, 20f, FontWeight.Normal),
        bodyMedium = style(12f, 18f, FontWeight.Normal),
        bodySmall = style(11f, 16f, FontWeight.Normal),
        labelLarge = style(13f, 18f, FontWeight.Bold),
        labelMedium = style(12f, 16f, FontWeight.SemiBold),
        labelSmall = style(10f, 14f, FontWeight.Medium)
    )
}

private val MAlarmShapes = Shapes(
    extraSmall = RoundedCornerShape(8),
    small = RoundedCornerShape(12),
    medium = RoundedCornerShape(18),
    large = RoundedCornerShape(24),
    extraLarge = RoundedCornerShape(28)
)

@Composable
fun MAlarmTheme(
    settings: AppSettings,
    forceDark: Boolean? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val dark = forceDark ?: when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val palette = if (dark) DarkPalette else LightPalette
    val arabic = settings.language == AppLanguage.AR
    val strings = Strings(arabic)
    // Phase 2 (finding 11): follow the system font scale by default; the app slider is an
    // explicit opt-out. Density is force-set to 1f below because typography/fsp apply [scale].
    val scale = com.magd.malarm.data.FontScalePolicy.effectiveScale(
        followSystem = settings.followSystemFontScale,
        systemFontScale = LocalDensity.current.fontScale,
        appFontSizeSp = settings.fontSizeSp
    )
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = Color(0xFF2A3F73),
            onPrimaryContainer = palette.text,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            background = palette.bgMid,
            onBackground = palette.text,
            surface = Color(0xFF17112F),
            onSurface = palette.text,
            surfaceVariant = Color(0xFF261F47),
            onSurfaceVariant = palette.textMuted,
            outline = palette.inputBorder,
            error = palette.danger,
            onError = Color(0xFF2B0707)
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = Color(0xFFD9E7FF),
            onPrimaryContainer = Color(0xFF0B2C52),
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            background = palette.bgMid,
            onBackground = palette.text,
            surface = Color.White,
            onSurface = palette.text,
            surfaceVariant = Color(0xFFEFEAFF),
            onSurfaceVariant = palette.textMuted,
            outline = palette.inputBorder,
            error = palette.danger,
            onError = Color.White
        )
    }

    val density = LocalDensity.current
    val layoutDirection = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalFontScale provides scale,
        LocalStrings provides strings,
        LocalDensity provides Density(density.density, fontScale = 1f),
        LocalLayoutDirection provides layoutDirection
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildTypography(scale),
            shapes = MAlarmShapes,
            content = content
        )
    }
}
