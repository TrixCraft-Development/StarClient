package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.cosmetics.CosmeticEconomyManager;
import net.starclient.cosmetics.EmoteManager;
import net.starclient.util.InputCompat;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * Glassmorphic 8-slice radial Emote Wheel (default key {@code B}) synced live
 * to nearby Star Client users.
 */
public class EmoteWheelScreen extends Screen {
    private static final int RADIUS = 92;
    private static final int SLICE_W = 84;
    private static final int SLICE_H = 38;

    private final Screen parent;
    private int hoveredIndex = -1;

    public EmoteWheelScreen(Screen parent) {
        super(Component.literal("Emote Wheel"));
        this.parent = parent;
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor) {
        int mouseX = extractor.mouseX();
        int mouseY = extractor.mouseY();
        float delta = extractor.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
    //?}
        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int surface = 0xEE000000 | (cs.getMenuSurfaceColor() & 0x00FFFFFF);
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        int cx = this.width / 2;
        int cy = this.height / 2;

        // Subtle translucent backdrop
        extractor.fill(0, 0, this.width, this.height, 0x66020617);

        List<EmoteManager.EmoteDef> emotes = EmoteManager.EMOTES;
        this.hoveredIndex = -1;

        for (int i = 0; i < emotes.size(); i++) {
            EmoteManager.EmoteDef def = emotes.get(i);
            double angle = -Math.PI / 2.0 + (2.0 * Math.PI * i) / emotes.size();
            int sx = cx + (int) Math.round(Math.cos(angle) * RADIUS) - SLICE_W / 2;
            int sy = cy + (int) Math.round(Math.sin(angle) * RADIUS) - SLICE_H / 2;

            boolean hov = mouseX >= sx && mouseX < sx + SLICE_W && mouseY >= sy && mouseY < sy + SLICE_H;
            if (hov) {
                hoveredIndex = i;
            }
            boolean unlocked = EmoteManager.isUnlocked(def);

            GuiRenderUtils.drawDropShadow(extractor, sx, sy, SLICE_W, SLICE_H, 8, 3, 85);
            GuiRenderUtils.fillRoundedRect(extractor, sx, sy, SLICE_W, SLICE_H, 8,
                    hov ? (unlocked ? accentDark : 0xEE451A03) : surface);
            GuiRenderUtils.drawRoundedOutline(extractor, sx, sy, SLICE_W, SLICE_H, 8,
                    hov ? accent : (unlocked ? border : 0x88F59E0B));

            GuiRenderUtils.drawCenteredText(extractor, this.font, def.icon() + " " + def.name(),
                    sx + SLICE_W / 2, sy + 8, unlocked ? 0xFFF8FAFC : 0xFFFDE68A, true);
            String sub = unlocked ? "Click to play" : ("🪙 " + def.coinPrice());
            GuiRenderUtils.drawCenteredText(extractor, this.font, sub,
                    sx + SLICE_W / 2, sy + 22, unlocked ? (hov ? 0xFFFFFFFF : 0xFF94A3B8) : 0xFFFACC15);
        }

        // Center hub card
        int hubW = 104;
        int hubH = 44;
        GuiRenderUtils.fillRoundedRect(extractor, cx - hubW / 2, cy - hubH / 2, hubW, hubH, 10, 0xEE0F172A);
        GuiRenderUtils.drawRoundedOutline(extractor, cx - hubW / 2, cy - hubH / 2, hubW, hubH, 10, accent);

        if (hoveredIndex >= 0) {
            EmoteManager.EmoteDef def = emotes.get(hoveredIndex);
            GuiRenderUtils.drawCenteredText(extractor, this.font, def.icon() + " " + def.name(), cx, cy - 11, 0xFFF8FAFC, true);
            GuiRenderUtils.drawCenteredText(extractor, this.font,
                    GuiRenderUtils.truncate(this.font, def.description(), hubW - 10), cx, cy + 3, 0xFF94A3B8);
        } else {
            CosmeticEconomyManager econ = CosmeticEconomyManager.getInstance();
            long coins = econ != null ? econ.getActiveBalance() : 0L;
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Emotes", cx, cy - 11, accent, true);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "🪙 " + coins + " Coins", cx, cy + 3, 0xFFFACC15);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean action) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && hoveredIndex >= 0) {
            EmoteManager.EmoteDef def = EmoteManager.EMOTES.get(hoveredIndex);
            Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            if (EmoteManager.isUnlocked(def)) {
                EmoteManager.triggerLocalEmote(def.id());
                onClose();
                return true;
            } else if (EmoteManager.purchaseAndUnlock(def)) {
                ToastNotificationManager.pushToast("emote_buy_" + def.id(),
                        "Emote Unlocked!", def.icon() + " " + def.name(), "NEW", 0xFF34D399);
                EmoteManager.triggerLocalEmote(def.id());
                onClose();
                return true;
            } else {
                ToastNotificationManager.pushToast("emote_nocoin",
                        "Not Enough Coins", "Need 🪙 " + def.coinPrice() + " Star Coins.", "SHOP", 0xFFF87171);
                return true;
            }
        }
        onClose();
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_B) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
