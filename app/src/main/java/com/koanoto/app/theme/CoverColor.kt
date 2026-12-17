package com.koanoto.app.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Flat, contrast-checked cover-matched backgrounds for Now Playing (inspired by Capstan v3):
 * zero blurry halos and zero gradient banding. Grey/monochrome covers return null so Now Playing
 * keeps the pure theme ground (#000000 OLED Dark or #F4EFE6 Washi Light).
 */
data class CoverBackgroundPair(
    val dark: Color,
    val light: Color,
)

object CoverSpotlight {
    private const val MIN_CHROMA = 0.035
    private const val DARK_CONTRAST_MIN = 7.0
    private const val LIGHT_CONTRAST_MIN = 7.0

    fun extractCoverBackground(bitmap: Bitmap?): CoverBackgroundPair? {
        if (bitmap == null) return null
        return runCatching {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val swatches = listOfNotNull(
                palette.dominantSwatch,
                palette.vibrantSwatch,
                palette.mutedSwatch,
                palette.darkVibrantSwatch,
                palette.lightVibrantSwatch,
            )
            var bestRgb: Int? = null
            var bestScore = 0.0
            for (sw in swatches) {
                val c = Color(sw.rgb)
                val lab = srgbToOklab(c.red.toDouble(), c.green.toDouble(), c.blue.toDouble())
                val l = lab[0]
                val chroma = hypot(lab[1], lab[2])
                if (l > 0.93 || l < 0.16 || chroma < MIN_CHROMA) continue
                val score = sw.population.toDouble().coerceAtLeast(1.0) * chroma
                if (score > bestScore) {
                    bestScore = score
                    bestRgb = sw.rgb
                }
            }
            val rgb = bestRgb ?: return@runCatching null
            val c = Color(rgb)
            computeCoverBackground(c.red.toDouble(), c.green.toDouble(), c.blue.toDouble())
        }.getOrNull()
    }

    /** Pure JVM OKLCH mapper: produces contrast-checked flat dark and light grounds from an sRGB color. */
    fun computeCoverBackground(r: Double, g: Double, b: Double): CoverBackgroundPair? {
        val lab = srgbToOklab(r, g, b)
        val chroma = hypot(lab[1], lab[2])
        if (chroma < MIN_CHROMA) return null

        val hRad = atan2(lab[2], lab[1])
        val hDeg = ((hRad * 180.0 / PI) % 360.0 + 360.0) % 360.0

        // Dark mode: deep moody ground; gently nudge yellow hues warmer so dark mode never turns olive
        val darkHDeg = if (hDeg in 62.0..110.0) hDeg - 14.0 else hDeg
        val darkHRad = darkHDeg * PI / 180.0
        val darkC = (chroma * 0.65).coerceIn(0.032, 0.064)
        var darkL = (0.19 + (lab[0].coerceIn(0.2, 0.85) - 0.2) * 0.08).coerceIn(0.19, 0.24)
        var darkColor = oklchToComposeColor(darkL, darkC, darkHRad)
        repeat(8) {
            if (contrastRatio(DarkPodPalette.ivory, darkColor) >= DARK_CONTRAST_MIN) return@repeat
            darkL = (darkL - 0.015).coerceAtLeast(0.12)
            darkColor = oklchToComposeColor(darkL, darkC, darkHRad)
        }

        // Light mode: subtle warm cover-tinted paper keeping crisp sumi ink legibility
        val lightC = (chroma * 0.34).coerceIn(0.016, 0.036)
        var lightL = 0.925
        var lightColor = oklchToComposeColor(lightL, lightC, hRad)
        repeat(6) {
            if (contrastRatio(LightPodPalette.ivory, lightColor) >= LIGHT_CONTRAST_MIN) return@repeat
            lightL = (lightL + 0.012).coerceAtMost(0.97)
            lightColor = oklchToComposeColor(lightL, lightC, hRad)
        }

        return CoverBackgroundPair(dark = darkColor, light = lightColor)
    }

    fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun relativeLuminance(c: Color): Double =
        0.2126 * lin(c.red.toDouble()) + 0.7152 * lin(c.green.toDouble()) + 0.0722 * lin(c.blue.toDouble())

    private fun lin(v: Double): Double =
        if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)

    private fun gam(v: Double): Double {
        val c = v.coerceIn(0.0, 1.0)
        return if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1.0 / 2.4) - 0.055
    }

    private fun cbrtSigned(x: Double): Double = sign(x) * abs(x).pow(1.0 / 3.0)

    private fun srgbToOklab(r0: Double, g0: Double, b0: Double): DoubleArray {
        val r = lin(r0)
        val g = lin(g0)
        val b = lin(b0)
        val l = cbrtSigned(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrtSigned(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrtSigned(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
        )
    }

    private fun oklchToComposeColor(L: Double, C0: Double, hRad: Double): Color {
        var c = C0
        val ch = cos(hRad)
        val sh = sin(hRad)
        repeat(24) {
            val a = c * ch
            val b = c * sh
            val l = (L + 0.3963377774 * a + 0.2158037573 * b).pow(3.0)
            val m = (L - 0.1055613458 * a - 0.0638541728 * b).pow(3.0)
            val s = (L - 0.0894841775 * a - 1.2914855480 * b).pow(3.0)
            val lr = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
            val lg = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
            val lb = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
            if (lr in -1e-4..1.0001 && lg in -1e-4..1.0001 && lb in -1e-4..1.0001) {
                return Color(
                    red = gam(lr).toFloat(),
                    green = gam(lg).toFloat(),
                    blue = gam(lb).toFloat(),
                    alpha = 1f,
                )
            }
            c *= 0.85
        }
        return DarkPodPalette.black
    }
}
