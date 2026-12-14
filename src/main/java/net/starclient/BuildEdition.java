package net.starclient;

import net.minecraft.client.Minecraft;
import net.starclient.cheats.CheatModuleRegistrar;
import net.starclient.cheats.CheatRenderBridge;
import net.starclient.module.ModuleManager;

public final class BuildEdition {
    public static final boolean IS_LITE = false;
    public static final String EDITION_ID = "full";
    public static final String EDITION_NAME = "Full";
    public static final String FABRIC_MOD_ID = "starclient";

    private BuildEdition() {}

    public static void registerExtraModules(ModuleManager mm) {
        CheatModuleRegistrar.registerAll(mm);
    }

    public static void renderExtraOverlays(Object extractor, Minecraft client) {
        CheatRenderBridge.renderOverlays(extractor, client);
    }

    public static void resetExtraStates() {
        CheatRenderBridge.resetStates();
    }

    public static double overrideCamX(double fallback) {
        return CheatRenderBridge.overrideCamX(fallback);
    }

    public static double overrideCamY(double fallback) {
        return CheatRenderBridge.overrideCamY(fallback);
    }

    public static double overrideCamZ(double fallback) {
        return CheatRenderBridge.overrideCamZ(fallback);
    }
}
