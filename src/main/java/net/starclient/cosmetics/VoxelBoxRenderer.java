package net.starclient.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Shared 3D voxel-box geometry helper used to render articulated Wings, Headwear,
 * and Companion Pets using Minecraft's {@link SubmitNodeCollector} vertex pipeline.
 */
public final class VoxelBoxRenderer {

    /** Packed full-bright lightmap UV (block=15, sky=15) for glowing emissive voxels. */
    public static final int FULL_BRIGHT = 0x00F000F0;

    private VoxelBoxRenderer() {
    }

    /**
     * Appends an axis-aligned 3D box in the current {@link PoseStack.Pose} space
     * with authentic Minecraft directional face shading (+Y top brightest, -Y bottom darkest).
     */
    public static void drawBox(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            int argb,
            int light
    ) {
        float minX = Math.min(x0, x1);
        float minY = Math.min(y0, y1);
        float minZ = Math.min(z0, z1);
        float maxX = Math.max(x0, x1);
        float maxY = Math.max(y0, y1);
        float maxZ = Math.max(z0, z1);

        int a = (argb >>> 24) & 0xFF;
        if (a == 0) a = 255;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        boolean emissive = (light == FULL_BRIGHT);
        float topShade = 1.0f;
        float frontBackShade = emissive ? 1.0f : 0.86f;
        float sideShade = emissive ? 1.0f : 0.74f;
        float bottomShade = emissive ? 0.92f : 0.58f;

        // Top (+Y)
        addQuad(pose, consumer,
                minX, maxY, minZ,
                minX, maxY, maxZ,
                maxX, maxY, maxZ,
                maxX, maxY, minZ,
                0.0f, 1.0f, 0.0f,
                scaleChannel(r, topShade), scaleChannel(g, topShade), scaleChannel(b, topShade), a, light);

        // Bottom (-Y)
        addQuad(pose, consumer,
                minX, minY, maxZ,
                minX, minY, minZ,
                maxX, minY, minZ,
                maxX, minY, maxZ,
                0.0f, -1.0f, 0.0f,
                scaleChannel(r, bottomShade), scaleChannel(g, bottomShade), scaleChannel(b, bottomShade), a, light);

        // Front (+Z)
        addQuad(pose, consumer,
                minX, maxY, maxZ,
                minX, minY, maxZ,
                maxX, minY, maxZ,
                maxX, maxY, maxZ,
                0.0f, 0.0f, 1.0f,
                scaleChannel(r, frontBackShade), scaleChannel(g, frontBackShade), scaleChannel(b, frontBackShade), a, light);

        // Back (-Z)
        addQuad(pose, consumer,
                maxX, maxY, minZ,
                maxX, minY, minZ,
                minX, minY, minZ,
                minX, maxY, minZ,
                0.0f, 0.0f, -1.0f,
                scaleChannel(r, frontBackShade), scaleChannel(g, frontBackShade), scaleChannel(b, frontBackShade), a, light);

        // Right (+X)
        addQuad(pose, consumer,
                maxX, maxY, maxZ,
                maxX, minY, maxZ,
                maxX, minY, minZ,
                maxX, maxY, minZ,
                1.0f, 0.0f, 0.0f,
                scaleChannel(r, sideShade), scaleChannel(g, sideShade), scaleChannel(b, sideShade), a, light);

        // Left (-X)
        addQuad(pose, consumer,
                minX, maxY, minZ,
                minX, minY, minZ,
                minX, minY, maxZ,
                minX, maxY, maxZ,
                -1.0f, 0.0f, 0.0f,
                scaleChannel(r, sideShade), scaleChannel(g, sideShade), scaleChannel(b, sideShade), a, light);
    }

    public static void drawBoxCentered(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            float cx, float cy, float cz,
            float w, float h, float d,
            int argb,
            int light
    ) {
        float hw = w * 0.5f;
        float hh = h * 0.5f;
        float hd = d * 0.5f;
        drawBox(pose, consumer, cx - hw, cy - hh, cz - hd, cx + hw, cy + hh, cz + hd, argb, light);
    }

    private static int scaleChannel(int c, float factor) {
        return Math.clamp(Math.round(c * factor), 0, 255);
    }

    private static void addQuad(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            int r, int g, int b, int a,
            int light
    ) {
        consumer.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(1.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
