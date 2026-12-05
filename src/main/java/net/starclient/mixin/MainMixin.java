package net.starclient.mixin;

import com.mojang.datafixers.DSL;
import net.minecraft.client.main.Main;
import net.minecraft.util.datafix.DataFixers;
import net.starclient.StartupOptimizer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

@Mixin(Main.class)
public abstract class MainMixin {

    @Inject(method = "main", at = @At("HEAD"))
    private static void starclient$markMainStart(String[] args, CallbackInfo ci) {
        StartupOptimizer.markMainStart();
    }

    @Redirect(
            method = "main",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/datafix/DataFixers;optimize(Ljava/util/Set;)Ljava/util/concurrent/CompletableFuture;"
            )
    )
    private static CompletableFuture<?> starclient$asyncDataFixerOptimize(Set<DSL.TypeReference> references) {
        if (!StartupOptimizer.isAsyncDataFixerStartup()) {
            StartupOptimizer.markDfuStart(false);
            CompletableFuture<?> future = DataFixers.optimize(references);
            if (future != null) {
                future.whenComplete((r, err) -> StartupOptimizer.markDfuCompleted());
            } else {
                StartupOptimizer.markDfuCompleted();
            }
            return future;
        }

        StartupOptimizer.markDfuStart(true);
        CompletableFuture<Void> outer = new CompletableFuture<>();
        Thread dfuLoader = new Thread(() -> {
            try {
                CompletableFuture<?> inner = DataFixers.optimize(references);
                if (inner != null) {
                    inner.whenComplete((r, err) -> {
                        StartupOptimizer.markDfuCompleted();
                        if (err != null) {
                            outer.completeExceptionally(err);
                        } else {
                            outer.complete(null);
                        }
                    });
                } else {
                    StartupOptimizer.markDfuCompleted();
                    outer.complete(null);
                }
            } catch (Throwable t) {
                StartupOptimizer.markDfuCompleted();
                outer.completeExceptionally(t);
            }
        }, "starclient-dfu-loader");
        dfuLoader.setDaemon(true);
        dfuLoader.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
        dfuLoader.start();
        return outer;
    }

    @Redirect(
            method = "main",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;"
            )
    )
    private static Object starclient$skipBlockingDfuJoin(CompletableFuture<?> future) {
        if (StartupOptimizer.isAsyncDataFixerStartup()) {
            return null;
        }
        return future.join();
    }
}
