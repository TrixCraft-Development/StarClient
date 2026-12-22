package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.friend.FriendManager;
import net.starclient.social.StarSocialClient;
import net.starclient.social.WorldHostRelayManager;
import net.starclient.util.InputCompat;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Glassmorphic 3-tab Social & Co-op Hub:
 * <ol>
 *   <li>Friends & Live Presence (with 1-click Join Friend / Hosted World)</li>
 *   <li>Cross-Server Direct Messages</li>
 *   <li>1-Click Singleplayer World Hosting & Invite Code Relay + Waypoint Sharing</li>
 * </ol>
 */
public class SocialHubScreen extends Screen {
    private enum Tab {
        FRIENDS("👥 Friends"),
        DMS("💬 Messages"),
        HOST("🌍 Host World");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private enum FocusField {
        NONE,
        ADD_FRIEND,
        DM_INPUT,
        JOIN_CODE
    }

    private final Screen parent;
    private Tab activeTab = Tab.FRIENDS;
    private FocusField focus = FocusField.NONE;
    private String addFriendBuf = "";
    private String dmInputBuf = "";
    private String joinCodeBuf = "";
    private String selectedDmFriend = null;
    private boolean hostFriendsOnly = true;
    private String statusMsg = "";
    private int statusColor = 0xFF34D399;
    private long statusAtMs = 0L;

    public SocialHubScreen(Screen parent) {
        super(Component.literal("Star Social Hub"));
        this.parent = parent;
        List<String> friends = FriendManager.getFriends();
        if (!friends.isEmpty()) {
            this.selectedDmFriend = friends.getFirst();
        }
    }

    private void setStatus(String msg, int color) {
        this.statusMsg = msg;
        this.statusColor = color;
        this.statusAtMs = System.currentTimeMillis();
    }

    private int[] bounds() {
        int pw = Math.min(700, this.width - 36);
        int ph = Math.min(420, this.height - 32);
        return new int[]{(this.width - pw) / 2, (this.height - ph) / 2, pw, ph};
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
        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bgMain = cs.getMenuBackgroundColor();
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        extractor.fill(0, 0, this.width, this.height, 0xA8020617);

        int[] b = bounds();
        int sx = b[0], sy = b[1], pw = b[2], ph = b[3];

        GuiRenderUtils.drawDropShadow(extractor, sx, sy, pw, ph, 10, 8, 125);
        GuiRenderUtils.fillRoundedRect(extractor, sx, sy, pw, ph, 10, bgMain);
        GuiRenderUtils.drawRoundedOutline(extractor, sx, sy, pw, ph, 10, border);

        // Header
        GuiRenderUtils.fillRoundedRect(extractor, sx, sy, pw, 42, 10, bgDark);
        extractor.fill(sx, sy + 41, sx + pw, sy + 42, border);

        int btnY = sy + 10;
        boolean backHov = isHovered(mouseX, mouseY, sx + 10, btnY, 54, 22);
        GuiRenderUtils.fillRoundedRect(extractor, sx + 10, btnY, 54, 22, 5, backHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, sx + 10, btnY, 54, 22, 5, backHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "← Back", sx + 37, btnY + 7, 0xFFF8FAFC);

        boolean connected = StarSocialClient.getInstance().isConnected();
        GuiRenderUtils.drawText(extractor, this.font, "Star Social & Co-op Hub", sx + 74, sy + 11, 0xFFF8FAFC, true);
        GuiRenderUtils.drawText(extractor, this.font,
                connected ? "● Live Hub Connected" : "○ Offline (waiting for backend)",
                sx + 74, sy + 24, connected ? 0xFF34D399 : 0xFFF59E0B);

        // Tabs right side of header
        int tx = sx + pw - 10;
        Tab[] tabs = Tab.values();
        for (int i = tabs.length - 1; i >= 0; i--) {
            Tab tab = tabs[i];
            int unread = tab == Tab.DMS ? StarSocialClient.getInstance().getTotalUnreadCount() : 0;
            String label = unread > 0 ? (tab.label + " (" + unread + ")") : tab.label;
            int tw = GuiRenderUtils.textWidth(this.font, label) + 14;
            tx -= tw;
            boolean sel = (tab == activeTab);
            boolean hov = isHovered(mouseX, mouseY, tx, btnY, tw, 22);
            GuiRenderUtils.fillRoundedRect(extractor, tx, btnY, tw, 22, 5,
                    sel ? GuiRenderUtils.withAlpha(accent, 48) : (hov ? surfaceHover : surface));
            GuiRenderUtils.drawRoundedOutline(extractor, tx, btnY, tw, 22, 5, sel ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, label, tx + tw / 2, btnY + 7,
                    sel ? 0xFFFFFFFF : 0xFFCBD5E1);
            tx -= 5;
        }

        int bodyX = sx + 12;
        int bodyY = sy + 50;
        int bodyW = pw - 24;
        int bodyH = ph - 78;

        switch (activeTab) {
            case FRIENDS -> drawFriendsTab(extractor, bodyX, bodyY, bodyW, bodyH, mouseX, mouseY,
                    accent, accentDark, surface, surfaceHover, bgDark, border);
            case DMS -> drawDmsTab(extractor, bodyX, bodyY, bodyW, bodyH, mouseX, mouseY,
                    accent, accentDark, surface, surfaceHover, bgDark, border);
            case HOST -> drawHostTab(extractor, bodyX, bodyY, bodyW, bodyH, mouseX, mouseY,
                    accent, accentDark, surface, surfaceHover, bgDark, border);
        }

        // Footer
        extractor.fill(sx + 10, sy + ph - 22, sx + pw - 10, sy + ph - 21, border);
        boolean showStatus = !statusMsg.isEmpty() && (System.currentTimeMillis() - statusAtMs) < 4000L;
        String footer = showStatus
                ? statusMsg
                : "Tip: Press B in-game for the 3D Emote Wheel • Tactical Pings (Z) auto-share with online friends!";
        GuiRenderUtils.drawText(extractor, this.font,
                GuiRenderUtils.truncateWithEllipsis(this.font, footer, pw - 24),
                sx + 12, sy + ph - 15, showStatus ? statusColor : 0xFF64748B);
    }

    private void drawFriendsTab(GuiGraphicsExtractor extractor, int x, int y, int w, int h,
                                int mx, int my, int accent, int accentDark, int surface,
                                int surfaceHover, int bgDark, int border) {
        // Add Friend Bar
        int addW = 82;
        int inputW = w - addW - 6;
        drawInputBox(extractor, x, y, inputW, 24, addFriendBuf, "Add friend username...",
                focus == FocusField.ADD_FRIEND, accent, bgDark, border);
        boolean addHov = isHovered(mx, my, x + inputW + 6, y, addW, 24);
        GuiRenderUtils.fillRoundedRect(extractor, x + inputW + 6, y, addW, 24, 5, addHov ? accent : accentDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x + inputW + 6, y, addW, 24, 5, accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "+ Add Friend", x + inputW + 6 + addW / 2, y + 8, 0xFFFFFFFF);

        List<String> friends = sortedFriends();
        int rowY = y + 32;
        if (friends.isEmpty()) {
            GuiRenderUtils.drawCenteredText(extractor, this.font, "No friends added yet. Add a username above!",
                    x + w / 2, rowY + 40, 0xFF94A3B8);
            return;
        }

        StarSocialClient social = StarSocialClient.getInstance();
        for (String name : friends) {
            if (rowY + 34 > y + h) break;
            StarSocialClient.FriendPresence p = social.getFriendPresence(name);
            boolean online = p != null && p.online();
            boolean hosting = p != null && p.isHosting();
            boolean canJoinMp = online && p.serverKey() != null && !p.serverKey().isBlank()
                    && !"Main Menu".equalsIgnoreCase(p.serverKey()) && !"Singleplayer".equalsIgnoreCase(p.serverKey());

            GuiRenderUtils.fillRoundedRect(extractor, x, rowY, w, 34, 6, surface);
            GuiRenderUtils.drawRoundedOutline(extractor, x, rowY, w, 34, 6, hosting ? accent : border);

            int dotCol = hosting ? 0xFF38BDF8 : (online ? 0xFF34D399 : 0xFF64748B);
            GuiRenderUtils.drawText(extractor, this.font, "● " + name, x + 10, rowY + 7, online ? 0xFFF8FAFC : 0xFF94A3B8, true);
            String presenceText = hosting
                    ? ("Hosting: " + p.hostedWorldName() + " (" + p.hostedRoomCode() + ")")
                    : (online ? (p.serverKey().isEmpty() ? "Online" : "Playing " + p.serverKey()) : "Offline");
            GuiRenderUtils.drawText(extractor, this.font,
                    GuiRenderUtils.truncateWithEllipsis(this.font, presenceText, w - 190),
                    x + 20, rowY + 20, dotCol);

            int dmW = 50;
            int dmX = x + w - 8 - dmW;
            boolean dmHov = isHovered(mx, my, dmX, rowY + 7, dmW, 20);
            GuiRenderUtils.fillRoundedRect(extractor, dmX, rowY + 7, dmW, 20, 4, dmHov ? surfaceHover : bgDark);
            GuiRenderUtils.drawRoundedOutline(extractor, dmX, rowY + 7, dmW, 20, 4, dmHov ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "💬 DM", dmX + dmW / 2, rowY + 13, 0xFFE2E8F0);

            if (hosting || canJoinMp) {
                int joinW = 58;
                int joinX = dmX - 5 - joinW;
                boolean jHov = isHovered(mx, my, joinX, rowY + 7, joinW, 20);
                GuiRenderUtils.fillRoundedRect(extractor, joinX, rowY + 7, joinW, 20, 4, jHov ? accent : accentDark);
                GuiRenderUtils.drawRoundedOutline(extractor, joinX, rowY + 7, joinW, 20, 4, accent);
                GuiRenderUtils.drawCenteredText(extractor, this.font, "▶ Join", joinX + joinW / 2, rowY + 13, 0xFFFFFFFF);
            }
            rowY += 40;
        }
    }

    private void drawDmsTab(GuiGraphicsExtractor extractor, int x, int y, int w, int h,
                            int mx, int my, int accent, int accentDark, int surface,
                            int surfaceHover, int bgDark, int border) {
        int listW = 152;
        GuiRenderUtils.fillRoundedRect(extractor, x, y, listW, h, 6, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, listW, h, 6, border);

        List<String> friends = sortedFriends();
        StarSocialClient social = StarSocialClient.getInstance();
        int fy = y + 6;
        for (String name : friends) {
            if (fy + 24 > y + h - 4) break;
            boolean sel = name.equalsIgnoreCase(selectedDmFriend);
            int unread = social.getUnreadCount(name);
            String label = unread > 0 ? (name + " (" + unread + ")") : name;
            boolean hov = isHovered(mx, my, x + 5, fy, listW - 10, 22);
            GuiRenderUtils.fillRoundedRect(extractor, x + 5, fy, listW - 10, 22, 4,
                    sel ? GuiRenderUtils.withAlpha(accent, 48) : (hov ? surfaceHover : surface));
            GuiRenderUtils.drawRoundedOutline(extractor, x + 5, fy, listW - 10, 22, 4, sel ? accent : border);
            GuiRenderUtils.drawText(extractor, this.font,
                    GuiRenderUtils.truncateWithEllipsis(this.font, label, listW - 22),
                    x + 11, fy + 7, sel ? 0xFFFFFFFF : 0xFFCBD5E1);
            fy += 26;
        }

        int chatX = x + listW + 8;
        int chatW = w - listW - 8;
        GuiRenderUtils.fillRoundedRect(extractor, chatX, y, chatW, h - 30, 6, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, chatX, y, chatW, h - 30, 6, border);

        if (selectedDmFriend == null || selectedDmFriend.isBlank()) {
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Select a friend to message",
                    chatX + chatW / 2, y + h / 2 - 20, 0xFF94A3B8);
        } else {
            List<StarSocialClient.DirectMessage> msgs = social.getMessagesWith(selectedDmFriend);
            int maxLines = Math.max(1, (h - 46) / 14);
            int start = Math.max(0, msgs.size() - maxLines);
            int myLine = y + 10;
            for (int i = start; i < msgs.size(); i++) {
                StarSocialClient.DirectMessage dm = msgs.get(i);
                String prefix = dm.incoming() ? (dm.fromUsername() + ": ") : "You: ";
                int col = dm.incoming() ? 0xFFE2E8F0 : accent;
                GuiRenderUtils.drawText(extractor, this.font,
                        GuiRenderUtils.truncateWithEllipsis(this.font, prefix + dm.message(), chatW - 16),
                        chatX + 8, myLine, col);
                myLine += 14;
            }
        }

        int inputY = y + h - 24;
        int sendW = 58;
        drawInputBox(extractor, chatX, inputY, chatW - sendW - 6, 24, dmInputBuf, "Write a direct message...",
                focus == FocusField.DM_INPUT, accent, bgDark, border);
        boolean sendHov = isHovered(mx, my, chatX + chatW - sendW, inputY, sendW, 24);
        GuiRenderUtils.fillRoundedRect(extractor, chatX + chatW - sendW, inputY, sendW, 24, 5, sendHov ? accent : accentDark);
        GuiRenderUtils.drawRoundedOutline(extractor, chatX + chatW - sendW, inputY, sendW, 24, 5, accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "Send", chatX + chatW - sendW / 2, inputY + 8, 0xFFFFFFFF);
    }

    private void drawHostTab(GuiGraphicsExtractor extractor, int x, int y, int w, int h,
                             int mx, int my, int accent, int accentDark, int surface,
                             int surfaceHover, int bgDark, int border) {
        WorldHostRelayManager relay = WorldHostRelayManager.getInstance();
        boolean inSingleplayer = Minecraft.getInstance().getSingleplayerServer() != null;

        // Card 1: Host Current Singleplayer World
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, 108, 7, surface);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, 108, 7, relay.isHosting() ? accent : border);
        GuiRenderUtils.drawText(extractor, this.font, "🌍 Host Singleplayer World (No Port Forwarding)",
                x + 12, y + 10, 0xFFF8FAFC, true);

        if (relay.isHosting()) {
            GuiRenderUtils.drawText(extractor, this.font,
                    "LIVE • Invite Code: " + relay.getActiveRoomCode() + " • Guests: " + relay.getGuestCount(),
                    x + 12, y + 28, 0xFF34D399, true);
            boolean copyHov = isHovered(mx, my, x + 12, y + 52, 110, 24);
            GuiRenderUtils.fillRoundedRect(extractor, x + 12, y + 52, 110, 24, 5, copyHov ? surfaceHover : bgDark);
            GuiRenderUtils.drawRoundedOutline(extractor, x + 12, y + 52, 110, 24, 5, accent);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "📋 Copy Code", x + 67, y + 60, accent);

            boolean stopHov = isHovered(mx, my, x + 130, y + 52, 110, 24);
            GuiRenderUtils.fillRoundedRect(extractor, x + 130, y + 52, 110, 24, 5, stopHov ? 0x66EF4444 : 0x44EF4444);
            GuiRenderUtils.drawRoundedOutline(extractor, x + 130, y + 52, 110, 24, 5, 0xFFEF4444);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "■ Stop Hosting", x + 185, y + 60, 0xFFFCA5A5);
        } else {
            GuiRenderUtils.drawText(extractor, this.font,
                    inSingleplayer ? "Share this world through Star Client's built-in relay." : "Load a Singleplayer world to start hosting.",
                    x + 12, y + 28, 0xFF94A3B8);

            String visLabel = hostFriendsOnly ? "Access: Friends Only" : "Access: Anyone w/ Code";
            boolean visHov = isHovered(mx, my, x + 12, y + 52, 152, 24);
            GuiRenderUtils.fillRoundedRect(extractor, x + 12, y + 52, 152, 24, 5, visHov ? surfaceHover : bgDark);
            GuiRenderUtils.drawRoundedOutline(extractor, x + 12, y + 52, 152, 24, 5, border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, visLabel, x + 88, y + 60, 0xFFE2E8F0);

            boolean startHov = inSingleplayer && isHovered(mx, my, x + 172, y + 52, 130, 24);
            GuiRenderUtils.fillRoundedRect(extractor, x + 172, y + 52, 130, 24, 5,
                    inSingleplayer ? (startHov ? accent : accentDark) : bgDark);
            GuiRenderUtils.drawRoundedOutline(extractor, x + 172, y + 52, 130, 24, 5,
                    inSingleplayer ? accent : border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "▶ Start Hosting", x + 237, y + 60,
                    inSingleplayer ? 0xFFFFFFFF : 0xFF64748B);
        }

        GuiRenderUtils.drawText(extractor, this.font, "Uses your website/server Node.js relay at /ws/social.",
                x + 12, y + 86, 0xFF64748B);

        // Card 2: Join via Invite Code
        int c2Y = y + 120;
        GuiRenderUtils.fillRoundedRect(extractor, x, c2Y, w, 74, 7, surface);
        GuiRenderUtils.drawRoundedOutline(extractor, x, c2Y, w, 74, 7, border);
        GuiRenderUtils.drawText(extractor, this.font, "Join a Friend's Hosted World", x + 12, c2Y + 10, 0xFFF8FAFC, true);

        int jBtnW = 104;
        drawInputBox(extractor, x + 12, c2Y + 34, w - jBtnW - 30, 24, joinCodeBuf, "Enter invite code (e.g. STAR-AB12)...",
                focus == FocusField.JOIN_CODE, accent, bgDark, border);
        boolean jHov = isHovered(mx, my, x + w - 12 - jBtnW, c2Y + 34, jBtnW, 24);
        GuiRenderUtils.fillRoundedRect(extractor, x + w - 12 - jBtnW, c2Y + 34, jBtnW, 24, 5, jHov ? accent : accentDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x + w - 12 - jBtnW, c2Y + 34, jBtnW, 24, 5, accent);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "▶ Join Code", x + w - 12 - jBtnW / 2, c2Y + 42, 0xFFFFFFFF);

        // Card 3: Quick Share Waypoint
        int c3Y = c2Y + 86;
        GuiRenderUtils.fillRoundedRect(extractor, x, c3Y, w, 58, 7, surface);
        GuiRenderUtils.drawRoundedOutline(extractor, x, c3Y, w, 58, 7, border);
        GuiRenderUtils.drawText(extractor, this.font, "📌 Quick Share Current Position", x + 12, c3Y + 10, 0xFFF8FAFC, true);
        GuiRenderUtils.drawText(extractor, this.font, "Broadcasts your current coordinates as a shared waypoint to friends on this server.",
                x + 12, c3Y + 26, 0xFF94A3B8);
        boolean wpHov = isHovered(mx, my, x + w - 124, c3Y + 17, 112, 24);
        GuiRenderUtils.fillRoundedRect(extractor, x + w - 124, c3Y + 17, 112, 24, 5, wpHov ? surfaceHover : bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x + w - 124, c3Y + 17, 112, 24, 5, wpHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "📤 Share Pos", x + w - 68, c3Y + 25, 0xFFE2E8F0);
    }

    private void drawInputBox(GuiGraphicsExtractor extractor, int x, int y, int w, int h, String val, String placeholder,
                              boolean focused, int accent, int bgDark, int border) {
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 5, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 5, focused ? accent : border);
        String cursor = (focused && (System.currentTimeMillis() / 500) % 2 == 0) ? "|" : "";
        if (val.isEmpty() && !focused) {
            GuiRenderUtils.drawText(extractor, this.font, placeholder, x + 8, y + (h - 8) / 2, 0xFF64748B);
        } else {
            GuiRenderUtils.drawText(extractor, this.font,
                    GuiRenderUtils.truncate(this.font, val + cursor, w - 14),
                    x + 8, y + (h - 8) / 2, 0xFFF8FAFC);
        }
    }

    private List<String> sortedFriends() {
        List<String> list = new ArrayList<>(FriendManager.getFriends());
        StarSocialClient social = StarSocialClient.getInstance();
        list.sort(Comparator.comparingInt((String name) -> {
            StarSocialClient.FriendPresence p = social.getFriendPresence(name);
            if (p != null && p.isHosting()) return 0;
            if (p != null && p.online()) return 1;
            return 2;
        }).thenComparing(n -> n.toLowerCase(Locale.ROOT)));
        return list;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean action) {
        double mx = event.x();
        double my = event.y();
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, action);
        }
        int[] b = bounds();
        int sx = b[0], sy = b[1], pw = b[2], ph = b[3];
        int btnY = sy + 10;

        if (isHovered(mx, my, sx + 10, btnY, 54, 22)) {
            playClick();
            onClose();
            return true;
        }

        // Tabs
        int tx = sx + pw - 10;
        Tab[] tabs = Tab.values();
        for (int i = tabs.length - 1; i >= 0; i--) {
            Tab tab = tabs[i];
            int unread = tab == Tab.DMS ? StarSocialClient.getInstance().getTotalUnreadCount() : 0;
            String label = unread > 0 ? (tab.label + " (" + unread + ")") : tab.label;
            int tw = GuiRenderUtils.textWidth(this.font, label) + 14;
            tx -= tw;
            if (isHovered(mx, my, tx, btnY, tw, 22)) {
                playClick();
                this.activeTab = tab;
                this.focus = FocusField.NONE;
                if (tab == Tab.DMS && selectedDmFriend != null) {
                    StarSocialClient.getInstance().clearUnread(selectedDmFriend);
                }
                return true;
            }
            tx -= 5;
        }

        int bodyX = sx + 12, bodyY = sy + 50, bodyW = pw - 24, bodyH = ph - 78;
        focus = FocusField.NONE;

        if (activeTab == Tab.FRIENDS) {
            int addW = 82, inputW = bodyW - addW - 6;
            if (isHovered(mx, my, bodyX, bodyY, inputW, 24)) {
                focus = FocusField.ADD_FRIEND;
                return true;
            }
            if (isHovered(mx, my, bodyX + inputW + 6, bodyY, addW, 24)) {
                playClick();
                if (!addFriendBuf.trim().isEmpty()) {
                    FriendManager.addFriend(addFriendBuf.trim());
                    setStatus("Added " + addFriendBuf.trim() + " to Friends.", 0xFF34D399);
                    addFriendBuf = "";
                }
                return true;
            }
            int rowY = bodyY + 32;
            StarSocialClient social = StarSocialClient.getInstance();
            for (String name : sortedFriends()) {
                if (rowY + 34 > bodyY + bodyH) break;
                int dmW = 50, dmX = bodyX + bodyW - 8 - dmW;
                if (isHovered(mx, my, dmX, rowY + 7, dmW, 20)) {
                    playClick();
                    selectedDmFriend = name;
                    social.clearUnread(name);
                    activeTab = Tab.DMS;
                    return true;
                }
                StarSocialClient.FriendPresence p = social.getFriendPresence(name);
                boolean online = p != null && p.online();
                boolean hosting = p != null && p.isHosting();
                boolean canJoinMp = online && p.serverKey() != null && !p.serverKey().isBlank()
                        && !"Main Menu".equalsIgnoreCase(p.serverKey()) && !"Singleplayer".equalsIgnoreCase(p.serverKey());
                if (hosting || canJoinMp) {
                    int joinW = 58, joinX = dmX - 5 - joinW;
                    if (isHovered(mx, my, joinX, rowY + 7, joinW, 20)) {
                        playClick();
                        if (hosting) {
                            WorldHostRelayManager.getInstance().joinHostedWorld(p.hostedRoomCode());
                            setStatus("Joining " + name + "'s hosted world...", 0xFF38BDF8);
                        } else {
                            Minecraft mc = Minecraft.getInstance();
                            ServerData sd = new ServerData(p.serverKey(), p.serverKey(), ServerData.Type.OTHER);
                            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(p.serverKey()), sd, false, null);
                        }
                        return true;
                    }
                }
                rowY += 40;
            }
        } else if (activeTab == Tab.DMS) {
            int listW = 152;
            int fy = bodyY + 6;
            for (String name : sortedFriends()) {
                if (fy + 24 > bodyY + bodyH - 4) break;
                if (isHovered(mx, my, bodyX + 5, fy, listW - 10, 22)) {
                    playClick();
                    selectedDmFriend = name;
                    StarSocialClient.getInstance().clearUnread(name);
                    return true;
                }
                fy += 26;
            }
            int chatX = bodyX + listW + 8, chatW = bodyW - listW - 8;
            int inputY = bodyY + bodyH - 24, sendW = 58;
            if (isHovered(mx, my, chatX, inputY, chatW - sendW - 6, 24)) {
                focus = FocusField.DM_INPUT;
                return true;
            }
            if (isHovered(mx, my, chatX + chatW - sendW, inputY, sendW, 24)) {
                sendCurrentDm();
                return true;
            }
        } else if (activeTab == Tab.HOST) {
            WorldHostRelayManager relay = WorldHostRelayManager.getInstance();
            boolean inSingleplayer = Minecraft.getInstance().getSingleplayerServer() != null;
            if (relay.isHosting()) {
                if (isHovered(mx, my, bodyX + 12, bodyY + 52, 110, 24)) {
                    playClick();
                    Minecraft.getInstance().keyboardHandler.setClipboard(relay.getActiveRoomCode());
                    setStatus("Copied invite code: " + relay.getActiveRoomCode(), 0xFF34D399);
                    return true;
                }
                if (isHovered(mx, my, bodyX + 130, bodyY + 52, 110, 24)) {
                    playClick();
                    relay.stopHosting();
                    setStatus("Stopped hosting world.", 0xFFF59E0B);
                    return true;
                }
            } else {
                if (isHovered(mx, my, bodyX + 12, bodyY + 52, 152, 24)) {
                    playClick();
                    hostFriendsOnly = !hostFriendsOnly;
                    return true;
                }
                if (inSingleplayer && isHovered(mx, my, bodyX + 172, bodyY + 52, 130, 24)) {
                    playClick();
                    relay.startHosting(hostFriendsOnly);
                    return true;
                }
            }
            int c2Y = bodyY + 120, jBtnW = 104;
            if (isHovered(mx, my, bodyX + 12, c2Y + 34, bodyW - jBtnW - 30, 24)) {
                focus = FocusField.JOIN_CODE;
                return true;
            }
            if (isHovered(mx, my, bodyX + bodyW - 12 - jBtnW, c2Y + 34, jBtnW, 24)) {
                playClick();
                if (!joinCodeBuf.trim().isEmpty()) {
                    relay.joinHostedWorld(joinCodeBuf.trim());
                    setStatus("Requesting relay join for " + joinCodeBuf.trim().toUpperCase() + "...", 0xFF38BDF8);
                }
                return true;
            }
            int c3Y = c2Y + 86;
            if (isHovered(mx, my, bodyX + bodyW - 124, c3Y + 17, 112, 24)) {
                playClick();
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.level != null) {
                    int px = (int) Math.floor(mc.player.getX());
                    int py = (int) Math.floor(mc.player.getY());
                    int pz = (int) Math.floor(mc.player.getZ());
                    String dim = mc.level.dimension().identifier().toString();
                    StarSocialClient.getInstance().shareWaypointWithFriends(
                            mc.player.getName().getString() + "'s Spot", px, py, pz, dim, 0xFF38BDF8);
                    setStatus("Shared waypoint (" + px + ", " + py + ", " + pz + ") to online friends.", 0xFF34D399);
                }
                return true;
            }
        }
        return super.mouseClicked(event, action);
    }

    private void sendCurrentDm() {
        if (selectedDmFriend == null || dmInputBuf.trim().isEmpty()) {
            return;
        }
        playClick();
        boolean ok = StarSocialClient.getInstance().sendDirectMessage(selectedDmFriend, dmInputBuf.trim());
        if (ok) {
            dmInputBuf = "";
        } else {
            setStatus("Social Hub offline — cannot send DM right now.", 0xFFF87171);
        }
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (focus != FocusField.NONE) {
            if (key == InputConstants.KEY_ESCAPE) {
                focus = FocusField.NONE;
                return true;
            }
            if (key == InputConstants.KEY_RETURN) {
                switch (focus) {
                    case ADD_FRIEND -> {
                        if (!addFriendBuf.trim().isEmpty()) {
                            FriendManager.addFriend(addFriendBuf.trim());
                            addFriendBuf = "";
                        }
                    }
                    case DM_INPUT -> sendCurrentDm();
                    case JOIN_CODE -> {
                        if (!joinCodeBuf.trim().isEmpty()) {
                            WorldHostRelayManager.getInstance().joinHostedWorld(joinCodeBuf.trim());
                        }
                    }
                    default -> {
                    }
                }
                return true;
            }
            if (key == InputConstants.KEY_BACKSPACE) {
                switch (focus) {
                    case ADD_FRIEND -> {
                        if (!addFriendBuf.isEmpty()) addFriendBuf = addFriendBuf.substring(0, addFriendBuf.length() - 1);
                    }
                    case DM_INPUT -> {
                        if (!dmInputBuf.isEmpty()) dmInputBuf = dmInputBuf.substring(0, dmInputBuf.length() - 1);
                    }
                    case JOIN_CODE -> {
                        if (!joinCodeBuf.isEmpty()) joinCodeBuf = joinCodeBuf.substring(0, joinCodeBuf.length() - 1);
                    }
                    default -> {
                    }
                }
                return true;
            }
            return true;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        String s = event.codepointAsString();
        return switch (focus) {
            case ADD_FRIEND -> {
                if (addFriendBuf.length() < 32) addFriendBuf += s;
                yield true;
            }
            case DM_INPUT -> {
                if (dmInputBuf.length() < 240) dmInputBuf += s;
                yield true;
            }
            case JOIN_CODE -> {
                if (joinCodeBuf.length() < 16) joinCodeBuf += s.toUpperCase(Locale.ROOT);
                yield true;
            }
            default -> super.charTyped(event);
        };
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
