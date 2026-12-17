package com.koanoto.app.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Extracts a calm, perceptual gallery spotlight halo color from podcast artwork.
 * Falls back cleanly to signature champagne gold on monochrome / greyscale covers.
 */
object CoverSpotlight {
    private const val MIN_CHROMA = 0.045

    fun extractHaloColor(bitmap: Bitmap?, fallback: Color = DefaultAccentGold): Color {
        if (bitmap == null) return fallback
        return runCatching {
            val palette = Palette.from(bitmap).maximumColorCount(12).generate()
            val candidates = listOfNotNull(
                palette.vibrantSwatch?.rgb,
                palette.lightVibrantSwatch?.rgb,
                palette.dominantSwatch?.rgb,
                palette.mutedSwatch?.rgb,
            )
            for (rgb in candidates) {
                val c = Color(rgb)
                val lab = srgbToOklab(c.red.toDouble(), c.green.toDouble(), c.blue.toDouble())
                val chroma = hypot(lab[1], lab[2])
                if (chroma >= MIN_CHROMA) {
                    // Gently clamp luminance & chroma for a refined OLED gallery glow
                    val l = lab[0].coerceIn(0.45, 0.72)
                    val ch = chroma.coerceIn(0.06, 0.16)
                    val h = atan2(lab[2], lab[1])
                    return oklchToComposeColor(l, ch, h)
                }
            }
            fallback
        }.getOrDefault(fallback)
    }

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
        repeat(20) {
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
        return DefaultAccentGold
    }
}
