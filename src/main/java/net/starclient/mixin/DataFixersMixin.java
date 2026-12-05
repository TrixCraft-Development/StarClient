package net.starclient.mixin;

import com.mojang.datafixers.DSL;
import net.minecraft.util.datafix.DataFixers;
import net.starclient.StartupOptimizer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

@Mixin(DataFixers.class)
public abstract class DataFixersMixin {

    @Unique
    private static final ThreadLocal<ExecutorService> starclient$lastOptimizePool = new ThreadLocal<>();

    @Redirect(
            method = "optimize",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/concurrent/Executors;newSingleThreadExecutor(Ljava/util/concurrent/ThreadFactory;)Ljava/util/concurrent/ExecutorService;"
            )
    )
    private static ExecutorService starclient$useMultiThreadDfuPool(ThreadFactory threadFactory) {
        if (!StartupOptimizer.isAsyncDataFixerStartup()) {
            return Executors.newSingleThreadExecutor(threadFactory);
        }
        int threads = Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 2, 4);
        ExecutorService pool = Executors.newFixedThreadPool(threads, threadFactory);
        starclient$lastOptimizePool.set(pool);
        return pool;
    }

    @Inject(method = "optimize", at = @At("RETURN"))
    private static void starclient$shutdownOptimizePoolWhenDone(
            Set<DSL.TypeReference> references,
            CallbackInfoReturnable<CompletableFuture<?>> cir) {
        ExecutorService pool = starclient$lastOptimizePool.get();
        starclient$lastOptimizePool.remove();
        if (pool == null) {
            return;
        }
        CompletableFuture<?> future = cir.getReturnValue();
        if (future != null) {
            future.whenComplete((r, err) -> pool.shutdown());
        } else {
            pool.shutdown();
        }
    }
}
