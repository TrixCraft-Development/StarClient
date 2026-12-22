package net.starclient.module;

import net.starclient.setting.BooleanSetting;
import net.starclient.setting.NumberSetting;
import net.starclient.setting.Setting;

/**
 * Runtime state cache for the "Vanilla HUD" module, allowing vanilla HUD elements
 * (Action Bar, Title/Subtitle, Held Item Name, Status Effects, Hotbar/Status Bars, Chat)
 * to be repositioned, scaled, detached, and restyled cleanly from HudEditorScreen.
 */
public final class VanillaHudState {
    private static Module module;
    private static Setting<?> sDetachHotbarBars;
    private static Setting<?> sActionBarBackdrop;
    private static Setting<?> sActionBarOpacity;
    private static Setting<?> sTitleScale;
    private static Setting<?> sTitleBackdrop;
    private static Setting<?> sHideHeldItemName;
    private static Setting<?> sHideVanillaEffects;
    private static Setting<?> sCustomChatWidth;
    private static Setting<?> sCustomChatHeight;

    private VanillaHudState() {
    }

    public static void setModule(Module m) {
        module = m;
        bindSettings();
    }

    public static Module getModule() {
        return module;
    }

    public static void bindSettings() {
        if (module == null) return;
        sDetachHotbarBars = module.getSetting("Detach Individual Bars");
        sActionBarBackdrop = module.getSetting("Action Bar Backdrop");
        sActionBarOpacity = module.getSetting("Action Bar Opacity");
        sTitleScale = module.getSetting("Title Scale Multiplier");
        sTitleBackdrop = module.getSetting("Title Backdrop");
        sHideHeldItemName = module.getSetting("Hide Held Item Name");
        sHideVanillaEffects = module.getSetting("Hide Vanilla Status Icons");
        sCustomChatWidth = module.getSetting("Custom Chat Width");
        sCustomChatHeight = module.getSetting("Custom Chat Height");
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled();
    }

    public static boolean isDetachHotbarBars() {
        return isEnabled() && sDetachHotbarBars instanceof BooleanSetting bs && Boolean.TRUE.equals(bs.getValue());
    }

    public static void setDetachHotbarBars(boolean detach) {
        if (sDetachHotbarBars instanceof BooleanSetting bs) {
            bs.setValue(detach);
        }
    }

    public static boolean isActionBarBackdrop() {
        return isEnabled() && sActionBarBackdrop instanceof BooleanSetting bs && Boolean.TRUE.equals(bs.getValue());
    }

    public static int getActionBarOpacity() {
        if (!isEnabled()) return 100;
        if (sActionBarOpacity instanceof NumberSetting ns) {
            return Math.clamp((int) Math.round(ns.getValue()), 20, 100);
        }
        return 100;
    }

    public static float getTitleScaleMultiplier() {
        if (!isEnabled()) return 1.0f;
        if (sTitleScale instanceof NumberSetting ns) {
            return Math.clamp(ns.getValue().floatValue(), 0.5f, 2.0f);
        }
        return 1.0f;
    }

    public static boolean isTitleBackdrop() {
        return isEnabled() && sTitleBackdrop instanceof BooleanSetting bs && Boolean.TRUE.equals(bs.getValue());
    }

    public static boolean isHideHeldItemName() {
        return isEnabled() && sHideHeldItemName instanceof BooleanSetting bs && Boolean.TRUE.equals(bs.getValue());
    }

    public static void setHideHeldItemName(boolean hide) {
        if (sHideHeldItemName instanceof BooleanSetting bs) {
            bs.setValue(hide);
        }
    }

    public static boolean isHideVanillaEffects() {
        return isEnabled() && sHideVanillaEffects instanceof BooleanSetting bs && Boolean.TRUE.equals(bs.getValue());
    }

    public static void setHideVanillaEffects(boolean hide) {
        if (sHideVanillaEffects instanceof BooleanSetting bs) {
            bs.setValue(hide);
        }
    }

    public static int getCustomChatWidth() {
        if (!isEnabled()) return 0;
        if (sCustomChatWidth instanceof NumberSetting ns) {
            int val = (int) Math.round(ns.getValue());
            return val <= 0 ? 0 : Math.clamp(val, 120, 420);
        }
        return 0;
    }

    public static int getCustomChatHeight() {
        if (!isEnabled()) return 0;
        if (sCustomChatHeight instanceof NumberSetting ns) {
            int val = (int) Math.round(ns.getValue());
            return val <= 0 ? 0 : Math.clamp(val, 60, 240);
        }
        return 0;
    }
}
