package net.starclient.mixin;

//? if >=26.3 {
/*
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
*/
//?} else {
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
//?}
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes internal {@link RenderTarget} backing dimensions and GPU textures so
 * {@code ResolutionScaleState} can redirect world rendering into a scaled target
 * without breaking cached {@code RenderTarget} references across vanilla, Sodium, or Distant Horizons.
 */
@Mixin(RenderTarget.class)
public interface RenderTargetAccessor {
    @Accessor("width")
    int starclient$getWidth();

    @Accessor("width")
    void starclient$setWidth(int width);

    @Accessor("height")
    int starclient$getHeight();

    @Accessor("height")
    void starclient$setHeight(int height);

    @Accessor("colorTexture")
    GpuTexture starclient$getColorTexture();

    @Accessor("colorTexture")
    void starclient$setColorTexture(GpuTexture texture);

    @Accessor("colorTextureView")
    GpuTextureView starclient$getColorTextureView();

    @Accessor("colorTextureView")
    void starclient$setColorTextureView(GpuTextureView view);

    @Accessor("depthTexture")
    GpuTexture starclient$getDepthTexture();

    @Accessor("depthTexture")
    void starclient$setDepthTexture(GpuTexture texture);

    @Accessor("depthTextureView")
    GpuTextureView starclient$getDepthTextureView();

    @Accessor("depthTextureView")
    void starclient$setDepthTextureView(GpuTextureView view);

    //? if >=26.3 {
    /*
    @Accessor("colorFormat")
    GpuFormat starclient$getFormat();

    @Accessor("depthFormat")
    GpuFormat starclient$getDepthFormat();
    */
    //?} else {
    @Accessor("format")
    GpuFormat starclient$getFormat();
    //?}
}
