package net.starclient.mixin;

//? if >=26.4 {
/*
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Unique;
import java.util.ArrayList;
import java.util.List;
*/
//?} else {
import net.minecraft.client.gui.font.TextFieldHelper;
//?}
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

    //? if >=26.4 {
    /*
    @Unique
    private EditBox starclient$lastSignBox;

    @Shadow
    private void setMessage(int line, String message) {
        throw new AssertionError();
    }
    */
    //?} else {
    @Shadow
    private TextFieldHelper signField;

    @Shadow
    private int line;

    @Shadow
    private void setMessage(String message) {
        throw new AssertionError();
    }
    //?}

    @Shadow
    @Final
    private String[] messages;

    protected AbstractSignEditScreenMixin(Component title) {
        super(title);
    }

    //? if >=26.4 {
    /*
    @Override
    public void setFocused(GuiEventListener listener) {
        if (listener instanceof EditBox eb) {
            this.starclient$lastSignBox = eb;
        }
        super.setFocused(listener);
    }

    @Unique
    private List<EditBox> starclient$getSignBoxes() {
        List<EditBox> boxes = new ArrayList<>(4);
        for (GuiEventListener child : this.children()) {
            if (child instanceof EditBox eb) {
                boxes.add(eb);
            }
        }
        return boxes;
    }

    @Unique
    private EditBox starclient$getActiveSignBox() {
        List<EditBox> boxes = starclient$getSignBoxes();
        for (EditBox eb : boxes) {
            if (eb.isFocused()) {
                return eb;
            }
        }
        if (this.starclient$lastSignBox != null && boxes.contains(this.starclient$lastSignBox)) {
            return this.starclient$lastSignBox;
        }
        return boxes.isEmpty() ? null : boxes.get(0);
    }
    */
    //?}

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
                        //? if >=26.4 {
                        /*
                        EditBox box = starclient$getActiveSignBox();
                        if (box != null) {
                            box.insertText(code);
                        }
                        */
                        //?} else {
                        if (this.signField != null) {
                            this.signField.insertText(code);
                        }
                        //?}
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
                        //? if >=26.4 {
                        /*
                        List<EditBox> boxes = starclient$getSignBoxes();
                        for (int i = 0; i < 4 && i < lines.length; i++) {
                            String text = lines[i] != null ? lines[i] : "";
                            this.setMessage(i, text);
                            if (i < boxes.size()) {
                                boxes.get(i).setValue(text);
                            }
                        }
                        EditBox active = starclient$getActiveSignBox();
                        if (active != null) {
                            active.moveCursorToEnd(false);
                        }
                        */
                        //?} else {
                        int savedLine = this.line;
                        for (int i = 0; i < 4 && i < lines.length; i++) {
                            this.line = i;
                            this.setMessage(lines[i] != null ? lines[i] : "");
                        }
                        this.line = Math.clamp(savedLine, 0, 3);
                        if (this.signField != null) {
                            this.signField.setCursorToEnd();
                        }
                        //?}
                    },
                    () -> this.setFocused(null)
            ));
        }
    }
}
