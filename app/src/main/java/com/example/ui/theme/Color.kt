package com.example.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.R

// Base background vertical gradient stops (Default Dark Mocha)
val MochaBase0 = Color(0xFF7A5F53)
val MochaBase32 = Color(0xFF3B2A24)
val MochaBase68 = Color(0xFF150E0C)
val MochaBase100 = Color(0xFF070505)

// Chats background vertical gradient stops
val MochaChats0 = Color(0xFF5A4036)
val MochaChats40 = Color(0xFF1C1210)
val MochaChats100 = Color(0xFF0A0707)

// Profile background vertical gradient stops
val MochaProfile0 = Color(0xFF6B5043)
val MochaProfile38 = Color(0xFF1C1210)
val MochaProfile70 = Color(0xFF000000)

// Surfaces & Cards
val GlassFill = Color(0x14FFFFFF) // white 8%
val GlassFillElevated = Color(0x1FFFFFFF) // white 12%
val GlassFillSelected = Color(0x2EFFFFFF) // white 18%
val GlassBorder = Color(0x1AFFFFFF) // white 10%
val GlassBorderStrong = Color(0x29FFFFFF) // white 16%
val BlackCardBg = Color(0xFF0C0B0B)
val NavBarBg = Color(0xEB120E0D)

// Message Bubbles (Default Dark Mocha)
val ReceivedBubbleBg = Color(0xB334241F)
val ReceivedBubbleBorder = Color(0x14FFFFFF)
val SentBubbleBg = Color(0xFF080605)

// Typography & Accents
val TextCreamPrimary = Color(0xFFF4EBE5)
val TextCreamSecondary = Color(0xFFC2ADA1)
val TextCreamMuted = Color(0xFFB7A296)
val TextSenderName = Color(0xFFD9C3B6)
val AccentPeachLink = Color(0xFFFFB98F)
val AccentWarmOrange = Color(0xFFFF8A4C)
val UnreadCrimson = Color(0xFFE5372F)
val PrimaryButtonOnText = Color(0xFF150E0C)
val DestructiveRed = Color(0xFFFF6B63)
val SuccessSage = Color(0xFF7FA682)

// Avatar & Media Preset Gradients
val AvatarGradients: Map<String, List<Color>> = mapOf(
    "caramel" to listOf(Color(0xFFC48F65), Color(0xFF7B4F35)),
    "olive" to listOf(Color(0xFF978B6E), Color(0xFF4E4635)),
    "slate" to listOf(Color(0xFF6B7894), Color(0xFF333A4B)),
    "sage" to listOf(Color(0xFF6B8A72), Color(0xFF334739)),
    "terracotta" to listOf(Color(0xFFAD5C43), Color(0xFF5A2C1F)),
    "teal" to listOf(Color(0xFF0D7A67), Color(0xFF074238)),
    "amber" to listOf(Color(0xFFD69A64), Color(0xFF7A4B2A)),
    "plum" to listOf(Color(0xFF8C6278), Color(0xFF442B39))
)

// Gradient Wallpaper Presets
val WallpaperPresets: Map<String, List<Color>> = mapOf(
    "mocha_dusk" to listOf(Color(0xFF6E4E40), Color(0xFF2A1B16), Color(0xFF0B0706)),
    "roasted_cedar" to listOf(Color(0xFF5E392C), Color(0xFF261510), Color(0xFF090605)),
    "emerald_canopy" to listOf(Color(0xFF144538), Color(0xFF0B221D), Color(0xFF050D0B)),
    "midnight_sapphire" to listOf(Color(0xFF1E3254), Color(0xFF0E1728), Color(0xFF060910)),
    "velvet_plum" to listOf(Color(0xFF4F243B), Color(0xFF22101B), Color(0xFF0A0508)),
    "amethyst_mist" to listOf(Color(0xFF3B285C), Color(0xFF19112A), Color(0xFF08050E)),
    "olive_velvet" to listOf(Color(0xFF3E4A3E), Color(0xFF1A211B), Color(0xFF080A08)),
    "pure_obsidian" to listOf(Color(0xFF1D1816), Color(0xFF0E0B0A), Color(0xFF050404))
)

// Solid Dark Wallpaper Color Swatches (WhatsApp-style solid chat backdrops)
val WallpaperSolidColors: List<Pair<String, String>> = listOf(
    "Espresso" to "#1C1310",
    "Forest" to "#10211B",
    "Deep Sea" to "#101B2B",
    "Burgundy" to "#26121A",
    "Twilight" to "#1A1429",
    "Slate" to "#181D24",
    "Bronze" to "#261B12",
    "Obsidian" to "#0B0B0C"
)

// Curated Bundled Picture Wallpapers (generated 9:16 portrait art)
data class PictureWallpaperItem(
    val key: String,
    val title: String,
    val subtitle: String,
    @DrawableRes val drawableRes: Int
)

val CuratedPictureWallpapers: List<PictureWallpaperItem> = listOf(
    PictureWallpaperItem(
        key = "mocha_silk",
        title = "Mocha Silk",
        subtitle = "Warm bronze ribbons",
        drawableRes = R.drawable.img_wallpaper_mocha_1797012587677
    ),
    PictureWallpaperItem(
        key = "botanical_dusk",
        title = "Botanical Dusk",
        subtitle = "Twilight monstera",
        drawableRes = R.drawable.img_wallpaper_botanical_1797012587136
    ),
    PictureWallpaperItem(
        key = "starry_dunes",
        title = "Starry Dunes",
        subtitle = "Crescent desert night",
        drawableRes = R.drawable.img_wallpaper_dunes_1797012586731
    ),
    PictureWallpaperItem(
        key = "aurora_peaks",
        title = "Aurora Peaks",
        subtitle = "Northern lights lake",
        drawableRes = R.drawable.img_wallpaper_aurora_1797012586576
    ),
    PictureWallpaperItem(
        key = "midnight_rain",
        title = "Midnight Rain",
        subtitle = "Cozy bokeh café",
        drawableRes = R.drawable.img_wallpaper_rain_1797012588936
    )
)

fun pictureWallpaperResFor(key: String): Int? =
    CuratedPictureWallpapers.firstOrNull { it.key == key }?.drawableRes

fun avatarBrushFor(key: String): Brush {
    val stops = AvatarGradients[key] ?: AvatarGradients.getValue("caramel")
    return Brush.linearGradient(colors = stops)
}

fun gradientKeyForSeed(seed: String): String {
    val keys = AvatarGradients.keys.toList()
    val idx = (seed.hashCode() and 0x7fffffff) % keys.size
    return keys[idx]
}
