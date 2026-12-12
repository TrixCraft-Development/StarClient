package net.starclient.cheats;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.starclient.module.ScannerBudget;

import java.util.ArrayList;
import java.util.List;

public final class OreEspState {
    public record Entry(BlockPos pos, String label, int color) {
    }

    public enum Ore {
        DIAMOND("Diamond", 0xFF22D3EE, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
        IRON("Iron", 0xFFFB923C, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
        GOLD("Gold", 0xFFFACC15, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE),
        COAL("Coal", 0xFF64748B, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
        REDSTONE("Redstone", 0xFFEF4444, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
        LAPIS("Lapis", 0xFF3B82F6, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
        COPPER("Copper", 0xFFF97316, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
        EMERALD("Emerald", 0xFF34D399, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE),
        ANCIENT_DEBRIS("Ancient Debris", 0xFF92400E, Blocks.ANCIENT_DEBRIS);

        public final String label;
        public final int color;
        final Block[] blocks;

        Ore(String label, int color, Block... blocks) {
            this.label = label;
            this.color = color;
            this.blocks = blocks;
        }

        static Ore forBlock(Block block) {
            for (Ore ore : values()) {
                for (Block candidate : ore.blocks) {
                    if (candidate == block) return ore;
                }
            }
            return null;
        }
    }

    private static final int MAX_ENTRIES = 512;
    private static List<Entry> entries = new ArrayList<>();
    private static List<Entry> stagingEntries = new ArrayList<>();
    private static boolean sweepActive = false;
    private static int sweepR = 0;
    private static int sweepCenterX = 0;
    private static int sweepCenterY = 0;
    private static int sweepCenterZ = 0;
    private static int sweepDx = 0;
    private static int sweepDz = 0;

    private OreEspState() {
    }

    public static List<Entry> getEntries() {
        return entries;
    }

    public static void clear() {
        entries.clear();
        stagingEntries.clear();
        sweepActive = false;
    }

    public static void update(Minecraft client, double range, boolean[] enabled) {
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
            sweepR = (int) Math.ceil(range);
            sweepCenterX = client.player.blockPosition().getX();
            sweepCenterY = client.player.blockPosition().getY();
            sweepCenterZ = client.player.blockPosition().getZ();
            sweepDx = -sweepR;
            sweepDz = -sweepR;
            sweepActive = true;
        }

        double rangeSqr = range * range;
        int minY = Math.max(client.level.getMinY(), sweepCenterY - sweepR);
        int maxY = Math.min(client.level.getMaxY() - 1, sweepCenterY + sweepR);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int columns = 0;

        while (sweepDx <= sweepR) {
            while (sweepDz <= sweepR) {
                int wx = sweepCenterX + sweepDx;
                int wz = sweepCenterZ + sweepDz;
                pos.set(wx, sweepCenterY, wz);
                if (client.level.isLoaded(pos)) {
                    for (int wy = minY; wy <= maxY; wy++) {
                        double dx = (wx + 0.5) - client.player.getX();
                        double dy = (wy + 0.5) - client.player.getY();
                        double dz = (wz + 0.5) - client.player.getZ();
                        if (dx * dx + dy * dy + dz * dz > rangeSqr) continue;
                        pos.set(wx, wy, wz);
                        Ore ore = Ore.forBlock(client.level.getBlockState(pos).getBlock());
                        if (ore == null || !enabled[ore.ordinal()]) continue;
                        stagingEntries.add(new Entry(pos.immutable(), ore.label, ore.color));
                        if (stagingEntries.size() >= MAX_ENTRIES) {
                            finishSweep(startNs);
                            return;
                        }
                    }
                }
                columns++;
                sweepDz++;
                if ((columns & 15) == 0 && !ScannerBudget.hasBudget(System.nanoTime() - startNs + 30_000L)) {
                    ScannerBudget.consumeNs(System.nanoTime() - startNs);
                    return;
                }
            }
            sweepDz = -sweepR;
            sweepDx++;
        }

        finishSweep(startNs);
    }

    private static void finishSweep(long startNs) {
        List<Entry> old = entries;
        entries = stagingEntries;
        stagingEntries = old;
        stagingEntries.clear();
        sweepActive = false;
        ScannerBudget.consumeNs(System.nanoTime() - startNs);
    }
}
