package net.starclient.gui;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;
import net.starclient.StarClient;
import net.starclient.module.Module;
import net.starclient.module.PerformanceState;
import net.starclient.module.ServerSessionTracker;
import net.starclient.setting.BooleanSetting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ServerInfoRenderer {
    private static final float[] TPS_SPARK_BUF = new float[32];
    private static long lastCacheMs = 0L;
    private static int cachedFlags = -1;
    private static boolean cachedHasPlayer = false;
    private static Module cachedMod = null;
    private static Font cachedFont = null;
    private static List<String> cachedLines = List.of();
    private static int cachedWidth = HudLayout.STAT_WIDTH;
    private static double cachedTps = 20.0;

    private ServerInfoRenderer() {
    }

    public static List<String> buildLines(Minecraft client, Module module) {
        return getLinesSnapshot(client, module, client != null ? client.font : null);
    }

    private static List<String> getLinesSnapshot(Minecraft client, Module module, Font font) {
        boolean showIp = module == null || !(module.getSetting("Show IP / World") instanceof BooleanSetting bs) || bs.getValue();
        boolean showBrand = module == null || !(module.getSetting("Show Server Brand") instanceof BooleanSetting bs) || bs.getValue();
        boolean showVersion = module == null || !(module.getSetting("Show Version") instanceof BooleanSetting bs) || bs.getValue();
        boolean showTps = module == null || !(module.getSetting("Show TPS") instanceof BooleanSetting bs) || bs.getValue();
        boolean showHealth = module == null || !(module.getSetting("Show Connection Health") instanceof BooleanSetting bs) || bs.getValue();
        boolean showSession = module == null || !(module.getSetting("Show Session Time") instanceof BooleanSetting bs) || bs.getValue();
        boolean compact = module != null && module.getSetting("Compact Mode") instanceof BooleanSetting bs && bs.getValue();
        ServerSessionTracker.ConnectionHealth health = ServerSessionTracker.getConnectionHealth(client);
        int flags = (showIp ? 1 : 0) | (showBrand ? 2 : 0) | (showVersion ? 4 : 0)
                | (showTps ? 8 : 0) | (showSession ? 16 : 0) | (compact ? 32 : 0)
                | (showHealth ? 64 : 0) | (health.ordinal() << 7);
        boolean hasPlayer = client != null && client.player != null;
        long now = System.currentTimeMillis();

        if (PerformanceState.isSmartHudCaching()
                && module == cachedMod
                && font == cachedFont
                && flags == cachedFlags
                && hasPlayer == cachedHasPlayer
                && !cachedLines.isEmpty()
                && (now - lastCacheMs) < 100L) {
            return cachedLines;
        }

        String ipOrWorld = "Singleplayer";
        String version = SharedConstants.getCurrentVersion().name();
        if (client != null) {
            if (!client.isLocalServer() && client.getCurrentServer() != null) {
                ServerData sd = client.getCurrentServer();
                ipOrWorld = !sd.ip.isBlank() ? sd.ip : sd.name;
                if (!sd.version.getString().isBlank()) {
                    version = sd.version.getString();
                }
            } else if (client.isLocalServer() && client.getSingleplayerServer() != null) {
                ipOrWorld = client.getSingleplayerServer().getWorldData().getLevelName();
            } else if (client.player == null) {
                ipOrWorld = "mc.hypixel.net";
            }
        }

        String brand = "Vanilla";
        if (client != null && client.player != null) {
            String sb = client.player.connection.serverBrand();
            if (sb != null && !sb.isBlank()) {
                brand = sb;
            }
        } else {
            brand = "Paper";
        }

        double tps = ServerSessionTracker.getEstimatedTps(client);
        String tpsStr = String.format(Locale.US, "%.1f TPS", tps);
        String sessionStr = ServerSessionTracker.getFormattedSessionDuration();

        List<String> parts = new ArrayList<>(5);
        if (showIp) parts.add(compact ? ipOrWorld : ("Server: " + ipOrWorld));
        if (showBrand) parts.add(compact ? brand : ("Brand: " + brand));
        if (showVersion) parts.add(compact ? ("v" + version) : ("Version: " + version));
        if (showTps) parts.add(compact ? tpsStr : ("TPS: " + String.format(Locale.US, "%.1f", tps)));
        if (showHealth) parts.add(compact ? health.label() : ("Health: " + health.label()));
        if (showSession) parts.add(compact ? sessionStr : ("Session: " + sessionStr));

        if (parts.isEmpty()) {
            parts.add("Server: " + ipOrWorld);
        }

        List<String> result = compact ? List.of(String.join(" • ", parts)) : List.copyOf(parts);
        int maxW = HudLayout.STAT_WIDTH;
        if (font != null) {
            for (String line : result) {
                maxW = Math.max(maxW, font.width(line) + 14);
            }
        }
        cachedLines = result;
        cachedWidth = maxW;
        cachedTps = tps;
        cachedFlags = flags;
        cachedHasPlayer = hasPlayer;
        cachedMod = module;
        cachedFont = font;
        lastCacheMs = now;
        return result;
    }

    public static int getWidth(Font font, Minecraft client, Module module) {
        getLinesSnapshot(client, module, font);
        return cachedWidth;
    }

    public static int getHeight(Minecraft client, Module module) {
        List<String> lines = getLinesSnapshot(client, module, client != null ? client.font : null);
        int base = lines.size() <= 1 ? HudLayout.ELEMENT_HEIGHT : (8 + lines.size() * 11);
        boolean showSpark = module != null && module.getSetting("Show TPS Sparkline") instanceof BooleanSetting bs && bs.getValue();
        return showSpark ? (base + 14) : base;
    }

    public static void render(GuiGraphicsExtractor extractor, Minecraft client, Module module, HudLayout layout, int screenW, int screenH) {
        if (module == null || !module.isEnabled()) {
            return;
        }
        List<String> lines = getLinesSnapshot(client, module, client.font);
        int w = cachedWidth;
        boolean showSpark = module.getSetting("Show TPS Sparkline") instanceof BooleanSetting bs && bs.getValue();
        int h = getHeight(client, module);
        int x = layout.effectiveX(HudLayout.SERVER_INFO, screenW, w);
        int y = layout.effectiveY(HudLayout.SERVER_INFO, screenH);

        if (!module.isTransparentBackground()) {
            int boxBg = (module.getBackgroundColor() & 0x00FFFFFF) | 0xCC000000;
            GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 4, boxBg);
            GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 4, 0x28FFFFFF);
        }

        double tps = PerformanceState.isSmartHudCaching() ? cachedTps : ServerSessionTracker.getEstimatedTps(client);
        ServerSessionTracker.ConnectionHealth health = ServerSessionTracker.getConnectionHealth(client);
        int textColor = module.getTextColor();
        boolean textShadow = StarClient.getInstance().getClientSettings().isHudTextShadow();
        int ty = y + 5;
        for (String line : lines) {
            int lineCol = textColor;
            if (line.startsWith("TPS:")) {
                lineCol = tps >= 18.0 ? textColor : (tps >= 14.0 ? 0xFFFBBF24 : 0xFFF87171);
            } else if (line.startsWith("Health:")) {
                lineCol = health.color();
            }
            extractor.text(client.font, line, x + 6, ty, lineCol, textShadow);
            ty += 11;
        }

        if (showSpark) {
            int sparkX = x + 6;
            int sparkY = y + h - 14;
            int sparkW = Math.max(20, w - 12);
            int sparkH = 10;
            extractor.fill(sparkX, sparkY, sparkX + sparkW, sparkY + sparkH, 0x440B1220);
            int count = ServerSessionTracker.copyRecentTps(TPS_SPARK_BUF, Math.min(32, sparkW / 2));
            if (count > 0) {
                int barStep = Math.max(2, sparkW / Math.max(count, 1));
                int barW = Math.max(1, barStep - 1);
                for (int i = 0; i < count; i++) {
                    float sample = Math.clamp(TPS_SPARK_BUF[i], 0.0f, 20.0f);
                    int barH = Math.max(1, Math.round((sample / 20.0f) * (sparkH - 2)));
                    int bx = sparkX + i * barStep;
                    if (bx + barW > sparkX + sparkW) break;
                    int barCol = sample >= 18.0f ? 0xFF34D399 : (sample >= 14.0f ? 0xFFFACC15 : 0xFFF87171);
                    extractor.fill(bx, sparkY + sparkH - 1 - barH, bx + barW, sparkY + sparkH - 1, barCol);
                }
            }
        }
    }
}
