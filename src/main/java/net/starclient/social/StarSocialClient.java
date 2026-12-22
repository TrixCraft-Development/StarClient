package net.starclient.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.starclient.StarClient;
import net.starclient.cosmetics.CosmeticManager;
import net.starclient.cosmetics.EmoteManager;
import net.starclient.friend.FriendManager;
import net.starclient.gui.TacticalPingRenderer;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.network.StarBackendClient;
import net.starclient.rank.RankManager;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Offline-safe WebSocket client powering Star Client v0.26 live multiplayer features:
 * real-time cosmetics/badges sync, 3D emotes, friend presence, cross-server DMs,
 * shared Tactical Pings/Waypoints, and the built-in World-Hosting Relay.
 */
public final class StarSocialClient implements WebSocket.Listener {
    private static final StarSocialClient INSTANCE = new StarSocialClient();
    private static final int MAX_DM_PER_FRIEND = 60;

    public record FriendPresence(
            boolean online,
            String username,
            String serverKey,
            String worldName,
            String hostedRoomCode,
            String hostedWorldName,
            boolean hostedFriendsOnly,
            long updatedAtMs
    ) {
        public boolean isHosting() {
            return online && hostedRoomCode != null && !hostedRoomCode.isBlank();
        }
    }

    public record DirectMessage(String fromUsername, String toUsername, String message, long timestampMs, boolean incoming) {
    }

    public record SharedWaypointOffer(String fromUsername, String name, int x, int y, int z, String dimension, int color, long receivedAtMs) {
    }

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private final AtomicBoolean connecting = new AtomicBoolean(false);
    private volatile WebSocket webSocket = null;
    private volatile boolean connected = false;
    private volatile long nextReconnectAtMs = 0L;
    private volatile int failedAttempts = 0;

    private final StringBuilder incomingBuf = new StringBuilder();
    private String lastServerKey = "";
    private String lastFriendsSig = "";
    private String lastAccountUuid = "";
    private int tickCounter = 0;

    private final Map<String, FriendPresence> friendPresenceMap = new ConcurrentHashMap<>();
    private final Map<String, Deque<DirectMessage>> dmHistory = new ConcurrentHashMap<>();
    private final Map<String, Integer> unreadCounts = new ConcurrentHashMap<>();
    private final List<SharedWaypointOffer> receivedWaypoints = new CopyOnWriteArrayList<>();

    private StarSocialClient() {
    }

    public static StarSocialClient getInstance() {
        return INSTANCE;
    }

    public boolean isConnected() {
        return connected && webSocket != null;
    }

    public FriendPresence getFriendPresence(String username) {
        if (username == null || username.isBlank()) return null;
        return friendPresenceMap.get(username.trim().toLowerCase(Locale.ROOT));
    }

    public List<DirectMessage> getMessagesWith(String username) {
        if (username == null || username.isBlank()) return List.of();
        Deque<DirectMessage> q = dmHistory.get(username.trim().toLowerCase(Locale.ROOT));
        if (q == null) return List.of();
        synchronized (q) {
            return List.copyOf(q);
        }
    }

    public int getUnreadCount(String username) {
        if (username == null || username.isBlank()) return 0;
        return unreadCounts.getOrDefault(username.trim().toLowerCase(Locale.ROOT), 0);
    }

    public int getTotalUnreadCount() {
        int sum = 0;
        for (int v : unreadCounts.values()) {
            sum += v;
        }
        return sum;
    }

    public void clearUnread(String username) {
        if (username != null && !username.isBlank()) {
            unreadCounts.remove(username.trim().toLowerCase(Locale.ROOT));
        }
    }

    public List<SharedWaypointOffer> getReceivedWaypoints() {
        return List.copyOf(receivedWaypoints);
    }

    public void tick(Minecraft client) {
        if (client == null) return;
        WorldHostRelayManager.getInstance().tick(client);
        EmoteManager.tickCleanup();

        if (++tickCounter < 20) {
            return;
        }
        tickCounter = 0;

        if (!isConnected()) {
            long now = System.currentTimeMillis();
            if (now >= nextReconnectAtMs && connecting.compareAndSet(false, true)) {
                connectAsync();
            }
            return;
        }

        String curUuid = resolveLocalUuid(client);
        String curServer = resolveServerKey(client);
        String curFriends = buildFriendsSignature();
        if (!curUuid.equals(lastAccountUuid)) {
            lastAccountUuid = curUuid;
            lastServerKey = curServer;
            lastFriendsSig = curFriends;
            sendHello(client);
        } else if (!curServer.equals(lastServerKey) || !curFriends.equals(lastFriendsSig)) {
            lastServerKey = curServer;
            lastFriendsSig = curFriends;
            sendPresenceUpdate(client);
        }
    }

    private void connectAsync() {
        try {
            String base = StarBackendClient.getApiBaseUrl();
            String wsUrl = base.replaceFirst("^http://", "ws://").replaceFirst("^https://", "wss://") + "/ws/social";
            httpClient.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(3))
                    .buildAsync(URI.create(wsUrl), this)
                    .whenComplete((ws, err) -> {
                        connecting.set(false);
                        if (err != null || ws == null) {
                            scheduleReconnect();
                            return;
                        }
                        this.webSocket = ws;
                        this.connected = true;
                        this.failedAttempts = 0;
                        Minecraft mc = Minecraft.getInstance();
                        if (mc != null) {
                            this.lastAccountUuid = resolveLocalUuid(mc);
                            this.lastServerKey = resolveServerKey(mc);
                            this.lastFriendsSig = buildFriendsSignature();
                            sendHello(mc);
                        }
                    });
        } catch (Exception e) {
            connecting.set(false);
            scheduleReconnect();
        }
    }

    private void scheduleReconnect() {
        failedAttempts = Math.min(failedAttempts + 1, 6);
        long delayMs = switch (failedAttempts) {
            case 1 -> 5000L;
            case 2 -> 15000L;
            case 3 -> 30000L;
            default -> 60000L;
        };
        nextReconnectAtMs = System.currentTimeMillis() + delayMs;
    }

    @Override
    public void onOpen(WebSocket ws) {
        ws.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
        incomingBuf.append(data);
        if (last) {
            String raw = incomingBuf.toString();
            incomingBuf.setLength(0);
            try {
                handleIncomingJson(raw);
            } catch (Exception ignored) {
            }
        }
        ws.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
        handleDisconnect();
        return null;
    }

    @Override
    public void onError(WebSocket ws, Throwable error) {
        handleDisconnect();
    }

    @Override
    public CompletionStage<?> onPing(WebSocket ws, ByteBuffer message) {
        ws.sendPong(message);
        ws.request(1);
        return null;
    }

    private void handleDisconnect() {
        this.connected = false;
        this.webSocket = null;
        this.incomingBuf.setLength(0);
        CosmeticManager cm = CosmeticManager.getInstance();
        if (cm != null) {
            cm.clearRemoteLoadouts();
        }
        WorldHostRelayManager.getInstance().onDisconnected();
        scheduleReconnect();
    }

    private void sendJson(JsonObject obj) {
        WebSocket ws = this.webSocket;
        if (!connected || ws == null) return;
        try {
            ws.sendText(obj.toString(), true);
        } catch (Exception ignored) {
        }
    }

    private void sendHello(Minecraft mc) {
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "hello");
        msg.addProperty("uuid", resolveLocalUuid(mc));
        msg.addProperty("username", resolveLocalUsername(mc));
        msg.addProperty("serverKey", resolveServerKey(mc));
        msg.addProperty("worldName", resolveWorldName(mc));
        msg.add("friends", buildFriendsArray());
        msg.add("loadout", buildLocalLoadout());
        sendJson(msg);
    }

    private void sendPresenceUpdate(Minecraft mc) {
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "presence_update");
        msg.addProperty("serverKey", resolveServerKey(mc));
        msg.addProperty("worldName", resolveWorldName(mc));
        msg.add("friends", buildFriendsArray());
        sendJson(msg);
    }

    public void broadcastCosmetics() {
        if (!isConnected()) return;
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "cosmetics_update");
        msg.add("loadout", buildLocalLoadout());
        sendJson(msg);
    }

    public void broadcastEmote(String emoteId, long durationMs) {
        if (!isConnected() || emoteId == null || emoteId.isBlank()) return;
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "emote");
        msg.addProperty("emoteId", emoteId);
        msg.addProperty("durationMs", durationMs);
        sendJson(msg);
    }

    public boolean sendDirectMessage(String targetUsername, String text) {
        if (!isConnected() || targetUsername == null || targetUsername.isBlank() || text == null || text.isBlank()) {
            return false;
        }
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "dm");
        msg.addProperty("toUsername", targetUsername.trim());
        msg.addProperty("message", text.trim());
        sendJson(msg);
        return true;
    }

    public void broadcastTacticalPing(String category, String label, double x, double y, double z,
                                      int color, String dimension, long durationMs) {
        if (!isConnected()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getCurrentServer() == null) return;
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "ping_share");
        msg.addProperty("category", category);
        msg.addProperty("label", label);
        msg.addProperty("x", x);
        msg.addProperty("y", y);
        msg.addProperty("z", z);
        msg.addProperty("color", color);
        msg.addProperty("dimension", dimension);
        msg.addProperty("durationMs", durationMs);
        sendJson(msg);
    }

    public void shareWaypointWithFriends(String name, int x, int y, int z, String dimension, int color) {
        if (!isConnected()) return;
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "waypoint_share");
        msg.addProperty("name", name);
        msg.addProperty("x", x);
        msg.addProperty("y", y);
        msg.addProperty("z", z);
        msg.addProperty("dimension", dimension);
        msg.addProperty("color", color);
        sendJson(msg);
    }

    void sendHostOpen(String worldName, String mcVersion, boolean friendsOnly) {
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "host_open");
        msg.addProperty("worldName", worldName);
        msg.addProperty("mcVersion", mcVersion);
        msg.addProperty("friendsOnly", friendsOnly);
        sendJson(msg);
    }

    void sendHostClose() {
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "host_close");
        sendJson(msg);
    }

    void sendRelayJoin(String code) {
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "relay_join");
        msg.addProperty("code", code);
        sendJson(msg);
    }

    void sendRelayData(String streamId, String base64) {
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "relay_data");
        msg.addProperty("streamId", streamId);
        msg.addProperty("data", base64);
        sendJson(msg);
    }

    void sendRelayClose(String streamId) {
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "relay_stream_close");
        msg.addProperty("streamId", streamId);
        sendJson(msg);
    }

    private void handleIncomingJson(String raw) {
        JsonObject msg = JsonParser.parseString(raw).getAsJsonObject();
        if (!msg.has("type")) return;
        String type = msg.get("type").getAsString();
        CosmeticManager cm = CosmeticManager.getInstance();

        switch (type) {
            case "cosmetics_snapshot" -> {
                if (cm == null || !msg.has("items")) return;
                cm.clearRemoteLoadouts();
                for (JsonElement el : msg.getAsJsonArray("items")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject item = el.getAsJsonObject();
                    applyRemoteCosmetics(cm, item);
                }
            }
            case "cosmetics_update" -> {
                if (cm != null) {
                    applyRemoteCosmetics(cm, msg);
                }
            }
            case "cosmetics_remove" -> {
                if (cm != null) {
                    cm.removeRemoteLoadout(str(msg, "uuid"), str(msg, "username"));
                }
            }
            case "emote" -> EmoteManager.triggerRemoteEmote(
                    str(msg, "uuid"),
                    str(msg, "username"),
                    str(msg, "emoteId"),
                    msg.has("durationMs") ? msg.get("durationMs").getAsLong() : 3000L
            );
            case "friends_presence" -> {
                if (!msg.has("entries")) return;
                for (JsonElement el : msg.getAsJsonArray("entries")) {
                    if (el.isJsonObject()) {
                        updatePresence(el.getAsJsonObject(), false);
                    }
                }
            }
            case "friend_presence_update" -> {
                if (msg.has("entry") && msg.get("entry").isJsonObject()) {
                    updatePresence(msg.getAsJsonObject("entry"), true);
                }
            }
            case "dm" -> {
                String from = str(msg, "fromUsername");
                String to = str(msg, "toUsername");
                String text = str(msg, "message");
                long ts = msg.has("timestamp") ? msg.get("timestamp").getAsLong() : System.currentTimeMillis();
                appendDm(from, new DirectMessage(from, to, text, ts, true), true);
                ToastNotificationManager.pushToast("dm_" + from, "💬 " + from, text, "DM", 0xFF38BDF8, 4000L);
            }
            case "dm_sent" -> {
                String to = str(msg, "toUsername");
                String text = str(msg, "message");
                long ts = msg.has("timestamp") ? msg.get("timestamp").getAsLong() : System.currentTimeMillis();
                String me = resolveLocalUsername(Minecraft.getInstance());
                appendDm(to, new DirectMessage(me, to, text, ts, false), false);
            }
            case "dm_error" -> ToastNotificationManager.pushToast("dm_err", "Direct Message",
                    str(msg, "error"), "ERR", 0xFFF87171);
            case "ping_share" -> TacticalPingRenderer.addRemotePing(
                    str(msg, "fromUsername"),
                    str(msg, "category"),
                    str(msg, "label"),
                    msg.has("x") ? msg.get("x").getAsDouble() : 0.0,
                    msg.has("y") ? msg.get("y").getAsDouble() : 0.0,
                    msg.has("z") ? msg.get("z").getAsDouble() : 0.0,
                    msg.has("color") ? msg.get("color").getAsInt() : 0xFF38BDF8,
                    str(msg, "dimension"),
                    msg.has("durationMs") ? msg.get("durationMs").getAsLong() : 15000L
            );
            case "waypoint_share" -> {
                SharedWaypointOffer offer = new SharedWaypointOffer(
                        str(msg, "fromUsername"),
                        str(msg, "name"),
                        msg.has("x") ? msg.get("x").getAsInt() : 0,
                        msg.has("y") ? msg.get("y").getAsInt() : 0,
                        msg.has("z") ? msg.get("z").getAsInt() : 0,
                        str(msg, "dimension"),
                        msg.has("color") ? msg.get("color").getAsInt() : 0xFF38BDF8,
                        System.currentTimeMillis()
                );
                receivedWaypoints.add(0, offer);
                while (receivedWaypoints.size() > 12) {
                    receivedWaypoints.removeLast();
                }
                ToastNotificationManager.pushToast("wp_share_" + offer.fromUsername(),
                        "📌 Waypoint from " + offer.fromUsername(),
                        offer.name() + " (" + offer.x() + ", " + offer.y() + ", " + offer.z() + ")",
                        "SHARE", 0xFF34D399, 4500L);
            }
            case "host_opened" -> WorldHostRelayManager.getInstance().onHostOpened(
                    str(msg, "code"), !msg.has("friendsOnly") || msg.get("friendsOnly").getAsBoolean());
            case "host_closed" -> WorldHostRelayManager.getInstance().onHostClosed();
            case "host_guest_count" -> WorldHostRelayManager.getInstance().onGuestCount(
                    msg.has("count") ? msg.get("count").getAsInt() : 0);
            case "relay_stream_open" -> WorldHostRelayManager.getInstance().onRelayStreamOpen(
                    str(msg, "streamId"), str(msg, "guestUsername"));
            case "relay_join_ok" -> WorldHostRelayManager.getInstance().onRelayJoinOk(
                    str(msg, "streamId"), str(msg, "hostUsername"), str(msg, "worldName"));
            case "relay_join_error" -> WorldHostRelayManager.getInstance().onRelayJoinError(str(msg, "error"));
            case "relay_data" -> WorldHostRelayManager.getInstance().onRelayData(
                    str(msg, "streamId"), str(msg, "data"));
            case "relay_stream_close" -> WorldHostRelayManager.getInstance().onRelayStreamClose(
                    str(msg, "streamId"));
            default -> {
            }
        }
    }

    private void applyRemoteCosmetics(CosmeticManager cm, JsonObject obj) {
        if (!obj.has("loadout") || !obj.get("loadout").isJsonObject()) return;
        JsonObject l = obj.getAsJsonObject("loadout");
        CosmeticManager.RemoteLoadout loadout = new CosmeticManager.RemoteLoadout(
                str(l, "cape"),
                str(l, "wings"),
                str(l, "headwear"),
                str(l, "pet"),
                str(l, "aura"),
                str(l, "badge"),
                str(l, "rank")
        );
        cm.updateRemoteLoadout(str(obj, "uuid"), str(obj, "username"), loadout);
    }

    private void updatePresence(JsonObject obj, boolean notifyToast) {
        String username = str(obj, "username");
        if (username.isEmpty()) return;
        String key = username.toLowerCase(Locale.ROOT);
        FriendPresence prev = friendPresenceMap.get(key);
        boolean online = obj.has("online") && obj.get("online").getAsBoolean();
        FriendPresence next = new FriendPresence(
                online,
                username,
                str(obj, "serverKey"),
                str(obj, "worldName"),
                str(obj, "hostedRoomCode"),
                str(obj, "hostedWorldName"),
                !obj.has("hostedFriendsOnly") || obj.get("hostedFriendsOnly").getAsBoolean(),
                System.currentTimeMillis()
        );
        friendPresenceMap.put(key, next);
        if (notifyToast && prev != null) {
            if (!prev.online() && next.online()) {
                ToastNotificationManager.pushToast("soc_on_" + key, "Friend Online",
                        username + " came online on Star Client", "LIVE", 0xFF34D399);
            } else if (!prev.isHosting() && next.isHosting()) {
                ToastNotificationManager.pushToast("soc_host_" + key, "Friend Hosting World",
                        username + " is hosting " + next.hostedWorldName(), "CO-OP", 0xFF38BDF8, 4500L);
            }
        }
    }

    private void appendDm(String friendUsername, DirectMessage dm, boolean incrementUnread) {
        if (friendUsername == null || friendUsername.isBlank()) return;
        String key = friendUsername.trim().toLowerCase(Locale.ROOT);
        Deque<DirectMessage> q = dmHistory.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            q.addLast(dm);
            while (q.size() > MAX_DM_PER_FRIEND) {
                q.removeFirst();
            }
        }
        if (incrementUnread) {
            unreadCounts.merge(key, 1, Integer::sum);
        }
    }

    private static JsonObject buildLocalLoadout() {
        JsonObject l = new JsonObject();
        CosmeticManager cm = CosmeticManager.getInstance();
        if (cm != null) {
            l.addProperty("cape", nullToEmpty(cm.getEquippedCape()));
            l.addProperty("wings", nullToEmpty(cm.getEquippedWings()));
            l.addProperty("headwear", nullToEmpty(cm.getEquippedHeadwear()));
            l.addProperty("pet", nullToEmpty(cm.getEquippedPet()));
            l.addProperty("aura", nullToEmpty(cm.getEquippedAura()));
            l.addProperty("badge", nullToEmpty(cm.getEquippedBadge()));
        }
        RankManager rm = StarClient.getInstance() != null ? StarClient.getInstance().getRankManager() : null;
        if (rm != null) {
            l.addProperty("rank", rm.getSelfRank().name());
        }
        return l;
    }

    private static JsonArray buildFriendsArray() {
        JsonArray arr = new JsonArray();
        for (String name : FriendManager.getFriends()) {
            if (name != null && !name.isBlank()) {
                arr.add(name.trim());
            }
        }
        return arr;
    }

    private static String buildFriendsSignature() {
        List<String> names = new ArrayList<>();
        for (String name : FriendManager.getFriends()) {
            if (name != null && !name.isBlank()) {
                names.add(name.trim().toLowerCase(Locale.ROOT));
            }
        }
        names.sort(String::compareTo);
        return String.join(",", names);
    }

    private static String resolveLocalUuid(Minecraft mc) {
        if (mc != null && mc.getUser() != null && mc.getUser().getProfileId() != null) {
            return mc.getUser().getProfileId().toString().toLowerCase(Locale.ROOT);
        }
        return UUID.nameUUIDFromBytes(resolveLocalUsername(mc).getBytes()).toString().toLowerCase(Locale.ROOT);
    }

    private static String resolveLocalUsername(Minecraft mc) {
        if (mc != null && mc.getUser() != null && mc.getUser().getName() != null) {
            return mc.getUser().getName();
        }
        return "Player";
    }

    private static String resolveServerKey(Minecraft mc) {
        if (mc == null || mc.level == null) return "Main Menu";
        if (mc.getSingleplayerServer() != null) return "Singleplayer";
        ServerData data = mc.getCurrentServer();
        if (data != null && data.ip != null && !data.ip.isBlank()) {
            return data.ip.trim().toLowerCase(Locale.ROOT);
        }
        return "Multiplayer";
    }

    private static String resolveWorldName(Minecraft mc) {
        if (mc != null && mc.getSingleplayerServer() != null) {
            return mc.getSingleplayerServer().getWorldData().getLevelName();
        }
        return "";
    }

    private static String str(JsonObject o, String key) {
        return (o != null && o.has(key) && o.get(key).isJsonPrimitive()) ? o.get(key).getAsString() : "";
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
