package net.starclient.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.starclient.StarClient;
import net.starclient.module.Module;
import net.starclient.setting.Setting;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class HudLayout {
    public static final String FPS = "fps";
    public static final String PING = "ping";
    public static final String COORDINATES = "coordinates";
    public static final String ARRAYLIST = "modules";
    public static final String KEYSTROKES = "keystrokes";
    public static final String ARMOR = "armor";
    public static final String CPS = "cps";
    public static final String REACH = "reach";
    public static final String SPEED = "speed";
    public static final String COMBO = "combo";
    public static final String POTIONS = "potions";
    public static final String TARGET_HUD = "target_hud";
    public static final String SCOREBOARD = "scoreboard";
    public static final String BOSS_BAR = "boss_bar";
    public static final String INVENTORY = "inventory_hud";
    public static final String CLOCK = "clock";
    public static final String COMPASS = "compass";
    public static final String SERVER_INFO = "server_info";
    public static final String MEMORY = "memory";
    public static final String MINIMAP = "minimap";
    public static final String WORLD_INFO = "world_info";
    public static final String ITEM_COUNTER = "item_counter";
    public static final String BLOCK_INFO = "block_info";
    public static final String PINNED_NOTES = "pinned_notes";
    public static final String STOPWATCH = "stopwatch";
    public static final String SOUND_RADAR = "sound_radar";
    public static final String DEATH_RECAP = "death_recap";
    public static final String TEAM_HEALTH = "team_health";
    public static final String BEDWARS_TIMERS = "bedwars_timers";
    public static final String BEDWARS_UPGRADES = "bedwars_upgrades";
    public static final String LOOT_FEED = "loot_feed";
    public static final String MEDIA_HUD = "media_hud";
    public static final String BOTTLENECK_HUD = "bottleneck_hud";
    public static final String CUSTOM_TEXT_1 = "custom_text_1";
    public static final String CUSTOM_TEXT_2 = "custom_text_2";
    public static final String CUSTOM_TEXT_3 = "custom_text_3";
    public static final String CUSTOM_TEXT_4 = "custom_text_4";
    public static final String CUSTOM_TEXT_5 = "custom_text_5";
    public static final String CUSTOM_TEXT_6 = "custom_text_6";
    public static final int AUTO = Integer.MIN_VALUE;

    private static volatile boolean allHudsHidden = false;

    public static boolean isAllHudsHidden() {
        return allHudsHidden;
    }

    public static boolean toggleAllHudsHidden() {
        allHudsHidden = !allHudsHidden;
        return allHudsHidden;
    }

    public static final float MIN_SCALE = 0.50f;
    public static final float MAX_SCALE = 2.00f;

    public enum Anchor {
        TOP_LEFT, TOP_CENTER, TOP_RIGHT,
        MID_LEFT, CENTER, MID_RIGHT,
        BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT
    }

    public static final String VANILLA_ACTION_BAR = "vanilla_action_bar";
    public static final String VANILLA_TITLE = "vanilla_title";
    public static final String VANILLA_HELD_ITEM = "vanilla_held_item";
    public static final String VANILLA_EFFECTS = "vanilla_effects";
    public static final String VANILLA_HOTBAR_CLUSTER = "vanilla_hotbar_cluster";
    public static final String VANILLA_HOTBAR = "vanilla_hotbar";
    public static final String VANILLA_HEALTH_BAR = "vanilla_health_bar";
    public static final String VANILLA_FOOD_BAR = "vanilla_food_bar";
    public static final String VANILLA_XP_BAR = "vanilla_xp_bar";
    public static final String VANILLA_CHAT = "vanilla_chat";

    public static final int VANILLA_ACTION_BAR_W = 180;
    public static final int VANILLA_ACTION_BAR_H = 14;
    public static final int VANILLA_TITLE_W = 220;
    public static final int VANILLA_TITLE_H = 36;
    public static final int VANILLA_HELD_ITEM_W = 140;
    public static final int VANILLA_HELD_ITEM_H = 14;
    public static final int VANILLA_EFFECTS_W = 78;
    public static final int VANILLA_EFFECTS_H = 26;
    public static final int VANILLA_HOTBAR_CLUSTER_W = 182;
    public static final int VANILLA_HOTBAR_CLUSTER_H = 52;
    public static final int VANILLA_HOTBAR_W = 182;
    public static final int VANILLA_HOTBAR_H = 22;
    public static final int VANILLA_HEALTH_BAR_W = 81;
    public static final int VANILLA_HEALTH_BAR_H = 20;
    public static final int VANILLA_FOOD_BAR_W = 81;
    public static final int VANILLA_FOOD_BAR_H = 20;
    public static final int VANILLA_XP_BAR_W = 182;
    public static final int VANILLA_XP_BAR_H = 12;
    public static final int VANILLA_CHAT_W = 240;
    public static final int VANILLA_CHAT_H = 100;

    private static final String[] ALL_IDS = {
            FPS, PING, COORDINATES, ARRAYLIST, KEYSTROKES, ARMOR,
            CPS, REACH, SPEED, COMBO, CLOCK, COMPASS, SERVER_INFO,
            MEMORY, POTIONS, TARGET_HUD, SCOREBOARD, BOSS_BAR, INVENTORY,
            MINIMAP, WORLD_INFO, ITEM_COUNTER, BLOCK_INFO, PINNED_NOTES, STOPWATCH,
            SOUND_RADAR, DEATH_RECAP, TEAM_HEALTH, BEDWARS_TIMERS, BEDWARS_UPGRADES, LOOT_FEED, MEDIA_HUD, BOTTLENECK_HUD,
            CUSTOM_TEXT_1, CUSTOM_TEXT_2, CUSTOM_TEXT_3, CUSTOM_TEXT_4, CUSTOM_TEXT_5, CUSTOM_TEXT_6,
            VANILLA_ACTION_BAR, VANILLA_TITLE, VANILLA_HELD_ITEM, VANILLA_EFFECTS,
            VANILLA_HOTBAR_CLUSTER, VANILLA_HOTBAR, VANILLA_HEALTH_BAR, VANILLA_FOOD_BAR, VANILLA_XP_BAR, VANILLA_CHAT
    };

    public static final int FPS_WIDTH = 130;
    public static final int PING_WIDTH = 130;
    public static final int COORDS_WIDTH = 150;
    public static final int STAT_WIDTH = 130;
    public static final int POTIONS_WIDTH = 140;
    public static final int TARGET_HUD_WIDTH = 152;
    public static final int TARGET_HUD_HEIGHT = 48;
    public static final int DEATH_RECAP_WIDTH = 260;
    public static final int DEATH_RECAP_HEIGHT = 92;
    public static final int TEAM_HEALTH_WIDTH = 150;
    public static final int TEAM_HEALTH_HEIGHT = 72;
    public static final int ELEMENT_HEIGHT = 18;

    public static int getPingBoxHeight(Module pingMod) {
        boolean showSpark = pingMod != null
                && pingMod.getSetting("Show Ping Sparkline") instanceof net.starclient.setting.BooleanSetting bs
                && bs.getValue();
        return showSpark ? (ELEMENT_HEIGHT + 14) : ELEMENT_HEIGHT;
    }

    public static final int BASE_BOSS_BAR_WIDTH = 162;
    public static final int BASE_BOSS_BAR_HEIGHT = 20;

    public static final class WidgetStyleOverride {
        public Integer cornerRadius;
        public Integer bgOpacity;
        public Integer borderOpacity;
        public Boolean dropShadow;
        public Boolean chromaBorder;
        public Boolean hideInF3;
        public Boolean hideInTab;
        public Boolean hideInChat;
        public Boolean combatOnly;

        public boolean isEmpty() {
            return cornerRadius == null && bgOpacity == null && borderOpacity == null
                    && dropShadow == null && chromaBorder == null
                    && hideInF3 == null && hideInTab == null && hideInChat == null && combatOnly == null;
        }

        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            if (cornerRadius != null) o.addProperty("cornerRadius", cornerRadius);
            if (bgOpacity != null) o.addProperty("bgOpacity", bgOpacity);
            if (borderOpacity != null) o.addProperty("borderOpacity", borderOpacity);
            if (dropShadow != null) o.addProperty("dropShadow", dropShadow);
            if (chromaBorder != null) o.addProperty("chromaBorder", chromaBorder);
            if (hideInF3 != null) o.addProperty("hideInF3", hideInF3);
            if (hideInTab != null) o.addProperty("hideInTab", hideInTab);
            if (hideInChat != null) o.addProperty("hideInChat", hideInChat);
            if (combatOnly != null) o.addProperty("combatOnly", combatOnly);
            return o;
        }

        public static WidgetStyleOverride fromJson(JsonObject o) {
            WidgetStyleOverride ov = new WidgetStyleOverride();
            if (o.has("cornerRadius")) ov.cornerRadius = Math.clamp(o.get("cornerRadius").getAsInt(), 0, 12);
            if (o.has("bgOpacity")) ov.bgOpacity = Math.clamp(o.get("bgOpacity").getAsInt(), 0, 100);
            if (o.has("borderOpacity")) ov.borderOpacity = Math.clamp(o.get("borderOpacity").getAsInt(), 0, 100);
            if (o.has("dropShadow")) ov.dropShadow = o.get("dropShadow").getAsBoolean();
            if (o.has("chromaBorder")) ov.chromaBorder = o.get("chromaBorder").getAsBoolean();
            if (o.has("hideInF3")) ov.hideInF3 = o.get("hideInF3").getAsBoolean();
            if (o.has("hideInTab")) ov.hideInTab = o.get("hideInTab").getAsBoolean();
            if (o.has("hideInChat")) ov.hideInChat = o.get("hideInChat").getAsBoolean();
            if (o.has("combatOnly")) ov.combatOnly = o.get("combatOnly").getAsBoolean();
            return ov;
        }
    }

    public static final class HudGroup {
        public final String id;
        public final List<String> memberIds = new ArrayList<>();
        public boolean mergeBackground;
        public int padding = 4;

        public HudGroup(String id, java.util.Collection<String> members, boolean mergeBackground, int padding) {
            this.id = id;
            if (members != null) {
                for (String m : members) {
                    if (m != null && !m.isBlank() && !this.memberIds.contains(m)) {
                        this.memberIds.add(m);
                    }
                }
            }
            this.mergeBackground = mergeBackground;
            this.padding = Math.clamp(padding, 0, 16);
        }

        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            o.addProperty("mergeBackground", mergeBackground);
            o.addProperty("padding", padding);
            com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
            for (String m : memberIds) arr.add(m);
            o.add("members", arr);
            return o;
        }

        public static HudGroup fromJson(JsonObject o) {
            String id = o.has("id") ? o.get("id").getAsString() : ("grp_" + System.nanoTime());
            boolean merge = o.has("mergeBackground") && o.get("mergeBackground").getAsBoolean();
            int pad = o.has("padding") ? o.get("padding").getAsInt() : 4;
            List<String> members = new ArrayList<>();
            if (o.has("members") && o.get("members").isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray("members")) {
                    if (el.isJsonPrimitive()) members.add(el.getAsString());
                }
            }
            return new HudGroup(id, members, merge, pad);
        }
    }

    private final List<HudGroup> groups = new ArrayList<>();

    private final Map<String, int[]> positions = new HashMap<>();
    private final Map<String, Float> scales = new HashMap<>();
    private final Map<String, Anchor> anchors = new HashMap<>();
    private final Map<String, int[]> anchorOffsets = new HashMap<>();
    private final Set<String> lockedIds = new HashSet<>();
    private final Map<String, WidgetStyleOverride> styleOverrides = new HashMap<>();
    private boolean snapGuides = true;

    private int scoreboardWidth = 140;
    private int scoreboardHeight = 110;
    private int bossBarWidth = BASE_BOSS_BAR_WIDTH;
    private int bossBarHeight = BASE_BOSS_BAR_HEIGHT;

    public HudLayout() {
        reset();
    }

    public void reset() {
        positions.clear();
        scales.clear();
        anchors.clear();
        anchorOffsets.clear();
        lockedIds.clear();
        styleOverrides.clear();
        groups.clear();
        for (String id : ALL_IDS) {
            positions.put(id, new int[]{AUTO, AUTO});
            scales.put(id, 1.0f);
        }
    }

    public void resetElement(String id) {
        positions.put(id, new int[]{AUTO, AUTO});
        scales.put(id, 1.0f);
        anchors.remove(id);
        anchorOffsets.remove(id);
        lockedIds.remove(id);
        styleOverrides.remove(id);
    }

    public WidgetStyleOverride getStyleOverride(String id) {
        return id == null ? null : styleOverrides.get(id);
    }

    public WidgetStyleOverride getOrCreateStyleOverride(String id) {
        return styleOverrides.computeIfAbsent(id, k -> new WidgetStyleOverride());
    }

    public void clearStyleOverride(String id) {
        if (id != null) {
            styleOverrides.remove(id);
        }
    }

    public List<HudGroup> getGroups() {
        return java.util.Collections.unmodifiableList(groups);
    }

    public HudGroup getGroupForWidget(String id) {
        if (id == null) return null;
        for (HudGroup g : groups) {
            if (g.memberIds.contains(id)) return g;
        }
        return null;
    }

    public HudGroup createGroup(java.util.Collection<String> memberIds, boolean mergeBackground) {
        if (memberIds == null || memberIds.size() < 2) return null;
        for (String m : memberIds) {
            ungroupWidget(m);
        }
        HudGroup group = new HudGroup("grp_" + (System.currentTimeMillis() % 1_000_000L), memberIds, mergeBackground, 4);
        groups.add(group);
        return group;
    }

    public void ungroupWidget(String id) {
        if (id == null) return;
        groups.removeIf(g -> {
            g.memberIds.remove(id);
            return g.memberIds.size() < 2;
        });
    }

    public void dissolveGroup(String groupId) {
        if (groupId == null) return;
        groups.removeIf(g -> g.id.equals(groupId));
    }

    public void toggleGroupMergeBackground(String groupId) {
        for (HudGroup g : groups) {
            if (g.id.equals(groupId)) {
                g.mergeBackground = !g.mergeBackground;
                return;
            }
        }
    }

    public boolean isBackgroundMergedByGroup(String hudId) {
        HudGroup g = getGroupForWidget(hudId);
        return g != null && g.mergeBackground;
    }

    public boolean shouldShowWidget(String hudId, Minecraft client) {
        if (client == null) return true;
        if (client.gui != null && client.gui.screen() instanceof HudEditorScreen) {
            return true;
        }
        if (allHudsHidden) {
            return false;
        }
        StarClient sc = StarClient.getInstance();
        net.starclient.ClientSettings cs = sc != null ? sc.getClientSettings() : null;
        WidgetStyleOverride ov = getStyleOverride(hudId);

        boolean f3Open = client.getDebugOverlay() != null && client.getDebugOverlay().showDebugScreen();
        if (f3Open && ((ov != null && ov.hideInF3 != null) ? ov.hideInF3 : (cs != null && cs.isHideHudsInF3()))) {
            return false;
        }
        boolean tabOpen = client.options != null && client.options.keyPlayerList.isDown();
        if (tabOpen && ((ov != null && ov.hideInTab != null) ? ov.hideInTab : (cs != null && cs.isHideHudsInTab()))) {
            return false;
        }
        boolean chatOpen = client.gui != null && client.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
        if (chatOpen && ((ov != null && ov.hideInChat != null) ? ov.hideInChat : (cs != null && cs.isHideHudsInChat()))) {
            return false;
        }
        if (ov != null && Boolean.TRUE.equals(ov.combatOnly) && !net.starclient.module.CombatStatsTracker.isInCombat(8000L)) {
            return false;
        }
        return true;
    }

    public boolean isLocked(String id) {
        return lockedIds.contains(id);
    }

    public void setLocked(String id, boolean locked) {
        if (locked) {
            lockedIds.add(id);
        } else {
            lockedIds.remove(id);
        }
    }

    public boolean toggleLocked(String id) {
        if (lockedIds.contains(id)) {
            lockedIds.remove(id);
            return false;
        }
        lockedIds.add(id);
        return true;
    }

    public JsonObject captureSnapshot() {
        return toJson();
    }

    public void restoreSnapshot(JsonObject snapshot) {
        fromJson(snapshot);
    }

    public void setAnchoredPosition(String id, int x, int y, int elemW, int elemH, int screenW, int screenH) {
        setPosition(id, x, y);
        if (screenW <= 0 || screenH <= 0) {
            return;
        }
        int cx = x + elemW / 2;
        int cy = y + elemH / 2;

        int hThird = cx < screenW / 3 ? 0 : (cx > (screenW * 2) / 3 ? 2 : 1);
        int vThird = cy < screenH / 3 ? 0 : (cy > (screenH * 2) / 3 ? 2 : 1);
        Anchor anchor = switch (vThird * 3 + hThird) {
            case 0 -> Anchor.TOP_LEFT;
            case 1 -> Anchor.TOP_CENTER;
            case 2 -> Anchor.TOP_RIGHT;
            case 3 -> Anchor.MID_LEFT;
            case 4 -> Anchor.CENTER;
            case 5 -> Anchor.MID_RIGHT;
            case 6 -> Anchor.BOTTOM_LEFT;
            case 7 -> Anchor.BOTTOM_CENTER;
            default -> Anchor.BOTTOM_RIGHT;
        };
        int refX = anchorRefX(anchor, screenW);
        int refY = anchorRefY(anchor, screenH);
        anchors.put(id, anchor);
        anchorOffsets.put(id, new int[]{x - refX, y - refY});
    }

    private static int anchorRefX(Anchor anchor, int screenW) {
        return switch (anchor) {
            case TOP_LEFT, MID_LEFT, BOTTOM_LEFT -> 0;
            case TOP_CENTER, CENTER, BOTTOM_CENTER -> screenW / 2;
            case TOP_RIGHT, MID_RIGHT, BOTTOM_RIGHT -> screenW;
        };
    }

    private static int anchorRefY(Anchor anchor, int screenH) {
        return switch (anchor) {
            case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> 0;
            case MID_LEFT, CENTER, MID_RIGHT -> screenH / 2;
            case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT -> screenH;
        };
    }

    public static boolean isVanillaHudId(String id) {
        return id != null && id.startsWith("vanilla_");
    }

    public float getScale(String id) {
        Float s = scales.get(id);
        return s == null ? 1.0f : Math.clamp(s, MIN_SCALE, MAX_SCALE);
    }

    public void setScale(String id, float scale) {
        float rounded = Math.round(Math.clamp(scale, MIN_SCALE, MAX_SCALE) * 20.0f) / 20.0f;
        scales.put(id, rounded);
    }

    public boolean isSnapGuides() {
        return snapGuides;
    }

    public void setSnapGuides(boolean snapGuides) {
        this.snapGuides = snapGuides;
    }

    /**
     * Pushes a 2D matrix scale anchored at (anchorX, anchorY) if this widget's scale != 1.0f.
     * Returns true if a matrix was pushed and must be popped via {@link #endScale}.
     */
    public boolean beginScale(GuiGraphicsExtractor extractor, int anchorX, int anchorY, String id) {
        float scale = getScale(id);
        if (Math.abs(scale - 1.0f) < 0.001f) {
            return false;
        }
        Matrix3x2fStack pose = extractor.pose();
        pose.pushMatrix();
        pose.translate(anchorX, anchorY);
        pose.scale(scale, scale);
        pose.translate(-anchorX, -anchorY);
        return true;
    }

    public void endScale(GuiGraphicsExtractor extractor, boolean pushed) {
        if (pushed) {
            extractor.pose().popMatrix();
        }
    }

    public void setBossBarSize(int width, int height) {
        if (width > 0) this.bossBarWidth = width;
        if (height > 0) this.bossBarHeight = height;
    }

    public int bossBarWidth() {
        return bossBarWidth;
    }

    public int bossBarHeight() {
        return bossBarHeight;
    }

    public void setScoreboardSize(int width, int height) {
        if (width > 0) this.scoreboardWidth = width;
        if (height > 0) this.scoreboardHeight = height;
    }

    public int scoreboardWidth() {
        return scoreboardWidth;
    }

    public int scoreboardHeight() {
        return scoreboardHeight;
    }

    public boolean isAuto(String id) {
        int[] pos = positions.get(id);
        return pos == null || pos[0] == AUTO;
    }

    public int getX(String id) {
        int[] pos = positions.get(id);
        return pos == null ? AUTO : pos[0];
    }

    public int getY(String id) {
        int[] pos = positions.get(id);
        return pos == null ? AUTO : pos[1];
    }

    public void setPosition(String id, int x, int y) {
        positions.put(id, new int[]{x, y});
    }

    public int effectiveX(String id, int screenWidth, int maxModWidth) {
        if (!isAuto(id) && !BOSS_BAR.equals(id)) {
            Anchor anchor = anchors.get(id);
            int[] offset = anchorOffsets.get(id);
            if (anchor != null && offset != null) {
                int resolved = anchorRefX(anchor, screenWidth) + offset[0];
                return Math.clamp(resolved, 0, Math.max(0, screenWidth - 16));
            }
        }
        return switch (id) {
            case VANILLA_ACTION_BAR -> isAuto(id) ? (screenWidth - VANILLA_ACTION_BAR_W) / 2 : getX(id);
            case VANILLA_TITLE -> isAuto(id) ? (screenWidth - VANILLA_TITLE_W) / 2 : getX(id);
            case VANILLA_HELD_ITEM -> isAuto(id) ? (screenWidth - VANILLA_HELD_ITEM_W) / 2 : getX(id);
            case VANILLA_EFFECTS -> isAuto(id) ? Math.max(0, screenWidth - VANILLA_EFFECTS_W - 2) : getX(id);
            case VANILLA_HOTBAR_CLUSTER -> isAuto(id) ? (screenWidth - VANILLA_HOTBAR_CLUSTER_W) / 2 : getX(id);
            case VANILLA_HOTBAR -> isAuto(id) ? (screenWidth - VANILLA_HOTBAR_W) / 2 : getX(id);
            case VANILLA_HEALTH_BAR -> isAuto(id) ? screenWidth / 2 - 91 : getX(id);
            case VANILLA_FOOD_BAR -> isAuto(id) ? screenWidth / 2 + 10 : getX(id);
            case VANILLA_XP_BAR -> isAuto(id) ? (screenWidth - VANILLA_XP_BAR_W) / 2 : getX(id);
            case VANILLA_CHAT -> isAuto(id) ? 2 : getX(id);
            case CUSTOM_TEXT_1, CUSTOM_TEXT_2, CUSTOM_TEXT_3, CUSTOM_TEXT_4, CUSTOM_TEXT_5, CUSTOM_TEXT_6 ->
                    isAuto(id) ? 12 : getX(id);
            case FPS, PING, COORDINATES, CPS, REACH, SPEED, COMBO, CLOCK, SERVER_INFO, MEMORY, POTIONS, MINIMAP, WORLD_INFO, PINNED_NOTES, STOPWATCH, SOUND_RADAR ->
                    isAuto(id) ? 8 : getX(id);
            case ITEM_COUNTER -> {
                int w = maxModWidth > 0 ? maxModWidth : 110;
                yield isAuto(id) ? (screenWidth - w) / 2 : getX(id);
            }
            case BLOCK_INFO -> {
                int w = maxModWidth > 0 ? maxModWidth : 154;
                yield isAuto(id) ? (screenWidth - w) / 2 : getX(id);
            }
            case COMPASS -> {
                int w = maxModWidth > 0 ? maxModWidth : 210;
                yield isAuto(id) ? (screenWidth - w) / 2 : getX(id);
            }
            case ARRAYLIST -> isAuto(id) ? screenWidth - maxModWidth - 8 : getX(id);
            case KEYSTROKES -> isAuto(id) ? screenWidth - keystrokesWidth() - 8 : getX(id);
            case ARMOR -> isAuto(id) ? (screenWidth - armorWidth()) / 2 : getX(id);
            case TARGET_HUD -> isAuto(id) ? screenWidth / 2 + 20 : getX(id);
            case SCOREBOARD -> isAuto(id) ? screenWidth - scoreboardWidth() - 6 : getX(id);
            case BOSS_BAR -> {
                int w = maxModWidth > 0 ? maxModWidth : bossBarWidth();
                if (isAuto(id)) {
                    yield (screenWidth - w) / 2;
                }
                int savedX = getX(id);
                int anchorCenterX = savedX + BASE_BOSS_BAR_WIDTH / 2;
                if (Math.abs(anchorCenterX - screenWidth / 2) <= 16) {
                    anchorCenterX = screenWidth / 2;
                }
                yield anchorCenterX - w / 2;
            }
            case INVENTORY -> isAuto(id) ? screenWidth - inventoryWidth() - 8 : getX(id);
            case DEATH_RECAP -> isAuto(id) ? (screenWidth - DEATH_RECAP_WIDTH) / 2 : getX(id);
            case TEAM_HEALTH, BEDWARS_TIMERS, BEDWARS_UPGRADES -> isAuto(id) ? 8 : getX(id);
            case LOOT_FEED -> {
                int w = maxModWidth > 0 ? maxModWidth : 148;
                yield isAuto(id) ? screenWidth - w - 8 : getX(id);
            }
            case MEDIA_HUD -> {
                int w = maxModWidth > 0 ? maxModWidth : MediaHudRenderer.CARD_WIDTH;
                yield isAuto(id) ? screenWidth - w - 8 : getX(id);
            }
            case BOTTLENECK_HUD -> {
                int w = maxModWidth > 0 ? maxModWidth : BottleneckHudRenderer.CARD_WIDTH;
                yield isAuto(id) ? screenWidth - w - 8 : getX(id);
            }
            default -> getX(id);
        };
    }

    public int effectiveY(String id, int screenHeight) {
        if (!isAuto(id)) {
            Anchor anchor = anchors.get(id);
            int[] offset = anchorOffsets.get(id);
            if (anchor != null && offset != null) {
                int resolved = anchorRefY(anchor, screenHeight) + offset[1];
                return Math.clamp(resolved, 0, Math.max(0, screenHeight - 12));
            }
        }
        return switch (id) {
            case VANILLA_ACTION_BAR -> isAuto(id) ? Math.max(0, screenHeight - 72) : getY(id);
            case VANILLA_TITLE -> isAuto(id) ? Math.max(0, screenHeight / 2 - 22) : getY(id);
            case VANILLA_HELD_ITEM -> isAuto(id) ? Math.max(0, screenHeight - 59) : getY(id);
            case VANILLA_EFFECTS -> isAuto(id) ? 4 : getY(id);
            case VANILLA_HOTBAR_CLUSTER -> isAuto(id) ? Math.max(0, screenHeight - VANILLA_HOTBAR_CLUSTER_H) : getY(id);
            case VANILLA_HOTBAR -> isAuto(id) ? Math.max(0, screenHeight - VANILLA_HOTBAR_H) : getY(id);
            case VANILLA_HEALTH_BAR -> isAuto(id) ? Math.max(0, screenHeight - 49) : getY(id);
            case VANILLA_FOOD_BAR -> isAuto(id) ? Math.max(0, screenHeight - 49) : getY(id);
            case VANILLA_XP_BAR -> isAuto(id) ? Math.max(0, screenHeight - 32) : getY(id);
            case VANILLA_CHAT -> isAuto(id) ? Math.max(0, screenHeight - 140) : getY(id);
            case CUSTOM_TEXT_1 -> isAuto(id) ? 36 : getY(id);
            case CUSTOM_TEXT_2 -> isAuto(id) ? 68 : getY(id);
            case CUSTOM_TEXT_3 -> isAuto(id) ? 100 : getY(id);
            case CUSTOM_TEXT_4 -> isAuto(id) ? 132 : getY(id);
            case CUSTOM_TEXT_5 -> isAuto(id) ? 164 : getY(id);
            case CUSTOM_TEXT_6 -> isAuto(id) ? 196 : getY(id);
            case FPS -> isAuto(id) ? screenHeight - 26 : getY(id);
            case PING -> isAuto(id) ? screenHeight - 50 : getY(id);
            case COORDINATES -> isAuto(id) ? screenHeight - 74 : getY(id);
            case CPS -> isAuto(id) ? screenHeight - 98 : getY(id);
            case REACH -> isAuto(id) ? screenHeight - 122 : getY(id);
            case SPEED -> isAuto(id) ? screenHeight - 146 : getY(id);
            case COMBO -> isAuto(id) ? screenHeight - 170 : getY(id);
            case CLOCK -> isAuto(id) ? screenHeight - 194 : getY(id);
            case MEMORY -> isAuto(id) ? screenHeight - 222 : getY(id);
            case MINIMAP -> isAuto(id) ? 8 : getY(id);
            case WORLD_INFO -> isAuto(id) ? 132 : getY(id);
            case PINNED_NOTES -> isAuto(id) ? 206 : getY(id);
            case STOPWATCH -> isAuto(id) ? screenHeight - 246 : getY(id);
            case SOUND_RADAR -> isAuto(id) ? 140 : getY(id);
            case DEATH_RECAP -> isAuto(id) ? Math.max(14, screenHeight / 4 - 44) : getY(id);
            case TEAM_HEALTH -> isAuto(id) ? 110 : getY(id);
            case BEDWARS_TIMERS -> isAuto(id) ? 190 : getY(id);
            case BEDWARS_UPGRADES -> isAuto(id) ? 264 : getY(id);
            case LOOT_FEED -> isAuto(id) ? screenHeight - 170 : getY(id);
            case MEDIA_HUD -> isAuto(id) ? 8 : getY(id);
            case BOTTLENECK_HUD -> isAuto(id) ? 62 : getY(id);
            case BLOCK_INFO -> isAuto(id) ? 38 : getY(id);
            case SERVER_INFO -> isAuto(id) ? 60 : getY(id);
            case ITEM_COUNTER -> isAuto(id) ? screenHeight - 62 : getY(id);
            case COMPASS, POTIONS, ARRAYLIST -> isAuto(id) ? 8 : getY(id);
            case KEYSTROKES -> isAuto(id) ? screenHeight - keystrokesHeight() - 8 : getY(id);
            case ARMOR -> isAuto(id) ? screenHeight - armorHeight() - 8 : getY(id);
            case TARGET_HUD -> isAuto(id) ? screenHeight / 2 + 12 : getY(id);
            case SCOREBOARD -> isAuto(id) ? (screenHeight - scoreboardHeight()) / 2 : getY(id);
            case BOSS_BAR -> isAuto(id) ? 12 : getY(id);
            case INVENTORY -> isAuto(id) ? screenHeight - inventoryHeight() - 28 : getY(id);
            default -> getY(id);
        };
    }

    public boolean isKeystrokesShowMouse() {
        Module module = StarClient.getInstance().getModuleManager().getModuleByName("Keystrokes");
        if (module != null) {
            Setting<?> showMouse = module.getSetting("Show Mouse");
            return showMouse == null || (boolean) showMouse.getValue();
        }
        return true;
    }

    public int keystrokesWidth() {
        return 64;
    }

    public int keystrokesHeight() {
        return isKeystrokesShowMouse() ? 66 : 42;
    }

    public boolean isArmorVertical() {
        Module module = StarClient.getInstance().getModuleManager().getModuleByName("Armor HUD");
        if (module != null) {
            Setting<?> orientation = module.getSetting("Orientation");
            return orientation != null && "Vertical".equals(orientation.getValue());
        }
        return false;
    }

    public boolean isArmorShowHeldItem() {
        Module module = StarClient.getInstance().getModuleManager().getModuleByName("Armor HUD");
        if (module != null) {
            Setting<?> held = module.getSetting("Show Held Item");
            return held != null && Boolean.TRUE.equals(held.getValue());
        }
        return false;
    }

    public int armorSlotCount() {
        return isArmorShowHeldItem() ? 5 : 4;
    }

    public String armorDurabilityMode() {
        Module module = StarClient.getInstance().getModuleManager().getModuleByName("Armor HUD");
        if (module != null) {
            Setting<?> durability = module.getSetting("Durability");
            if (durability != null && durability.getValue() instanceof String mode) {
                return mode;
            }
        }
        return "Show current & max Durability";
    }

    public int armorHorizontalStride() {
        String mode = armorDurabilityMode();
        if ("Hidden".equals(mode)) {
            return 20;
        }
        if ("Only current".equals(mode)) {
            return 26;
        }
        return 48;
    }

    public int armorWidth() {
        return isArmorVertical() ? 18 : armorHorizontalStride() * armorSlotCount();
    }

    public int armorHeight() {
        boolean hidden = "Hidden".equals(armorDurabilityMode());
        int count = armorSlotCount();
        if (isArmorVertical()) {
            return hidden ? (count * 20 - 2) : (count * 32);
        }
        return hidden ? 18 : 30;
    }

    public boolean isInventoryIncludeHotbar() {
        Module module = StarClient.getInstance().getModuleManager().getModuleByName("Inventory HUD");
        if (module != null) {
            Setting<?> s = module.getSetting("Include Hotbar");
            return s != null && Boolean.TRUE.equals(s.getValue());
        }
        return false;
    }

    public boolean isInventoryShowOffhand() {
        Module module = StarClient.getInstance().getModuleManager().getModuleByName("Inventory HUD");
        if (module != null) {
            Setting<?> s = module.getSetting("Show Offhand");
            return s == null || Boolean.TRUE.equals(s.getValue());
        }
        return true;
    }

    public boolean isInventoryShowArmor() {
        Module module = StarClient.getInstance().getModuleManager().getModuleByName("Inventory HUD");
        if (module != null) {
            Setting<?> s = module.getSetting("Show Armor");
            return s != null && Boolean.TRUE.equals(s.getValue());
        }
        return false;
    }

    public boolean isInventoryShowTitle() {
        Module module = StarClient.getInstance().getModuleManager().getModuleByName("Inventory HUD");
        if (module != null) {
            Setting<?> s = module.getSetting("Show Title");
            return s != null && Boolean.TRUE.equals(s.getValue());
        }
        return false;
    }

    public int inventoryWidth() {
        int baseW = 188;
        if (isInventoryShowArmor()) baseW += 21;
        if (isInventoryShowOffhand()) baseW += 21;
        return baseW;
    }

    public int inventoryHeight() {
        int h = (isInventoryIncludeHotbar() || isInventoryShowArmor()) ? 90 : 68;
        if (isInventoryShowTitle()) h += 12;
        return h;
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        obj.addProperty("_snapGuides", snapGuides);
        for (String id : ALL_IDS) {
            int[] pos = positions.get(id);
            float scale = getScale(id);
            boolean hasPos = pos != null && pos[0] != AUTO;
            boolean hasScale = Math.abs(scale - 1.0f) >= 0.001f;
            boolean locked = lockedIds.contains(id);
            Anchor anchor = anchors.get(id);
            int[] offset = anchorOffsets.get(id);
            if (!hasPos && !hasScale && !locked) continue;

            JsonObject o = new JsonObject();
            if (hasPos) {
                o.addProperty("x", pos[0]);
                o.addProperty("y", pos[1]);
            }
            if (anchor != null && offset != null) {
                o.addProperty("anchor", anchor.name());
                o.addProperty("ox", offset[0]);
                o.addProperty("oy", offset[1]);
            }
            if (hasScale) {
                o.addProperty("scale", scale);
            }
            if (locked) {
                o.addProperty("locked", true);
            }
            obj.add(id, o);
        }
        if (!styleOverrides.isEmpty()) {
            JsonObject ovRoot = new JsonObject();
            for (Map.Entry<String, WidgetStyleOverride> entry : styleOverrides.entrySet()) {
                if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                    ovRoot.add(entry.getKey(), entry.getValue().toJson());
                }
            }
            if (!ovRoot.isEmpty()) {
                obj.add("_styleOverrides", ovRoot);
            }
        }
        if (!groups.isEmpty()) {
            com.google.gson.JsonArray grpArr = new com.google.gson.JsonArray();
            for (HudGroup g : groups) {
                if (g.memberIds.size() >= 2) {
                    grpArr.add(g.toJson());
                }
            }
            if (!grpArr.isEmpty()) {
                obj.add("_groups", grpArr);
            }
        }
        return obj;
    }

    public void fromJson(JsonObject obj) {
        reset();
        if (obj == null) return;
        if (obj.has("_snapGuides")) {
            JsonElement el = obj.get("_snapGuides");
            if (el != null && el.isJsonPrimitive()) {
                this.snapGuides = el.getAsBoolean();
            }
        }
        for (String id : ALL_IDS) {
            if (obj.has(id) && obj.get(id).isJsonObject()) {
                JsonObject o = obj.getAsJsonObject(id);
                if (o.has("x") && o.has("y")) {
                    setPosition(id, o.get("x").getAsInt(), o.get("y").getAsInt());
                }
                if (o.has("anchor") && o.has("ox") && o.has("oy")) {
                    try {
                        Anchor a = Anchor.valueOf(o.get("anchor").getAsString());
                        anchors.put(id, a);
                        anchorOffsets.put(id, new int[]{o.get("ox").getAsInt(), o.get("oy").getAsInt()});
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                if (o.has("scale")) {
                    setScale(id, o.get("scale").getAsFloat());
                }
                if (o.has("locked") && o.get("locked").getAsBoolean()) {
                    lockedIds.add(id);
                }
            }
        }
        if (obj.has("_styleOverrides") && obj.get("_styleOverrides").isJsonObject()) {
            JsonObject ovRoot = obj.getAsJsonObject("_styleOverrides");
            for (String id : ovRoot.keySet()) {
                if (ovRoot.get(id).isJsonObject()) {
                    WidgetStyleOverride ov = WidgetStyleOverride.fromJson(ovRoot.getAsJsonObject(id));
                    if (!ov.isEmpty()) {
                        styleOverrides.put(id, ov);
                    }
                }
            }
        }
        if (obj.has("_groups") && obj.get("_groups").isJsonArray()) {
            for (JsonElement el : obj.getAsJsonArray("_groups")) {
                if (el.isJsonObject()) {
                    HudGroup g = HudGroup.fromJson(el.getAsJsonObject());
                    if (g.memberIds.size() >= 2) {
                        groups.add(g);
                    }
                }
            }
        }
    }

    public record Rect(String id, int x1, int y1, int x2, int y2) {
        public boolean contains(double x, double y) {
            return x >= x1 && x <= x2 && y >= y1 && y <= y2;
        }
    }

    private static Rect makeScaledRect(HudLayout layout, String id, int x, int y, int baseW, int baseH) {
        float s = layout.getScale(id);
        int w = Math.max(12, Math.round(baseW * s));
        int h = Math.max(10, Math.round(baseH * s));
        return new Rect(id, x, y, x + w, y + h);
    }

    public static List<Rect> computeRects(Font font, List<Module> activeModules, int screenWidth, int screenHeight, HudLayout layout) {
        List<Rect> rects = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();

        int fpsX = layout.effectiveX(FPS, screenWidth, 0);
        int fpsY = layout.effectiveY(FPS, screenHeight);
        rects.add(makeScaledRect(layout, FPS, fpsX, fpsY, FPS_WIDTH, ELEMENT_HEIGHT));

        int pingX = layout.effectiveX(PING, screenWidth, 0);
        int pingY = layout.effectiveY(PING, screenHeight);
        Module pingMod = StarClient.getInstance().getModuleManager().getModuleByName("Ping Display");
        rects.add(makeScaledRect(layout, PING, pingX, pingY, PING_WIDTH, getPingBoxHeight(pingMod)));

        int coordsX = layout.effectiveX(COORDINATES, screenWidth, 0);
        int coordsY = layout.effectiveY(COORDINATES, screenHeight);
        rects.add(makeScaledRect(layout, COORDINATES, coordsX, coordsY, COORDS_WIDTH, ELEMENT_HEIGHT));

        int cpsX = layout.effectiveX(CPS, screenWidth, 0);
        int cpsY = layout.effectiveY(CPS, screenHeight);
        rects.add(makeScaledRect(layout, CPS, cpsX, cpsY, STAT_WIDTH, ELEMENT_HEIGHT));

        int reachX = layout.effectiveX(REACH, screenWidth, 0);
        int reachY = layout.effectiveY(REACH, screenHeight);
        rects.add(makeScaledRect(layout, REACH, reachX, reachY, STAT_WIDTH, ELEMENT_HEIGHT));

        int speedX = layout.effectiveX(SPEED, screenWidth, 0);
        int speedY = layout.effectiveY(SPEED, screenHeight);
        rects.add(makeScaledRect(layout, SPEED, speedX, speedY, STAT_WIDTH, ELEMENT_HEIGHT));

        int comboX = layout.effectiveX(COMBO, screenWidth, 0);
        int comboY = layout.effectiveY(COMBO, screenHeight);
        rects.add(makeScaledRect(layout, COMBO, comboX, comboY, STAT_WIDTH, ELEMENT_HEIGHT));

        int clockX = layout.effectiveX(CLOCK, screenWidth, 0);
        int clockY = layout.effectiveY(CLOCK, screenHeight);
        rects.add(makeScaledRect(layout, CLOCK, clockX, clockY, STAT_WIDTH, ELEMENT_HEIGHT));

        Module compassMod = StarClient.getInstance().getModuleManager().getModuleByName("Compass Display");
        int compW = CompassRenderer.getWidth(compassMod);
        int compH = CompassRenderer.getHeight(compassMod);
        int compX = layout.effectiveX(COMPASS, screenWidth, compW);
        int compY = layout.effectiveY(COMPASS, screenHeight);
        rects.add(makeScaledRect(layout, COMPASS, compX, compY, compW, compH));

        Module srvMod = StarClient.getInstance().getModuleManager().getModuleByName("Server Info");
        int srvW = ServerInfoRenderer.getWidth(font, mc, srvMod);
        int srvH = ServerInfoRenderer.getHeight(mc, srvMod);
        int srvX = layout.effectiveX(SERVER_INFO, screenWidth, srvW);
        int srvY = layout.effectiveY(SERVER_INFO, screenHeight);
        rects.add(makeScaledRect(layout, SERVER_INFO, srvX, srvY, srvW, srvH));

        Module memMod = StarClient.getInstance().getModuleManager().getModuleByName("Memory Display");
        int memW = MemoryHudRenderer.getWidth(font, memMod);
        int memH = MemoryHudRenderer.getHeight(memMod);
        int memX = layout.effectiveX(MEMORY, screenWidth, memW);
        int memY = layout.effectiveY(MEMORY, screenHeight);
        rects.add(makeScaledRect(layout, MEMORY, memX, memY, memW, memH));

        Module mapMod = StarClient.getInstance().getModuleManager().getModuleByName("Minimap");
        int mapW = MinimapRenderer.getWidth(mapMod);
        int mapH = MinimapRenderer.getHeight(mapMod);
        int mapX = layout.effectiveX(MINIMAP, screenWidth, mapW);
        int mapY = layout.effectiveY(MINIMAP, screenHeight);
        rects.add(makeScaledRect(layout, MINIMAP, mapX, mapY, mapW, mapH));

        Module worldInfoMod = StarClient.getInstance().getModuleManager().getModuleByName("World Info");
        int wiW = WorldInfoRenderer.getWidth(font, mc, worldInfoMod);
        int wiH = WorldInfoRenderer.getHeight(mc, worldInfoMod);
        int wiX = layout.effectiveX(WORLD_INFO, screenWidth, wiW);
        int wiY = layout.effectiveY(WORLD_INFO, screenHeight);
        rects.add(makeScaledRect(layout, WORLD_INFO, wiX, wiY, wiW, wiH));

        Module itemCounterMod = StarClient.getInstance().getModuleManager().getModuleByName("Item Counter");
        int icW = ItemCounterRenderer.getWidth(font, mc, itemCounterMod);
        int icH = ItemCounterRenderer.getHeight(mc, itemCounterMod);
        int icX = layout.effectiveX(ITEM_COUNTER, screenWidth, icW);
        int icY = layout.effectiveY(ITEM_COUNTER, screenHeight);
        rects.add(makeScaledRect(layout, ITEM_COUNTER, icX, icY, icW, icH));

        Module blockInfoMod = StarClient.getInstance().getModuleManager().getModuleByName("Block Info");
        int biW = BlockInfoRenderer.getWidth(font, mc, blockInfoMod);
        int biH = BlockInfoRenderer.getHeight(mc, blockInfoMod);
        int biX = layout.effectiveX(BLOCK_INFO, screenWidth, biW);
        int biY = layout.effectiveY(BLOCK_INFO, screenHeight);
        rects.add(makeScaledRect(layout, BLOCK_INFO, biX, biY, biW, biH));

        Module pinnedNotesMod = StarClient.getInstance().getModuleManager().getModuleByName("Pinned Notes");
        int pnW = PinnedNotesRenderer.getWidth(font, mc, pinnedNotesMod);
        int pnH = PinnedNotesRenderer.getHeight(mc, pinnedNotesMod);
        int pnX = layout.effectiveX(PINNED_NOTES, screenWidth, pnW);
        int pnY = layout.effectiveY(PINNED_NOTES, screenHeight);
        rects.add(makeScaledRect(layout, PINNED_NOTES, pnX, pnY, pnW, pnH));

        Module stopwatchMod = StarClient.getInstance().getModuleManager().getModuleByName("Stopwatch & Timer");
        int swW = StopwatchRenderer.getWidth(font, stopwatchMod);
        int swH = StopwatchRenderer.getHeight();
        int swX = layout.effectiveX(STOPWATCH, screenWidth, swW);
        int swY = layout.effectiveY(STOPWATCH, screenHeight);
        rects.add(makeScaledRect(layout, STOPWATCH, swX, swY, swW, swH));

        int srW = SoundRadarRenderer.RADAR_SIZE;
        int srH = SoundRadarRenderer.RADAR_SIZE;
        int srX = layout.effectiveX(SOUND_RADAR, screenWidth, srW);
        int srY = layout.effectiveY(SOUND_RADAR, screenHeight);
        rects.add(makeScaledRect(layout, SOUND_RADAR, srX, srY, srW, srH));

        Module deathRecapMod = StarClient.getInstance().getModuleManager().getModuleByName("Death Recap");
        if (deathRecapMod != null && deathRecapMod.isEnabled()) {
            int drW = DEATH_RECAP_WIDTH;
            int drH = DEATH_RECAP_HEIGHT;
            int drX = layout.effectiveX(DEATH_RECAP, screenWidth, drW);
            int drY = layout.effectiveY(DEATH_RECAP, screenHeight);
            rects.add(makeScaledRect(layout, DEATH_RECAP, drX, drY, drW, drH));
        }

        Module teamHealthMod = StarClient.getInstance().getModuleManager().getModuleByName("Team Health");
        if (teamHealthMod != null && teamHealthMod.isEnabled()) {
            int thW = TEAM_HEALTH_WIDTH;
            int thH = TEAM_HEALTH_HEIGHT;
            int thX = layout.effectiveX(TEAM_HEALTH, screenWidth, thW);
            int thY = layout.effectiveY(TEAM_HEALTH, screenHeight);
            rects.add(makeScaledRect(layout, TEAM_HEALTH, thX, thY, thW, thH));
        }

        Module bwTimersMod = StarClient.getInstance().getModuleManager().getModuleByName("Bedwars Timers");
        if (bwTimersMod != null && bwTimersMod.isEnabled()) {
            int bwW = BedwarsTimersRenderer.getWidth(bwTimersMod);
            int bwH = BedwarsTimersRenderer.getHeight(bwTimersMod);
            int bwX = layout.effectiveX(BEDWARS_TIMERS, screenWidth, bwW);
            int bwY = layout.effectiveY(BEDWARS_TIMERS, screenHeight);
            rects.add(makeScaledRect(layout, BEDWARS_TIMERS, bwX, bwY, bwW, bwH));
        }

        Module bwUpgradesMod = StarClient.getInstance().getModuleManager().getModuleByName("Bedwars Upgrades");
        if (bwUpgradesMod != null && bwUpgradesMod.isEnabled()) {
            int bwuW = BedwarsUpgradesRenderer.getWidth(font, bwUpgradesMod);
            int bwuH = BedwarsUpgradesRenderer.getHeight(bwUpgradesMod);
            int bwuX = layout.effectiveX(BEDWARS_UPGRADES, screenWidth, bwuW);
            int bwuY = layout.effectiveY(BEDWARS_UPGRADES, screenHeight);
            rects.add(makeScaledRect(layout, BEDWARS_UPGRADES, bwuX, bwuY, bwuW, bwuH));
        }

        Module lootFeedMod = StarClient.getInstance().getModuleManager().getModuleByName("Loot Feed");
        if (lootFeedMod != null && lootFeedMod.isEnabled()) {
            int lfW = LootFeedRenderer.getWidth(font, lootFeedMod);
            int lfH = LootFeedRenderer.getHeight(lootFeedMod);
            int lfX = layout.effectiveX(LOOT_FEED, screenWidth, lfW);
            int lfY = layout.effectiveY(LOOT_FEED, screenHeight);
            rects.add(makeScaledRect(layout, LOOT_FEED, lfX, lfY, lfW, lfH));
        }

        Module mediaHudMod = StarClient.getInstance().getModuleManager().getModuleByName("Now Playing");
        if (mediaHudMod != null && mediaHudMod.isEnabled()) {
            int mhW = MediaHudRenderer.getWidth(mediaHudMod);
            int mhH = MediaHudRenderer.getHeight(mediaHudMod);
            int mhX = layout.effectiveX(MEDIA_HUD, screenWidth, mhW);
            int mhY = layout.effectiveY(MEDIA_HUD, screenHeight);
            rects.add(makeScaledRect(layout, MEDIA_HUD, mhX, mhY, mhW, mhH));
        }

        Module bottleneckMod = StarClient.getInstance().getModuleManager().getModuleByName("Bottleneck HUD");
        if (bottleneckMod != null && bottleneckMod.isEnabled()) {
            int bhW = BottleneckHudRenderer.getWidth(bottleneckMod);
            int bhH = BottleneckHudRenderer.getHeight(bottleneckMod);
            int bhX = layout.effectiveX(BOTTLENECK_HUD, screenWidth, bhW);
            int bhY = layout.effectiveY(BOTTLENECK_HUD, screenHeight);
            rects.add(makeScaledRect(layout, BOTTLENECK_HUD, bhX, bhY, bhW, bhH));
        }

        int potX = layout.effectiveX(POTIONS, screenWidth, 0);
        int potY = layout.effectiveY(POTIONS, screenHeight);
        rects.add(makeScaledRect(layout, POTIONS, potX, potY, POTIONS_WIDTH, 48));

        int targetX = layout.effectiveX(TARGET_HUD, screenWidth, 0);
        int targetY = layout.effectiveY(TARGET_HUD, screenHeight);
        rects.add(makeScaledRect(layout, TARGET_HUD, targetX, targetY, TARGET_HUD_WIDTH, TARGET_HUD_HEIGHT));

        int maxModWidth = activeModules.stream().mapToInt(m -> font.width(m.getName()) + 12).max().orElse(0);
        int arrayLeft = layout.effectiveX(ARRAYLIST, screenWidth, maxModWidth);
        int arrayTop = layout.effectiveY(ARRAYLIST, screenHeight);
        rects.add(makeScaledRect(layout, ARRAYLIST, arrayLeft, arrayTop, maxModWidth + 8, Math.max(16, 16 * activeModules.size())));

        int keyX = layout.effectiveX(KEYSTROKES, screenWidth, 0);
        int keyY = layout.effectiveY(KEYSTROKES, screenHeight);
        rects.add(makeScaledRect(layout, KEYSTROKES, keyX, keyY, layout.keystrokesWidth(), layout.keystrokesHeight()));

        int armorX = layout.effectiveX(ARMOR, screenWidth, 0);
        int armorY = layout.effectiveY(ARMOR, screenHeight);
        rects.add(makeScaledRect(layout, ARMOR, armorX, armorY, layout.armorWidth(), layout.armorHeight()));

        int sbWidth = layout.scoreboardWidth();
        int sbHeight = layout.scoreboardHeight();
        int sbX = layout.effectiveX(SCOREBOARD, screenWidth, sbWidth);
        int sbY = layout.effectiveY(SCOREBOARD, screenHeight);
        rects.add(makeScaledRect(layout, SCOREBOARD, sbX, sbY, sbWidth, sbHeight));

        int bbWidth = layout.bossBarWidth();
        int bbHeight = layout.bossBarHeight();
        int bbX = layout.effectiveX(BOSS_BAR, screenWidth, bbWidth);
        int bbY = layout.effectiveY(BOSS_BAR, screenHeight);
        rects.add(makeScaledRect(layout, BOSS_BAR, bbX, bbY, bbWidth, bbHeight));

        int invWidth = layout.inventoryWidth();
        int invHeight = layout.inventoryHeight();
        int invX = layout.effectiveX(INVENTORY, screenWidth, invWidth);
        int invY = layout.effectiveY(INVENTORY, screenHeight);
        rects.add(makeScaledRect(layout, INVENTORY, invX, invY, invWidth, invHeight));

        if (net.starclient.module.VanillaHudState.isEnabled()) {
            rects.add(makeScaledRect(layout, VANILLA_ACTION_BAR,
                    layout.effectiveX(VANILLA_ACTION_BAR, screenWidth, VANILLA_ACTION_BAR_W),
                    layout.effectiveY(VANILLA_ACTION_BAR, screenHeight),
                    VANILLA_ACTION_BAR_W, VANILLA_ACTION_BAR_H));
            rects.add(makeScaledRect(layout, VANILLA_TITLE,
                    layout.effectiveX(VANILLA_TITLE, screenWidth, VANILLA_TITLE_W),
                    layout.effectiveY(VANILLA_TITLE, screenHeight),
                    VANILLA_TITLE_W, VANILLA_TITLE_H));
            if (!net.starclient.module.VanillaHudState.isHideHeldItemName()) {
                rects.add(makeScaledRect(layout, VANILLA_HELD_ITEM,
                        layout.effectiveX(VANILLA_HELD_ITEM, screenWidth, VANILLA_HELD_ITEM_W),
                        layout.effectiveY(VANILLA_HELD_ITEM, screenHeight),
                        VANILLA_HELD_ITEM_W, VANILLA_HELD_ITEM_H));
            }
            if (!net.starclient.module.VanillaHudState.isHideVanillaEffects()) {
                rects.add(makeScaledRect(layout, VANILLA_EFFECTS,
                        layout.effectiveX(VANILLA_EFFECTS, screenWidth, VANILLA_EFFECTS_W),
                        layout.effectiveY(VANILLA_EFFECTS, screenHeight),
                        VANILLA_EFFECTS_W, VANILLA_EFFECTS_H));
            }
            if (!net.starclient.module.VanillaHudState.isDetachHotbarBars()) {
                rects.add(makeScaledRect(layout, VANILLA_HOTBAR_CLUSTER,
                        layout.effectiveX(VANILLA_HOTBAR_CLUSTER, screenWidth, VANILLA_HOTBAR_CLUSTER_W),
                        layout.effectiveY(VANILLA_HOTBAR_CLUSTER, screenHeight),
                        VANILLA_HOTBAR_CLUSTER_W, VANILLA_HOTBAR_CLUSTER_H));
            } else {
                rects.add(makeScaledRect(layout, VANILLA_HOTBAR,
                        layout.effectiveX(VANILLA_HOTBAR, screenWidth, VANILLA_HOTBAR_W),
                        layout.effectiveY(VANILLA_HOTBAR, screenHeight),
                        VANILLA_HOTBAR_W, VANILLA_HOTBAR_H));
                rects.add(makeScaledRect(layout, VANILLA_HEALTH_BAR,
                        layout.effectiveX(VANILLA_HEALTH_BAR, screenWidth, VANILLA_HEALTH_BAR_W),
                        layout.effectiveY(VANILLA_HEALTH_BAR, screenHeight),
                        VANILLA_HEALTH_BAR_W, VANILLA_HEALTH_BAR_H));
                rects.add(makeScaledRect(layout, VANILLA_FOOD_BAR,
                        layout.effectiveX(VANILLA_FOOD_BAR, screenWidth, VANILLA_FOOD_BAR_W),
                        layout.effectiveY(VANILLA_FOOD_BAR, screenHeight),
                        VANILLA_FOOD_BAR_W, VANILLA_FOOD_BAR_H));
                rects.add(makeScaledRect(layout, VANILLA_XP_BAR,
                        layout.effectiveX(VANILLA_XP_BAR, screenWidth, VANILLA_XP_BAR_W),
                        layout.effectiveY(VANILLA_XP_BAR, screenHeight),
                        VANILLA_XP_BAR_W, VANILLA_XP_BAR_H));
            }
            int chatW = net.starclient.module.VanillaHudState.getCustomChatWidth();
            int chatH = net.starclient.module.VanillaHudState.getCustomChatHeight();
            rects.add(makeScaledRect(layout, VANILLA_CHAT,
                    layout.effectiveX(VANILLA_CHAT, screenWidth, chatW > 0 ? chatW : VANILLA_CHAT_W),
                    layout.effectiveY(VANILLA_CHAT, screenHeight),
                    chatW > 0 ? chatW : VANILLA_CHAT_W,
                    chatH > 0 ? chatH : VANILLA_CHAT_H));
        }

        if (net.starclient.module.CustomTextHudManager.isModuleEnabled()) {
            for (int i = 0; i < net.starclient.module.CustomTextHudManager.CARD_COUNT; i++) {
                net.starclient.module.CustomTextHudManager.TextCard card = net.starclient.module.CustomTextHudManager.getCard(i);
                if (card != null && card.enabled) {
                    String cid = net.starclient.module.CustomTextHudManager.HUD_IDS[i];
                    int[] sz = CustomTextHudRenderer.measureCard(font, i, mc);
                    rects.add(makeScaledRect(layout, cid,
                            layout.effectiveX(cid, screenWidth, sz[0]),
                            layout.effectiveY(cid, screenHeight),
                            sz[0], sz[1]));
                }
            }
        }

        return rects;
    }
}
