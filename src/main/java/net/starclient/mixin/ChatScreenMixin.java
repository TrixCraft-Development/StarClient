package net.starclient.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.gui.ChatScreenshotPreview;
import net.starclient.gui.ChatSearchOverlay;
import net.starclient.gui.GuiRenderUtils;
import net.starclient.module.ChatCalculatorState;
import net.starclient.module.ChatPlusState;
import net.starclient.module.ChatTabManager;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

    @Shadow
    protected EditBox input;

    @Unique
    private final ChatSearchOverlay starclient$chatSearch = new ChatSearchOverlay();

    protected ChatScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    //? if >=26.4 {
    /*
    private void starclient$renderChatOverlays(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float a = graphics.partialTicks();
    */
    //?} else {
    private void starclient$renderChatOverlays(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
    //?}
        this.starclient$chatSearch.render(graphics, this.font, this.width, this.height, mouseX, mouseY, a);
        ChatScreenshotPreview.render(graphics, this.font, this.width, this.height, mouseX, mouseY);
        if (ChatPlusState.isChatTabsEnabled()) {
            starclient$renderChatTabBar(graphics, mouseX, mouseY);
        }
        if (this.input == null || !ChatCalculatorState.isEnabled()) return;

        Minecraft mc = Minecraft.getInstance();
        ChatCalculatorState.CalcResult res = ChatCalculatorState.evaluate(mc, this.input.getValue());
        if (res == null) return;

        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null) return;
        ClientSettings cs = sc.getClientSettings();

        int accent = cs.getMenuAccentColor();
        int bg = 0xEA000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int border = cs.getMenuBorderColor();

        String mainLabel = "∑ " + res.displayAnswer();
        String extra = res.extraHint();
        boolean tabHint = ChatCalculatorState.isTabToInsert();
        String tabBadge = "[Tab] Insert";

        int mainW = this.font.width(mainLabel);
        int extraW = extra.isEmpty() ? 0 : (6 + this.font.width(extra));
        int tabW = tabHint ? (8 + this.font.width(tabBadge) + 8) : 0;

        int pillW = 12 + mainW + extraW + tabW;
        int pillH = 18;
        int pillX = 4;
        int pillY = Math.max(4, this.height - 34);

        GuiRenderUtils.drawDropShadow(graphics, pillX, pillY, pillW, pillH, 5, 3, 95);
        GuiRenderUtils.fillRoundedRect(graphics, pillX, pillY, pillW, pillH, 5, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, pillX, pillY, pillW, pillH, 5, (accent & 0x00FFFFFF) | 0x88000000);

        int cursorX = pillX + 6;
        graphics.text(this.font, mainLabel, cursorX, pillY + 5, 0xFFF8FAFC, true);
        cursorX += mainW;

        if (!extra.isEmpty()) {
            cursorX += 6;
            graphics.text(this.font, extra, cursorX, pillY + 5, 0xFF94A3B8, true);
            cursorX += this.font.width(extra);
        }

        if (tabHint) {
            int bx = cursorX + 6;
            int bw = this.font.width(tabBadge) + 8;
            GuiRenderUtils.fillRoundedRect(graphics, bx, pillY + 3, bw, 12, 3, (accent & 0x00FFFFFF) | 0x33000000);
            GuiRenderUtils.drawRoundedOutline(graphics, bx, pillY + 3, bw, 12, 3, border);
            graphics.text(this.font, tabBadge, bx + 4, pillY + 5, accent, false);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void starclient$handleChatKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (this.starclient$chatSearch.keyPressed(event, this.font, this.input)) {
            cir.setReturnValue(true);
            return;
        }
        if (this.input == null || !ChatCalculatorState.isTabToInsert()) return;
        if (event.key() != InputConstants.KEY_TAB) return;

        Minecraft mc = Minecraft.getInstance();
        ChatCalculatorState.CalcResult res = ChatCalculatorState.evaluate(mc, this.input.getValue());
        if (res != null) {
            this.input.setValue(res.replacementText());
            this.input.moveCursorToEnd(false);
            cir.setReturnValue(true);
        }
    }

    @Unique
    private int starclient$getChatTabBarY() {
        Minecraft mc = Minecraft.getInstance();
        int chatBottomY = this.height - 40;
        if (mc.gui == null || mc.gui.hud == null || mc.gui.hud.getChat() == null) {
            return Math.max(4, chatBottomY - 17);
        }
        net.minecraft.client.gui.components.ChatComponent chat = mc.gui.hud.getChat();
        ChatComponentAccessor acc = (ChatComponentAccessor) chat;
        int visibleLines = Math.max(0, Math.min(
                acc.starclient$getTrimmedMessages().size() - acc.starclient$getChatScrollbarPos(),
                chat.getLinesPerPage()));
        double scale = mc.options.chatScale().get();
        int lineHeight = (int) (9.0 * (mc.options.chatLineSpacing().get() + 1.0));
        int messagesHeightPx = visibleLines == 0 ? 0 : (int) Math.ceil(visibleLines * lineHeight * scale);
        return Math.max(4, chatBottomY - messagesHeightPx - 17);
    }

    @Unique
    private void starclient$renderChatTabBar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null) return;
        ClientSettings cs = sc.getClientSettings();
        int accent = cs.getMenuAccentColor();
        int bg = 0xD8000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int border = cs.getMenuBorderColor();

        int tx = 4;
        int ty = starclient$getChatTabBarY();
        int th = 14;
        String activeId = ChatTabManager.getActiveTabId();

        for (ChatTabManager.ChatTab tab : ChatTabManager.getTabs()) {
            int unread = ChatTabManager.getUnreadCount(tab.id);
            String label = unread > 0 ? (tab.name + " (" + unread + ")") : tab.name;
            int tw = this.font.width(label) + 10;
            boolean sel = tab.id.equals(activeId);
            boolean hov = mouseX >= tx && mouseX < tx + tw && mouseY >= ty && mouseY < ty + th;
            GuiRenderUtils.fillRoundedRect(graphics, tx, ty, tw, th, 4,
                    sel ? GuiRenderUtils.withAlpha(tab.accentColor, 85) : (hov ? cs.getMenuSurfaceHoverColor() : bg));
            GuiRenderUtils.drawRoundedOutline(graphics, tx, ty, tw, th, 4,
                    sel ? tab.accentColor : (unread > 0 ? accent : border));
            graphics.text(this.font, label, tx + 5, ty + 3, sel ? 0xFFFFFFFF : (unread > 0 ? 0xFFFDE68A : 0xFFCBD5E1), false);
            tx += tw + 4;
        }
    }

    @ModifyVariable(method = "handleChatInput(Ljava/lang/String;Z)V", at = @At("HEAD"), argsOnly = true)
    private String starclient$applyChatTabAutoPrefix(String message) {
        return ChatTabManager.applyAutoPrefix(message);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void starclient$handleChatSearchClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (ChatPlusState.isChatTabsEnabled() && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int tx = 4;
            int ty = starclient$getChatTabBarY();
            int th = 14;
            double mx = event.x();
            double my = event.y();
            if (my >= ty && my < ty + th) {
                for (ChatTabManager.ChatTab tab : ChatTabManager.getTabs()) {
                    int unread = ChatTabManager.getUnreadCount(tab.id);
                    String label = unread > 0 ? (tab.name + " (" + unread + ")") : tab.name;
                    int tw = this.font.width(label) + 10;
                    if (mx >= tx && mx < tx + tw) {
                        ChatTabManager.selectTab(tab.id);
                        cir.setReturnValue(true);
                        return;
                    }
                    tx += tw + 4;
                }
            }
        }
        if (this.starclient$chatSearch.mouseClicked(event, doubleClick, this.font, this.input)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void starclient$handleChatSearchScroll(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
        if (this.starclient$chatSearch.mouseScrolled(mouseX, mouseY, verticalAmount)) {
            cir.setReturnValue(true);
        }
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (this.starclient$chatSearch.charTyped(event)) {
            return true;
        }
        return super.charTyped(event);
    }
}
