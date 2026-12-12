package net.starclient.cheats;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.starclient.StarClient;
import net.starclient.module.Module;
import net.starclient.module.ModuleManager;
import net.starclient.setting.Setting;

/**
 * Full-edition-only bridge for cheat ESP overlays and FreeCam state reset.
 * Excluded at compile time in Star Client Lite builds.
 */
public final class CheatRenderBridge {
    private static boolean bound = false;
    private static Module mEsp, mItemEsp, mChestEsp, mOreEsp;
    private static Setting<?> sChestBoxes, sChestTracers, sChestLabels;
    private static Setting<?> sOreBoxes, sOreTracers, sOreLabels;

    private CheatRenderBridge() {
    }

    private static void ensureBound() {
        if (bound) return;
        StarClient star = StarClient.getInstance();
        ModuleManager mm = star != null ? star.getModuleManager() : null;
        if (mm == null) return;

        mEsp = mm.getModuleByName("Entity ESP");
        mItemEsp = mm.getModuleByName("Item ESP");
        mChestEsp = mm.getModuleByName("Chest ESP");
        mOreEsp = mm.getModuleByName("Ore ESP");

        if (mChestEsp != null) {
            sChestBoxes = mChestEsp.getSetting("Boxes");
            sChestTracers = mChestEsp.getSetting("Tracers");
            sChestLabels = mChestEsp.getSetting("Labels");
        }
        if (mOreEsp != null) {
            sOreBoxes = mOreEsp.getSetting("Boxes");
            sOreTracers = mOreEsp.getSetting("Tracers");
            sOreLabels = mOreEsp.getSetting("Labels");
        }
        bound = true;
    }

    public static void renderOverlays(Object extractorObj, Minecraft client) {
        if (!(extractorObj instanceof GuiGraphicsExtractor extractor) || client == null) {
            return;
        }
        ensureBound();

        if (mEsp != null && mEsp.isEnabled()) {
            EntityEsp.render(extractor, client, mEsp);
        }
        if (mItemEsp != null && mItemEsp.isEnabled()) {
            ItemEsp.render(extractor, client, mItemEsp);
        }
        if (mChestEsp != null && mChestEsp.isEnabled()) {
            boolean chestBoxes = sChestBoxes == null || (boolean) sChestBoxes.getValue();
            boolean chestTracers = sChestTracers == null || (boolean) sChestTracers.getValue();
            boolean chestLabels = sChestLabels == null || (boolean) sChestLabels.getValue();
            ChestEsp.render(extractor, client, ChestEspState.getEntries(), chestBoxes, chestTracers, chestLabels);
        }
        if (mOreEsp != null && mOreEsp.isEnabled()) {
            boolean oreBoxes = sOreBoxes == null || (boolean) sOreBoxes.getValue();
            boolean oreTracers = sOreTracers == null || (boolean) sOreTracers.getValue();
            boolean oreLabels = sOreLabels == null || (boolean) sOreLabels.getValue();
            OreEsp.render(extractor, client, OreEspState.getEntries(), oreBoxes, oreTracers, oreLabels);
        }
    }

    public static void resetStates() {
        try { FreeCamState.setInitialized(false); } catch (Throwable ignored) {}
        try { AutoToolState.reset(); } catch (Throwable ignored) {}
        try { ChestEspState.clear(); } catch (Throwable ignored) {}
        try { OreEspState.clear(); } catch (Throwable ignored) {}
    }

    public static double overrideCamX(double fallback) {
        return FreeCamState.isActive() ? FreeCamState.getX() : fallback;
    }

    public static double overrideCamY(double fallback) {
        return FreeCamState.isActive() ? FreeCamState.getY() : fallback;
    }

    public static double overrideCamZ(double fallback) {
        return FreeCamState.isActive() ? FreeCamState.getZ() : fallback;
    }
}
