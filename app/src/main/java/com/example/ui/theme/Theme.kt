package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

val StockoraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StockoraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    brandPrimaryHex: String? = null,
    brandSecondaryHex: String? = null,
    brandAccentHex: String? = null,
    content: @Composable () -> Unit
) {
    val primary = parseHexColorOrDefault(brandPrimaryHex, StockoraSapphire)
    val secondary = parseHexColorOrDefault(brandSecondaryHex, StockoraNavy)
    val accent = parseHexColorOrDefault(brandAccentHex, StockoraSkyAccent)

    val onPrimaryColor = if (primary.luminance() > 0.55f) StockoraNavy else Color.White
    val onAccentColor = if (accent.luminance() > 0.55f) StockoraNavy else Color.White

    val colorScheme = if (darkTheme) {
        val liftedPrimary = if (primary.luminance() < 0.25f) Color(0xFF60A5FA) else primary
        darkColorScheme(
            primary = liftedPrimary,
            onPrimary = if (liftedPrimary.luminance() > 0.55f) StockoraNavy else Color.White,
            primaryContainer = liftedPrimary.copy(alpha = 0.22f),
            onPrimaryContainer = Color(0xFFDBEAFE),
            secondary = accent,
            onSecondary = onAccentColor,
            secondaryContainer = accent.copy(alpha = 0.20f),
            onSecondaryContainer = Color(0xFFE0F2FE),
            tertiary = StockoraTeal,
            onTertiary = Color.White,
            background = StockoraDarkBg,
            onBackground = StockoraDarkOnSurface,
            surface = StockoraDarkSurface,
            onSurface = StockoraDarkOnSurface,
            surfaceVariant = StockoraDarkSurfaceVariant,
            onSurfaceVariant = StockoraDarkOnSurfaceMuted,
            outline = StockoraDarkOutline,
            outlineVariant = StockoraDarkOutline.copy(alpha = 0.5f),
            error = Color(0xFFF87171),
            onError = Color(0xFF450A0A)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimaryColor,
            primaryContainer = primary.copy(alpha = 0.12f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = StockoraLightSurfaceVariant,
            onSecondaryContainer = StockoraNavy,
            tertiary = accent,
            onTertiary = onAccentColor,
            background = StockoraLightBg,
            onBackground = StockoraLightOnSurface,
            surface = StockoraLightSurface,
            onSurface = StockoraLightOnSurface,
            surfaceVariant = StockoraLightSurfaceVariant,
            onSurfaceVariant = StockoraLightOnSurfaceMuted,
            outline = StockoraLightOutline,
            outlineVariant = StockoraLightOutline.copy(alpha = 0.6f),
            error = StockoraCrimson,
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StockoraTypography,
        shapes = StockoraShapes,
        content = content
    )
}
