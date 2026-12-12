package net.starclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.starclient.module.MountInspectorState;
import net.starclient.module.MountInspectorState.HerdScan;
import net.starclient.module.MountInspectorState.MountStats;
import net.starclient.module.MountInspectorState.SubjectKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders the {@code Mount Inspector} overlays:
 * <ol>
 *   <li>Floating 3D "★ BEST" herd highlight badges above nearby mounts</li>
 *   <li>Crosshair / riding HUD stat inspector card</li>
 *   <li>Glassmorphic side panel on Horse / Donkey / Mule / Llama / Camel inventory screens</li>
 * </ol>
 */
public final class MountInspectorRenderer {
    private static final int HUD_CARD_WIDTH = 188;
    private static final int INV_PANEL_WIDTH = 156;

    private record StatBarRow(String label, String valueText, double ratio, int barColor, String rangeHint) {
    }

    private record Chip(String text, int textColor, int borderColor) {
    }

    private MountInspectorRenderer() {}

    /**
     * Renders both 3D herd highlights and the crosshair/riding HUD card.
     */
    public static void renderHud(GuiGraphicsExtractor extractor, Minecraft client) {
        if (client == null || client.level == null || client.player == null || !MountInspectorState.isEnabled()) {
            return;
        }
        int screenW = extractor.guiWidth();
        int screenH = extractor.guiHeight();

        // 1. 3D Herd Best-Mount Highlights
        if (MountInspectorState.isHighlightBestInHerd()) {
            renderHerdBadges(extractor, client, screenW, screenH);
        }

        // 2. Crosshair / Riding Stat Card
        if (!MountInspectorState.isShowHudOverlay()) {
            return;
        }
        LivingEntity target = MountInspectorState.findTargetEntity(client);
        if (target == null) {
            return;
        }
        MountStats stats = MountInspectorState.inspect(client, target);
        if (stats == null) {
            return;
        }

        List<StatBarRow> rows = buildRows(stats, false);
        List<Chip> chips = buildChips(stats);
        int cardW = HUD_CARD_WIDTH;
        int cardH = computeCardHeight(client.font, stats, rows, chips, cardW, false);

        int x;
        int y;
        String pos = MountInspectorState.getHudPosition();
        switch (pos) {
            case "Crosshair Right" -> {
                x = screenW / 2 + 16;
                y = screenH / 2 - cardH / 2;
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
                // "Top Center"
                x = (screenW - cardW) / 2;
                y = 14;
            }
        }
        x = Math.clamp(x, 6, Math.max(6, screenW - cardW - 6));
        y = Math.clamp(y, 6, Math.max(6, screenH - cardH - 6));

        drawInspectorCard(extractor, client.font, stats, rows, chips, x, y, cardW, cardH, false);
    }

    /**
     * Renders the side stat panel beside Horse / Donkey / Mule / Llama / Camel inventory screens.
     */
    public static void renderInventoryPanel(GuiGraphicsExtractor extractor, LivingEntity mount,
                                            int screenWidth, int leftPos, int topPos,
                                            int imageWidth, int imageHeight) {
        if (mount == null || !MountInspectorState.isShowInventoryPanel()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        MountStats stats = MountInspectorState.inspect(client, mount);
        if (stats == null) {
            return;
        }

        List<StatBarRow> rows = buildRows(stats, true);
        List<Chip> chips = buildChips(stats);
        int panelW = INV_PANEL_WIDTH;
        int panelH = computeCardHeight(client.font, stats, rows, chips, panelW, true);

        int panelX = leftPos + imageWidth + 8;
        if (panelX + panelW > screenWidth - 6) {
            panelX = leftPos - panelW - 8;
        }
        if (panelX < 4) {
            panelX = 4;
        }
        int panelY = Math.max(6, topPos + Math.max(0, (imageHeight - panelH) / 2));

        drawInspectorCard(extractor, client.font, stats, rows, chips, panelX, panelY, panelW, panelH, true);
    }

    private static void renderHerdBadges(GuiGraphicsExtractor extractor, Minecraft client, int screenW, int screenH) {
        HerdScan scan = MountInspectorState.scanNearbyHerd(client);
        MountStats best = scan.bestMount();
        boolean showAll = MountInspectorState.isShowAllHerdTiers();
        if (best == null && !showAll) {
            return;
        }

        int accent = MountInspectorState.getOverlayColor();
        int cardBg = MountInspectorState.getCardBackgroundColor();
        int bestBg = (cardBg & 0x00FFFFFF) | 0xE6000000;
        int otherBg = (cardBg & 0x00FFFFFF) | 0xCC000000;

        Font font = client.font;
        List<MountStats> list = showAll ? scan.allMounts() : List.of(best);
        for (int i = 0; i < list.size(); i++) {
            MountStats ms = list.get(i);
            if (ms == null || ms.entity() == null || !ms.entity().isAlive()) continue;
            // Don't draw a floating pill right over the mount we're currently riding
            if (ms.entity() == client.player.getVehicle()) continue;

            boolean isBest = best != null && ms.entity() == best.entity();
            if (!isBest && !showAll) continue;

            LivingEntity ent = ms.entity();
            Vec3 anchor = new Vec3(ent.getX(), ent.getY() + ent.getBbHeight() + 0.55, ent.getZ());
            Vec3 proj = EspRenderUtil.projectToScreen(client.gameRenderer, anchor, screenW, screenH);
            if (proj == null) continue;

            int px = (int) Math.round(proj.x);
            int py = (int) Math.round(proj.y);
            if (px < -80 || px > screenW + 80 || py < -20 || py > screenH + 20) continue;

            String badgeText;
            if (isBest) {
                if (ms.hasSpeed()) {
                    badgeText = String.format(Locale.ROOT, "★ BEST  %s %d%%  %.1f b/s",
                            ms.tierLabel(), ms.ratingPercent(), ms.speedBps());
                } else if (ms.llamaStrength() > 0) {
                    badgeText = String.format(Locale.ROOT, "★ BEST  %s %d%%  %d Slots",
                            ms.tierLabel(), ms.ratingPercent(), ms.maxChestSlots());
                } else {
                    badgeText = String.format(Locale.ROOT, "★ BEST  %s %d%%",
                            ms.tierLabel(), ms.ratingPercent());
                }
            } else {
                badgeText = String.format(Locale.ROOT, "%s %d%%", ms.tierLabel(), ms.ratingPercent());
            }

            int textW = font.width(badgeText);
            int pillW = textW + 10;
            int pillH = 14;
            int pillX = px - pillW / 2;
            int pillY = py - pillH;

            int bg = isBest ? bestBg : otherBg;
            int border = isBest ? accent : ((ms.tierColor() & 0x00FFFFFF) | 0x88000000);
            int textCol = isBest ? accent : ms.tierColor();

            GuiRenderUtils.drawDropShadow(extractor, pillX, pillY, pillW, pillH, 4, 2, 50);
            GuiRenderUtils.fillRoundedRect(extractor, pillX, pillY, pillW, pillH, 4, bg);
            GuiRenderUtils.drawRoundedOutline(extractor, pillX, pillY, pillW, pillH, 4, border);
            GuiRenderUtils.drawText(extractor, font, badgeText, pillX + 5, pillY + 3, textCol, true);
        }
    }

    private static List<StatBarRow> buildRows(MountStats stats, boolean detailed) {
        List<StatBarRow> rows = new ArrayList<>(4);
        int accent = MountInspectorState.getOverlayColor();

        if (stats.hasSpeed()) {
            String hint = detailed && (stats.kind() == SubjectKind.HORSE || stats.kind() == SubjectKind.MULE)
                    ? "4.74–14.23 b/s" : null;
            rows.add(new StatBarRow(
                    "Speed",
                    String.format(Locale.ROOT, "%.2f b/s", stats.speedBps()),
                    stats.speedNorm(),
                    accent,
                    hint
            ));
        }

        if (stats.hasJump()) {
            String hint = detailed && (stats.kind() == SubjectKind.HORSE || stats.kind() == SubjectKind.MULE)
                    ? "1.15–5.29 blk" : null;
            rows.add(new StatBarRow(
                    "Jump",
                    String.format(Locale.ROOT, "%.2f blk", stats.jumpBlocks()),
                    stats.jumpNorm(),
                    accent,
                    hint
            ));
        }

        // Health row (always shown)
        String hpText;
        double heartsMax = stats.maxHealth() * 0.5;
        double heartsCur = stats.health() * 0.5;
        if (Math.abs(stats.health() - stats.maxHealth()) < 0.05) {
            hpText = String.format(Locale.ROOT, "%.0f HP (%.1f❤)", stats.maxHealth(), heartsMax);
        } else {
            hpText = String.format(Locale.ROOT, "%.0f/%.0f (%.1f❤)", stats.health(), stats.maxHealth(), heartsCur);
        }
        String hpHint = detailed && stats.kind().isHerdRatedMount() && stats.kind() != SubjectKind.CAMEL
                ? "15–30 HP" : null;
        double hpRatio = stats.health() / Math.max(1.0, stats.maxHealth());
        int hpColor = (stats.kind().isPet() && hpRatio < 0.70)
                ? healthRatioColor(hpRatio)
                : accent;
        rows.add(new StatBarRow("Health", hpText, stats.healthNorm(), hpColor, hpHint));

        // Storage / Llama Strength row
        if (stats.llamaStrength() > 0) {
            double strNorm = Math.clamp((stats.llamaStrength() - 1.0) / 4.0, 0.0, 1.0);
            String slotVal = stats.chestSlots() > 0
                    ? String.format(Locale.ROOT, "%d Slots (Str %d/5)", stats.chestSlots(), stats.llamaStrength())
                    : String.format(Locale.ROOT, "0/%d Slots (Str %d/5)", stats.maxChestSlots(), stats.llamaStrength());
            rows.add(new StatBarRow("Storage", slotVal, strNorm, accent, detailed ? "3–15 Slots" : null));
        } else if (stats.chestSlots() >= 0) {
            double fill = stats.chestSlots() > 0 ? 1.0 : 0.0;
            String slotVal = stats.chestSlots() > 0
                    ? stats.chestSlots() + " Chest Slots"
                    : "No Chest (0/" + stats.maxChestSlots() + ")";
            rows.add(new StatBarRow("Storage", slotVal, fill, stats.chestSlots() > 0 ? accent : 0xFF64748B, null));
        }

        // Wolf combat stats row
        if (stats.kind() == SubjectKind.WOLF && stats.attackDamage() > 0.0) {
            String dmgText = String.format(Locale.ROOT, "%.1f DMG", stats.attackDamage());
            if (stats.armorValue() > 0) {
                dmgText += " • " + stats.armorValue() + " DEF";
            }
            double norm = Math.clamp(stats.attackDamage() / 6.0, 0.0, 1.0);
            rows.add(new StatBarRow("Combat", dmgText, norm, accent, null));
        }

        return rows;
    }

    private static List<Chip> buildChips(MountStats stats) {
        List<Chip> chips = new ArrayList<>(5);
        int accent = MountInspectorState.getOverlayColor();
        int accentBorder = (accent & 0x00FFFFFF) | 0x66000000;

        if (stats.isBaby()) {
            chips.add(new Chip("Baby", 0xFFFDE68A, 0x66FBBF24));
        }

        if (stats.kind() != SubjectKind.STRIDER && stats.kind() != SubjectKind.PIG && stats.kind() != SubjectKind.HAPPY_GHAST) {
            if (stats.isTamed()) {
                chips.add(new Chip("Tamed", 0xFF34D399, 0x5534D399));
            } else {
                chips.add(new Chip("Wild", 0xFF94A3B8, 0x4464748B));
            }
        }

        if (stats.kind().isPet() && stats.isTamed()) {
            chips.add(stats.isSitting()
                    ? new Chip("Sitting", 0xFFFBBF24, 0x55FBBF24)
                    : new Chip("Following", accent, accentBorder));
        } else if (stats.isSaddled()) {
            String saddleWord = stats.kind() == SubjectKind.HAPPY_GHAST ? "Harness" : "Saddled";
            chips.add(new Chip(saddleWord, accent, accentBorder));
        }

        if (stats.passengerSeats() > 1) {
            chips.add(new Chip(stats.passengerSeats() + " Seats", accent, accentBorder));
        }

        if (stats.ownerName() != null && !stats.ownerName().isEmpty()) {
            chips.add(new Chip("Owner: " + stats.ownerName(), 0xFFE2E8F0, 0x4494A3B8));
        }

        if (stats.collarColorName() != null && !stats.collarColorName().isEmpty()) {
            chips.add(new Chip(stats.collarColorName() + " Collar", 0xFFCBD5E1, 0x4464748B));
        }

        ItemStack gear = stats.bodyGear();
        if (gear != null && !gear.isEmpty() && stats.kind() != SubjectKind.HAPPY_GHAST) {
            String gearName = gear.getHoverName().getString();
            if (gear.isDamageableItem() && gear.getMaxDamage() > 0) {
                int rem = gear.getMaxDamage() - gear.getDamageValue();
                gearName = shortGearName(gearName) + " " + rem + "/" + gear.getMaxDamage();
            } else {
                gearName = shortGearName(gearName);
            }
            chips.add(new Chip(gearName, accent, accentBorder));
        }

        return chips;
    }

    private static int computeCardHeight(Font font, MountStats stats, List<StatBarRow> rows,
                                         List<Chip> chips, int cardW, boolean detailed) {
        int h = 8; // top padding
        h += 18;   // header row (icon + name + tier badge)
        if (stats.variantDetail() != null && !stats.variantDetail().isEmpty()) {
            h += 11; // variant/subtitle row
        }
        h += 4; // separator gap

        int rowStep = detailed ? 24 : 20;
        h += rows.size() * rowStep;

        if (!chips.isEmpty()) {
            h += 4;
            int chipRows = measureChipRows(font, chips, cardW - 16);
            h += chipRows * 14;
        }

        h += 6; // bottom padding
        return h;
    }

    private static void drawInspectorCard(GuiGraphicsExtractor extractor, Font font,
                                          MountStats stats, List<StatBarRow> rows, List<Chip> chips,
                                          int x, int y, int cardW, int cardH, boolean detailed) {
        int accent = MountInspectorState.getOverlayColor();
        int cardBg = MountInspectorState.getCardBackgroundColor();
        int borderColor = (accent & 0x00FFFFFF) | 0x99000000;
        int dividerColor = (accent & 0x00FFFFFF) | 0x44000000;

        GuiRenderUtils.drawDropShadow(extractor, x, y, cardW, cardH, 6, 3, 70);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, cardW, cardH, 6, cardBg);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, cardW, cardH, 6, borderColor);

        int curY = y + 8;

        // Icon (14x14 scaled from 16x16 item)
        ItemStack icon = stats.icon();
        if (icon != null && !icon.isEmpty()) {
            extractor.pose().pushMatrix();
            extractor.pose().translate(x + 7.0F, curY - 1.0F);
            extractor.pose().scale(0.875F, 0.875F);
            extractor.item(icon, 0, 0);
            extractor.pose().popMatrix();
        }

        // Tier pill on the right (if rated)
        int rightEdge = x + cardW - 8;
        if (stats.ratingPercent() >= 0) {
            String tierText = stats.tierLabel() + " " + stats.ratingPercent() + "%";
            int pillW = font.width(tierText) + 10;
            int pillH = 13;
            int pillX = rightEdge - pillW;
            int pillY = curY;
            int pillBg = (stats.tierColor() & 0x00FFFFFF) | 0x26000000;
            int pillBorder = (stats.tierColor() & 0x00FFFFFF) | 0xAA000000;
            GuiRenderUtils.fillRoundedRect(extractor, pillX, pillY, pillW, pillH, 4, pillBg);
            GuiRenderUtils.drawRoundedOutline(extractor, pillX, pillY, pillW, pillH, 4, pillBorder);
            GuiRenderUtils.drawText(extractor, font, tierText, pillX + 5, pillY + 3, stats.tierColor(), true);
            rightEdge = pillX - 5;
        }

        // Title
        int titleX = x + 25;
        int maxTitleW = Math.max(24, rightEdge - titleX);
        String title = GuiRenderUtils.truncate(font, stats.displayName(), maxTitleW);
        GuiRenderUtils.drawText(extractor, font, title, titleX, curY + 3, 0xFFF8FAFC, true);
        curY += 18;

        // Subtitle (coat / markings / pet status)
        if (stats.variantDetail() != null && !stats.variantDetail().isEmpty()) {
            String sub = GuiRenderUtils.truncate(font, stats.variantDetail(), cardW - 16);
            GuiRenderUtils.drawText(extractor, font, sub, x + 8, curY, 0xFF94A3B8, false);
            curY += 11;
        }

        // Subtle divider line
        extractor.fill(x + 8, curY, x + cardW - 8, curY + 1, dividerColor);
        curY += 4;

        // Stat bar rows
        int barX = x + 8;
        int barW = cardW - 16;
        int rowStep = detailed ? 24 : 20;
        for (int i = 0; i < rows.size(); i++) {
            StatBarRow row = rows.get(i);
            GuiRenderUtils.drawText(extractor, font, row.label(), barX, curY, 0xFF94A3B8, false);

            int valW = font.width(row.valueText());
            int valX = Math.max(barX + font.width(row.label()) + 4, barX + barW - valW);
            GuiRenderUtils.drawText(extractor, font, row.valueText(), valX, curY, 0xFFF1F5F9, true);

            // Progress bar track
            int trackY = curY + 10;
            int trackH = 4;
            GuiRenderUtils.fillRoundedRect(extractor, barX, trackY, barW, trackH, 2, 0xFF1E293B);
            int fillW = (int) Math.round(barW * Math.clamp(row.ratio(), 0.0, 1.0));
            if (fillW > 0) {
                GuiRenderUtils.fillRoundedRect(extractor, barX, trackY, Math.max(3, fillW), trackH, 2, row.barColor());
            }

            if (detailed && row.rangeHint() != null) {
                extractor.pose().pushMatrix();
                extractor.pose().translate((float) barX, (float) (trackY + 5));
                extractor.pose().scale(0.72F, 0.72F);
                extractor.text(font, "Vanilla: " + row.rangeHint(), 0, 0, 0xFF64748B, false);
                extractor.pose().popMatrix();
            }

            curY += rowStep;
        }

        // Wrapped status chips
        if (!chips.isEmpty()) {
            curY += 4;
            int cx = x + 8;
            int maxRight = x + cardW - 8;
            for (int i = 0; i < chips.size(); i++) {
                Chip chip = chips.get(i);
                int cw = font.width(chip.text()) + 8;
                if (cx + cw > maxRight && cx > x + 8) {
                    cx = x + 8;
                    curY += 14;
                }
                int chipDrawW = Math.min(cw, maxRight - cx);
                String chipText = chipDrawW < cw ? GuiRenderUtils.truncate(font, chip.text(), chipDrawW - 6) : chip.text();
                GuiRenderUtils.fillRoundedRect(extractor, cx, curY, chipDrawW, 12, 3, 0xAA1E293B);
                GuiRenderUtils.drawRoundedOutline(extractor, cx, curY, chipDrawW, 12, 3, chip.borderColor());
                GuiRenderUtils.drawText(extractor, font, chipText, cx + 4, curY + 2, chip.textColor(), false);
                cx += chipDrawW + 4;
            }
        }
    }

    private static int measureChipRows(Font font, List<Chip> chips, int maxWidth) {
        int rows = 1;
        int curW = 0;
        for (int i = 0; i < chips.size(); i++) {
            int cw = font.width(chips.get(i).text()) + 8;
            if (curW > 0 && curW + cw > maxWidth) {
                rows++;
                curW = cw + 4;
            } else {
                curW += cw + 4;
            }
        }
        return rows;
    }

    private static int healthRatioColor(double ratio) {
        if (ratio >= 0.70) return 0xFF34D399;
        if (ratio >= 0.35) return 0xFFFBBF24;
        return 0xFFEF4444;
    }

    private static String shortGearName(String raw) {
        if (raw == null) return "";
        return raw.replace(" Horse Armor", " Armor")
                .replace(" Carpet", " Carpet");
    }
}
