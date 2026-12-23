package net.starclient.module;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 15x15 pixel-grid crosshair preset model, built-in presets, and share-code encoder/decoder.
 * Each row is stored as a 15-bit integer bitmask where bit {@code (14 - x)} represents pixel {@code x}
 * (or equivalently bit {@code x}: we use {@code 1 << x} for clarity).
 */
public final class CrosshairPreset {
    public static final int GRID_SIZE = 15;
    public static final int CENTER = GRID_SIZE / 2; // 7
    public static final String SHARE_PREFIX = "STAR-XHAIR:";

    public static final List<String> PRESET_NAMES = List.of(
            "Plus", "Chevron", "Brackets", "T-Dot", "Diamond", "Sniper"
    );

    private static final Map<String, int[]> BUILT_INS = new LinkedHashMap<>();

    static {
        BUILT_INS.put("Plus", fromStrings(
                "...............",
                "...............",
                "...............",
                ".......#.......",
                ".......#.......",
                ".......#.......",
                "...............",
                "...###.#.###...",
                "...............",
                ".......#.......",
                ".......#.......",
                ".......#.......",
                "...............",
                "...............",
                "..............."
        ));
        BUILT_INS.put("Chevron", fromStrings(
                "...............",
                "...............",
                "...............",
                "...............",
                "...............",
                "...............",
                "...............",
                ".......#.......",
                "......#.#......",
                ".....#...#.....",
                "....#.....#....",
                "...............",
                "...............",
                "...............",
                "..............."
        ));
        BUILT_INS.put("Brackets", fromStrings(
                "...............",
                "...............",
                "...............",
                "...............",
                "...##.....##...",
                "...#.......#...",
                "...#.......#...",
                "...#...#...#...",
                "...#.......#...",
                "...#.......#...",
                "...##.....##...",
                "...............",
                "...............",
                "...............",
                "..............."
        ));
        BUILT_INS.put("T-Dot", fromStrings(
                "...............",
                "...............",
                "...............",
                "...............",
                "...............",
                "...............",
                "...............",
                "..####.#.####..",
                "...............",
                ".......#.......",
                ".......#.......",
                ".......#.......",
                "...............",
                "...............",
                "..............."
        ));
        BUILT_INS.put("Diamond", fromStrings(
                "...............",
                "...............",
                "...............",
                ".......#.......",
                "......#.#......",
                ".....#...#.....",
                "....#.....#....",
                "...#...#...#...",
                "....#.....#....",
                ".....#...#.....",
                "......#.#......",
                ".......#.......",
                "...............",
                "...............",
                "..............."
        ));
        BUILT_INS.put("Sniper", fromStrings(
                ".......#.......",
                ".......#.......",
                ".......#.......",
                ".......#.......",
                "......###......",
                ".......#.......",
                "....#.....#....",
                "#####..#..#####",
                "....#.....#....",
                ".......#.......",
                "......###......",
                ".......#.......",
                ".......#.......",
                ".......#.......",
                ".......#......."
        ));
    }

    private CrosshairPreset() {
    }

    private static int[] fromStrings(String... lines) {
        int[] rows = new int[GRID_SIZE];
        for (int y = 0; y < Math.min(GRID_SIZE, lines.length); y++) {
            String line = lines[y];
            int mask = 0;
            for (int x = 0; x < Math.min(GRID_SIZE, line.length()); x++) {
                if (line.charAt(x) == '#') {
                    mask |= (1 << x);
                }
            }
            rows[y] = mask;
        }
        return rows;
    }

    public static boolean isBuiltIn(String name) {
        return name != null && BUILT_INS.containsKey(name);
    }

    public static int[] getPresetRows(String name) {
        int[] src = BUILT_INS.get(name);
        if (src == null) return new int[GRID_SIZE];
        return src.clone();
    }

    public static int[] emptyGrid() {
        return new int[GRID_SIZE];
    }

    public static int[] copyRows(int[] rows) {
        int[] out = new int[GRID_SIZE];
        if (rows != null) {
            System.arraycopy(rows, 0, out, 0, Math.min(GRID_SIZE, rows.length));
        }
        return out;
    }

    public static boolean isPixelSet(int[] rows, int x, int y) {
        if (rows == null || x < 0 || x >= GRID_SIZE || y < 0 || y >= GRID_SIZE) return false;
        return (rows[y] & (1 << x)) != 0;
    }

    public static void setPixel(int[] rows, int x, int y, boolean on) {
        if (rows == null || x < 0 || x >= GRID_SIZE || y < 0 || y >= GRID_SIZE) return;
        if (on) {
            rows[y] |= (1 << x);
        } else {
            rows[y] &= ~(1 << x);
        }
    }

    public static void invertRows(int[] rows) {
        if (rows == null) return;
        int fullMask = (1 << GRID_SIZE) - 1;
        for (int y = 0; y < Math.min(GRID_SIZE, rows.length); y++) {
            rows[y] = (~rows[y]) & fullMask;
        }
    }

    public static String encode(int[] rows) {
        byte[] bytes = new byte[GRID_SIZE * 2];
        for (int y = 0; y < GRID_SIZE; y++) {
            int mask = (rows != null && y < rows.length) ? (rows[y] & ((1 << GRID_SIZE) - 1)) : 0;
            bytes[y * 2] = (byte) ((mask >>> 8) & 0xFF);
            bytes[y * 2 + 1] = (byte) (mask & 0xFF);
        }
        return SHARE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static int[] decode(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (!s.startsWith(SHARE_PREFIX)) return null;
        String payload = s.substring(SHARE_PREFIX.length()).trim();
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(payload);
            if (bytes.length != GRID_SIZE * 2) return null;
            int[] rows = new int[GRID_SIZE];
            int fullMask = (1 << GRID_SIZE) - 1;
            for (int y = 0; y < GRID_SIZE; y++) {
                int hi = bytes[y * 2] & 0xFF;
                int lo = bytes[y * 2 + 1] & 0xFF;
                rows[y] = ((hi << 8) | lo) & fullMask;
            }
            return rows;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
