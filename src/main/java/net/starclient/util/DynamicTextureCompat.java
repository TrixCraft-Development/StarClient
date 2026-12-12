package net.starclient.util;

import com.mojang.blaze3d.platform.NativeImage;
//? if >=26.4 {
/*
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
*/
//?} else {
import net.minecraft.client.renderer.texture.DynamicTexture;
//?}
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

import java.util.function.Supplier;

public final class DynamicTextureCompat implements AutoCloseable {
    //? if >=26.4 {
    /*
    private final TextureResources resources;
    private NativeImage pixels;
    private boolean closed;
    */
    //?} else {
    private final DynamicTexture delegate;
    //?}

    public DynamicTextureCompat(Supplier<String> nameSupplier, NativeImage image) {
        //? if >=26.4 {
        /*
        this.pixels = image;
        this.resources = TextureResources.from2dImage(nameSupplier, image);
        */
        //?} else {
        this.delegate = new DynamicTexture(nameSupplier, image);
        //?}
    }

    public void register(TextureManager manager, Identifier id) {
        //? if >=26.4 {
        /*
        manager.registerProvider(id, new ExternalTextureProvider(this.resources));
        */
        //?} else {
        manager.register(id, this.delegate);
        //?}
    }

    public NativeImage getPixels() {
        //? if >=26.4 {
        /*
        return this.pixels;
        */
        //?} else {
        return this.delegate.getPixels();
        //?}
    }

    public void upload() {
        //? if >=26.4 {
        /*
        if (!this.closed && this.pixels != null) {
            this.pixels.writeToGpuTexture(
                    RenderSystem.getDevice().createCommandEncoder(),
                    this.resources.texture());
        }
        */
        //?} else {
        this.delegate.upload();
        //?}
    }

    @Override
    public void close() {
        //? if >=26.4 {
        /*
        if (!this.closed) {
            this.closed = true;
            this.resources.close();
            if (this.pixels != null) {
                this.pixels.close();
                this.pixels = null;
            }
        }
        */
        //?} else {
        this.delegate.close();
        //?}
    }
}
