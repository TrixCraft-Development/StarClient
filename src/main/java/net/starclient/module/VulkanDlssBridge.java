package net.starclient.module;

//? if >=26.3 {
/*
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
*/
//?} else {
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vulkan.VulkanCommandEncoder;
import com.mojang.blaze3d.vulkan.VulkanConst;
import com.mojang.blaze3d.vulkan.VulkanDevice;
import com.mojang.blaze3d.vulkan.VulkanGpuTexture;
import com.mojang.blaze3d.vulkan.VulkanGpuTextureView;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.starclient.StarClient;
import net.starclient.StartupOptimizer;
import net.starclient.mixin.GpuDeviceAccessor;
import net.starclient.mixin.VulkanGpuTextureAccessor;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationInfo;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;

import java.io.File;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure Java 25 Foreign Function &amp; Memory API ({@code java.lang.foreign}) bridge to
 * NVIDIA Streamline SDK v2.14.16 on Minecraft 26.2's {@link VulkanDevice}.
 * <p>
 * Follows the exact Streamline two-stage lifecycle required on Vulkan:
 * <ol>
 *   <li>{@link #initBeforeVulkanInstance()} runs before {@code vkCreateInstance} (from {@code VulkanBackendMixin})
 *       and invokes {@code slInit} with exact v2.14.16 {@code sl::Preferences} + FFM log callback.</li>
 *   <li>{@link #onVulkanDeviceCreated(GpuDevice)} runs right after {@code VkDevice} creation (before swapchain creation),
 *       binds {@code slSetVulkanInfo} when manual-hooking, queries {@code slIsFeatureSupported}, and resolves
 *       {@code slDLSSSetOptions}, {@code slDLSSGSetOptions}, {@code slReflexSetOptions}, and {@code slPCLSetMarker}.</li>
 * </ol>
 */
public final class VulkanDlssBridge {
    // Streamline v2.14.16 packed SDK version: (2 << 48) | (14 << 32) | (16 << 16) | 0xfedc
    private static final long SL_SDK_VERSION = (2L << 48) | (14L << 32) | (16L << 16) | 0xFEDCL;

    // Streamline Feature IDs (sl_core_types.h)
    private static final int SL_FEATURE_DLSS = 0;
    private static final int SL_FEATURE_REFLEX = 3;
    private static final int SL_FEATURE_PCL = 4;
    private static final int SL_FEATURE_DLSS_G = 1000;

    // Streamline BufferTypes (sl_core_types.h)
    private static final int SL_BUFFER_DEPTH = 0;
    private static final int SL_BUFFER_MOTION_VECTORS = 1;
    private static final int SL_BUFFER_HUDLESS_COLOR = 2;
    private static final int SL_BUFFER_SCALING_INPUT_COLOR = 3;
    private static final int SL_BUFFER_SCALING_OUTPUT_COLOR = 4;

    // Streamline ResourceLifecycle (sl_core_types.h)
    private static final int SL_LIFECYCLE_ONLY_VALID_NOW = 0;
    private static final int SL_LIFECYCLE_VALID_UNTIL_PRESENT = 1;
    private static final int SL_LIFECYCLE_VALID_UNTIL_EVALUATE = 2;

    // Streamline PCLMarker (sl_pcl.h)
    private static final int PCL_SIMULATION_START = 0;
    private static final int PCL_SIMULATION_END = 1;
    private static final int PCL_RENDER_SUBMIT_START = 2;
    private static final int PCL_RENDER_SUBMIT_END = 3;
    private static final int PCL_PRESENT_START = 4;
    private static final int PCL_PRESENT_END = 5;

    // PreferenceFlags (sl_core_types.h)
    private static final long PREF_DISABLE_CL_STATE_TRACKING = 1L << 0;
    private static final long PREF_USE_MANUAL_HOOKING = 1L << 2;
    private static final long PREF_USE_FRAME_BASED_TAGGING = 1L << 7;

    // VkImageLayout / VkImageUsage flags
    private static final int VK_IMAGE_LAYOUT_GENERAL = 1;
    private static final int VK_IMAGE_USAGE_STORAGE_BIT = 0x00000008;

    private static final ThreadLocal<Boolean> CREATING_STORAGE_TEXTURE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static volatile boolean slInitAttempted = false;
    private static volatile boolean skippedAtStartup = false;
    private static volatile boolean slInitialized = false;
    private static volatile boolean deviceBoundAttempted = false;
    private static volatile boolean streamlineBound = false;
    private static volatile boolean dlssFeatureSupported = false;
    private static volatile boolean frameGenSupported = false;
    private static volatile boolean reflexSupported = false;
    private static volatile boolean pclSupported = false;
    private static volatile String activeBackendDetail = "";

    private static Arena ffiArena;
    private static MemorySegment logCallbackStub;
    private static MemorySegment viewportHandleSeg;

    // Core API downcalls
    private static MethodHandle slInitFn;
    private static MethodHandle slShutdownFn;
    private static MethodHandle slSetVulkanInfoFn;
    private static MethodHandle slIsFeatureSupportedFn;
    private static MethodHandle slGetNewFrameTokenFn;
    private static MethodHandle slSetConstantsFn;
    private static MethodHandle slSetTagForFrameFn;
    private static MethodHandle slEvaluateFeatureFn;
    private static MethodHandle slGetFeatureFunctionFn;

    // Plugin feature downcalls resolved via slGetFeatureFunction
    private static MethodHandle slDlssSetOptionsFn;
    private static MethodHandle slDlssgSetOptionsFn;
    private static MethodHandle slDlssgGetStateFn;
    private static MethodHandle slReflexSetOptionsFn;
    private static MethodHandle slReflexSleepFn;
    private static MethodHandle slPclSetMarkerFn;

    // Active per-frame tracking for present() PCL markers & swapchain metadata
    private static VulkanDevice activeVulkanDevice;
    private static MemorySegment activeFrameToken;
    private static int frameSequence = 1;
    private static int lastSwapchainW = 1920;
    private static int lastSwapchainH = 1080;
    private static int lastSwapchainFormat = 44; // VK_FORMAT_B8G8R8A8_UNORM fallback
    private static int lastSwapchainCount = 3;

    private static boolean lastFgEnabled = false;
    private static boolean lastReflexEnabled = false;
    private static boolean activeFgThisFrame = false;
    private static int fgStatePollCounter = 0;
    private static int evalFailLogCounter = 0;

    private static final Matrix4f scratchInvProj = new Matrix4f();
    private static final Matrix4f scratchPrevClipToClip = new Matrix4f();
    private static final Matrix4f scratchViewRotInv = new Matrix4f();
    private static final Vector3f scratchRight = new Vector3f();
    private static final Vector3f scratchUp = new Vector3f();
    private static final Vector3f scratchFwd = new Vector3f();

    private VulkanDlssBridge() {
    }

    public static boolean isCreatingStorageTexture() {
        return Boolean.TRUE.equals(CREATING_STORAGE_TEXTURE.get());
    }

    public static void setCreatingStorageTexture(boolean creating) {
        CREATING_STORAGE_TEXTURE.set(creating ? Boolean.TRUE : Boolean.FALSE);
    }

    public static boolean isDlssSrReady() {
        return slInitialized && streamlineBound && dlssFeatureSupported && slDlssSetOptionsFn != null;
    }

    public static boolean wasSkippedAtStartup() {
        return skippedAtStartup;
    }

    public static boolean isDlssFgReady() {
        return isDlssSrReady()
                && frameGenSupported
                && slDlssgSetOptionsFn != null
                && UpscalerCapabilities.isStreamlineInterposerActive();
    }

    public static String getActiveDetail() {
        return activeBackendDetail;
    }

    public static void updateSwapchainInfo(int width, int height, int vkFormat, int imageCount) {
        if (width > 0) lastSwapchainW = width;
        if (height > 0) lastSwapchainH = height;
        if (vkFormat > 0) lastSwapchainFormat = vkFormat;
        if (imageCount > 0) lastSwapchainCount = imageCount;
    }

    /**
     * Stage 1: Called from {@code VulkanBackendMixin} BEFORE {@code vkCreateInstance}.
     * Loads {@code sl.interposer.dll} and executes {@code slInit(Preferences, kSDKVersion)}.
     */
    public static synchronized void initBeforeVulkanInstance() {
        if (slInitAttempted) {
            return;
        }
        slInitAttempted = true;

        if (!StartupOptimizer.shouldPreInitDlss()) {
            skippedAtStartup = true;
            StartupOptimizer.recordStreamlineSkipped();
            return;
        }

        long startNs = System.nanoTime();
        try {
            File interposer = UpscalerCapabilities.getInterposerDllFile();
            if (interposer == null || !interposer.isFile()) {
                return;
            }

            try {
                ffiArena = Arena.ofShared();
                Linker linker = Linker.nativeLinker();
                SymbolLookup slLookup = SymbolLookup.libraryLookup(interposer.toPath(), ffiArena);

                slInitFn = findHandle(linker, slLookup, "slInit",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
                slShutdownFn = findHandle(linker, slLookup, "slShutdown",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT));
                slSetVulkanInfoFn = findHandle(linker, slLookup, "slSetVulkanInfo",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                slIsFeatureSupportedFn = findHandle(linker, slLookup, "slIsFeatureSupported",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                slGetNewFrameTokenFn = findHandle(linker, slLookup, "slGetNewFrameToken",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                slSetConstantsFn = findHandle(linker, slLookup, "slSetConstants",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                slSetTagForFrameFn = findHandle(linker, slLookup, "slSetTagForFrame",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                slEvaluateFeatureFn = findHandle(linker, slLookup, "slEvaluateFeature",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                slGetFeatureFunctionFn = findHandle(linker, slLookup, "slGetFeatureFunction",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));

                if (slInitFn == null || slGetNewFrameTokenFn == null || slSetConstantsFn == null
                        || slSetTagForFrameFn == null || slEvaluateFeatureFn == null || slGetFeatureFunctionFn == null) {
                    StarClient.LOGGER.warn("[Resolution Scale] sl.interposer.dll is missing required Streamline core exports.");
                    return;
                }

                // Persistent upcall stub for Streamline diagnostic logs
                MethodHandle logTarget = MethodHandles.lookup().findStatic(
                        VulkanDlssBridge.class,
                        "onStreamlineLogMessage",
                        MethodType.methodType(void.class, int.class, MemorySegment.class)
                );
                logCallbackStub = linker.upcallStub(
                        logTarget,
                        FunctionDescriptor.ofVoid(ValueLayout.JAVA_INT, ValueLayout.ADDRESS),
                        ffiArena
                );

                // Build list of features matching DLLs present in config/starclient/dlss/
                List<Integer> features = new ArrayList<>();
                boolean interposerActive = UpscalerCapabilities.isStreamlineInterposerActive();
                if (UpscalerCapabilities.hasDlssDirFile("sl.dlss.dll") || UpscalerCapabilities.hasDlssSrDll()) {
                    features.add(SL_FEATURE_DLSS);
                }
                if (UpscalerCapabilities.hasDlssDirFile("sl.pcl.dll")) {
                    features.add(SL_FEATURE_PCL);
                }
                if (UpscalerCapabilities.hasDlssDirFile("sl.reflex.dll")) {
                    features.add(SL_FEATURE_REFLEX);
                }
                if (interposerActive && UpscalerCapabilities.hasDlssDirFile("sl.dlss_g.dll")) {
                    features.add(SL_FEATURE_DLSS_G);
                }
                if (features.isEmpty()) {
                    features.add(SL_FEATURE_DLSS);
                }

                File dlssDir = UpscalerCapabilities.getDlssDirectory();
                String dirAbs = dlssDir.getAbsolutePath();

                try (Arena scratch = Arena.ofConfined()) {
                    MemorySegment widePath = toUtf16(scratch, dirAbs);
                    MemorySegment pathArray = scratch.allocate(ValueLayout.ADDRESS);
                    pathArray.set(ValueLayout.ADDRESS, 0, widePath);

                    MemorySegment featuresArray = scratch.allocate(ValueLayout.JAVA_INT, features.size());
                    for (int i = 0; i < features.size(); i++) {
                        featuresArray.setAtIndex(ValueLayout.JAVA_INT, i, features.get(i));
                    }

                    MemorySegment engineVerCStr = toUtf8(scratch, "26.2");
                    MemorySegment projectIdCStr = toUtf8(scratch, "a0f57b54-1daf-4934-90ae-c4035c19df04");

                    // sl::Preferences (144 bytes, {1CA10965-BF8E-432B-8DA1-6716D879FB14}, version 1)
                    MemorySegment prefs = scratch.allocate(144L, 8L);
                    writeBaseStructure(prefs, 0x1CA10965, (short) 0xBF8E, (short) 0x432B,
                            new byte[]{(byte) 0x8D, (byte) 0xA1, 0x67, 0x16, (byte) 0xD8, 0x79, (byte) 0xFB, 0x14}, 1L);

                    long prefFlags = PREF_DISABLE_CL_STATE_TRACKING | PREF_USE_FRAME_BASED_TAGGING;
                    if (!interposerActive) {
                        prefFlags |= PREF_USE_MANUAL_HOOKING;
                    }

                    prefs.set(ValueLayout.JAVA_BYTE, 32L, (byte) 0);       // showConsole = false
                    prefs.set(ValueLayout.JAVA_INT, 36L, 1);               // logLevel = LogLevel::eDefault
                    prefs.set(ValueLayout.ADDRESS, 40L, pathArray);        // pathsToPlugins
                    prefs.set(ValueLayout.JAVA_INT, 48L, 1);               // numPathsToPlugins
                    prefs.set(ValueLayout.ADDRESS, 56L, widePath);         // pathToLogsAndData
                    prefs.set(ValueLayout.ADDRESS, 80L, logCallbackStub);  // logMessageCallback
                    prefs.set(ValueLayout.JAVA_LONG, 88L, prefFlags);      // flags
                    prefs.set(ValueLayout.ADDRESS, 96L, featuresArray);    // featuresToLoad
                    prefs.set(ValueLayout.JAVA_INT, 104L, features.size());// numFeaturesToLoad
                    prefs.set(ValueLayout.JAVA_INT, 108L, 0);              // applicationId = 0
                    prefs.set(ValueLayout.JAVA_INT, 112L, 0);              // engine = EngineType::eCustom
                    prefs.set(ValueLayout.ADDRESS, 120L, engineVerCStr);   // engineVersion
                    prefs.set(ValueLayout.ADDRESS, 128L, projectIdCStr);   // projectId
                    prefs.set(ValueLayout.JAVA_INT, 136L, 2);              // renderAPI = RenderAPI::eVulkan

                    int initRes = (int) slInitFn.invokeExact(prefs, SL_SDK_VERSION);
                    if (initRes == 0) {
                        slInitialized = true;
                        StarClient.LOGGER.info("[Resolution Scale] Streamline v2.14.16 slInit succeeded (interposerActive={}, features={}).",
                                interposerActive, features);
                    } else {
                        StarClient.LOGGER.warn("[Resolution Scale] Streamline slInit failed: {} (dlssDir={}).",
                                formatSlResult(initRes), dirAbs);
                    }
                }
            } catch (Throwable t) {
                StarClient.LOGGER.warn("[Resolution Scale] Streamline pre-init threw {}: {}",
                        t.getClass().getSimpleName(), t.getMessage());
            }
        } finally {
            StartupOptimizer.addStreamlineNs(System.nanoTime() - startNs);
        }
    }

    /**
     * Stage 2: Called from {@code VulkanBackendMixin} right after {@code createDevice} returns,
     * before swapchain creation.
     */
    public static synchronized void onVulkanDeviceCreated(GpuDevice gpuDevice) {
        if (!slInitialized || deviceBoundAttempted || gpuDevice == null) {
            return;
        }
        deviceBoundAttempted = true;
        long startNs = System.nanoTime();
        try {
            if (!(gpuDevice instanceof GpuDeviceAccessor acc) || !(acc.starclient$getBackend() instanceof VulkanDevice vkDev)) {
                return;
            }
            activeVulkanDevice = vkDev;

            String vendor = vkDev.getDeviceInfo() != null && vkDev.getDeviceInfo().vendorName() != null
                    ? vkDev.getDeviceInfo().vendorName().toLowerCase() : "";
            String devName = vkDev.getDeviceInfo() != null && vkDev.getDeviceInfo().name() != null
                    ? vkDev.getDeviceInfo().name().toLowerCase() : "";
            if (!vendor.contains("nvidia") && !devName.contains("nvidia") && !devName.contains("geforce") && !devName.contains("rtx")) {
                return;
            }

            Linker linker = Linker.nativeLinker();
            boolean interposerActive = UpscalerCapabilities.isStreamlineInterposerActive();

            try (Arena scratch = Arena.ofConfined()) {
                // In manual-hooking mode (without -Dorg.lwjgl.vulkan.libname=sl.interposer.dll), pass Vulkan handles explicitly
                if (!interposerActive && slSetVulkanInfoFn != null) {
                    MemorySegment vkInfo = scratch.allocate(96L, 8L);
                    writeBaseStructure(vkInfo, 0x0EED6FD5, (short) 0x82CD, (short) 0x43A9,
                            new byte[]{(byte) 0xBD, (byte) 0xB5, 0x47, (byte) 0xA5, (byte) 0xBA, 0x2F, 0x45, (byte) 0xD6}, 3L);
                    vkInfo.set(ValueLayout.ADDRESS, 32L, MemorySegment.ofAddress(vkDev.vkDevice().address()));
                    vkInfo.set(ValueLayout.ADDRESS, 40L, MemorySegment.ofAddress(vkDev.instance().vkInstance().address()));
                    vkInfo.set(ValueLayout.ADDRESS, 48L, MemorySegment.ofAddress(vkDev.vkDevice().getPhysicalDevice().address()));
                    vkInfo.set(ValueLayout.JAVA_INT, 56L, 0);
                    vkInfo.set(ValueLayout.JAVA_INT, 60L, vkDev.computeQueue().queueFamilyIndex());
                    vkInfo.set(ValueLayout.JAVA_INT, 64L, 0);
                    vkInfo.set(ValueLayout.JAVA_INT, 68L, vkDev.graphicsQueue().queueFamilyIndex());
                    vkInfo.set(ValueLayout.JAVA_INT, 72L, 0);
                    vkInfo.set(ValueLayout.JAVA_INT, 76L, 0);
                    vkInfo.set(ValueLayout.JAVA_BYTE, 80L, (byte) 0);

                    int vkRes = (int) slSetVulkanInfoFn.invokeExact(vkInfo);
                    if (vkRes != 0) {
                        StarClient.LOGGER.warn("[Resolution Scale] slSetVulkanInfo failed: {}", formatSlResult(vkRes));
                        return;
                    }
                }

                // AdapterInfo (56 bytes, {0677315F-A746-4492-9F42-CB6142C9C3D4}, version 1)
                MemorySegment adapterInfo = scratch.allocate(56L, 8L);
                writeBaseStructure(adapterInfo, 0x0677315F, (short) 0xA746, (short) 0x4492,
                        new byte[]{(byte) 0x9F, 0x42, (byte) 0xCB, 0x61, 0x42, (byte) 0xC9, (byte) 0xC3, (byte) 0xD4}, 1L);
                adapterInfo.set(ValueLayout.ADDRESS, 48L, MemorySegment.ofAddress(vkDev.vkDevice().getPhysicalDevice().address()));

                if (slIsFeatureSupportedFn != null) {
                    int srRes = (int) slIsFeatureSupportedFn.invokeExact(SL_FEATURE_DLSS, adapterInfo);
                    dlssFeatureSupported = (srRes == 0);
                    StarClient.LOGGER.info("[Resolution Scale] slIsFeatureSupported(DLSS) = {}", formatSlResult(srRes));

                    if (interposerActive) {
                        int pclRes = (int) slIsFeatureSupportedFn.invokeExact(SL_FEATURE_PCL, adapterInfo);
                        pclSupported = (pclRes == 0);
                        int rfRes = (int) slIsFeatureSupportedFn.invokeExact(SL_FEATURE_REFLEX, adapterInfo);
                        reflexSupported = (rfRes == 0);
                        int fgRes = (int) slIsFeatureSupportedFn.invokeExact(SL_FEATURE_DLSS_G, adapterInfo);
                        frameGenSupported = (fgRes == 0);
                        StarClient.LOGGER.info("[Resolution Scale] Features: PCL={}, Reflex={}, DLSS-G={}",
                                formatSlResult(pclRes), formatSlResult(rfRes), formatSlResult(fgRes));
                    }
                } else {
                    dlssFeatureSupported = true;
                }

                // Resolve plugin functions via slGetFeatureFunction
                slDlssSetOptionsFn = resolveFeatureFn(linker, scratch, SL_FEATURE_DLSS, "slDLSSSetOptions",
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                if (frameGenSupported) {
                    slDlssgSetOptionsFn = resolveFeatureFn(linker, scratch, SL_FEATURE_DLSS_G, "slDLSSGSetOptions",
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                    slDlssgGetStateFn = resolveFeatureFn(linker, scratch, SL_FEATURE_DLSS_G, "slDLSSGGetState",
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                }
                if (reflexSupported) {
                    slReflexSetOptionsFn = resolveFeatureFn(linker, scratch, SL_FEATURE_REFLEX, "slReflexSetOptions",
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                    slReflexSleepFn = resolveFeatureFn(linker, scratch, SL_FEATURE_REFLEX, "slReflexSleep",
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                }
                if (pclSupported) {
                    slPclSetMarkerFn = resolveFeatureFn(linker, scratch, SL_FEATURE_PCL, "slPCLSetMarker",
                            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                }
            }

            // Persistent ViewportHandle(0) (40 bytes, {171B6435-9B3C-4FC8-9994-FBE52569AAA4}, version 1)
            viewportHandleSeg = ffiArena.allocate(40L, 8L);
            writeBaseStructure(viewportHandleSeg, 0x171B6435, (short) 0x9B3C, (short) 0x4FC8,
                    new byte[]{(byte) 0x99, (byte) 0x94, (byte) 0xFB, (byte) 0xE5, 0x25, 0x69, (byte) 0xAA, (byte) 0xA4}, 1L);
            viewportHandleSeg.set(ValueLayout.JAVA_INT, 32L, 0);

            streamlineBound = dlssFeatureSupported && slDlssSetOptionsFn != null;
            activeBackendDetail = streamlineBound
                    ? (isDlssFgReady() ? "Streamline Vulkan (SR+FG)" : "Streamline Vulkan (SR)")
                    : "FSR 1.0 fallback";
            StarClient.LOGGER.info("[Resolution Scale] Vulkan device bound to Streamline: {} (dlssOpt={}, dlssgOpt={}, pcl={}, reflex={}).",
                    activeBackendDetail, slDlssSetOptionsFn != null, slDlssgSetOptionsFn != null,
                    slPclSetMarkerFn != null, slReflexSetOptionsFn != null);
        } catch (Throwable t) {
            StarClient.LOGGER.warn("[Resolution Scale] Failed binding Streamline to Vulkan device: {}", t.getMessage());
            streamlineBound = false;
        } finally {
            StartupOptimizer.addStreamlineNs(System.nanoTime() - startNs);
        }
    }

    /**
     * Stage 3: Evaluates Vulkan DLSS Super Resolution (and optionally DLSS-G Frame Generation)
     * directly against Minecraft 26.2's {@link VulkanGpuTexture} / {@link VulkanGpuTextureView} handles via FFM.
     *
     * @return {@code true} if DLSS populated {@code colorOutView}; {@code false} to fall back seamlessly to FSR 1.0.
     */
    public static boolean evaluateDlss(
            GpuTextureView colorInView,
            GpuTextureView depthInView,
            GpuTextureView motionInView,
            GpuTextureView colorOutView,
            int renderW, int renderH,
            int outW, int outH,
            Matrix4fc unjitteredProj,
            Matrix4fc clipToPrevClip,
            CameraRenderState camState,
            float jitterPixX, float jitterPixY,
            boolean reset,
            int dlssModeEnum,
            boolean frameGenEnabled) {
        if (!isDlssSrReady() || activeVulkanDevice == null || viewportHandleSeg == null) {
            return false;
        }
        if (!(colorInView instanceof VulkanGpuTextureView vkColorInView)
                || !(depthInView instanceof VulkanGpuTextureView vkDepthInView)
                || !(motionInView instanceof VulkanGpuTextureView vkMotionInView)
                || !(colorOutView instanceof VulkanGpuTextureView vkColorOutView)) {
            return false;
        }

        VulkanGpuTexture vkColorIn = vkColorInView.texture();
        VulkanGpuTexture vkDepthIn = vkDepthInView.texture();
        VulkanGpuTexture vkMotionIn = vkMotionInView.texture();
        VulkanGpuTexture vkColorOut = vkColorOutView.texture();
        if (vkColorIn == null || vkDepthIn == null || vkMotionIn == null || vkColorOut == null) {
            return false;
        }

        boolean wantFg = frameGenEnabled && isDlssFgReady()
                && slReflexSetOptionsFn != null && slReflexSleepFn != null;
        VulkanCommandEncoder enc = activeVulkanDevice.createCommandEncoder();

        try (Arena scratch = Arena.ofConfined()) {
            // Turn off DLSS-G before turning off Reflex when Frame Gen is no longer wanted
            if (!wantFg && lastFgEnabled) {
                disableFrameGenIfActive();
            }

            // Configure sl.reflex BEFORE requesting a frame token or sleeping so sl.dlss_g sees Reflex active on this frame
            if (slReflexSetOptionsFn != null && wantFg != lastReflexEnabled) {
                MemorySegment reflexOpts = scratch.allocate(48L, 8L);
                writeBaseStructure(reflexOpts, 0xF03AF81A, (short) 0x6D0B, (short) 0x4902,
                        new byte[]{(byte) 0xA6, 0x51, (byte) 0xC4, (byte) 0x96, 0x5E, 0x21, 0x54, 0x34}, 1L);
                reflexOpts.set(ValueLayout.JAVA_INT, 32L, wantFg ? 1 : 0); // eLowLatency : eOff
                int rfSetRes = (int) slReflexSetOptionsFn.invokeExact(reflexOpts);
                if (rfSetRes == 0) {
                    lastReflexEnabled = wantFg;
                }
            }
            if (wantFg && !lastReflexEnabled) {
                wantFg = false;
            }

            MemorySegment tokenPtr = scratch.allocate(ValueLayout.ADDRESS);
            int tokRes = (int) slGetNewFrameTokenFn.invokeExact(tokenPtr, MemorySegment.NULL);
            if (tokRes != 0) {
                logEvalError("slGetNewFrameToken", tokRes);
                return false;
            }
            MemorySegment frameToken = tokenPtr.get(ValueLayout.ADDRESS, 0);
            if (frameToken.equals(MemorySegment.NULL)) {
                return false;
            }
            activeFrameToken = frameToken;
            activeFgThisFrame = wantFg;

            if (wantFg && lastReflexEnabled && slReflexSleepFn != null) {
                int ignoredSleep = (int) slReflexSleepFn.invokeExact(frameToken);
            }

            if (slPclSetMarkerFn != null) {
                int ignoredPcl = (int) slPclSetMarkerFn.invokeExact(PCL_SIMULATION_START, frameToken);
                ignoredPcl = (int) slPclSetMarkerFn.invokeExact(PCL_SIMULATION_END, frameToken);
                ignoredPcl = (int) slPclSetMarkerFn.invokeExact(PCL_RENDER_SUBMIT_START, frameToken);
            }

            // 1. Set sl::Constants (456 bytes, {DCD35AD7-4E4A-4BAD-A90C-E0C49EB23AFE}, version 2)
            MemorySegment constants = scratch.allocate(456L, 8L);
            writeBaseStructure(constants, 0xDCD35AD7, (short) 0x4E4A, (short) 0x4BAD,
                    new byte[]{(byte) 0xA9, 0x0C, (byte) 0xE0, (byte) 0xC4, (byte) 0x9E, (byte) 0xB2, 0x3A, (byte) 0xFE}, 2L);

            scratchInvProj.set(unjitteredProj).invert();
            scratchPrevClipToClip.set(clipToPrevClip).invert();

            writeJomlAsSlRowMatrix(constants, 32L, unjitteredProj);        // cameraViewToClip
            writeJomlAsSlRowMatrix(constants, 96L, scratchInvProj);        // clipToCameraView
            writeIdentitySlMatrix(constants, 160L);                        // clipToLensClip
            writeJomlAsSlRowMatrix(constants, 224L, clipToPrevClip);       // clipToPrevClip
            writeJomlAsSlRowMatrix(constants, 288L, scratchPrevClipToClip);// prevClipToClip

            constants.set(ValueLayout.JAVA_FLOAT, 352L, jitterPixX);
            constants.set(ValueLayout.JAVA_FLOAT, 356L, jitterPixY);
            constants.set(ValueLayout.JAVA_FLOAT, 360L, 1.0F); // mvecScale.x (UV space)
            constants.set(ValueLayout.JAVA_FLOAT, 364L, 1.0F); // mvecScale.y
            constants.set(ValueLayout.JAVA_FLOAT, 368L, 0.0F); // pinholeOffset.x
            constants.set(ValueLayout.JAVA_FLOAT, 372L, 0.0F); // pinholeOffset.y

            constants.set(ValueLayout.JAVA_FLOAT, 376L, (float) camState.pos.x);
            constants.set(ValueLayout.JAVA_FLOAT, 380L, (float) camState.pos.y);
            constants.set(ValueLayout.JAVA_FLOAT, 384L, (float) camState.pos.z);

            // Derive basis vectors from viewRotationMatrix transpose (view->world)
            scratchViewRotInv.set(camState.viewRotationMatrix).transpose();
            scratchViewRotInv.transformDirection(scratchRight.set(1.0F, 0.0F, 0.0F)).normalize();
            scratchViewRotInv.transformDirection(scratchUp.set(0.0F, 1.0F, 0.0F)).normalize();
            scratchViewRotInv.transformDirection(scratchFwd.set(0.0F, 0.0F, -1.0F)).normalize();

            writeFloat3(constants, 388L, scratchUp);
            writeFloat3(constants, 400L, scratchRight);
            writeFloat3(constants, 412L, scratchFwd);

            float fovYRad = camState.projectionMatrix.m11() > 1e-5F
                    ? (float) (2.0 * Math.atan(1.0 / camState.projectionMatrix.m11()))
                    : (float) Math.toRadians(70.0);
            float aspect = Math.max(0.1F, (float) renderW / Math.max(1.0F, (float) renderH));

            constants.set(ValueLayout.JAVA_FLOAT, 424L, 0.05F);
            constants.set(ValueLayout.JAVA_FLOAT, 428L, Math.max(16.0F, camState.depthFar));
            constants.set(ValueLayout.JAVA_FLOAT, 432L, fovYRad);
            constants.set(ValueLayout.JAVA_FLOAT, 436L, aspect);
            constants.set(ValueLayout.JAVA_FLOAT, 440L, 0.0F); // motionVectorsInvalidValue

            boolean depthInverted = true;
            try {
                var devInfo = RenderSystem.getDevice() != null ? RenderSystem.getDevice().getDeviceInfo() : null;
                if (devInfo != null) {
                    depthInverted = devInfo.isZZeroToOne();
                }
            } catch (Throwable ignored) {
            }
            constants.set(ValueLayout.JAVA_BYTE, 444L, (byte) (depthInverted ? 1 : 0)); // depthInverted
            constants.set(ValueLayout.JAVA_BYTE, 445L, (byte) 1); // cameraMotionIncluded
            constants.set(ValueLayout.JAVA_BYTE, 446L, (byte) 0); // motionVectors3D = false (2D)
            constants.set(ValueLayout.JAVA_BYTE, 447L, (byte) (reset ? 1 : 0));
            constants.set(ValueLayout.JAVA_BYTE, 448L, (byte) 0); // orthographicProjection
            constants.set(ValueLayout.JAVA_BYTE, 449L, (byte) 0); // motionVectorsDilated
            constants.set(ValueLayout.JAVA_BYTE, 450L, (byte) 0); // motionVectorsJittered
            constants.set(ValueLayout.JAVA_FLOAT, 452L, 40.0F);   // minRelativeLinearDepthObjectSeparation

            int constRes = (int) slSetConstantsFn.invokeExact(constants, frameToken, viewportHandleSeg);
            if (constRes != 0) {
                logEvalError("slSetConstants", constRes);
                return false;
            }

            // 2. Set DLSSOptions via slDLSSSetOptions (88 bytes, {6AC826E4-4C61-4101-A92D-638D421057B8}, version 3)
            MemorySegment dlssOpts = scratch.allocate(88L, 8L);
            writeBaseStructure(dlssOpts, 0x6AC826E4, (short) 0x4C61, (short) 0x4101,
                    new byte[]{(byte) 0xA9, 0x2D, 0x63, (byte) 0x8D, 0x42, 0x10, 0x57, (byte) 0xB8}, 3L);
            dlssOpts.set(ValueLayout.JAVA_INT, 32L, dlssModeEnum);
            dlssOpts.set(ValueLayout.JAVA_INT, 36L, outW);
            dlssOpts.set(ValueLayout.JAVA_INT, 40L, outH);
            dlssOpts.set(ValueLayout.JAVA_FLOAT, 44L, 0.0F);
            dlssOpts.set(ValueLayout.JAVA_FLOAT, 48L, 1.0F); // preExposure
            dlssOpts.set(ValueLayout.JAVA_FLOAT, 52L, 1.0F); // exposureScale
            dlssOpts.set(ValueLayout.JAVA_BYTE, 56L, (byte) 0); // colorBuffersHDR = eFalse (RGBA8 UNORM world target)
            dlssOpts.set(ValueLayout.JAVA_BYTE, 57L, (byte) 0); // indicatorInvertAxisX
            dlssOpts.set(ValueLayout.JAVA_BYTE, 58L, (byte) 0); // indicatorInvertAxisY
            // presets @60..83 stay 0 (DLSSPreset::eDefault)
            dlssOpts.set(ValueLayout.JAVA_BYTE, 84L, (byte) 0); // useAutoExposure
            dlssOpts.set(ValueLayout.JAVA_BYTE, 85L, (byte) 0); // alphaUpscalingEnabled

            int optRes = (int) slDlssSetOptionsFn.invokeExact(viewportHandleSeg, dlssOpts);
            if (optRes != 0) {
                logEvalError("slDLSSSetOptions", optRes);
                return false;
            }

            // 3. Configure DLSS-G options if available
            int colorFmt = VulkanConst.toVk(vkColorOut.getFormat());
            int depthFmt = VulkanConst.toVk(vkDepthIn.getFormat());
            int mvecFmt = VulkanConst.toVk(vkMotionIn.getFormat());

            if (slDlssgSetOptionsFn != null && (wantFg || lastFgEnabled)) {
                MemorySegment fgOpts = scratch.allocate(120L, 8L);
                writeBaseStructure(fgOpts, 0xFAC5F1CB, (short) 0x2DFD, (short) 0x4F36,
                        new byte[]{(byte) 0xA1, (byte) 0xE6, 0x3A, (byte) 0x9E, (byte) 0x86, 0x52, 0x56, (byte) 0xC5}, 5L);
                fgOpts.set(ValueLayout.JAVA_INT, 32L, wantFg ? 1 : 0); // DLSSGMode::eOn : eOff
                fgOpts.set(ValueLayout.JAVA_INT, 36L, 1);              // 2x multiplier
                fgOpts.set(ValueLayout.JAVA_INT, 40L, 0);              // flags
                fgOpts.set(ValueLayout.JAVA_INT, 44L, renderW);
                fgOpts.set(ValueLayout.JAVA_INT, 48L, renderH);
                fgOpts.set(ValueLayout.JAVA_INT, 52L, Math.max(2, lastSwapchainCount));
                fgOpts.set(ValueLayout.JAVA_INT, 56L, renderW);
                fgOpts.set(ValueLayout.JAVA_INT, 60L, renderH);
                fgOpts.set(ValueLayout.JAVA_INT, 64L, lastSwapchainW > 0 ? lastSwapchainW : outW);
                fgOpts.set(ValueLayout.JAVA_INT, 68L, lastSwapchainH > 0 ? lastSwapchainH : outH);
                fgOpts.set(ValueLayout.JAVA_INT, 72L, lastSwapchainFormat > 0 ? lastSwapchainFormat : colorFmt);
                fgOpts.set(ValueLayout.JAVA_INT, 76L, mvecFmt);
                fgOpts.set(ValueLayout.JAVA_INT, 80L, depthFmt);
                fgOpts.set(ValueLayout.JAVA_INT, 84L, colorFmt);
                fgOpts.set(ValueLayout.JAVA_INT, 88L, 0);
                fgOpts.set(ValueLayout.JAVA_BYTE, 104L, (byte) 2); // bReserved15 = Boolean::eInvalid
                fgOpts.set(ValueLayout.JAVA_INT, 108L, 0);         // eBlockPresentingClientQueue
                fgOpts.set(ValueLayout.JAVA_BYTE, 112L, (byte) 0); // enableUserInterfaceRecomposition = false
                fgOpts.set(ValueLayout.JAVA_FLOAT, 116L, 0.0F);

                int fgOptRes = (int) slDlssgSetOptionsFn.invokeExact(viewportHandleSeg, fgOpts);
                if (fgOptRes == 0) {
                    lastFgEnabled = wantFg;
                    if (wantFg && slDlssgGetStateFn != null && (fgStatePollCounter++ % 120 == 0)) {
                        MemorySegment fgState = scratch.allocate(88L, 8L);
                        writeBaseStructure(fgState, 0xCC8AC8E1, (short) 0xA179, (short) 0x44F5,
                                new byte[]{(byte) 0x97, (byte) 0xFA, (byte) 0xE7, 0x41, 0x12, (byte) 0xF9, (byte) 0xBC, 0x61}, 4L);
                        int stRes = (int) slDlssgGetStateFn.invokeExact(viewportHandleSeg, fgState, fgOpts);
                        if (stRes == 0) {
                            int statusFlags = fgState.get(ValueLayout.JAVA_INT, 40L);
                            if (statusFlags != 0) {
                                StarClient.LOGGER.warn("[Resolution Scale] DLSS-G status flags=0x{} (numFramesPresented={}).",
                                        Integer.toHexString(statusFlags), fgState.get(ValueLayout.JAVA_INT, 48L));
                            }
                        }
                    }
                } else {
                    logEvalError("slDLSSGSetOptions", fgOptRes);
                }
            }

            // 4. Record Streamline evaluation into a transient VkCommandBuffer scheduled in-order on VulkanCommandEncoder
            VkCommandBuffer cmdBuf = enc.allocateAndBeginTransientCommandBuffer();
            try (MemoryStack vkStack = MemoryStack.stackPush()) {
                VulkanCommandEncoder.memoryBarrier(cmdBuf, vkStack);
            }
            MemorySegment cmdPtr = MemorySegment.ofAddress(cmdBuf.address());

            MemorySegment resColorIn = buildVulkanResource(scratch, vkColorIn, vkColorInView, renderW, renderH, false);
            MemorySegment resDepthIn = buildVulkanResource(scratch, vkDepthIn, vkDepthInView, renderW, renderH, false);
            MemorySegment resMotionIn = buildVulkanResource(scratch, vkMotionIn, vkMotionInView, renderW, renderH, false);
            MemorySegment resColorOut = buildVulkanResource(scratch, vkColorOut, vkColorOutView, outW, outH, true);

            int numTags = wantFg ? 5 : 4;
            MemorySegment tagArray = scratch.allocate(64L * numTags, 8L);
            writeResourceTag(tagArray, 0, resDepthIn, SL_BUFFER_DEPTH, SL_LIFECYCLE_VALID_UNTIL_PRESENT, renderW, renderH);
            writeResourceTag(tagArray, 1, resMotionIn, SL_BUFFER_MOTION_VECTORS, SL_LIFECYCLE_VALID_UNTIL_PRESENT, renderW, renderH);
            writeResourceTag(tagArray, 2, resColorIn, SL_BUFFER_SCALING_INPUT_COLOR, SL_LIFECYCLE_VALID_UNTIL_EVALUATE, renderW, renderH);
            writeResourceTag(tagArray, 3, resColorOut, SL_BUFFER_SCALING_OUTPUT_COLOR, SL_LIFECYCLE_VALID_UNTIL_PRESENT, outW, outH);
            if (wantFg) {
                writeResourceTag(tagArray, 4, resColorOut, SL_BUFFER_HUDLESS_COLOR, SL_LIFECYCLE_VALID_UNTIL_PRESENT, outW, outH);
            }

            int tagRes = (int) slSetTagForFrameFn.invokeExact(frameToken, viewportHandleSeg, tagArray, numTags, cmdPtr);
            if (tagRes != 0) {
                VK12.vkEndCommandBuffer(cmdBuf);
                enc.execute(cmdBuf);
                logEvalError("slSetTagForFrame", tagRes);
                return false;
            }

            MemorySegment inputsArray = scratch.allocate(ValueLayout.ADDRESS);
            inputsArray.set(ValueLayout.ADDRESS, 0, viewportHandleSeg);

            int evalRes = (int) slEvaluateFeatureFn.invokeExact(SL_FEATURE_DLSS, frameToken, inputsArray, 1, cmdPtr);

            try (MemoryStack vkStack = MemoryStack.stackPush()) {
                VulkanCommandEncoder.memoryBarrier(cmdBuf, vkStack);
            }
            VK12.vkEndCommandBuffer(cmdBuf);
            enc.execute(cmdBuf);

            if (slPclSetMarkerFn != null) {
                int ignoredPclEnd = (int) slPclSetMarkerFn.invokeExact(PCL_RENDER_SUBMIT_END, frameToken);
            }

            if (evalRes != 0) {
                logEvalError("slEvaluateFeature(DLSS)", evalRes);
                return false;
            }
            return true;
        } catch (Throwable t) {
            if ((evalFailLogCounter++ % 180) == 0) {
                StarClient.LOGGER.warn("[Resolution Scale] DLSS evaluation exception: {}", t.getMessage());
            }
            return false;
        }
    }

    public static void onBeforePresent() {
        if (activeFrameToken == null) {
            if (lastFgEnabled) {
                disableFrameGenIfActive();
            }
            return;
        }
        if (slPclSetMarkerFn == null) {
            return;
        }
        try {
            int ignoredPcl = (int) slPclSetMarkerFn.invokeExact(PCL_PRESENT_START, activeFrameToken);
        } catch (Throwable ignored) {
        }
    }

    public static void onAfterPresent() {
        MemorySegment tok = activeFrameToken;
        activeFrameToken = null;
        activeFgThisFrame = false;
        if (tok == null) {
            return;
        }
        try {
            if (slPclSetMarkerFn != null) {
                int ignoredPcl = (int) slPclSetMarkerFn.invokeExact(PCL_PRESENT_END, tok);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void disableFrameGenIfActive() {
        if (!slInitialized || viewportHandleSeg == null) {
            lastFgEnabled = false;
            lastReflexEnabled = false;
            activeFgThisFrame = false;
            return;
        }
        try (Arena scratch = Arena.ofConfined()) {
            if (lastFgEnabled && slDlssgSetOptionsFn != null) {
                MemorySegment fgOpts = scratch.allocate(120L, 8L);
                writeBaseStructure(fgOpts, 0xFAC5F1CB, (short) 0x2DFD, (short) 0x4F36,
                        new byte[]{(byte) 0xA1, (byte) 0xE6, 0x3A, (byte) 0x9E, (byte) 0x86, 0x52, 0x56, (byte) 0xC5}, 5L);
                fgOpts.set(ValueLayout.JAVA_INT, 32L, 0); // eOff
                fgOpts.set(ValueLayout.JAVA_INT, 36L, 1); // numFramesToGenerate must stay >= 1 even when turning eOff
                fgOpts.set(ValueLayout.JAVA_BYTE, 104L, (byte) 2); // bReserved15 = Boolean::eInvalid
                int ignoredFgOff = (int) slDlssgSetOptionsFn.invokeExact(viewportHandleSeg, fgOpts);
                lastFgEnabled = false;
            }
            if (lastReflexEnabled && slReflexSetOptionsFn != null) {
                MemorySegment reflexOpts = scratch.allocate(48L, 8L);
                writeBaseStructure(reflexOpts, 0xF03AF81A, (short) 0x6D0B, (short) 0x4902,
                        new byte[]{(byte) 0xA6, 0x51, (byte) 0xC4, (byte) 0x96, 0x5E, 0x21, 0x54, 0x34}, 1L);
                reflexOpts.set(ValueLayout.JAVA_INT, 32L, 0); // eOff
                int ignoredRfOff = (int) slReflexSetOptionsFn.invokeExact(reflexOpts);
                lastReflexEnabled = false;
            }
        } catch (Throwable ignored) {
        }
        activeFgThisFrame = false;
    }

    /**
     * Called when Resolution Scale module is toggled off — turns off DLSS-G/Reflex options cleanly
     * without tearing down Streamline (since Streamline is process-wide around {@code vkCreateInstance}).
     */
    public static void onResolutionScaleDisabled() {
        disableFrameGenIfActive();
        activeFrameToken = null;
        if (!slInitialized || viewportHandleSeg == null || slDlssSetOptionsFn == null) {
            return;
        }
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment dlssOpts = scratch.allocate(88L, 8L);
            writeBaseStructure(dlssOpts, 0x6AC826E4, (short) 0x4C61, (short) 0x4101,
                    new byte[]{(byte) 0xA9, 0x2D, 0x63, (byte) 0x8D, 0x42, 0x10, 0x57, (byte) 0xB8}, 3L);
            dlssOpts.set(ValueLayout.JAVA_INT, 32L, 0); // DLSSMode::eOff
            int ignoredDlssOff = (int) slDlssSetOptionsFn.invokeExact(viewportHandleSeg, dlssOpts);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Full shutdown called only on game exit ({@code GameRenderer.close}).
     */
    public static synchronized void shutdown() {
        onResolutionScaleDisabled();
        if (slInitialized && slShutdownFn != null) {
            try {
                int ignoredShutdown = (int) slShutdownFn.invokeExact();
            } catch (Throwable ignored) {
            }
        }
        slInitialized = false;
        streamlineBound = false;
        dlssFeatureSupported = false;
        frameGenSupported = false;
        reflexSupported = false;
        pclSupported = false;
        activeBackendDetail = "";
        activeVulkanDevice = null;
        viewportHandleSeg = null;
        if (ffiArena != null) {
            try {
                ffiArena.close();
            } catch (Throwable ignored) {
            }
            ffiArena = null;
        }
    }

    // Backwards-compatible alias
    public static void dispose() {
        onResolutionScaleDisabled();
    }

    private static MemorySegment buildVulkanResource(
            Arena scratch,
            VulkanGpuTexture tex,
            VulkanGpuTextureView view,
            int width,
            int height,
            boolean isStorageOutput) {
        // sl::Resource (112 bytes, {3A9D70CF-2418-4B72-8391-13F8721C7261}, version 1)
        MemorySegment res = scratch.allocate(112L, 8L);
        writeBaseStructure(res, 0x3A9D70CF, (short) 0x2418, (short) 0x4B72,
                new byte[]{(byte) 0x83, (byte) 0x91, 0x13, (byte) 0xF8, 0x72, 0x1C, 0x72, 0x61}, 1L);

        long devMem = 0L;
        try {
            long alloc = ((VulkanGpuTextureAccessor) (Object) tex).starclient$getVmaAllocation();
            if (alloc != 0L && activeVulkanDevice != null) {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    VmaAllocationInfo info = VmaAllocationInfo.calloc(stack);
                    Vma.vmaGetAllocationInfo(activeVulkanDevice.vma(), alloc, info);
                    devMem = info.deviceMemory();
                }
            }
        } catch (Throwable ignored) {
        }

        int vkFmt = VulkanConst.toVk(tex.getFormat());
        int vkUsage = VulkanConst.textureUsageToVk(tex.usage(), tex.getFormat());
        if (isStorageOutput) {
            vkUsage |= VK_IMAGE_USAGE_STORAGE_BIT;
        }

        res.set(ValueLayout.JAVA_BYTE, 32L, (byte) 0); // ResourceType::eTex2d
        res.set(ValueLayout.ADDRESS, 40L, MemorySegment.ofAddress(tex.vkImage()));
        res.set(ValueLayout.ADDRESS, 48L, devMem != 0L ? MemorySegment.ofAddress(devMem) : MemorySegment.NULL);
        res.set(ValueLayout.ADDRESS, 56L, MemorySegment.ofAddress(view.vkImageView()));
        res.set(ValueLayout.JAVA_INT, 64L, VK_IMAGE_LAYOUT_GENERAL);
        res.set(ValueLayout.JAVA_INT, 68L, width);
        res.set(ValueLayout.JAVA_INT, 72L, height);
        res.set(ValueLayout.JAVA_INT, 76L, vkFmt);
        res.set(ValueLayout.JAVA_INT, 80L, Math.max(1, tex.getMipLevels()));
        res.set(ValueLayout.JAVA_INT, 84L, 1); // arrayLayers
        res.set(ValueLayout.JAVA_LONG, 88L, 0L); // gpuVirtualAddress
        res.set(ValueLayout.JAVA_INT, 96L, 0); // flags
        res.set(ValueLayout.JAVA_INT, 100L, vkUsage);
        return res;
    }

    private static void writeResourceTag(
            MemorySegment tagArray,
            int index,
            MemorySegment resourceSeg,
            int bufferType,
            int lifecycle,
            int width,
            int height) {
        long base = 64L * index;
        // sl::ResourceTag (64 bytes, {4C6A5AAD-B445-496C-87FF-1AF3845BE653}, version 1)
        MemorySegment tagSlice = tagArray.asSlice(base, 64L);
        writeBaseStructure(tagSlice, 0x4C6A5AAD, (short) 0xB445, (short) 0x496C,
                new byte[]{(byte) 0x87, (byte) 0xFF, 0x1A, (byte) 0xF3, (byte) 0x84, 0x5B, (byte) 0xE6, 0x53}, 1L);
        tagSlice.set(ValueLayout.ADDRESS, 32L, resourceSeg);
        tagSlice.set(ValueLayout.JAVA_INT, 40L, bufferType);
        tagSlice.set(ValueLayout.JAVA_INT, 44L, lifecycle);
        tagSlice.set(ValueLayout.JAVA_INT, 48L, 0);      // Extent.top
        tagSlice.set(ValueLayout.JAVA_INT, 52L, 0);      // Extent.left
        tagSlice.set(ValueLayout.JAVA_INT, 56L, width);  // Extent.width
        tagSlice.set(ValueLayout.JAVA_INT, 60L, height); // Extent.height
    }

    private static MethodHandle resolveFeatureFn(
            Linker linker,
            Arena scratch,
            int feature,
            String fnName,
            FunctionDescriptor desc) {
        try {
            MemorySegment nameCStr = toUtf8(scratch, fnName);
            MemorySegment outPtr = scratch.allocate(ValueLayout.ADDRESS);
            int res = (int) slGetFeatureFunctionFn.invokeExact(feature, nameCStr, outPtr);
            if (res == 0) {
                MemorySegment addr = outPtr.get(ValueLayout.ADDRESS, 0);
                if (!addr.equals(MemorySegment.NULL)) {
                    return linker.downcallHandle(addr, desc);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static MethodHandle findHandle(Linker linker, SymbolLookup lookup, String name, FunctionDescriptor desc) {
        return lookup.find(name).map(addr -> linker.downcallHandle(addr, desc)).orElse(null);
    }

    private static void writeBaseStructure(
            MemorySegment seg,
            int data1,
            short data2,
            short data3,
            byte[] data4,
            long structVersion) {
        seg.set(ValueLayout.JAVA_LONG, 0L, 0L); // next = NULL
        seg.set(ValueLayout.JAVA_INT, 8L, data1);
        seg.set(ValueLayout.JAVA_SHORT, 12L, data2);
        seg.set(ValueLayout.JAVA_SHORT, 14L, data3);
        for (int i = 0; i < 8; i++) {
            seg.set(ValueLayout.JAVA_BYTE, 16L + i, data4[i]);
        }
        seg.set(ValueLayout.JAVA_LONG, 24L, structVersion);
    }

    /**
     * Writes a JOML column-major matrix into Streamline's {@code sl::float4x4} (4 row-major rows for row-vector mul).
     */
    private static void writeJomlAsSlRowMatrix(MemorySegment seg, long off, Matrix4fc m) {
        seg.set(ValueLayout.JAVA_FLOAT, off,       m.m00());
        seg.set(ValueLayout.JAVA_FLOAT, off + 4L,  m.m01());
        seg.set(ValueLayout.JAVA_FLOAT, off + 8L,  m.m02());
        seg.set(ValueLayout.JAVA_FLOAT, off + 12L, m.m03());
        seg.set(ValueLayout.JAVA_FLOAT, off + 16L, m.m10());
        seg.set(ValueLayout.JAVA_FLOAT, off + 20L, m.m11());
        seg.set(ValueLayout.JAVA_FLOAT, off + 24L, m.m12());
        seg.set(ValueLayout.JAVA_FLOAT, off + 28L, m.m13());
        seg.set(ValueLayout.JAVA_FLOAT, off + 32L, m.m20());
        seg.set(ValueLayout.JAVA_FLOAT, off + 36L, m.m21());
        seg.set(ValueLayout.JAVA_FLOAT, off + 40L, m.m22());
        seg.set(ValueLayout.JAVA_FLOAT, off + 44L, m.m23());
        seg.set(ValueLayout.JAVA_FLOAT, off + 48L, m.m30());
        seg.set(ValueLayout.JAVA_FLOAT, off + 52L, m.m31());
        seg.set(ValueLayout.JAVA_FLOAT, off + 56L, m.m32());
        seg.set(ValueLayout.JAVA_FLOAT, off + 60L, m.m33());
    }

    private static void writeIdentitySlMatrix(MemorySegment seg, long off) {
        for (int i = 0; i < 16; i++) {
            seg.set(ValueLayout.JAVA_FLOAT, off + i * 4L, (i % 5 == 0) ? 1.0F : 0.0F);
        }
    }

    private static void writeFloat3(MemorySegment seg, long off, Vector3f v) {
        seg.set(ValueLayout.JAVA_FLOAT, off, v.x);
        seg.set(ValueLayout.JAVA_FLOAT, off + 4L, v.y);
        seg.set(ValueLayout.JAVA_FLOAT, off + 8L, v.z);
    }

    private static MemorySegment toUtf16(Arena arena, String s) {
        char[] chars = s.toCharArray();
        MemorySegment seg = arena.allocate((long) (chars.length + 1) * 2L, 2L);
        for (int i = 0; i < chars.length; i++) {
            seg.set(ValueLayout.JAVA_CHAR, (long) i * 2L, chars[i]);
        }
        seg.set(ValueLayout.JAVA_CHAR, (long) chars.length * 2L, '\0');
        return seg;
    }

    private static MemorySegment toUtf8(Arena arena, String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        MemorySegment seg = arena.allocate(bytes.length + 1L, 1L);
        MemorySegment.copy(bytes, 0, seg, ValueLayout.JAVA_BYTE, 0L, bytes.length);
        seg.set(ValueLayout.JAVA_BYTE, bytes.length, (byte) 0);
        return seg;
    }

    @SuppressWarnings("unused")
    private static void onStreamlineLogMessage(int logType, MemorySegment msgPtr) {
        try {
            if (msgPtr == null || msgPtr.equals(MemorySegment.NULL)) {
                return;
            }
            String msg = msgPtr.reinterpret(2048L).getString(0L, StandardCharsets.UTF_8).trim();
            if (msg.isEmpty()) {
                return;
            }
            if (logType == 2) { // eError
                StarClient.LOGGER.warn("[Streamline ERROR] {}", msg);
            } else if (logType == 1) { // eWarn
                StarClient.LOGGER.warn("[Streamline WARN] {}", msg);
            } else {
                StarClient.LOGGER.info("[Streamline] {}", msg);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void logEvalError(String step, int code) {
        if ((evalFailLogCounter++ % 180) == 0) {
            StarClient.LOGGER.warn("[Resolution Scale] {} failed: {} (falling back to FSR 1.0).", step, formatSlResult(code));
        }
    }

    private static String formatSlResult(int code) {
        String name = switch (code) {
            case 0 -> "eOk";
            case 1 -> "eErrorIO";
            case 2 -> "eErrorDriverOutOfDate";
            case 3 -> "eErrorOSOutOfDate";
            case 4 -> "eErrorOSDisabledHWS";
            case 5 -> "eErrorDeviceNotCreated";
            case 6 -> "eErrorNoSupportedAdapterFound";
            case 7 -> "eErrorAdapterNotSupported";
            case 8 -> "eErrorNoPlugins";
            case 9 -> "eErrorVulkanAPI";
            case 10 -> "eErrorDXGIAPI";
            case 11 -> "eErrorD3DAPI";
            case 12 -> "eErrorNRDAPI";
            case 13 -> "eErrorNVAPI";
            case 14 -> "eErrorReflexAPI";
            case 15 -> "eErrorNGXFailed";
            case 16 -> "eErrorJSONParsing";
            case 17 -> "eErrorMissingProxy";
            case 18 -> "eErrorMissingResourceState";
            case 19 -> "eErrorInvalidIntegration";
            case 20 -> "eErrorMissingInputParameter";
            case 21 -> "eErrorNotInitialized";
            case 22 -> "eErrorComputeFailed";
            case 23 -> "eErrorInitNotCalled";
            case 24 -> "eErrorExceptionHandler";
            case 25 -> "eErrorInvalidParameter";
            case 26 -> "eErrorMissingConstants";
            case 27 -> "eErrorDuplicatedConstants";
            case 28 -> "eErrorMissingOrInvalidAPI";
            case 29 -> "eErrorCommonConstantsMissing";
            case 30 -> "eErrorUnsupportedInterface";
            case 31 -> "eErrorFeatureMissing";
            case 32 -> "eErrorFeatureNotSupported";
            case 33 -> "eErrorFeatureMissingHooks";
            case 34 -> "eErrorFeatureFailedToLoad";
            case 35 -> "eErrorFeatureWrongPriority";
            case 36 -> "eErrorFeatureMissingDependency";
            case 37 -> "eErrorFeatureManagerInvalidState";
            case 38 -> "eErrorInvalidState";
            case 39 -> "eWarnOutOfVRAM";
            default -> "Unknown";
        };
        return name + "(" + code + ")";
    }
}
