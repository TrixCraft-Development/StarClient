package net.starclient.mixin;

import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.starclient.gui.ColorFormattingBarWidget;
import net.starclient.gui.SignToolsWidget;
import net.starclient.module.SignTemplatesManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the glassmorphic Color & Formatting Bar and Sign Copy/Paste/Templates bar
 * to Minecraft's Sign Editor screen.
 */
@Mixin(AbstractSignEditScreen.class)
public abstract class AbstractSignEditScreenMixin extends Screen {

    @Shadow
    private TextFieldHelper signField;

    @Shadow
    @Final
    private String[] messages;

    @Shadow
    private int line;

    @Shadow
    private void setMessage(String message) {
        throw new AssertionError();
    }

    protected AbstractSignEditScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void starclient$addSignColorBar(CallbackInfo ci) {
        boolean showColorBar = ColorFormattingBarWidget.isEnabledFor("Show on Signs");
        if (showColorBar) {
            int barX = Math.max(4, (this.width - ColorFormattingBarWidget.BAR_WIDTH) / 2);
            int barY = 8;

            this.addRenderableWidget(new ColorFormattingBarWidget(
                    barX,
                    barY,
                    false,
                    code -> {
                        if (this.signField != null) {
                            this.signField.insertText(code);
                        }
                    },
                    () -> this.setFocused(null)
            ));
        }

        if (SignTemplatesManager.isShowEditorBar()) {
            int toolsX = Math.max(4, (this.width - SignToolsWidget.BAR_WIDTH) / 2);
            int toolsY = showColorBar ? (8 + ColorFormattingBarWidget.BAR_HEIGHT + 4) : 10;

            this.addRenderableWidget(new SignToolsWidget(
                    toolsX,
                    toolsY,
                    () -> this.messages != null ? this.messages.clone() : new String[]{"", "", "", ""},
                    lines -> {
                        if (lines == null) return;
                        int savedLine = this.line;
                        for (int i = 0; i < 4 && i < lines.length; i++) {
                            this.line = i;
                            this.setMessage(lines[i] != null ? lines[i] : "");
                        }
                        this.line = Math.clamp(savedLine, 0, 3);
                        if (this.signField != null) {
                            this.signField.setCursorToEnd();
                        }
                    },
                    () -> this.setFocused(null)
            ));
        }
    }
}
