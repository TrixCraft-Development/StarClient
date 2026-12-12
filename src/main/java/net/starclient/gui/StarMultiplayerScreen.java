package net.starclient.gui;

import net.starclient.util.GuiCompat;
import net.starclient.util.SoundCompat;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.server.players.NameAndId;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.friend.FriendManager;
import net.starclient.module.ServerMetadataManager;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Star Client's custom glassmorphic Multiplayer server browser.
 * Syncs directly with Minecraft's native servers.dat via ServerList while storing
 * folders, pins, notes, last-played metadata, and rejoin commands in server_meta.json.
 */
public class StarMultiplayerScreen extends Screen {

    private enum FilterMode {
        ALL("All"),
        PINNED("★ Pinned"),
        ONLINE("● Online"),
        FRIENDS("♥ Friends");

        final String label;

        FilterMode(String label) {
            this.label = label;
        }
    }

    private enum ModalMode {
        NONE,
        CREATE_FOLDER,
        RENAME_FOLDER,
        SERVER_DETAILS
    }

    private record BrowserRow(
            boolean isFolderHeader,
            ServerMetadataManager.FolderEntry folder,
            ServerData server,
            int serverListIndex,
            boolean indented,
            int folderMemberCount
    ) {}

    private record ButtonRect(String id, int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private static volatile boolean bypassRedirectOnce = false;
    private static Screen rememberedLastScreen = null;

    private final Screen lastScreen;
    private final AccountSwitcherOverlay accountSwitcher = new AccountSwitcherOverlay();
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final Map<String, FaviconTextureCompat> faviconCache = new HashMap<>();
    private ExecutorService pingExecutor;

    private ServerList serverList;
    private EditBox searchBox;
    private String lastSearchQuery = "";
    private FilterMode filterMode = FilterMode.ALL;

    private ServerData selectedServer;
    private int selectedServerIndex = -1;
    private long lastClickMs = 0L;
    private int lastClickedIndex = -1;

    private double scrollOffset = 0.0;
    private double maxScroll = 0.0;
    private long lastPingStartMs = 0L;

    // Drag-and-drop state for reordering in servers.dat or moving into folders
    private int dragSourceServerIndex = -1;
    private double dragStartY = 0.0;
    private boolean draggingActive = false;

    // Inline modal state (Folder create/rename, Server Note/Folder/Command editor)
    private ModalMode modalMode = ModalMode.NONE;
    private EditBox modalInputPrimary;
    private EditBox modalInputSecondary;
    private String modalTargetFolderId = "";
    private String modalServerIp = "";
    private String modalSelectedFolderId = "";

    private final List<BrowserRow> renderedRows = new ArrayList<>();
    private final List<ButtonRect> clickableRegions = new ArrayList<>();

    public StarMultiplayerScreen(Screen lastScreen) {
        super(Component.literal("Multiplayer"));
        this.lastScreen = lastScreen != null ? lastScreen : new TitleScreen();
        rememberedLastScreen = this.lastScreen;
    }

    public static void rememberLastScreen(Screen screen) {
        if (screen != null) {
            rememberedLastScreen = screen;
        }
    }

    public static boolean consumeBypassRedirectOnce() {
        boolean v = bypassRedirectOnce;
        bypassRedirectOnce = false;
        return v;
    }

    public static void openVanillaMultiplayer(Screen lastScreen) {
        bypassRedirectOnce = true;
        Screen parent = lastScreen != null ? lastScreen : new TitleScreen();
        Minecraft.getInstance().gui.setScreen(new JoinMultiplayerScreen(parent));
    }

    public static void openFromVanilla(Screen vanillaScreen) {
        Screen parent = rememberedLastScreen != null ? rememberedLastScreen : new TitleScreen();
        Minecraft.getInstance().gui.setScreen(new StarMultiplayerScreen(parent));
    }

    @Override
    protected void init() {
        super.init();
        ServerMetadataManager.ensureLoaded();

        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (this.serverList == null) {
            this.serverList = new ServerList(client);
            this.serverList.load();
            pingAllServers();
        }

        String prevSearch = this.searchBox != null ? this.searchBox.getValue() : this.lastSearchQuery;
        PanelBounds pb = computePanelBounds();
        int searchY = pb.y + 38;
        int searchW = Math.max(140, Math.min(260, pb.w - 310));
        this.searchBox = new EditBox(this.font, pb.x + 18, searchY + 4, searchW, 12, Component.literal(""));
        this.searchBox.setMaxLength(80);
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(0xFFF8FAFC);
        this.searchBox.setHint(Component.literal("Search servers, IPs, notes..."));
        this.searchBox.setValue(prevSearch);
        addWidget(this.searchBox);

        if (this.modalMode != ModalMode.NONE) {
            initModalWidgets();
        }
    }

    private void initModalWidgets() {
        PanelBounds pb = computePanelBounds();
        int mw = 320;
        int mh = this.modalMode == ModalMode.SERVER_DETAILS ? 186 : 112;
        int mx = pb.x + (pb.w - mw) / 2;
        int my = pb.y + (pb.h - mh) / 2;

        String prev1 = this.modalInputPrimary != null ? this.modalInputPrimary.getValue() : "";
        String prev2 = this.modalInputSecondary != null ? this.modalInputSecondary.getValue() : "";

        this.modalInputPrimary = new EditBox(this.font, mx + 18, my + 44, mw - 36, 12, Component.literal(""));
        this.modalInputPrimary.setMaxLength(96);
        this.modalInputPrimary.setBordered(false);
        this.modalInputPrimary.setTextColor(0xFFF8FAFC);
        this.modalInputPrimary.setHint(Component.literal(
                this.modalMode == ModalMode.SERVER_DETAILS ? "Optional server note..." : "Folder name..."));
        this.modalInputPrimary.setValue(prev1);
        addWidget(this.modalInputPrimary);

        if (this.modalMode == ModalMode.SERVER_DETAILS) {
            this.modalInputSecondary = new EditBox(this.font, mx + 18, my + 84, mw - 36, 12, Component.literal(""));
            this.modalInputSecondary.setMaxLength(96);
            this.modalInputSecondary.setBordered(false);
            this.modalInputSecondary.setTextColor(0xFFF8FAFC);
            this.modalInputSecondary.setHint(Component.literal("Post-reconnect cmd (e.g. /server survival)"));
            this.modalInputSecondary.setValue(prev2);
            addWidget(this.modalInputSecondary);
        } else {
            this.modalInputSecondary = null;
        }
    }

    private ExecutorService ensurePingExecutor() {
        if (this.pingExecutor == null || this.pingExecutor.isShutdown()) {
            this.pingExecutor = Executors.newFixedThreadPool(4, r -> {
                Thread t = new Thread(r, "Star-ServerPinger");
                t.setDaemon(true);
                return t;
            });
        }
        return this.pingExecutor;
    }

    private void pingAllServers() {
        this.pinger.removeAll();
        if (this.serverList == null) {
            return;
        }
        this.lastPingStartMs = System.currentTimeMillis();
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        boolean nativeTransport = client.options.useNativeTransport();
        ExecutorService executor = ensurePingExecutor();
        for (int i = 0; i < this.serverList.size(); i++) {
            ServerData data = this.serverList.get(i);
            data.setState(ServerData.State.PINGING);
            data.ping = -1L;
            data.motd = Component.empty();
            executor.execute(() -> {
                try {
                    this.pinger.pingServer(
                            data,
                            () -> client.execute(() -> {
                                if (this.serverList != null) {
                                    this.serverList.save();
                                }
                            }),
                            () -> client.execute(() -> promotePingSuccessState(data)),
                            EventLoopGroupHolder.remote(nativeTransport)
                    );
                } catch (Throwable t) {
                    client.execute(() -> {
                        data.setState(ServerData.State.UNREACHABLE);
                        data.status = Component.literal("Can't resolve hostname");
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

    private static boolean isServerOnline(ServerData data) {
        if (data == null) {
            return false;
        }
        ServerData.State state = data.state();
        return state == ServerData.State.SUCCESSFUL
                || (state == ServerData.State.INCOMPATIBLE && data.ping >= 0L);
    }

    @Override
    public void tick() {
        super.tick();
        this.pinger.tick();
        if (this.serverList == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < this.serverList.size(); i++) {
            ServerData data = this.serverList.get(i);
            if (data.state() == ServerData.State.PINGING) {
                if (data.ping >= 0L) {
                    promotePingSuccessState(data);
                } else {
                    String motdStr = data.motd != null ? data.motd.getString() : "";
                    if (motdStr.startsWith("Can't ")
                            || (this.lastPingStartMs > 0L && now - this.lastPingStartMs > 10_000L)) {
                        data.setState(ServerData.State.UNREACHABLE);
                    }
                }
            }
        }
    }

    @Override
    public void removed() {
        this.pinger.removeAll();
        if (this.pingExecutor != null) {
            this.pingExecutor.shutdownNow();
            this.pingExecutor = null;
        }
        closeFavicons();
        ServerMetadataManager.saveSync();
        super.removed();
    }

    private void closeFavicons() {
        for (FaviconTextureCompat compat : this.faviconCache.values()) {
            compat.close();
        }
        this.faviconCache.clear();
    }

    @Override
    public void onClose() {
        ServerMetadataManager.saveSync();
        Minecraft.getInstance().gui.setScreen(this.lastScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private PanelBounds computePanelBounds() {
        int pw = Math.min(780, this.width - 32);
        int topMargin = 34;
        int bottomMargin = 14;
        int ph = Math.max(240, this.height - topMargin - bottomMargin);
        int px = (this.width - pw) / 2;
        return new PanelBounds(px, topMargin, pw, ph);
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float delta = graphics.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    //?}
        //? if >=26.4 {
        /*
        super.extractRenderState(graphics);
        */
        //?} else {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        //?}

        // Backdrop scrim for glass contrast
        graphics.fill(0, 0, this.width, this.height, 0x88040814);

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bg = 0xEE000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        PanelBounds pb = computePanelBounds();
        this.clickableRegions.clear();

        // Main Glass Panel
        GuiRenderUtils.drawDropShadow(graphics, pb.x, pb.y, pb.w, pb.h, 10, 10, 145);
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, pb.y, pb.w, pb.h, 10, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, pb.x, pb.y, pb.w, pb.h, 10, border);

        // Header Bar
        int headerH = 32;
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, pb.y, pb.w, headerH, 10, surface);
        graphics.fill(pb.x, pb.y + headerH - 1, pb.x + pb.w, pb.y + headerH, border);

        int onlineServers = 0;
        int totalServers = this.serverList != null ? this.serverList.size() : 0;
        if (this.serverList != null) {
            for (int i = 0; i < totalServers; i++) {
                if (isServerOnline(this.serverList.get(i))) {
                    onlineServers++;
                }
            }
        }
        GuiRenderUtils.drawText(graphics, this.font, "✦ Multiplayer", pb.x + 14, pb.y + 11, accent, true);
        String countText = onlineServers + "/" + totalServers + " online";
        int titleRight = pb.x + 14 + this.font.width("✦ Multiplayer") + 10;
        GuiRenderUtils.fillRoundedRect(graphics, titleRight, pb.y + 8, this.font.width(countText) + 12, 16, 4, 0x331E293B);
        GuiRenderUtils.drawText(graphics, this.font, countText, titleRight + 6, pb.y + 12, 0xFF94A3B8, false);

        // Header Right Buttons: [+ Folder], [⟳ Refresh], [Vanilla View]
        int btnY = pb.y + 7;
        int btnH = 18;
        int vanillaW = 78;
        int refreshW = 62;
        int folderW = 62;
        int bx = pb.x + pb.w - 12 - vanillaW;
        drawChipButton(graphics, "btn_vanilla", "Vanilla View", bx, btnY, vanillaW, btnH, bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        bx -= (refreshW + 6);
        drawChipButton(graphics, "btn_refresh", "⟳ Refresh", bx, btnY, refreshW, btnH, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        bx -= (folderW + 6);
        drawChipButton(graphics, "btn_add_folder", "+ Folder", bx, btnY, folderW, btnH, accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);

        // Search & Filter Row
        int searchRowY = pb.y + 38;
        int searchW = Math.max(140, Math.min(260, pb.w - 310));
        GuiRenderUtils.fillRoundedRect(graphics, pb.x + 12, searchRowY, searchW + 12, 20, 5, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, pb.x + 12, searchRowY, searchW + 12, 20, 5,
                this.searchBox != null && this.searchBox.isFocused() ? accent : border);
        if (this.searchBox != null) {
            this.searchBox.setX(pb.x + 18);
            this.searchBox.setY(searchRowY + 6);
            this.searchBox.setWidth(searchW);
            GuiCompat.extractWidget(this.searchBox, graphics, mouseX, mouseY, delta);
        }

        // Filter Chips
        int chipX = pb.x + 12 + searchW + 20;
        for (FilterMode mode : FilterMode.values()) {
            int cw = this.font.width(mode.label) + 14;
            if (chipX + cw > pb.x + pb.w - 12) break;
            boolean active = this.filterMode == mode;
            drawChipButton(graphics, "filter_" + mode.name(), mode.label, chipX, searchRowY + 1, cw, 18,
                    active ? accentDark : bgDark,
                    active ? accent : surfaceHover,
                    active ? accent : border,
                    active ? 0xFFFFFFFF : 0xFFCBD5E1,
                    mouseX, mouseY);
            chipX += cw + 5;
        }

        int listTop = searchRowY + 26;

        // Last Played Quick Rejoin Banner (shown when last played IP exists)
        String lastIp = ServerMetadataManager.getLastPlayedIp();
        ServerData lastServer = findServerByIp(lastIp);
        if (!lastIp.isBlank()) {
            int lpH = 24;
            int lpX = pb.x + 12;
            int lpW = pb.w - 24;
            GuiRenderUtils.fillRoundedRect(graphics, lpX, listTop, lpW, lpH, 5, surface);
            GuiRenderUtils.drawRoundedOutline(graphics, lpX, listTop, lpW, lpH, 5, (0x55 << 24) | (accent & 0x00FFFFFF));
            String displayLast = lastServer != null ? (lastServer.name + " (" + lastServer.ip + ")") : lastIp;
            String lpLabel = "⏱ Last Played: " + GuiRenderUtils.truncateWithEllipsis(this.font, displayLast, lpW - 140);
            GuiRenderUtils.drawText(graphics, this.font, lpLabel, lpX + 10, listTop + 8, 0xFFE2E8F0, false);

            int rW = 86;
            drawChipButton(graphics, "btn_quick_rejoin", "▶ Rejoin Now", lpX + lpW - rW - 6, listTop + 3, rW, 18,
                    accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);
            listTop += lpH + 6;
        }

        // Bottom Action Dock
        int dockH = 34;
        int dockY = pb.y + pb.h - dockH;
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, dockY, pb.w, dockH, 10, surface);
        graphics.fill(pb.x, dockY, pb.x + pb.w, dockY + 1, border);
        renderBottomDock(graphics, pb.x, dockY, pb.w, dockH, accent, accentDark, bgDark, surfaceHover, border, mouseX, mouseY);

        // Server List Viewport
        int listBottom = dockY - 6;
        int listH = Math.max(40, listBottom - listTop);
        int listX = pb.x + 12;
        int listW = pb.w - 24;

        rebuildRows();
        int contentHeight = computeTotalRowsHeight();
        this.maxScroll = Math.max(0.0, contentHeight - listH);
        this.scrollOffset = Math.clamp(this.scrollOffset, 0.0, this.maxScroll);

        graphics.enableScissor(listX, listTop, listX + listW, listBottom);
        String hoveredFriendTooltip = null;
        int ry = (int) Math.round(listTop - this.scrollOffset);

        for (BrowserRow row : this.renderedRows) {
            int rh = row.isFolderHeader() ? 24 : 46;
            if (ry + rh >= listTop && ry <= listBottom) {
                if (row.isFolderHeader()) {
                    renderFolderRow(graphics, row, listX, ry, listW - (this.maxScroll > 0 ? 8 : 0), accent, surface, surfaceHover, border, mouseX, mouseY);
                } else {
                    String friendTip = renderServerRow(graphics, row, listX, ry, listW - (this.maxScroll > 0 ? 8 : 0),
                            accent, accentDark, bgDark, surface, surfaceHover, border, mouseX, mouseY);
                    if (friendTip != null && this.modalMode == ModalMode.NONE) {
                        hoveredFriendTooltip = friendTip;
                    }
                }
            }
            ry += rh + 4;
        }

        if (this.renderedRows.isEmpty()) {
            String emptyMsg = (this.serverList == null || this.serverList.size() == 0)
                    ? "No servers added yet. Click '+ Add' or 'Direct Connect' below."
                    : "No servers match your current search or filter.";
            GuiRenderUtils.drawCenteredText(graphics, this.font, emptyMsg, listX + listW / 2, listTop + listH / 2 - 4, 0xFF94A3B8);
        }
        graphics.disableScissor();

        // Scrollbar
        if (this.maxScroll > 0.0) {
            int sbX = listX + listW - 4;
            graphics.fill(sbX, listTop, sbX + 3, listBottom, 0x22FFFFFF);
            int thumbH = Math.max(18, (int) Math.round((listH / (double) contentHeight) * listH));
            int thumbY = listTop + (int) Math.round((this.scrollOffset / this.maxScroll) * (listH - thumbH));
            GuiRenderUtils.fillRoundedRect(graphics, sbX, thumbY, 3, thumbH, 1, accent);
        }

        // Top-right Account Switcher
        this.accountSwitcher.render(graphics, mouseX, mouseY);

        // Tooltip for online friends on hovered server
        if (hoveredFriendTooltip != null) {
            int tw = this.font.width(hoveredFriendTooltip) + 14;
            int tx = Math.min(mouseX + 10, this.width - tw - 8);
            int ty = Math.max(8, mouseY - 22);
            GuiRenderUtils.fillRoundedRect(graphics, tx, ty, tw, 18, 4, 0xF00B1220);
            GuiRenderUtils.drawRoundedOutline(graphics, tx, ty, tw, 18, 4, FriendManager.getFriendColor());
            GuiRenderUtils.drawText(graphics, this.font, hoveredFriendTooltip, tx + 7, ty + 5, 0xFFF8FAFC, false);
        }

        // Inline Modal Overlay (if active)
        if (this.modalMode != ModalMode.NONE) {
            renderModal(graphics, pb, accent, accentDark, bg, bgDark, surface, surfaceHover, border, mouseX, mouseY, delta);
        }
    }

    private void renderFolderRow(
            GuiGraphicsExtractor graphics, BrowserRow row,
            int x, int y, int w, int accent, int surface, int surfaceHover, int border,
            int mouseX, int mouseY
    ) {
        ServerMetadataManager.FolderEntry folder = row.folder();
        boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + 24;
        boolean dropHighlight = this.draggingActive && hov;
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, 24, 5, hov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, 24, 5,
                dropHighlight ? accent : ((0x50 << 24) | (folder.colorRgb & 0x00FFFFFF)));

        String arrow = folder.collapsed ? "▶" : "▼";
        GuiRenderUtils.drawText(graphics, this.font, arrow + "  " + folder.name + "  (" + row.folderMemberCount() + ")",
                x + 10, y + 8, dropHighlight ? accent : 0xFFE2E8F0, true);

        if (hov) {
            int delW = 36;
            int renW = 48;
            int delX = x + w - delW - 6;
            int renX = delX - renW - 4;
            drawChipButton(graphics, "f_del_" + folder.id, "Del", delX, y + 4, delW, 16, 0x331E293B, 0x55EF4444, 0x44F87171, 0xFFFCA5A5, mouseX, mouseY);
            drawChipButton(graphics, "f_ren_" + folder.id, "Rename", renX, y + 4, renW, 16, 0x331E293B, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        }
    }

    private String renderServerRow(
            GuiGraphicsExtractor graphics, BrowserRow row,
            int x, int y, int w,
            int accent, int accentDark, int bgDark, int surface, int surfaceHover, int border,
            int mouseX, int mouseY
    ) {
        ServerData server = row.server();
        int rowX = row.indented() ? (x + 12) : x;
        int rowW = row.indented() ? (w - 12) : w;
        int rowH = 46;

        boolean isSelected = row.serverListIndex() == this.selectedServerIndex;
        boolean hov = mouseX >= rowX && mouseX <= rowX + rowW && mouseY >= y && mouseY <= y + rowH;
        boolean isDraggingTarget = this.draggingActive && hov && this.dragSourceServerIndex >= 0
                && this.dragSourceServerIndex != row.serverListIndex();

        int cardBg = isSelected ? ((0x28 << 24) | (accent & 0x00FFFFFF)) : (hov ? surfaceHover : surface);
        int cardBorder = isDraggingTarget ? 0xFFFACC15 : (isSelected ? accent : border);
        GuiRenderUtils.fillRoundedRect(graphics, rowX, y, rowW, rowH, 6, cardBg);
        GuiRenderUtils.drawRoundedOutline(graphics, rowX, y, rowW, rowH, 6, cardBorder);

        // Drag grip
        GuiRenderUtils.drawText(graphics, this.font, "⋮⋮", rowX + 6, y + 19, hov ? 0xFFCBD5E1 : 0xFF64748B, false);

        // Favicon (32x32)
        int iconX = rowX + 16;
        int iconY = y + 7;
        drawServerFavicon(graphics, server, iconX, iconY, 32, bgDark, border, accent);

        ServerMetadataManager.ServerMeta meta = ServerMetadataManager.getMeta(server.ip);
        boolean pinned = meta != null && meta.pinned;
        String note = meta != null && meta.note != null ? meta.note : "";
        String rejoinCmd = meta != null && meta.rejoinCommand != null ? meta.rejoinCommand : "";

        // Online friends scan from player sample
        List<String> onlineFriends = findOnlineFriends(server);

        // Right-side telemetry block (Ping + Sparkline + Player Count + Action Icons)
        int rightEdge = rowX + rowW - 8;
        drawChipButton(graphics, "srv_details_" + row.serverListIndex(), "✎", rightEdge - 18, y + 6, 18, 16,
                bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        drawChipButton(graphics, "srv_pin_" + row.serverListIndex(), pinned ? "★" : "☆", rightEdge - 39, y + 6, 18, 16,
                pinned ? 0x33FACC15 : bgDark, surfaceHover, pinned ? 0xFFFACC15 : border, pinned ? 0xFFFACC15 : 0xFF94A3B8, mouseX, mouseY);

        int pingAreaRight = rightEdge - 44;
        String statusStr;
        int statusColor;
        boolean hasValidPing = isServerOnline(server);
        if (server.state() == ServerData.State.PINGING) {
            statusStr = "Pinging...";
            statusColor = 0xFF94A3B8;
        } else if (hasValidPing) {
            long pingVal = Math.max(0L, server.ping);
            statusStr = pingVal + "ms";
            statusColor = pingVal <= 60 ? 0xFF4ADE80 : (pingVal <= 130 ? 0xFFFACC15 : 0xFFF87171);
        } else if (server.state() == ServerData.State.INCOMPATIBLE) {
            statusStr = server.version != null ? server.version.getString() : "Incompatible";
            statusColor = 0xFFFB923C;
        } else {
            statusStr = "Offline";
            statusColor = 0xFFF87171;
        }
        int statusW = this.font.width(statusStr);
        GuiRenderUtils.drawText(graphics, this.font, statusStr, pingAreaRight - statusW, y + 9, statusColor, false);

        String playersText = "";
        if (hasValidPing && server.players != null) {
            playersText = server.players.online() + "/" + server.players.max();
        }
        if (!playersText.isEmpty()) {
            int pw = this.font.width(playersText);
            GuiRenderUtils.drawText(graphics, this.font, playersText, pingAreaRight - pw, y + 21, 0xFFCBD5E1, false);
        }

        // Mini sparkline from persisted recentPings
        if (meta != null && meta.recentPings != null && !meta.recentPings.isEmpty()) {
            drawMiniPingSparkline(graphics, pingAreaRight - 44, y + 32, 44, 9, meta.recentPings);
        }

        // Main text columns
        int textX = iconX + 38;
        int maxTextW = Math.max(90, pingAreaRight - textX - 52);

        String nameLine = (server.name != null && !server.name.isBlank()) ? server.name : server.ip;
        GuiRenderUtils.drawText(graphics, this.font, GuiRenderUtils.truncateWithEllipsis(this.font, nameLine, maxTextW),
                textX, y + 7, 0xFFF8FAFC, true);

        int afterNameX = textX + Math.min(maxTextW, this.font.width(nameLine)) + 6;
        if (!onlineFriends.isEmpty()) {
            String fText = "♥ " + onlineFriends.size();
            int fw = this.font.width(fText) + 8;
            if (afterNameX + fw < pingAreaRight - 48) {
                int fRgb = FriendManager.getFriendRgb();
                GuiRenderUtils.fillRoundedRect(graphics, afterNameX, y + 5, fw, 12, 3, (0x33 << 24) | fRgb);
                GuiRenderUtils.drawText(graphics, this.font, fText, afterNameX + 4, y + 7, 0xFF000000 | fRgb, false);
                afterNameX += fw + 4;
            }
        }
        if (!rejoinCmd.isBlank() && afterNameX + 36 < pingAreaRight - 48) {
            GuiRenderUtils.fillRoundedRect(graphics, afterNameX, y + 5, 34, 12, 3, 0x3338BDF8);
            GuiRenderUtils.drawText(graphics, this.font, "CMD", afterNameX + 6, y + 7, 0xFF38BDF8, false);
            afterNameX += 38;
        }
        if (server.state() == ServerData.State.INCOMPATIBLE
                && server.version != null
                && !server.version.getString().isBlank()) {
            String verTag = GuiRenderUtils.truncateWithEllipsis(this.font, server.version.getString().trim(), 68);
            int vw = this.font.width(verTag) + 8;
            if (afterNameX + vw < pingAreaRight - 48) {
                GuiRenderUtils.fillRoundedRect(graphics, afterNameX, y + 5, vw, 12, 3, 0x33FB923C);
                GuiRenderUtils.drawText(graphics, this.font, verTag, afterNameX + 4, y + 7, 0xFFFB923C, false);
            }
        }

        // Line 2: MOTD or status
        Component motdComp = server.motd != null ? server.motd : Component.empty();
        String motdPlain = motdComp.getString().replace('\n', ' ').replaceAll("\\s+", " ").trim();
        if (motdPlain.isEmpty()) {
            motdPlain = server.ip;
        }
        GuiRenderUtils.drawText(graphics, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, motdPlain, maxTextW),
                textX, y + 19, 0xFF94A3B8, false);

        // Line 3: IP + optional Note
        String subLine = server.ip + (!note.isBlank() ? ("  •  📝 " + note) : "");
        GuiRenderUtils.drawText(graphics, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, subLine, maxTextW + 20),
                textX, y + 31, !note.isBlank() ? 0xFF7DD3FC : 0xFF64748B, false);

        if (hov && !onlineFriends.isEmpty()) {
            return "Online friends: " + String.join(", ", onlineFriends);
        }
        return null;
    }

    private void drawServerFavicon(
            GuiGraphicsExtractor graphics, ServerData server,
            int x, int y, int size, int bgDark, int border, int accent
    ) {
        String key = ServerMetadataManager.normalizeIp(server.ip);
        if (key.isEmpty()) {
            key = "srv_" + server.name;
        }
        byte[] iconBytes = server.getIconBytes();
        FaviconTextureCompat entry = this.faviconCache.get(key);
        if (entry == null) {
            Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
            entry = new FaviconTextureCompat(net.minecraft.client.gui.screens.FaviconTexture.forServer(client.getTextureManager(), key));
            this.faviconCache.put(key, entry);
        }
        if (iconBytes != null && !Arrays.equals(iconBytes, entry.lastBytes)) {
            try {
                NativeImage img = NativeImage.read(iconBytes);
                entry.texture.upload(img);
                entry.lastBytes = iconBytes;
                entry.hasImage = true;
            } catch (Throwable ignored) {
                entry.texture.clear();
                entry.hasImage = false;
            }
        }
        if (entry.hasImage) {
            graphics.blit(entry.texture.textureLocation(), x, y, x + size, y + size, 0.0F, 1.0F, 0.0F, 1.0F);
            GuiRenderUtils.drawRoundedOutline(graphics, x, y, size, size, 3, border);
        } else {
            GuiRenderUtils.fillRoundedRect(graphics, x, y, size, size, 5, bgDark);
            GuiRenderUtils.drawRoundedOutline(graphics, x, y, size, size, 5, border);
            String initial = (server.name != null && !server.name.isBlank())
                    ? server.name.substring(0, 1).toUpperCase(Locale.ROOT)
                    : "✦";
            GuiRenderUtils.drawCenteredText(graphics, this.font, initial, x + size / 2, y + size / 2 - 4, accent);
        }
    }

    private void drawMiniPingSparkline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, List<Integer> samples) {
        graphics.fill(x, y, x + w, y + h, 0x330B1220);
        int n = Math.min(samples.size(), 12);
        if (n <= 0) return;
        int start = samples.size() - n;
        int max = 100;
        for (int i = start; i < samples.size(); i++) {
            max = Math.max(max, samples.get(i));
        }
        int step = Math.max(3, w / n);
        int bw = Math.max(2, step - 1);
        for (int i = 0; i < n; i++) {
            int val = Math.max(1, samples.get(start + i));
            int bh = Math.max(1, Math.round((val / (float) max) * (h - 2)));
            int bx = x + i * step;
            if (bx + bw > x + w) break;
            int col = val <= 60 ? 0xFF4ADE80 : (val <= 130 ? 0xFFFACC15 : 0xFFF87171);
            graphics.fill(bx, y + h - 1 - bh, bx + bw, y + h - 1, col);
        }
    }

    private void renderBottomDock(
            GuiGraphicsExtractor graphics, int x, int y, int w, int h,
            int accent, int accentDark, int bgDark, int surfaceHover, int border,
            int mouseX, int mouseY
    ) {
        boolean hasSelection = this.selectedServer != null;
        int by = y + 8;
        int bh = 18;
        int cx = x + 12;

        drawChipButton(graphics, "dock_join", "▶ Join Server", cx, by, 86, bh,
                hasSelection ? accentDark : bgDark, hasSelection ? accent : bgDark,
                hasSelection ? accent : border, hasSelection ? 0xFFFFFFFF : 0xFF64748B, mouseX, mouseY);
        cx += 92;
        drawChipButton(graphics, "dock_direct", "Direct Connect", cx, by, 86, bh, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        cx += 92;
        drawChipButton(graphics, "dock_add", "+ Add Server", cx, by, 78, bh, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        cx += 84;
        drawChipButton(graphics, "dock_edit", "Edit", cx, by, 44, bh, bgDark, hasSelection ? surfaceHover : bgDark, border,
                hasSelection ? 0xFFE2E8F0 : 0xFF64748B, mouseX, mouseY);
        cx += 50;
        drawChipButton(graphics, "dock_details", "✎ Details", cx, by, 62, bh, bgDark, hasSelection ? surfaceHover : bgDark, border,
                hasSelection ? 0xFF7DD3FC : 0xFF64748B, mouseX, mouseY);
        cx += 68;
        drawChipButton(graphics, "dock_delete", "Delete", cx, by, 52, bh, bgDark, hasSelection ? 0x44EF4444 : bgDark,
                hasSelection ? 0x66F87171 : border, hasSelection ? 0xFFFCA5A5 : 0xFF64748B, mouseX, mouseY);

        drawChipButton(graphics, "dock_back", "Back", x + w - 68, by, 56, bh, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
    }

    private void renderModal(
            GuiGraphicsExtractor graphics, PanelBounds pb,
            int accent, int accentDark, int bg, int bgDark, int surface, int surfaceHover, int border,
            int mouseX, int mouseY, float delta
    ) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int mw = 320;
        int mh = this.modalMode == ModalMode.SERVER_DETAILS ? 186 : 112;
        int mx = pb.x + (pb.w - mw) / 2;
        int my = pb.y + (pb.h - mh) / 2;

        GuiRenderUtils.drawDropShadow(graphics, mx, my, mw, mh, 8, 8, 160);
        GuiRenderUtils.fillRoundedRect(graphics, mx, my, mw, mh, 8, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, mx, my, mw, mh, 8, accent);

        String title = switch (this.modalMode) {
            case CREATE_FOLDER -> "Create Server Folder";
            case RENAME_FOLDER -> "Rename Folder";
            case SERVER_DETAILS -> "Server Details (" + this.modalServerIp + ")";
            default -> "";
        };
        GuiRenderUtils.drawText(graphics, this.font, title, mx + 14, my + 12, accent, true);

        String label1 = this.modalMode == ModalMode.SERVER_DETAILS ? "Custom Note:" : "Folder Name:";
        GuiRenderUtils.drawText(graphics, this.font, label1, mx + 14, my + 29, 0xFFCBD5E1, false);
        GuiRenderUtils.fillRoundedRect(graphics, mx + 14, my + 39, mw - 28, 20, 4, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, mx + 14, my + 39, mw - 28, 20, 4,
                this.modalInputPrimary != null && this.modalInputPrimary.isFocused() ? accent : border);
        if (this.modalInputPrimary != null) {
            this.modalInputPrimary.setX(mx + 18);
            this.modalInputPrimary.setY(my + 45);
            this.modalInputPrimary.setWidth(mw - 36);
            GuiCompat.extractWidget(this.modalInputPrimary, graphics, mouseX, mouseY, delta);
        }

        if (this.modalMode == ModalMode.SERVER_DETAILS) {
            GuiRenderUtils.drawText(graphics, this.font, "Auto-Reconnect Rejoin Command (optional):", mx + 14, my + 69, 0xFFCBD5E1, false);
            GuiRenderUtils.fillRoundedRect(graphics, mx + 14, my + 79, mw - 28, 20, 4, bgDark);
            GuiRenderUtils.drawRoundedOutline(graphics, mx + 14, my + 79, mw - 28, 20, 4,
                    this.modalInputSecondary != null && this.modalInputSecondary.isFocused() ? accent : border);
            if (this.modalInputSecondary != null) {
                this.modalInputSecondary.setX(mx + 18);
                this.modalInputSecondary.setY(my + 85);
                this.modalInputSecondary.setWidth(mw - 36);
                GuiCompat.extractWidget(this.modalInputSecondary, graphics, mouseX, mouseY, delta);
            }

            GuiRenderUtils.drawText(graphics, this.font, "Folder:", mx + 14, my + 109, 0xFFCBD5E1, false);
            int fx = mx + 14;
            int fy = my + 121;
            boolean noneSel = this.modalSelectedFolderId == null || this.modalSelectedFolderId.isEmpty();
            drawChipButton(graphics, "modal_folder_none", "Ungrouped", fx, fy, 64, 18,
                    noneSel ? accentDark : bgDark, noneSel ? accent : surfaceHover, noneSel ? accent : border,
                    noneSel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
            fx += 68;
            for (ServerMetadataManager.FolderEntry f : ServerMetadataManager.getFolders()) {
                int fw = Math.min(82, this.font.width(f.name) + 14);
                if (fx + fw > mx + mw - 14) break;
                boolean sel = f.id.equals(this.modalSelectedFolderId);
                drawChipButton(graphics, "modal_folder_" + f.id,
                        GuiRenderUtils.truncateWithEllipsis(this.font, f.name, fw - 10),
                        fx, fy, fw, 18,
                        sel ? accentDark : bgDark, sel ? accent : surfaceHover, sel ? accent : border,
                        sel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
                fx += fw + 4;
            }
        }

        int btnY = my + mh - 28;
        drawChipButton(graphics, "modal_cancel", "Cancel", mx + mw - 144, btnY, 62, 18, bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);
        drawChipButton(graphics, "modal_save", "Save", mx + mw - 76, btnY, 62, 18, accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);
    }

    private void drawChipButton(
            GuiGraphicsExtractor graphics, String id, String label,
            int x, int y, int w, int h,
            int fill, int hoverFill, int border, int textCol,
            int mouseX, int mouseY
    ) {
        boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, h, 4, hov ? hoverFill : fill);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, h, 4, border);
        GuiRenderUtils.drawCenteredText(graphics, this.font, label, x + w / 2, y + (h - this.font.lineHeight) / 2 + 1, textCol);
        this.clickableRegions.add(new ButtonRect(id, x, y, w, h));
    }

    private void rebuildRows() {
        this.renderedRows.clear();
        if (this.serverList == null) {
            return;
        }
        String query = this.searchBox != null ? this.searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        this.lastSearchQuery = query;

        List<ServerMetadataManager.FolderEntry> folders = ServerMetadataManager.getFolders();
        Map<String, List<Integer>> folderMembers = new HashMap<>();
        for (ServerMetadataManager.FolderEntry f : folders) {
            folderMembers.put(f.id, new ArrayList<>());
        }
        List<Integer> ungrouped = new ArrayList<>();

        for (int i = 0; i < this.serverList.size(); i++) {
            ServerData data = this.serverList.get(i);
            if (!matchesSearchAndFilter(data, query)) {
                continue;
            }
            ServerMetadataManager.ServerMeta meta = ServerMetadataManager.getMeta(data.ip);
            String fid = meta != null ? meta.folderId : "";
            if (!fid.isEmpty() && folderMembers.containsKey(fid)) {
                folderMembers.get(fid).add(i);
            } else {
                ungrouped.add(i);
            }
        }

        for (ServerMetadataManager.FolderEntry folder : folders) {
            List<Integer> members = folderMembers.get(folder.id);
            if (members.isEmpty() && (!query.isEmpty() || this.filterMode != FilterMode.ALL)) {
                continue;
            }
            this.renderedRows.add(new BrowserRow(true, folder, null, -1, false, members.size()));
            if (!folder.collapsed || !query.isEmpty() || this.filterMode != FilterMode.ALL) {
                for (int idx : members) {
                    this.renderedRows.add(new BrowserRow(false, folder, this.serverList.get(idx), idx, true, 0));
                }
            }
        }

        // Pinned servers first within ungrouped when not dragging
        for (int idx : ungrouped) {
            ServerData data = this.serverList.get(idx);
            if (ServerMetadataManager.isPinned(data.ip)) {
                this.renderedRows.add(new BrowserRow(false, null, data, idx, false, 0));
            }
        }
        for (int idx : ungrouped) {
            ServerData data = this.serverList.get(idx);
            if (!ServerMetadataManager.isPinned(data.ip)) {
                this.renderedRows.add(new BrowserRow(false, null, data, idx, false, 0));
            }
        }
    }

    private boolean matchesSearchAndFilter(ServerData data, String query) {
        ServerMetadataManager.ServerMeta meta = ServerMetadataManager.getMeta(data.ip);
        if (this.filterMode == FilterMode.PINNED && (meta == null || !meta.pinned)) {
            return false;
        }
        if (this.filterMode == FilterMode.ONLINE && !isServerOnline(data)) {
            return false;
        }
        if (this.filterMode == FilterMode.FRIENDS && findOnlineFriends(data).isEmpty()) {
            return false;
        }
        if (query.isEmpty()) {
            return true;
        }
        if (data.name != null && data.name.toLowerCase(Locale.ROOT).contains(query)) return true;
        if (data.ip != null && data.ip.toLowerCase(Locale.ROOT).contains(query)) return true;
        if (data.motd != null && data.motd.getString().toLowerCase(Locale.ROOT).contains(query)) return true;
        return meta != null && meta.note != null && meta.note.toLowerCase(Locale.ROOT).contains(query);
    }

    private List<String> findOnlineFriends(ServerData data) {
        if (data == null || data.players == null || data.players.sample() == null || data.players.sample().isEmpty()) {
            return List.of();
        }
        List<String> found = new ArrayList<>();
        for (NameAndId sample : data.players.sample()) {
            String name = sample.name();
            if (name != null && FriendManager.isFriend(name)) {
                found.add(name);
            }
        }
        return found;
    }

    private int computeTotalRowsHeight() {
        int h = 0;
        for (BrowserRow row : this.renderedRows) {
            h += (row.isFolderHeader() ? 24 : 46) + 4;
        }
        return Math.max(0, h - 4);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (this.accountSwitcher.mouseClicked(this, event)) {
            return true;
        }

        double mx = event.x();
        double my = event.y();

        if (this.modalMode != ModalMode.NONE) {
            return handleModalClick(event, mx, my);
        }

        // Check button regions in reverse (topmost first)
        for (int i = this.clickableRegions.size() - 1; i >= 0; i--) {
            ButtonRect btn = this.clickableRegions.get(i);
            if (btn.contains(mx, my)) {
                if (handleButtonClick(btn.id())) {
                    playClick();
                    return true;
                }
            }
        }

        // Row click / double-click / drag start
        PanelBounds pb = computePanelBounds();
        int listTop = getListTopY(pb);
        int listBottom = pb.y + pb.h - 40;
        if (mx >= pb.x + 12 && mx <= pb.x + pb.w - 12 && my >= listTop && my <= listBottom) {
            BrowserRow hit = findRowAtY(my, listTop);
            if (hit != null) {
                if (hit.isFolderHeader()) {
                    ServerMetadataManager.toggleFolderCollapsed(hit.folder().id);
                    playClick();
                    return true;
                } else {
                    int idx = hit.serverListIndex();
                    long now = System.currentTimeMillis();
                    boolean isDouble = (idx == this.lastClickedIndex) && (now - this.lastClickMs <= 350L);
                    this.selectedServer = hit.server();
                    this.selectedServerIndex = idx;
                    this.lastClickedIndex = idx;
                    this.lastClickMs = now;
                    this.dragSourceServerIndex = idx;
                    this.dragStartY = my;
                    this.draggingActive = false;
                    if (isDouble) {
                        joinServer(hit.server());
                    }
                    return true;
                }
            }
        }

        if (this.searchBox != null) {
            this.searchBox.setFocused(this.searchBox.isMouseOver(mx, my));
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dx, double dy) {
        if (this.modalMode == ModalMode.NONE && this.dragSourceServerIndex >= 0 && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (Math.abs(event.y() - this.dragStartY) > 6.0) {
                this.draggingActive = true;
            }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        if (this.draggingActive && this.dragSourceServerIndex >= 0 && this.serverList != null) {
            PanelBounds pb = computePanelBounds();
            int listTop = getListTopY(pb);
            BrowserRow target = findRowAtY(event.y(), listTop);
            if (target != null) {
                if (target.isFolderHeader()) {
                    ServerData src = this.serverList.get(this.dragSourceServerIndex);
                    ServerMetadataManager.setServerFolder(src.ip, target.folder().id);
                    playClick();
                } else if (target.serverListIndex() != this.dragSourceServerIndex) {
                    int from = this.dragSourceServerIndex;
                    int to = target.serverListIndex();
                    if (from >= 0 && from < this.serverList.size() && to >= 0 && to < this.serverList.size()) {
                        if (from < to) {
                            for (int i = from; i < to; i++) {
                                this.serverList.swap(i, i + 1);
                            }
                        } else {
                            for (int i = from; i > to; i--) {
                                this.serverList.swap(i, i - 1);
                            }
                        }
                        this.serverList.save();
                        this.selectedServerIndex = to;
                        this.selectedServer = this.serverList.get(to);
                        playClick();
                    }
                }
            }
        }
        this.draggingActive = false;
        this.dragSourceServerIndex = -1;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.modalMode == ModalMode.NONE) {
            this.scrollOffset = Math.clamp(this.scrollOffset - verticalAmount * 28.0, 0.0, this.maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (this.modalMode != ModalMode.NONE) {
            if (key == InputConstants.KEY_ESCAPE) {
                closeModal();
                return true;
            }
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                saveModal();
                return true;
            }
            return super.keyPressed(event);
        }

        if (key == InputConstants.KEY_F5) {
            pingAllServers();
            playClick();
            return true;
        }
        if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)
                && (this.searchBox == null || !this.searchBox.isFocused())
                && this.selectedServer != null) {
            joinServer(this.selectedServer);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        return super.charTyped(event);
    }

    private boolean handleButtonClick(String id) {
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (id.equals("btn_vanilla")) {
            openVanillaMultiplayer(this.lastScreen);
            return true;
        }
        if (id.equals("btn_refresh")) {
            pingAllServers();
            return true;
        }
        if (id.equals("btn_add_folder")) {
            openFolderModal(ModalMode.CREATE_FOLDER, "", "");
            return true;
        }
        if (id.equals("btn_quick_rejoin")) {
            String lastIp = ServerMetadataManager.getLastPlayedIp();
            if (!lastIp.isBlank()) {
                ServerData sd = findServerByIp(lastIp);
                if (sd == null) {
                    sd = new ServerData(lastIp, lastIp, ServerData.Type.OTHER);
                }
                joinServer(sd);
            }
            return true;
        }
        if (id.startsWith("filter_")) {
            String name = id.substring("filter_".length());
            this.filterMode = FilterMode.valueOf(name);
            this.scrollOffset = 0.0;
            return true;
        }
        if (id.startsWith("f_ren_")) {
            String fid = id.substring("f_ren_".length());
            ServerMetadataManager.FolderEntry folder = ServerMetadataManager.getFolder(fid);
            if (folder != null) {
                openFolderModal(ModalMode.RENAME_FOLDER, fid, folder.name);
            }
            return true;
        }
        if (id.startsWith("f_del_")) {
            String fid = id.substring("f_del_".length());
            ServerMetadataManager.deleteFolder(fid);
            return true;
        }
        if (id.startsWith("srv_pin_") && this.serverList != null) {
            int idx = Integer.parseInt(id.substring("srv_pin_".length()));
            if (idx >= 0 && idx < this.serverList.size()) {
                ServerMetadataManager.togglePinned(this.serverList.get(idx).ip);
            }
            return true;
        }
        if (id.startsWith("srv_details_") && this.serverList != null) {
            int idx = Integer.parseInt(id.substring("srv_details_".length()));
            if (idx >= 0 && idx < this.serverList.size()) {
                this.selectedServerIndex = idx;
                this.selectedServer = this.serverList.get(idx);
                openDetailsModal(this.selectedServer);
            }
            return true;
        }
        if (id.equals("dock_join") && this.selectedServer != null) {
            joinServer(this.selectedServer);
            return true;
        }
        if (id.equals("dock_direct")) {
            ServerData directData = new ServerData("Direct Connection", "", ServerData.Type.OTHER);
            client.gui.setScreen(new DirectJoinServerScreen(this, accepted -> {
                if (accepted && !directData.ip.isBlank()) {
                    joinServer(directData);
                } else {
                    client.gui.setScreen(this);
                }
            }, directData));
            return true;
        }
        if (id.equals("dock_add")) {
            ServerData newServer = new ServerData("Minecraft Server", "", ServerData.Type.OTHER);
            client.gui.setScreen(new ManageServerScreen(this, Component.translatable("addServer.title"), accepted -> {
                if (accepted && this.serverList != null && !newServer.ip.isBlank()) {
                    this.serverList.add(newServer, false);
                    this.serverList.save();
                    this.selectedServer = newServer;
                    this.selectedServerIndex = this.serverList.size() - 1;
                    pingAllServers();
                }
                client.gui.setScreen(this);
            }, newServer));
            return true;
        }
        if (id.equals("dock_edit") && this.selectedServer != null) {
            ServerData target = this.selectedServer;
            ServerData editing = new ServerData(target.name, target.ip, target.type());
            editing.setResourcePackStatus(target.getResourcePackStatus());
            client.gui.setScreen(new ManageServerScreen(this, Component.translatable("addServer.title"), accepted -> {
                if (accepted && this.serverList != null && !editing.ip.isBlank()) {
                    target.name = editing.name;
                    target.ip = editing.ip;
                    target.setResourcePackStatus(editing.getResourcePackStatus());
                    this.serverList.save();
                    pingAllServers();
                }
                client.gui.setScreen(this);
            }, editing));
            return true;
        }
        if (id.equals("dock_details") && this.selectedServer != null) {
            openDetailsModal(this.selectedServer);
            return true;
        }
        if (id.equals("dock_delete") && this.selectedServer != null) {
            ServerData toRemove = this.selectedServer;
            client.gui.setScreen(new ConfirmScreen(confirmed -> {
                if (confirmed && this.serverList != null) {
                    this.serverList.remove(toRemove);
                    this.serverList.save();
                    this.selectedServer = null;
                    this.selectedServerIndex = -1;
                }
                client.gui.setScreen(this);
            }, Component.literal("Delete Server"),
                    Component.literal("Remove '" + toRemove.name + "' from your server list?"),
                    Component.literal("Delete"), Component.literal("Cancel")));
            return true;
        }
        if (id.equals("dock_back")) {
            onClose();
            return true;
        }
        return false;
    }

    private boolean handleModalClick(MouseButtonEvent event, double mx, double my) {
        for (int i = this.clickableRegions.size() - 1; i >= 0; i--) {
            ButtonRect btn = this.clickableRegions.get(i);
            if (btn.contains(mx, my)) {
                String id = btn.id();
                if (id.equals("modal_cancel")) {
                    closeModal();
                    playClick();
                    return true;
                }
                if (id.equals("modal_save")) {
                    saveModal();
                    playClick();
                    return true;
                }
                if (id.equals("modal_folder_none")) {
                    this.modalSelectedFolderId = "";
                    playClick();
                    return true;
                }
                if (id.startsWith("modal_folder_")) {
                    this.modalSelectedFolderId = id.substring("modal_folder_".length());
                    playClick();
                    return true;
                }
            }
        }
        if (this.modalInputPrimary != null && this.modalInputPrimary.isMouseOver(mx, my)) {
            this.modalInputPrimary.setFocused(true);
            if (this.modalInputSecondary != null) this.modalInputSecondary.setFocused(false);
            this.setFocused(this.modalInputPrimary);
            return this.modalInputPrimary.mouseClicked(event, false);
        }
        if (this.modalInputSecondary != null && this.modalInputSecondary.isMouseOver(mx, my)) {
            this.modalInputSecondary.setFocused(true);
            if (this.modalInputPrimary != null) this.modalInputPrimary.setFocused(false);
            this.setFocused(this.modalInputSecondary);
            return this.modalInputSecondary.mouseClicked(event, false);
        }
        return true;
    }

    private void openFolderModal(ModalMode mode, String folderId, String initialName) {
        this.modalMode = mode;
        this.modalTargetFolderId = folderId;
        initModalWidgets();
        if (this.modalInputPrimary != null) {
            this.modalInputPrimary.setValue(initialName != null ? initialName : "");
            this.modalInputPrimary.setFocused(true);
            this.setFocused(this.modalInputPrimary);
        }
    }

    private void openDetailsModal(ServerData server) {
        this.modalMode = ModalMode.SERVER_DETAILS;
        this.modalServerIp = server.ip;
        ServerMetadataManager.ServerMeta meta = ServerMetadataManager.getOrCreateMeta(server.ip);
        this.modalSelectedFolderId = meta.folderId != null ? meta.folderId : "";
        initModalWidgets();
        if (this.modalInputPrimary != null) {
            this.modalInputPrimary.setValue(meta.note != null ? meta.note : "");
            this.modalInputPrimary.setFocused(true);
            this.setFocused(this.modalInputPrimary);
        }
        if (this.modalInputSecondary != null) {
            this.modalInputSecondary.setValue(meta.rejoinCommand != null ? meta.rejoinCommand : "");
        }
    }

    private void closeModal() {
        this.modalMode = ModalMode.NONE;
        if (this.modalInputPrimary != null) {
            removeWidget(this.modalInputPrimary);
            this.modalInputPrimary = null;
        }
        if (this.modalInputSecondary != null) {
            removeWidget(this.modalInputSecondary);
            this.modalInputSecondary = null;
        }
    }

    private void saveModal() {
        String val1 = this.modalInputPrimary != null ? this.modalInputPrimary.getValue().trim() : "";
        if (this.modalMode == ModalMode.CREATE_FOLDER && !val1.isEmpty()) {
            int accent = StarClient.getInstance().getClientSettings().getMenuAccentColor();
            ServerMetadataManager.createFolder(val1, accent);
        } else if (this.modalMode == ModalMode.RENAME_FOLDER && !val1.isEmpty()) {
            ServerMetadataManager.renameFolder(this.modalTargetFolderId, val1);
        } else if (this.modalMode == ModalMode.SERVER_DETAILS && !this.modalServerIp.isBlank()) {
            ServerMetadataManager.setServerNote(this.modalServerIp, val1);
            ServerMetadataManager.setServerFolder(this.modalServerIp, this.modalSelectedFolderId);
            String val2 = this.modalInputSecondary != null ? this.modalInputSecondary.getValue().trim() : "";
            ServerMetadataManager.setRejoinCommand(this.modalServerIp, val2);
        }
        closeModal();
    }

    private void joinServer(ServerData data) {
        if (data == null || data.ip == null || data.ip.isBlank()) {
            return;
        }
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        ConnectScreen.startConnecting(this, client, ServerAddress.parseString(data.ip), data, false, null);
    }

    private ServerData findServerByIp(String ip) {
        if (this.serverList == null || ip == null || ip.isBlank()) {
            return null;
        }
        String norm = ServerMetadataManager.normalizeIp(ip);
        for (int i = 0; i < this.serverList.size(); i++) {
            ServerData sd = this.serverList.get(i);
            if (ServerMetadataManager.normalizeIp(sd.ip).equals(norm)) {
                return sd;
            }
        }
        return null;
    }

    private int getListTopY(PanelBounds pb) {
        int top = pb.y + 38 + 26;
        if (!ServerMetadataManager.getLastPlayedIp().isBlank()) {
            top += 30;
        }
        return top;
    }

    private BrowserRow findRowAtY(double mouseY, int listTop) {
        int ry = (int) Math.round(listTop - this.scrollOffset);
        for (BrowserRow row : this.renderedRows) {
            int rh = row.isFolderHeader() ? 24 : 46;
            if (mouseY >= ry && mouseY <= ry + rh) {
                return row;
            }
            ry += rh + 4;
        }
        return null;
    }

    private void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private record PanelBounds(int x, int y, int w, int h) {}

    private static final class FaviconTextureCompat {
        final net.minecraft.client.gui.screens.FaviconTexture texture;
        byte[] lastBytes;
        boolean hasImage;

        FaviconTextureCompat(net.minecraft.client.gui.screens.FaviconTexture texture) {
            this.texture = texture;
        }

        void close() {
            this.texture.close();
        }
    }
}
