package net.starclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.starclient.StarClient;
import net.starclient.module.LagInspectorManager;
import net.starclient.module.Module;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Renders 3D hotspot chunk boundaries or filtered Entity / Block-Entity boxes in-world
 * for the "Lag Inspector" WORLD module.
 */
public final class LagInspectorRenderer {

    private LagInspectorRenderer() {
    }

    public static void render(GuiGraphicsExtractor extractor, Minecraft client, Module mod) {
        if (client == null || client.level == null || client.player == null || mod == null) return;
        LagInspectorManager.HighlightMode mode = LagInspectorManager.getHighlightMode();
        if (mode == LagInspectorManager.HighlightMode.NONE) return;

        // Periodically refresh snapshot while 3D chunk highlight is active
        LagInspectorManager.ScanSnapshot snap = LagInspectorManager.getLatest();
        if (System.currentTimeMillis() - snap.scannedAtMs() > 2500L) {
            snap = LagInspectorManager.scanNow(client);
        }

        GameRenderer gr = client.gameRenderer;
        int sw = extractor.guiWidth();
        int sh = extractor.guiHeight();
        float thickness = (float) LagInspectorManager.getNum("Line Thickness", 1.8);
        int bgColor = StarClient.getInstance() != null && StarClient.getInstance().getClientSettings() != null
                ? StarClient.getInstance().getClientSettings().getMenuBackgroundColor()
                : 0xFF0F172A;

        String banner;
        int bannerCol = 0xFFF59E0B;

        switch (mode) {
            case TOP_CHUNKS -> {
                int maxChunks = (int) Math.round(LagInspectorManager.getNum("Top Highlighted Chunks", 5.0));
                List<LagInspectorManager.ChunkHotspot> hot = snap.hotChunks();
                int shown = Math.min(maxChunks, hot.size());
                int maxScore = hot.isEmpty() ? 1 : Math.max(1, hot.get(0).score());
                for (int i = 0; i < shown; i++) {
                    LagInspectorManager.ChunkHotspot c = hot.get(i);
                    float ratio = (float) c.score() / maxScore;
                    int col = ratio > 0.7f ? 0xFFEF4444 : (ratio > 0.35f ? 0xFFF59E0B : 0xFF38BDF8);
                    drawHotspotChunk(extractor, gr, client, c, i + 1, col, thickness, sw, sh, bgColor);
                }
                banner = "🔥 Lag Inspector: Highlighting Top " + shown + " Hot Chunks";
                bannerCol = 0xFFEF4444;
            }
            case SINGLE_CHUNK -> {
                int fcx = LagInspectorManager.getFocusCx();
                int fcz = LagInspectorManager.getFocusCz();
                LagInspectorManager.ChunkHotspot found = null;
                for (LagInspectorManager.ChunkHotspot c : snap.hotChunks()) {
                    if (c.cx() == fcx && c.cz() == fcz) {
                        found = c;
                        break;
                    }
                }
                if (found != null) {
                    drawHotspotChunk(extractor, gr, client, found, 1, 0xFFEF4444, thickness, sw, sh, bgColor);
                    banner = String.format(Locale.US, "🔥 Hotspot Chunk [%d, %d] • %d Ent / %d BE (%s)",
                            fcx, fcz, found.entityCount(), found.blockEntityCount(), found.topCause());
                } else {
                    banner = String.format(Locale.US, "🔥 Focused Chunk [%d, %d]", fcx, fcz);
                }
                bannerCol = 0xFFEF4444;
            }
            case ENTITY_TYPE -> {
                String target = LagInspectorManager.getFocusTypeName();
                double range = LagInspectorManager.getNum("Scan Range", 96.0);
                double rangeSq = range * range;
                int count = 0;
                for (Entity e : client.level.entitiesForRendering()) {
                    if (e == null || e == client.player) continue;
                    if (client.player.distanceToSqr(e) > rangeSq) continue;
                    String type = e instanceof ItemEntity ? "Dropped Item" : e.getType().getDescription().getString();
                    if (!target.equals(type)) continue;
                    count++;
                    if (count <= 120) {
                        EspRenderUtil.drawBox3D(extractor, gr, e.getBoundingBox().inflate(0.05), sw, sh, thickness, 0xEEFB923C);
                    }
                }
                banner = "🐄 Lag Inspector: " + target + " (×" + count + " in range)";
                bannerCol = 0xFFFB923C;
            }
            case BLOCK_ENTITY_TYPE -> {
                String target = LagInspectorManager.getFocusTypeName();
                Level level = client.level;
                int range = (int) Math.round(LagInspectorManager.getNum("Scan Range", 96.0));
                int chunkRadius = Math.clamp((range >> 4) + 1, 2, 16);
                int pcx = client.player.chunkPosition().x();
                int pcz = client.player.chunkPosition().z();
                double rangeSq = (double) range * range;
                int count = 0;
                for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
                    for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                        int cx = pcx + dx;
                        int cz = pcz + dz;
                        if (!level.hasChunk(cx, cz)) continue;
                        LevelChunk chunk = level.getChunk(cx, cz);
                        for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                            BlockPos pos = entry.getKey();
                            if (client.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSq) {
                                continue;
                            }
                            String type = level.getBlockState(pos).getBlock().getName().getString();
                            if (!target.equals(type)) continue;
                            count++;
                            if (count <= 150) {
                                AABB box = new AABB(pos.getX(), pos.getY(), pos.getZ(),
                                        pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0).inflate(0.008);
                                EspRenderUtil.drawBox3D(extractor, gr, box, sw, sh, thickness, 0xEEA78BFA);
                            }
                        }
                    }
                }
                banner = "📦 Lag Inspector: " + target + " (×" + count + " in range)";
                bannerCol = 0xFFA78BFA;
            }
            default -> {
                return;
            }
        }

        // Top-center status pill
        int bw = client.font.width(banner) + 16;
        int bh = 16;
        int bx = (sw - bw) / 2;
        int by = 28;
        GuiRenderUtils.drawDropShadow(extractor, bx, by, bw, bh, 5, 3, 95);
        GuiRenderUtils.fillRoundedRect(extractor, bx, by, bw, bh, 5, (bgColor & 0x00FFFFFF) | 0xDC000000);
        GuiRenderUtils.drawRoundedOutline(extractor, bx, by, bw, bh, 5, (bannerCol & 0x00FFFFFF) | 0xBB000000);
        extractor.text(client.font, banner, bx + 8, by + 4, 0xFFF8FAFC, true);
    }

    private static void drawHotspotChunk(GuiGraphicsExtractor extractor, GameRenderer gr, Minecraft client,
                                         LagInspectorManager.ChunkHotspot c, int rank, int col,
                                         float thickness, int sw, int sh, int bgColor) {
        double minX = c.cx() << 4;
        double minZ = c.cz() << 4;
        double maxX = minX + 16.0;
        double maxZ = minZ + 16.0;
        double baseY = Math.floor(c.focusY()) - 1.0;
        double topY = baseY + 12.0;

        AABB box = new AABB(minX, baseY, minZ, maxX, topY, maxZ);
        EspRenderUtil.drawBox3D(extractor, gr, box, sw, sh, thickness, (col & 0x00FFFFFF) | 0xCC000000);

        Vec3 labelPos = EspRenderUtil.projectToScreen(gr, new Vec3(c.centerX(), topY + 0.8, c.centerZ()), sw, sh);
        if (labelPos == null) return;

        int dist = (int) Math.round(Math.hypot(c.centerX() - client.player.getX(), c.centerZ() - client.player.getZ()));
        String text = String.format(Locale.US, "#%d Chunk [%d,%d] • %d Ent / %d BE • %s (%dm)",
                rank, c.cx(), c.cz(), c.entityCount(), c.blockEntityCount(), c.topCause(), dist);
        int tw = client.font.width(text);
        int pw = tw + 10;
        int ph = 13;
        int lx = (int) Math.round(labelPos.x) - pw / 2;
        int ly = (int) Math.round(labelPos.y) - ph / 2;

        GuiRenderUtils.fillRoundedRect(extractor, lx, ly, pw, ph, 3, (bgColor & 0x00FFFFFF) | 0xE0000000);
        GuiRenderUtils.drawRoundedOutline(extractor, lx, ly, pw, ph, 3, (col & 0x00FFFFFF) | 0xBB000000);
        extractor.text(client.font, text, lx + 5, ly + 2, 0xFFF8FAFC, true);
    }
}
