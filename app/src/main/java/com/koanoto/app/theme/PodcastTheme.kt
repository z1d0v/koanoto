package com.koanoto.app.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.koanoto.app.R
import com.koanoto.app.model.ThemeMode

val InterFamily = FontFamily(
    Font(R.font.inter_light, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_medium, FontWeight.SemiBold),
)

/** Non-composable fallback gold for background ViewModels / bitmap color extraction. */
val DefaultAccentGold = Color(0xFFC5A164)

@Immutable
data class PodPalette(
    val isDark: Boolean,
    val black: Color,
    val surface: Color,
    val surfaceElev: Color,
    val surfacePressed: Color,
    val border: Color,
    val borderGold: Color,
    val ivory: Color,
    val ivorySoft: Color,
    val muted: Color,
    val mutedDim: Color,
    val gold: Color,
    val goldBright: Color,
    val goldDeep: Color,
    val goldWash: Color,
    val onGold: Color,
    val green: Color,
    val greenWash: Color,
    val danger: Color,
    val dangerWash: Color,
    val track: Color,
    val handle: Color,
    val glassStroke: Color,
    val scrim: Color,
)

/** Dark: Capstan Modern / Media Hub OLED Pure Black + Champagne Gold. */
val DarkPodPalette = PodPalette(
    isDark = true,
    black = Color(0xFF000000),
    surface = Color(0xFF0C0C10),
    surfaceElev = Color(0xFF141419),
    surfacePressed = Color(0xFF1C1C22),
    border = Color(0x16FFFFFF),
    borderGold = Color(0x55C5A164),
    ivory = Color(0xFFF4F1EA),
    ivorySoft = Color(0xCCFAF7F0),
    muted = Color(0xFF8C887F),
    mutedDim = Color(0x888C887F),
    gold = Color(0xFFC5A164),
    goldBright = Color(0xFFDFC28C),
    goldDeep = Color(0xFFA88247),
    goldWash = Color(0x1EC5A164),
    onGold = Color(0xFF000000),
    green = Color(0xFF69B883),
    greenWash = Color(0x1E69B883),
    danger = Color(0xFFD9534F),
    dangerWash = Color(0x22D9534F),
    track = Color(0x1EFFFFFF),
    handle = Color(0x33FFFFFF),
    glassStroke = Color(0x18FFFFFF),
    scrim = Color(0xBB000000),
)

/** Light: Capstan Washi-inspired warm paper + sumi ink + burnished gold. */
val LightPodPalette = PodPalette(
    isDark = false,
    black = Color(0xFFF4EFE6),
    surface = Color(0xFFEBE4D7),
    surfaceElev = Color(0xFFF9F6F0),
    surfacePressed = Color(0xFFE0D7C6),
    border = Color(0x1C24211E),
    borderGold = Color(0x669C7638),
    ivory = Color(0xFF24211E),
    ivorySoft = Color(0xD824211E),
    muted = Color(0xFF6E675E),
    mutedDim = Color(0x886E675E),
    gold = Color(0xFF9C7638),
    goldBright = Color(0xFF846026),
    goldDeep = Color(0xFF6E4E1C),
    goldWash = Color(0x1F9C7638),
    onGold = Color(0xFFF9F6F0),
    green = Color(0xFF2F7A4D),
    greenWash = Color(0x1E2F7A4D),
    danger = Color(0xFFB3302A),
    dangerWash = Color(0x1EB3302A),
    track = Color(0x2024211E),
    handle = Color(0x3624211E),
    glassStroke = Color(0x1C24211E),
    scrim = Color(0x7A161310),
)

@Immutable
data class PodTypography(
    val brandTitle: TextStyle,
    val kicker: TextStyle,
    val pageTitle: TextStyle,
    val heroTitle: TextStyle,
    val cardTitle: TextStyle,
    val cardSub: TextStyle,
    val bodyLight: TextStyle,
    val mono: TextStyle,
    val monoGold: TextStyle,
    val label: TextStyle,
    val dockLabel: TextStyle,
)

private fun buildPodTypography(p: PodPalette): PodTypography {
    // Disciplined 5-step editorial scale: 26sp Display · 20sp Heading · 16sp Title · 14sp Body · 12sp Caption/Mono
    val monoBase = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
        color = p.muted,
    )
    return PodTypography(
        brandTitle = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            letterSpacing = 3.0.sp,
            color = p.ivory,
        ),
        kicker = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            letterSpacing = 0.sp,
            color = p.gold,
        ),
        pageTitle = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.5).sp,
            color = p.ivory,
        ),
        heroTitle = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.4).sp,
            color = p.ivory,
        ),
        cardTitle = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 21.sp,
            color = p.ivory,
        ),
        cardSub = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            color = p.muted,
        ),
        bodyLight = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.Light,
            fontSize = 15.sp,
            lineHeight = 23.sp,
            color = p.ivorySoft,
        ),
        mono = monoBase,
        monoGold = monoBase.copy(color = p.gold, fontWeight = FontWeight.Medium),
        label = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = p.ivory,
        ),
        dockLabel = TextStyle(
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            letterSpacing = 0.2.sp,
        ),
    )
}

val LocalPodPalette = staticCompositionLocalOf { DarkPodPalette }
val LocalPodTypography = staticCompositionLocalOf { buildPodTypography(DarkPodPalette) }

object PodColors {
    val IsDark: Boolean @Composable @ReadOnlyComposable get() = LocalPodPalette.current.isDark
    val Black: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.black
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.surface
    val SurfaceElev: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.surfaceElev
    val SurfacePressed: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.surfacePressed
    val Border: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.border
    val BorderGold: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.borderGold
    val Ivory: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.ivory
    val IvorySoft: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.ivorySoft
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.muted
    val MutedDim: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.mutedDim
    val Gold: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.gold
    val GoldBright: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.goldBright
    val GoldDeep: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.goldDeep
    val GoldWash: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.goldWash
    val OnGold: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.onGold
    val Green: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.green
    val GreenWash: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.greenWash
    val Danger: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.danger
    val DangerWash: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.dangerWash
    val Track: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.track
    val Handle: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.handle
    val GlassStroke: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.glassStroke
    val Scrim: Color @Composable @ReadOnlyComposable get() = LocalPodPalette.current.scrim
}

object PodType {
    val brandTitle: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.brandTitle
    val kicker: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.kicker
    val pageTitle: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.pageTitle
    val heroTitle: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.heroTitle
    val cardTitle: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.cardTitle
    val cardSub: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.cardSub
    val bodyLight: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.bodyLight
    val mono: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.mono
    val monoGold: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.monoGold
    val label: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.label
    val dockLabel: TextStyle @Composable @ReadOnlyComposable get() = LocalPodTypography.current.dockLabel
}

/**
 * Capstan editorial rule: clean word-boundary trimming without noisy '...' where a short label is needed.
 */
fun fitWordsNoEllipsis(text: String, maxChars: Int): String {
    val clean = text.trim()
    if (clean.length <= maxChars || maxChars <= 0) return clean
    val words = clean.split(Regex("\\s+"))
    val sb = StringBuilder()
    for (w in words) {
        val next = if (sb.isEmpty()) w else "$sb $w"
        if (next.length > maxChars) break
        sb.clear()
        sb.append(next)
    }
    return if (sb.isNotEmpty()) sb.toString() else clean.take(maxChars)
}

@Composable
fun resolveIsDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun KoanotoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = resolveIsDark(themeMode)
    val palette = if (dark) DarkPodPalette else LightPodPalette
    val typography = remember(palette) { buildPodTypography(palette) }

    val scheme = if (dark) {
        darkColorScheme(
            primary = palette.gold,
            onPrimary = palette.onGold,
            background = palette.black,
            onBackground = palette.ivory,
            surface = palette.surface,
            onSurface = palette.ivory,
            surfaceVariant = palette.surfaceElev,
            onSurfaceVariant = palette.muted,
            error = palette.danger,
        )
    } else {
        lightColorScheme(
            primary = palette.gold,
            onPrimary = palette.onGold,
            background = palette.black,
            onBackground = palette.ivory,
            surface = palette.surface,
            onSurface = palette.ivory,
            surfaceVariant = palette.surfaceElev,
            onSurfaceVariant = palette.muted,
            error = palette.danger,
        )
    }

    CompositionLocalProvider(
        LocalPodPalette provides palette,
        LocalPodTypography provides typography,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            content = content,
        )
    }
}
