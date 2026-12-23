package net.starclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.starclient.StarClient;
import net.starclient.gui.HudLayout;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Multi-card custom variable text HUD manager (EvergreenHUD-style).
 * Supports up to 6 draggable, individually scalable cards with multi-line templates,
 * {@code &} color codes, and zero-GC cached variable tokens.
 */
public final class CustomTextHudManager {
    public static final int CARD_COUNT = 6;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.US);

    public static final String[] HUD_IDS = {
            HudLayout.CUSTOM_TEXT_1,
            HudLayout.CUSTOM_TEXT_2,
            HudLayout.CUSTOM_TEXT_3,
            HudLayout.CUSTOM_TEXT_4,
            HudLayout.CUSTOM_TEXT_5,
            HudLayout.CUSTOM_TEXT_6
    };

    public static final String[] TOKEN_LIST = {
            "{fps}", "{ping}", "{cps}", "{lmb}", "{rmb}",
            "{x}", "{y}", "{z}", "{coords}", "{biome}",
            "{direction}", "{speed}", "{tps}", "{mem}", "{day}",
            "{time}", "{server}", "{combo}", "{reach}", "{players}"
    };

    public static final class TextCard {
        public boolean enabled;
        public String name;
        public String template;
        public boolean transparentBg;
        public int bgColor;
        public int textColor;

        public TextCard(boolean enabled, String name, String template, boolean transparentBg, int bgColor, int textColor) {
            this.enabled = enabled;
            this.name = name;
            this.template = template;
            this.transparentBg = transparentBg;
            this.bgColor = bgColor;
            this.textColor = textColor;
        }
    }

    private static Module module;
    private static final TextCard[] CARDS = new TextCard[CARD_COUNT];
    private static final String[][] CACHED_LINES = new String[CARD_COUNT][];
    private static long lastRefreshMs = 0L;
    private static boolean loaded = false;

    static {
        resetDefaults();
    }

    private CustomTextHudManager() {
    }

    public static void setModule(Module mod) {
        module = mod;
    }

    public static Module getModule() {
        return module;
    }

    public static boolean isModuleEnabled() {
        return module != null && module.isEnabled();
    }

    public static void resetDefaults() {
        CARDS[0] = new TextCard(true, "Card 1", "&b{fps} FPS &7• &a{ping}ms\n&f{biome} &7({x}, {y}, {z})", false, 0xFF0F172A, 0xFFFFFFFF);
        for (int i = 1; i < CARD_COUNT; i++) {
            CARDS[i] = new TextCard(false, "Card " + (i + 1), "&b{time} &7• &f{direction}", false, 0xFF0F172A, 0xFFFFFFFF);
        }
        invalidateCache();
    }

    public static void invalidateCache() {
        lastRefreshMs = 0L;
        for (int i = 0; i < CARD_COUNT; i++) {
            CACHED_LINES[i] = null;
        }
    }

    public static TextCard getCard(int index) {
        ensureLoaded();
        if (index < 0 || index >= CARD_COUNT) return null;
        return CARDS[index];
    }

    public static int indexForHudId(String hudId) {
        for (int i = 0; i < HUD_IDS.length; i++) {
            if (HUD_IDS[i].equals(hudId)) return i;
        }
        return -1;
    }

    public static String[] getResolvedLines(int index, Minecraft mc) {
        ensureLoaded();
        if (index < 0 || index >= CARD_COUNT) return new String[0];
        long now = System.currentTimeMillis();
        if (now - lastRefreshMs >= 100L || CACHED_LINES[index] == null) {
            if (now - lastRefreshMs >= 100L) {
                lastRefreshMs = now;
                for (int i = 0; i < CARD_COUNT; i++) {
                    CACHED_LINES[i] = null;
                }
            }
            String template = CARDS[index].template == null ? "" : CARDS[index].template;
            String resolved = resolveTokens(template, mc).replace('&', '§');
            CACHED_LINES[index] = resolved.isEmpty() ? new String[]{" "} : resolved.split("\\n", -1);
        }
        return CACHED_LINES[index];
    }

    public static String resolveTokens(String template, Minecraft mc) {
        if (template == null || template.isEmpty() || template.indexOf('{') < 0) {
            return template == null ? "" : template;
        }
        int fps = mc != null ? mc.getFps() : 0;
        int ping = 0;
        int players = 0;
        String server = "Menu";
        int x = 0, y = 0, z = 0;
        String biome = "Plains";
        String dir = "N";
        String speed = "0.0";
        long day = 0L;
        if (mc != null && mc.player != null) {
            x = (int) Math.floor(mc.player.getX());
            y = (int) Math.floor(mc.player.getY());
            z = (int) Math.floor(mc.player.getZ());
            Direction d = mc.player.getDirection();
            dir = switch (d) {
                case NORTH -> "N";
                case SOUTH -> "S";
                case EAST -> "E";
                case WEST -> "W";
                default -> d.getName();
            };
            double spd = Math.hypot(mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo) * 20.0;
            speed = String.format(Locale.ROOT, "%.1f", spd);
            if (mc.player.connection != null) {
                var pi = mc.player.connection.getPlayerInfo(mc.player.getUUID());
                if (pi != null) ping = pi.getLatency();
                players = mc.player.connection.getOnlinePlayers().size();
            }
            if (mc.level != null) {
                day = Math.max(0L, mc.level.getOverworldClockTime() / 24000L);
                var holder = mc.level.getBiome(mc.player.blockPosition());
                String key = holder.unwrapKey().map(k -> k.identifier().getPath()).orElse("unknown");
                biome = capitalize(key.replace('_', ' '));
            }
            if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null) {
                server = mc.getCurrentServer().ip;
            } else if (mc.isLocalServer()) {
                server = "Singleplayer";
            }
        }
        int lmb = net.starclient.gui.HudOverlay.getLeftCps();
        int rmb = net.starclient.gui.HudOverlay.getRightCps();
        int combo = CombatStatsTracker.getComboCount(4.0);
        String reach = String.format(Locale.ROOT, "%.2f", CombatStatsTracker.getLastReachDistance(5.0));
        String tps = String.format(Locale.ROOT, "%.1f", ServerSessionTracker.getEstimatedTps(mc));
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = Math.max(1L, rt.maxMemory() / (1024L * 1024L));
        String mem = (usedMb * 100L / maxMb) + "%";
        String time = LocalTime.now().format(TIME_FMT);

        return template
                .replace("{fps}", String.valueOf(fps))
                .replace("{ping}", String.valueOf(ping))
                .replace("{cps}", lmb + " | " + rmb)
                .replace("{lmb}", String.valueOf(lmb))
                .replace("{rmb}", String.valueOf(rmb))
                .replace("{x}", String.valueOf(x))
                .replace("{y}", String.valueOf(y))
                .replace("{z}", String.valueOf(z))
                .replace("{coords}", x + ", " + y + ", " + z)
                .replace("{biome}", biome)
                .replace("{direction}", dir)
                .replace("{speed}", speed)
                .replace("{tps}", tps)
                .replace("{mem}", mem)
                .replace("{day}", String.valueOf(day))
                .replace("{time}", time)
                .replace("{server}", server)
                .replace("{combo}", String.valueOf(combo))
                .replace("{reach}", reach)
                .replace("{players}", String.valueOf(players));
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        String[] parts = s.split(" ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (p.isEmpty()) continue;
            if (i > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static Path getFile() {
        Minecraft mc = Minecraft.getInstance();
        Path base = (mc != null && mc.gameDirectory != null) ? mc.gameDirectory.toPath() : Path.of(".");
        return base.resolve(StarClient.CONFIG_FOLDER).resolve("custom_huds.json");
    }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path file = getFile();
        if (!Files.isRegularFile(file)) return;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (parsed.isJsonObject()) {
                fromJson(parsed.getAsJsonObject());
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed loading custom_huds.json: {}", e.toString());
        }
    }

    public static synchronized void save() {
        Path file = getFile();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(toJson()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            StarClient.LOGGER.warn("Failed saving custom_huds.json: {}", e.toString());
        }
    }

    public static JsonObject toJson() {
        JsonObject root = new JsonObject();
        JsonArray arr = new JsonArray();
        for (int i = 0; i < CARD_COUNT; i++) {
            TextCard c = CARDS[i];
            JsonObject o = new JsonObject();
            o.addProperty("enabled", c.enabled);
            o.addProperty("name", c.name);
            o.addProperty("template", c.template);
            o.addProperty("transparentBg", c.transparentBg);
            o.addProperty("bgColor", c.bgColor);
            o.addProperty("textColor", c.textColor);
            arr.add(o);
        }
        root.add("cards", arr);
        return root;
    }

    public static void fromJson(JsonObject root) {
        if (root == null || !root.has("cards") || !root.get("cards").isJsonArray()) return;
        JsonArray arr = root.getAsJsonArray("cards");
        for (int i = 0; i < Math.min(CARD_COUNT, arr.size()); i++) {
            if (!arr.get(i).isJsonObject()) continue;
            JsonObject o = arr.get(i).getAsJsonObject();
            TextCard c = CARDS[i];
            if (o.has("enabled")) c.enabled = o.get("enabled").getAsBoolean();
            if (o.has("name")) c.name = o.get("name").getAsString();
            if (o.has("template")) c.template = o.get("template").getAsString();
            if (o.has("transparentBg")) c.transparentBg = o.get("transparentBg").getAsBoolean();
            if (o.has("bgColor")) c.bgColor = o.get("bgColor").getAsInt();
            if (o.has("textColor")) c.textColor = o.get("textColor").getAsInt();
        }
        invalidateCache();
    }
}
