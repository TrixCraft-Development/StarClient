package net.starclient.gui;

import net.starclient.util.GuiCompat;
import net.starclient.util.DynamicTextureCompat;
import net.starclient.util.SoundCompat;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.module.ServerMetadataManager;
import org.jspecify.annotations.NonNull;

import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Glassmorphic Quick Server Switcher accessible from the Pause Menu (ESC) and ClickGUI.
 * <p>
 * Opens instantaneously using cached {@code servers.dat} snapshots, cached LRU icon textures,
 * asynchronous {@code servers.dat} reload, background PNG decoding (throttled GPU uploads),
 * and parallel off-thread DNS/SRV server pinging.
 */
public class ServerSwitcherScreen extends Screen {
    private static final int HEADER_H = 42;
    private static final int CARD_H = 48;
    private static final int CARD_GAP = 6;
    private static final long CACHE_TTL_MS = 30_000L;
    private static final long PING_TIMEOUT_MS = 10_000L;
    private static final int MAX_ICON_CACHE = 48;
    private static final int MAX_ICON_UPLOADS_PER_FRAME = 3;

    private static final AtomicInteger ICON_SEQ = new AtomicInteger(1);
    private static final AtomicInteger THREAD_SEQ = new AtomicInteger(1);
    private static final ExecutorService PING_POOL = Executors.newFixedThreadPool(6, r -> {
        Thread t = new Thread(r, "Star-QuickSwitchPinger-" + THREAD_SEQ.getAndIncrement());
        t.setDaemon(true);
        return t;
    });

    // Static snapshot cache for instant opens
    private static final Object CACHE_LOCK = new Object();
    private static long cachedServersDatMtime = Long.MIN_VALUE;
    private static long lastRefreshEpochMs = 0L;
    private static List<CachedServerSnapshot> cachedEntries = List.of();

    // Static LRU icon texture cache (kept alive across screen opens)
    private static final Map<Long, CachedIconTex> ICON_CACHE = new LinkedHashMap<>(32, 0.75F, true);
    private static final Set<Long> DECODING_ICONS = ConcurrentHashMap.newKeySet();
    private static final ConcurrentLinkedQueue<PendingIconUpload> PENDING_ICON_UPLOADS = new ConcurrentLinkedQueue<>();

    private record CachedServerSnapshot(
            String name,
            String ip,
            byte[] iconBytes,
            Component motd,
            Component status,
            net.minecraft.network.protocol.status.ServerStatus.Players players,
            long ping,
            ServerData.State state,
            int protocol
    ) {
        ServerData toServerData() {
            ServerData data = new ServerData(
                    name != null && !name.isBlank() ? name : ip,
                    ip,
                    ServerData.Type.OTHER
            );
            if (iconBytes != null && iconBytes.length > 0) {
                data.setIconBytes(Arrays.copyOf(iconBytes, iconBytes.length));
            }
            if (motd != null) data.motd = motd;
            if (status != null) data.status = status;
            data.players = players;
            data.ping = ping;
            data.protocol = protocol;
            data.setState(state != null ? state : ServerData.State.INITIAL);
            return data;
        }

        static CachedServerSnapshot fromServerData(ServerData data) {
            byte[] icon = data.getIconBytes();
            return new CachedServerSnapshot(
                    data.name,
                    data.ip,
                    icon != null && icon.length > 0 ? Arrays.copyOf(icon, icon.length) : null,
                    data.motd,
                    data.status,
                    data.players,
                    data.ping,
                    data.state(),
                    data.protocol
            );
        }
    }

    private record CachedIconTex(Identifier id, DynamicTextureCompat texture) {}
    private record PendingIconUpload(long key, NativeImage image) {}

    private static final class ServerEntry {
        final ServerData data;
        long lastIconKey;
        Identifier iconTexId;

        ServerEntry(ServerData data) {
            this.data = data;
        }
    }

    private final Screen parent;
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final AtomicInteger pingGeneration = new AtomicInteger(0);
    private final List<ServerEntry> allEntries = new ArrayList<>();
    private final List<ServerEntry> filteredEntries = new ArrayList<>();

    private EditBox searchOrIpBox;
    private String query = "";
    private double scroll = 0.0;
    private double targetScroll = 0.0;
    private long lastFrameNanos = System.nanoTime();
    private long lastPingStartMs = 0L;
    private volatile boolean loadingServers = false;
    private String statusMessage = "";
    private int statusColor = 0xFF94A3B8;

    public ServerSwitcherScreen(Screen parent) {
        super(Component.literal("Quick Server Switcher"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        this.lastFrameNanos = System.nanoTime();

        String prev = this.query;
        this.searchOrIpBox = new EditBox(this.font, 0, 0, 260, 14, Component.literal(""));
        this.searchOrIpBox.setMaxLength(128);
        this.searchOrIpBox.setBordered(false);
        this.searchOrIpBox.setTextColor(0xFFF8FAFC);
        this.searchOrIpBox.setHint(Component.literal("Filter saved servers or enter IP to direct join..."));
        this.searchOrIpBox.setValue(prev);
        this.searchOrIpBox.setResponder(v -> {
            this.query = v;
            applyFilter();
        });
        addWidget(this.searchOrIpBox);
        this.searchOrIpBox.setFocused(true);
        this.setFocused(this.searchOrIpBox);

        if (this.allEntries.isEmpty()) {
            // Instant-open from cached snapshot if available (zero disk I/O, zero DNS on main thread)
            List<CachedServerSnapshot> snapshot;
            long lastRef;
            synchronized (CACHE_LOCK) {
                snapshot = cachedEntries;
                lastRef = lastRefreshEpochMs;
            }
            if (!snapshot.isEmpty()) {
                for (CachedServerSnapshot item : snapshot) {
                    ServerEntry entry = new ServerEntry(item.toServerData());
                    bindCachedIconIfReady(entry);
                    this.allEntries.add(entry);
                }
                applyFilter();
                boolean stale = (System.currentTimeMillis() - lastRef) >= CACHE_TTL_MS;
                reloadAndPingServers(stale, false);
            } else {
                this.loadingServers = true;
                reloadAndPingServers(true, true);
            }
        } else {
            applyFilter();
        }
    }

    private void reloadAndPingServers(boolean forceRefresh, boolean showLoadingState) {
        int gen = this.pingGeneration.incrementAndGet();
        this.pinger.removeAll();
        if (showLoadingState) {
            this.loadingServers = true;
        }

        Minecraft client = Minecraft.getInstance();
        boolean nativeTransport = client.options.useNativeTransport();
        Path serversDatPath = client.gameDirectory.toPath().resolve("servers.dat");

        PING_POOL.execute(() -> {
            if (gen != this.pingGeneration.get()) return;

            long diskMtime = readFileMtime(serversDatPath);
            boolean needDiskReload;
            synchronized (CACHE_LOCK) {
                needDiskReload = cachedEntries.isEmpty() || diskMtime != cachedServersDatMtime;
            }

            if (needDiskReload) {
                List<ServerData> loadedList = new ArrayList<>();
                try {
                    ServerList serverList = new ServerList(client);
                    serverList.load();
                    for (int i = 0; i < serverList.size(); i++) {
                        loadedList.add(serverList.get(i));
                    }
                } catch (Throwable t) {
                    StarClient.LOGGER.warn("Failed reading servers.dat asynchronously: {}", t.toString());
                }

                // Build snapshot preserving previous cached ping/icon for unchanged IPs
                Map<String, CachedServerSnapshot> prevByIp = new HashMap<>();
                synchronized (CACHE_LOCK) {
                    for (CachedServerSnapshot old : cachedEntries) {
                        if (old.ip != null) {
                            prevByIp.put(old.ip.toLowerCase(Locale.ROOT), old);
                        }
                    }
                    List<CachedServerSnapshot> nextCache = new ArrayList<>(loadedList.size());
                    for (ServerData sd : loadedList) {
                        CachedServerSnapshot prev = sd.ip != null ? prevByIp.get(sd.ip.toLowerCase(Locale.ROOT)) : null;
                        if (prev != null && !forceRefresh) {
                            nextCache.add(new CachedServerSnapshot(
                                    sd.name, sd.ip,
                                    sd.getIconBytes() != null ? sd.getIconBytes() : prev.iconBytes,
                                    prev.motd, prev.status, prev.players, prev.ping, prev.state, prev.protocol
                            ));
                        } else {
                            if (prev != null && sd.getIconBytes() == null && prev.iconBytes != null) {
                                sd.setIconBytes(Arrays.copyOf(prev.iconBytes, prev.iconBytes.length));
                            }
                            nextCache.add(CachedServerSnapshot.fromServerData(sd));
                        }
                    }
                    cachedEntries = List.copyOf(nextCache);
                    cachedServersDatMtime = diskMtime;
                }

                if (gen != this.pingGeneration.get()) return;
                client.execute(() -> {
                    if (gen != this.pingGeneration.get()) return;
                    this.loadingServers = false;
                    applyEntriesFromCache(forceRefresh || prevByIp.isEmpty(), nativeTransport, gen);
                });
            } else if (forceRefresh) {
                client.execute(() -> {
                    if (gen != this.pingGeneration.get()) return;
                    this.loadingServers = false;
                    startParallelPings(nativeTransport, gen);
                });
            } else {
                this.loadingServers = false;
            }
        });
    }

    private void applyEntriesFromCache(boolean shouldPing, boolean nativeTransport, int gen) {
        this.allEntries.clear();
        List<CachedServerSnapshot> snapshot;
        synchronized (CACHE_LOCK) {
            snapshot = cachedEntries;
        }
        for (CachedServerSnapshot item : snapshot) {
            ServerEntry entry = new ServerEntry(item.toServerData());
            bindCachedIconIfReady(entry);
            this.allEntries.add(entry);
        }
        applyFilter();
        if (shouldPing) {
            startParallelPings(nativeTransport, gen);
        }
    }

    private void startParallelPings(boolean nativeTransport, int gen) {
        this.pinger.removeAll();
        this.lastPingStartMs = System.currentTimeMillis();
        synchronized (CACHE_LOCK) {
            lastRefreshEpochMs = this.lastPingStartMs;
        }
        Minecraft client = Minecraft.getInstance();
        EventLoopGroupHolder eventLoop = EventLoopGroupHolder.remote(nativeTransport);
        List<ServerEntry> targets = new ArrayList<>(this.allEntries);

        for (ServerEntry entry : targets) {
            ServerData data = entry.data;
            data.setState(ServerData.State.PINGING);
            data.ping = -1L;
            PING_POOL.execute(() -> {
                if (gen != this.pingGeneration.get()) return;
                try {
                    this.pinger.pingServer(
                            data,
                            () -> client.execute(() -> {
                                if (gen != this.pingGeneration.get()) return;
                                updateCachedSnapshot(data);
                            }),
                            () -> client.execute(() -> {
                                if (gen != this.pingGeneration.get()) return;
                                promotePingSuccessState(data);
                                updateCachedSnapshot(data);
                            }),
                            eventLoop
                    );
                } catch (UnknownHostException e) {
                    client.execute(() -> {
                        if (gen != this.pingGeneration.get()) return;
                        data.setState(ServerData.State.UNREACHABLE);
                        data.motd = Component.literal("Can't resolve hostname");
                        updateCachedSnapshot(data);
                    });
                } catch (Throwable t) {
                    client.execute(() -> {
                        if (gen != this.pingGeneration.get()) return;
                        data.setState(ServerData.State.UNREACHABLE);
                        updateCachedSnapshot(data);
                    });
                }
            });
        }
    }

    private static void promotePingSuccessState(ServerData data) {
        int currentProtocol = SharedConstants.getCurrentVersion().protocolVersion();
        data.setState(data.protocol == currentProtocol
                ? ServerData.State.SUCCESSFUL
                : ServerData.State.INCOMPATIBLE);
        if (data.ping > 0L) {
            ServerMetadataManager.recordPingSample(data.ip, (int) data.ping);
        }
    }

    private static void updateCachedSnapshot(ServerData data) {
        if (data == null || data.ip == null) return;
        String ipKey = data.ip.toLowerCase(Locale.ROOT);
        synchronized (CACHE_LOCK) {
            if (cachedEntries.isEmpty()) return;
            List<CachedServerSnapshot> next = new ArrayList<>(cachedEntries.size());
            boolean replaced = false;
            for (CachedServerSnapshot item : cachedEntries) {
                if (!replaced && item.ip != null && item.ip.toLowerCase(Locale.ROOT).equals(ipKey)) {
                    next.add(CachedServerSnapshot.fromServerData(data));
                    replaced = true;
                } else {
                    next.add(item);
                }
            }
            if (replaced) {
                cachedEntries = List.copyOf(next);
            }
        }
    }

    private static long readFileMtime(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toMillis() : -1L;
        } catch (Exception e) {
            return -1L;
        }
    }

    private void applyFilter() {
        this.filteredEntries.clear();
        String q = this.query == null ? "" : this.query.trim().toLowerCase(Locale.ROOT);
        for (ServerEntry e : this.allEntries) {
            if (q.isEmpty()
                    || (e.data.name != null && e.data.name.toLowerCase(Locale.ROOT).contains(q))
                    || (e.data.ip != null && e.data.ip.toLowerCase(Locale.ROOT).contains(q))) {
                this.filteredEntries.add(e);
            }
        }
        this.targetScroll = 0.0;
        this.scroll = 0.0;
    }

    private static long iconFingerprint(byte[] bytes) {
        long h = 0xcbf29ce484222325L;
        for (byte b : bytes) {
            h ^= (b & 0xFFL);
            h *= 0x100000001b3L;
        }
        return h ^ ((long) bytes.length << 32);
    }

    private void bindCachedIconIfReady(ServerEntry entry) {
        byte[] bytes = entry.data.getIconBytes();
        if (bytes == null || bytes.length == 0) return;
        long key = iconFingerprint(bytes);
        entry.lastIconKey = key;
        CachedIconTex cached = ICON_CACHE.get(key);
        if (cached != null) {
            entry.iconTexId = cached.id();
        }
    }

    private void syncServerIcons() {
        Minecraft client = Minecraft.getInstance();

        // 1. Drain up to MAX_ICON_UPLOADS_PER_FRAME decoded icons onto GPU
        int uploaded = 0;
        PendingIconUpload pending;
        while (uploaded < MAX_ICON_UPLOADS_PER_FRAME && (pending = PENDING_ICON_UPLOADS.poll()) != null) {
            if (ICON_CACHE.containsKey(pending.key())) {
                pending.image().close();
                continue;
            }
            try {
                Identifier id = Identifier.fromNamespaceAndPath(StarClient.MOD_ID,
                        "server_icon_" + ICON_SEQ.getAndIncrement());
                DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_srv_icon", pending.image());
                tex.register(client.getTextureManager(), id);
                ICON_CACHE.put(pending.key(), new CachedIconTex(id, tex));
                evictOldIcons(client);
                uploaded++;
            } catch (Throwable t) {
                try {
                    pending.image().close();
                } catch (Throwable ignored) {
                }
            }
        }

        // 2. Bind cached textures or queue off-thread PNG decode
        for (ServerEntry entry : this.allEntries) {
            byte[] bytes = entry.data.getIconBytes();
            if (bytes == null || bytes.length == 0) continue;
            long key = iconFingerprint(bytes);
            if (entry.lastIconKey == key && entry.iconTexId != null) {
                continue;
            }
            entry.lastIconKey = key;
            CachedIconTex cached = ICON_CACHE.get(key);
            if (cached != null) {
                entry.iconTexId = cached.id();
                continue;
            }
            if (DECODING_ICONS.add(key)) {
                byte[] copy = Arrays.copyOf(bytes, bytes.length);
                PING_POOL.execute(() -> {
                    try {
                        NativeImage img = NativeImage.read(copy);
                        PENDING_ICON_UPLOADS.add(new PendingIconUpload(key, img));
                    } catch (Throwable ignored) {
                    } finally {
                        DECODING_ICONS.remove(key);
                    }
                });
            }
        }
    }

    private static void evictOldIcons(Minecraft client) {
        if (ICON_CACHE.size() <= MAX_ICON_CACHE) return;
        var it = ICON_CACHE.entrySet().iterator();
        while (ICON_CACHE.size() > MAX_ICON_CACHE && it.hasNext()) {
            CachedIconTex old = it.next().getValue();
            it.remove();
            try {
                client.getTextureManager().release(old.id());
                old.texture().close();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.pinger.tick();
        long now = System.currentTimeMillis();
        for (ServerEntry entry : this.allEntries) {
            ServerData data = entry.data;
            if (data.state() == ServerData.State.PINGING) {
                if (data.ping >= 0L) {
                    promotePingSuccessState(data);
                    updateCachedSnapshot(data);
                } else {
                    String motdStr = data.motd != null ? data.motd.getString() : "";
                    if (motdStr.startsWith("Can't ")
                            || (this.lastPingStartMs > 0L && now - this.lastPingStartMs > PING_TIMEOUT_MS)) {
                        data.setState(ServerData.State.UNREACHABLE);
                        updateCachedSnapshot(data);
                    }
                }
            }
        }
    }

    private int panelW() {
        return Math.clamp(this.width - 36, 460, 620);
    }

    private int panelH() {
        return Math.clamp(this.height - 32, 300, 440);
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor) {
        int mouseX = extractor.mouseX();
        int mouseY = extractor.mouseY();
        float delta = extractor.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
    //?}
        //? if >=26.4 {
        /*
        super.extractRenderState(extractor);
        */
        //?} else {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        //?}
        syncServerIcons();

        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1_000_000_000.0F, 0.001F, 0.1F);
        lastFrameNanos = now;
        this.scroll += (this.targetScroll - this.scroll) * Math.min(1.0F, 16.0F * dt);
        if (Math.abs(this.targetScroll - this.scroll) < 0.25) {
            this.scroll = this.targetScroll;
        }

        Minecraft client = Minecraft.getInstance();
        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bg = 0xF4000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        int pw = panelW();
        int ph = panelH();
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;

        extractor.fill(0, 0, this.width, this.height, 0x88040812);

        GuiRenderUtils.drawDropShadow(extractor, px, py, pw, ph, 8, 8, 145);
        GuiRenderUtils.fillRoundedRect(extractor, px, py, pw, ph, 8, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, px, py, pw, ph, 8, border);

        // Header
        GuiRenderUtils.fillRoundedRect(extractor, px, py, pw, HEADER_H, 8, surface);
        extractor.fill(px, py + HEADER_H - 1, px + pw, py + HEADER_H, border);

        GuiRenderUtils.drawText(extractor, this.font, "🌐 Quick Server Switcher", px + 14, py + 10, accent, true);

        ServerData currentSrv = client.getCurrentServer();
        String currentLabel;
        int currentColor;
        if (currentSrv != null && currentSrv.ip != null) {
            currentLabel = "● Connected: " + currentSrv.ip;
            currentColor = 0xFF34D399;
        } else if (client.isLocalServer()) {
            currentLabel = "● Singleplayer World";
            currentColor = 0xFFFBBF24;
        } else {
            currentLabel = "● Not in a server";
            currentColor = 0xFF94A3B8;
        }
        GuiRenderUtils.drawText(extractor, this.font, GuiRenderUtils.truncate(this.font, currentLabel, pw - 160),
                px + 14, py + 24, currentColor);

        int btnY = py + 11;
        int closeX = px + pw - 30;
        boolean closeHov = isHovered(mouseX, mouseY, closeX, btnY, 20, 20);
        GuiRenderUtils.fillRoundedRect(extractor, closeX, btnY, 20, 20, 5, closeHov ? 0x44EF4444 : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, closeX, btnY, 20, 20, 5, closeHov ? 0xFFEF4444 : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "✕", closeX + 10, btnY + 6, closeHov ? 0xFFF87171 : 0xFF94A3B8);

        int refW = 72;
        int refX = closeX - refW - 6;
        boolean refHov = isHovered(mouseX, mouseY, refX, btnY, refW, 20);
        GuiRenderUtils.fillRoundedRect(extractor, refX, btnY, refW, 20, 5, refHov ? surfaceHover : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, refX, btnY, refW, 20, 5, refHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "↻ Refresh", refX + refW / 2, btnY + 6,
                refHov ? accent : 0xFFE2E8F0);

        // Direct Connect / Search Row
        int rowX = px + 14;
        int rowY = py + HEADER_H + 10;
        int directW = 86;
        int boxW = pw - 28 - directW - 8;
        int boxH = 22;

        boolean boxFocused = this.searchOrIpBox != null && this.searchOrIpBox.isFocused();
        GuiRenderUtils.fillRoundedRect(extractor, rowX, rowY, boxW, boxH, 5, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, rowX, rowY, boxW, boxH, 5, boxFocused ? accent : border);
        GuiRenderUtils.drawText(extractor, this.font, "🔍", rowX + 6, rowY + 7, boxFocused ? accent : 0xFF64748B);
        if (this.searchOrIpBox != null) {
            this.searchOrIpBox.setPosition(rowX + 18, rowY + 7);
            this.searchOrIpBox.setWidth(boxW - 24);
            GuiCompat.extractWidget(this.searchOrIpBox, extractor, mouseX, mouseY, delta);
        }

        String trimmedQuery = this.query == null ? "" : this.query.trim();
        boolean canDirect = !trimmedQuery.isEmpty() && ServerAddress.isValidAddress(trimmedQuery);
        int dirX = rowX + boxW + 8;
        boolean dirHov = canDirect && isHovered(mouseX, mouseY, dirX, rowY, directW, boxH);
        int dirBg = canDirect ? (dirHov ? accentDark : accent) : bgDark;
        GuiRenderUtils.fillRoundedRect(extractor, dirX, rowY, directW, boxH, 5, dirBg);
        if (!canDirect) {
            GuiRenderUtils.drawRoundedOutline(extractor, dirX, rowY, directW, boxH, 5, border);
        }
        GuiRenderUtils.drawCenteredText(extractor, this.font, "▶ Direct Join", dirX + directW / 2, rowY + 7,
                canDirect ? 0xFFFFFFFF : 0xFF64748B);

        // Subheader
        int subY = rowY + boxH + 7;
        GuiRenderUtils.drawText(extractor, this.font, "Saved Servers (" + this.filteredEntries.size() + ")", rowX, subY, 0xFFCBD5E1);
        if (!this.statusMessage.isEmpty()) {
            int sw = this.font.width(this.statusMessage);
            GuiRenderUtils.drawText(extractor, this.font, this.statusMessage, px + pw - 14 - sw, subY, this.statusColor);
        }

        // Scrollable server list
        int listLeft = px + 14;
        int listRight = px + pw - 14;
        int listTop = subY + 13;
        int listBottom = py + ph - 12;
        int listW = listRight - listLeft;
        int listH = listBottom - listTop;

        int totalH = Math.max(0, this.filteredEntries.size() * (CARD_H + CARD_GAP) - CARD_GAP);
        int maxScroll = Math.max(0, totalH - listH);
        this.targetScroll = Math.clamp(this.targetScroll, 0.0, maxScroll);
        this.scroll = Math.clamp(this.scroll, 0.0, maxScroll);

        String currentIp = currentSrv != null && currentSrv.ip != null ? currentSrv.ip.toLowerCase(Locale.ROOT) : null;

        extractor.enableScissor(listLeft - 2, listTop, listRight + 2, listBottom);
        if (this.filteredEntries.isEmpty()) {
            String emptyMsg = this.loadingServers
                    ? "Loading saved servers..."
                    : (this.allEntries.isEmpty()
                    ? "No saved servers yet — enter an IP above and click 'Direct Join'!"
                    : "No saved servers match \"" + trimmedQuery + "\" — press Enter to Direct Join!");
            GuiRenderUtils.drawCenteredText(extractor, this.font, emptyMsg,
                    px + pw / 2, listTop + listH / 2 - 4, 0xFF64748B);
        } else {
            int cy = (int) Math.round(listTop - this.scroll);
            for (ServerEntry entry : this.filteredEntries) {
                if (cy + CARD_H >= listTop && cy <= listBottom) {
                    ServerData data = entry.data;
                    boolean isCurrent = currentIp != null && data.ip != null
                            && data.ip.toLowerCase(Locale.ROOT).equals(currentIp);
                    boolean cardHov = mouseY >= listTop && mouseY <= listBottom
                            && isHovered(mouseX, mouseY, listLeft, cy, listW, CARD_H);

                    int cardBg = isCurrent
                            ? GuiRenderUtils.lerpColor(surface, 0xFF065F46, 0.22F)
                            : (cardHov ? surfaceHover : surface);
                    int cardBorder = isCurrent ? 0xFF34D399 : (cardHov ? accent : border);
                    GuiRenderUtils.fillRoundedRect(extractor, listLeft, cy, listW, CARD_H, 6, cardBg);
                    GuiRenderUtils.drawRoundedOutline(extractor, listLeft, cy, listW, CARD_H, 6, cardBorder);

                    // Server Icon (32x32)
                    int iconX = listLeft + 8;
                    int iconY = cy + 8;
                    GuiRenderUtils.fillRoundedRect(extractor, iconX, iconY, 32, 32, 5, bgDark);
                    if (entry.iconTexId != null) {
                        extractor.blit(entry.iconTexId, iconX, iconY, iconX + 32, iconY + 32, 0.0F, 1.0F, 0.0F, 1.0F);
                    } else {
                        GuiRenderUtils.drawCenteredText(extractor, this.font, "🌐", iconX + 16, iconY + 12, accent);
                    }
                    GuiRenderUtils.drawRoundedOutline(extractor, iconX, iconY, 32, 32, 5, border);

                    // Join / Reconnect button on right
                    int joinW = isCurrent ? 74 : 56;
                    int joinH = 22;
                    int joinX = listLeft + listW - joinW - 8;
                    int joinY = cy + (CARD_H - joinH) / 2;
                    boolean joinHov = cardHov && isHovered(mouseX, mouseY, joinX, joinY, joinW, joinH);
                    int joinBg = joinHov ? accentDark : (cardHov ? accent : bgDark);
                    GuiRenderUtils.fillRoundedRect(extractor, joinX, joinY, joinW, joinH, 5, joinBg);
                    if (!cardHov) {
                        GuiRenderUtils.drawRoundedOutline(extractor, joinX, joinY, joinW, joinH, 5, border);
                    }
                    GuiRenderUtils.drawCenteredText(extractor, this.font, isCurrent ? "Reconnect" : "Join →",
                            joinX + joinW / 2, joinY + 7, cardHov ? 0xFFFFFFFF : accent);

                    // Ping + Player count column (just left of Join button)
                    String pingStr;
                    int pingColor;
                    String playersStr = "";
                    ServerData.State st = data.state();
                    if (st == ServerData.State.PINGING || st == ServerData.State.INITIAL) {
                        pingStr = "Pinging...";
                        pingColor = 0xFF94A3B8;
                    } else if (st == ServerData.State.UNREACHABLE) {
                        pingStr = "Offline";
                        pingColor = 0xFFF87171;
                    } else {
                        long ms = Math.max(0L, data.ping);
                        pingStr = ms + " ms";
                        pingColor = ms < 80 ? 0xFF34D399 : (ms < 160 ? 0xFFFBBF24 : 0xFFF87171);
                        if (data.players != null) {
                            playersStr = data.players.online() + "/" + data.players.max();
                        } else if (data.status != null && !data.status.getString().isEmpty()) {
                            playersStr = stripFormatting(data.status.getString());
                        }
                    }

                    int statsRight = joinX - 10;
                    int pingW = this.font.width(pingStr);
                    int playersW = this.font.width(playersStr);
                    int statsBlockW = Math.max(pingW, playersW) + 6;
                    GuiRenderUtils.drawText(extractor, this.font, pingStr, statsRight - pingW, cy + 12, pingColor);
                    if (!playersStr.isEmpty()) {
                        GuiRenderUtils.drawText(extractor, this.font, playersStr, statsRight - playersW, cy + 25, 0xFF94A3B8);
                    }

                    // Server Name, IP, and MOTD
                    int textX = iconX + 40;
                    int textMaxW = Math.max(80, statsRight - statsBlockW - textX - 8);
                    String srvName = (data.name != null && !data.name.isBlank()) ? data.name : data.ip;
                    String nameClipped = GuiRenderUtils.truncate(this.font, srvName, textMaxW - (isCurrent ? 54 : 0));
                    GuiRenderUtils.drawText(extractor, this.font, nameClipped, textX, cy + 8, 0xFFFFFFFF, true);

                    if (isCurrent) {
                        int tagX = textX + this.font.width(nameClipped) + 6;
                        int tagW = 46;
                        GuiRenderUtils.fillRoundedRect(extractor, tagX, cy + 7, tagW, 11, 3, 0x3334D399);
                        GuiRenderUtils.drawCenteredText(extractor, this.font, "CURRENT", tagX + tagW / 2, cy + 9, 0xFF34D399);
                    }

                    String ipLine = data.ip != null ? data.ip : "";
                    GuiRenderUtils.drawText(extractor, this.font, GuiRenderUtils.truncate(this.font, ipLine, textMaxW),
                            textX, cy + 20, accent);

                    String motd = data.motd != null ? stripFormatting(data.motd.getString()).replace('\n', ' ').trim() : "";
                    if (motd.isEmpty()) {
                        motd = st == ServerData.State.PINGING ? "Querying server status..." : "Minecraft Multiplayer Server";
                    }
                    GuiRenderUtils.drawText(extractor, this.font, GuiRenderUtils.truncate(this.font, motd, textMaxW),
                            textX, cy + 32, 0xFF94A3B8);
                }
                cy += CARD_H + CARD_GAP;
            }
        }
        extractor.disableScissor();

        if (maxScroll > 0) {
            int sbX = px + pw - 7;
            int thumbH = Math.max(24, (int) ((double) listH * listH / Math.max(1, totalH)));
            int thumbY = listTop + (int) ((listH - thumbH) * (this.scroll / maxScroll));
            GuiRenderUtils.fillRoundedRect(extractor, sbX, listTop, 3, listH, 1, 0x33FFFFFF);
            GuiRenderUtils.fillRoundedRect(extractor, sbX, thumbY, 3, thumbH, 1, accent);
        }
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        int pw = panelW();
        int ph = panelH();
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;

        int btnY = py + 11;
        int closeX = px + pw - 30;
        if (isHovered(mx, my, closeX, btnY, 20, 20)) {
            playClick();
            onClose();
            return true;
        }

        int refW = 72;
        int refX = closeX - refW - 6;
        if (isHovered(mx, my, refX, btnY, refW, 20)) {
            playClick();
            reloadAndPingServers(true, false);
            this.statusMessage = "Refreshing pings...";
            this.statusColor = 0xFF94A3B8;
            return true;
        }

        int rowX = px + 14;
        int rowY = py + HEADER_H + 10;
        int directW = 86;
        int boxW = pw - 28 - directW - 8;
        int boxH = 22;

        if (this.searchOrIpBox != null && isHovered(mx, my, rowX, rowY, boxW, boxH)) {
            this.searchOrIpBox.setFocused(true);
            this.setFocused(this.searchOrIpBox);
            this.searchOrIpBox.mouseClicked(event, doubleClick);
            return true;
        }

        int dirX = rowX + boxW + 8;
        if (isHovered(mx, my, dirX, rowY, directW, boxH)) {
            tryDirectConnect();
            return true;
        }

        int listLeft = px + 14;
        int listRight = px + pw - 14;
        int listTop = rowY + boxH + 20;
        int listBottom = py + ph - 12;
        int listW = listRight - listLeft;

        if (mx >= listLeft && mx <= listRight && my >= listTop && my <= listBottom) {
            int cy = (int) Math.round(listTop - this.scroll);
            for (ServerEntry entry : this.filteredEntries) {
                if (isHovered(mx, my, listLeft, cy, listW, CARD_H)) {
                    playClick();
                    switchToServer(entry.data);
                    return true;
                }
                cy += CARD_H + CARD_GAP;
            }
        }

        if (this.searchOrIpBox != null) {
            this.searchOrIpBox.setFocused(false);
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void tryDirectConnect() {
        String ip = this.query == null ? "" : this.query.trim();
        if (ip.isEmpty() || !ServerAddress.isValidAddress(ip)) {
            this.statusMessage = "Enter a valid server address";
            this.statusColor = 0xFFF87171;
            return;
        }
        playClick();
        ServerData direct = new ServerData(ip, ip, ServerData.Type.OTHER);
        switchToServer(direct);
    }

    public static void switchToServer(ServerData target) {
        if (target == null || target.ip == null || target.ip.isBlank()) return;
        Minecraft client = Minecraft.getInstance();
        ServerData serverCopy = new ServerData(
                target.name != null && !target.name.isBlank() ? target.name : target.ip,
                target.ip,
                ServerData.Type.OTHER
        );
        serverCopy.copyFrom(target);

        boolean inWorld = client.level != null || client.getConnection() != null || client.getSingleplayerServer() != null;
        if (inWorld) {
            if (client.level != null) {
                client.level.disconnect(Component.literal("Switching server"));
            }
            if (client.isLocalServer()) {
                client.disconnectWithSavingScreen();
            } else {
                client.disconnectWithProgressScreen();
            }
        }

        ServerAddress address = ServerAddress.parseString(serverCopy.ip);
        ConnectScreen.startConnecting(new TitleScreen(), client, address, serverCopy, false, null);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        this.targetScroll -= verticalAmount * 30.0;
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            if (this.filteredEntries.size() == 1 && !this.query.trim().contains(".")) {
                playClick();
                switchToServer(this.filteredEntries.get(0).data);
                return true;
            }
            tryDirectConnect();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        return super.charTyped(event);
    }

    @Override
    public void removed() {
        this.pingGeneration.incrementAndGet();
        this.pinger.removeAll();
        super.removed();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String stripFormatting(String s) {
        if (s == null) return "";
        return s.replaceAll("§[0-9a-fk-orA-FK-OR]", "");
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
