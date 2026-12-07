package net.starclient.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Mixin configuration plugin that automatically disables Star Client mixin hooks
 * which overlap with installed external optimization mods (such as Sodium).
 */
public final class StarMixinPlugin implements IMixinConfigPlugin {
    private boolean hasSodium;

    @Override
    public void onLoad(String mixinPackage) {
        try {
            this.hasSodium = FabricLoader.getInstance().isModLoaded("sodium");
        } catch (Throwable t) {
            this.hasSodium = false;
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if ("net.starclient.mixin.SodiumWorldRendererCompatMixin".equals(mixinClassName)
                || "net.starclient.mixin.SodiumRenderSectionManagerCompatMixin".equals(mixinClassName)) {
            if (!this.hasSodium) {
                return false;
            }
            ClassLoader cl = StarMixinPlugin.class.getClassLoader();
            return cl.getResource("net/caffeinemc/mods/sodium/client/render/SodiumWorldRenderer.class") != null
                    && cl.getResource("net/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager.class") != null;
        }
        if (this.hasSodium) {
            if ("net.starclient.mixin.TextureAtlasMixin".equals(mixinClassName)
                    || "net.starclient.mixin.HalfTransparentBlockMixin".equals(mixinClassName)
                    || "net.starclient.mixin.LiquidBlockMixin".equals(mixinClassName)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
