package net.starclient.module;

//? if >=26.4 {
/*
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.starclient.StarClient;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryStack;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class UpscalerPipelines {
    private static final Identifier VERT_QUAD_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "upscale_quad");
    private static final Identifier FRAG_EASU_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "fsr_easu");
    private static final Identifier FRAG_RCAS_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "fsr_rcas");
    private static final Identifier FRAG_CAS_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "cas_upscale");
    private static final Identifier FRAG_MV_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "motion_vectors");

    private static final ShaderSource CLASSPATH_SHADER_SOURCE = new ShaderSource() {
        @Override
        public String getShader(Identifier id, ShaderType type) {
            String ext = type == ShaderType.VERTEX ? ".vsh" : ".fsh";
            String path = "assets/" + id.getNamespace() + "/shaders/core/" + id.getPath() + ext;
            try (InputStream is = UpscalerPipelines.class.getClassLoader().getResourceAsStream(path)) {
                if (is != null) {
                    return adaptGlslForSpirv(new String(is.readAllBytes(), StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
            return null;
        }

        @Override
        public ShaderSource.CachedIncludeSource getInclude(Identifier id) {
            return null;
        }

        @Override
        public void close() {
        }
    };

    private static String adaptGlslForSpirv(String src) {
        if (src == null) return null;
        String adapted = src.replace("\r\n", "\n");
        if (!adapted.contains("GL_ARB_separate_shader_objects")) {
            adapted = adapted.replace("#version 330", "#version 330\n#extension GL_ARB_separate_shader_objects : require");
        }
        adapted = adapted.replace("gl_VertexID", "gl_VertexIndex");
        adapted = adapted.replaceAll("(?m)^out vec2 texCoord;", "layout(location = 0) out vec2 texCoord;");
        adapted = adapted.replaceAll("(?m)^in vec2 texCoord;", "layout(location = 0) in vec2 texCoord;");
        adapted = adapted.replaceAll("(?m)^out vec4 fragColor;", "layout(location = 0) out vec4 fragColor;");
        return adapted;
    }

    private static boolean initAttempted = false;
    private static boolean shadersReady = false;
    private static boolean motionPipelineReady = false;

    private static RenderPipeline fsrEasuPipeline;
    private static RenderPipeline fsrRcasPipeline;
    private static RenderPipeline casPipeline;

    private static final Map<GpuFormat, CompiledRenderPipeline> FSR_EASU_COMPILED = new ConcurrentHashMap<>();
    private static final Map<GpuFormat, CompiledRenderPipeline> FSR_RCAS_COMPILED = new ConcurrentHashMap<>();
    private static final Map<GpuFormat, CompiledRenderPipeline> CAS_COMPILED = new ConcurrentHashMap<>();
    private static final Set<String> FAILED_COMPILES = ConcurrentHashMap.newKeySet();
    private static final RenderPassLayout MOTION_LAYOUT = RenderPassLayout.simple("starclient_mv", GpuFormat.RG16_FLOAT, 1);
    private static CompiledRenderPipeline motionVectorCompiled;

    private static GpuBuffer upscaleParamsUbo;
    private static GpuBuffer motionParamsUbo;

    private static TextureTarget easuIntermediateTarget;
    private static int easuW, easuH;
    private static GpuFormat easuFmt;

    private static TextureTarget motionVectorTarget;
    private static int mvW, mvH;

    private static TextureTarget dlssOutputTarget;
    private static int dlssOutW, dlssOutH;
    private static GpuFormat dlssOutFmt;

    private UpscalerPipelines() {
    }

    public static void ensureInitialized() {
        if (initAttempted) {
            return;
        }
        initAttempted = true;
        try {
            GpuDevice device = RenderSystem.getDevice();
            PipelineBuilder builder = RenderSystem.getPipelineBuilder();
            if (device == null || builder == null) {
                initAttempted = false;
                return;
            }

            BindGroupLayout upscaleLayout = BindGroupLayout.builder()
                    .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("UpscaleParams", UniformType.UNIFORM_BUFFER)
                    .build();

            fsrEasuPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/fsr_easu"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_EASU_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            fsrRcasPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/fsr_rcas"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_RCAS_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            casPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/cas_upscale"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_CAS_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            RenderPassLayout defaultLayout = RenderPassLayout.simple("starclient_upscale_rgba8", GpuFormat.RGBA8_UNORM, 1);
            CompiledRenderPipeline easu = getOrCompile(FSR_EASU_COMPILED, fsrEasuPipeline, defaultLayout);
            CompiledRenderPipeline rcas = getOrCompile(FSR_RCAS_COMPILED, fsrRcasPipeline, defaultLayout);
            CompiledRenderPipeline cas = getOrCompile(CAS_COMPILED, casPipeline, defaultLayout);
            if (easu == null || rcas == null || cas == null) {
                shadersReady = false;
                StarClient.LOGGER.warn("[Resolution Scale] Custom RenderPearl upscaler shaders unavailable; falling back to simple GPU blit.");
                return;
            }

            upscaleParamsUbo = device.createBuffer(
                    () -> "StarClient UpscaleParams UBO",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    48L);

            shadersReady = true;

            try {
                BindGroupLayout mvLayout = BindGroupLayout.builder()
                        .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                        .withUniform("MotionParams", UniformType.UNIFORM_BUFFER)
                        .build();

                RenderPipeline motionVectorPipeline = RenderPipeline.builder()
                        .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/motion_vectors"))
                        .withVertexShader(VERT_QUAD_ID)
                        .withFragmentShader(FRAG_MV_ID)
                        .withBindGroupLayout(mvLayout)
                        .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL))
                        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                        .build();

                CompiledRenderPipeline.Pending mvPending = builder.compilePipeline(
                        motionVectorPipeline, MOTION_LAYOUT.subpass(0), CLASSPATH_SHADER_SOURCE, Util.backgroundExecutor())
                        .join();
                motionVectorCompiled = (mvPending != null && mvPending != CompiledRenderPipeline.Pending.NULL)
                        ? mvPending.finishCompile()
                        : null;
                if (motionVectorCompiled != null) {
                    motionParamsUbo = device.createBuffer(
                            () -> "StarClient MotionParams UBO",
                            GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                            144L);
                    motionPipelineReady = true;
                } else {
                    motionPipelineReady = false;
                }
            } catch (Throwable ignored) {
                motionPipelineReady = false;
            }
        } catch (Throwable t) {
            shadersReady = false;
            StarClient.LOGGER.warn("[Resolution Scale] Custom RenderPearl upscaler shaders failed to compile; falling back to simple GPU blit.", t);
        }
    }

    private static CompiledRenderPipeline getOrCompile(
            Map<GpuFormat, CompiledRenderPipeline> cache, RenderPipeline pipeline, RenderPassLayout layout) {
        GpuFormat fmt = layout.attachmentFormats().get(0);
        CompiledRenderPipeline existing = cache.get(fmt);
        if (existing != null) {
            return existing;
        }
        String failKey = pipeline.getLocation() + "@" + fmt;
        if (FAILED_COMPILES.contains(failKey)) {
            return null;
        }
        try {
            CompiledRenderPipeline.Pending pending = RenderSystem.getPipelineBuilder()
                    .compilePipeline(pipeline, layout.subpass(0), CLASSPATH_SHADER_SOURCE, Util.backgroundExecutor())
                    .join();
            CompiledRenderPipeline compiled = (pending != null && pending != CompiledRenderPipeline.Pending.NULL)
                    ? pending.finishCompile()
                    : null;
            if (compiled != null) {
                cache.put(fmt, compiled);
                return compiled;
            }
        } catch (Throwable t) {
            StarClient.LOGGER.warn("[Resolution Scale] Failed to compile upscaler pipeline {}: {}", failKey, t.toString());
        }
        FAILED_COMPILES.add(failKey);
        return null;
    }

    private static GpuFormat resolveFormat(GpuTextureView view, GpuFormat fallback) {
        if (view != null && view.texture() != null && view.texture().getFormat() != null) {
            return view.texture().getFormat();
        }
        return fallback != null ? fallback : GpuFormat.RGBA8_UNORM;
    }

    public static void blitSimple(GpuTextureView srcColorView, GpuTextureView dstColorView, FilterMode filter) {
        if (srcColorView == null || dstColorView == null) return;
        GpuFormat dstFmt = resolveFormat(dstColorView, GpuFormat.RGBA8_UNORM);
        RenderPassLayout layout = RenderPassLayout.simple("starclient_simple_upscale", dstFmt, 1);
        CompiledRenderPipeline tracyBlit = RenderSystem.getCompiledPipelineNullable(RenderPipelines.TRACY_BLIT, layout.subpass(0));
        if (tracyBlit == null) return;
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "StarClient Simple Upscale",
                layout,
                dstColorView,
                Optional.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(tracyBlit);
            pass.setUniform("InSampler", srcColorView, RenderSystem.getSamplerCache().getClampToEdge(filter));
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void blitCas(GpuTextureView srcColorView, int srcW, int srcH,
                               GpuTextureView dstColorView, int dstW, int dstH,
                               float sharpness) {
        ensureInitialized();
        if (!shadersReady || casPipeline == null || upscaleParamsUbo == null) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
            return;
        }
        try {
            GpuFormat dstFmt = resolveFormat(dstColorView, GpuFormat.RGBA8_UNORM);
            RenderPassLayout layout = RenderPassLayout.simple("starclient_cas", dstFmt, 1);
            CompiledRenderPipeline compiled = getOrCompile(CAS_COMPILED, casPipeline, layout);
            if (compiled == null) {
                blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
                return;
            }
            uploadUpscaleParams(srcW, srcH, dstW, dstH, sharpness);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient CAS Upscale",
                    layout,
                    dstColorView,
                    Optional.empty())) {
                pass.setPipeline(compiled);
                pass.setUniform("UpscaleParams", upscaleParamsUbo);
                pass.setUniform("InSampler", srcColorView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.draw(3, 1, 0, 0);
            }
        } catch (Throwable t) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
        }
    }

    public static void blitFsr1(GpuTextureView srcColorView, int srcW, int srcH,
                                GpuTextureView dstColorView, int dstW, int dstH,
                                GpuFormat format, float sharpness) {
        ensureInitialized();
        if (!shadersReady || fsrEasuPipeline == null || fsrRcasPipeline == null || upscaleParamsUbo == null) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
            return;
        }
        try {
            GpuFormat dstFmt = resolveFormat(dstColorView, format);
            ensureEasuTarget(dstW, dstH, dstFmt);
            if (easuIntermediateTarget == null || easuIntermediateTarget.getColorTextureView() == null) {
                blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
                return;
            }
            RenderPassLayout easuLayout = RenderPassLayout.simple("starclient_fsr_easu", dstFmt, 1);
            CompiledRenderPipeline easuCompiled = getOrCompile(FSR_EASU_COMPILED, fsrEasuPipeline, easuLayout);
            RenderPassLayout rcasLayout = RenderPassLayout.simple("starclient_fsr_rcas", dstFmt, 1);
            CompiledRenderPipeline rcasCompiled = getOrCompile(FSR_RCAS_COMPILED, fsrRcasPipeline, rcasLayout);
            if (easuCompiled == null || rcasCompiled == null) {
                blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
                return;
            }

            uploadUpscaleParams(srcW, srcH, dstW, dstH, sharpness);

            // Pass 1: Edge-Directed Spatial Upsampling (EASU) -> intermediate native buffer
            try (RenderPass easuPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient FSR 1.0 EASU",
                    easuLayout,
                    easuIntermediateTarget.getColorTextureView(),
                    Optional.empty())) {
                easuPass.setPipeline(easuCompiled);
                easuPass.setUniform("UpscaleParams", upscaleParamsUbo);
                easuPass.setUniform("InSampler", srcColorView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                easuPass.draw(3, 1, 0, 0);
            }

            // Pass 2: Robust Contrast-Adaptive Sharpening (RCAS) -> native RenderTarget
            try (RenderPass rcasPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient FSR 1.0 RCAS",
                    rcasLayout,
                    dstColorView,
                    Optional.empty())) {
                rcasPass.setPipeline(rcasCompiled);
                rcasPass.setUniform("UpscaleParams", upscaleParamsUbo);
                rcasPass.setUniform("InSampler", easuIntermediateTarget.getColorTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                rcasPass.draw(3, 1, 0, 0);
            }
        } catch (Throwable t) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
        }
    }

    public static TextureTarget generateMotionVectors(GpuTextureView depthView, int w, int h,
                                                      Matrix4fc invCurVP, Matrix4fc prevVP,
                                                      float jitterUvX, float jitterUvY,
                                                      boolean isZeroToOne, boolean reset) {
        ensureInitialized();
        if (!motionPipelineReady || depthView == null || motionVectorCompiled == null || motionParamsUbo == null) {
            return null;
        }
        try {
            ensureMotionTarget(w, h);
            if (motionVectorTarget == null || motionVectorTarget.getColorTextureView() == null) {
                return null;
            }
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer buf = Std140Builder.onStack(stack, 144)
                        .putMat4f(invCurVP)
                        .putMat4f(prevVP)
                        .putVec4(jitterUvX, jitterUvY, isZeroToOne ? 1.0F : 0.0F, reset ? 1.0F : 0.0F)
                        .get();
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(motionParamsUbo.slice(), buf);
            }
            try (RenderPass mvPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient DLSS Motion Vectors",
                    MOTION_LAYOUT,
                    motionVectorTarget.getColorTextureView(),
                    Optional.empty())) {
                mvPass.setPipeline(motionVectorCompiled);
                mvPass.setUniform("MotionParams", motionParamsUbo);
                mvPass.setUniform("DepthSampler", depthView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                mvPass.draw(3, 1, 0, 0);
            }
            return motionVectorTarget;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static TextureTarget ensureDlssOutputTarget(int w, int h, GpuFormat format) {
        GpuFormat fmt = format != null ? format : GpuFormat.RGBA8_UNORM;
        if (dlssOutputTarget != null && dlssOutW == w && dlssOutH == h && dlssOutFmt == fmt) {
            return dlssOutputTarget;
        }
        VulkanDlssBridge.setCreatingStorageTexture(true);
        try {
            if (dlssOutputTarget != null) {
                if (dlssOutFmt == fmt) {
                    dlssOutputTarget.resize(w, h);
                    dlssOutW = dlssOutputTarget.width;
                    dlssOutH = dlssOutputTarget.height;
                    return dlssOutputTarget;
                }
                dlssOutputTarget.destroyBuffers();
                dlssOutputTarget = null;
            }
            dlssOutputTarget = new TextureTarget("starclient_dlss_out", w, h, fmt, null);
            dlssOutW = dlssOutputTarget.width;
            dlssOutH = dlssOutputTarget.height;
            dlssOutFmt = fmt;
            return dlssOutputTarget;
        } finally {
            VulkanDlssBridge.setCreatingStorageTexture(false);
        }
    }

    private static void uploadUpscaleParams(int srcW, int srcH, int dstW, int dstH, float sharpness) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer buf = Std140Builder.onStack(stack, 48)
                    .putVec4((float) srcW, (float) srcH, 1.0F / Math.max(1, srcW), 1.0F / Math.max(1, srcH))
                    .putVec4((float) dstW, (float) dstH, 1.0F / Math.max(1, dstW), 1.0F / Math.max(1, dstH))
                    .putVec4(sharpness, 0.0F, 0.0F, 0.0F)
                    .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(upscaleParamsUbo.slice(), buf);
        }
    }

    private static void ensureEasuTarget(int w, int h, GpuFormat fmt) {
        if (easuIntermediateTarget != null && easuW == w && easuH == h && easuFmt == fmt) {
            return;
        }
        if (easuIntermediateTarget != null) {
            if (easuFmt == fmt) {
                easuIntermediateTarget.resize(w, h);
                easuW = easuIntermediateTarget.width;
                easuH = easuIntermediateTarget.height;
                return;
            }
            easuIntermediateTarget.destroyBuffers();
            easuIntermediateTarget = null;
        }
        easuIntermediateTarget = new TextureTarget("starclient_fsr_easu", w, h, fmt, null);
        easuW = easuIntermediateTarget.width;
        easuH = easuIntermediateTarget.height;
        easuFmt = fmt;
    }

    private static void ensureMotionTarget(int w, int h) {
        if (motionVectorTarget != null && mvW == w && mvH == h) {
            return;
        }
        if (motionVectorTarget != null) {
            motionVectorTarget.resize(w, h);
            mvW = motionVectorTarget.width;
            mvH = motionVectorTarget.height;
            return;
        }
        motionVectorTarget = new TextureTarget("starclient_mv", w, h, GpuFormat.RG16_FLOAT, null);
        mvW = motionVectorTarget.width;
        mvH = motionVectorTarget.height;
    }

    private static void closeAll(Map<GpuFormat, CompiledRenderPipeline> map) {
        for (CompiledRenderPipeline p : map.values()) {
            try { if (p != null && !p.isClosed()) p.close(); } catch (Throwable ignored) {}
        }
        map.clear();
    }

    public static void dispose() {
        if (easuIntermediateTarget != null) {
            try { easuIntermediateTarget.destroyBuffers(); } catch (Throwable ignored) {}
            easuIntermediateTarget = null;
        }
        if (motionVectorTarget != null) {
            try { motionVectorTarget.destroyBuffers(); } catch (Throwable ignored) {}
            motionVectorTarget = null;
        }
        if (dlssOutputTarget != null) {
            try { dlssOutputTarget.destroyBuffers(); } catch (Throwable ignored) {}
            dlssOutputTarget = null;
        }
        if (upscaleParamsUbo != null) {
            try { upscaleParamsUbo.close(); } catch (Throwable ignored) {}
            upscaleParamsUbo = null;
        }
        if (motionParamsUbo != null) {
            try { motionParamsUbo.close(); } catch (Throwable ignored) {}
            motionParamsUbo = null;
        }
        closeAll(FSR_EASU_COMPILED);
        closeAll(FSR_RCAS_COMPILED);
        closeAll(CAS_COMPILED);
        FAILED_COMPILES.clear();
        if (motionVectorCompiled != null) {
            try { if (!motionVectorCompiled.isClosed()) motionVectorCompiled.close(); } catch (Throwable ignored) {}
            motionVectorCompiled = null;
        }
        fsrEasuPipeline = null;
        fsrRcasPipeline = null;
        casPipeline = null;
        easuW = 0; easuH = 0; easuFmt = null;
        mvW = 0; mvH = 0;
        dlssOutW = 0; dlssOutH = 0; dlssOutFmt = null;
        shadersReady = false;
        motionPipelineReady = false;
        initAttempted = false;
    }
}
*/
//?} elif >=26.3 {
/*
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.starclient.StarClient;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryStack;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

public final class UpscalerPipelines {
    private static final Identifier VERT_QUAD_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "upscale_quad");
    private static final Identifier FRAG_EASU_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "fsr_easu");
    private static final Identifier FRAG_RCAS_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "fsr_rcas");
    private static final Identifier FRAG_CAS_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "cas_upscale");
    private static final Identifier FRAG_MV_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "motion_vectors");

    private static final ShaderSource CLASSPATH_SHADER_SOURCE = new ShaderSource() {
        @Override
        public String getShader(Identifier id, ShaderType type) {
            String ext = type == ShaderType.VERTEX ? ".vsh" : ".fsh";
            String path = "assets/" + id.getNamespace() + "/shaders/core/" + id.getPath() + ext;
            try (InputStream is = UpscalerPipelines.class.getClassLoader().getResourceAsStream(path)) {
                if (is != null) {
                    return adaptGlslForSpirv(new String(is.readAllBytes(), StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
            return null;
        }

        @Override
        public ShaderSource.CachedIncludeSource getInclude(Identifier id) {
            return null;
        }

        @Override
        public void close() {
        }
    };

    private static String adaptGlslForSpirv(String src) {
        if (src == null) return null;
        String adapted = src.replace("\r\n", "\n");
        if (!adapted.contains("GL_ARB_separate_shader_objects")) {
            adapted = adapted.replace("#version 330", "#version 330\n#extension GL_ARB_separate_shader_objects : require");
        }
        adapted = adapted.replace("gl_VertexID", "gl_VertexIndex");
        adapted = adapted.replaceAll("(?m)^out vec2 texCoord;", "layout(location = 0) out vec2 texCoord;");
        adapted = adapted.replaceAll("(?m)^in vec2 texCoord;", "layout(location = 0) in vec2 texCoord;");
        adapted = adapted.replaceAll("(?m)^out vec4 fragColor;", "layout(location = 0) out vec4 fragColor;");
        return adapted;
    }

    private static boolean initAttempted = false;
    private static boolean shadersReady = false;
    private static boolean motionPipelineReady = false;

    private static CompiledRenderPipeline fsrEasuCompiled;
    private static CompiledRenderPipeline fsrRcasCompiled;
    private static CompiledRenderPipeline casCompiled;
    private static CompiledRenderPipeline motionVectorCompiled;

    private static GpuBuffer upscaleParamsUbo;
    private static GpuBuffer motionParamsUbo;

    private static TextureTarget easuIntermediateTarget;
    private static int easuW, easuH;
    private static GpuFormat easuFmt;

    private static TextureTarget motionVectorTarget;
    private static int mvW, mvH;

    private static TextureTarget dlssOutputTarget;
    private static int dlssOutW, dlssOutH;
    private static GpuFormat dlssOutFmt;

    private UpscalerPipelines() {
    }

    public static void ensureInitialized() {
        if (initAttempted) {
            return;
        }
        initAttempted = true;
        try {
            GpuDevice device = RenderSystem.getDevice();
            if (device == null) {
                initAttempted = false;
                return;
            }

            BindGroupLayout upscaleLayout = BindGroupLayout.builder()
                    .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("UpscaleParams", UniformType.UNIFORM_BUFFER)
                    .build();

            RenderPipeline fsrEasuPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/fsr_easu"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_EASU_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            RenderPipeline fsrRcasPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/fsr_rcas"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_RCAS_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            RenderPipeline casPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/cas_upscale"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_CAS_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            fsrEasuCompiled = device.compilePipeline(fsrEasuPipeline, CLASSPATH_SHADER_SOURCE, Util.backgroundExecutor()).join().finishCompile();
            fsrRcasCompiled = device.compilePipeline(fsrRcasPipeline, CLASSPATH_SHADER_SOURCE, Util.backgroundExecutor()).join().finishCompile();
            casCompiled = device.compilePipeline(casPipeline, CLASSPATH_SHADER_SOURCE, Util.backgroundExecutor()).join().finishCompile();
            if (fsrEasuCompiled == null || fsrRcasCompiled == null || casCompiled == null) {
                shadersReady = false;
                StarClient.LOGGER.warn("[Resolution Scale] Custom RenderPearl upscaler shaders unavailable; falling back to simple GPU blit.");
                return;
            }

            upscaleParamsUbo = device.createBuffer(
                    () -> "StarClient UpscaleParams UBO",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    48L);

            shadersReady = true;

            try {
                BindGroupLayout mvLayout = BindGroupLayout.builder()
                        .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                        .withUniform("MotionParams", UniformType.UNIFORM_BUFFER)
                        .build();

                RenderPipeline motionVectorPipeline = RenderPipeline.builder()
                        .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/motion_vectors"))
                        .withVertexShader(VERT_QUAD_ID)
                        .withFragmentShader(FRAG_MV_ID)
                        .withBindGroupLayout(mvLayout)
                        .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RG16_FLOAT, ColorTargetState.WRITE_ALL))
                        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                        .build();

                motionVectorCompiled = device.compilePipeline(motionVectorPipeline, CLASSPATH_SHADER_SOURCE, Util.backgroundExecutor()).join().finishCompile();
                if (motionVectorCompiled != null) {
                    motionParamsUbo = device.createBuffer(
                            () -> "StarClient MotionParams UBO",
                            GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                            144L);
                    motionPipelineReady = true;
                } else {
                    motionPipelineReady = false;
                }
            } catch (Throwable ignored) {
                motionPipelineReady = false;
            }
        } catch (Throwable t) {
            shadersReady = false;
            StarClient.LOGGER.warn("[Resolution Scale] Custom RenderPearl upscaler shaders failed to compile; falling back to simple GPU blit.", t);
        }
    }

    public static void blitSimple(GpuTextureView srcColorView, GpuTextureView dstColorView, FilterMode filter) {
        if (srcColorView == null || dstColorView == null) return;
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "StarClient Simple Upscale",
                dstColorView,
                Optional.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.TRACY_BLIT));
            pass.setUniform("InSampler", srcColorView, RenderSystem.getSamplerCache().getClampToEdge(filter));
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void blitCas(GpuTextureView srcColorView, int srcW, int srcH,
                               GpuTextureView dstColorView, int dstW, int dstH,
                               float sharpness) {
        ensureInitialized();
        if (!shadersReady || casCompiled == null || upscaleParamsUbo == null) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
            return;
        }
        try {
            uploadUpscaleParams(srcW, srcH, dstW, dstH, sharpness);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient CAS Upscale",
                    dstColorView,
                    Optional.empty())) {
                pass.setPipeline(casCompiled);
                pass.setUniform("UpscaleParams", upscaleParamsUbo);
                pass.setUniform("InSampler", srcColorView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.draw(3, 1, 0, 0);
            }
        } catch (Throwable t) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
        }
    }

    public static void blitFsr1(GpuTextureView srcColorView, int srcW, int srcH,
                                GpuTextureView dstColorView, int dstW, int dstH,
                                GpuFormat format, float sharpness) {
        ensureInitialized();
        if (!shadersReady || fsrEasuCompiled == null || fsrRcasCompiled == null || upscaleParamsUbo == null) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
            return;
        }
        try {
            ensureEasuTarget(dstW, dstH, format != null ? format : GpuFormat.RGBA8_UNORM);
            if (easuIntermediateTarget == null || easuIntermediateTarget.getColorTextureView() == null) {
                blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
                return;
            }
            uploadUpscaleParams(srcW, srcH, dstW, dstH, sharpness);

            // Pass 1: Edge-Directed Spatial Upsampling (EASU) -> intermediate native buffer
            try (RenderPass easuPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient FSR 1.0 EASU",
                    easuIntermediateTarget.getColorTextureView(),
                    Optional.empty())) {
                easuPass.setPipeline(fsrEasuCompiled);
                easuPass.setUniform("UpscaleParams", upscaleParamsUbo);
                easuPass.setUniform("InSampler", srcColorView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                easuPass.draw(3, 1, 0, 0);
            }

            // Pass 2: Robust Contrast-Adaptive Sharpening (RCAS) -> native RenderTarget
            try (RenderPass rcasPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient FSR 1.0 RCAS",
                    dstColorView,
                    Optional.empty())) {
                rcasPass.setPipeline(fsrRcasCompiled);
                rcasPass.setUniform("UpscaleParams", upscaleParamsUbo);
                rcasPass.setUniform("InSampler", easuIntermediateTarget.getColorTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                rcasPass.draw(3, 1, 0, 0);
            }
        } catch (Throwable t) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
        }
    }

    public static TextureTarget generateMotionVectors(GpuTextureView depthView, int w, int h,
                                                      Matrix4fc invCurVP, Matrix4fc prevVP,
                                                      float jitterUvX, float jitterUvY,
                                                      boolean isZeroToOne, boolean reset) {
        ensureInitialized();
        if (!motionPipelineReady || depthView == null || motionVectorCompiled == null || motionParamsUbo == null) {
            return null;
        }
        try {
            ensureMotionTarget(w, h);
            if (motionVectorTarget == null || motionVectorTarget.getColorTextureView() == null) {
                return null;
            }
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer buf = Std140Builder.onStack(stack, 144)
                        .putMat4f(invCurVP)
                        .putMat4f(prevVP)
                        .putVec4(jitterUvX, jitterUvY, isZeroToOne ? 1.0F : 0.0F, reset ? 1.0F : 0.0F)
                        .get();
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(motionParamsUbo.slice(), buf);
            }
            try (RenderPass mvPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient DLSS Motion Vectors",
                    motionVectorTarget.getColorTextureView(),
                    Optional.empty())) {
                mvPass.setPipeline(motionVectorCompiled);
                mvPass.setUniform("MotionParams", motionParamsUbo);
                mvPass.setUniform("DepthSampler", depthView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                mvPass.draw(3, 1, 0, 0);
            }
            return motionVectorTarget;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static TextureTarget ensureDlssOutputTarget(int w, int h, GpuFormat format) {
        GpuFormat fmt = format != null ? format : GpuFormat.RGBA8_UNORM;
        if (dlssOutputTarget != null && dlssOutW == w && dlssOutH == h && dlssOutFmt == fmt) {
            return dlssOutputTarget;
        }
        VulkanDlssBridge.setCreatingStorageTexture(true);
        try {
            if (dlssOutputTarget != null) {
                if (dlssOutFmt == fmt) {
                    dlssOutputTarget.resize(w, h);
                    dlssOutW = dlssOutputTarget.width;
                    dlssOutH = dlssOutputTarget.height;
                    return dlssOutputTarget;
                }
                dlssOutputTarget.destroyBuffers();
                dlssOutputTarget = null;
            }
            dlssOutputTarget = new TextureTarget("starclient_dlss_out", w, h, fmt, null);
            dlssOutW = dlssOutputTarget.width;
            dlssOutH = dlssOutputTarget.height;
            dlssOutFmt = fmt;
            return dlssOutputTarget;
        } finally {
            VulkanDlssBridge.setCreatingStorageTexture(false);
        }
    }

    private static void uploadUpscaleParams(int srcW, int srcH, int dstW, int dstH, float sharpness) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer buf = Std140Builder.onStack(stack, 48)
                    .putVec4((float) srcW, (float) srcH, 1.0F / Math.max(1, srcW), 1.0F / Math.max(1, srcH))
                    .putVec4((float) dstW, (float) dstH, 1.0F / Math.max(1, dstW), 1.0F / Math.max(1, dstH))
                    .putVec4(sharpness, 0.0F, 0.0F, 0.0F)
                    .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(upscaleParamsUbo.slice(), buf);
        }
    }

    private static void ensureEasuTarget(int w, int h, GpuFormat fmt) {
        if (easuIntermediateTarget != null && easuW == w && easuH == h && easuFmt == fmt) {
            return;
        }
        if (easuIntermediateTarget != null) {
            if (easuFmt == fmt) {
                easuIntermediateTarget.resize(w, h);
                easuW = easuIntermediateTarget.width;
                easuH = easuIntermediateTarget.height;
                return;
            }
            easuIntermediateTarget.destroyBuffers();
            easuIntermediateTarget = null;
        }
        easuIntermediateTarget = new TextureTarget("starclient_fsr_easu", w, h, fmt, null);
        easuW = easuIntermediateTarget.width;
        easuH = easuIntermediateTarget.height;
        easuFmt = fmt;
    }

    private static void ensureMotionTarget(int w, int h) {
        if (motionVectorTarget != null && mvW == w && mvH == h) {
            return;
        }
        if (motionVectorTarget != null) {
            motionVectorTarget.resize(w, h);
            mvW = motionVectorTarget.width;
            mvH = motionVectorTarget.height;
            return;
        }
        motionVectorTarget = new TextureTarget("starclient_mv", w, h, GpuFormat.RG16_FLOAT, null);
        mvW = motionVectorTarget.width;
        mvH = motionVectorTarget.height;
    }

    public static void dispose() {
        if (easuIntermediateTarget != null) {
            try { easuIntermediateTarget.destroyBuffers(); } catch (Throwable ignored) {}
            easuIntermediateTarget = null;
        }
        if (motionVectorTarget != null) {
            try { motionVectorTarget.destroyBuffers(); } catch (Throwable ignored) {}
            motionVectorTarget = null;
        }
        if (dlssOutputTarget != null) {
            try { dlssOutputTarget.destroyBuffers(); } catch (Throwable ignored) {}
            dlssOutputTarget = null;
        }
        if (upscaleParamsUbo != null) {
            try { upscaleParamsUbo.close(); } catch (Throwable ignored) {}
            upscaleParamsUbo = null;
        }
        if (motionParamsUbo != null) {
            try { motionParamsUbo.close(); } catch (Throwable ignored) {}
            motionParamsUbo = null;
        }
        if (fsrEasuCompiled != null) {
            try { if (!fsrEasuCompiled.isClosed()) fsrEasuCompiled.close(); } catch (Throwable ignored) {}
            fsrEasuCompiled = null;
        }
        if (fsrRcasCompiled != null) {
            try { if (!fsrRcasCompiled.isClosed()) fsrRcasCompiled.close(); } catch (Throwable ignored) {}
            fsrRcasCompiled = null;
        }
        if (casCompiled != null) {
            try { if (!casCompiled.isClosed()) casCompiled.close(); } catch (Throwable ignored) {}
            casCompiled = null;
        }
        if (motionVectorCompiled != null) {
            try { if (!motionVectorCompiled.isClosed()) motionVectorCompiled.close(); } catch (Throwable ignored) {}
            motionVectorCompiled = null;
        }
        easuW = 0; easuH = 0; easuFmt = null;
        mvW = 0; mvH = 0;
        dlssOutW = 0; dlssOutH = 0; dlssOutFmt = null;
        shadersReady = false;
        motionPipelineReady = false;
        initAttempted = false;
    }
}
*/
//?} else {
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.shaders.ShaderSource;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.starclient.StarClient;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryStack;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Cross-backend (OpenGL & Vulkan) Blaze3D RenderPipelines and GPU targets for:
 * <ul>
 *   <li>AMD FSR 1.0 two-pass spatial upscaling (EASU + RCAS)</li>
 *   <li>Single-pass CAS sharp upscaling</li>
 *   <li>Screen-space camera-reprojection Motion Vectors for Vulkan DLSS</li>
 * </ul>
 */
public final class UpscalerPipelines {
    private static final Identifier VERT_QUAD_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "upscale_quad");
    private static final Identifier FRAG_EASU_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "fsr_easu");
    private static final Identifier FRAG_RCAS_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "fsr_rcas");
    private static final Identifier FRAG_CAS_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "cas_upscale");
    private static final Identifier FRAG_MV_ID = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "motion_vectors");

    private static final ShaderSource CLASSPATH_SHADER_SOURCE = (id, type) -> {
        String ext = type == ShaderType.VERTEX ? ".vsh" : ".fsh";
        String path = "assets/" + id.getNamespace() + "/shaders/core/" + id.getPath() + ext;
        try (InputStream is = UpscalerPipelines.class.getClassLoader().getResourceAsStream(path)) {
            if (is != null) {
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
        }
        return null;
    };

    private static String adaptGlslForSpirv(String src) {
        if (src == null) return null;
        String adapted = src.replace("\r\n", "\n");
        if (!adapted.contains("GL_ARB_separate_shader_objects")) {
            adapted = adapted.replace("#version 330", "#version 330\n#extension GL_ARB_separate_shader_objects : require");
        }
        adapted = adapted.replace("gl_VertexID", "gl_VertexIndex");
        adapted = adapted.replaceAll("(?m)^out vec2 texCoord;", "layout(location = 0) out vec2 texCoord;");
        adapted = adapted.replaceAll("(?m)^in vec2 texCoord;", "layout(location = 0) in vec2 texCoord;");
        adapted = adapted.replaceAll("(?m)^out vec4 fragColor;", "layout(location = 0) out vec4 fragColor;");
        return adapted;
    }

    private static boolean initAttempted = false;
    private static boolean shadersReady = false;
    private static boolean motionPipelineReady = false;

    private static RenderPipeline fsrEasuPipeline;
    private static RenderPipeline fsrRcasPipeline;
    private static RenderPipeline casPipeline;
    private static RenderPipeline motionVectorPipeline;

    private static GpuBuffer upscaleParamsUbo;
    private static GpuBuffer motionParamsUbo;

    private static TextureTarget easuIntermediateTarget;
    private static int easuW, easuH;
    private static GpuFormat easuFmt;

    private static TextureTarget motionVectorTarget;
    private static int mvW, mvH;

    private static TextureTarget dlssOutputTarget;
    private static int dlssOutW, dlssOutH;
    private static GpuFormat dlssOutFmt;

    private UpscalerPipelines() {
    }

    public static void ensureInitialized() {
        if (initAttempted) {
            return;
        }
        initAttempted = true;
        try {
            GpuDevice device = RenderSystem.getDevice();
            if (device == null) {
                initAttempted = false;
                return;
            }

            BindGroupLayout upscaleLayout = BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("UpscaleParams", UniformType.UNIFORM_BUFFER)
                    .build();

            fsrEasuPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/fsr_easu"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_EASU_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            fsrRcasPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/fsr_rcas"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_RCAS_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            casPipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/cas_upscale"))
                    .withVertexShader(VERT_QUAD_ID)
                    .withFragmentShader(FRAG_CAS_ID)
                    .withBindGroupLayout(upscaleLayout)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .build();

            device.precompilePipeline(fsrEasuPipeline, CLASSPATH_SHADER_SOURCE);
            device.precompilePipeline(fsrRcasPipeline, CLASSPATH_SHADER_SOURCE);
            device.precompilePipeline(casPipeline, CLASSPATH_SHADER_SOURCE);

            upscaleParamsUbo = device.createBuffer(
                    () -> "StarClient UpscaleParams UBO",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    48L);

            shadersReady = true;

            try {
                BindGroupLayout mvLayout = BindGroupLayout.builder()
                        .withSampler("DepthSampler")
                        .withUniform("MotionParams", UniformType.UNIFORM_BUFFER)
                        .build();

                motionVectorPipeline = RenderPipeline.builder()
                        .withLocation(Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "pipeline/motion_vectors"))
                        .withVertexShader(VERT_QUAD_ID)
                        .withFragmentShader(FRAG_MV_ID)
                        .withBindGroupLayout(mvLayout)
                        .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RG16_FLOAT, ColorTargetState.WRITE_ALL))
                        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                        .build();

                device.precompilePipeline(motionVectorPipeline, CLASSPATH_SHADER_SOURCE);
                motionParamsUbo = device.createBuffer(
                        () -> "StarClient MotionParams UBO",
                        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                        144L);
                motionPipelineReady = true;
            } catch (Throwable ignored) {
                motionPipelineReady = false;
            }
        } catch (Throwable t) {
            shadersReady = false;
            StarClient.LOGGER.warn("[Resolution Scale] Custom Blaze3D upscaler shaders failed to compile; falling back to simple GPU blit.", t);
        }
    }

    public static void blitSimple(GpuTextureView srcColorView, GpuTextureView dstColorView, FilterMode filter) {
        if (srcColorView == null || dstColorView == null) return;
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "StarClient Simple Upscale",
                dstColorView,
                Optional.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(RenderPipelines.TRACY_BLIT);
            pass.bindTexture("InSampler", srcColorView, RenderSystem.getSamplerCache().getClampToEdge(filter));
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void blitCas(GpuTextureView srcColorView, int srcW, int srcH,
                               GpuTextureView dstColorView, int dstW, int dstH,
                               float sharpness) {
        ensureInitialized();
        if (!shadersReady || casPipeline == null || upscaleParamsUbo == null) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
            return;
        }
        try {
            uploadUpscaleParams(srcW, srcH, dstW, dstH, sharpness);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient CAS Upscale",
                    dstColorView,
                    Optional.empty())) {
                pass.setPipeline(casPipeline);
                pass.setUniform("UpscaleParams", upscaleParamsUbo);
                pass.bindTexture("InSampler", srcColorView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.draw(3, 1, 0, 0);
            }
        } catch (Throwable t) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
        }
    }

    public static void blitFsr1(GpuTextureView srcColorView, int srcW, int srcH,
                                GpuTextureView dstColorView, int dstW, int dstH,
                                GpuFormat format, float sharpness) {
        ensureInitialized();
        if (!shadersReady || fsrEasuPipeline == null || fsrRcasPipeline == null || upscaleParamsUbo == null) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
            return;
        }
        try {
            ensureEasuTarget(dstW, dstH, format != null ? format : GpuFormat.RGBA8_UNORM);
            if (easuIntermediateTarget == null || easuIntermediateTarget.getColorTextureView() == null) {
                blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
                return;
            }
            uploadUpscaleParams(srcW, srcH, dstW, dstH, sharpness);

            // Pass 1: Edge-Directed Spatial Upsampling (EASU) -> intermediate native buffer
            try (RenderPass easuPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient FSR 1.0 EASU",
                    easuIntermediateTarget.getColorTextureView(),
                    Optional.empty())) {
                easuPass.setPipeline(fsrEasuPipeline);
                easuPass.setUniform("UpscaleParams", upscaleParamsUbo);
                easuPass.bindTexture("InSampler", srcColorView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                easuPass.draw(3, 1, 0, 0);
            }

            // Pass 2: Robust Contrast-Adaptive Sharpening (RCAS) -> native RenderTarget
            try (RenderPass rcasPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient FSR 1.0 RCAS",
                    dstColorView,
                    Optional.empty())) {
                rcasPass.setPipeline(fsrRcasPipeline);
                rcasPass.setUniform("UpscaleParams", upscaleParamsUbo);
                rcasPass.bindTexture("InSampler", easuIntermediateTarget.getColorTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                rcasPass.draw(3, 1, 0, 0);
            }
        } catch (Throwable t) {
            blitSimple(srcColorView, dstColorView, FilterMode.LINEAR);
        }
    }

    public static TextureTarget generateMotionVectors(GpuTextureView depthView, int w, int h,
                                                      Matrix4fc invCurVP, Matrix4fc prevVP,
                                                      float jitterUvX, float jitterUvY,
                                                      boolean isZeroToOne, boolean reset) {
        ensureInitialized();
        if (!motionPipelineReady || depthView == null || motionVectorPipeline == null || motionParamsUbo == null) {
            return null;
        }
        try {
            ensureMotionTarget(w, h);
            if (motionVectorTarget == null || motionVectorTarget.getColorTextureView() == null) {
                return null;
            }
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer buf = Std140Builder.onStack(stack, 144)
                        .putMat4f(invCurVP)
                        .putMat4f(prevVP)
                        .putVec4(jitterUvX, jitterUvY, isZeroToOne ? 1.0F : 0.0F, reset ? 1.0F : 0.0F)
                        .get();
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(motionParamsUbo.slice(), buf);
            }
            try (RenderPass mvPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "StarClient DLSS Motion Vectors",
                    motionVectorTarget.getColorTextureView(),
                    Optional.empty())) {
                mvPass.setPipeline(motionVectorPipeline);
                mvPass.setUniform("MotionParams", motionParamsUbo);
                mvPass.bindTexture("DepthSampler", depthView,
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                mvPass.draw(3, 1, 0, 0);
            }
            return motionVectorTarget;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static TextureTarget ensureDlssOutputTarget(int w, int h, GpuFormat format) {
        GpuFormat fmt = format != null ? format : GpuFormat.RGBA8_UNORM;
        if (dlssOutputTarget != null && dlssOutW == w && dlssOutH == h && dlssOutFmt == fmt) {
            return dlssOutputTarget;
        }
        VulkanDlssBridge.setCreatingStorageTexture(true);
        try {
            if (dlssOutputTarget != null) {
                if (dlssOutFmt == fmt) {
                    dlssOutputTarget.resize(w, h);
                    dlssOutW = dlssOutputTarget.width;
                    dlssOutH = dlssOutputTarget.height;
                    return dlssOutputTarget;
                }
                dlssOutputTarget.destroyBuffers();
                dlssOutputTarget = null;
            }
            dlssOutputTarget = new TextureTarget("starclient_dlss_out", w, h, false, fmt);
            dlssOutW = dlssOutputTarget.width;
            dlssOutH = dlssOutputTarget.height;
            dlssOutFmt = fmt;
            return dlssOutputTarget;
        } finally {
            VulkanDlssBridge.setCreatingStorageTexture(false);
        }
    }

    private static void uploadUpscaleParams(int srcW, int srcH, int dstW, int dstH, float sharpness) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer buf = Std140Builder.onStack(stack, 48)
                    .putVec4((float) srcW, (float) srcH, 1.0F / Math.max(1, srcW), 1.0F / Math.max(1, srcH))
                    .putVec4((float) dstW, (float) dstH, 1.0F / Math.max(1, dstW), 1.0F / Math.max(1, dstH))
                    .putVec4(sharpness, 0.0F, 0.0F, 0.0F)
                    .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(upscaleParamsUbo.slice(), buf);
        }
    }

    private static void ensureEasuTarget(int w, int h, GpuFormat fmt) {
        if (easuIntermediateTarget != null && easuW == w && easuH == h && easuFmt == fmt) {
            return;
        }
        if (easuIntermediateTarget != null) {
            if (easuFmt == fmt) {
                easuIntermediateTarget.resize(w, h);
                easuW = easuIntermediateTarget.width;
                easuH = easuIntermediateTarget.height;
                return;
            }
            easuIntermediateTarget.destroyBuffers();
            easuIntermediateTarget = null;
        }
        easuIntermediateTarget = new TextureTarget("starclient_fsr_easu", w, h, false, fmt);
        easuW = easuIntermediateTarget.width;
        easuH = easuIntermediateTarget.height;
        easuFmt = fmt;
    }

    private static void ensureMotionTarget(int w, int h) {
        if (motionVectorTarget != null && mvW == w && mvH == h) {
            return;
        }
        if (motionVectorTarget != null) {
            motionVectorTarget.resize(w, h);
            mvW = motionVectorTarget.width;
            mvH = motionVectorTarget.height;
            return;
        }
        motionVectorTarget = new TextureTarget("starclient_mv", w, h, false, GpuFormat.RG16_FLOAT);
        mvW = motionVectorTarget.width;
        mvH = motionVectorTarget.height;
    }

    public static void dispose() {
        if (easuIntermediateTarget != null) {
            try { easuIntermediateTarget.destroyBuffers(); } catch (Throwable ignored) {}
            easuIntermediateTarget = null;
        }
        if (motionVectorTarget != null) {
            try { motionVectorTarget.destroyBuffers(); } catch (Throwable ignored) {}
            motionVectorTarget = null;
        }
        if (dlssOutputTarget != null) {
            try { dlssOutputTarget.destroyBuffers(); } catch (Throwable ignored) {}
            dlssOutputTarget = null;
        }
        if (upscaleParamsUbo != null) {
            try { upscaleParamsUbo.close(); } catch (Throwable ignored) {}
            upscaleParamsUbo = null;
        }
        if (motionParamsUbo != null) {
            try { motionParamsUbo.close(); } catch (Throwable ignored) {}
            motionParamsUbo = null;
        }
        easuW = 0; easuH = 0; easuFmt = null;
        mvW = 0; mvH = 0;
        dlssOutW = 0; dlssOutH = 0; dlssOutFmt = null;
        shadersReady = false;
        motionPipelineReady = false;
        initAttempted = false;
    }
}
//?}
