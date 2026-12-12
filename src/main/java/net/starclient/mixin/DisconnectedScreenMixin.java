package net.starclient.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.starclient.module.AutoRespawnReconnectState;
import org.jspecify.annotations.NonNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisconnectedScreen.class)
public abstract class DisconnectedScreenMixin extends Screen {

    @Shadow
    @Final
    private DisconnectionDetails details;

    protected DisconnectedScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void starclient$onInit(CallbackInfo ci) {
        String reason = (this.details != null && this.details.reason() != null)
                ? this.details.reason().getString()
                : "";
        AutoRespawnReconnectState.onDisconnectedScreenOpened(this, reason);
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
        //? if >=26.4 {
        /*
        super.extractRenderState(extractor);
        */
        //?} else {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        //?}
        String reason = (this.details != null && this.details.reason() != null)
                ? this.details.reason().getString()
                : "";
        AutoRespawnReconnectState.renderScreenOverlay(extractor, this, mouseX, mouseY, reason);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean action) {
        if (AutoRespawnReconnectState.mouseClicked(this, event)) {
            return true;
        }
        return super.mouseClicked(event, action);
    }
}
