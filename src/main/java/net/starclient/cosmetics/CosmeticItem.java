package net.starclient.cosmetics;

import net.minecraft.resources.Identifier;
import net.starclient.rank.Rank;

public record CosmeticItem(
        String id,
        String displayName,
        CosmeticType type,
        Rank minRank,
        boolean isAnimated,
        String description,
        String icon,
        Identifier textureId,
        Identifier assetId,
        boolean isBuiltIn,
        CosmeticRarity rarity,
        int basePrice
) {
    public CosmeticItem(
            String id,
            String displayName,
            CosmeticType type,
            Rank minRank,
            boolean isAnimated,
            String description,
            String icon,
            Identifier textureId,
            Identifier assetId,
            boolean isBuiltIn
    ) {
        this(id, displayName, type, minRank, isAnimated, description, icon, textureId, assetId, isBuiltIn,
                isAnimated ? CosmeticRarity.MYTHIC : CosmeticRarity.COMMON,
                isAnimated ? CosmeticRarity.MYTHIC.getDefaultPrice() : CosmeticRarity.COMMON.getDefaultPrice());
    }

    public boolean requiresPremium() {
        return (minRank != null && minRank.hasAtLeast(Rank.PREMIUM)) || isAnimated;
    }

    public boolean isFreeStarter() {
        return basePrice <= 0 || rarity == CosmeticRarity.STARTER;
    }
}
