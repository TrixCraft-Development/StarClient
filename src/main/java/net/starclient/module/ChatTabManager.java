package net.starclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.starclient.StarClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Custom filterable Chat Tabs manager (Polyfrost Chatting-style).
 * Supports built-in tabs (All, Party, Guild, DMs, Alerts) plus user-defined regex/keyword tabs
 * persisted to {@code config/starclient/chat_tabs.json}, unread dots, and auto-send prefixes.
 */
public final class ChatTabManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class ChatTab {
        public final String id;
        public String name;
        public String patternStr;
        public String autoSendPrefix;
        public int accentColor;
        public final boolean builtIn;
        public transient Pattern compiled;

        public ChatTab(String id, String name, String patternStr, String autoSendPrefix, int accentColor, boolean builtIn) {
            this.id = id;
            this.name = name;
            this.patternStr = patternStr == null ? "" : patternStr;
            this.autoSendPrefix = autoSendPrefix == null ? "" : autoSendPrefix;
            this.accentColor = accentColor;
            this.builtIn = builtIn;
            recompile();
        }

        public void recompile() {
            if (patternStr == null || patternStr.isBlank()) {
                this.compiled = null;
                return;
            }
            try {
                this.compiled = Pattern.compile(patternStr);
            } catch (Exception e) {
                this.compiled = Pattern.compile(Pattern.quote(patternStr), Pattern.CASE_INSENSITIVE);
            }
        }
    }

    private static final Predicate<GuiMessage> ALWAYS_TRUE = msg -> true;
    private static final List<ChatTab> TABS = new ArrayList<>();
    private static final Map<String, Integer> UNREAD = new ConcurrentHashMap<>();
    private static volatile String activeTabId = "all";
    private static boolean loaded = false;

    static {
        initDefaults();
    }

    private ChatTabManager() {
    }

    private static void initDefaults() {
        TABS.clear();
        TABS.add(new ChatTab("all", "All", "", "", 0xFF38BDF8, true));
        TABS.add(new ChatTab("party", "Party", "(?i)(^|\\]\\s*)(party\\s*>|\\[party\\]|p\\s*>)", "/p ", 0xFF60A5FA, true));
        TABS.add(new ChatTab("guild", "Guild", "(?i)(^|\\]\\s*)(guild\\s*>|\\[guild\\]|g\\s*>)", "/g ", 0xFF34D399, true));
        TABS.add(new ChatTab("dms", "DMs", "(?i)(^|\\]\\s*)(from\\s+|to\\s+|\\[.*->.*\\]|.*whispers to you|you whisper to)", "", 0xFFF472B6, true));
        TABS.add(new ChatTab("alerts", "Alerts", "", "", 0xFFFACC15, true));
    }

    public static synchronized List<ChatTab> getTabs() {
        ensureLoaded();
        return List.copyOf(TABS);
    }

    public static String getActiveTabId() {
        return activeTabId;
    }

    public static synchronized ChatTab getActiveTab() {
        ensureLoaded();
        for (ChatTab tab : TABS) {
            if (tab.id.equals(activeTabId)) return tab;
        }
        activeTabId = "all";
        return TABS.getFirst();
    }

    public static int getUnreadCount(String tabId) {
        return tabId == null ? 0 : UNREAD.getOrDefault(tabId, 0);
    }

    public static void selectTab(String tabId) {
        if (tabId == null || tabId.isBlank()) tabId = "all";
        activeTabId = tabId;
        UNREAD.remove(tabId);
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gui != null && mc.gui.hud != null && mc.gui.hud.getChat() != null) {
            mc.gui.hud.getChat().setVisibleMessageFilter(getActiveFilter());
            mc.gui.hud.getChat().resetChatScroll();
        }
    }

    public static void resetFilterIfDisabled() {
        if (!ChatPlusState.isChatTabsEnabled()) {
            activeTabId = "all";
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gui != null && mc.gui.hud != null && mc.gui.hud.getChat() != null) {
                mc.gui.hud.getChat().setVisibleMessageFilter(ALWAYS_TRUE);
            }
        }
    }

    public static Predicate<GuiMessage> getActiveFilter() {
        if (!ChatPlusState.isChatTabsEnabled() || "all".equals(activeTabId)) {
            return ALWAYS_TRUE;
        }
        ChatTab tab = getActiveTab();
        if ("all".equals(tab.id)) {
            return ALWAYS_TRUE;
        }
        return msg -> matchesTab(tab, msg);
    }

    public static boolean matchesTab(ChatTab tab, GuiMessage msg) {
        if (tab == null || "all".equals(tab.id)) return true;
        if (msg == null || msg.content() == null) return false;
        if (ChatPlusState.isSessionDivider(msg.content())) return true;
        String plain = stripColor(msg.content().getString());
        if ("alerts".equals(tab.id)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null) {
                String myName = mc.player.getName().getString().toLowerCase(Locale.ROOT);
                if (!myName.isEmpty() && plain.toLowerCase(Locale.ROOT).contains(myName)) {
                    return true;
                }
            }
            for (String kw : KeywordAlertsState.getKeywords()) {
                if (kw != null && !kw.isBlank() && plain.toLowerCase(Locale.ROOT).contains(kw.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
            return false;
        }
        return tab.compiled != null && tab.compiled.matcher(plain).find();
    }

    public static void onIncomingMessage(GuiMessage msg) {
        if (!ChatPlusState.isChatTabsEnabled() || msg == null || msg.content() == null) {
            return;
        }
        if (ChatPlusState.isSessionDivider(msg.content())) {
            return;
        }
        String active = activeTabId;
        for (ChatTab tab : getTabs()) {
            if ("all".equals(tab.id) || tab.id.equals(active)) continue;
            if (matchesTab(tab, msg)) {
                UNREAD.merge(tab.id, 1, Integer::sum);
            }
        }
    }

    public static synchronized ChatTab addCustomTab(String name, String keywordOrRegex, String autoPrefix) {
        ensureLoaded();
        String trimmed = (name == null || name.isBlank()) ? "Custom" : name.trim();
        String safeName = trimmed.substring(0, Math.min(14, trimmed.length()));
        String id = "custom_" + (System.currentTimeMillis() % 1_000_000L);
        String pat = keywordOrRegex == null ? "" : keywordOrRegex.trim();
        ChatTab tab = new ChatTab(id, safeName, pat, autoPrefix == null ? "" : autoPrefix, 0xFFA78BFA, false);
        TABS.add(tab);
        save();
        return tab;
    }

    public static synchronized void removeCustomTab(String tabId) {
        ensureLoaded();
        TABS.removeIf(t -> !t.builtIn && t.id.equals(tabId));
        if (tabId.equals(activeTabId)) {
            selectTab("all");
        }
        save();
    }

    public static String applyAutoPrefix(String message) {
        if (!ChatPlusState.isChatTabsEnabled() || !ChatPlusState.isChatTabAutoPrefixEnabled()) {
            return message;
        }
        if (message == null || message.isBlank() || message.startsWith("/")) {
            return message;
        }
        ChatTab tab = getActiveTab();
        if (tab != null && tab.autoSendPrefix != null && !tab.autoSendPrefix.isBlank()) {
            return tab.autoSendPrefix + message;
        }
        return message;
    }

    private static String stripColor(String s) {
        return s == null ? "" : s.replaceAll("(?i)§[0-9A-FK-ORX]", "");
    }

    private static Path getFile() {
        Minecraft mc = Minecraft.getInstance();
        Path base = (mc != null && mc.gameDirectory != null) ? mc.gameDirectory.toPath() : Path.of(".");
        return base.resolve(StarClient.CONFIG_FOLDER).resolve("chat_tabs.json");
    }

    private static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path file = getFile();
        if (!Files.isRegularFile(file)) return;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (parsed.isJsonArray()) {
                for (JsonElement el : parsed.getAsJsonArray()) {
                    if (!el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject();
                    String id = o.has("id") ? o.get("id").getAsString() : "";
                    if (id.isEmpty()) continue;
                    boolean builtIn = o.has("builtIn") && o.get("builtIn").getAsBoolean();
                    if (builtIn) continue;
                    String name = o.has("name") ? o.get("name").getAsString() : "Custom";
                    String pat = o.has("pattern") ? o.get("pattern").getAsString() : "";
                    String prefix = o.has("autoSendPrefix") ? o.get("autoSendPrefix").getAsString() : "";
                    int col = o.has("accentColor") ? o.get("accentColor").getAsInt() : 0xFFA78BFA;
                    TABS.add(new ChatTab(id, name, pat, prefix, col, false));
                }
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed loading chat_tabs.json: {}", e.toString());
        }
    }

    public static synchronized void save() {
        Path file = getFile();
        try {
            Files.createDirectories(file.getParent());
            JsonArray arr = new JsonArray();
            for (ChatTab tab : TABS) {
                if (tab.builtIn) continue;
                JsonObject o = new JsonObject();
                o.addProperty("id", tab.id);
                o.addProperty("name", tab.name);
                o.addProperty("pattern", tab.patternStr);
                o.addProperty("autoSendPrefix", tab.autoSendPrefix);
                o.addProperty("accentColor", tab.accentColor);
                o.addProperty("builtIn", false);
                arr.add(o);
            }
            Files.writeString(file, GSON.toJson(arr), StandardCharsets.UTF_8);
        } catch (IOException e) {
            StarClient.LOGGER.warn("Failed saving chat_tabs.json: {}", e.toString());
        }
    }
}
