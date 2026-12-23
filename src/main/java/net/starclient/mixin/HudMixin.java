package net.starclient.mixin;

import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.PlayerTabOverlay;
//? if >=26.4 {
/*
import net.minecraft.client.gui.GuiPipeline;
*/
//?} else {
import net.minecraft.client.renderer.RenderPipelines;
//?}
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.starclient.StarClient;
import net.starclient.gui.BossBarRenderer;
import net.starclient.gui.GuiRenderUtils;
import net.starclient.gui.HudLayout;
import net.starclient.gui.HungerOverlayRenderer;
import net.starclient.gui.ScoreboardRenderer;
import net.starclient.gui.TabListRenderer;
import net.starclient.module.CrosshairPreset;
import net.starclient.module.CustomCrosshairState;
import net.starclient.module.Module;
import net.starclient.module.SlotLockState;
import net.starclient.module.VanillaHudState;
import net.starclient.setting.ColorModeSetting;
import net.starclient.setting.NumberSetting;
import net.starclient.setting.Setting;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
//? if >=26.4 {
/*
import org.spongepowered.asm.mixin.injection.Redirect;
*/
//?}
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudMixin {

    @Shadow
    @Final
    private PlayerTabOverlay tabList;

    @Shadow
    @Final
    private BossHealthOverlay bossOverlay;

    @Shadow
    @Final
    private static Identifier FOOD_FULL_SPRITE;

    @Shadow
    @Final
    private static Identifier FOOD_HALF_SPRITE;

    @Shadow
    private net.minecraft.network.chat.Component overlayMessageString;

    @Shadow
    private int overlayMessageTime;

    @Unique private boolean starclient$actionBarPushed;
    @Unique private boolean starclient$titlePushed;
    @Unique private boolean starclient$effectsPushed;
    @Unique private boolean starclient$clusterPushed;
    @Unique private boolean starclient$hotbarPushed;
    @Unique private boolean starclient$healthPushed;
    @Unique private boolean starclient$foodPushed;
    @Unique private boolean starclient$airPushed;
    @Unique private boolean starclient$xpPushed;
    @Unique private boolean starclient$heldItemPushed;
    @Unique private boolean starclient$heldItemSuspendedCluster;
    @Unique private boolean starclient$chatPushed;

    @Unique private int starclient$clusterDefX, starclient$clusterDefY, starclient$clusterEffX, starclient$clusterEffY;
    @Unique private float starclient$clusterScale = 1.0f;
    @Unique private int starclient$healthDefX, starclient$healthDefY, starclient$healthEffX, starclient$healthEffY;
    @Unique private float starclient$healthScale = 1.0f;

    @Unique
    private static boolean starclient$pushTransform(GuiGraphicsExtractor g, String id, int defX, int defY, int w, float extraScale) {
        if (!VanillaHudState.isEnabled()) return false;
        StarClient mod = StarClient.getInstance();
        if (mod == null || mod.getHudLayout() == null) return false;
        HudLayout layout = mod.getHudLayout();
        float scale = layout.getScale(id) * extraScale;
        if (layout.isAuto(id) && Math.abs(scale - 1.0f) < 0.001f) {
            return false;
        }
        int effX = layout.effectiveX(id, g.guiWidth(), w);
        int effY = layout.effectiveY(id, g.guiHeight());
        g.pose().pushMatrix();
        g.pose().translate(effX, effY);
        g.pose().scale(scale, scale);
        g.pose().translate(-defX, -defY);
        return true;
    }

    @Unique
    private static void starclient$popTransform(GuiGraphicsExtractor g, boolean pushed) {
        if (pushed) {
            g.pose().popMatrix();
        }
    }

    @Inject(method = "extractOverlayMessage", at = @At("HEAD"))
    //? if >=26.4 {
    /*
    private void starclient$actionBarHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$actionBarHead(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        int defX = (w - HudLayout.VANILLA_ACTION_BAR_W) / 2;
        int defY = Math.max(0, h - 72);
        this.starclient$actionBarPushed = starclient$pushTransform(graphics, HudLayout.VANILLA_ACTION_BAR, defX, defY, HudLayout.VANILLA_ACTION_BAR_W, 1.0f);
        if (VanillaHudState.isActionBarBackdrop() && this.overlayMessageString != null && this.overlayMessageTime > 0) {
            int tw = Minecraft.getInstance().font.width(this.overlayMessageString);
            int alpha = Math.clamp((int) Math.round(VanillaHudState.getActionBarOpacity() * 2.0), 30, 220);
            int bx = w / 2 - tw / 2 - 6;
            int by = h - 68 - 2;
            GuiRenderUtils.fillRoundedRect(graphics, bx, by, tw + 12, 12, 4, alpha << 24);
        }
    }

    @Inject(method = "extractOverlayMessage", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void starclient$actionBarTail(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$actionBarTail(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        starclient$popTransform(graphics, this.starclient$actionBarPushed);
        this.starclient$actionBarPushed = false;
    }

    @Inject(method = "extractTitle", at = @At("HEAD"))
    //? if >=26.4 {
    /*
    private void starclient$titleHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$titleHead(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        int defX = (w - HudLayout.VANILLA_TITLE_W) / 2;
        int defY = Math.max(0, h / 2 - 22);
        this.starclient$titlePushed = starclient$pushTransform(graphics, HudLayout.VANILLA_TITLE, defX, defY, HudLayout.VANILLA_TITLE_W, VanillaHudState.getTitleScaleMultiplier());
    }

    @Inject(method = "extractTitle", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void starclient$titleTail(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$titleTail(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        starclient$popTransform(graphics, this.starclient$titlePushed);
        this.starclient$titlePushed = false;
    }

    @Inject(method = "extractHotbarAndDecorations", at = @At("HEAD"))
    //? if >=26.4 {
    /*
    private void starclient$hotbarClusterHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$hotbarClusterHead(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        this.starclient$clusterPushed = false;
        if (!VanillaHudState.isEnabled() || VanillaHudState.isDetachHotbarBars()) return;
        StarClient mod = StarClient.getInstance();
        if (mod == null || mod.getHudLayout() == null) return;
        HudLayout layout = mod.getHudLayout();
        float scale = layout.getScale(HudLayout.VANILLA_HOTBAR_CLUSTER);
        if (layout.isAuto(HudLayout.VANILLA_HOTBAR_CLUSTER) && Math.abs(scale - 1.0f) < 0.001f) return;
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        this.starclient$clusterDefX = (w - HudLayout.VANILLA_HOTBAR_CLUSTER_W) / 2;
        this.starclient$clusterDefY = Math.max(0, h - HudLayout.VANILLA_HOTBAR_CLUSTER_H);
        this.starclient$clusterEffX = layout.effectiveX(HudLayout.VANILLA_HOTBAR_CLUSTER, w, HudLayout.VANILLA_HOTBAR_CLUSTER_W);
        this.starclient$clusterEffY = layout.effectiveY(HudLayout.VANILLA_HOTBAR_CLUSTER, h);
        this.starclient$clusterScale = scale;
        graphics.pose().pushMatrix();
        graphics.pose().translate(this.starclient$clusterEffX, this.starclient$clusterEffY);
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-this.starclient$clusterDefX, -this.starclient$clusterDefY);
        this.starclient$clusterPushed = true;
    }

    @Inject(method = "extractHotbarAndDecorations", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void starclient$hotbarClusterTail(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$hotbarClusterTail(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        starclient$popTransform(graphics, this.starclient$clusterPushed);
        this.starclient$clusterPushed = false;
    }

    @Inject(
            method = "extractHotbarAndDecorations",
            at = @At(
                    value = "INVOKE",
                    //? if >=26.4 {
                    /*
                    target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
                    */
                    //?} else {
                    target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"
                    //?}
            )
    )
    //? if >=26.4 {
    /*
    private void starclient$xpBarHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$xpBarHead(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        this.starclient$xpPushed = false;
        if (!VanillaHudState.isDetachHotbarBars()) return;
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        this.starclient$xpPushed = starclient$pushTransform(graphics, HudLayout.VANILLA_XP_BAR,
                (w - HudLayout.VANILLA_XP_BAR_W) / 2, Math.max(0, h - 32), HudLayout.VANILLA_XP_BAR_W, 1.0f);
    }

    @Inject(
            method = "extractHotbarAndDecorations",
            at = @At(
                    value = "INVOKE",
                    //? if >=26.4 {
                    /*
                    target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
                    */
                    //?} else {
                    target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
                    //?}
                    shift = At.Shift.AFTER
            )
    )
    //? if >=26.4 {
    /*
    private void starclient$xpBarTail(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$xpBarTail(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        starclient$popTransform(graphics, this.starclient$xpPushed);
        this.starclient$xpPushed = false;
    }

    @Inject(method = "extractPlayerHealth", at = @At("HEAD"))
    private void starclient$healthBarHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        this.starclient$healthPushed = false;
        if (!VanillaHudState.isDetachHotbarBars()) return;
        StarClient mod = StarClient.getInstance();
        if (mod == null || mod.getHudLayout() == null) return;
        HudLayout layout = mod.getHudLayout();
        float scale = layout.getScale(HudLayout.VANILLA_HEALTH_BAR);
        if (layout.isAuto(HudLayout.VANILLA_HEALTH_BAR) && Math.abs(scale - 1.0f) < 0.001f) return;
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        this.starclient$healthDefX = w / 2 - 91;
        this.starclient$healthDefY = Math.max(0, h - 49);
        this.starclient$healthEffX = layout.effectiveX(HudLayout.VANILLA_HEALTH_BAR, w, HudLayout.VANILLA_HEALTH_BAR_W);
        this.starclient$healthEffY = layout.effectiveY(HudLayout.VANILLA_HEALTH_BAR, h);
        this.starclient$healthScale = scale;
        graphics.pose().pushMatrix();
        graphics.pose().translate(this.starclient$healthEffX, this.starclient$healthEffY);
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-this.starclient$healthDefX, -this.starclient$healthDefY);
        this.starclient$healthPushed = true;
    }

    @Inject(method = "extractPlayerHealth", at = @At("TAIL"))
    private void starclient$healthBarTail(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        starclient$popTransform(graphics, this.starclient$healthPushed);
        this.starclient$healthPushed = false;
    }

    @Inject(method = "extractFood", at = @At("HEAD"))
    private void starclient$renderExhaustionUnderlay(GuiGraphicsExtractor graphics, Player player, int y, int rightX, CallbackInfo ci) {
        this.starclient$foodPushed = false;
        if (VanillaHudState.isDetachHotbarBars()) {
            if (this.starclient$healthPushed) {
                graphics.pose().popMatrix();
            }
            int w = graphics.guiWidth();
            int h = graphics.guiHeight();
            this.starclient$foodPushed = starclient$pushTransform(graphics, HudLayout.VANILLA_FOOD_BAR,
                    w / 2 + 10, Math.max(0, h - 49), HudLayout.VANILLA_FOOD_BAR_W, 1.0f);
        }
        HungerOverlayRenderer.renderExhaustionUnderlay(graphics, player, y, rightX);
    }

    @Inject(method = "extractFood", at = @At("TAIL"))
    private void starclient$renderSaturationAndFoodPreview(GuiGraphicsExtractor graphics, Player player, int y, int rightX, CallbackInfo ci) {
        HungerOverlayRenderer.renderSaturationAndPreview(graphics, player, y, rightX, FOOD_FULL_SPRITE, FOOD_HALF_SPRITE);
        if (VanillaHudState.isDetachHotbarBars()) {
            starclient$popTransform(graphics, this.starclient$foodPushed);
            this.starclient$foodPushed = false;
            if (this.starclient$healthPushed) {
                graphics.pose().pushMatrix();
                graphics.pose().translate(this.starclient$healthEffX, this.starclient$healthEffY);
                graphics.pose().scale(this.starclient$healthScale, this.starclient$healthScale);
                graphics.pose().translate(-this.starclient$healthDefX, -this.starclient$healthDefY);
            }
        }
    }

    @Inject(method = "extractAirBubbles", at = @At("HEAD"))
    private void starclient$airHead(GuiGraphicsExtractor graphics, Player player, int vehicleMaxHearts, int y, int rightX, CallbackInfo ci) {
        this.starclient$airPushed = false;
        if (VanillaHudState.isDetachHotbarBars()) {
            if (this.starclient$healthPushed) {
                graphics.pose().popMatrix();
            }
            int w = graphics.guiWidth();
            int h = graphics.guiHeight();
            this.starclient$airPushed = starclient$pushTransform(graphics, HudLayout.VANILLA_FOOD_BAR,
                    w / 2 + 10, Math.max(0, h - 49), HudLayout.VANILLA_FOOD_BAR_W, 1.0f);
        }
    }

    @Inject(method = "extractAirBubbles", at = @At("TAIL"))
    private void starclient$airTail(GuiGraphicsExtractor graphics, Player player, int vehicleMaxHearts, int y, int rightX, CallbackInfo ci) {
        if (VanillaHudState.isDetachHotbarBars()) {
            starclient$popTransform(graphics, this.starclient$airPushed);
            this.starclient$airPushed = false;
            if (this.starclient$healthPushed) {
                graphics.pose().pushMatrix();
                graphics.pose().translate(this.starclient$healthEffX, this.starclient$healthEffY);
                graphics.pose().scale(this.starclient$healthScale, this.starclient$healthScale);
                graphics.pose().translate(-this.starclient$healthDefX, -this.starclient$healthDefY);
            }
        }
    }

    @Inject(method = "extractItemHotbar", at = @At("HEAD"))
    //? if >=26.4 {
    /*
    private void starclient$hotbarOnlyHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$hotbarOnlyHead(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        this.starclient$hotbarPushed = false;
        if (!VanillaHudState.isDetachHotbarBars()) return;
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        this.starclient$hotbarPushed = starclient$pushTransform(graphics, HudLayout.VANILLA_HOTBAR,
                (w - HudLayout.VANILLA_HOTBAR_W) / 2, Math.max(0, h - HudLayout.VANILLA_HOTBAR_H), HudLayout.VANILLA_HOTBAR_W, 1.0f);
    }

    @Inject(method = "extractItemHotbar", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void starclient$renderSlotLockHotbarIcons(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$renderSlotLockHotbarIcons(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            SlotLockState.renderHotbarOverlays(graphics, client.player);
        }
        starclient$popTransform(graphics, this.starclient$hotbarPushed);
        this.starclient$hotbarPushed = false;
    }

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void starclient$heldItemHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        this.starclient$heldItemPushed = false;
        this.starclient$heldItemSuspendedCluster = false;
        if (VanillaHudState.isHideHeldItemName()) {
            ci.cancel();
            return;
        }
        if (!VanillaHudState.isEnabled()) return;
        StarClient mod = StarClient.getInstance();
        if (mod == null || mod.getHudLayout() == null) return;
        HudLayout layout = mod.getHudLayout();
        if (layout.isAuto(HudLayout.VANILLA_HELD_ITEM) && Math.abs(layout.getScale(HudLayout.VANILLA_HELD_ITEM) - 1.0f) < 0.001f) {
            return;
        }
        if (this.starclient$clusterPushed) {
            graphics.pose().popMatrix();
            this.starclient$heldItemSuspendedCluster = true;
        }
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        this.starclient$heldItemPushed = starclient$pushTransform(graphics, HudLayout.VANILLA_HELD_ITEM,
                (w - HudLayout.VANILLA_HELD_ITEM_W) / 2, Math.max(0, h - 59), HudLayout.VANILLA_HELD_ITEM_W, 1.0f);
    }

    @Inject(method = "extractSelectedItemName", at = @At("TAIL"))
    private void starclient$heldItemTail(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        starclient$popTransform(graphics, this.starclient$heldItemPushed);
        this.starclient$heldItemPushed = false;
        if (this.starclient$heldItemSuspendedCluster) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(this.starclient$clusterEffX, this.starclient$clusterEffY);
            graphics.pose().scale(this.starclient$clusterScale, this.starclient$clusterScale);
            graphics.pose().translate(-this.starclient$clusterDefX, -this.starclient$clusterDefY);
            this.starclient$heldItemSuspendedCluster = false;
        }
    }

    @Inject(method = "extractChat", at = @At("HEAD"))
    //? if >=26.4 {
    /*
    private void starclient$chatHead(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$chatHead(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        int chatW = VanillaHudState.getCustomChatWidth() > 0 ? VanillaHudState.getCustomChatWidth() : HudLayout.VANILLA_CHAT_W;
        this.starclient$chatPushed = starclient$pushTransform(graphics, HudLayout.VANILLA_CHAT, 2, Math.max(0, h - 140), chatW, 1.0f);
    }

    @Inject(method = "extractChat", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void starclient$chatTail(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$chatTail(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        starclient$popTransform(graphics, this.starclient$chatPushed);
        this.starclient$chatPushed = false;
    }

    @Unique
    private static final Identifier CROSSHAIR_ATTACK_INDICATOR_FULL_SPRITE =
            Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_full");
    @Unique
    private static final Identifier CROSSHAIR_ATTACK_INDICATOR_BACKGROUND_SPRITE =
            Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_background");
    @Unique
    private static final Identifier CROSSHAIR_ATTACK_INDICATOR_PROGRESS_SPRITE =
            Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_progress");

    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    //? if >=26.4 {
    /*
    private void hideVanillaEffects(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void hideVanillaEffects(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        this.starclient$effectsPushed = false;
        if (VanillaHudState.isHideVanillaEffects()) {
            ci.cancel();
            return;
        }
        StarClient mod = StarClient.getInstance();
        if (mod != null && mod.getModuleManager() != null) {
            Module potions = mod.getModuleManager().getModuleByName("Potion Effects");
            if (potions != null && potions.isEnabled()) {
                Setting<?> hideVanilla = potions.getSetting("Hide Vanilla Icons");
                if (hideVanilla == null || (boolean) hideVanilla.getValue()) {
                    ci.cancel();
                    return;
                }
            }
        }
        int w = graphics.guiWidth();
        this.starclient$effectsPushed = starclient$pushTransform(graphics, HudLayout.VANILLA_EFFECTS,
                Math.max(0, w - HudLayout.VANILLA_EFFECTS_W - 2), 4, HudLayout.VANILLA_EFFECTS_W, 1.0f);
    }

    @Inject(method = "extractEffects", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void starclient$effectsTail(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void starclient$effectsTail(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        starclient$popTransform(graphics, this.starclient$effectsPushed);
        this.starclient$effectsPushed = false;
    }

    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void displayCustomScoreboard(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
        StarClient mod = StarClient.getInstance();
        if (mod == null || mod.getModuleManager() == null) return;
        Module scoreboardMod = mod.getModuleManager().getModuleByName("Scoreboard");
        if (scoreboardMod != null && scoreboardMod.isEnabled()) {
            ScoreboardRenderer.render(graphics, objective, scoreboardMod);
            ci.cancel();
        }
    }

    @Inject(method = "extractBossOverlay", at = @At("HEAD"), cancellable = true)
    //? if >=26.4 {
    /*
    private void extractCustomBossOverlay(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void extractCustomBossOverlay(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        StarClient mod = StarClient.getInstance();
        if (mod == null || mod.getModuleManager() == null) return;
        Module bossBarMod = mod.getModuleManager().getModuleByName("Boss Bar");
        if (bossBarMod != null && bossBarMod.isEnabled()) {
            BossBarRenderer.render(graphics, this.bossOverlay, bossBarMod);
            ci.cancel();
        }
    }

    //? if >=26.4 {
    /*
    @Redirect(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
            )
    )
    private void extractCustomTabList(PlayerTabOverlay tabOverlay, GuiGraphicsExtractor graphics) {
        StarClient mod = StarClient.getInstance();
        Module tabMod = (mod != null && mod.getModuleManager() != null)
                ? mod.getModuleManager().getModuleByName("Tab")
                : null;
        if (tabMod != null && tabMod.isEnabled()) {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) return;
            if (client.options.keyPlayerList.isDown()) {
                tabOverlay.setVisible(true);
                graphics.nextStratum();
                Scoreboard scoreboard = client.level != null ? client.level.getScoreboard() : null;
                Objective objective = scoreboard != null ? scoreboard.getDisplayObjective(DisplaySlot.LIST) : null;
                TabListRenderer.render(graphics, tabOverlay, scoreboard, objective, tabMod);
            } else {
                tabOverlay.setVisible(false);
            }
            return;
        }
        tabOverlay.extractRenderState(graphics);
    }
    */
    //?} else {
    @Inject(method = "extractTabList", at = @At("HEAD"), cancellable = true)
    private void extractCustomTabList(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        StarClient mod = StarClient.getInstance();
        if (mod == null || mod.getModuleManager() == null) return;
        Module tabMod = mod.getModuleManager().getModuleByName("Tab");
        if (tabMod != null && tabMod.isEnabled()) {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) return;
            if (client.options.keyPlayerList.isDown()) {
                this.tabList.setVisible(true);
                graphics.nextStratum();
                Scoreboard scoreboard = client.level != null ? client.level.getScoreboard() : null;
                Objective objective = scoreboard != null ? scoreboard.getDisplayObjective(DisplaySlot.LIST) : null;
                TabListRenderer.render(graphics, this.tabList, scoreboard, objective, tabMod);
            } else {
                this.tabList.setVisible(false);
            }
            ci.cancel();
        }
    }
    //?}

    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    //? if >=26.4 {
    /*
    private void renderCustomCrosshair(GuiGraphicsExtractor graphics, CallbackInfo ci) {
    */
    //?} else {
    private void renderCustomCrosshair(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
    //?}
        if (!CustomCrosshairState.isActive()) return;
        Minecraft client = Minecraft.getInstance();
        Module mod = CustomCrosshairState.getModule();
        if (client.player == null || mod == null) {
            return;
        }
        boolean hideInF5 = getBool(mod, "Hide in Third-Person (F5)", true);
        if (hideInF5 && !client.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (client.gameMode != null && client.gameMode.getPlayerMode() == GameType.SPECTATOR) {
            if (client.hitResult == null || client.hitResult.getType() != HitResult.Type.ENTITY) {
                return;
            }
        }
        ci.cancel();

        String shape = CustomCrosshairState.resolveActiveShapeOrPreset(client, mod);
        boolean useClientColor = getBool(mod, "Use Client Color", true);
        boolean centerDot = getBool(mod, "Center Dot", true);
        boolean outline = getBool(mod, "Outline", true);
        boolean dynamic = getBool(mod, "Dynamic", true);
        int size = (int) Math.round(getNum(mod, "Size", 4.0));
        int gap = (int) Math.round(getNum(mod, "Gap", 2.0));
        int thickness = (int) Math.round(getNum(mod, "Thickness", 1.0));

        if (dynamic) {
            double speed = Math.hypot(client.player.getX() - client.player.xo, client.player.getZ() - client.player.zo);
            if (speed > 0.08) gap += 2;
            if (client.player.getAttackStrengthScale(0.0F) < 0.9F) gap += 2;
        }

        int color = 0xFF38BDF8;
        if (useClientColor && StarClient.getInstance() != null) {
            color = StarClient.getInstance().getClientSettings().getMenuAccentColor();
        } else if (mod.getSetting("Color") instanceof ColorModeSetting cms) {
            color = cms.getColor();
        }

        boolean friendTint = getBool(mod, "Friend Tint", true);
        boolean hostileTint = getBool(mod, "Hostile Tint", false);
        if (friendTint || hostileTint) {
            net.minecraft.world.entity.Entity lookTarget = client.crosshairPickEntity;
            if (lookTarget == null && client.hitResult instanceof net.minecraft.world.phys.EntityHitResult ehr) {
                lookTarget = ehr.getEntity();
            }
            if (lookTarget != null) {
                if (friendTint && net.starclient.friend.FriendManager.isFriend(lookTarget)) {
                    color = 0xFF10B981; // Emerald green
                } else if (hostileTint && lookTarget instanceof net.minecraft.world.entity.monster.Enemy) {
                    if (mod.getSetting("Enemy Tint Color") instanceof ColorModeSetting ecs) {
                        color = ecs.getColor();
                    } else {
                        color = 0xFFEF4444;
                    }
                }
            }
        }
        color |= 0xFF000000;
        int outlineColor = 0xCC000000;

        int cx = graphics.guiWidth() / 2;
        int cy = graphics.guiHeight() / 2;
        int halfT = thickness / 2;
        int bottomOffset = 7;

        boolean isGrid = "Pixel Grid".equals(shape) || CrosshairPreset.isBuiltIn(shape);
        if (isGrid) {
            int[] rows = CustomCrosshairState.getGridForPreset(shape);
            int half = CrosshairPreset.CENTER;
            bottomOffset = Math.max(bottomOffset, half + 1);
            if (outline) {
                for (int y = 0; y < CrosshairPreset.GRID_SIZE; y++) {
                    for (int x = 0; x < CrosshairPreset.GRID_SIZE; x++) {
                        if (!CrosshairPreset.isPixelSet(rows, x, y)) continue;
                        int px = cx + (x - half);
                        int py = cy + (y - half);
                        graphics.fill(px - 1, py - 1, px + 2, py + 2, outlineColor);
                    }
                }
            }
            for (int y = 0; y < CrosshairPreset.GRID_SIZE; y++) {
                for (int x = 0; x < CrosshairPreset.GRID_SIZE; x++) {
                    if (!CrosshairPreset.isPixelSet(rows, x, y)) continue;
                    int px = cx + (x - half);
                    int py = cy + (y - half);
                    graphics.fill(px, py, px + 1, py + 1, color);
                }
            }
        } else {
            if ("Dot".equals(shape) || "Cross + Dot".equals(shape) || centerDot) {
                bottomOffset = Math.max(bottomOffset, halfT + thickness);
                if (outline) {
                    graphics.fill(cx - halfT - 1, cy - halfT - 1, cx - halfT + thickness + 1, cy - halfT + thickness + 1, outlineColor);
                }
                graphics.fill(cx - halfT, cy - halfT, cx - halfT + thickness, cy - halfT + thickness, color);
            }

            if ("Cross".equals(shape) || "Cross + Dot".equals(shape)) {
                bottomOffset = Math.max(bottomOffset, gap + (thickness % 2) + size);
                // Top
                drawRectWithOutline(graphics, cx - halfT, cy - gap - size, cx - halfT + thickness, cy - gap, color, outline, outlineColor);
                // Bottom
                drawRectWithOutline(graphics, cx - halfT, cy + gap + (thickness % 2), cx - halfT + thickness, cy + gap + (thickness % 2) + size, color, outline, outlineColor);
                // Left
                drawRectWithOutline(graphics, cx - gap - size, cy - halfT, cx - gap, cy - halfT + thickness, color, outline, outlineColor);
                // Right
                drawRectWithOutline(graphics, cx + gap + (thickness % 2), cy - halfT, cx + gap + (thickness % 2) + size, cy - halfT + thickness, color, outline, outlineColor);
            } else if ("Circle".equals(shape)) {
                int r = Math.max(2, gap + size);
                bottomOffset = Math.max(bottomOffset, r);
                drawRectWithOutline(graphics, cx - r + 1, cy - r, cx + r, cy - r + thickness, color, outline, outlineColor);
                drawRectWithOutline(graphics, cx - r + 1, cy + r - thickness + 1, cx + r, cy + r + 1, color, outline, outlineColor);
                drawRectWithOutline(graphics, cx - r, cy - r + 1, cx - r + thickness, cy + r, color, outline, outlineColor);
                drawRectWithOutline(graphics, cx + r - thickness + 1, cy - r + 1, cx + r + 1, cy + r, color, outline, outlineColor);
            }
        }

        // Fading diagonal X hitmarker flash
        float hmAlpha = CustomCrosshairState.getHitmarkerAlpha();
        if (hmAlpha > 0.01F) {
            int alphaByte = Math.clamp(Math.round(hmAlpha * 255.0F), 0, 255);
            boolean critHighlight = getBool(mod, "Hitmarker Crit Highlight", true);
            int rgb = (critHighlight && CustomCrosshairState.isLastHitCrit()) ? 0xFACC15 : 0xFFFFFF;
            int hmColor = (alphaByte << 24) | rgb;
            int hmOut = (Math.round(alphaByte * 0.65F) << 24);
            int hmLen = (int) Math.round(getNum(mod, "Hitmarker Size", 5.0));
            int hmGap = 2;
            for (int i = 0; i < hmLen; i++) {
                int d = hmGap + i;
                // 4 diagonal arms
                drawHitPixel(graphics, cx - d, cy - d, hmColor, outline, hmOut);
                drawHitPixel(graphics, cx + d, cy - d, hmColor, outline, hmOut);
                drawHitPixel(graphics, cx - d, cy + d, hmColor, outline, hmOut);
                drawHitPixel(graphics, cx + d, cy + d, hmColor, outline, hmOut);
            }
        }

        renderAttackIndicator(graphics, client, mod, bottomOffset);
    }

    @Unique
    private static void renderAttackIndicator(GuiGraphicsExtractor graphics, Minecraft client, Module mod, int bottomOffset) {
        if (client.player == null) return;
        boolean enabled = getBool(mod, "Cooldown Indicator", true);
        if (!enabled) return;

        boolean syncSetting = client.options.attackIndicator().get() == AttackIndicatorStatus.CROSSHAIR;
        boolean forceShow = getBool(mod, "Always Show Cooldown", false);
        if (!syncSetting && !forceShow) return;

        float strength = client.player.getAttackStrengthScale(0.0F);
        boolean showFull = false;
        if (client.crosshairPickEntity instanceof LivingEntity && strength >= 1.0F) {
            showFull = client.player.getCurrentItemAttackStrengthDelay() > 5.0F && client.crosshairPickEntity.isAlive();
            ItemStack activeItem = client.player.getActiveItem();
            AttackRange attackRange = activeItem.get(DataComponents.ATTACK_RANGE);
            if (attackRange != null && client.hitResult != null) {
                showFull = showFull && attackRange.isInRange(client.player, client.hitResult.getLocation());
            }
        }

        int x = graphics.guiWidth() / 2 - 8;
        int y = graphics.guiHeight() / 2 - 7 + 16 + Math.max(0, bottomOffset - 7);

        //? if >=26.4 {
        /*
        if (showFull) {
            graphics.blitSprite(GuiPipeline.CROSSHAIR, CROSSHAIR_ATTACK_INDICATOR_FULL_SPRITE, x, y, 16, 16);
        } else if (strength < 1.0F) {
            int progressWidth = (int) (strength * 17.0F);
            graphics.blitSprite(GuiPipeline.CROSSHAIR, CROSSHAIR_ATTACK_INDICATOR_BACKGROUND_SPRITE, x, y, 16, 4);
            graphics.blitSprite(GuiPipeline.CROSSHAIR, CROSSHAIR_ATTACK_INDICATOR_PROGRESS_SPRITE, 16, 4, 0, 0, x, y, progressWidth, 4);
        }
        */
        //?} else {
        if (showFull) {
            graphics.blitSprite(RenderPipelines.CROSSHAIR, CROSSHAIR_ATTACK_INDICATOR_FULL_SPRITE, x, y, 16, 16);
        } else if (strength < 1.0F) {
            int progressWidth = (int) (strength * 17.0F);
            graphics.blitSprite(RenderPipelines.CROSSHAIR, CROSSHAIR_ATTACK_INDICATOR_BACKGROUND_SPRITE, x, y, 16, 4);
            graphics.blitSprite(RenderPipelines.CROSSHAIR, CROSSHAIR_ATTACK_INDICATOR_PROGRESS_SPRITE, 16, 4, 0, 0, x, y, progressWidth, 4);
        }
        //?}
    }

    @Unique
    private static void drawHitPixel(GuiGraphicsExtractor extractor, int x, int y, int color, boolean outline, int outlineColor) {
        if (outline) {
            extractor.fill(x - 1, y - 1, x + 2, y + 2, outlineColor);
        }
        extractor.fill(x, y, x + 1, y + 1, color);
    }

    @Unique
    private static void drawRectWithOutline(GuiGraphicsExtractor extractor, int x1, int y1, int x2, int y2, int color, boolean outline, int outlineColor) {
        if (outline) {
            extractor.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, outlineColor);
        }
        extractor.fill(x1, y1, x2, y2, color);
    }

    @Unique
    private static String getString(Module mod) {
        Setting<?> s = mod.getSetting("Shape");
        return s == null ? "Cross" : (String) s.getValue();
    }

    @Unique
    private static boolean getBool(Module mod, String name, boolean def) {
        Setting<?> s = mod.getSetting(name);
        return s == null ? def : (boolean) s.getValue();
    }

    @Unique
    private static double getNum(Module mod, String name, double def) {
        return mod.getSetting(name) instanceof NumberSetting ns ? ns.getValue() : def;
    }
}
