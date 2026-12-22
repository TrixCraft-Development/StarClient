package net.starclient.social;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.starclient.StarClient;
import net.starclient.gui.ToastNotificationManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1-click Singleplayer World Hosting & Guest Tunneling over {@link StarSocialClient}'s
 * WebSocket relay (no port forwarding required).
 */
public final class WorldHostRelayManager {
    private static final int READ_BUF_SIZE = 32768;
    private static final WorldHostRelayManager INSTANCE = new WorldHostRelayManager();

    private volatile boolean hosting = false;
    private volatile boolean friendsOnly = true;
    private volatile String activeRoomCode = "";
    private volatile int activeLanPort = -1;
    private volatile int guestCount = 0;

    private final Map<String, Socket> hostSockets = new ConcurrentHashMap<>();
    private volatile String activeGuestStreamId = null;
    private volatile Socket guestSocket = null;
    private volatile ServerSocket guestServerSocket = null;

    private WorldHostRelayManager() {
    }

    public static WorldHostRelayManager getInstance() {
        return INSTANCE;
    }

    public boolean isHosting() {
        return hosting;
    }

    public boolean isFriendsOnly() {
        return friendsOnly;
    }

    public String getActiveRoomCode() {
        return activeRoomCode;
    }

    public int getGuestCount() {
        return guestCount;
    }

    public void startHosting(boolean friendsOnly) {
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            ToastNotificationManager.pushToast("host_err", "World Hosting",
                    "Open a Singleplayer world first to host it.", "INFO", 0xFFF59E0B);
            return;
        }

        int port = server.isPublished() ? server.getPort() : findFreePort();
        if (port <= 0) {
            ToastNotificationManager.pushToast("host_err", "World Hosting",
                    "Could not reserve a local port for LAN hosting.", "ERR", 0xFFF87171);
            return;
        }
        if (!server.isPublished()) {
            boolean ok = server.publishServer(MinecraftServer.MultiplayerScope.LAN, port);
            if (!ok) {
                ToastNotificationManager.pushToast("host_err", "World Hosting",
                        "Failed publishing integrated server to LAN.", "ERR", 0xFFF87171);
                return;
            }
        }

        this.activeLanPort = server.getPort() > 0 ? server.getPort() : port;
        this.friendsOnly = friendsOnly;
        String worldName = server.getWorldData().getLevelName();
        StarSocialClient.getInstance().sendHostOpen(worldName, StarClient.MC_VERSION, friendsOnly);
    }

    public void stopHosting() {
        this.hosting = false;
        this.activeRoomCode = "";
        this.guestCount = 0;
        for (Socket s : hostSockets.values()) {
            closeQuietly(s);
        }
        hostSockets.clear();
        StarSocialClient.getInstance().sendHostClose();
    }

    public void joinHostedWorld(String inviteCode) {
        String code = inviteCode == null ? "" : inviteCode.trim().toUpperCase();
        if (code.isEmpty()) {
            return;
        }
        cleanupGuestTunnel();
        StarSocialClient.getInstance().sendRelayJoin(code);
    }

    void onHostOpened(String code, boolean friendsOnly) {
        this.hosting = true;
        this.activeRoomCode = code != null ? code : "";
        this.friendsOnly = friendsOnly;
        this.guestCount = 0;
        ToastNotificationManager.pushToast("host_ok", "World Hosted!",
                "Invite code: " + this.activeRoomCode, "LIVE", 0xFF34D399, 4500L);
    }

    void onHostClosed() {
        this.hosting = false;
        this.activeRoomCode = "";
        this.guestCount = 0;
        for (Socket s : hostSockets.values()) {
            closeQuietly(s);
        }
        hostSockets.clear();
    }

    void onGuestCount(int count) {
        this.guestCount = Math.max(0, count);
    }

    void onRelayStreamOpen(String streamId, String guestUsername) {
        if (!hosting || activeLanPort <= 0 || streamId == null || streamId.isBlank()) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Socket socket = new Socket(InetAddress.getLoopbackAddress(), activeLanPort);
                socket.setTcpNoDelay(true);
                hostSockets.put(streamId, socket);
                ToastNotificationManager.pushToast("host_join_" + guestUsername, "Player Joining",
                        guestUsername + " is joining your world!", "CO-OP", 0xFF38BDF8);
                pumpSocketToRelay(streamId, socket, () -> {
                    hostSockets.remove(streamId);
                    closeQuietly(socket);
                    StarSocialClient.getInstance().sendRelayClose(streamId);
                });
            } catch (IOException e) {
                StarClient.LOGGER.warn("Host relay failed opening local LAN socket for stream {}: {}", streamId, e.toString());
                StarSocialClient.getInstance().sendRelayClose(streamId);
            }
        }, "starclient-host-relay-" + streamId);
        t.setDaemon(true);
        t.start();
    }

    void onRelayJoinOk(String streamId, String hostUsername, String worldName) {
        cleanupGuestTunnel();
        this.activeGuestStreamId = streamId;
        try {
            ServerSocket ss = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
            this.guestServerSocket = ss;
            int localPort = ss.getLocalPort();

            Thread acceptThread = new Thread(() -> {
                try {
                    Socket accepted = ss.accept();
                    accepted.setTcpNoDelay(true);
                    this.guestSocket = accepted;
                    pumpSocketToRelay(streamId, accepted, () -> {
                        cleanupGuestTunnel();
                        StarSocialClient.getInstance().sendRelayClose(streamId);
                    });
                } catch (IOException ignored) {
                    cleanupGuestTunnel();
                } finally {
                    closeQuietly(ss);
                }
            }, "starclient-guest-relay-" + streamId);
            acceptThread.setDaemon(true);
            acceptThread.start();

            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                String label = (hostUsername != null && !hostUsername.isBlank() ? hostUsername + "'s World" : worldName);
                ServerData data = new ServerData(label, "127.0.0.1:" + localPort, ServerData.Type.LAN);
                ConnectScreen.startConnecting(
                        new TitleScreen(),
                        mc,
                        ServerAddress.parseString("127.0.0.1:" + localPort),
                        data,
                        false,
                        null
                );
            });
        } catch (IOException e) {
            ToastNotificationManager.pushToast("relay_err", "Join Failed",
                    "Could not open local tunnel socket.", "ERR", 0xFFF87171);
            StarSocialClient.getInstance().sendRelayClose(streamId);
        }
    }

    void onRelayJoinError(String error) {
        ToastNotificationManager.pushToast("relay_err", "Join Failed",
                error != null ? error : "Could not join hosted world.", "ERR", 0xFFF87171);
    }

    void onRelayData(String streamId, String base64) {
        if (streamId == null || base64 == null || base64.isEmpty()) {
            return;
        }
        Socket target = hostSockets.get(streamId);
        if (target == null && streamId.equals(activeGuestStreamId)) {
            target = guestSocket;
        }
        if (target == null || target.isClosed()) {
            return;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(base64);
            OutputStream out = target.getOutputStream();
            out.write(bytes);
            out.flush();
        } catch (Exception e) {
            closeQuietly(target);
            hostSockets.remove(streamId);
            if (streamId.equals(activeGuestStreamId)) {
                cleanupGuestTunnel();
            }
        }
    }

    void onRelayStreamClose(String streamId) {
        Socket s = hostSockets.remove(streamId);
        if (s != null) {
            closeQuietly(s);
        }
        if (streamId != null && streamId.equals(activeGuestStreamId)) {
            cleanupGuestTunnel();
        }
    }

    public void onDisconnected() {
        this.hosting = false;
        this.activeRoomCode = "";
        this.guestCount = 0;
        for (Socket s : hostSockets.values()) {
            closeQuietly(s);
        }
        hostSockets.clear();
        cleanupGuestTunnel();
    }

    public void tick(Minecraft mc) {
        if (hosting && mc.getSingleplayerServer() == null) {
            stopHosting();
        }
    }

    private void cleanupGuestTunnel() {
        this.activeGuestStreamId = null;
        if (this.guestSocket != null) {
            closeQuietly(this.guestSocket);
            this.guestSocket = null;
        }
        if (this.guestServerSocket != null) {
            closeQuietly(this.guestServerSocket);
            this.guestServerSocket = null;
        }
    }

    private static void pumpSocketToRelay(String streamId, Socket socket, Runnable onDone) {
        byte[] buf = new byte[READ_BUF_SIZE];
        try {
            InputStream in = socket.getInputStream();
            int read;
            while (!socket.isClosed() && (read = in.read(buf)) >= 0) {
                if (read == 0) continue;
                byte[] slice = (read == buf.length) ? buf : java.util.Arrays.copyOf(buf, read);
                String b64 = Base64.getEncoder().encodeToString(slice);
                StarSocialClient.getInstance().sendRelayData(streamId, b64);
            }
        } catch (IOException ignored) {
        } finally {
            onDone.run();
        }
    }

    private static int findFreePort() {
        try (ServerSocket ss = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return ss.getLocalPort();
        } catch (IOException e) {
            return -1;
        }
    }

    private static void closeQuietly(AutoCloseable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (Exception ignored) {
        }
    }
}
