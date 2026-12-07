package net.starclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldCallback;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContextMapper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.starclient.module.CreateWorldPrewarmer;
import net.starclient.module.WorldLoadTelemetry;
import net.starclient.stats.ClientStatsManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin {

    @Unique
    private static final ThreadLocal<ResourceKey<WorldPreset>> starclient$openingPreset = new ThreadLocal<>();

    @Unique
    private static final ThreadLocal<Long> starclient$openStartNs = new ThreadLocal<>();

    @Inject(method = "openCreateWorldScreen", at = @At("HEAD"))
    private static void starclient$beforeOpenCreateWorld(
            Minecraft minecraft,
            Runnable onClose,
            Function<WorldLoader.DataLoadContext, WorldGenSettings> worldGenSettingsFactory,
            WorldCreationContextMapper mapper,
            ResourceKey<WorldPreset> worldPreset,
            CreateWorldCallback callback,
            CallbackInfo ci) {
        starclient$openingPreset.set(worldPreset);
        starclient$openStartNs.set(System.nanoTime());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Redirect(
            method = "openCreateWorldScreen",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/WorldLoader;load(Lnet/minecraft/server/WorldLoader$InitConfig;Lnet/minecraft/server/WorldLoader$WorldDataSupplier;Lnet/minecraft/server/WorldLoader$ResultFactory;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"
            )
    )
    private static CompletableFuture starclient$usePrewarmedCreateWorld(
            WorldLoader.InitConfig initConfig,
            WorldLoader.WorldDataSupplier worldDataSupplier,
            WorldLoader.ResultFactory resultFactory,
            Executor backgroundExecutor,
            Executor gameExecutor) {
        CompletableFuture<WorldCreationContext> prewarmed =
                CreateWorldPrewarmer.claimIfAvailable(starclient$openingPreset.get());
        if (prewarmed != null) {
            return prewarmed;
        }
        return WorldLoader.load(initConfig, worldDataSupplier, resultFactory, backgroundExecutor, gameExecutor);
    }

    @Inject(method = "openCreateWorldScreen", at = @At("RETURN"))
    private static void starclient$afterOpenCreateWorld(
            Minecraft minecraft,
            Runnable onClose,
            Function<WorldLoader.DataLoadContext, WorldGenSettings> worldGenSettingsFactory,
            WorldCreationContextMapper mapper,
            ResourceKey<WorldPreset> worldPreset,
            CreateWorldCallback callback,
            CallbackInfo ci) {
        Long startNs = starclient$openStartNs.get();
        if (startNs != null) {
            WorldLoadTelemetry.recordCreateWorldOpenMs((System.nanoTime() - startNs) / 1_000_000.0);
        }
        starclient$openingPreset.remove();
        starclient$openStartNs.remove();
    }

    @Inject(method = "onCreate", at = @At("HEAD"))
    private void onWorldCreated(CallbackInfo ci) {
        ClientStatsManager.getInstance().onWorldCreated();
    }
}
