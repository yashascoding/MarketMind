package com.example.marketmind.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.marketmind.domain.model.MarketMood

@Immutable
data class MarketMindPalette(
    val isDark: Boolean,
    val background: Color,
    val surfaceGlass: Color,
    val surfaceElevated: Color,
    val surfaceChip: Color,
    val borderSubtle: Color,
    val borderSpecular: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSecondary: Color,
    val riskCalm: Color,
    val riskWatch: Color,
    val riskDanger: Color,
    val marketPositive: Color,
    val marketNegative: Color,
    val assetEquity: Color,
    val assetGold: Color,
    val assetBonds: Color,
    val assetTech: Color,
    val assetCash: Color,
    val meshOrbPrimary: Color,
    val meshOrbSecondary: Color,
    val meshOrbTertiary: Color
)

val LocalMarketMindPalette = staticCompositionLocalOf {
    MarketMindPalette(
        isDark = true,
        background = Color(0xFF07090F),
        surfaceGlass = Color(0xBD0D1322),
        surfaceElevated = Color(0xCC121B2E),
        surfaceChip = Color(0x8018233A),
        borderSubtle = Color(0x1FFFFFFF),
        borderSpecular = Color(0x36FFFFFF),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFAAB8CE),
        textMuted = Color(0xFF8395AE),
        accent = Color(0xFFF59E0B),
        accentSecondary = Color(0xFF38BDF8),
        riskCalm = Color(0xFF10B981),
        riskWatch = Color(0xFFF59E0B),
        riskDanger = Color(0xFFF43F5E),
        marketPositive = Color(0xFF10B981),
        marketNegative = Color(0xFFF43F5E),
        assetEquity = Color(0xFF38BDF8),
        assetGold = Color(0xFFF59E0B),
        assetBonds = Color(0xFF10B981),
        assetTech = Color(0xFF818CF8),
        assetCash = Color(0xFF94A3B8),
        meshOrbPrimary = Color(0xFF92400E),
        meshOrbSecondary = Color(0xFF0C4A6E),
        meshOrbTertiary = Color(0xFF312E81)
    )
}

val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalCurrencyCode = staticCompositionLocalOf { "INR" }
val LocalMarketMood = staticCompositionLocalOf { MarketMood.VOLATILE }

object MarketMindTheme {
    val palette: MarketMindPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalMarketMindPalette.current
}

fun systemAnimationsDisabled(context: Context): Boolean {
    return try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    } catch (_: Exception) {
        false
    }
}

private val MarketMindTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.25.sp
    )
)

fun tabularStyle(base: TextStyle): TextStyle = base.copy(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum"
)

@Composable
fun MarketMindComposeTheme(
    themeMode: String = "dark",
    mood: MarketMood = MarketMood.VOLATILE,
    currencyCode: String = "INR",
    reducedMotionOverride: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isDark = when (themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }
    val reducedMotion = reducedMotionOverride || systemAnimationsDisabled(context)

    val targetAccent = when (mood) {
        MarketMood.CALM -> if (isDark) Color(0xFF14B8A6) else Color(0xFF0D9488)
        MarketMood.VOLATILE -> if (isDark) Color(0xFFF59E0B) else Color(0xFFB45309)
        MarketMood.BEARISH -> if (isDark) Color(0xFFF43F5E) else Color(0xFFBE123C)
    }
    val targetSecondary = when (mood) {
        MarketMood.CALM -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
        MarketMood.VOLATILE -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0369A1)
        MarketMood.BEARISH -> if (isDark) Color(0xFFFB923C) else Color(0xFFC2410C)
    }
    val targetOrb1 = when (mood) {
        MarketMood.CALM -> if (isDark) Color(0xFF0F766E) else Color(0xFF99F6E4)
        MarketMood.VOLATILE -> if (isDark) Color(0xFF92400E) else Color(0xFFFDE68A)
        MarketMood.BEARISH -> if (isDark) Color(0xFF9F1239) else Color(0xFFFECDD3)
    }
    val targetOrb2 = when (mood) {
        MarketMood.CALM -> if (isDark) Color(0xFF075985) else Color(0xFFBAE6FD)
        MarketMood.VOLATILE -> if (isDark) Color(0xFF0C4A6E) else Color(0xFFBAE6FD)
        MarketMood.BEARISH -> if (isDark) Color(0xFF7C2D12) else Color(0xFFFED7AA)
    }
    val targetOrb3 = when (mood) {
        MarketMood.CALM -> if (isDark) Color(0xFF064E3B) else Color(0xFFA7F3D0)
        MarketMood.VOLATILE -> if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)
        MarketMood.BEARISH -> if (isDark) Color(0xFF4C0519) else Color(0xFFFDA4AF)
    }

    val animSpec = tween<Color>(durationMillis = if (reducedMotion) 0 else 700)
    val accent = animateColorAsState(targetAccent, animSpec, label = "accent").value
    val accentSecondary = animateColorAsState(targetSecondary, animSpec, label = "accent2").value
    val orb1 = animateColorAsState(targetOrb1, animSpec, label = "orb1").value
    val orb2 = animateColorAsState(targetOrb2, animSpec, label = "orb2").value
    val orb3 = animateColorAsState(targetOrb3, animSpec, label = "orb3").value

    val palette = if (isDark) {
        MarketMindPalette(
            isDark = true,
            background = Color(0xFF07090F),
            surfaceGlass = Color(0xB80E1525),
            surfaceElevated = Color(0xCC141E33),
            surfaceChip = Color(0x991A253D),
            borderSubtle = Color(0x1AFFFFFF),
            borderSpecular = Color(0x36FFFFFF),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFFA8B7CE),
            textMuted = Color(0xFF8899B2),
            accent = accent,
            accentSecondary = accentSecondary,
            riskCalm = Color(0xFF10B981),
            riskWatch = Color(0xFFF59E0B),
            riskDanger = Color(0xFFF43F5E),
            marketPositive = Color(0xFF34D399),
            marketNegative = Color(0xFFFB7185),
            assetEquity = Color(0xFF38BDF8),
            assetGold = Color(0xFFFBBF24),
            assetBonds = Color(0xFF34D399),
            assetTech = Color(0xFF818CF8),
            assetCash = Color(0xFF94A3B8),
            meshOrbPrimary = orb1,
            meshOrbSecondary = orb2,
            meshOrbTertiary = orb3
        )
    } else {
        MarketMindPalette(
            isDark = false,
            background = Color(0xFFF6F8FC),
            surfaceGlass = Color(0xE8FFFFFF),
            surfaceElevated = Color(0xF5F8FAFC),
            surfaceChip = Color(0xFFEAF0F8),
            borderSubtle = Color(0x180F172A),
            borderSpecular = Color(0xFFFFFFFF),
            textPrimary = Color(0xFF0B1220),
            textSecondary = Color(0xFF334155),
            textMuted = Color(0xFF475569),
            accent = accent,
            accentSecondary = accentSecondary,
            riskCalm = Color(0xFF047857),
            riskWatch = Color(0xFFB45309),
            riskDanger = Color(0xFFBE123C),
            marketPositive = Color(0xFF047857),
            marketNegative = Color(0xFFBE123C),
            assetEquity = Color(0xFF0284C7),
            assetGold = Color(0xFFB45309),
            assetBonds = Color(0xFF059669),
            assetTech = Color(0xFF4F46E5),
            assetCash = Color(0xFF475569),
            meshOrbPrimary = orb1,
            meshOrbSecondary = orb2,
            meshOrbTertiary = orb3
        )
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF07090F),
            secondary = accentSecondary,
            background = palette.background,
            surface = palette.surfaceGlass,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderSubtle
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            secondary = accentSecondary,
            background = palette.background,
            surface = palette.surfaceGlass,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderSubtle
        )
    }

    CompositionLocalProvider(
        LocalMarketMindPalette provides palette,
        LocalReducedMotion provides reducedMotion,
        LocalCurrencyCode provides currencyCode,
        LocalMarketMood provides mood
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MarketMindTypography,
            content = content
        )
    }
}
