package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Stockora Executive Corporate Palette: Crisp White, Platinum, Deep Navy, Sapphire Blue
val StockoraNavy = Color(0xFF0B1F3A)
val StockoraSapphire = Color(0xFF1D4ED8)
val StockoraCobalt = Color(0xFF2563EB)
val StockoraSkyAccent = Color(0xFF0284C7)
val StockoraTeal = Color(0xFF0D9488)
val StockoraEmerald = Color(0xFF059669)
val StockoraAmber = Color(0xFFD97706)
val StockoraCrimson = Color(0xFFDC2626)

// Light Surfaces (Pearl White & Platinum)
val StockoraLightBg = Color(0xFFF6F8FB)
val StockoraLightSurface = Color(0xFFFFFFFF)
val StockoraLightSurfaceVariant = Color(0xFFEAF0F7)
val StockoraLightOutline = Color(0xFFCBD5E1)
val StockoraLightOnSurface = Color(0xFF0F172A)
val StockoraLightOnSurfaceMuted = Color(0xFF475569)

// Dark Surfaces (Slate Executive Navy — polished, never harsh pitch black)
val StockoraDarkBg = Color(0xFF0A1220)
val StockoraDarkSurface = Color(0xFF111C2E)
val StockoraDarkSurfaceVariant = Color(0xFF1B2A42)
val StockoraDarkOutline = Color(0xFF334155)
val StockoraDarkOnSurface = Color(0xFFF1F5F9)
val StockoraDarkOnSurfaceMuted = Color(0xFF94A3B8)

val BrandPalettePresets = listOf(
    Triple("Stockora Sapphire", "#1D4ED8", "#0284C7"),
    Triple("Emerald Trade", "#047857", "#0D9488"),
    Triple("Royal Indigo", "#4338CA", "#6366F1"),
    Triple("Cobalt Slate", "#1E3A8A", "#0EA5E9"),
    Triple("Crimson Logistics", "#B91C1C", "#EA580C"),
    Triple("Amber Industrial", "#B45309", "#D97706")
)

fun parseHexColorOrDefault(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    val cleaned = hex.trim().removePrefix("#")
    return try {
        when (cleaned.length) {
            6 -> Color(("FF$cleaned").toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
