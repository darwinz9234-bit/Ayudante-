package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val LoraFontFamily = FontFamily(
    Font(R.font.lora, FontWeight.Normal),
    Font(R.font.lora, FontWeight.SemiBold),
    Font(R.font.lora, FontWeight.Bold)
)

val AtkinsonFontFamily = FontFamily(
    Font(R.font.atkinson_hyperlegible, FontWeight.Normal),
    Font(R.font.atkinson_hyperlegible, FontWeight.Bold)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

fun buildVozLibroTypography(
    textScale: Float = 1.0f,
    hdVisionEnabled: Boolean = true
): Typography {
    val scale = textScale.coerceIn(1.0f, 1.8f)
    val featureSettings = if (hdVisionEnabled) "kern, liga" else null
    val readingTracking = if (hdVisionEnabled) 0.35.sp else 0.25.sp
    val readingLineBoost = if (hdVisionEnabled) 1.5f else 0f

    return Typography(
        displaySmall = TextStyle(
            fontFamily = LoraFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (30f * scale).sp,
            lineHeight = (38f * scale).sp,
            fontFeatureSettings = featureSettings
        ),
        headlineMedium = TextStyle(
            fontFamily = LoraFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (24f * scale).sp,
            lineHeight = (32f * scale).sp,
            fontFeatureSettings = featureSettings
        ),
        headlineSmall = TextStyle(
            fontFamily = LoraFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * scale).sp,
            lineHeight = (28f * scale).sp,
            fontFeatureSettings = featureSettings
        ),
        titleLarge = TextStyle(
            fontFamily = LoraFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * scale).sp,
            lineHeight = (27f * scale).sp,
            fontFeatureSettings = featureSettings
        ),
        titleMedium = TextStyle(
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (16f * scale).sp,
            lineHeight = (22f * scale).sp,
            fontFeatureSettings = featureSettings
        ),
        titleSmall = TextStyle(
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (14f * scale).sp,
            lineHeight = (20f * scale).sp,
            fontFeatureSettings = featureSettings
        ),
        bodyLarge = TextStyle(
            fontFamily = AtkinsonFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (17f * scale).sp,
            lineHeight = ((26f + readingLineBoost) * scale).sp,
            letterSpacing = readingTracking,
            fontFeatureSettings = featureSettings
        ),
        bodyMedium = TextStyle(
            fontFamily = AtkinsonFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (15f * scale).sp,
            lineHeight = ((22f + readingLineBoost * 0.7f) * scale).sp,
            letterSpacing = if (hdVisionEnabled) 0.22.sp else 0.15.sp,
            fontFeatureSettings = featureSettings
        ),
        bodySmall = TextStyle(
            fontFamily = AtkinsonFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (13f * scale).sp,
            lineHeight = (19f * scale).sp,
            fontFeatureSettings = featureSettings
        ),
        labelLarge = TextStyle(
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (14f * scale).sp,
            lineHeight = (20f * scale).sp,
            letterSpacing = if (hdVisionEnabled) 0.15.sp else 0.sp,
            fontFeatureSettings = featureSettings
        ),
        labelMedium = TextStyle(
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (12f * scale).sp,
            lineHeight = (16f * scale).sp,
            fontFeatureSettings = featureSettings
        ),
        labelSmall = TextStyle(
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * scale).sp,
            lineHeight = (14f * scale).sp,
            fontFeatureSettings = featureSettings
        )
    )
}
