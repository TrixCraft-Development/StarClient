package net.starclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.starclient.StarClient;
import net.starclient.friend.FriendManager;
import net.starclient.mixin.PlayerTabOverlayAccessor;
import net.starclient.module.Module;
import net.starclient.module.ServerSessionTracker;
import net.starclient.setting.ModeSetting;
import net.starclient.setting.NumberSetting;
import net.starclient.setting.Setting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class TabListRenderer {

    private TabListRenderer() {
    }

    public static void render(GuiGraphicsExtractor graphics, PlayerTabOverlay tabOverlay, Scoreboard scoreboard, Objective objective, Module mod) {
        if (tabOverlay == null || mod == null) return;

        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        List<PlayerInfo> players = null;
        if (tabOverlay instanceof PlayerTabOverlayAccessor accessor) {
            try {
                players = accessor.invokeGetPlayerInfos();
            } catch (Throwable ignored) {
            }
        }
        if (players == null || players.isEmpty()) {
            players = client.player.connection.getListedOnlinePlayers().stream().limit(80).toList();
        }
        if (players.isEmpty()) return;

        boolean useClientTheme = getBool(mod, "Use Client Theme");
        boolean showPingNumbers = getBool(mod, "Show Ping Numbers");
        boolean showPlayerHeads = getBool(mod, "Show Player Heads");
        boolean showHeaderFooter = getBool(mod, "Show Header & Footer");
        boolean highlightSelf = getBool(mod, "Highlight Self");
        boolean highlightFriends = getBool(mod, "Highlight Friends");
        boolean showTopStatsBar = getBool(mod, "Show Top Stats Bar");
        boolean compactMode = getBool(mod, "Compact Mode");
        String sortMode = mod.getSetting("Sort Mode") instanceof ModeSetting ms ? ms.getValue() : "Vanilla";
        double opacity = getNum(mod);
        boolean rounded = getBool(mod, "Rounded Corners");
        boolean textShadow = getBool(mod, "Text Shadow");
        boolean transparent = mod.isTransparentBackground();

        if (!"Vanilla".equals(sortMode) && players.size() > 1) {
            UUID selfId = client.player.getUUID();
            List<PlayerInfo> sorted = new ArrayList<>(players);
            sorted.sort(buildComparator(sortMode, selfId, tabOverlay));
            players = sorted;
        }

        Font font = client.font;
        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();

        int totalCount = players.size();
        int maxRowsPerCol = compactMode ? 24 : 20;
        int maxCols = compactMode ? 5 : 4;
        int rows = Math.clamp(totalCount, 1, maxRowsPerCol);
        int cols = (totalCount + rows - 1) / rows;
        cols = Math.clamp(cols, 1, maxCols);
        rows = (totalCount + cols - 1) / cols;

        int friendCount = 0;
        UUID selfUuid = client.player.getUUID();
        int selfLatency = 0;
        for (PlayerInfo p : players) {
            if (p.getProfile().id().equals(selfUuid)) {
                selfLatency = Math.max(0, p.getLatency());
            } else if (FriendManager.isFriend(p.getProfile().name())) {
                friendCount++;
            }
        }

        // Measure max row content width
        int maxRowContentWidth = 0;
        int faceSize = compactMode ? 7 : 8;
        int faceStep = showPlayerHeads ? (faceSize + (compactMode ? 4 : 5)) : 0;
        for (PlayerInfo player : players) {
            Component nameComp = tabOverlay.getNameForDisplay(player);
            int nameW = font.width(nameComp);
            int pingW = showPingNumbers ? 32 : 14;

            int scoreW = 0;
            if (objective != null && scoreboard != null) {
                ScoreHolder scoreHolder = ScoreHolder.fromGameProfile(player.getProfile());
                ReadOnlyScoreInfo scoreInfo = scoreboard.getPlayerScoreInfo(scoreHolder, objective);
                if (scoreInfo != null) {
                    if (objective.getRenderType() == ObjectiveCriteria.RenderType.HEARTS) {
                        scoreW = font.width(scoreInfo.value() + " ❤") + 6;
                    } else {
                        Component scoreComp = scoreInfo.formatValue(objective.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT));
                        scoreW = font.width(scoreComp) + 6;
                    }
                }
            }

            int w = faceStep + nameW + scoreW + pingW + (compactMode ? 6 : 10);
            maxRowContentWidth = Math.max(maxRowContentWidth, w);
        }

        int minColW = compactMode ? 105 : 125;
        int colGap = compactMode ? 4 : 5;
        int colWidth = Math.max(minColW, maxRowContentWidth + 6);
        int maxAllowedColW = (screenW - 40 - (cols - 1) * colGap) / cols;
        colWidth = Math.clamp(maxAllowedColW, 85, colWidth);

        int padX = compactMode ? 4 : 6;
        int padY = compactMode ? 4 : 6;
        int rowHeight = compactMode ? 11 : 14;
        int rowGap = compactMode ? 1 : 2;
        int statsBarH = showTopStatsBar ? 15 : 0;

        String statsLeft = "Online: " + totalCount + (friendCount > 0 ? (" • Friends: " + friendCount) : "");
        String statsRight = client.isLocalServer()
                ? "Singleplayer • 20.0 TPS"
                : String.format(Locale.US, "TPS: %.1f • %dms (±%d)",
                        ServerSessionTracker.getEstimatedTps(client), selfLatency, ServerSessionTracker.getJitterMs());
        int statsMinWidth = showTopStatsBar ? (font.width(statsLeft) + font.width(statsRight) + 28) : 0;

        int cardWidth = Math.max(statsMinWidth, padX * 2 + cols * colWidth + (cols - 1) * colGap);
        int cardHeight = padY * 2 + statsBarH + rows * rowHeight + (rows - 1) * rowGap;
        int cardX = (screenW - cardWidth) / 2;

        Component header = null;
        Component footer = null;
        if (showHeaderFooter && tabOverlay instanceof PlayerTabOverlayAccessor accessor) {
            header = accessor.getHeader();
            footer = accessor.getFooter();
        }

        List<FormattedCharSequence> headerLines = (header != null && !header.getString().isEmpty())
                ? font.split(header, Math.clamp(cardWidth, 220, screenW - 40))
                : List.of();

        List<FormattedCharSequence> footerLines = (footer != null && !footer.getString().isEmpty())
                ? font.split(footer, Math.clamp(cardWidth, 220, screenW - 40))
                : List.of();

        int headerHeight = headerLines.isEmpty() ? 0 : (headerLines.size() * 10 + 4);
        int cardY = 12 + headerHeight;
        cardY = Math.clamp(cardY, 10, Math.max(10, screenH - cardHeight - 10));

        int radius = rounded ? 6 : 0;
        int accent = 0xFF38BDF8;
        if (StarClient.getInstance() != null) {
            accent = (StarClient.getInstance().getClientSettings().getMenuAccentColor() & 0x00FFFFFF) | 0xFF000000;
        }

        // Header text above card
        if (!headerLines.isEmpty()) {
            int hy = 10;
            for (FormattedCharSequence line : headerLines) {
                int lw = font.width(line);
                graphics.text(font, line, (screenW - lw) / 2, hy, 0xFFFFFFFF, textShadow);
                hy += 10;
            }
        }

        if (!transparent) {
            // Card Drop shadow
            GuiRenderUtils.drawDropShadow(graphics, cardX, cardY, cardWidth, cardHeight, radius, 3, 45);

            // Glass background
            int alpha = Math.clamp((int) Math.round(opacity * 255.0 / 100.0), 15, 255);
            int bgColor = (alpha << 24) | 0x080D1A;
            GuiRenderUtils.fillRoundedRect(graphics, cardX, cardY, cardWidth, cardHeight, radius, bgColor);

            // Card Outline
            if (useClientTheme) {
                int borderColor = (0x50 << 24) | (accent & 0x00FFFFFF);
                GuiRenderUtils.drawRoundedOutline(graphics, cardX, cardY, cardWidth, cardHeight, radius, borderColor);
            } else {
                GuiRenderUtils.drawRoundedOutline(graphics, cardX, cardY, cardWidth, cardHeight, radius, 0x22FFFFFF);
            }
        }

        // Top Stats Bar inside card header
        if (showTopStatsBar) {
            int barY = cardY + padY;
            graphics.text(font, statsLeft, cardX + padX + 2, barY + 1, 0xFFCBD5E1, textShadow);
            int rw = font.width(statsRight);
            double tps = ServerSessionTracker.getEstimatedTps(client);
            int rightCol = client.isLocalServer() ? 0xFF34D399 : (tps >= 18.0 ? 0xFF38BDF8 : (tps >= 14.0 ? 0xFFFACC15 : 0xFFF87171));
            graphics.text(font, statsRight, cardX + cardWidth - padX - rw - 2, barY + 1, rightCol, textShadow);
            graphics.fill(cardX + padX, barY + statsBarH - 3, cardX + cardWidth - padX, barY + statsBarH - 2, 0x26FFFFFF);
        }

        // Render player rows
        int textOffsetY = compactMode ? 2 : 3;
        for (int i = 0; i < totalCount; i++) {
            PlayerInfo player = players.get(i);
            int col = i / rows;
            int row = i % rows;
            int px = cardX + padX + col * (colWidth + colGap);
            int py = cardY + padY + statsBarH + row * (rowHeight + rowGap);
            int pw = colWidth;
            int ph = rowHeight;

            boolean isSelf = player.getProfile().id().equals(selfUuid);
            boolean isFriend = !isSelf && FriendManager.isFriend(player.getProfile().name());

            // Row background
            if (isSelf && highlightSelf) {
                int selfFill = useClientTheme ? ((0x30 << 24) | (accent & 0x00FFFFFF)) : 0x2838BDF8;
                GuiRenderUtils.fillRoundedRect(graphics, px, py, pw, ph, 3, selfFill);
                int selfBorder = useClientTheme ? ((0x55 << 24) | (accent & 0x00FFFFFF)) : 0x4438BDF8;
                GuiRenderUtils.drawRoundedOutline(graphics, px, py, pw, ph, 3, selfBorder);
            } else if (isFriend && highlightFriends) {
                int fRgb = FriendManager.getFriendRgb();
                GuiRenderUtils.fillRoundedRect(graphics, px, py, pw, ph, 3, (0x24 << 24) | fRgb);
                GuiRenderUtils.drawRoundedOutline(graphics, px, py, pw, ph, 3, (0x48 << 24) | fRgb);
            } else if (!transparent) {
                GuiRenderUtils.fillRoundedRect(graphics, px, py, pw, ph, 3, 0x0AFFFFFF);
            }

            int contentX = px + 3;

            // Face avatar
            if (showPlayerHeads) {
                PlayerFaceExtractor.extractRenderState(graphics, player.getSkin(), contentX, py + textOffsetY, faceSize);
                contentX += faceSize + (compactMode ? 3 : 4);
            }

            // Ping
            int latency = player.getLatency();
            int pingRight = px + pw - 4;
            int pingLeft;
            if (showPingNumbers) {
                String pingStr = latency >= 0 ? (latency + "ms") : "?";
                int pingColor = getPingColor(latency);
                int pingW = font.width(pingStr);
                pingLeft = pingRight - pingW;
                graphics.text(font, pingStr, pingLeft, py + textOffsetY, pingColor, textShadow);
            } else {
                pingLeft = pingRight - 11;
                drawSignalBars(graphics, pingLeft, py + textOffsetY, latency);
            }

            // Objective score
            int rightBoundary = pingLeft - 4;
            if (objective != null && scoreboard != null) {
                ScoreHolder scoreHolder = ScoreHolder.fromGameProfile(player.getProfile());
                ReadOnlyScoreInfo scoreInfo = scoreboard.getPlayerScoreInfo(scoreHolder, objective);
                if (scoreInfo != null) {
                    if (objective.getRenderType() == ObjectiveCriteria.RenderType.HEARTS) {
                        String hp = scoreInfo.value() + " ❤";
                        int hpW = font.width(hp);
                        rightBoundary -= hpW;
                        graphics.text(font, hp, rightBoundary, py + textOffsetY, 0xFFF43F5E, textShadow);
                    } else {
                        Component scoreComp = scoreInfo.formatValue(objective.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT));
                        int scoreW = font.width(scoreComp);
                        rightBoundary -= scoreW;
                        graphics.text(font, scoreComp, rightBoundary, py + textOffsetY, 0xFFFFE066, textShadow);
                    }
                    rightBoundary -= 4;
                }
            }

            // Player name
            Component nameComp = tabOverlay.getNameForDisplay(player);
            if (rightBoundary > contentX) {
                graphics.text(font, nameComp, contentX, py + textOffsetY, 0xFFFFFFFF, textShadow);
            }
        }

        // Footer text below card
        if (!footerLines.isEmpty()) {
            int fy = cardY + cardHeight + 6;
            for (FormattedCharSequence line : footerLines) {
                int lw = font.width(line);
                graphics.text(font, line, (screenW - lw) / 2, fy, 0xFFE2E8F0, textShadow);
                fy += 10;
            }
        }
    }

    private static int getPingColor(int latency) {
        if (latency < 0) return 0xFF9CA3AF;
        if (latency <= 50) return 0xFF4ADE80;
        if (latency <= 100) return 0xFFA3E635;
        if (latency <= 150) return 0xFFFACC15;
        if (latency <= 250) return 0xFFFB923C;
        return 0xFFF87171;
    }

    private static void drawSignalBars(GuiGraphicsExtractor graphics, int x, int y, int latency) {
        int bars;
        int color;
        if (latency < 0) {
            bars = 0;
            color = 0xFF6B7280;
        } else if (latency <= 80) {
            bars = 4;
            color = 0xFF4ADE80;
        } else if (latency <= 150) {
            bars = 3;
            color = 0xFFA3E635;
        } else if (latency <= 250) {
            bars = 2;
            color = 0xFFFACC15;
        } else {
            bars = 1;
            color = 0xFFF87171;
        }
        for (int b = 0; b < 4; b++) {
            int barH = 2 + b * 2;
            int barY = y + 8 - barH;
            int barColor = (b < bars) ? color : 0x40FFFFFF;
            graphics.fill(x + b * 3, barY, x + b * 3 + 2, y + 8, barColor);
        }
    }

    private static Comparator<PlayerInfo> buildComparator(String sortMode, UUID selfId, PlayerTabOverlay tabOverlay) {
        return switch (sortMode) {
            case "Ping (Low -> High)" -> (a, b) -> {
                int pa = a.getLatency() >= 0 ? a.getLatency() : Integer.MAX_VALUE;
                int pb = b.getLatency() >= 0 ? b.getLatency() : Integer.MAX_VALUE;
                int cmp = Integer.compare(pa, pb);
                return cmp != 0 ? cmp : a.getProfile().name().compareToIgnoreCase(b.getProfile().name());
            };
            case "Alphabetical (A-Z)" ->
                    Comparator.comparing(p -> p.getProfile().name(), String.CASE_INSENSITIVE_ORDER);
            case "Friends & Ranks First" -> (a, b) -> {
                int ra = rankPriority(a, selfId, tabOverlay);
                int rb = rankPriority(b, selfId, tabOverlay);
                int cmp = Integer.compare(ra, rb);
                if (cmp != 0) return cmp;
                return tabOverlay.getNameForDisplay(a).getString()
                        .compareToIgnoreCase(tabOverlay.getNameForDisplay(b).getString());
            };
            default -> (a, b) -> 0;
        };
    }

    private static int rankPriority(PlayerInfo p, UUID selfId, PlayerTabOverlay tabOverlay) {
        if (p.getProfile().id().equals(selfId)) return 0;
        String name = p.getProfile().name();
        if (FriendManager.isFriend(name)) return 1;
        if (p.getTeam() != null && !p.getTeam().getPlayerPrefix().getString().isBlank()) return 2;
        String disp = tabOverlay.getNameForDisplay(p).getString();
        if (disp.contains("[") || !disp.equalsIgnoreCase(name)) return 2;
        return 3;
    }

    private static boolean getBool(Module mod, String name) {
        Setting<?> s = mod.getSetting(name);
        return s == null || (boolean) s.getValue();
    }

    private static double getNum(Module mod) {
        return mod.getSetting("Background Opacity") instanceof NumberSetting ns ? ns.getValue() : 75.0;
    }
}
