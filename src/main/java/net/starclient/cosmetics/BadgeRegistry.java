package net.starclient.cosmetics;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry and formatting helper for in-game Name & TAB Badges.
 * Uses the custom bitmap font at assets/starclient/font/badges.json (\uE100 - \uE10F).
 */
public final class BadgeRegistry {

    public static final Identifier BADGE_FONT = Identifier.fromNamespaceAndPath("starclient", "badges");

    public record BadgeSpec(
            String id,
            String displayName,
            char glyph,
            String fallbackSymbol,
            int colorRgb,
            int secondaryRgb,
            String shortTag,
            CosmeticRarity rarity,
            String description
    ) {}

    private static final Map<String, BadgeSpec> BADGES = new LinkedHashMap<>();

    static {
        reg("badge_star", "Star Signet", '\uE100', "★", 0xFFFBBF24, 0xFFFEF08A, "★",
                CosmeticRarity.STARTER, "Classic golden Star Client emblem displayed behind your name.");
        reg("badge_crown", "Royal Crown", '\uE101', "♛", 0xFFF59E0B, 0xFFEF4444, "♛",
                CosmeticRarity.LEGENDARY, "Jeweled sovereign crown badge for top champions.");
        reg("badge_lightning", "Storm Bolt", '\uE102', "⚡", 0xFF38BDF8, 0xFFE0F2FE, "⚡",
                CosmeticRarity.RARE, "High-voltage cyan bolt forged in thunderstorm clouds.");
        reg("badge_flame", "Blaze Ember", '\uE103', "🔥", 0xFFF97316, 0xFFFDE047, "🔥",
                CosmeticRarity.RARE, "Flickering nether flame emblem for aggressive PvPers.");
        reg("badge_diamond", "Prism Diamond", '\uE104', "◆", 0xFF22D3EE, 0xFFECFEFF, "◆",
                CosmeticRarity.EPIC, "Faceted aqua diamond reflecting crisp pixel highlights.");
        reg("badge_heart", "Crimson Heart", '\uE105', "❤", 0xFFF43F5E, 0xFFFFCDD2, "❤",
                CosmeticRarity.COMMON, "Ruby-red heart badge for loyal friends and allies.");
        reg("badge_sword", "Duelist Blade", '\uE106', "⚔", 0xFF7DD3FC, 0xFFFBBF24, "⚔",
                CosmeticRarity.COMMON, "Crossed steel sword crest honoring arena duelists.");
        reg("badge_snowflake", "Frostfall Crystal", '\uE107', "❄", 0xFF93E5FF, 0xFFF0FCFF, "❄",
                CosmeticRarity.EPIC, "Intricate winter crystal unlocked from the Frostfall Star Pass.");
        reg("badge_sun", "Solar Flare", '\uE108', "☀", 0xFFFBBF24, 0xFFFEF9C3, "☀",
                CosmeticRarity.RARE, "Radiant solar sunburst badge.");
        reg("badge_moon", "Lunar Crescent", '\uE109', "🌙", 0xFFFDE68A, 0xFFA78BFA, "☾",
                CosmeticRarity.RARE, "Midnight crescent moon badge.");
        reg("badge_emerald", "Fortune Emerald", '\uE10A', "❖", 0xFF34D399, 0xFFD1FAE5, "❖",
                CosmeticRarity.COMMON, "Vibrant emerald jewel badge.");
        reg("badge_shield", "Fair-Play Aegis", '\uE10B', "🛡", 0xFF38BDF8, 0xFFCBD5E1, "🛡",
                CosmeticRarity.STARTER, "Clean silver-and-cyan shield representing fair play.");
        reg("badge_verified", "Verified Seal", '\uE10C', "✔", 0xFF38BDF8, 0xFFFFFFFF, "✔",
                CosmeticRarity.EPIC, "Signature sky-blue verified seal badge.");
        reg("badge_og", "Founders OG", '\uE10D', "OG", 0xFFFBBF24, 0xFF201812, "OG",
                CosmeticRarity.LEGENDARY, "Golden veteran emblem for early Star Client players.");
        reg("badge_cosmic", "Astral Nova", '\uE10E', "✦", 0xFFC084FC, 0xFF22D3EE, "✦",
                CosmeticRarity.MYTHIC, "Radiant cosmic singularity emblem pulsing with violet energy.");
        reg("badge_staff", "Staff Crest", '\uE10F', "⚜", 0xFFEF4444, 0xFFFBBF24, "⚜",
                CosmeticRarity.MYTHIC, "Crimson-and-gold Star Client Staff & Creator crest.");
    }

    private static void reg(String id, String displayName, char glyph, String fallbackSymbol,
                            int colorRgb, int secondaryRgb, String shortTag,
                            CosmeticRarity rarity, String description) {
        BADGES.put(id, new BadgeSpec(id, displayName, glyph, fallbackSymbol, colorRgb, secondaryRgb, shortTag, rarity, description));
    }

    private BadgeRegistry() {}

    public static BadgeSpec get(String id) {
        if (id == null || id.isBlank()) return null;
        return BADGES.get(id);
    }

    public static Map<String, BadgeSpec> all() {
        return BADGES;
    }

    /**
     * Renders the pixel-art bitmap glyph using assets/starclient/font/badges.json.
     * Color stays 0xFFFFFF so the pre-colored RGBA pixel art draws untouched.
     */
    public static Component buildBadgeComponent(String badgeId) {
        BadgeSpec spec = get(badgeId);
        if (spec == null) return null;
        FontDescription.Resource font = new FontDescription.Resource(BADGE_FONT);
        return Component.literal(String.valueOf(spec.glyph()))
                .withStyle(Style.EMPTY.withFont(font).withColor(0xFFFFFF));
    }
}
