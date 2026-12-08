package net.starclient.module;

//? if >=26.3 {
/*
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.GpuDevice;
*/
//?} else {
import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.GpuDevice;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.starclient.StarClient;
import net.starclient.StartupOptimizer;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.mixin.GpuDeviceAccessor;
import net.starclient.util.PlatformCompat;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runtime GPU backend, NVIDIA RTX architecture, and Streamline/DLSS DLL detector.
 * <p>
 * Drives backend-aware lock badges in ClickGUI and safely unlocks Vulkan DLSS Super Resolution
 * and Experimental DLSS Frame Generation only when every prerequisite is satisfied.
 */
public final class UpscalerCapabilities {
    private static final Pattern RTX_MODEL_PATTERN = Pattern.compile("\\brtx\\s*(\\d{4})\\b", Pattern.CASE_INSENSITIVE);

    private static volatile boolean deviceInspected = false;
    private static volatile boolean vulkanActive = false;
    private static volatile String backendName = "OpenGL";
    private static volatile String gpuName = "";
    private static volatile boolean nvidiaRtx = false;
    private static volatile boolean nvidiaRtx40Or50 = false;

    // DLL & Streamline interposer scan cache (refreshed every 2 seconds)
    private static long lastBinaryScanMs = 0L;
    private static volatile File cachedDlssSrDll = null;
    private static volatile File cachedNgxDriverDlssDll = null;
    private static final AtomicBoolean ngxScanStarted = new AtomicBoolean(false);
    private static volatile File cachedInterposerDll = null;
    private static volatile File cachedDlssFgDll = null;
    private static volatile boolean interposerLoadedInLwjgl = false;

    private UpscalerCapabilities() {
    }

    public static void refreshDeviceInfoIfNeeded() {
        if (deviceInspected) {
            return;
        }
        try {
            GpuDevice dev = RenderSystem.getDevice();
            if (dev == null) {
                return;
            }
            deviceInspected = true;
            DeviceInfo info = dev.getDeviceInfo();
            String bName = info != null && info.backendName() != null ? info.backendName() : "";
            boolean isVk = bName.toLowerCase(Locale.ROOT).contains("vulkan");
            if (!isVk && dev instanceof GpuDeviceAccessor acc && acc.starclient$getBackend() != null) {
                isVk = acc.starclient$getBackend().getClass().getName().toLowerCase(Locale.ROOT).contains("vulkan");
            }
            vulkanActive = isVk;
            backendName = isVk ? "Vulkan" : "OpenGL";

            String name = info != null && info.name() != null ? info.name() : "";
            String vendor = info != null && info.vendorName() != null ? info.vendorName() : "";
            gpuName = name;

            String combined = (vendor + " " + name).toLowerCase(Locale.ROOT);
            boolean isNvidia = combined.contains("nvidia") || combined.contains("geforce") || combined.contains("rtx");
            boolean hasRtx = isNvidia && combined.contains("rtx");
            boolean has40Or50 = false;
            if (hasRtx) {
                Matcher m = RTX_MODEL_PATTERN.matcher(name);
                if (m.find()) {
                    try {
                        int model = Integer.parseInt(m.group(1));
                        has40Or50 = model >= 4000;
                    } catch (NumberFormatException ignored) {
                    }
                } else if (combined.contains("rtx 40") || combined.contains("rtx 50")) {
                    has40Or50 = true;
                }
            }
            nvidiaRtx = hasRtx;
            nvidiaRtx40Or50 = has40Or50;
        } catch (Throwable ignored) {
        }
    }

    public static void refreshBinaryScanIfNeeded() {
        long now = System.currentTimeMillis();
        if (lastBinaryScanMs != 0L && (now - lastBinaryScanMs) < 2000L) {
            return;
        }
        lastBinaryScanMs = now;
        try {
            File dlssDir = getDlssDirectory();
            cachedDlssSrDll = firstExisting(
                    new File(dlssDir, "sl.dlss.dll"),
                    new File(dlssDir, "nvngx_dlss.dll"),
                    new File("C:\\Windows\\System32\\nvngx_dlss.dll"),
                    cachedNgxDriverDlssDll
            );
            if (cachedDlssSrDll == null && ngxScanStarted.compareAndSet(false, true)) {
                StartupOptimizer.submitBackgroundTask("ngx-dlss-scan", () -> {
                    File found = findNvidiaDriverNgxDlssStore();
                    if (found != null) {
                        cachedNgxDriverDlssDll = found;
                        if (cachedDlssSrDll == null) {
                            cachedDlssSrDll = found;
                        }
                    }
                });
            }
            cachedInterposerDll = firstExisting(
                    new File(dlssDir, "sl.interposer.dll")
            );
            cachedDlssFgDll = firstExisting(
                    new File(dlssDir, "sl.dlss_g.dll"),
                    new File(dlssDir, "nvngx_dlssg.dll")
            );

            String lwjglVk = System.getProperty("org.lwjgl.vulkan.libname", "");
            interposerLoadedInLwjgl = lwjglVk.toLowerCase(Locale.ROOT).contains("sl.interposer");
        } catch (Throwable ignored) {
        }
    }

    public static boolean hasAnyDlssBinaryOnDisk() {
        refreshBinaryScanIfNeeded();
        return cachedDlssSrDll != null || cachedInterposerDll != null;
    }

    public static boolean isVulkan() {
        refreshDeviceInfoIfNeeded();
        return vulkanActive;
    }

    public static String getBackendName() {
        refreshDeviceInfoIfNeeded();
        return backendName;
    }

    public static String getGpuName() {
        refreshDeviceInfoIfNeeded();
        return gpuName;
    }

    public static boolean isNvidiaRtx() {
        refreshDeviceInfoIfNeeded();
        return nvidiaRtx;
    }

    public static boolean isNvidiaRtx40Or50() {
        refreshDeviceInfoIfNeeded();
        return nvidiaRtx40Or50;
    }

    public static boolean hasDlssSrDll() {
        refreshBinaryScanIfNeeded();
        return cachedDlssSrDll != null;
    }

    public static File getDlssSrDllFile() {
        refreshBinaryScanIfNeeded();
        return cachedDlssSrDll;
    }

    public static File getInterposerDllFile() {
        refreshBinaryScanIfNeeded();
        return cachedInterposerDll;
    }

    public static File getDlssFgDllFile() {
        refreshBinaryScanIfNeeded();
        return cachedDlssFgDll;
    }

    public static boolean hasStreamlineInterposerDll() {
        refreshBinaryScanIfNeeded();
        return cachedInterposerDll != null;
    }

    public static boolean hasDlssFgDll() {
        refreshBinaryScanIfNeeded();
        return cachedDlssFgDll != null;
    }

    public static boolean isStreamlineInterposerActive() {
        refreshBinaryScanIfNeeded();
        return interposerLoadedInLwjgl && cachedInterposerDll != null;
    }

    /**
     * Returns {@code null} when Vulkan DLSS Super Resolution is unlocked and ready,
     * otherwise returns a concise ClickGUI lock badge reason.
     */
    public static String getDlssSrLockReason() {
        if (!isVulkan()) {
            return "Vulkan Only";
        }
        if (!isNvidiaRtx()) {
            return "RTX Only";
        }
        if (!hasDlssSrDll()) {
            return "DLSS DLL";
        }
        return null;
    }

    /**
     * Returns {@code null} when Experimental Vulkan DLSS Frame Generation is unlocked,
     * otherwise returns a concise ClickGUI lock badge reason.
     */
    public static String getDlssFgLockReason() {
        if (!isVulkan()) {
            return "Vulkan Only";
        }
        if (!isNvidiaRtx40Or50()) {
            return "RTX 40/50 Only";
        }
        if (!hasStreamlineInterposerDll() || !hasDlssFgDll()) {
            return "Streamline DLL";
        }
        if (!isStreamlineInterposerActive()) {
            return "FG JVM Arg";
        }
        return null;
    }

    public static File getDlssDirectory() {
        Minecraft mc = Minecraft.getInstance();
        File base = null;
        if (mc != null && mc.gameDirectory != null) {
            base = mc.gameDirectory;
        } else {
            try {
                Path gameDir = FabricLoader.getInstance().getGameDir();
                if (gameDir != null) {
                    base = gameDir.toFile();
                }
            } catch (Throwable ignored) {
            }
        }
        if (base == null) {
            base = new File(".");
        }
        File dir = new File(new File(base, StarClient.CONFIG_FOLDER), "dlss");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static boolean hasDlssDirFile(String fileName) {
        if (fileName == null || fileName.isEmpty()) {
            return false;
        }
        File f = new File(getDlssDirectory(), fileName);
        return f.isFile() && f.length() > 0L;
    }

    public static void openDlssFolder() {
        try {
            File dir = getDlssDirectory();
            PlatformCompat.openFile(dir);
            ToastNotificationManager.pushToast("upscaler:dlssdir", "DLSS Folder Opened",
                    dir.getAbsolutePath(), "DLL", 0xFF38BDF8, 3000L);
        } catch (Throwable t) {
            ToastNotificationManager.pushToast("upscaler:dlssdir", "DLSS Folder",
                    getDlssDirectory().getAbsolutePath(), "DLL", 0xFF38BDF8, 3000L);
        }
    }

    public static String getFrameGenJvmArg() {
        File interposer = new File(getDlssDirectory(), "sl.interposer.dll");
        String abs = interposer.getAbsolutePath();
        if (abs.indexOf(' ') >= 0) {
            return "-Dorg.lwjgl.vulkan.libname=config\\starclient\\dlss\\sl.interposer.dll";
        }
        return "-Dorg.lwjgl.vulkan.libname=" + abs;
    }

    private static File firstExisting(File... candidates) {
        for (File f : candidates) {
            if (f != null && f.isFile() && f.length() > 0L) {
                return f;
            }
        }
        return null;
    }

    private static File findNvidiaDriverNgxDlssStore() {
        // Auto-locate official NVIDIA driver NGX store on Windows when available
        Path ngxStore = Path.of("C:\\ProgramData\\NVIDIA\\NGX\\models\\dlss\\versions");
        try {
            if (Files.isDirectory(ngxStore)) {
                try (var stream = Files.walk(ngxStore, 4)) {
                    var found = stream
                            .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().equalsIgnoreCase("nvngx_dlss.bin"))
                            .sorted((a, b) -> b.toString().compareToIgnoreCase(a.toString()))
                            .findFirst();
                    if (found.isPresent()) {
                        return found.get().toFile();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
