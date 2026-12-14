package net.starclient.mixin;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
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
    private static boolean detectedSodium;
    private static boolean detectedIris;
    private boolean hasSodium;
    private boolean hasIris;

    @Override
    public void onLoad(String mixinPackage) {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            this.hasSodium = loader.isModLoaded("sodium");
            this.hasIris = loader.isModLoaded("iris");
            detectedSodium = this.hasSodium;
            detectedIris = this.hasIris;
        } catch (Throwable t) {
            this.hasSodium = false;
            this.hasIris = false;
        }
    }

    public static boolean isSodiumLoaded() {
        return detectedSodium;
    }

    public static boolean isIrisLoaded() {
        return detectedIris;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if ("net.starclient.mixin.FirstPersonHandsAndItemsMixin".equals(mixinClassName)) {
            return isMinecraftAtLeast(26, 3);
        }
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

    /** Returns the running Minecraft version string (e.g. "26.2" or "26.3"), or "" if unavailable. */
    public static String getMinecraftVersion() {
        return FabricLoader.getInstance()
                .getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("");
    }

    /** Returns true when the running Minecraft version is >= major.minor. */
    public static boolean isMinecraftAtLeast(int major, int minor) {
        try {
            Version target = Version.parse(major + "." + minor);
            return FabricLoader.getInstance()
                    .getModContainer("minecraft")
                    .map(c -> c.getMetadata().getVersion().compareTo(target) >= 0)
                    .orElse(false);
        } catch (Throwable ignored) {
            return false;
        }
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
