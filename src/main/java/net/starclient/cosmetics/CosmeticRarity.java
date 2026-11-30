package net.starclient.cosmetics;

/**
 * Rarity tiers and visual accents for Star Client's Cosmetic Shop.
 */
public enum CosmeticRarity {
    STARTER("STARTER", 0xFF34D399, 0),
    COMMON("COMMON", 0xFF94A3B8, 250),
    RARE("RARE", 0xFF60A5FA, 500),
    EPIC("EPIC", 0xFFA78BFA, 850),
    LEGENDARY("LEGENDARY", 0xFFFBBF24, 1500),
    MYTHIC("MYTHIC", 0xFFF472B6, 2500);

    private final String label;
    private final int color;
    private final int defaultPrice;

    CosmeticRarity(String label, int color, int defaultPrice) {
        this.label = label;
        this.color = color;
        this.defaultPrice = defaultPrice;
    }

    public String getLabel() {
        return label;
    }

    public int getColor() {
        return color;
    }

    public int getDefaultPrice() {
        return defaultPrice;
    }
}
