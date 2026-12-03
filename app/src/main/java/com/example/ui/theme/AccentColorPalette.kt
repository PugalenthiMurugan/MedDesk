package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

data class AccentSwatch(
    val name: String,
    val argb: Long
)

data class DerivedAccentTokens(
    val primaryArgb: Long,
    val onPrimaryArgb: Long,
    val primaryContainerArgb: Long,
    val onPrimaryContainerArgb: Long,
    val secondaryArgb: Long,
    val onSecondaryArgb: Long,
    val secondaryContainerArgb: Long,
    val onSecondaryContainerArgb: Long,
    val topBarArgb: Long,
    val onTopBarArgb: Long
)

object AccentColorPalette {
    val swatches: List<AccentSwatch> = listOf(
        AccentSwatch("Teal", 0xFF0F766EL),
        AccentSwatch("Indigo", 0xFF4F46E5L),
        AccentSwatch("Royal Blue", 0xFF1D4ED8L),
        AccentSwatch("Emerald", 0xFF059669L),
        AccentSwatch("Rose", 0xFFE11D48L),
        AccentSwatch("Amber", 0xFFD97706L),
        AccentSwatch("Purple", 0xFF7C3AEDL),
        AccentSwatch("Slate", 0xFF475569L)
    )

    fun parseHexColorArgb(rawInput: String): Long? {
        val cleaned = rawInput.trim().removePrefix("#").uppercase()
        if (cleaned.length != 6 && cleaned.length != 8) return null
        val parsed = cleaned.toLongOrNull(16) ?: return null
        return if (cleaned.length == 6) {
            0xFF000000L or parsed
        } else {
            0xFF000000L or (parsed and 0x00FFFFFFL)
        }
    }

    fun formatHexRgb(argb: Long): String {
        val rgb = argb and 0x00FFFFFFL
        return String.format("#%06X", rgb)
    }

    fun deriveTokens(seedArgb: Long, isDark: Boolean): DerivedAccentTokens {
        val opaqueSeed = seedArgb or 0xFF000000L
        return if (isDark) {
            val primary = lighten(opaqueSeed, 0.56f)
            val onPrimary = contrastForeground(primary)
            val primaryContainer = darken(opaqueSeed, 0.42f)
            val onPrimaryContainer = lighten(opaqueSeed, 0.84f)
            val secondary = lighten(opaqueSeed, 0.68f)
            val onSecondary = contrastForeground(secondary)
            val secondaryContainer = blend(darken(opaqueSeed, 0.52f), 0xFF1E293BL, 0.35f)
            val onSecondaryContainer = lighten(opaqueSeed, 0.88f)
            val topBar = darken(opaqueSeed, 0.32f)
            val onTopBar = contrastForeground(topBar)
            DerivedAccentTokens(
                primaryArgb = primary,
                onPrimaryArgb = onPrimary,
                primaryContainerArgb = primaryContainer,
                onPrimaryContainerArgb = onPrimaryContainer,
                secondaryArgb = secondary,
                onSecondaryArgb = onSecondary,
                secondaryContainerArgb = secondaryContainer,
                onSecondaryContainerArgb = onSecondaryContainer,
                topBarArgb = topBar,
                onTopBarArgb = onTopBar
            )
        } else {
            val primary = opaqueSeed
            val onPrimary = contrastForeground(primary)
            val primaryContainer = lighten(opaqueSeed, 0.84f)
            val onPrimaryContainer = darken(opaqueSeed, 0.58f)
            val secondary = darken(opaqueSeed, 0.14f)
            val onSecondary = contrastForeground(secondary)
            val secondaryContainer = lighten(opaqueSeed, 0.88f)
            val onSecondaryContainer = darken(opaqueSeed, 0.64f)
            val topBar = opaqueSeed
            val onTopBar = contrastForeground(topBar)
            DerivedAccentTokens(
                primaryArgb = primary,
                onPrimaryArgb = onPrimary,
                primaryContainerArgb = primaryContainer,
                onPrimaryContainerArgb = onPrimaryContainer,
                secondaryArgb = secondary,
                onSecondaryArgb = onSecondary,
                secondaryContainerArgb = secondaryContainer,
                onSecondaryContainerArgb = onSecondaryContainer,
                topBarArgb = topBar,
                onTopBarArgb = onTopBar
            )
        }
    }

    fun contrastForeground(backgroundArgb: Long): Long {
        val lumBg = relativeLuminance(backgroundArgb)
        val whiteContrast = (1.0 + 0.05) / (lumBg + 0.05)
        val darkArgb = 0xFF0F172AL
        val lumDark = relativeLuminance(darkArgb)
        val darkContrast = (lumBg + 0.05) / (lumDark + 0.05)
        return if (whiteContrast >= darkContrast) 0xFFFFFFFFL else darkArgb
    }

    fun relativeLuminance(argb: Long): Double {
        fun linearize(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
    }

    fun blend(colorA: Long, colorB: Long, ratioB: Float): Long {
        val t = ratioB.coerceIn(0f, 1f)
        val inv = 1f - t
        val rA = ((colorA shr 16) and 0xFF).toInt()
        val gA = ((colorA shr 8) and 0xFF).toInt()
        val bA = (colorA and 0xFF).toInt()
        val rB = ((colorB shr 16) and 0xFF).toInt()
        val gB = ((colorB shr 8) and 0xFF).toInt()
        val bB = (colorB and 0xFF).toInt()
        val r = (rA * inv + rB * t).toInt().coerceIn(0, 255)
        val g = (gA * inv + gB * t).toInt().coerceIn(0, 255)
        val b = (bA * inv + bB * t).toInt().coerceIn(0, 255)
        return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    private fun lighten(argb: Long, factor: Float): Long = blend(argb, 0xFFFFFFFFL, factor)

    private fun darken(argb: Long, factor: Float): Long = blend(argb, 0xFF000000L, factor)

    fun colorFromArgb(argb: Long): Color = Color(argb.toInt())
}
