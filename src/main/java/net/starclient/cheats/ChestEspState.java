package net.starclient.cheats;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.starclient.module.ScannerBudget;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ChestEspState {
    public record Entry(BlockPos pos, String label, int color) {
    }

    private static List<Entry> entries = new ArrayList<>();
    private static List<Entry> stagingEntries = new ArrayList<>();
    private static boolean sweepActive = false;
    private static int sweepPcx = 0;
    private static int sweepPcz = 0;
    private static int sweepChunkRadius = 0;
    private static int sweepCx = 0;
    private static int sweepCz = 0;

    private ChestEspState() {
    }

    public static List<Entry> getEntries() {
        return entries;
    }

    public static void clear() {
        entries.clear();
        stagingEntries.clear();
        sweepActive = false;
    }

    public static void update(Minecraft client, double range) {
        if (client.player == null || client.level == null) {
            clear();
            return;
        }
        if (!ScannerBudget.hasBudget(40_000L)) {
            return;
        }

        long startNs = System.nanoTime();
        if (!sweepActive) {
            stagingEntries.clear();
            sweepChunkRadius = (int) (range / 16.0) + 1;
            sweepPcx = client.player.chunkPosition().x();
            sweepPcz = client.player.chunkPosition().z();
            sweepCx = -sweepChunkRadius;
            sweepCz = -sweepChunkRadius;
            sweepActive = true;
        }

        double rangeSqr = range * range;
        int chunksProcessed = 0;

        while (sweepCx <= sweepChunkRadius) {
            while (sweepCz <= sweepChunkRadius) {
                int wcx = sweepPcx + sweepCx;
                int wcz = sweepPcz + sweepCz;
                if (client.level.hasChunk(wcx, wcz)) {
                    LevelChunk chunk = client.level.getChunk(wcx, wcz);
                    for (Map.Entry<BlockPos, BlockEntity> blockEntity : chunk.getBlockEntities().entrySet()) {
                        BlockPos pos = blockEntity.getKey();
                        double distSqr = client.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                        if (distSqr > rangeSqr) continue;

                        BlockEntity be = blockEntity.getValue();
                        String label = null;
                        int color = 0;
                        if (be instanceof ChestBlockEntity) {
                            label = "Chest";
                            color = 0xFFFACC15;
                        } else if (be instanceof BarrelBlockEntity) {
                            label = "Barrel";
                            color = 0xFFF59E0B;
                        } else if (be instanceof EnderChestBlockEntity) {
                            label = "Ender Chest";
                            color = 0xFFA855F7;
                        } else if (be instanceof ShulkerBoxBlockEntity) {
                            label = "Shulker Box";
                            color = 0xFFEC4899;
                        }
                        if (label == null) continue;

                        stagingEntries.add(new Entry(pos, label, color));
                    }
                }
                chunksProcessed++;
                sweepCz++;
                if ((chunksProcessed & 3) == 0 && !ScannerBudget.hasBudget(System.nanoTime() - startNs + 30_000L)) {
                    ScannerBudget.consumeNs(System.nanoTime() - startNs);
                    return;
                }
            }
            sweepCz = -sweepChunkRadius;
            sweepCx++;
        }

        List<Entry> old = entries;
        entries = stagingEntries;
        stagingEntries = old;
        stagingEntries.clear();
        sweepActive = false;
        ScannerBudget.consumeNs(System.nanoTime() - startNs);
    }
}
