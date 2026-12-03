package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemePreference
import com.example.data.model.Workspace
import com.example.data.preferences.AppearanceConfig

@Immutable
data class HospSemanticColors(
    val urgentFg: Color,
    val urgentBg: Color,
    val highFg: Color,
    val highBg: Color,
    val normalFg: Color,
    val normalBg: Color,
    val doneFg: Color,
    val doneBg: Color,
    val overdueBg: Color,
    val overdueBorder: Color,
    val whatsappGreen: Color,
    val topBarColor: Color,
    val onTopBarColor: Color,
    val hospitalAccent: Color,
    val hospitalBg: Color,
    val personalAccent: Color,
    val personalBg: Color
)

private val DefaultLightSemanticColors = HospSemanticColors(
    urgentFg = UrgentRedLight,
    urgentBg = UrgentRedBgLight,
    highFg = HighAmberLight,
    highBg = HighAmberBgLight,
    normalFg = NormalTealLight,
    normalBg = NormalTealBgLight,
    doneFg = DoneGreenLight,
    doneBg = DoneGreenBgLight,
    overdueBg = OverdueTintLight,
    overdueBorder = OverdueBorderLight,
    whatsappGreen = Color(0xFF15803D),
    topBarColor = HospitalTealLight,
    onTopBarColor = OnHospitalTealLight,
    hospitalAccent = HospitalTealLight,
    hospitalBg = HospitalTealContainerLight,
    personalAccent = PersonalIndigoLight,
    personalBg = PersonalIndigoContainerLight
)

val LocalHospColors = staticCompositionLocalOf { DefaultLightSemanticColors }

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun HospAdminTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    workspace: Workspace = Workspace.HOSPITAL,
    hospitalAccentArgb: Long = AppearanceConfig.DEFAULT_HOSPITAL_ACCENT_ARGB,
    personalAccentArgb: Long = AppearanceConfig.DEFAULT_PERSONAL_ACCENT_ARGB,
    useDynamicWallpaperColors: Boolean = false,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val activeSeedArgb = if (workspace == Workspace.PERSONAL) {
        personalAccentArgb
    } else {
        hospitalAccentArgb
    }

    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useWallpaperDynamic = useDynamicWallpaperColors && supportsDynamicColor

    val colorScheme = remember(
        useDark,
        workspace,
        activeSeedArgb,
        useWallpaperDynamic,
        context
    ) {
        if (useWallpaperDynamic) {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            val tokens = AccentColorPalette.deriveTokens(activeSeedArgb, useDark)
            val primary = AccentColorPalette.colorFromArgb(tokens.primaryArgb)
            val onPrimary = AccentColorPalette.colorFromArgb(tokens.onPrimaryArgb)
            val primaryContainer = AccentColorPalette.colorFromArgb(tokens.primaryContainerArgb)
            val onPrimaryContainer = AccentColorPalette.colorFromArgb(tokens.onPrimaryContainerArgb)
            val secondary = AccentColorPalette.colorFromArgb(tokens.secondaryArgb)
            val onSecondary = AccentColorPalette.colorFromArgb(tokens.onSecondaryArgb)
            val secondaryContainer = AccentColorPalette.colorFromArgb(tokens.secondaryContainerArgb)
            val onSecondaryContainer = AccentColorPalette.colorFromArgb(tokens.onSecondaryContainerArgb)

            if (useDark) {
                darkColorScheme(
                    primary = primary,
                    onPrimary = onPrimary,
                    primaryContainer = primaryContainer,
                    onPrimaryContainer = onPrimaryContainer,
                    secondary = secondary,
                    onSecondary = onSecondary,
                    secondaryContainer = secondaryContainer,
                    onSecondaryContainer = onSecondaryContainer,
                    tertiary = MedicalBlueDark,
                    onTertiary = OnMedicalBlueDark,
                    tertiaryContainer = MedicalBlueContainerDark,
                    onTertiaryContainer = OnMedicalBlueContainerDark,
                    background = BackgroundDark,
                    onBackground = OnBackgroundDark,
                    surface = SurfaceDark,
                    onSurface = OnSurfaceDark,
                    surfaceVariant = SurfaceVariantDark,
                    onSurfaceVariant = OnSurfaceVariantDark,
                    outline = OutlineDark,
                    outlineVariant = OutlineVariantDark,
                    error = UrgentRedDark,
                    errorContainer = UrgentRedBgDark
                )
            } else {
                val bgTint = if (workspace == Workspace.PERSONAL) {
                    AccentColorPalette.colorFromArgb(
                        AccentColorPalette.blend(0xFFF6F6FCL, activeSeedArgb, 0.03f)
                    )
                } else {
                    BackgroundLight
                }
                lightColorScheme(
                    primary = primary,
                    onPrimary = onPrimary,
                    primaryContainer = primaryContainer,
                    onPrimaryContainer = onPrimaryContainer,
                    secondary = secondary,
                    onSecondary = onSecondary,
                    secondaryContainer = secondaryContainer,
                    onSecondaryContainer = onSecondaryContainer,
                    tertiary = MedicalBlueLight,
                    onTertiary = OnMedicalBlueLight,
                    tertiaryContainer = MedicalBlueContainerLight,
                    onTertiaryContainer = OnMedicalBlueContainerLight,
                    background = bgTint,
                    onBackground = OnBackgroundLight,
                    surface = SurfaceLight,
                    onSurface = OnSurfaceLight,
                    surfaceVariant = SurfaceVariantLight,
                    onSurfaceVariant = OnSurfaceVariantLight,
                    outline = OutlineLight,
                    outlineVariant = OutlineVariantLight,
                    error = UrgentRedLight,
                    errorContainer = UrgentRedBgLight
                )
            }
        }
    }

    val semanticColors = remember(
        useDark,
        workspace,
        hospitalAccentArgb,
        personalAccentArgb,
        useWallpaperDynamic,
        colorScheme
    ) {
        val hospTokens = AccentColorPalette.deriveTokens(hospitalAccentArgb, useDark)
        val persTokens = AccentColorPalette.deriveTokens(personalAccentArgb, useDark)
        val activeTopBar: Color
        val activeOnTopBar: Color
        if (useWallpaperDynamic) {
            val primaryInt = colorScheme.primary.toArgb().toLong() and 0xFFFFFFFFL
            val dynamicTopArgb = if (useDark) {
                AccentColorPalette.deriveTokens(primaryInt, isDark = true).topBarArgb
            } else {
                primaryInt
            }
            activeTopBar = AccentColorPalette.colorFromArgb(dynamicTopArgb)
            activeOnTopBar = AccentColorPalette.colorFromArgb(
                AccentColorPalette.contrastForeground(dynamicTopArgb)
            )
        } else {
            val activeTokens = if (workspace == Workspace.PERSONAL) persTokens else hospTokens
            activeTopBar = AccentColorPalette.colorFromArgb(activeTokens.topBarArgb)
            activeOnTopBar = AccentColorPalette.colorFromArgb(activeTokens.onTopBarArgb)
        }

        if (useDark) {
            HospSemanticColors(
                urgentFg = UrgentRedDark,
                urgentBg = UrgentRedBgDark,
                highFg = HighAmberDark,
                highBg = HighAmberBgDark,
                normalFg = AccentColorPalette.colorFromArgb(hospTokens.primaryArgb),
                normalBg = AccentColorPalette.colorFromArgb(hospTokens.primaryContainerArgb),
                doneFg = DoneGreenDark,
                doneBg = DoneGreenBgDark,
                overdueBg = OverdueTintDark,
                overdueBorder = OverdueBorderDark,
                whatsappGreen = Color(0xFF4ADE80),
                topBarColor = activeTopBar,
                onTopBarColor = activeOnTopBar,
                hospitalAccent = AccentColorPalette.colorFromArgb(hospTokens.primaryArgb),
                hospitalBg = AccentColorPalette.colorFromArgb(hospTokens.primaryContainerArgb),
                personalAccent = AccentColorPalette.colorFromArgb(persTokens.primaryArgb),
                personalBg = AccentColorPalette.colorFromArgb(persTokens.primaryContainerArgb)
            )
        } else {
            HospSemanticColors(
                urgentFg = UrgentRedLight,
                urgentBg = UrgentRedBgLight,
                highFg = HighAmberLight,
                highBg = HighAmberBgLight,
                normalFg = AccentColorPalette.colorFromArgb(hospTokens.primaryArgb),
                normalBg = AccentColorPalette.colorFromArgb(hospTokens.primaryContainerArgb),
                doneFg = DoneGreenLight,
                doneBg = DoneGreenBgLight,
                overdueBg = OverdueTintLight,
                overdueBorder = OverdueBorderLight,
                whatsappGreen = Color(0xFF15803D),
                topBarColor = activeTopBar,
                onTopBarColor = activeOnTopBar,
                hospitalAccent = AccentColorPalette.colorFromArgb(hospTokens.primaryArgb),
                hospitalBg = AccentColorPalette.colorFromArgb(hospTokens.primaryContainerArgb),
                personalAccent = AccentColorPalette.colorFromArgb(persTokens.primaryArgb),
                personalBg = AccentColorPalette.colorFromArgb(persTokens.primaryContainerArgb)
            )
        }
    }

    val currentDensity = LocalDensity.current
    val scaledDensity = remember(currentDensity, fontScale) {
        Density(
            density = currentDensity.density,
            fontScale = currentDensity.fontScale * fontScale.coerceIn(0.85f, 1.4f)
        )
    }

    CompositionLocalProvider(
        LocalHospColors provides semanticColors,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
