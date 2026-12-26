package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppThemePreset(
    val key: String,
    val displayName: String,
    val subtitle: String,
    val previewPrimary: Color,
    val previewSecondary: Color,
    val baseGradient: List<Color>,
    val chatsGradient: List<Color>,
    val profileGradient: List<Color>,
    val sentBubble: Color,
    val receivedBubble: Color,
    val accentLink: Color,
    val accentVibrant: Color,
    val navBarBg: Color,
    val blackCard: Color
) {
    Mocha(
        key = "mocha",
        displayName = "Dark Mocha",
        subtitle = "Warm espresso & peach",
        previewPrimary = Color(0xFF7A5F53),
        previewSecondary = Color(0xFFFF8A4C),
        baseGradient = listOf(MochaBase0, MochaBase32, MochaBase68, MochaBase100),
        chatsGradient = listOf(MochaChats0, MochaChats40, MochaChats100),
        profileGradient = listOf(MochaProfile0, MochaProfile38, MochaProfile70, MochaProfile70),
        sentBubble = Color(0xFF0A0706),
        receivedBubble = Color(0xC234241F),
        accentLink = Color(0xFFFFB98F),
        accentVibrant = Color(0xFFFF8A4C),
        navBarBg = Color(0xEB120E0D),
        blackCard = Color(0xFF0C0B0B)
    ),
    Emerald(
        key = "emerald",
        displayName = "Emerald Noir",
        subtitle = "Deep forest & mint",
        previewPrimary = Color(0xFF14533F),
        previewSecondary = Color(0xFF34D399),
        baseGradient = listOf(Color(0xFF1D5444), Color(0xFF0F2C24), Color(0xFF081411), Color(0xFF040908)),
        chatsGradient = listOf(Color(0xFF143D31), Color(0xFF0B1C17), Color(0xFF050B09)),
        profileGradient = listOf(Color(0xFF1B4D3E), Color(0xFF0B1F19), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF0F3D2E),
        receivedBubble = Color(0xCC172A24),
        accentLink = Color(0xFF6EE7B7),
        accentVibrant = Color(0xFF34D399),
        navBarBg = Color(0xEB0A1411),
        blackCard = Color(0xFF0A110F)
    ),
    Sapphire(
        key = "sapphire",
        displayName = "Midnight Sapphire",
        subtitle = "Ocean navy & sky",
        previewPrimary = Color(0xFF203A63),
        previewSecondary = Color(0xFF60A5FA),
        baseGradient = listOf(Color(0xFF27426E), Color(0xFF13223B), Color(0xFF09101C), Color(0xFF04070D)),
        chatsGradient = listOf(Color(0xFF1A3154), Color(0xFF0D1729), Color(0xFF060A12)),
        profileGradient = listOf(Color(0xFF223C66), Color(0xFF0D182B), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF15325C),
        receivedBubble = Color(0xCC1B263B),
        accentLink = Color(0xFF93C5FD),
        accentVibrant = Color(0xFF60A5FA),
        navBarBg = Color(0xEB09101C),
        blackCard = Color(0xFF0A0F18)
    ),
    VelvetRose(
        key = "velvet_rose",
        displayName = "Velvet Rose",
        subtitle = "Burgundy & blush",
        previewPrimary = Color(0xFF63283D),
        previewSecondary = Color(0xFFFB7185),
        baseGradient = listOf(Color(0xFF6B2E43), Color(0xFF331520), Color(0xFF14080D), Color(0xFF080406)),
        chatsGradient = listOf(Color(0xFF4F2131), Color(0xFF1E0D13), Color(0xFF0A0507)),
        profileGradient = listOf(Color(0xFF5E273B), Color(0xFF1E0D14), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF471829),
        receivedBubble = Color(0xCC301B23),
        accentLink = Color(0xFFFDA4AF),
        accentVibrant = Color(0xFFFB7185),
        navBarBg = Color(0xEB150A0E),
        blackCard = Color(0xFF12090D)
    ),
    ObsidianGold(
        key = "obsidian_gold",
        displayName = "Obsidian Gold",
        subtitle = "Jet black & champagne",
        previewPrimary = Color(0xFF3A3122),
        previewSecondary = Color(0xFFFBBF24),
        baseGradient = listOf(Color(0xFF3E3422), Color(0xFF1E1911), Color(0xFF0E0C09), Color(0xFF050504)),
        chatsGradient = listOf(Color(0xFF2D261A), Color(0xFF12100C), Color(0xFF060605)),
        profileGradient = listOf(Color(0xFF382F20), Color(0xFF14110C), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF2B2212),
        receivedBubble = Color(0xCC211E1A),
        accentLink = Color(0xFFFDE68A),
        accentVibrant = Color(0xFFFBBF24),
        navBarBg = Color(0xEB11100E),
        blackCard = Color(0xFF0D0C0B)
    ),
    Amethyst(
        key = "amethyst",
        displayName = "Amethyst Dusk",
        subtitle = "Twilight violet & lilac",
        previewPrimary = Color(0xFF452B6B),
        previewSecondary = Color(0xFFA78BFA),
        baseGradient = listOf(Color(0xFF4D3175), Color(0xFF24163A), Color(0xFF0F091A), Color(0xFF06040B)),
        chatsGradient = listOf(Color(0xFF392359), Color(0xFF170F26), Color(0xFF08050E)),
        profileGradient = listOf(Color(0xFF442A69), Color(0xFF170E26), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF321E54),
        receivedBubble = Color(0xCC231B36),
        accentLink = Color(0xFFC4B5FD),
        accentVibrant = Color(0xFFA78BFA),
        navBarBg = Color(0xEB100A1B),
        blackCard = Color(0xFF0E0A16)
    ),
    CrimsonSunset(
        key = "crimson_sunset",
        displayName = "Crimson Sunset",
        subtitle = "Deep ember & coral",
        previewPrimary = Color(0xFF6B2323),
        previewSecondary = Color(0xFFFF6B5B),
        baseGradient = listOf(Color(0xFF752826), Color(0xFF381312), Color(0xFF170707), Color(0xFF090303)),
        chatsGradient = listOf(Color(0xFF541C1A), Color(0xFF210B0B), Color(0xFF0B0404)),
        profileGradient = listOf(Color(0xFF662220), Color(0xFF1F0A0A), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF4E1918),
        receivedBubble = Color(0xCC331818),
        accentLink = Color(0xFFFFA599),
        accentVibrant = Color(0xFFFF6B5B),
        navBarBg = Color(0xEB160808),
        blackCard = Color(0xFF120707)
    ),
    OceanTeal(
        key = "ocean_teal",
        displayName = "Ocean Teal",
        subtitle = "Deep lagoon & cyan",
        previewPrimary = Color(0xFF124D57),
        previewSecondary = Color(0xFF22D3EE),
        baseGradient = listOf(Color(0xFF165963), Color(0xFF0A2C33), Color(0xFF061519), Color(0xFF030A0C)),
        chatsGradient = listOf(Color(0xFF104047), Color(0xFF081F24), Color(0xFF040C0E)),
        profileGradient = listOf(Color(0xFF14525C), Color(0xFF082126), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF0E3D45),
        receivedBubble = Color(0xCC12282E),
        accentLink = Color(0xFF67E8F9),
        accentVibrant = Color(0xFF22D3EE),
        navBarBg = Color(0xEB071417),
        blackCard = Color(0xFF071114)
    ),
    MatchaForest(
        key = "matcha_forest",
        displayName = "Matcha Forest",
        subtitle = "Warm olive & sage",
        previewPrimary = Color(0xFF3A4A2E),
        previewSecondary = Color(0xFFA3E635),
        baseGradient = listOf(Color(0xFF425434), Color(0xFF202919), Color(0xFF0E120B), Color(0xFF060805)),
        chatsGradient = listOf(Color(0xFF303D26), Color(0xFF161C12), Color(0xFF080B06)),
        profileGradient = listOf(Color(0xFF3C4D2F), Color(0xFF161D11), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF27361C),
        receivedBubble = Color(0xCC21291B),
        accentLink = Color(0xFFBEF264),
        accentVibrant = Color(0xFFA3E635),
        navBarBg = Color(0xEB0D120A),
        blackCard = Color(0xFF0B0F08)
    ),
    ArcticFrost(
        key = "arctic_frost",
        displayName = "Arctic Frost",
        subtitle = "Glacier slate & ice",
        previewPrimary = Color(0xFF314452),
        previewSecondary = Color(0xFF7DD3FC),
        baseGradient = listOf(Color(0xFF384D5C), Color(0xFF1A252E), Color(0xFF0B1117), Color(0xFF05080B)),
        chatsGradient = listOf(Color(0xFF283945), Color(0xFF121B21), Color(0xFF070B0E)),
        profileGradient = listOf(Color(0xFF334754), Color(0xFF121C24), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF1E3647),
        receivedBubble = Color(0xCC1C262E),
        accentLink = Color(0xFFBAE6FD),
        accentVibrant = Color(0xFF7DD3FC),
        navBarBg = Color(0xEB0B1217),
        blackCard = Color(0xFF090F14)
    ),
    NeonIndigo(
        key = "neon_indigo",
        displayName = "Neon Indigo",
        subtitle = "Night indigo & electric",
        previewPrimary = Color(0xFF2E2C6E),
        previewSecondary = Color(0xFF818CF8),
        baseGradient = listOf(Color(0xFF36337D), Color(0xFF19173D), Color(0xFF0B0A1D), Color(0xFF05040D)),
        chatsGradient = listOf(Color(0xFF26245C), Color(0xFF12112B), Color(0xFF060612)),
        profileGradient = listOf(Color(0xFF302E70), Color(0xFF11102B), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF25235E),
        receivedBubble = Color(0xCC1C1B38),
        accentLink = Color(0xFFA5B4FC),
        accentVibrant = Color(0xFF818CF8),
        navBarBg = Color(0xEB0A091C),
        blackCard = Color(0xFF090817)
    ),
    TerracottaClay(
        key = "terracotta_clay",
        displayName = "Terracotta Clay",
        subtitle = "Burnt sienna & apricot",
        previewPrimary = Color(0xFF6E3B28),
        previewSecondary = Color(0xFFFB923C),
        baseGradient = listOf(Color(0xFF78412C), Color(0xFF381E14), Color(0xFF170C08), Color(0xFF090503)),
        chatsGradient = listOf(Color(0xFF572E1F), Color(0xFF21120C), Color(0xFF0B0604)),
        profileGradient = listOf(Color(0xFF693826), Color(0xFF21110B), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF4D2618),
        receivedBubble = Color(0xCC331F18),
        accentLink = Color(0xFFFDBA74),
        accentVibrant = Color(0xFFFB923C),
        navBarBg = Color(0xEB150B07),
        blackCard = Color(0xFF110906)
    ),
    CharcoalMinimal(
        key = "charcoal_minimal",
        displayName = "Charcoal Mono",
        subtitle = "Matte graphite & silver",
        previewPrimary = Color(0xFF3A3A3D),
        previewSecondary = Color(0xFFD4D4D8),
        baseGradient = listOf(Color(0xFF333336), Color(0xFF1C1C1E), Color(0xFF0F0F10), Color(0xFF060607)),
        chatsGradient = listOf(Color(0xFF242426), Color(0xFF121213), Color(0xFF080808)),
        profileGradient = listOf(Color(0xFF2B2B2E), Color(0xFF121213), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF262629),
        receivedBubble = Color(0xCC1C1C1F),
        accentLink = Color(0xFFE4E4E7),
        accentVibrant = Color(0xFFA1A1AA),
        navBarBg = Color(0xEB0E0E0F),
        blackCard = Color(0xFF0B0B0C)
    ),
    CherryBlossom(
        key = "cherry_blossom",
        displayName = "Cherry Blossom",
        subtitle = "Sakura plum & petal",
        previewPrimary = Color(0xFF693351),
        previewSecondary = Color(0xFFF472B6),
        baseGradient = listOf(Color(0xFF733859), Color(0xFF361A2A), Color(0xFF160A11), Color(0xFF080406)),
        chatsGradient = listOf(Color(0xFF542841), Color(0xFF21101A), Color(0xFF0B0509)),
        profileGradient = listOf(Color(0xFF66314F), Color(0xFF200F19), Color(0xFF000000), Color(0xFF000000)),
        sentBubble = Color(0xFF4A1E37),
        receivedBubble = Color(0xCC301B27),
        accentLink = Color(0xFFF9A8D4),
        accentVibrant = Color(0xFFF472B6),
        navBarBg = Color(0xEB140A10),
        blackCard = Color(0xFF11080E)
    );

    companion object {
        fun fromKey(key: String?): AppThemePreset =
            entries.firstOrNull { it.key == key } ?: Mocha
    }
}

@Immutable
data class NovaExtendedColors(
    val themePreset: AppThemePreset = AppThemePreset.Mocha,
    val glassFill: Color = GlassFill,
    val glassFillElevated: Color = GlassFillElevated,
    val glassFillSelected: Color = GlassFillSelected,
    val glassBorder: Color = GlassBorder,
    val glassBorderStrong: Color = GlassBorderStrong,
    val blackCard: Color = BlackCardBg,
    val navBarBg: Color = NavBarBg,
    val receivedBubble: Color = ReceivedBubbleBg,
    val receivedBubbleBorder: Color = ReceivedBubbleBorder,
    val sentBubble: Color = SentBubbleBg,
    val textPrimary: Color = TextCreamPrimary,
    val textSecondary: Color = TextCreamSecondary,
    val textMuted: Color = TextCreamMuted,
    val senderName: Color = TextSenderName,
    val accentLink: Color = AccentPeachLink,
    val accentPeachLink: Color = AccentPeachLink,
    val accentOrange: Color = AccentWarmOrange,
    val unreadBadge: Color = UnreadCrimson,
    val destructive: Color = DestructiveRed,
    val success: Color = SuccessSage
)

val LocalNovaColors = staticCompositionLocalOf { NovaExtendedColors() }

private val NovaChatShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NovaChatTheme(
    themePreset: AppThemePreset = AppThemePreset.Mocha,
    content: @Composable () -> Unit
) {
    val extendedColors = NovaExtendedColors(
        themePreset = themePreset,
        blackCard = themePreset.blackCard,
        navBarBg = themePreset.navBarBg,
        receivedBubble = themePreset.receivedBubble,
        sentBubble = themePreset.sentBubble,
        accentLink = themePreset.accentLink,
        accentPeachLink = themePreset.accentLink,
        accentOrange = themePreset.accentVibrant
    )

    val colorScheme = darkColorScheme(
        primary = TextCreamPrimary,
        onPrimary = PrimaryButtonOnText,
        primaryContainer = themePreset.baseGradient.getOrElse(1) { MochaBase32 },
        onPrimaryContainer = TextCreamPrimary,
        secondary = themePreset.accentVibrant,
        onSecondary = PrimaryButtonOnText,
        secondaryContainer = themePreset.sentBubble,
        onSecondaryContainer = themePreset.accentLink,
        tertiary = themePreset.accentLink,
        onTertiary = PrimaryButtonOnText,
        background = themePreset.chatsGradient.last(),
        onBackground = TextCreamPrimary,
        surface = themePreset.blackCard,
        onSurface = TextCreamPrimary,
        surfaceVariant = themePreset.receivedBubble.copy(alpha = 1f),
        onSurfaceVariant = TextCreamSecondary,
        outline = GlassBorder,
        outlineVariant = GlassBorderStrong,
        error = UnreadCrimson,
        onError = Color.White
    )

    CompositionLocalProvider(LocalNovaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NovaChatTypography,
            shapes = NovaChatShapes,
            content = content
        )
    }
}

object NovaTheme {
    val colors: NovaExtendedColors
        @Composable get() = LocalNovaColors.current
}
