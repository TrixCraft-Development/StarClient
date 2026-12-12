package net.starclient.gui;

import net.starclient.util.InputCompat;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.starclient.module.MobCapState;
import net.starclient.module.MobCapState.MobCapSnapshot;
import net.starclient.module.Module;
import org.joml.Vector3fc;

import java.util.Locale;

/**
 * Renders the {@code Mob Cap & Spheres} WORLD overlay:
 * <ol>
 *   <li>3D concentric spawn/despawn spheres (24m No-Spawn, 32m Random Despawn, 128m Instant Despawn)</li>
 *   <li>Pinned AFK center cube & floating coordinate badge</li>
 *   <li>Live Mob Cap HUD card with category progress bars and active-zone breakdown</li>
 * </ol>
 */
public final class MobCapRenderer {
    private static final int HUD_WIDTH = 172;
    private static final int SEGMENTS = 48;

    private static final double[] COS_TABLE = new double[SEGMENTS + 1];
    private static final double[] SIN_TABLE = new double[SEGMENTS + 1];

    private static final double[] RINGS_LAT_DEGREES = {-60.0, -30.0, 0.0, 30.0, 60.0};
    private static final double[] FULL_LAT_DEGREES = {-67.5, -45.0, -22.5, 0.0, 22.5, 45.0, 67.5};

    private static final ItemStack HEADER_ICON = new ItemStack(Items.ZOMBIE_HEAD);

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = (Math.PI * 2.0 * i) / SEGMENTS;
            COS_TABLE[i] = Math.cos(angle);
            SIN_TABLE[i] = Math.sin(angle);
        }
    }

    private MobCapRenderer() {}

    public static void render(GuiGraphicsExtractor extractor, Minecraft client, Module mod) {
        if (client == null || client.level == null || client.player == null || !MobCapState.isEnabled()) {
            return;
        }
        int screenW = extractor.guiWidth();
        int screenH = extractor.guiHeight();

        Vec3 center = MobCapState.getActiveCenter(client);
        if (center != null && MobCapState.isShowSpheres()) {
            renderWorldSpheres(extractor, client, center, screenW, screenH);
        }

        if (MobCapState.isShowHud()) {
            renderHudCard(extractor, client, mod, center, screenW, screenH);
        }
    }

    private static void renderWorldSpheres(GuiGraphicsExtractor extractor, Minecraft client,
                                           Vec3 center, int screenW, int screenH) {
        GameRenderer gr = client.gameRenderer;
        if (gr == null) return;

        int accent = MobCapState.getOverlayColor();
        boolean distinct = MobCapState.isDistinctSphereColors();
        float thickness = MobCapState.getLineThickness();
        String style = MobCapState.getSphereStyle();
        boolean showLabels = MobCapState.isShowSphereLabels();

        int color24 = distinct ? 0xBB34D399 : ((accent & 0x00FFFFFF) | 0xCC000000);
        int color32 = distinct ? 0x99FBBF24 : ((accent & 0x00FFFFFF) | 0x88000000);
        int color128 = distinct ? 0xBBF87171 : ((accent & 0x00FFFFFF) | 0xAA000000);

        if (MobCapState.isShow128m()) {
            drawSphereGeometry(extractor, gr, center, MobCapState.INSTANT_DESPAWN_RADIUS, color128, thickness, style, screenW, screenH, false);
            if (showLabels) {
                drawRimLabel(extractor, client, center, MobCapState.INSTANT_DESPAWN_RADIUS,
                        "128m Instant Despawn", distinct ? 0xFFFCA5A5 : accent, screenW, screenH);
            }
        }

        if (MobCapState.isShow32m()) {
            // Keep 32m clean as an equatorial ring unless Full Wireframe is explicitly chosen
            String style32 = "Full Wireframe".equals(style) ? "Rings" : "Equatorial Only";
            drawSphereGeometry(extractor, gr, center, MobCapState.RANDOM_DESPAWN_RADIUS, color32, Math.max(1.0F, thickness * 0.85F), style32, screenW, screenH, true);
            if (showLabels) {
                drawRimLabel(extractor, client, center, MobCapState.RANDOM_DESPAWN_RADIUS,
                        "32m Despawn", distinct ? 0xFFFDE68A : accent, screenW, screenH);
            }
        }

        if (MobCapState.isShow24m()) {
            drawSphereGeometry(extractor, gr, center, MobCapState.NO_SPAWN_RADIUS, color24, thickness, style, screenW, screenH, false);
            if (showLabels) {
                drawRimLabel(extractor, client, center, MobCapState.NO_SPAWN_RADIUS,
                        "24m No-Spawn", distinct ? 0xFF6EE7B7 : accent, screenW, screenH);
            }
        }

        // Draw pinned AFK center marker + vertical guide + distance pill
        if (MobCapState.isPinned()) {
            AABB centerBox = new AABB(
                    center.x - 0.35, center.y - 0.35, center.z - 0.35,
                    center.x + 0.35, center.y + 0.35, center.z + 0.35
            );
            EspRenderUtil.drawBox3D(extractor, gr, centerBox, screenW, screenH, Math.max(1.5F, thickness), accent);
            // Subtle vertical axis pole through the pinned AFK point
            EspRenderUtil.drawSegment3D(
                    extractor, gr,
                    new Vec3(center.x, center.y - 4.0, center.z),
                    new Vec3(center.x, center.y + 4.0, center.z),
                    screenW, screenH, 1.0F, (accent & 0x00FFFFFF) | 0x88000000
            );

            Vec3 labelPos = new Vec3(center.x, center.y + 0.95, center.z);
            Vec3 proj = EspRenderUtil.projectToScreen(gr, labelPos, screenW, screenH);
            if (proj != null) {
                int px = (int) Math.round(proj.x);
                int py = (int) Math.round(proj.y);
                if (px >= -100 && px <= screenW + 100 && py >= -20 && py <= screenH + 20) {
                    int dist = (int) Math.round(client.player.position().distanceTo(center));
                    String text = String.format(Locale.ROOT, "★ AFK Spot (%d, %d, %d) • %dm",
                            (int) Math.floor(center.x), (int) Math.floor(center.y), (int) Math.floor(center.z), dist);
                    drawFloatingPill(extractor, client.font, text, px, py, accent, MobCapState.getCardBackgroundColor());
                }
            }
        }
    }

    private static void drawSphereGeometry(GuiGraphicsExtractor extractor, GameRenderer gr,
                                           Vec3 center, double radius, int color, float thickness,
                                           String style, int screenW, int screenH, boolean lighterMeridians) {
        if ("Equatorial Only".equals(style)) {
            drawHorizontalRing(extractor, gr, center.x, center.y, center.z, radius, color, thickness, screenW, screenH);
            return;
        }

        boolean full = "Full Wireframe".equals(style);
        double[] latDegrees = full ? FULL_LAT_DEGREES : RINGS_LAT_DEGREES;
        int secondaryColor = (color & 0x00FFFFFF) | (((color >>> 24) * 65 / 100) << 24);
        float secThickness = Math.max(1.0F, thickness * 0.75F);

        // Latitude horizontal rings
        for (double deg : latDegrees) {
            double rad = Math.toRadians(deg);
            double ringR = radius * Math.cos(rad);
            double ringY = center.y + radius * Math.sin(rad);
            boolean equator = Math.abs(deg) < 0.01;
            drawHorizontalRing(extractor, gr, center.x, ringY, center.z, ringR,
                    equator ? color : secondaryColor, equator ? thickness : secThickness, screenW, screenH);
        }

        // Longitude vertical meridians
        int meridianCount = full ? 8 : (lighterMeridians ? 0 : 4);
        if (meridianCount > 0) {
            int meridianColor = (color & 0x00FFFFFF) | (((color >>> 24) * 55 / 100) << 24);
            for (int m = 0; m < meridianCount; m++) {
                double az = (Math.PI * m) / meridianCount;
                double cosAz = Math.cos(az);
                double sinAz = Math.sin(az);
                drawMeridianRing(extractor, gr, center, radius, cosAz, sinAz, meridianColor, secThickness, screenW, screenH);
            }
        }
    }

    private static void drawHorizontalRing(GuiGraphicsExtractor extractor, GameRenderer gr,
                                           double cx, double cy, double cz, double r,
                                           int color, float thickness, int screenW, int screenH) {
        Vec3 prev = new Vec3(cx + r * COS_TABLE[0], cy, cz + r * SIN_TABLE[0]);
        for (int i = 1; i <= SEGMENTS; i++) {
            Vec3 next = new Vec3(cx + r * COS_TABLE[i], cy, cz + r * SIN_TABLE[i]);
            EspRenderUtil.drawSegment3D(extractor, gr, prev, next, screenW, screenH, thickness, color);
            prev = next;
        }
    }

    private static void drawMeridianRing(GuiGraphicsExtractor extractor, GameRenderer gr,
                                         Vec3 center, double r, double cosAz, double sinAz,
                                         int color, float thickness, int screenW, int screenH) {
        Vec3 prev = new Vec3(
                center.x + r * COS_TABLE[0] * cosAz,
                center.y + r * SIN_TABLE[0],
                center.z + r * COS_TABLE[0] * sinAz
        );
        for (int i = 1; i <= SEGMENTS; i++) {
            Vec3 next = new Vec3(
                    center.x + r * COS_TABLE[i] * cosAz,
                    center.y + r * SIN_TABLE[i],
                    center.z + r * COS_TABLE[i] * sinAz
            );
            EspRenderUtil.drawSegment3D(extractor, gr, prev, next, screenW, screenH, thickness, color);
            prev = next;
        }
    }

    private static void drawRimLabel(GuiGraphicsExtractor extractor, Minecraft client,
                                     Vec3 center, double radius, String text, int textColor,
                                     int screenW, int screenH) {
        Camera cam = client.gameRenderer.mainCamera();
        if (cam == null) return;
        Vec3 camPos = cam.position();
        Vector3fc fwd = cam.forwardVector();

        // Pick a horizontal rim point aligned with the camera's forward look vector (or nearest rim if outside)
        double dirX;
        double dirZ;
        double horizDistSq = (camPos.x - center.x) * (camPos.x - center.x) + (camPos.z - center.z) * (camPos.z - center.z);
        if (horizDistSq > radius * radius * 1.1) {
            // Outside the sphere: place label on the near side facing the camera
            double inv = 1.0 / Math.sqrt(horizDistSq);
            dirX = (camPos.x - center.x) * inv;
            dirZ = (camPos.z - center.z) * inv;
        } else {
            // Inside the sphere: place label straight ahead on the equatorial rim
            double fLen = Math.hypot(fwd.x(), fwd.z());
            if (fLen < 1e-4) {
                dirX = 1.0;
                dirZ = 0.0;
            } else {
                dirX = fwd.x() / fLen;
                dirZ = fwd.z() / fLen;
            }
        }

        Vec3 rimPos = new Vec3(center.x + dirX * radius, center.y + 0.4, center.z + dirZ * radius);
        Vec3 proj = EspRenderUtil.projectToScreen(client.gameRenderer, rimPos, screenW, screenH);
        if (proj == null) return;

        int px = (int) Math.round(proj.x);
        int py = (int) Math.round(proj.y);
        if (px < 10 || px > screenW - 10 || py < 10 || py > screenH - 10) return;

        drawFloatingPill(extractor, client.font, text, px, py, textColor, MobCapState.getCardBackgroundColor());
    }

    private static void drawFloatingPill(GuiGraphicsExtractor extractor, Font font,
                                         String text, int cx, int cy, int accentColor, int bgColor) {
        int textW = font.width(text);
        int pillW = textW + 10;
        int pillH = 13;
        int x = cx - pillW / 2;
        int y = cy - pillH / 2;
        int bg = (bgColor & 0x00FFFFFF) | 0xD4000000;
        int border = (accentColor & 0x00FFFFFF) | 0x99000000;

        GuiRenderUtils.drawDropShadow(extractor, x, y, pillW, pillH, 4, 2, 45);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, pillW, pillH, 4, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, pillW, pillH, 4, border);
        GuiRenderUtils.drawText(extractor, font, text, x + 5, y + 3, accentColor, true);
    }

    private static void renderHudCard(GuiGraphicsExtractor extractor, Minecraft client, Module mod,
                                      Vec3 center, int screenW, int screenH) {
        Font font = client.font;
        MobCapSnapshot snap = MobCapState.getSnapshot(client);
        boolean allCats = MobCapState.isShowAllCategories();
        boolean pinned = MobCapState.isPinned();

        int accent = MobCapState.getOverlayColor();
        int cardBg = MobCapState.getCardBackgroundColor();
        int borderCol = (accent & 0x00FFFFFF) | 0x99000000;
        int dividerCol = (accent & 0x00FFFFFF) | 0x44000000;

        int rowCount = allCats ? 4 : 1;
        int cardW = HUD_WIDTH;
        int cardH = 8 + 18 + 4 + (rowCount * 19) + 4 + 24 + 6;

        int x;
        int y;
        String pos = MobCapState.getHudPosition();
        switch (pos) {
            case "Top Left" -> {
                x = 12;
                y = 12;
            }
            case "Bottom Left" -> {
                x = 12;
                y = screenH - cardH - 42;
            }
            case "Bottom Right" -> {
                x = screenW - cardW - 12;
                y = screenH - cardH - 42;
            }
            default -> {
                // "Top Right"
                x = screenW - cardW - 12;
                y = 12;
            }
        }
        x = Math.clamp(x, 6, Math.max(6, screenW - cardW - 6));
        y = Math.clamp(y, 6, Math.max(6, screenH - cardH - 6));

        GuiRenderUtils.drawDropShadow(extractor, x, y, cardW, cardH, 6, 3, 70);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, cardW, cardH, 6, cardBg);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, cardW, cardH, 6, borderCol);

        int curY = y + 8;

        // Header icon
        extractor.pose().pushMatrix();
        extractor.pose().translate(x + 7.0F, curY - 1.0F);
        extractor.pose().scale(0.875F, 0.875F);
        extractor.item(HEADER_ICON, 0, 0);
        extractor.pose().popMatrix();

        // Status pill (PINNED / LIVE)
        String badge = pinned ? "PINNED" : "LIVE";
        int badgeW = font.width(badge) + 8;
        int badgeX = x + cardW - 8 - badgeW;
        int badgeBg = (accent & 0x00FFFFFF) | (pinned ? 0x33000000 : 0x1E000000);
        int badgeBorder = (accent & 0x00FFFFFF) | (pinned ? 0xBB000000 : 0x66000000);
        GuiRenderUtils.fillRoundedRect(extractor, badgeX, curY, badgeW, 13, 4, badgeBg);
        GuiRenderUtils.drawRoundedOutline(extractor, badgeX, curY, badgeW, 13, 4, badgeBorder);
        GuiRenderUtils.drawText(extractor, font, badge, badgeX + 4, curY + 3, accent, true);

        // Header title
        GuiRenderUtils.drawText(extractor, font, "Mob Cap", x + 25, curY + 3, 0xFFF8FAFC, true);
        curY += 18;

        // Divider
        extractor.fill(x + 8, curY, x + cardW - 8, curY + 1, dividerCol);
        curY += 4;

        int barX = x + 8;
        int barW = cardW - 16;

        // Category rows
        drawCapRow(extractor, font, "Hostile", snap.hostile(), MobCapState.CAP_HOSTILE, accent, barX, curY, barW);
        curY += 19;

        if (allCats) {
            drawCapRow(extractor, font, "Passive", snap.passive(), MobCapState.CAP_PASSIVE, accent, barX, curY, barW);
            curY += 19;
            drawCapRow(extractor, font, "Water", snap.water(), MobCapState.CAP_WATER, accent, barX, curY, barW);
            curY += 19;
            drawCapRow(extractor, font, "Ambient", snap.ambient(), MobCapState.CAP_AMBIENT, accent, barX, curY, barW);
            curY += 19;
        }

        // Footer divider
        extractor.fill(x + 8, curY, x + cardW - 8, curY + 1, 0x2664748B);
        curY += 4;

        // Active spawn zone breakdown
        String zoneLine = String.format(Locale.ROOT, "24–128m: %d  •  <24m: %d",
                snap.hostileIn24To128m(), snap.hostileInside24m());
        GuiRenderUtils.drawText(extractor, font, zoneLine, barX, curY, 0xFFCBD5E1, false);
        curY += 11;

        // Pinned AFK info or keybind hint
        String centerLine;
        int centerCol;
        if (pinned && center != null) {
            int dist = (int) Math.round(client.player.position().distanceTo(center));
            centerLine = String.format(Locale.ROOT, "★ AFK: %d, %d, %d (%dm)",
                    (int) Math.floor(center.x), (int) Math.floor(center.y), (int) Math.floor(center.z), dist);
            centerCol = accent;
        } else {
            String keyLabel = formatKeyLabel(mod);
            centerLine = keyLabel != null
                    ? "Press [" + keyLabel + "] to Pin AFK Spot"
                    : "Center: Player (128m)";
            centerCol = 0xFF94A3B8;
        }
        String fittedCenter = GuiRenderUtils.truncate(font, centerLine, barW);
        GuiRenderUtils.drawText(extractor, font, fittedCenter, barX, curY, centerCol, false);
    }

    private static void drawCapRow(GuiGraphicsExtractor extractor, Font font,
                                   String label, int count, int cap, int accent,
                                   int x, int y, int width) {
        double ratio = cap > 0 ? (double) count / (double) cap : 0.0;
        int barColor;
        int countColor;
        if (ratio >= 0.95) {
            barColor = 0xFFEF4444;
            countColor = 0xFFFCA5A5;
        } else if (ratio >= 0.72) {
            barColor = 0xFFF59E0B;
            countColor = 0xFFFDE68A;
        } else {
            barColor = accent;
            countColor = 0xFFF1F5F9;
        }

        GuiRenderUtils.drawText(extractor, font, label, x, y, 0xFF94A3B8, false);
        String val = count + " / " + cap;
        int valW = font.width(val);
        GuiRenderUtils.drawText(extractor, font, val, x + width - valW, y, countColor, true);

        int trackY = y + 10;
        GuiRenderUtils.fillRoundedRect(extractor, x, trackY, width, 4, 2, 0xFF1E293B);
        int fillW = (int) Math.round(width * Math.clamp(ratio, 0.0, 1.0));
        if (fillW > 0) {
            GuiRenderUtils.fillRoundedRect(extractor, x, trackY, Math.max(3, fillW), 4, 2, barColor);
        }
    }

    private static String formatKeyLabel(Module mod) {
        if (mod == null) return "'";
        int key = mod.getKeyBind();
        if (key == InputCompat.KEY_UNKNOWN) return null;
        try {
            return InputCompat.keyboardType().getOrCreate(key).getDisplayName().getString().toUpperCase(Locale.ROOT);
        } catch (Throwable t) {
            return "'";
        }
    }
}
