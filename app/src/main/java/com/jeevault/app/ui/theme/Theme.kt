package com.jeevault.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.GenericShape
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

data class SeedPreset(val hex: String, val name: String, val shapeIndex: Int)

val M3E_SEED_PRESETS = listOf(
    SeedPreset("#4F46E5", "Indigo", 0),
    SeedPreset("#0284C7", "Sapphire", 1),
    SeedPreset("#0D9488", "Teal", 2),
    SeedPreset("#7C3AED", "Violet", 3),
    SeedPreset("#E11D48", "Sakura", 4),
    SeedPreset("#D97706", "Amber", 0),
    SeedPreset("#15803D", "Sage", 1),
    SeedPreset("#C2410C", "Clay", 3)
)

@Immutable
data class VaultExtendedColors(
    val isDark: Boolean,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val physicsBadgeBg: Color,
    val physicsBadgeFg: Color,
    val chemistryBadgeBg: Color,
    val chemistryBadgeFg: Color,
    val mathsBadgeBg: Color,
    val mathsBadgeFg: Color,
    val scrim: Color,
    val subtleRim: Color
)

val LocalVaultColors = staticCompositionLocalOf {
    VaultExtendedColors(
        isDark = true,
        success = Color(0xFF66DBA8),
        onSuccess = Color(0xFF052E1C),
        successContainer = Color(0xFF194D37),
        onSuccessContainer = Color(0xFFD1FAE5),
        warning = Color(0xFFF6C263),
        onWarning = Color(0xFF382205),
        warningContainer = Color(0xFF563D19),
        onWarningContainer = Color(0xFFFEF3C7),
        physicsBadgeBg = Color(0x383B82F6),
        physicsBadgeFg = Color(0xFFBFDBFE),
        chemistryBadgeBg = Color(0x3824BF8E),
        chemistryBadgeFg = Color(0xFFA7F3D0),
        mathsBadgeBg = Color(0x38A855F7),
        mathsBadgeFg = Color(0xFFE9D5FF),
        scrim = Color(0xB305060E),
        subtleRim = Color(0x18FFFFFF)
    )
}

object M3ESprings {
    fun <T> spatialFast() = spring<T>(dampingRatio = 0.62f, stiffness = 560f)
    fun <T> spatialBouncy() = spring<T>(dampingRatio = 0.46f, stiffness = 580f)
    fun <T> spatialDefault() = spring<T>(dampingRatio = 0.68f, stiffness = 420f)
    fun <T> effectsFast() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 680f)
}

// ============================================================================
// EXPRESSIVE SHAPES (Exact mathematical ports of initM3ExpressiveShapes())
// ============================================================================
fun starburstShape(lobes: Int, innerR: Float, outerR: Float, rotOffset: Double = 0.0): Shape =
    GenericShape { size, _ ->
        val pts = 144
        val mid = (outerR + innerR) / 2f
        val amp = (outerR - innerR) / 2f
        for (i in 0..pts) {
            val a = (i.toDouble() / pts) * Math.PI * 2.0
            val r = mid + amp * cos(lobes * (a + rotOffset)).toFloat()
            val x = (0.5f + r * cos(a).toFloat()) * size.width
            val y = (0.5f + r * sin(a).toFloat()) * size.height
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

val Cookie12Shape: Shape = starburstShape(12, 0.448f, 0.495f)
val Clover8Shape: Shape = starburstShape(8, 0.442f, 0.495f)
val Flower4Shape: Shape = starburstShape(4, 0.395f, 0.495f, Math.PI / 4.0)
val Sunny16Shape: Shape = starburstShape(16, 0.452f, 0.496f)
val GemShape: Shape = GenericShape { size, _ ->
    val pts = 120
    for (i in 0..pts) {
        val a = (i.toDouble() / pts) * Math.PI * 2.0
        val r = (0.455 + 0.042 * cos(4 * a) - 0.012 * cos(8 * a)).toFloat()
        val x = (0.5f + r * cos(a).toFloat()) * size.width
        val y = (0.5f + r * sin(a).toFloat()) * size.height
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
val LeafShape: Shape = RoundedCornerShape(topStart = 22.dp, topEnd = 8.dp, bottomEnd = 22.dp, bottomStart = 8.dp)

fun subjectShape(subject: String): Shape = when (subject) {
    "Physics" -> Clover8Shape
    "Chemistry" -> Cookie12Shape
    "Mathematics" -> GemShape
    else -> Sunny16Shape
}

// ============================================================================
// PERCEPTUAL LUMINANCE SEED ENGINE (Ported 1:1 from app.js)
// ============================================================================
fun hexToHsl(hexRaw: String): Triple<Float, Float, Float> {
    var hex = hexRaw.trim().removePrefix("#")
    if (hex.length == 3) hex = hex.map { "$it$it" }.joinToString("")
    if (hex.length != 6) hex = "4F46E5"
    val r = hex.substring(0, 2).toIntOrNull(16)?.div(255f) ?: 0.31f
    val g = hex.substring(2, 4).toIntOrNull(16)?.div(255f) ?: 0.27f
    val b = hex.substring(4, 6).toIntOrNull(16)?.div(255f) ?: 0.90f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    var h = 0f
    val l = (max + min) / 2f
    val s: Float
    if (max == min) {
        s = 0f
    } else {
        val d = max - min
        s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        h = when (max) {
            r -> (g - b) / d + (if (g < b) 6f else 0f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        }
        h /= 6f
    }
    return Triple((h * 360f).roundToInt().toFloat(), (s * 100f).roundToInt().toFloat(), (l * 100f).roundToInt().toFloat())
}

private fun hslToRelativeLuminance(hDeg: Float, sPct: Float, lPct: Float): Float {
    val h = ((hDeg % 360f) + 360f) % 360f
    val s = (sPct / 100f).coerceIn(0f, 1f)
    val l = (lPct / 100f).coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun lin(u: Float): Float = if (u <= 0.03928f) u / 12.92f else ((u + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * lin(r + m) + 0.7152f * lin(g + m) + 0.0722f * lin(b + m)
}

private fun solvePerceptualLightness(hDeg: Float, sPct: Float, targetLum: Float): Float {
    var lo = 0f
    var hi = 100f
    repeat(14) {
        val mid = (lo + hi) / 2f
        if (hslToRelativeLuminance(hDeg, sPct, mid) < targetLum) lo = mid else hi = mid
    }
    return (lo + hi) / 2f
}

private fun hslColor(h: Float, sPct: Float, lPct: Float): Color =
    Color.hsl(((h % 360f) + 360f) % 360f, (sPct / 100f).coerceIn(0f, 1f), (lPct / 100f).coerceIn(0f, 1f))

@Composable
fun VaultTheme(
    seedHex: String,
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    val (h, s, _) = hexToHsl(seedHex)
    val chroma = s.coerceIn(58f, 86f)
    val hSec = (h + 18f) % 360f
    val hTer = (h + 60f) % 360f

    val colorScheme = if (!isDark) {
        val pLight = solvePerceptualLightness(h, (chroma + 4f).coerceAtMost(88f), 0.145f)
        val sLight = solvePerceptualLightness(hSec, 44f, 0.16f)
        val tLight = solvePerceptualLightness(hTer, 64f, 0.145f)
        lightColorScheme(
            primary = hslColor(h, (chroma + 4f).coerceAtMost(88f), pLight),
            onPrimary = Color.White,
            primaryContainer = hslColor(h, 86f, 88f),
            onPrimaryContainer = hslColor(h, 88f, solvePerceptualLightness(h, 88f, 0.028f)),
            secondary = hslColor(hSec, 44f, sLight),
            onSecondary = Color.White,
            secondaryContainer = hslColor(hSec, 56f, 88f),
            onSecondaryContainer = hslColor(hSec, 60f, solvePerceptualLightness(hSec, 60f, 0.032f)),
            tertiary = hslColor(hTer, 64f, tLight),
            onTertiary = Color.White,
            tertiaryContainer = hslColor(hTer, 66f, 88f),
            onTertiaryContainer = hslColor(hTer, 76f, solvePerceptualLightness(hTer, 76f, 0.028f)),
            background = hslColor(h, 24f, 95.5f),
            surface = hslColor(h, 24f, 95.5f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hslColor(h, 22f, 97.5f),
            surfaceContainer = hslColor(h, 22f, 94f),
            surfaceContainerHigh = hslColor(h, 20f, 91.5f),
            surfaceContainerHighest = hslColor(h, 18f, 88.5f),
            onSurface = hslColor(h, 24f, 11f),
            onSurfaceVariant = hslColor(h, 14f, 34f),
            outline = hslColor(h, 14f, 50f),
            outlineVariant = hslColor(h, 20f, 82f),
            error = hslColor(354f, 80f, 46f),
            onError = Color.White,
            errorContainer = hslColor(354f, 92f, 93f),
            onErrorContainer = hslColor(354f, 80f, 20f),
            inverseSurface = hslColor(h, 20f, 15f),
            inverseOnSurface = hslColor(h, 18f, 96f),
            inversePrimary = hslColor(h, chroma, solvePerceptualLightness(h, chroma, 0.56f))
        )
    } else {
        val pDark = solvePerceptualLightness(h, chroma, 0.54f)
        val onPDark = solvePerceptualLightness(h, chroma.coerceAtMost(82f), 0.032f)
        val pContDark = solvePerceptualLightness(h, chroma.coerceAtMost(68f), 0.088f)
        val sDark = solvePerceptualLightness(hSec, 42f, 0.52f)
        val sContDark = solvePerceptualLightness(hSec, 32f, 0.072f)
        val tDark = solvePerceptualLightness(hTer, 54f, 0.52f)
        val tContDark = solvePerceptualLightness(hTer, 44f, 0.075f)
        darkColorScheme(
            primary = hslColor(h, chroma, pDark),
            onPrimary = hslColor(h, chroma.coerceAtMost(82f), onPDark),
            primaryContainer = hslColor(h, chroma.coerceAtMost(68f), pContDark),
            onPrimaryContainer = hslColor(h, 92f, 93f),
            secondary = hslColor(hSec, 42f, sDark),
            onSecondary = hslColor(hSec, 44f, 13f),
            secondaryContainer = hslColor(hSec, 32f, sContDark),
            onSecondaryContainer = hslColor(hSec, 86f, 91f),
            tertiary = hslColor(hTer, 54f, tDark),
            onTertiary = hslColor(hTer, 64f, 11f),
            tertiaryContainer = hslColor(hTer, 44f, tContDark),
            onTertiaryContainer = hslColor(hTer, 86f, 91f),
            background = hslColor(h, 10f, 6.5f),
            surface = hslColor(h, 10f, 6.5f),
            surfaceContainerLowest = hslColor(h, 11f, 4.5f),
            surfaceContainerLow = hslColor(h, 9f, 10f),
            surfaceContainer = hslColor(h, 9f, 12.5f),
            surfaceContainerHigh = hslColor(h, 9f, 16.5f),
            surfaceContainerHighest = hslColor(h, 9f, 21f),
            onSurface = hslColor(h, 12f, 94f),
            onSurfaceVariant = hslColor(h, 8f, 70f),
            outline = hslColor(h, 9f, 42f),
            outlineVariant = hslColor(h, 10f, 24f),
            error = hslColor(354f, 88f, 74f),
            onError = hslColor(354f, 74f, 14f),
            errorContainer = hslColor(354f, 52f, 25f),
            onErrorContainer = hslColor(354f, 96f, 92f),
            inverseSurface = hslColor(h, 10f, 91f),
            inverseOnSurface = hslColor(h, 12f, 12f),
            inversePrimary = hslColor(h, chroma.coerceAtMost(82f), solvePerceptualLightness(h, chroma.coerceAtMost(82f), 0.15f))
        )
    }

    val extended = if (!isDark) {
        VaultExtendedColors(
            isDark = false,
            success = hslColor(154f, 74f, 32f),
            onSuccess = Color.White,
            successContainer = hslColor(154f, 70f, 90f),
            onSuccessContainer = hslColor(154f, 80f, 15f),
            warning = hslColor(35f, 88f, 38f),
            onWarning = Color.White,
            warningContainer = hslColor(40f, 94f, 90f),
            onWarningContainer = hslColor(35f, 86f, 17f),
            physicsBadgeBg = hslColor(212f, 92f, 92f),
            physicsBadgeFg = hslColor(215f, 76f, 30f),
            chemistryBadgeBg = hslColor(160f, 74f, 90f),
            chemistryBadgeFg = hslColor(162f, 78f, 24f),
            mathsBadgeBg = hslColor(274f, 88f, 93f),
            mathsBadgeFg = hslColor(274f, 68f, 32f),
            scrim = Color(0x3D171923),
            subtleRim = Color(0x140F172A)
        )
    } else {
        VaultExtendedColors(
            isDark = true,
            success = hslColor(154f, 62f, 62f),
            onSuccess = hslColor(154f, 80f, 10f),
            successContainer = hslColor(154f, 44f, 20f),
            onSuccessContainer = hslColor(154f, 86f, 90f),
            warning = hslColor(38f, 90f, 68f),
            onWarning = hslColor(38f, 82f, 12f),
            warningContainer = hslColor(38f, 52f, 22f),
            onWarningContainer = hslColor(38f, 94f, 91f),
            physicsBadgeBg = hslColor(212f, 72f, 56f).copy(alpha = 0.22f),
            physicsBadgeFg = hslColor(212f, 95f, 84f),
            chemistryBadgeBg = hslColor(162f, 68f, 44f).copy(alpha = 0.22f),
            chemistryBadgeFg = hslColor(162f, 85f, 78f),
            mathsBadgeBg = hslColor(276f, 72f, 60f).copy(alpha = 0.22f),
            mathsBadgeFg = hslColor(276f, 94f, 86f),
            scrim = Color(0x6B070910),
            subtleRim = Color(0x18FFFFFF)
        )
    }

    val m3Shapes = Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(28.dp)
    )

    val typography = Typography(
        headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.4).sp),
        titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = (-0.3).sp),
        titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = (-0.2).sp),
        bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 13.sp),
        labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 13.sp),
        labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp)
    )

    CompositionLocalProvider(LocalVaultColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = m3Shapes,
            typography = typography,
            content = content
        )
    }
}
