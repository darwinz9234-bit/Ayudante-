package com.example.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

private val VozLibroDarkColors = darkColorScheme(
    primary = AmberGold,
    onPrimary = ObsidianBg,
    primaryContainer = WarmAmberContainer,
    onPrimaryContainer = SoftCreamGold,
    secondary = TerracottaCoral,
    onSecondary = ObsidianBg,
    secondaryContainer = DeepTerracotta,
    onSecondaryContainer = SoftPeach,
    tertiary = SageGreen,
    onTertiary = ObsidianBg,
    tertiaryContainer = DeepSage,
    onTertiaryContainer = MintCream,
    background = ObsidianBg,
    onBackground = WarmParchment,
    surface = EspressoSurface,
    onSurface = WarmParchment,
    surfaceVariant = EspressoElevated,
    onSurfaceVariant = MutedStone,
    outline = SubtleOutlineDark,
    error = Color(0xFFFF8A80),
    onError = ObsidianBg
)

private val VozLibroLightColors = lightColorScheme(
    primary = BurntAmber,
    onPrimary = PureWhite,
    primaryContainer = WarmSandContainer,
    onPrimaryContainer = DeepInk,
    secondary = ForestTeal,
    onSecondary = PureWhite,
    secondaryContainer = SoftMintContainer,
    onSecondaryContainer = DeepInk,
    tertiary = TerracottaCoral,
    onTertiary = PureWhite,
    background = CreamPaperBg,
    onBackground = DeepInk,
    surface = IvoryCardSurface,
    onSurface = DeepInk,
    surfaceVariant = WarmBeigeVariant,
    onSurfaceVariant = Color(0xFF544A3F),
    outline = SubtleOutlineLight,
    error = Color(0xFFB3261E),
    onError = PureWhite
)

private val VozLibroHighContrastColors = darkColorScheme(
    primary = LuminousGold,
    onPrimary = PureBlack,
    primaryContainer = LuminousGold,
    onPrimaryContainer = PureBlack,
    secondary = ElectricCyan,
    onSecondary = PureBlack,
    secondaryContainer = HighContrastSurfaceVariant,
    onSecondaryContainer = ElectricCyan,
    tertiary = BrightLime,
    onTertiary = PureBlack,
    tertiaryContainer = HighContrastSurfaceVariant,
    onTertiaryContainer = BrightLime,
    background = PureBlack,
    onBackground = PureWhite,
    surface = HighContrastCard,
    onSurface = PureWhite,
    surfaceVariant = HighContrastSurfaceVariant,
    onSurfaceVariant = PureWhite,
    outline = LuminousGold,
    error = HighContrastError,
    onError = PureBlack
)

val LocalThemeMode = staticCompositionLocalOf { ThemeMode.DARK }
val LocalTextScale = staticCompositionLocalOf { 1.0f }
val LocalDisplayComfort = staticCompositionLocalOf { DisplayComfortState() }

@Composable
fun VozLibroTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    textScale: Float = 1.0f,
    displayComfort: DisplayComfortState = DisplayComfortState(),
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        ThemeMode.DARK -> VozLibroDarkColors
        ThemeMode.LIGHT -> VozLibroLightColors
        ThemeMode.HIGH_CONTRAST -> VozLibroHighContrastColors
    }
    val typography = buildVozLibroTypography(
        textScale = textScale,
        hdVisionEnabled = displayComfort.hdVisionEnabled
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val useLightBars = themeMode == ThemeMode.LIGHT
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = useLightBars
                controller.isAppearanceLightNavigationBars = useLightBars
            }
        }
    }

    val warmTint by animateColorAsState(
        targetValue = EyeCareWarmAmberTint.copy(
            alpha = DisplayComfortHelper.warmFilterAlpha(
                enabled = displayComfort.eyeCareFilterEnabled,
                warmthLevel = displayComfort.warmthLevel
            )
        ),
        animationSpec = tween(durationMillis = 240),
        label = "eye_care_warm_tint"
    )
    val glareTint by animateColorAsState(
        targetValue = EyeCareSoftDarkOverlay.copy(
            alpha = DisplayComfortHelper.antiGlareAlpha(
                enabled = displayComfort.eyeCareFilterEnabled,
                antiGlareLevel = displayComfort.antiGlareLevel
            )
        ),
        animationSpec = tween(durationMillis = 240),
        label = "eye_care_anti_glare"
    )

    CompositionLocalProvider(
        LocalThemeMode provides themeMode,
        LocalTextScale provides textScale,
        LocalDisplayComfort provides displayComfort
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
                if (warmTint.alpha > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(warmTint)
                    )
                }
                if (glareTint.alpha > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(glareTint)
                    )
                }
            }
        }
    }
}
