package net.starclient.mixin;

import com.mojang.blaze3d.platform.NativeImage;
//? if >=26.4 {
/*
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*/
//?} elif >=26.3 {
/*
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.DynamicTexture;
*/
//?} else {
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.DynamicTexture;
//?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.starclient.module.HitColorState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OverlayTexture.class)
public abstract class OverlayTextureMixin {

    //? if >=26.4 {
    /*
    @Unique
    private GpuTexture starclient$customTexture;

    @Unique
    private GpuTextureView starclient$customView;
    */
    //?} else {
    @Shadow
    @Final
    private DynamicTexture texture;
    //?}

    @Inject(method = "getTextureView", at = @At("HEAD"), cancellable = true)
    private void updateHitColorTexture(CallbackInfoReturnable<GpuTextureView> cir) {
        //? if >=26.4 {
        /*
        if (HitColorState.consumeDirty()) {
            int pixelColor = HitColorState.getOverlayPixelColor();
            GpuDevice device = RenderSystem.getDevice();
            if (this.starclient$customTexture == null || this.starclient$customTexture.isClosed()) {
                if (this.starclient$customView != null && !this.starclient$customView.isClosed()) {
                    this.starclient$customView.close();
                }
                this.starclient$customTexture = device.createTexture(
                        () -> "StarClient Entity Color Overlay",
                        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                        GpuFormat.RGBA8_UNORM,
                        16,
                        16,
                        1,
                        1);
                this.starclient$customView = device.createTextureView(this.starclient$customTexture);
            }
            try (NativeImage pixels = new NativeImage(16, 16, false)) {
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        if (y < 8) {
                            pixels.setPixel(x, y, pixelColor);
                        } else {
                            int alpha = (int) ((1.0F - (float) x / 15.0F * 0.75F) * 255.0F);
                            pixels.setPixel(x, y, ARGB.white(alpha));
                        }
                    }
                }
                pixels.writeToGpuTexture(device.createCommandEncoder(), this.starclient$customTexture);
            }
        }
        if (this.starclient$customView != null && !this.starclient$customView.isClosed()) {
            cir.setReturnValue(this.starclient$customView);
        }
        */
        //?} else {
        if (!HitColorState.consumeDirty()) return;
        int pixelColor = HitColorState.getOverlayPixelColor();
        NativeImage pixels = this.texture.getPixels();
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 16; x++) {
                pixels.setPixel(x, y, pixelColor);
            }
        }
        this.texture.upload();
        //?}
    }

    //? if >=26.4 {
    /*
    @Inject(method = "close", at = @At("TAIL"))
    private void closeCustomHitColorTexture(CallbackInfo ci) {
        if (this.starclient$customView != null && !this.starclient$customView.isClosed()) {
            this.starclient$customView.close();
        }
        this.starclient$customView = null;
        if (this.starclient$customTexture != null && !this.starclient$customTexture.isClosed()) {
            this.starclient$customTexture.close();
        }
        this.starclient$customTexture = null;
    }
    */
    //?}
}
