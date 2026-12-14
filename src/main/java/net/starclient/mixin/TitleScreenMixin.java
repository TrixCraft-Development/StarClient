package net.starclient.mixin;

import net.starclient.util.SoundCompat;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.starclient.BuildEdition;
import net.starclient.CrashGuardManager;
import net.starclient.StarClient;
import net.starclient.StartupOptimizer;
import net.starclient.changelog.ChangelogManager;
import net.starclient.gui.AccountSwitcherOverlay;
import net.starclient.gui.ChangelogScreen;
import net.starclient.gui.CrashDoctorScreen;
import net.starclient.gui.GuiRenderUtils;
import net.starclient.gui.OnboardingWizardScreen;
import net.starclient.gui.RewindPopupScreen;
import net.starclient.gui.RewindScreen;
import net.starclient.gui.ScreenshotGalleryScreen;
import net.starclient.gui.StarPassScreen;
import net.starclient.gui.TitleBackgroundOverlay;
import net.starclient.stats.RewindManager;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TitleScreen.class, priority = 2000)
public abstract class TitleScreenMixin {

    @Unique
    private final AccountSwitcherOverlay starclient$accountSwitcher = new AccountSwitcherOverlay();
    @Unique
    private final TitleBackgroundOverlay starclient$backgroundOverlay = new TitleBackgroundOverlay();

    @ModifyArg(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"
            ),
            index = 1
    )
    private String replaceBottomLeftVersionText(String original) {
        if (original == null || !original.startsWith("Minecraft ")) {
            return original;
        }
        return "StarClient-" + StarClient.MOD_VERSION;
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void renderClientName(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float a = graphics.partialTicks();
    */
    //?} else {
    private void renderClientName(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
    //?}
        Minecraft client = Minecraft.getInstance();

        String name = StarClient.CLIENT_NAME;
        float scale = 4.0f;
        int screenWidth = graphics.guiWidth();
        int scaledWidth = (int) (client.font.width(name) * scale);
        int x = (screenWidth - scaledWidth) / 2;
        int y = 72;

        int color = 0xFF38BDF8;
        StarClient starClient = StarClient.getInstance();
        if (starClient != null) {
            starClient.ensureConfigLoaded();
            if (starClient.getClientSettings() != null) {
                color = starClient.getClientSettings().getMenuAccentColor();
            }
        }
        StartupOptimizer.markTitleScreenReached();

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(scale, scale);
        graphics.text(client.font, name, (int) (x / scale), (int) (y / scale), color);
        pose.popMatrix();

        boolean isUnread = ChangelogManager.getInstance().isCurrentVersionUnread();
        long now = System.currentTimeMillis();
        float pulse = (float) (Math.sin(now / 260.0) * 0.5 + 0.5);
        int glowColor = GuiRenderUtils.lerpColor(0xFF0EA5E9, color, pulse);

        // Center version text under Title
        String version = StarClient.CLIENT_VERSION;
        int midW = client.font.width(version);
        int midX = screenWidth / 2 - midW / 2;
        int midY = y + (int) (client.font.lineHeight * scale) + 4;
        int centerAreaW = midW + (isUnread ? 32 : 12);
        boolean midHovered = mouseX >= midX - 6 && mouseX <= midX + centerAreaW && mouseY >= midY - 2 && mouseY <= midY + 12;

        if (midHovered) {
            GuiRenderUtils.fillRoundedRect(graphics, midX - 4, midY - 1, centerAreaW, 12, 3, 0x33000000 | (color & 0x00FFFFFF));
            GuiRenderUtils.drawRoundedOutline(graphics, midX - 4, midY - 1, centerAreaW, 12, 3, 0x88000000 | (color & 0x00FFFFFF));
            graphics.text(client.font, version, midX, midY, color);
        } else {
            graphics.text(client.font, version, midX, midY, 0xFF94A3B8);
        }

        if (isUnread) {
            int badgeX = midX + midW + 5;
            int badgeY = midY - 1;
            int badgeW = client.font.width("NEW") + 8;
            int badgeH = 11;
            GuiRenderUtils.fillRoundedRect(graphics, badgeX, badgeY, badgeW, badgeH, 3, 0x33000000 | (glowColor & 0x00FFFFFF));
            GuiRenderUtils.drawRoundedOutline(graphics, badgeX, badgeY, badgeW, badgeH, 3, glowColor);
            GuiRenderUtils.drawCenteredText(graphics, client.font, "NEW", badgeX + badgeW / 2, badgeY + 1, 0xFFFFFFFF);
        }

        // Bottom-left version text interactive hover & tooltip
        Screen self = (Screen) (Object) this;
        String verText = (BuildEdition.IS_LITE ? "StarClient-Lite-" : "StarClient-") + StarClient.MOD_VERSION;
        int textW = client.font.width(verText);
        int textH = client.font.lineHeight;
        int verX = 2;
        int verY = self.height - 10;
        int unreadBadgeW = client.font.width("NEW") + 8;
        int fullVerW = textW + (isUnread ? unreadBadgeW + 6 : 0);
        boolean verHovered = mouseX >= verX - 2 && mouseX <= verX + fullVerW + 4 && mouseY >= verY - 2 && mouseY <= verY + textH + 2;

        if (BuildEdition.IS_LITE) {
            String fpLabel = "🛡 Lite";
            int fpW = client.font.width(fpLabel) + 10;
            int fpX = verX + fullVerW + 6;
            int fpY = verY - 2;
            GuiRenderUtils.fillRoundedRect(graphics, fpX, fpY, fpW, 12, 4, 0xCC064E3B);
            GuiRenderUtils.drawRoundedOutline(graphics, fpX, fpY, fpW, 12, 4, 0xFF10B981);
            GuiRenderUtils.drawCenteredText(graphics, client.font, fpLabel, fpX + fpW / 2, fpY + 2, 0xFF6EE7B7);
        }

        if (isUnread) {
            int badgeX = verX + textW + 5;
            int badgeY = verY - 1;
            int badgeH = 11;
            GuiRenderUtils.fillRoundedRect(graphics, badgeX, badgeY, unreadBadgeW, badgeH, 3, 0x33000000 | (glowColor & 0x00FFFFFF));
            GuiRenderUtils.drawRoundedOutline(graphics, badgeX, badgeY, unreadBadgeW, badgeH, 3, glowColor);
            GuiRenderUtils.drawCenteredText(graphics, client.font, "NEW", badgeX + unreadBadgeW / 2, badgeY + 1, 0xFFFFFFFF);
        }

        if (verHovered) {
            // Re-render text in accent color with subtle glow pill
            GuiRenderUtils.fillRoundedRect(graphics, verX - 2, verY - 2, textW + 4, textH + 3, 3, 0x33000000 | (color & 0x00FFFFFF));
            GuiRenderUtils.drawRoundedOutline(graphics, verX - 2, verY - 2, textW + 4, textH + 3, 3, 0x99000000 | (color & 0x00FFFFFF));
            graphics.text(client.font, verText, verX, verY, color);

            // Tooltip
            String tooltip = isUnread ? "✦ Star Client updated! Click to view What's New" : "✦ Click to view Changelog (v" + StarClient.MOD_VERSION + ")";
            int tipW = client.font.width(tooltip) + 14;
            int tipH = 17;
            int tipX = verX;
            int tipY = Math.max(4, verY - tipH - 5);
            GuiRenderUtils.drawDropShadow(graphics, tipX, tipY, tipW, tipH, 4, 3, 80);
            GuiRenderUtils.fillRoundedRect(graphics, tipX, tipY, tipW, tipH, 4, 0xF00F172A);
            GuiRenderUtils.drawRoundedOutline(graphics, tipX, tipY, tipW, tipH, 4, 0x88000000 | (color & 0x00FFFFFF));
            GuiRenderUtils.drawCenteredText(graphics, client.font, tooltip, tipX + tipW / 2, tipY + 4, 0xFFF1F5F9);
        }

        // Main Menu Update Toast Banner (Top-Right)
        if (isUnread && !ChangelogManager.getInstance().isToastDismissed()) {
            int toastW = 224;
            int toastH = 36;
            int toastX = screenWidth - toastW - 10;
            int toastY = 40;

            boolean toastHovered = mouseX >= toastX && mouseX <= toastX + toastW && mouseY >= toastY && mouseY <= toastY + toastH;
            int closeX = toastX + toastW - 16;
            int closeY = toastY + 4;
            boolean closeHovered = mouseX >= closeX - 3 && mouseX <= closeX + 11 && mouseY >= closeY - 3 && mouseY <= closeY + 11;

            // Soft drop shadow & dark glass background
            GuiRenderUtils.drawDropShadow(graphics, toastX, toastY, toastW, toastH, 6, 3, 90);
            GuiRenderUtils.fillRoundedRect(graphics, toastX, toastY, toastW, toastH, 6, 0xF20F172A);
            int toastBorder = toastHovered ? color : GuiRenderUtils.lerpColor(0x3364748B, color, pulse);
            GuiRenderUtils.drawRoundedOutline(graphics, toastX, toastY, toastW, toastH, 6, toastBorder);

            // Left accent icon circle
            int iconX = toastX + 7;
            int iconY = toastY + 7;
            int iconSize = 22;
            GuiRenderUtils.fillRoundedRect(graphics, iconX, iconY, iconSize, iconSize, 4, 0x25000000 | (color & 0x00FFFFFF));
            GuiRenderUtils.drawCenteredText(graphics, client.font, "✦", iconX + iconSize / 2, iconY + 5, color);

            // Toast Text
            int textX1 = iconX + iconSize + 7;
            int textY1 = toastY + 6;
            graphics.text(client.font, "Star Client Updated!", textX1, textY1, 0xFFFFFFFF);
            int textY2 = textY1 + client.font.lineHeight + 1;
            String sub = "v" + StarClient.MOD_VERSION + " • What's New →";
            graphics.text(client.font, sub, textX1, textY2, toastHovered ? color : 0xFF94A3B8);

            // Close button '✕'
            if (closeHovered) {
                GuiRenderUtils.fillRoundedRect(graphics, closeX - 2, closeY - 2, 12, 12, 3, 0x33EF4444);
            }
            GuiRenderUtils.drawCenteredText(graphics, client.font, "✕", closeX + 4, closeY + 1, closeHovered ? 0xFFEF4444 : 0xFF64748B);
        }

        this.starclient$accountSwitcher.render(graphics, mouseX, mouseY);
        this.starclient$backgroundOverlay.render(graphics, mouseX, mouseY);

        // Screenshot Gallery Main Menu Button (left of Background Switcher)
        int galW = client.font.width("📷 Gallery") + 18;
        int galX = this.starclient$backgroundOverlay.getLeftEdge() - galW - 6;
        {
            String galLabel = "📷 Gallery";
            int galH = 26;
            int galY = 8;
            boolean galHovered = !this.starclient$backgroundOverlay.isDropdownOpen()
                    && mouseX >= galX && mouseX <= galX + galW && mouseY >= galY && mouseY <= galY + galH;
            int galBg = 0xF20F172A;
            int galBorder = color;
            if (starClient != null && starClient.getClientSettings() != null) {
                var cs = starClient.getClientSettings();
                galBg = galHovered ? cs.getMenuSurfaceHoverColor() : (0xF2000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF));
                galBorder = galHovered ? color : cs.getMenuBorderColor();
            }
            GuiRenderUtils.drawDropShadow(graphics, galX, galY, galW, galH, 6, 4, 90);
            GuiRenderUtils.fillRoundedRect(graphics, galX, galY, galW, galH, 6, galBg);
            GuiRenderUtils.drawRoundedOutline(graphics, galX, galY, galW, galH, 6, galBorder);
            GuiRenderUtils.drawCenteredText(graphics, client.font, galLabel,
                    galX + galW / 2, galY + (galH - client.font.lineHeight) / 2 + 1,
                    galHovered ? color : 0xFFFFFFFF);
        }

        // Seasonal Star Pass Main Menu Button (left of Gallery)
        {
            var passMgr = net.starclient.pass.StarPassManager.getInstance();
            var passState = passMgr.getActiveState();
            int passTier = net.starclient.pass.StarPassManager.getTierFromXp(passState.xp);
            int claimable = passMgr.countClaimableRewards(passState);
            String passLabel = claimable > 0 ? ("★ Pass (" + claimable + ")") : ("★ Pass T" + passTier);
            int passW = client.font.width(passLabel) + 18;
            int passH = 26;
            int passX = galX - passW - 6;
            int passY = 8;
            boolean passHov = !this.starclient$backgroundOverlay.isDropdownOpen()
                    && mouseX >= passX && mouseX <= passX + passW && mouseY >= passY && mouseY <= passY + passH;
            int passBg = passHov ? (0x38000000 | (color & 0x00FFFFFF)) : 0xF20F172A;
            int passBorder = claimable > 0 ? 0xFFFBBF24 : (passHov ? color : 0xFF38BDF8);
            GuiRenderUtils.drawDropShadow(graphics, passX, passY, passW, passH, 6, 4, 90);
            GuiRenderUtils.fillRoundedRect(graphics, passX, passY, passW, passH, 6, passBg);
            GuiRenderUtils.drawRoundedOutline(graphics, passX, passY, passW, passH, 6, passBorder);
            GuiRenderUtils.drawCenteredText(graphics, client.font, passLabel,
                    passX + passW / 2, passY + (passH - client.font.lineHeight) / 2 + 1,
                    claimable > 0 ? 0xFFFDE68A : (passHov ? color : 0xFFFFFFFF));
        }

        // Yearly Rewind Main Menu Button (active for the configured duration, e.g. 7d)
        RewindManager rewindMgr = RewindManager.getInstance();
        if (rewindMgr.isRewindActive()) {
            int rwYear = rewindMgr.getRewindYear();
            int rwDays = rewindMgr.getDaysRemaining();
            String rwLabel = "✨ " + rwYear + " Rewind (" + rwDays + "d)";
            int rwW = client.font.width(rwLabel) + 18;
            int rwH = 26;
            int rwX = this.starclient$accountSwitcher.getRightEdge() + 6;
            int rwY = 8;

            boolean rwHovered = mouseX >= rwX && mouseX <= rwX + rwW && mouseY >= rwY && mouseY <= rwY + rwH;
            int rwBg = rwHovered ? (0x38000000 | (color & 0x00FFFFFF)) : 0xF20F172A;
            int rwBorder = rwHovered ? 0xFFFBBF24 : GuiRenderUtils.lerpColor(color, 0xFFFBBF24, pulse * 0.65F);

            GuiRenderUtils.drawDropShadow(graphics, rwX, rwY, rwW, rwH, 6, 4, 90);
            GuiRenderUtils.fillRoundedRect(graphics, rwX, rwY, rwW, rwH, 6, rwBg);
            GuiRenderUtils.drawRoundedOutline(graphics, rwX, rwY, rwW, rwH, 6, rwBorder);
            GuiRenderUtils.drawCenteredText(graphics, client.font, rwLabel,
                    rwX + rwW / 2, rwY + (rwH - client.font.lineHeight) / 2 + 1,
                    rwHovered ? 0xFFFBBF24 : 0xFFFFFFFF);
        }

        // Crash Prevented Banner (Top-Center, shown after recovering from a caught crash)
        if (CrashGuardManager.hasActiveNotice()) {
            int bannerW = Math.min(340, screenWidth - 20);
            int bannerH = 28;
            int bannerX = (screenWidth - bannerW) / 2;
            int bannerY = 38;

            int closeX = bannerX + bannerW - 18;
            int closeY = bannerY + 6;
            boolean closeHover = mouseX >= closeX - 2 && mouseX <= closeX + 14 && mouseY >= closeY - 2 && mouseY <= closeY + 14;

            GuiRenderUtils.drawDropShadow(graphics, bannerX, bannerY, bannerW, bannerH, 6, 3, 95);
            GuiRenderUtils.fillRoundedRect(graphics, bannerX, bannerY, bannerW, bannerH, 6, 0xF416121A);
            GuiRenderUtils.drawRoundedOutline(graphics, bannerX, bannerY, bannerW, bannerH, 6, 0xFFF59E0B);

            String header = "🛡 Game Crash Prevented — Click for Crash Doctor";
            graphics.text(client.font, header, bannerX + 10, bannerY + 5, 0xFFFBBF24);

            String summary = CrashGuardManager.getLastCrashSummary();
            String sub = (summary != null && !summary.isBlank() ? summary + " • " : "") + "Saved to crash-reports/";
            int maxSubW = bannerW - 34;
            if (client.font.width(sub) > maxSubW) {
                sub = client.font.plainSubstrByWidth(sub, Math.max(10, maxSubW - 6)) + "…";
            }
            graphics.text(client.font, sub, bannerX + 10, bannerY + 15, 0xFFCBD5E1);

            if (closeHover) {
                GuiRenderUtils.fillRoundedRect(graphics, closeX - 1, closeY - 1, 14, 14, 3, 0x44EF4444);
            }
            GuiRenderUtils.drawCenteredText(graphics, client.font, "✕", closeX + 6, closeY + 3, closeHover ? 0xFFF87171 : 0xFF94A3B8);
        }

        // Open 10-second Onboarding Wizard on true first launch
        if (starClient != null && starClient.getConfigManager() != null
                && !starClient.getConfigManager().isOnboardingCompleted()
                && !OnboardingWizardScreen.wasAutoShownThisSession()) {
            OnboardingWizardScreen.markAutoShownThisSession();
            client.gui.setScreen(new OnboardingWizardScreen(self));
            return;
        }

        // Automatically open the Rewind popup when first launching the game on the set date
        if (rewindMgr.shouldShowInitialPopup()) {
            rewindMgr.markPopupShown();
            client.gui.setScreen(new RewindPopupScreen(self));
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void starclient$onMouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (this.starclient$backgroundOverlay.mouseClicked(event)) {
            if (this.starclient$backgroundOverlay.isDropdownOpen()) {
                this.starclient$accountSwitcher.closeDropdown();
            }
            cir.setReturnValue(true);
            return;
        }
        if (this.starclient$accountSwitcher.mouseClicked((Screen) (Object) this, event)) {
            if (this.starclient$accountSwitcher.isDropdownOpen()) {
                this.starclient$backgroundOverlay.closeDropdown();
            }
            cir.setReturnValue(true);
            return;
        }

        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            Minecraft client = Minecraft.getInstance();
            if (client.font != null) {
                Screen self = (Screen) (Object) this;
                double mx = event.x();
                double my = event.y();

                // Check Screenshot Gallery & Star Pass Main Menu Button clicks
                {
                    String galLabel = "📷 Gallery";
                    int galW = client.font.width(galLabel) + 18;
                    int galH = 26;
                    int galX = this.starclient$backgroundOverlay.getLeftEdge() - galW - 6;
                    int galY = 8;
                    if (mx >= galX && mx <= galX + galW && my >= galY && my <= galY + galH) {
                        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        client.gui.setScreen(new ScreenshotGalleryScreen(self));
                        cir.setReturnValue(true);
                        return;
                    }

                    var passMgr = net.starclient.pass.StarPassManager.getInstance();
                    var passState = passMgr.getActiveState();
                    int passTier = net.starclient.pass.StarPassManager.getTierFromXp(passState.xp);
                    int claimable = passMgr.countClaimableRewards(passState);
                    String passLabel = claimable > 0 ? ("★ Pass (" + claimable + ")") : ("★ Pass T" + passTier);
                    int passW = client.font.width(passLabel) + 18;
                    int passX = galX - passW - 6;
                    if (mx >= passX && mx <= passX + passW && my >= galY && my <= galY + galH) {
                        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        client.gui.setScreen(new StarPassScreen(self));
                        cir.setReturnValue(true);
                        return;
                    }
                }

                // Check Crash Prevented Banner dismiss or open Crash Doctor click
                if (CrashGuardManager.hasActiveNotice()) {
                    int bannerW = Math.min(340, self.width - 20);
                    int bannerH = 28;
                    int bannerX = (self.width - bannerW) / 2;
                    int bannerY = 38;
                    int closeX = bannerX + bannerW - 18;
                    int closeY = bannerY + 6;
                    if (mx >= closeX - 2 && mx <= closeX + 14 && my >= closeY - 2 && my <= closeY + 14) {
                        CrashGuardManager.dismissNotice();
                        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        cir.setReturnValue(true);
                        return;
                    }
                    if (mx >= bannerX && mx <= bannerX + bannerW && my >= bannerY && my <= bannerY + bannerH) {
                        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        client.gui.setScreen(new CrashDoctorScreen(self, CrashGuardManager.getLastDiagnosis()));
                        cir.setReturnValue(true);
                        return;
                    }
                }

                // Check Yearly Rewind Main Menu Button click
                RewindManager rewindMgr = RewindManager.getInstance();
                if (rewindMgr.isRewindActive()) {
                    int rwYear = rewindMgr.getRewindYear();
                    int rwDays = rewindMgr.getDaysRemaining();
                    String rwLabel = "✨ " + rwYear + " Rewind (" + rwDays + "d)";
                    int rwW = client.font.width(rwLabel) + 18;
                    int rwH = 26;
                    int rwX = this.starclient$accountSwitcher.getRightEdge() + 6;
                    int rwY = 8;

                    if (mx >= rwX && mx <= rwX + rwW && my >= rwY && my <= rwY + rwH) {
                        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        client.gui.setScreen(new RewindScreen(self));
                        cir.setReturnValue(true);
                        return;
                    }
                }

                // Check Toast Banner clicks (Top-Right)
                if (ChangelogManager.getInstance().isCurrentVersionUnread() && !ChangelogManager.getInstance().isToastDismissed()) {
                    int toastW = 224;
                    int toastH = 36;
                    int toastX = self.width - toastW - 10;
                    int toastY = 40;

                    int closeX = toastX + toastW - 16;
                    int closeY = toastY + 4;
                    if (mx >= closeX - 3 && mx <= closeX + 11 && my >= closeY - 3 && my <= closeY + 11) {
                        ChangelogManager.getInstance().dismissToast();
                        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        cir.setReturnValue(true);
                        return;
                    }

                    if (mx >= toastX && mx <= toastX + toastW && my >= toastY && my <= toastY + toastH) {
                        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        client.gui.setScreen(new ChangelogScreen(self));
                        cir.setReturnValue(true);
                        return;
                    }
                }

                String verText = (BuildEdition.IS_LITE ? "StarClient-Lite-" : "StarClient-") + StarClient.MOD_VERSION;
                int textW = client.font.width(verText);
                int textH = client.font.lineHeight;
                int verX = 2;
                int verY = self.height - 10;
                int unreadBadgeW = client.font.width("NEW") + 8;
                int fullVerW = textW + (ChangelogManager.getInstance().isCurrentVersionUnread() ? unreadBadgeW + 6 : 0);

                // Click bottom-left version text
                if (mx >= verX - 2 && mx <= verX + fullVerW + 4 && my >= verY - 2 && my <= verY + textH + 2) {
                    client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    client.gui.setScreen(new ChangelogScreen(self));
                    cir.setReturnValue(true);
                    return;
                }

                // Click center version text under title
                int screenWidth = self.width;
                String version = StarClient.CLIENT_VERSION;
                int midW = client.font.width(version);
                int midX = screenWidth / 2 - midW / 2;
                int midY = 72 + (int) (client.font.lineHeight * 4.0f) + 4;
                int centerAreaW = midW + (ChangelogManager.getInstance().isCurrentVersionUnread() ? 32 : 12);
                if (mx >= midX - 6 && mx <= midX + centerAreaW && my >= midY - 2 && my <= midY + 12) {
                    client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    client.gui.setScreen(new ChangelogScreen(self));
                    cir.setReturnValue(true);
                    return;
                }
            }
        }
    }
}
