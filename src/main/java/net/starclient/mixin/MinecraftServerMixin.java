package net.starclient.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkLoadCounter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.storage.ServerLevelData;
import net.starclient.module.ChunkGenThreadManager;
import net.starclient.module.PerformanceState;
import net.starclient.module.WorldEngineState;
import net.starclient.module.WorldLoadTelemetry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.locks.LockSupport;

/**
 * Integrates Smart World Engine timing, loading-screen thread bursting, and Balanced Fast World-Entry
 * into {@link MinecraftServer} while preserving 100% vanilla behavior when toggled off.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

    @Shadow
    protected abstract void waitUntilNextTick();

    @Inject(method = "loadLevel", at = @At("HEAD"))
    private void starclient$onServerLoadLevelHead(CallbackInfo ci) {
        ChunkGenThreadManager.enterLoadingBurst();
        WorldLoadTelemetry.onServerLoadStart((MinecraftServer) (Object) this);
    }

    @Inject(method = "createLevels", at = @At("RETURN"))
    private void starclient$onServerCreateLevelsReturn(CallbackInfo ci) {
        WorldLoadTelemetry.onCreateLevelsEnd();
    }

    @Inject(method = "setInitialSpawn", at = @At("HEAD"))
    private static void starclient$onSetInitialSpawnHead(
            ServerLevel level,
            ServerLevelData levelData,
            boolean bonusChest,
            boolean debugWorld,
            LevelLoadListener listener,
            CallbackInfo ci) {
        WorldLoadTelemetry.onSpawnSearchStart();
    }

    @Inject(method = "setInitialSpawn", at = @At("RETURN"))
    private static void starclient$onSetInitialSpawnReturn(
            ServerLevel level,
            ServerLevelData levelData,
            boolean bonusChest,
            boolean debugWorld,
            LevelLoadListener listener,
            CallbackInfo ci) {
        WorldLoadTelemetry.onSpawnSearchEnd();
    }

    @Inject(method = "prepareLevels", at = @At("HEAD"))
    private void starclient$onPrepareLevelsHead(CallbackInfo ci) {
        WorldLoadTelemetry.onPrepareLevelsStart();
    }

    @Inject(method = "prepareLevels", at = @At("RETURN"))
    private void starclient$onPrepareLevelsReturn(CallbackInfo ci) {
        WorldLoadTelemetry.onPrepareLevelsEnd();
        ChunkGenThreadManager.exitLoadingBurst();
    }

    @Redirect(
            method = "prepareLevels",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/MinecraftServer;waitUntilNextTick()V"
            )
    )
    private void starclient$fastPollPrepareLevels(MinecraftServer server) {
        if (!PerformanceState.isFastWorldEntryEnabled()) {
            this.waitUntilNextTick();
            return;
        }
        while (((MinecraftServerAccessor) server).starclient$pollTask()) {
            // Drain ready chunk callbacks immediately
        }
        LockSupport.parkNanos(500_000L); // 0.5ms responsive poll vs vanilla tick delay
    }

    @Redirect(
            method = "prepareLevels",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ChunkLoadCounter;pendingChunks()I"
            )
    )
    private int starclient$fastEntryPendingChunks(ChunkLoadCounter counter) {
        int pending = counter.pendingChunks();
        if (pending > 0 && WorldEngineState.shouldFinishPrepareLevelsEarly(
                (MinecraftServer) (Object) this, counter, pending)) {
            return 0;
        }
        return pending;
    }
}
