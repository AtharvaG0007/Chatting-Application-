package com.example.feature.avatar

import kotlin.math.abs
import kotlin.random.Random

/**
 * Compact, serializable recipe for a Snapchat-style customizable cartoon avatar.
 * Serialized format: "v1:<skin>,<hairStyle>,<hairColor>,<eyes>,<brows>,<mouth>,<glasses>,<hat>,<outfit>,<backdrop>"
 * Always stays under ~35 chars for zero-overhead Firestore storage inside profiles and typing states.
 */
data class SnapAvatarConfig(
    val skinIndex: Int = 2,
    val hairStyleIndex: Int = 0,
    val hairColorIndex: Int = 1,
    val eyesIndex: Int = 0,
    val browsIndex: Int = 0,
    val mouthIndex: Int = 0,
    val glassesIndex: Int = 0,
    val hatIndex: Int = 0,
    val outfitIndex: Int = 0,
    val backdropIndex: Int = 0
) {
    fun encode(): String = "v1:" + listOf(
        skinIndex.coerceIn(0, SKIN_TONES.lastIndex),
        hairStyleIndex.coerceIn(0, HAIR_STYLES.lastIndex),
        hairColorIndex.coerceIn(0, HAIR_COLORS.lastIndex),
        eyesIndex.coerceIn(0, EYE_STYLES.lastIndex),
        browsIndex.coerceIn(0, BROW_STYLES.lastIndex),
        mouthIndex.coerceIn(0, MOUTH_STYLES.lastIndex),
        glassesIndex.coerceIn(0, GLASSES_STYLES.lastIndex),
        hatIndex.coerceIn(0, HAT_STYLES.lastIndex),
        outfitIndex.coerceIn(0, OUTFIT_COLORS.lastIndex),
        backdropIndex.coerceIn(0, BACKDROP_PAIRS.lastIndex)
    ).joinToString(",")

    companion object {
        val SKIN_TONES = listOf(
            0xFFFCE0CA, // Porcelain
            0xFFF3C8A4, // Warm Light
            0xFFE2AD82, // Golden Sand
            0xFFC68A5C, // Honey Tan
            0xFFA36A42, // Caramel
            0xFF814E2F, // Bronze
            0xFF623821, // Espresso
            0xFF472716  // Deep Cocoa
        )

        val HAIR_STYLES = listOf(
            "Fade", "Curly Puff", "Side Wave", "Long Flow",
            "Bob", "Spiky", "Space Buns", "Buzz"
        )

        val HAIR_COLORS = listOf(
            0xFF141316, // Jet Black
            0xFF332119, // Dark Espresso
            0xFF6A3F25, // Chestnut
            0xFFC28E42, // Honey Blonde
            0xFF9E3A26, // Auburn
            0xFFD9D6E0, // Platinum
            0xFFF472B6, // Bubblegum
            0xFF38BDF8  // Sky Dye
        )

        val EYE_STYLES = listOf("Happy", "Sparkle", "Chill", "Wink", "Starry", "Focused")
        val BROW_STYLES = listOf("Soft", "Raised", "Sharp", "Playful")
        val MOUTH_STYLES = listOf("Smile", "Smirk", "Laugh", "Cool", "Oh!", "Cheeky")
        val GLASSES_STYLES = listOf("None", "Round", "Shades", "Hearts", "Visor")
        val HAT_STYLES = listOf("None", "Beanie", "Cap", "Bucket", "Crown", "Phones")

        val OUTFIT_COLORS = listOf(
            0xFF22D3EE, // Neon Cyan
            0xFFFF8A4C, // Sunset Orange
            0xFFA78BFA, // Violet Hoodie
            0xFF34D399, // Emerald Mint
            0xFFFB7185, // Rose Red
            0xFFFBBF24, // Gold Jacket
            0xFF60A5FA, // Sky Tee
            0xFF27272A  // Stealth Black
        )

        val BACKDROP_PAIRS = listOf(
            0xFF7C3AED to 0xFF22D3EE, // Cyber Violet
            0xFFFF6B5B to 0xFFFBBF24, // Sunset Pop
            0xFF10B981 to 0xFF0EA5E9, // Mint Wave
            0xFFEC4899 to 0xFF8B5CF6, // Neon Berry
            0xFF3B82F6 to 0xFF6366F1, // Indigo Sky
            0xFF7A5F53 to 0xFFFF8A4C, // Mocha Glow
            0xFFF59E0B to 0xFFEF4444, // Fireball
            0xFF18181B to 0xFF52525B  // Obsidian Mono
        )

        fun decode(encoded: String?, fallbackSeed: String = "nova"): SnapAvatarConfig {
            if (encoded.isNullOrBlank() || !encoded.startsWith("v1:")) {
                return fromSeed(fallbackSeed)
            }
            val parts = encoded.removePrefix("v1:").split(",")
            if (parts.size < 10) return fromSeed(fallbackSeed)
            return SnapAvatarConfig(
                skinIndex = (parts[0].toIntOrNull() ?: 2).coerceIn(0, SKIN_TONES.lastIndex),
                hairStyleIndex = (parts[1].toIntOrNull() ?: 0).coerceIn(0, HAIR_STYLES.lastIndex),
                hairColorIndex = (parts[2].toIntOrNull() ?: 1).coerceIn(0, HAIR_COLORS.lastIndex),
                eyesIndex = (parts[3].toIntOrNull() ?: 0).coerceIn(0, EYE_STYLES.lastIndex),
                browsIndex = (parts[4].toIntOrNull() ?: 0).coerceIn(0, BROW_STYLES.lastIndex),
                mouthIndex = (parts[5].toIntOrNull() ?: 0).coerceIn(0, MOUTH_STYLES.lastIndex),
                glassesIndex = (parts[6].toIntOrNull() ?: 0).coerceIn(0, GLASSES_STYLES.lastIndex),
                hatIndex = (parts[7].toIntOrNull() ?: 0).coerceIn(0, HAT_STYLES.lastIndex),
                outfitIndex = (parts[8].toIntOrNull() ?: 0).coerceIn(0, OUTFIT_COLORS.lastIndex),
                backdropIndex = (parts[9].toIntOrNull() ?: 0).coerceIn(0, BACKDROP_PAIRS.lastIndex)
            )
        }

        fun fromSeed(seed: String): SnapAvatarConfig {
            val h = abs(seed.ifBlank { "nova" }.hashCode())
            val rng = Random(h)
            return SnapAvatarConfig(
                skinIndex = rng.nextInt(SKIN_TONES.size),
                hairStyleIndex = rng.nextInt(HAIR_STYLES.size),
                hairColorIndex = rng.nextInt(HAIR_COLORS.size),
                eyesIndex = rng.nextInt(EYE_STYLES.size),
                browsIndex = rng.nextInt(BROW_STYLES.size),
                mouthIndex = rng.nextInt(MOUTH_STYLES.size),
                glassesIndex = if (rng.nextInt(3) == 0) rng.nextInt(1, GLASSES_STYLES.size) else 0,
                hatIndex = if (rng.nextInt(3) == 0) rng.nextInt(1, HAT_STYLES.size) else 0,
                outfitIndex = rng.nextInt(OUTFIT_COLORS.size),
                backdropIndex = rng.nextInt(BACKDROP_PAIRS.size)
            )
        }

        fun random(rng: Random = Random.Default): SnapAvatarConfig = SnapAvatarConfig(
            skinIndex = rng.nextInt(SKIN_TONES.size),
            hairStyleIndex = rng.nextInt(HAIR_STYLES.size),
            hairColorIndex = rng.nextInt(HAIR_COLORS.size),
            eyesIndex = rng.nextInt(EYE_STYLES.size),
            browsIndex = rng.nextInt(BROW_STYLES.size),
            mouthIndex = rng.nextInt(MOUTH_STYLES.size),
            glassesIndex = if (rng.nextBoolean()) rng.nextInt(GLASSES_STYLES.size) else 0,
            hatIndex = if (rng.nextBoolean()) rng.nextInt(HAT_STYLES.size) else 0,
            outfitIndex = rng.nextInt(OUTFIT_COLORS.size),
            backdropIndex = rng.nextInt(BACKDROP_PAIRS.size)
        )
    }
}
