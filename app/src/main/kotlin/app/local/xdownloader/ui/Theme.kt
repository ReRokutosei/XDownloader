package app.local.xdownloader.ui

import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * Fixed high-contrast monochrome palette for XDownloader.
 *
 * Miuix's Monet mapping (`MonetMapping.monetColors`) samples `primary` at HCT tone 42/78
 * even for `ThemePaletteStyle.Monochrome`, which renders all primary buttons as mid-gray
 * (`#646464`) instead of crisp black/white. Locking the grayscale tokens explicitly gives
 * crisp black primary actions in light mode, bright high-contrast actions in dark mode,
 * and clear elevation separation across surfaces, cards, and dialogs while keeping Miuix's
 * semantic error colors intact.
 */
fun monochromeColors(isDark: Boolean): Colors {
    val base = if (isDark) darkColorScheme() else lightColorScheme()

    val surface = if (isDark) Color(0xFF09090B) else Color(0xFFF4F4F5)
    val surfaceVariant = if (isDark) Color(0xFF141417) else Color(0xFFE4E4E7)
    val surfaceContainer = if (isDark) Color(0xFF18181B) else Color(0xFFFFFFFF)
    val surfaceContainerHigh = if (isDark) Color(0xFF242428) else Color(0xFFF0F0F2)
    val surfaceContainerHighest = if (isDark) Color(0xFF2E2E33) else Color(0xFFE4E4E7)

    val onSurface = if (isDark) Color(0xFFF4F4F5) else Color(0xFF18181B)
    val onSurfaceVariant = if (isDark) Color(0xFFA1A1AA) else Color(0xFF52525B)
    val disabledForeground = if (isDark) Color(0xFF52525B) else Color(0xFFA1A1AA)

    val primary = if (isDark) Color(0xFFE4E4E7) else Color(0xFF18181B)
    val onPrimary = if (isDark) Color(0xFF141416) else Color(0xFFFFFFFF)
    val primaryVariant = if (isDark) Color(0xFFD4D4D8) else Color(0xFF27272A)
    val primaryContainer = if (isDark) Color(0xFF3F3F46) else Color(0xFF18181B)
    val onPrimaryContainer = if (isDark) Color(0xFFF4F4F5) else Color(0xFFFFFFFF)

    val secondary = if (isDark) Color(0xFF27272A) else Color(0xFFE4E4E7)
    val onSecondary = if (isDark) Color(0xFFD4D4D8) else Color(0xFF3F3F46)
    val secondaryVariant = if (isDark) Color(0xFF27272A) else Color(0xFFF0F0F2)
    val secondaryContainer = if (isDark) Color(0xFF27272A) else Color(0xFFE4E4E7)
    val onSecondaryContainer = if (isDark) Color(0xFFE4E4E7) else Color(0xFF18181B)
    val secondaryContainerVariant = if (isDark) Color(0xFF3F3F46) else Color(0xFFD4D4D8)
    val onSecondaryContainerVariant = if (isDark) Color(0xFFF4F4F5) else Color(0xFF18181B)

    val disabledPrimary = opaqueCompositeOver(primary.copy(alpha = 0.38f), surface)
    val disabledOnPrimary = opaqueCompositeOver(onPrimary.copy(alpha = 0.38f), disabledPrimary)
    val disabledOnPrimaryButton = opaqueCompositeOver(onPrimary.copy(alpha = 0.60f), disabledPrimary)
    val disabledSecondary = if (isDark) Color(0xFF1E1E22) else Color(0xFFEAEAEF)
    val disabledSecondaryVariant = if (isDark) Color(0xFF1F1F23) else Color(0xFFF4F4F6)
    val sliderBackground = opaqueCompositeOver(primary.copy(alpha = 0.20f), surface)

    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryVariant = primaryVariant,
        onPrimaryVariant = onPrimary,
        disabledPrimary = disabledPrimary,
        disabledOnPrimary = disabledOnPrimary,
        disabledPrimaryButton = disabledPrimary,
        disabledOnPrimaryButton = disabledOnPrimaryButton,
        disabledPrimarySlider = disabledPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryVariant = secondaryVariant,
        onSecondaryVariant = onSurface,
        disabledSecondary = disabledSecondary,
        disabledOnSecondary = disabledForeground,
        disabledSecondaryVariant = disabledSecondaryVariant,
        disabledOnSecondaryVariant = disabledForeground,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        secondaryContainerVariant = secondaryContainerVariant,
        onSecondaryContainerVariant = onSecondaryContainerVariant,
        tertiaryContainer = secondaryContainer,
        onTertiaryContainer = onSecondaryContainer,
        tertiaryContainerVariant = secondaryContainerVariant,
        background = surfaceContainer,
        onBackground = onSurface,
        onBackgroundVariant = primary,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceSecondary = onSurface.copy(alpha = 0.80f),
        onSurfaceVariantSummary = onSurface.copy(alpha = 0.62f),
        onSurfaceVariantActions = onSurface.copy(alpha = 0.48f),
        disabledOnSurface = disabledForeground,
        surfaceContainer = surfaceContainer,
        onSurfaceContainer = onSurface,
        onSurfaceContainerVariant = onSurfaceVariant,
        surfaceContainerHigh = surfaceContainerHigh,
        onSurfaceContainerHigh = onSurfaceVariant,
        surfaceContainerHighest = surfaceContainerHighest,
        onSurfaceContainerHighest = onSurface,
        outline = if (isDark) Color(0xFF3F3F46) else Color(0xFFD4D4D8),
        dividerLine = if (isDark) Color(0xFF27272A) else Color(0xFFE4E4E7),
        windowDimming = Color.Black.copy(alpha = if (isDark) 0.60f else 0.30f),
        sliderKeyPoint = primary,
        sliderKeyPointForeground = onSurfaceVariant,
        sliderBackground = sliderBackground,
    )
}

private fun opaqueCompositeOver(fg: Color, bg: Color): Color {
    val fa = fg.alpha
    val ba = bg.alpha
    val outA = fa + ba * (1f - fa)
    if (outA == 0f) return Color.Black
    val r = (fg.red * fa + bg.red * ba * (1f - fa)) / outA
    val g = (fg.green * fa + bg.green * ba * (1f - fa)) / outA
    val b = (fg.blue * fa + bg.blue * ba * (1f - fa)) / outA
    return Color(r, g, b, 1f)
}
