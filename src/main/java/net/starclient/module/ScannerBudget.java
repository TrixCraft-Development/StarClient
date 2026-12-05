package net.starclient.module;

/**
 * Shared per-tick microsecond budget (0.60 ms default) for heavy world scanners
 * ({@code WorldMapManager}, {@code OreEspState}, {@code ChestEspState}, {@code LightOverlayRenderer},
 * {@code MobCapState}, {@code StorageFinderManager}) so exploring or mega-storage rooms never spike 1% lows.
 */
public final class ScannerBudget {
    public static final long DEFAULT_BUDGET_NS = 600_000L; // 0.60 ms per tick

    private static long tickSpentNs = 0L;

    private ScannerBudget() {}

    public static void beginTick() {
        if (tickSpentNs > 0L) {
            ClientProfiler.recordScannersNs(tickSpentNs);
        }
        tickSpentNs = 0L;
    }

    public static boolean hasBudget() {
        return tickSpentNs < DEFAULT_BUDGET_NS;
    }

    public static boolean hasBudget(long reserveNs) {
        return tickSpentNs + reserveNs < DEFAULT_BUDGET_NS;
    }

    public static long remainingNs() {
        return Math.max(0L, DEFAULT_BUDGET_NS - tickSpentNs);
    }

    public static void consumeNs(long elapsedNs) {
        if (elapsedNs > 0L) {
            tickSpentNs += elapsedNs;
        }
    }

    public static long getTickSpentNs() {
        return tickSpentNs;
    }
}
