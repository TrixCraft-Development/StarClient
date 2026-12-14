package net.starclient.module;

//? if >=26.3 {
/*
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
*/
//?} else {
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
//?}
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.mixin.RenderTargetAccessor;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.ModeSetting;
import net.starclient.setting.NumberSetting;
import org.joml.Matrix4f;
import org.joml.Vector4fc;

import java.lang.reflect.Method;

/**
 * Backend-aware 3D Resolution Scaling &amp; Upscaling engine for Star Client.
 * <p>
 * Supports:
 * <ul>
 *   <li>Cross-backend <b>FSR 1.0 (EASU + RCAS)</b>, <b>CAS Sharp</b>, <b>Linear</b>, and <b>Nearest</b>
 *       on both OpenGL and Vulkan (compatible with Sodium &amp; Distant Horizons).</li>
 *   <li><b>Vulkan DLSS Super Resolution</b> &amp; <b>Experimental DLSS Frame Generation</b> on NVIDIA RTX
 *       via Java 25 FFM ({@link VulkanDlssBridge}) with Halton(2, 3) sub-pixel jitter and
 *       camera-reprojection Motion Vectors.</li>
 * </ul>
 */
public final class ResolutionScaleState {
    public static final String UPSCALER_FSR1 = "FSR 1.0 (EASU + RCAS)";
    public static final String UPSCALER_CAS = "CAS Sharp";
    public static final String UPSCALER_LINEAR = "Linear (Smooth)";
    public static final String UPSCALER_NEAREST = "Nearest (Crisp)";
    public static final String UPSCALER_DLSS = "DLSS Super Resolution";

    private static Module module;

    private static ModeSetting sMode;
    private static NumberSetting sFixedScalePct;
    private static NumberSetting sTargetFps;
    private static NumberSetting sMinScalePct;
    private static NumberSetting sMaxScalePct;
    private static ModeSetting sUpscaler;
    private static NumberSetting sSharpness;
    private static ModeSetting sDlssQuality;
    private static BooleanSetting sDlssFrameGen;
    private static BooleanSetting sPauseWithIris;
    private static BooleanSetting sActionOpenDlssFolder;
    private static BooleanSetting sActionCopyFgArg;

    // Quantized scale state (5% steps: 50..100) to prevent CrossFrameResourcePool/VRAM thrashing
    private static volatile int activeScalePercent = 100;
    private static double smoothedFps = 120.0;
    private static int tickCounter = 0;
    private static long lastScaleChangeMs = 0L;
    private static volatile boolean disposeRequested = false;
    private static boolean dlssRestartToastShown = false;

    // Iris shaderpack detection (cached reflection, refreshed at 2 Hz)
    private static final boolean HAS_IRIS = checkMod("iris");
    private static boolean irisReflectionAttempted = false;
    private static Method irisGetInstanceMethod = null;
    private static Method irisIsShaderInUseMethod = null;
    private static long lastIrisPollMs = 0L;
    private static volatile boolean pausedForIris = false;

    // Persistent scaled GPU render target (render thread only)
    private static TextureTarget scaledTarget = null;
    private static int scaledTargetW = 0;
    private static int scaledTargetH = 0;
    private static GpuFormat scaledTargetFormat = null;
    //? if >=26.3 {
    /*
    private static GpuFormat scaledTargetDepthFormat = null;
    */
    //?}

    // Saved native target backing state during active world swap
    private static boolean swapActive = false;
    private static int savedNativeW = 0;
    private static int savedNativeH = 0;
    private static GpuFormat savedNativeFormat = GpuFormat.RGBA8_UNORM;
    private static GpuTexture savedColorTex = null;
    private static GpuTextureView savedColorView = null;
    private static GpuTexture savedDepthTex = null;
    private static GpuTextureView savedDepthView = null;
    private static int lastReportedScaledW = 0;
    private static int lastReportedScaledH = 0;

    // Halton(2, 3) sub-pixel jitter & camera reprojection state for Vulkan DLSS
    private static int jitterFrameIndex = 0;
    private static boolean jitterAppliedThisFrame = false;
    private static float savedProjM20 = 0.0F;
    private static float savedProjM21 = 0.0F;
    private static float currentJitterUvX = 0.0F;
    private static float currentJitterUvY = 0.0F;
    private static boolean hasPrevCameraMatrices = false;
    private static final Matrix4f curUnjitteredProj = new Matrix4f();
    private static final Matrix4f prevProj = new Matrix4f();
    private static final Matrix4f prevViewRot = new Matrix4f();
    private static final Matrix4f prevViewProjTranslated = new Matrix4f();
    private static final Matrix4f curViewProj = new Matrix4f();
    private static final Matrix4f invCurViewProj = new Matrix4f();
    private static final Matrix4f clipToPrevClip = new Matrix4f();
    private static double prevCamX = Double.NaN;
    private static double prevCamY = Double.NaN;
    private static double prevCamZ = Double.NaN;
    private static boolean dlssEvaluatedLastFrame = false;
    private static boolean dlssFgEvaluatedLastFrame = false;

    private ResolutionScaleState() {
    }

    public static void setModule(Module mod) {
        module = mod;
    }

    public static Module getModule() {
        return module;
    }

    public static void bindSettings() {
        if (module == null) return;
        sMode = modeSetting("Mode");
        sFixedScalePct = numSetting("Fixed Scale (%)");
        sTargetFps = numSetting("Target FPS");
        sMinScalePct = numSetting("Min Scale (%)");
        sMaxScalePct = numSetting("Max Scale (%)");
        sUpscaler = modeSetting("Upscaler");
        sSharpness = numSetting("Sharpness");
        sDlssQuality = modeSetting("DLSS Quality");
        sDlssFrameGen = boolSetting("DLSS Frame Generation (Experimental)");
        sPauseWithIris = boolSetting("Pause with Iris Shaders");
        sActionOpenDlssFolder = boolSetting("Open DLSS Folder");
        sActionCopyFgArg = boolSetting("Copy Frame Gen JVM Arg");
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled() && module.canUse();
    }

    public static void requestDispose() {
        disposeRequested = true;
        activeScalePercent = 100;
        hasPrevCameraMatrices = false;
    }

    public static void onClientTick(Minecraft client) {
        if (sActionOpenDlssFolder != null && sActionOpenDlssFolder.getValue()) {
            sActionOpenDlssFolder.setValue(false);
            UpscalerCapabilities.openDlssFolder();
        }
        if (sActionCopyFgArg != null && sActionCopyFgArg.getValue()) {
            sActionCopyFgArg.setValue(false);
            String jvmArg = UpscalerCapabilities.getFrameGenJvmArg();
            if (client != null && client.keyboardHandler != null) {
                client.keyboardHandler.setClipboard(jvmArg);
            }
            ToastNotificationManager.pushToast("upscaler:fgarg", "Copied Frame Gen JVM Arg",
                    jvmArg, "JVM", 0xFF38BDF8, 3500L);
        }

        boolean dlssSelectedNow = isEnabled()
                && ((sUpscaler != null && UPSCALER_DLSS.equals(sUpscaler.getValue()))
                    || (sDlssFrameGen != null && sDlssFrameGen.getValue()));
        if (dlssSelectedNow && VulkanDlssBridge.wasSkippedAtStartup()) {
            if (!dlssRestartToastShown) {
                dlssRestartToastShown = true;
                ToastNotificationManager.pushToast("upscaler:dlss_restart", "Restart Required for DLSS",
                        "Restart Minecraft to initialize NVIDIA Streamline/DLSS", "DLSS", 0xFFFACC15, 5000L);
            }
        } else if (!dlssSelectedNow) {
            dlssRestartToastShown = false;
        }

        if (!isEnabled()) {
            activeScalePercent = 100;
            pausedForIris = false;
            lastReportedScaledW = 0;
            lastReportedScaledH = 0;
            hasPrevCameraMatrices = false;
            dlssEvaluatedLastFrame = false;
            dlssFgEvaluatedLastFrame = false;
            VulkanDlssBridge.disableFrameGenIfActive();
            if (disposeRequested || scaledTarget != null) {
                disposeRequested = false;
                dispose();
            }
            return;
        }
        disposeRequested = false;

        pollIrisStateIfNeeded();

        if (pausedForIris || client == null || client.level == null) {
            VulkanDlssBridge.disableFrameGenIfActive();
        }

        if ("Fixed Scale".equals(getMode())) {
            activeScalePercent = snapStep5((int) Math.round(readNum(sFixedScalePct, 80.0)), 50, 100);
            return;
        }

        if (isDlssActiveForScaling()) {
            int qualityPct = resolveDlssQualityScalePercent();
            if (qualityPct > 0) {
                activeScalePercent = qualityPct;
                return;
            }
        }

        if (client == null || client.level == null || !client.isWindowActive() || client.gui.screen() != null) {
            int maxPct = getClampedMaxScale();
            if (activeScalePercent < maxPct && (System.currentTimeMillis() - lastScaleChangeMs) >= 750L) {
                activeScalePercent = Math.min(maxPct, activeScalePercent + 5);
                lastScaleChangeMs = System.currentTimeMillis();
            }
            return;
        }

        // Auto Dynamic mode
        int minPct = getClampedMinScale();
        int maxPct = Math.max(minPct, getClampedMaxScale());
        activeScalePercent = Math.clamp(activeScalePercent, minPct, maxPct);

        if (PerformanceState.isEnabled() && PerformanceState.isFrameTimeGovernorEnabled()) {
            return; // Coordinated exclusively by FrameTimeGovernor
        }

        tickCounter++;
        if ((tickCounter & 3) != 0) {
            return; // 5 Hz sampling
        }

        int currentFps = client.getFps();
        if (currentFps <= 0) {
            return;
        }
        smoothedFps = smoothedFps * 0.72 + currentFps * 0.28;

        long now = System.currentTimeMillis();
        if (now - lastScaleChangeMs < 1500L) {
            return;
        }

        double targetFps = Math.clamp(readNum(sTargetFps, 60.0), 30.0, 240.0);
        if (smoothedFps < targetFps * 0.88 && activeScalePercent > minPct) {
            int step = smoothedFps < targetFps * 0.65 ? 10 : 5;
            activeScalePercent = Math.max(minPct, snapStep5(activeScalePercent - step, minPct, maxPct));
            lastScaleChangeMs = now;
        } else if (smoothedFps > targetFps * 1.12 && activeScalePercent < maxPct) {
            activeScalePercent = Math.min(maxPct, snapStep5(activeScalePercent + 5, minPct, maxPct));
            lastScaleChangeMs = now;
        }
    }

    public static boolean isDlssActiveForScaling() {
        return isEnabled()
                && !pausedForIris
                && sUpscaler != null
                && UPSCALER_DLSS.equals(sUpscaler.getValue())
                && UpscalerCapabilities.getDlssSrLockReason() == null;
    }

    public static boolean shouldScaleThisFrame() {
        if (!isEnabled() || pausedForIris) {
            return false;
        }
        if (isDlssActiveForScaling()) {
            return true; // DLAA (100%) still executes DLSS AA pass
        }
        return activeScalePercent < 100;
    }

    public static boolean isSwapActive() {
        return swapActive;
    }

    public static boolean beginScaledWorldRender(RenderTarget mainTarget, Vector4fc clearColor, CameraRenderState camState) {
        if (swapActive || mainTarget == null || !shouldScaleThisFrame()) {
            return false;
        }

        RenderTargetAccessor acc = (RenderTargetAccessor) mainTarget;
        int nativeW = acc.starclient$getWidth();
        int nativeH = acc.starclient$getHeight();
        GpuTexture nativeColor = acc.starclient$getColorTexture();
        GpuTextureView nativeColorView = acc.starclient$getColorTextureView();
        GpuTexture nativeDepth = acc.starclient$getDepthTexture();
        GpuTextureView nativeDepthView = acc.starclient$getDepthTextureView();
        GpuFormat format = acc.starclient$getFormat();

        if (nativeW < 128 || nativeH < 128 || nativeColor == null || nativeColorView == null) {
            return false;
        }

        boolean dlssMode = isDlssActiveForScaling();
        int pct = dlssMode ? Math.clamp(activeScalePercent, 50, 100) : Math.clamp(activeScalePercent, 50, 95);
        int targetW = ensureEven(Math.max(64, Math.round(nativeW * (pct / 100.0F))), nativeW);
        int targetH = ensureEven(Math.max(64, Math.round(nativeH * (pct / 100.0F))), nativeH);
        if (!dlssMode && targetW >= nativeW && targetH >= nativeH) {
            return false;
        }

        try {
            GpuFormat targetFmt = format != null ? format : GpuFormat.RGBA8_UNORM;
            //? if >=26.3 {
            /*
            GpuFormat depthFmt = acc.starclient$getDepthFormat();
            if (!ensureScaledTarget(targetW, targetH, mainTarget.hasDepth(), targetFmt, depthFmt)) {
                return false;
            }
            */
            //?} else {
            if (!ensureScaledTarget(targetW, targetH, mainTarget.useDepth, targetFmt)) {
                return false;
            }
            //?}
            if (scaledTarget == null || scaledTarget.getColorTexture() == null || scaledTarget.getColorTextureView() == null) {
                return false;
            }

            savedNativeW = nativeW;
            savedNativeH = nativeH;
            savedNativeFormat = targetFmt;
            savedColorTex = nativeColor;
            savedColorView = nativeColorView;
            savedDepthTex = nativeDepth;
            savedDepthView = nativeDepthView;

            RenderTargetAccessor scaledAcc = (RenderTargetAccessor) scaledTarget;
            acc.starclient$setWidth(scaledTargetW);
            acc.starclient$setHeight(scaledTargetH);
            acc.starclient$setColorTexture(scaledAcc.starclient$getColorTexture());
            acc.starclient$setColorTextureView(scaledAcc.starclient$getColorTextureView());
            acc.starclient$setDepthTexture(scaledAcc.starclient$getDepthTexture());
            acc.starclient$setDepthTextureView(scaledAcc.starclient$getDepthTextureView());

            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                    scaledTarget.getColorTexture(),
                    clearColor,
                    scaledTarget.getDepthTexture(),
                    0.0D
            );

            jitterAppliedThisFrame = false;
            if (camState != null && camState.projectionMatrix != null) {
                curUnjitteredProj.set(camState.projectionMatrix);
                if (dlssMode) {
                    jitterFrameIndex = (jitterFrameIndex + 1) & 15;
                    float jx = halton(jitterFrameIndex + 1, 2) - 0.5F;
                    float jy = halton(jitterFrameIndex + 1, 3) - 0.5F;
                    float clipJx = (jx * 2.0F) / Math.max(1, scaledTargetW);
                    float clipJy = (jy * 2.0F) / Math.max(1, scaledTargetH);

                    savedProjM20 = camState.projectionMatrix.m20();
                    savedProjM21 = camState.projectionMatrix.m21();
                    camState.projectionMatrix.m20(savedProjM20 + clipJx);
                    camState.projectionMatrix.m21(savedProjM21 + clipJy);
                    currentJitterUvX = clipJx * 0.5F;
                    currentJitterUvY = clipJy * 0.5F;
                    jitterAppliedThisFrame = true;
                }
            }

            lastReportedScaledW = scaledTargetW;
            lastReportedScaledH = scaledTargetH;
            swapActive = true;
            return true;
        } catch (Throwable t) {
            restoreProjectionJitterIfNeeded(camState);
            restoreSavedFields(acc);
            clearSavedRefs();
            swapActive = false;
            return false;
        }
    }

    public static void endScaledWorldRender(RenderTarget mainTarget, boolean blitToNative, CameraRenderState camState) {
        if (!swapActive) {
            return;
        }
        restoreProjectionJitterIfNeeded(camState);
        try {
            if (mainTarget != null) {
                restoreSavedFields((RenderTargetAccessor) mainTarget);
            }
            if (blitToNative && savedColorView != null && scaledTarget != null && scaledTarget.getColorTextureView() != null) {
                if (tryEvaluateVulkanDlss(camState)) {
                    return;
                }
                dlssEvaluatedLastFrame = false;
                dlssFgEvaluatedLastFrame = false;
                runSpatialUpscale(
                        scaledTarget.getColorTextureView(),
                        scaledTargetW, scaledTargetH,
                        savedColorView,
                        savedNativeW, savedNativeH,
                        savedNativeFormat
                );
            }
        } catch (Throwable ignored) {
        } finally {
            clearSavedRefs();
            swapActive = false;
        }
    }

    private static boolean tryEvaluateVulkanDlss(CameraRenderState camState) {
        if (!isDlssActiveForScaling() || !VulkanDlssBridge.isDlssSrReady()) {
            return false;
        }
        if (camState == null || camState.projectionMatrix == null || camState.viewRotationMatrix == null
                || camState.pos == null || scaledTarget.getDepthTextureView() == null) {
            return false;
        }

        boolean reset = !hasPrevCameraMatrices
                || Double.isNaN(prevCamX)
                || (Math.abs(camState.pos.x - prevCamX) + Math.abs(camState.pos.y - prevCamY) + Math.abs(camState.pos.z - prevCamZ)) > 8.0;

        curViewProj.set(curUnjitteredProj).mul(camState.viewRotationMatrix);
        invCurViewProj.set(curViewProj).invert();

        if (hasPrevCameraMatrices && !reset) {
            float dx = (float) (camState.pos.x - prevCamX);
            float dy = (float) (camState.pos.y - prevCamY);
            float dz = (float) (camState.pos.z - prevCamZ);
            prevViewProjTranslated.set(prevProj).mul(prevViewRot).translate(dx, dy, dz);
        } else {
            prevViewProjTranslated.set(curViewProj);
        }
        clipToPrevClip.set(prevViewProjTranslated).mul(invCurViewProj);

        boolean zeroToOne = false;
        try {
            var dev = RenderSystem.getDevice();
            if (dev != null && dev.getDeviceInfo() != null) {
                zeroToOne = dev.getDeviceInfo().isZZeroToOne();
            }
        } catch (Throwable ignored) {
        }

        TextureTarget mvTarget = UpscalerPipelines.generateMotionVectors(
                scaledTarget.getDepthTextureView(),
                scaledTargetW, scaledTargetH,
                invCurViewProj,
                prevViewProjTranslated,
                currentJitterUvX, currentJitterUvY,
                zeroToOne,
                reset
        );

        prevProj.set(curUnjitteredProj);
        prevViewRot.set(camState.viewRotationMatrix);
        prevCamX = camState.pos.x;
        prevCamY = camState.pos.y;
        prevCamZ = camState.pos.z;
        hasPrevCameraMatrices = true;

        if (mvTarget == null || mvTarget.getColorTextureView() == null) {
            return false;
        }

        TextureTarget dlssOut = UpscalerPipelines.ensureDlssOutputTarget(savedNativeW, savedNativeH, savedNativeFormat);
        if (dlssOut == null || dlssOut.getColorTextureView() == null) {
            return false;
        }

        boolean wantFg = sDlssFrameGen != null && sDlssFrameGen.getValue()
                && UpscalerCapabilities.getDlssFgLockReason() == null;
        if (!wantFg) {
            VulkanDlssBridge.disableFrameGenIfActive();
        }
        float jxPix = (currentJitterUvX * 2.0F) * scaledTargetW * 0.5F;
        float jyPix = (currentJitterUvY * 2.0F) * scaledTargetH * 0.5F;

        boolean ok = VulkanDlssBridge.evaluateDlss(
                scaledTarget.getColorTextureView(),
                scaledTarget.getDepthTextureView(),
                mvTarget.getColorTextureView(),
                dlssOut.getColorTextureView(),
                scaledTargetW, scaledTargetH,
                savedNativeW, savedNativeH,
                curUnjitteredProj,
                clipToPrevClip,
                camState,
                jxPix, jyPix,
                reset,
                resolveDlssSdkModeOrdinal(scaledTargetW, scaledTargetH, savedNativeW, savedNativeH),
                wantFg
        );
        if (!ok) {
            return false;
        }

        dlssEvaluatedLastFrame = true;
        dlssFgEvaluatedLastFrame = wantFg && VulkanDlssBridge.isDlssFgReady();
        UpscalerPipelines.blitSimple(dlssOut.getColorTextureView(), savedColorView, FilterMode.NEAREST);
        return true;
    }

    private static void runSpatialUpscale(GpuTextureView srcView, int srcW, int srcH,
                                          GpuTextureView dstView, int dstW, int dstH,
                                          GpuFormat fmt) {
        String upscaler = getEffectiveUpscaler();
        float sharpness = (float) Math.clamp(readNum(sSharpness, 0.35), 0.0, 1.0);
        if (UPSCALER_NEAREST.equals(upscaler)) {
            UpscalerPipelines.blitSimple(srcView, dstView, FilterMode.NEAREST);
        } else if (UPSCALER_LINEAR.equals(upscaler)) {
            UpscalerPipelines.blitSimple(srcView, dstView, FilterMode.LINEAR);
        } else if (UPSCALER_CAS.equals(upscaler)) {
            UpscalerPipelines.blitCas(srcView, srcW, srcH, dstView, dstW, dstH, sharpness);
        } else {
            // Default: FSR 1.0 (EASU + RCAS)
            UpscalerPipelines.blitFsr1(srcView, srcW, srcH, dstView, dstW, dstH, fmt, sharpness);
        }
    }

    private static void restoreProjectionJitterIfNeeded(CameraRenderState camState) {
        if (jitterAppliedThisFrame && camState != null && camState.projectionMatrix != null) {
            camState.projectionMatrix.m20(savedProjM20);
            camState.projectionMatrix.m21(savedProjM21);
        }
        jitterAppliedThisFrame = false;
    }

    public static void forceRestoreIfActive(GameRenderer renderer) {
        if (swapActive && renderer != null) {
            CameraRenderState cam = renderer.gameRenderState() != null && renderer.gameRenderState().levelRenderState != null
                    ? renderer.gameRenderState().levelRenderState.cameraRenderState
                    : null;
            endScaledWorldRender(renderer.mainRenderTarget(), false, cam);
        }
    }

    public static void dispose() {
        if (swapActive) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gameRenderer != null) {
                forceRestoreIfActive(mc.gameRenderer);
            } else {
                clearSavedRefs();
                swapActive = false;
            }
        }
        if (scaledTarget != null) {
            try {
                scaledTarget.destroyBuffers();
            } catch (Throwable ignored) {
            }
            scaledTarget = null;
        }
        UpscalerPipelines.dispose();
        VulkanDlssBridge.onResolutionScaleDisabled();
        scaledTargetW = 0;
        scaledTargetH = 0;
        scaledTargetFormat = null;
        lastReportedScaledW = 0;
        lastReportedScaledH = 0;
        hasPrevCameraMatrices = false;
    }

    public static int getActiveScalePercent() {
        return isEnabled() ? activeScalePercent : 100;
    }

    public static boolean isDlssFrameGenActive() {
        return isEnabled() && dlssFgEvaluatedLastFrame && VulkanDlssBridge.isDlssFgReady();
    }

    public static boolean isGovernorControllable() {
        if (!isEnabled() || pausedForIris) {
            return false;
        }
        if (!"Auto Dynamic".equals(getMode())) {
            return false;
        }
        return !isDlssActiveForScaling() || resolveDlssQualityScalePercent() < 0;
    }

    public static int getMinScalePercent() {
        return getClampedMinScale();
    }

    public static int getMaxScalePercent() {
        int minPct = getClampedMinScale();
        return Math.max(minPct, getClampedMaxScale());
    }

    public static boolean stepScaleByGovernor(int deltaPct, long cooldownMs) {
        if (!isGovernorControllable() || deltaPct == 0) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - lastScaleChangeMs < cooldownMs) {
            return false;
        }
        int minPct = getMinScalePercent();
        int maxPct = getMaxScalePercent();
        int next = snapStep5(activeScalePercent + deltaPct, minPct, maxPct);
        if (next == activeScalePercent) {
            return false;
        }
        activeScalePercent = next;
        lastScaleChangeMs = now;
        return true;
    }

    public static int getScaledWidth() {
        return scaledTargetW;
    }

    public static int getScaledHeight() {
        return scaledTargetH;
    }

    public static String getEffectiveUpscaler() {
        if (sUpscaler == null) {
            return UPSCALER_FSR1;
        }
        String raw = sUpscaler.getValue();
        if (UPSCALER_DLSS.equals(raw) && UpscalerCapabilities.getDlssSrLockReason() != null) {
            return UPSCALER_FSR1;
        }
        return raw;
    }

    public static String getStatusSummary() {
        if (!isEnabled()) {
            return "Off";
        }
        if (pausedForIris) {
            return "Paused (Iris)";
        }
        if (dlssEvaluatedLastFrame) {
            String fgTag = dlssFgEvaluatedLastFrame ? "+FG" : "";
            return "DLSS " + activeScalePercent + "%" + fgTag;
        }
        if (sUpscaler != null && UPSCALER_DLSS.equals(sUpscaler.getValue()) && VulkanDlssBridge.wasSkippedAtStartup()) {
            return "DLSS (Restart Req)";
        }
        String upShort = switch (getEffectiveUpscaler()) {
            case UPSCALER_CAS -> "CAS";
            case UPSCALER_LINEAR -> "Linear";
            case UPSCALER_NEAREST -> "Nearest";
            case UPSCALER_DLSS -> "DLSS->FSR1";
            default -> "FSR 1.0";
        };
        if (activeScalePercent >= 100) {
            return upShort + " 100%";
        }
        if (lastReportedScaledW > 0 && lastReportedScaledH > 0) {
            return upShort + " " + activeScalePercent + "% (" + lastReportedScaledW + "x" + lastReportedScaledH + ")";
        }
        return upShort + " " + activeScalePercent + "%";
    }

    private static int resolveDlssQualityScalePercent() {
        String q = sDlssQuality != null ? sDlssQuality.getValue() : "Quality (67%)";
        if (q.startsWith("DLAA")) return 100;
        if (q.startsWith("Ultra")) return 77;
        if (q.startsWith("Quality")) return 67;
        if (q.startsWith("Balanced")) return 58;
        if (q.startsWith("Performance")) return 50;
        return -1; // Auto Dynamic
    }

    private static int resolveDlssSdkModeOrdinal(int renderW, int renderH, int outW, int outH) {
        double ratio = (outW > 0 && outH > 0)
                ? Math.min((double) renderW / outW, (double) renderH / outH)
                : (activeScalePercent / 100.0);
        // NVIDIA NGX rejects DLAA (6) with 0xbad00005 if RenderSubrect is below ~99.2% of native output.
        if (ratio >= 0.992) return 6; // DLAA (native 100%)
        if (ratio >= 0.65) return 3;  // MaxQuality (supports 65%..99%, incl. Ultra Quality & 95% dynamic)
        if (ratio >= 0.56) return 2;  // Balanced
        return 1; // MaxPerformance
    }

    private static float halton(int index, int base) {
        float result = 0.0F;
        float f = 1.0F / base;
        int i = index;
        while (i > 0) {
            result += f * (i % base);
            i /= base;
            f /= base;
        }
        return result;
    }

    //? if >=26.3 {
    /*
    private static boolean ensureScaledTarget(int width, int height, boolean useDepth, GpuFormat format, GpuFormat depthFormat) {
        GpuFormat desiredDepth = useDepth ? (depthFormat != null ? depthFormat : GpuFormat.D32_FLOAT) : null;
        if (scaledTarget != null
                && scaledTargetW == width
                && scaledTargetH == height
                && scaledTargetFormat == format
                && scaledTargetDepthFormat == desiredDepth
                && scaledTarget.hasDepth() == useDepth) {
            return true;
        }
        if (scaledTarget != null) {
            if (scaledTargetFormat == format && scaledTargetDepthFormat == desiredDepth && scaledTarget.hasDepth() == useDepth) {
                scaledTarget.resize(width, height);
                scaledTargetW = scaledTarget.width;
                scaledTargetH = scaledTarget.height;
                return true;
            }
            scaledTarget.destroyBuffers();
            scaledTarget = null;
        }
        scaledTarget = new TextureTarget("starclient_res_scale", width, height, format, desiredDepth);
        scaledTargetW = scaledTarget.width;
        scaledTargetH = scaledTarget.height;
        scaledTargetFormat = format;
        scaledTargetDepthFormat = desiredDepth;
        return true;
    }
    */
    //?} else {
    private static boolean ensureScaledTarget(int width, int height, boolean useDepth, GpuFormat format) {
        if (scaledTarget != null
                && scaledTargetW == width
                && scaledTargetH == height
                && scaledTargetFormat == format
                && scaledTarget.useDepth == useDepth) {
            return true;
        }
        if (scaledTarget != null) {
            if (scaledTargetFormat == format && scaledTarget.useDepth == useDepth) {
                scaledTarget.resize(width, height);
                scaledTargetW = scaledTarget.width;
                scaledTargetH = scaledTarget.height;
                return true;
            }
            scaledTarget.destroyBuffers();
            scaledTarget = null;
        }
        scaledTarget = new TextureTarget("starclient_res_scale", width, height, useDepth, format);
        scaledTargetW = scaledTarget.width;
        scaledTargetH = scaledTarget.height;
        scaledTargetFormat = format;
        return true;
    }
    //?}

    private static void restoreSavedFields(RenderTargetAccessor acc) {
        if (acc == null || savedColorTex == null) {
            return;
        }
        acc.starclient$setWidth(savedNativeW);
        acc.starclient$setHeight(savedNativeH);
        acc.starclient$setColorTexture(savedColorTex);
        acc.starclient$setColorTextureView(savedColorView);
        acc.starclient$setDepthTexture(savedDepthTex);
        acc.starclient$setDepthTextureView(savedDepthView);
    }

    private static void clearSavedRefs() {
        savedNativeW = 0;
        savedNativeH = 0;
        savedColorTex = null;
        savedColorView = null;
        savedDepthTex = null;
        savedDepthView = null;
    }

    private static void pollIrisStateIfNeeded() {
        if (!HAS_IRIS || !readBool(sPauseWithIris, true)) {
            pausedForIris = false;
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastIrisPollMs < 500L) {
            return;
        }
        lastIrisPollMs = now;
        try {
            if (!irisReflectionAttempted) {
                irisReflectionAttempted = true;
                Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisGetInstanceMethod = apiClass.getMethod("getInstance");
                irisIsShaderInUseMethod = apiClass.getMethod("isShaderPackInUse");
            }
            if (irisGetInstanceMethod != null && irisIsShaderInUseMethod != null) {
                Object api = irisGetInstanceMethod.invoke(null);
                pausedForIris = api != null && Boolean.TRUE.equals(irisIsShaderInUseMethod.invoke(api));
                return;
            }
        } catch (Throwable ignored) {
        }
        pausedForIris = false;
    }

    private static String getMode() {
        return sMode != null ? sMode.getValue() : "Auto Dynamic";
    }

    private static int getClampedMinScale() {
        return snapStep5((int) Math.round(readNum(sMinScalePct, 65.0)), 50, 95);
    }

    private static int getClampedMaxScale() {
        return snapStep5((int) Math.round(readNum(sMaxScalePct, 100.0)), 60, 100);
    }

    private static int snapStep5(int val, int min, int max) {
        int snapped = Math.round(val / 5.0F) * 5;
        return Math.clamp(snapped, min, max);
    }

    private static int ensureEven(int v, int maxBound) {
        int clamped = Math.min(maxBound, Math.max(64, v));
        return (clamped & ~1) >= 64 ? (clamped & ~1) : clamped;
    }

    private static boolean checkMod(String id) {
        try {
            return FabricLoader.getInstance().isModLoaded(id);
        } catch (Throwable t) {
            return false;
        }
    }

    private static BooleanSetting boolSetting(String name) {
        return module != null && module.getSetting(name) instanceof BooleanSetting bs ? bs : null;
    }

    private static NumberSetting numSetting(String name) {
        return module != null && module.getSetting(name) instanceof NumberSetting ns ? ns : null;
    }

    private static ModeSetting modeSetting(String name) {
        return module != null && module.getSetting(name) instanceof ModeSetting ms ? ms : null;
    }

    private static boolean readBool(BooleanSetting s, boolean fallback) {
        return s != null ? s.getValue() : fallback;
    }

    private static double readNum(NumberSetting s, double fallback) {
        return s != null ? s.getValue() : fallback;
    }
}
