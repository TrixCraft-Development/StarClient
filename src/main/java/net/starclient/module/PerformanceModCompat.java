package net.starclient.module;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Detects external performance/rendering mods at startup so Star Client disables
 * overlapping mixin hooks automatically and surfaces companion stack diagnostics.
 */
public final class PerformanceModCompat {
    public static final boolean HAS_SODIUM;
    public static final boolean HAS_IRIS;
    public static final boolean HAS_IMMEDIATELYFAST;
    public static final boolean HAS_ENTITYCULLING;
    public static final boolean HAS_LITHIUM;
    public static final boolean HAS_DISTANT_HORIZONS;
    public static final boolean HAS_FERRITECORE;
    public static final boolean HAS_C2ME;
    public static final boolean HAS_MODERNFIX;
    public static final boolean HAS_FASTQUIT;

    static {
        FabricLoader loader = FabricLoader.getInstance();
        HAS_SODIUM = loader.isModLoaded("sodium");
        HAS_IRIS = loader.isModLoaded("iris");
        HAS_IMMEDIATELYFAST = loader.isModLoaded("immediatelyfast");
        HAS_ENTITYCULLING = loader.isModLoaded("entityculling");
        HAS_LITHIUM = loader.isModLoaded("lithium");
        HAS_DISTANT_HORIZONS = loader.isModLoaded("distanthorizons");
        HAS_FERRITECORE = loader.isModLoaded("ferritecore");
        HAS_C2ME = loader.isModLoaded("c2me");
        HAS_MODERNFIX = loader.isModLoaded("modernfix");
        HAS_FASTQUIT = loader.isModLoaded("fastquit");
    }

    private PerformanceModCompat() {}

    public static String getSummary() {
        StringBuilder sb = new StringBuilder();
        if (HAS_SODIUM) append(sb, "Sodium");
        if (HAS_DISTANT_HORIZONS) append(sb, "DH");
        if (HAS_LITHIUM) append(sb, "Lithium");
        if (HAS_FERRITECORE) append(sb, "Ferrite");
        if (HAS_C2ME) append(sb, "C2ME");
        if (HAS_MODERNFIX) append(sb, "ModernFix");
        if (HAS_FASTQUIT) append(sb, "FastQuit");
        if (HAS_IMMEDIATELYFAST) append(sb, "ImmFast");
        if (HAS_ENTITYCULLING) append(sb, "EntityCulling");
        if (HAS_IRIS) append(sb, "Iris");
        return sb.isEmpty() ? "Standalone" : sb.toString();
    }

    private static void append(StringBuilder sb, String name) {
        if (!sb.isEmpty()) sb.append(", ");
        sb.append(name);
    }
}
