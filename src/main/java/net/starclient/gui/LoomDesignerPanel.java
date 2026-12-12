package net.starclient.gui;

import net.starclient.util.SoundCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.module.LoomDesignerManager;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Interactive glassmorphic Loom Banner Designer & Pattern Guide rendered beside
 * Minecraft's Loom UI ("Loom Designer" WORLD module):
 * - Browse built-in & custom saved banner recipes with authentic 3D banner previews.
 * - Save any banner currently in the Loom slot (or result slot) into a reusable recipe.
 * - Follow live step-by-step crafting progress with inventory Dye & Pattern item checks,
 *   plus 1-click Auto-Select Pattern inside the Loom!
 */
public final class LoomDesignerPanel {

    private static final int PANEL_W = 186;
    private static final int GALLERY_ROW_H = 26;
    private static final int STEP_ROW_H = 22;

    private static LoomDesignerManager.BannerPreset selectedPreset = null;
    private static double scroll = 0.0;
    private static String feedback = "";
    private static long feedbackUntilMs = 0L;

    // Cached geometry for hit-testing
    private static int panelX, panelY, panelH;
    private static LoomMenu activeMenu;

    private LoomDesignerPanel() {
    }

    public static void reset() {
        scroll = 0.0;
        activeMenu = null;
    }

    public static void render(GuiGraphicsExtractor graphics, LoomMenu menu,
                              int screenW, int leftPos, int topPos, int imageWidth, int imageHeight,
                              int mouseX, int mouseY) {
        if (!LoomDesignerManager.isEnabled() || menu == null) return;
        activeMenu = menu;

        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        StarClient sc = StarClient.getInstance();
        ClientSettings cs = sc != null ? sc.getClientSettings() : null;

        int accent = cs != null ? cs.getMenuAccentColor() : 0xFF38BDF8;
        int bg = cs != null ? (0xEE000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF)) : 0xEE0F172A;
        int bgDark = cs != null ? cs.getMenuBackgroundDarkColor() : 0xFF0A101E;
        int surface = cs != null ? cs.getMenuSurfaceColor() : 0xFF162032;
        int surfaceHov = cs != null ? cs.getMenuSurfaceHoverColor() : 0xFF1E293B;
        int border = cs != null ? cs.getMenuBorderColor() : 0xFF334155;

        panelX = leftPos + imageWidth + 6;
        if (panelX + PANEL_W > screenW - 4) {
            panelX = Math.max(4, leftPos - PANEL_W - 6);
        }
        panelY = topPos;
        panelH = Math.max(166, imageHeight);

        GuiRenderUtils.drawDropShadow(graphics, panelX, panelY, PANEL_W, panelH, 6, 4, 115);
        GuiRenderUtils.fillRoundedRect(graphics, panelX, panelY, PANEL_W, panelH, 6, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, panelX, panelY, PANEL_W, panelH, 6, border);

        Map<Item, Integer> ownedCounts = collectOwnedCounts(client, menu);

        if (selectedPreset == null) {
            renderGalleryView(graphics, client, font, menu, ownedCounts, mouseX, mouseY, accent, bgDark, surface, surfaceHov, border);
        } else {
            renderGuideView(graphics, client, font, menu, selectedPreset, ownedCounts, mouseX, mouseY, accent, bgDark, surface, surfaceHov, border);
        }
    }

    // -------------------------------------------------------------------------
    // 1. Design Gallery View
    // -------------------------------------------------------------------------

    private static void renderGalleryView(GuiGraphicsExtractor graphics, Minecraft client, Font font,
                                          LoomMenu menu, Map<Item, Integer> ownedCounts,
                                          int mouseX, int mouseY,
                                          int accent, int bgDark, int surface, int surfaceHov, int border) {
        // Header
        GuiRenderUtils.fillRoundedRect(graphics, panelX, panelY, PANEL_W, 22, 6, surface);
        graphics.fill(panelX, panelY + 21, panelX + PANEL_W, panelY + 22, border);
        GuiRenderUtils.drawText(graphics, font, "🏳 Loom Designer", panelX + 7, panelY + 7, accent, true);

        // [★ Save] button in header
        boolean canSave = findSaveableBanner(menu) != null;
        int saveW = 44;
        int saveX = panelX + PANEL_W - saveW - 5;
        int saveY = panelY + 4;
        boolean saveHov = canSave && hovered(mouseX, mouseY, saveX, saveY, saveW, 14);
        GuiRenderUtils.fillRoundedRect(graphics, saveX, saveY, saveW, 14, 3,
                canSave ? (saveHov ? GuiRenderUtils.withAlpha(accent, 75) : bgDark) : 0x550A101E);
        GuiRenderUtils.drawRoundedOutline(graphics, saveX, saveY, saveW, 14, 3, canSave ? accent : border);
        GuiRenderUtils.drawCenteredText(graphics, font, "★ Save", saveX + saveW / 2, saveY + 3,
                canSave ? 0xFFFFFFFF : 0xFF475569);

        List<LoomDesignerManager.BannerPreset> presets = LoomDesignerManager.getAllPresets();
        boolean showChecks = LoomDesignerManager.getBool("Check Inventory Dyes", true);

        int listTop = panelY + 26;
        int listBottom = panelY + panelH - (hasFeedback() ? 18 : 6);
        int listH = Math.max(30, listBottom - listTop);
        int totalH = Math.max(0, presets.size() * (GALLERY_ROW_H + 3) - 3);
        int maxScroll = Math.max(0, totalH - listH);
        scroll = Math.clamp(scroll, 0.0, maxScroll);

        graphics.enableScissor(panelX + 4, listTop, panelX + PANEL_W - 4, listBottom);
        int ry = (int) Math.round(listTop - scroll);
        int rx = panelX + 6;
        int rw = PANEL_W - (maxScroll > 0 ? 15 : 12);

        for (LoomDesignerManager.BannerPreset preset : presets) {
            if (ry + GALLERY_ROW_H >= listTop && ry <= listBottom) {
                int delX = rx + rw - 14;
                boolean canDel = !preset.builtIn();
                boolean delHov = canDel && mouseY >= listTop && mouseY <= listBottom && hovered(mouseX, mouseY, delX, ry + 6, 12, 12);
                boolean rowHov = !delHov && mouseY >= listTop && mouseY <= listBottom && hovered(mouseX, mouseY, rx, ry, rw, GALLERY_ROW_H);

                GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, GALLERY_ROW_H, 4, rowHov ? surfaceHov : bgDark);
                GuiRenderUtils.drawRoundedOutline(graphics, rx, ry, rw, GALLERY_ROW_H, 4,
                        rowHov ? accent : 0x26FFFFFF);

                ItemStack preview = LoomDesignerManager.buildPreviewStack(client, preset);
                graphics.item(preview, rx + 4, ry + 5);

                int textMaxW = rw - (canDel ? 40 : 28);
                String name = GuiRenderUtils.truncate(font, preset.name(), textMaxW);
                graphics.text(font, name, rx + 23, ry + 4, rowHov ? 0xFFFFFFFF : 0xFFE2E8F0, false);

                String sub;
                int subCol;
                if (showChecks) {
                    int missing = countMissingMaterials(preset, ownedCounts);
                    if (missing == 0) {
                        sub = "✓ Ready • " + preset.layers().size() + " layers";
                        subCol = 0xFF34D399;
                    } else {
                        sub = preset.layers().size() + " layers • Need " + missing;
                        subCol = 0xFF94A3B8;
                    }
                } else {
                    sub = LoomDesignerManager.formatColorName(preset.baseColor()) + " • " + preset.layers().size() + " layers";
                    subCol = 0xFF94A3B8;
                }
                graphics.text(font, GuiRenderUtils.truncate(font, sub, textMaxW), rx + 23, ry + 15, subCol, false);

                if (canDel) {
                    GuiRenderUtils.fillRoundedRect(graphics, delX, ry + 6, 12, 12, 3, delHov ? 0x66EF4444 : 0x22FFFFFF);
                    GuiRenderUtils.drawCenteredText(graphics, font, "✕", delX + 6, ry + 8, delHov ? 0xFFFCA5A5 : 0xFF94A3B8);
                }
            }
            ry += GALLERY_ROW_H + 3;
        }
        graphics.disableScissor();

        if (maxScroll > 0) {
            int sbX = panelX + PANEL_W - 6;
            int thumbH = Math.max(16, (int) ((double) listH * listH / Math.max(1, totalH)));
            int thumbY = listTop + (int) ((listH - thumbH) * (scroll / maxScroll));
            GuiRenderUtils.fillRoundedRect(graphics, sbX, listTop, 2, listH, 1, 0x22FFFFFF);
            GuiRenderUtils.fillRoundedRect(graphics, sbX, thumbY, 2, thumbH, 1, accent);
        }

        if (hasFeedback()) {
            GuiRenderUtils.drawCenteredText(graphics, font, feedback, panelX + PANEL_W / 2, panelY + panelH - 13, 0xFF34D399);
        }
    }

    // -------------------------------------------------------------------------
    // 2. Step-by-Step Banner Guide & 1-Click Auto-Select Pattern
    // -------------------------------------------------------------------------

    private static void renderGuideView(GuiGraphicsExtractor graphics, Minecraft client, Font font,
                                        LoomMenu menu, LoomDesignerManager.BannerPreset preset,
                                        Map<Item, Integer> ownedCounts,
                                        int mouseX, int mouseY,
                                        int accent, int bgDark, int surface, int surfaceHov, int border) {
        // Header with [←] Back button, 3D banner preview, and name
        GuiRenderUtils.fillRoundedRect(graphics, panelX, panelY, PANEL_W, 24, 6, surface);
        graphics.fill(panelX, panelY + 23, panelX + PANEL_W, panelY + 24, border);

        boolean backHov = hovered(mouseX, mouseY, panelX + 5, panelY + 5, 18, 14);
        GuiRenderUtils.fillRoundedRect(graphics, panelX + 5, panelY + 5, 18, 14, 3, backHov ? surfaceHov : bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, panelX + 5, panelY + 5, 18, 14, 3, backHov ? accent : border);
        GuiRenderUtils.drawCenteredText(graphics, font, "←", panelX + 14, panelY + 8, 0xFFF8FAFC);

        ItemStack preview = LoomDesignerManager.buildPreviewStack(client, preset);
        graphics.item(preview, panelX + 26, panelY + 4);
        graphics.text(font, GuiRenderUtils.truncate(font, preset.name(), PANEL_W - 50), panelX + 45, panelY + 8, accent, true);

        // Evaluate live crafting progress from Loom's Banner slot
        ItemStack loomBanner = menu.getBannerSlot().getItem();
        boolean baseMatches = !loomBanner.isEmpty()
                && loomBanner.getItem() instanceof BannerItem bi
                && bi.getColor() == preset.baseDyeColor();
        int matchedLayers = baseMatches ? countMatchedPrefixLayers(loomBanner, preset) : 0;
        boolean complete = baseMatches && matchedLayers >= preset.layers().size();

        // Base Banner status banner
        int y = panelY + 28;
        int baseCardH = 18;
        int baseCol = complete ? 0xFF34D399 : (baseMatches ? 0xFF38BDF8 : 0xFFFBBF24);
        GuiRenderUtils.fillRoundedRect(graphics, panelX + 6, y, PANEL_W - 12, baseCardH, 4, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, panelX + 6, y, PANEL_W - 12, baseCardH, 4, (baseCol & 0x00FFFFFF) | 0x88000000);

        String baseStatus;
        if (complete) {
            baseStatus = "✓ Design Complete!";
        } else if (baseMatches) {
            baseStatus = "Step " + (matchedLayers + 1) + "/" + preset.layers().size() + " • " + LoomDesignerManager.formatColorName(preset.baseColor()) + " Base";
        } else {
            boolean hasBase = ownedCounts.getOrDefault(LoomDesignerManager.getBannerItem(preset.baseDyeColor()), 0) > 0;
            baseStatus = (hasBase ? "Place " : "Need ") + LoomDesignerManager.formatColorName(preset.baseColor()) + " Banner";
        }
        graphics.text(font, GuiRenderUtils.truncate(font, baseStatus, PANEL_W - 22), panelX + 11, y + 5, baseCol, false);
        y += baseCardH + 4;

        // Scrollable Steps List
        int footerH = 26;
        int listTop = y;
        int listBottom = panelY + panelH - footerH - 4;
        int listH = Math.max(24, listBottom - listTop);
        List<LoomDesignerManager.BannerLayer> layers = preset.layers();
        int totalH = Math.max(0, layers.size() * (STEP_ROW_H + 3) - 3);
        int maxScroll = Math.max(0, totalH - listH);
        scroll = Math.clamp(scroll, 0.0, maxScroll);

        boolean autoSelectEnabled = LoomDesignerManager.getBool("Auto-Select Pattern", true);

        graphics.enableScissor(panelX + 4, listTop, panelX + PANEL_W - 4, listBottom);
        int ry = (int) Math.round(listTop - scroll);
        int rx = panelX + 6;
        int rw = PANEL_W - (maxScroll > 0 ? 15 : 12);

        for (int i = 0; i < layers.size(); i++) {
            LoomDesignerManager.BannerLayer layer = layers.get(i);
            if (ry + STEP_ROW_H >= listTop && ry <= listBottom) {
                boolean done = baseMatches && i < matchedLayers;
                boolean isNext = !complete && i == matchedLayers;
                boolean hov = mouseY >= listTop && mouseY <= listBottom && hovered(mouseX, mouseY, rx, ry, rw, STEP_ROW_H);

                int fill = done ? 0x2810B981 : (isNext ? GuiRenderUtils.withAlpha(accent, hov ? 65 : 38) : (hov ? surfaceHov : bgDark));
                int outline = done ? 0x8834D399 : (isNext ? accent : 0x26FFFFFF);
                GuiRenderUtils.fillRoundedRect(graphics, rx, ry, rw, STEP_ROW_H, 4, fill);
                GuiRenderUtils.drawRoundedOutline(graphics, rx, ry, rw, STEP_ROW_H, 4, outline);

                // Dye icon
                Item dyeItem = LoomDesignerManager.getDyeItem(layer.dyeColor());
                graphics.pose().pushMatrix();
                graphics.pose().translate(rx + 3, ry + 4);
                graphics.pose().scale(0.85f, 0.85f);
                graphics.item(new ItemStack(dyeItem), 0, 0);
                graphics.pose().popMatrix();

                String patName = LoomDesignerManager.formatPatternName(layer.patternPath());
                Item reqPatItem = LoomDesignerManager.getRequiredPatternItem(layer.patternPath());
                String badge = done ? "✓" : (isNext && autoSelectEnabled ? "▶ Pick" : ("#" + (i + 1)));
                int bw = font.width(badge) + 6;

                graphics.text(font, GuiRenderUtils.truncate(font, patName, rw - bw - 26),
                        rx + 20, ry + 3, done ? 0xFF6EE7B7 : 0xFFF8FAFC, false);

                String subLine = LoomDesignerManager.formatColorName(layer.colorName()) + " Dye"
                        + (reqPatItem != null ? " • Pattern Item" : "");
                boolean hasDye = ownedCounts.getOrDefault(dyeItem, 0) > 0;
                int subCol = done ? 0xFF34D399 : (hasDye ? 0xFF94A3B8 : 0xFFF87171);
                graphics.text(font, GuiRenderUtils.truncate(font, subLine, rw - bw - 26), rx + 20, ry + 12, subCol, false);

                // Step status / Click-to-Select badge
                int bx = rx + rw - bw - 3;
                int bCol = done ? 0xFF34D399 : (isNext ? accent : 0xFF64748B);
                graphics.text(font, badge, bx + 3, ry + 7, bCol, isNext);
            }
            ry += STEP_ROW_H + 3;
        }
        graphics.disableScissor();

        if (maxScroll > 0) {
            int sbX = panelX + PANEL_W - 6;
            int thumbH = Math.max(14, (int) ((double) listH * listH / Math.max(1, totalH)));
            int thumbY = listTop + (int) ((listH - thumbH) * (scroll / maxScroll));
            GuiRenderUtils.fillRoundedRect(graphics, sbX, listTop, 2, listH, 1, 0x22FFFFFF);
            GuiRenderUtils.fillRoundedRect(graphics, sbX, thumbY, 2, thumbH, 1, accent);
        }

        // Bottom Materials Strip (Dyes + Pattern items required)
        int footY = panelY + panelH - footerH;
        graphics.fill(panelX + 6, footY - 2, panelX + PANEL_W - 6, footY - 1, border);
        if (hasFeedback()) {
            GuiRenderUtils.drawCenteredText(graphics, font, feedback, panelX + PANEL_W / 2, footY + 8, 0xFF34D399);
        } else {
            Map<Item, Integer> needed = computeRequiredItems(preset);
            int ix = panelX + 7;
            for (Map.Entry<Item, Integer> entry : needed.entrySet()) {
                if (ix + 24 > panelX + PANEL_W - 6) break;
                Item item = entry.getKey();
                int req = entry.getValue();
                int have = ownedCounts.getOrDefault(item, 0);
                boolean ok = have >= req;
                graphics.pose().pushMatrix();
                graphics.pose().translate(ix, footY + 3);
                graphics.pose().scale(0.85f, 0.85f);
                graphics.item(new ItemStack(item), 0, 0);
                graphics.pose().popMatrix();
                String cnt = String.valueOf(req);
                graphics.text(font, cnt, ix + 13, footY + 12, ok ? 0xFF34D399 : 0xFFF87171, true);
                ix += 24;
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Mouse & Scroll Interaction
    // -------------------------------------------------------------------------

    public static boolean handleMouseClick(MouseButtonEvent event) {
        if (!LoomDesignerManager.isEnabled() || activeMenu == null) return false;
        double mx = event.x();
        double my = event.y();
        if (!hovered(mx, my, panelX, panelY, PANEL_W, panelH)) return false;

        Minecraft client = Minecraft.getInstance();

        if (selectedPreset == null) {
            // [★ Save] button
            int saveW = 44;
            int saveX = panelX + PANEL_W - saveW - 5;
            int saveY = panelY + 4;
            if (hovered(mx, my, saveX, saveY, saveW, 14)) {
                ItemStack banner = findSaveableBanner(activeMenu);
                if (banner != null) {
                    playClick();
                    LoomDesignerManager.BannerPreset saved = LoomDesignerManager.saveFromBannerStack(banner);
                    if (saved != null) {
                        setFeedback("★ Saved \"" + saved.name() + "\"!");
                    }
                }
                return true;
            }

            // Gallery rows
            List<LoomDesignerManager.BannerPreset> presets = LoomDesignerManager.getAllPresets();
            int listTop = panelY + 26;
            int listBottom = panelY + panelH - 6;
            if (my >= listTop && my <= listBottom) {
                int ry = (int) Math.round(listTop - scroll);
                int rx = panelX + 6;
                int rw = PANEL_W - 12;
                for (LoomDesignerManager.BannerPreset preset : presets) {
                    if (hovered(mx, my, rx, ry, rw, GALLERY_ROW_H)) {
                        playClick();
                        int delX = rx + rw - 14;
                        if (!preset.builtIn() && hovered(mx, my, delX, ry + 6, 12, 12)) {
                            LoomDesignerManager.deleteCustomPreset(preset.id());
                            setFeedback("Deleted preset");
                            return true;
                        }
                        selectedPreset = preset;
                        scroll = 0.0;
                        return true;
                    }
                    ry += GALLERY_ROW_H + 3;
                }
            }
            return true;
        } else {
            // [←] Back button
            if (hovered(mx, my, panelX + 5, panelY + 5, 18, 14)) {
                playClick();
                selectedPreset = null;
                scroll = 0.0;
                return true;
            }

            // Step rows -> 1-click Auto-Select Pattern in Loom!
            if (LoomDesignerManager.getBool("Auto-Select Pattern", true)) {
                int listTop = panelY + 50;
                int listBottom = panelY + panelH - 30;
                if (my >= listTop && my <= listBottom) {
                    int ry = (int) Math.round(listTop - scroll);
                    int rx = panelX + 6;
                    int rw = PANEL_W - 12;
                    for (LoomDesignerManager.BannerLayer layer : selectedPreset.layers()) {
                        if (hovered(mx, my, rx, ry, rw, STEP_ROW_H)) {
                            playClick();
                            tryAutoSelectPattern(client, activeMenu, layer.patternPath());
                            return true;
                        }
                        ry += STEP_ROW_H + 3;
                    }
                }
            }
            return true;
        }
    }

    public static boolean handleMouseScroll(double mouseX, double mouseY, double verticalAmount) {
        if (!LoomDesignerManager.isEnabled() || activeMenu == null) return false;
        if (hovered(mouseX, mouseY, panelX, panelY, PANEL_W, panelH)) {
            scroll -= verticalAmount * 20.0;
            return true;
        }
        return false;
    }

    private static void tryAutoSelectPattern(Minecraft client, LoomMenu menu, String patternPath) {
        if (client == null || client.gameMode == null || client.player == null || menu == null) return;
        List<Holder<BannerPattern>> selectable = menu.getSelectablePatterns();
        if (selectable == null || selectable.isEmpty()) {
            setFeedback("Place Banner & Dye in Loom first");
            return;
        }
        for (int i = 0; i < selectable.size(); i++) {
            Holder<BannerPattern> holder = selectable.get(i);
            String path = holder.unwrapKey()
                    .map(k -> k.identifier().getPath())
                    .orElse(holder.value().assetId().getPath());
            if (patternPath.equals(path)) {
                menu.clickMenuButton(client.player, i);
                client.gameMode.handleInventoryButtonClick(menu.containerId, i);
                setFeedback("✓ Selected " + LoomDesignerManager.formatPatternName(patternPath));
                return;
            }
        }
        Item req = LoomDesignerManager.getRequiredPatternItem(patternPath);
        if (req != null) {
            setFeedback("Insert " + new ItemStack(req).getHoverName().getString());
        } else {
            setFeedback("Pattern unavailable for current slot");
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static ItemStack findSaveableBanner(LoomMenu menu) {
        if (menu == null) return null;
        ItemStack res = menu.getResultSlot().getItem();
        if (!res.isEmpty() && res.getItem() instanceof BannerItem) return res;
        ItemStack in = menu.getBannerSlot().getItem();
        if (!in.isEmpty() && in.getItem() instanceof BannerItem) return in;
        return null;
    }

    private static int countMatchedPrefixLayers(ItemStack banner, LoomDesignerManager.BannerPreset preset) {
        BannerPatternLayers comp = banner.get(DataComponents.BANNER_PATTERNS);
        if (comp == null || comp.layers().isEmpty()) return 0;
        List<BannerPatternLayers.Layer> actual = comp.layers();
        List<LoomDesignerManager.BannerLayer> expected = preset.layers();
        int matched = 0;
        int limit = Math.min(actual.size(), expected.size());
        for (int i = 0; i < limit; i++) {
            BannerPatternLayers.Layer a = actual.get(i);
            LoomDesignerManager.BannerLayer e = expected.get(i);
            String aPath = a.pattern().unwrapKey()
                    .map(k -> k.identifier().getPath())
                    .orElse(a.pattern().value().assetId().getPath());
            if (aPath.equals(e.patternPath()) && a.color() == e.dyeColor()) {
                matched++;
            } else {
                break;
            }
        }
        return matched;
    }

    private static Map<Item, Integer> computeRequiredItems(LoomDesignerManager.BannerPreset preset) {
        Map<Item, Integer> req = new LinkedHashMap<>();
        req.merge(LoomDesignerManager.getBannerItem(preset.baseDyeColor()), 1, Integer::sum);
        for (LoomDesignerManager.BannerLayer layer : preset.layers()) {
            req.merge(LoomDesignerManager.getDyeItem(layer.dyeColor()), 1, Integer::sum);
            Item pat = LoomDesignerManager.getRequiredPatternItem(layer.patternPath());
            if (pat != null) {
                req.putIfAbsent(pat, 1);
            }
        }
        return req;
    }

    private static int countMissingMaterials(LoomDesignerManager.BannerPreset preset, Map<Item, Integer> owned) {
        int missing = 0;
        for (Map.Entry<Item, Integer> e : computeRequiredItems(preset).entrySet()) {
            int have = owned.getOrDefault(e.getKey(), 0);
            if (have < e.getValue()) {
                missing += (e.getValue() - have);
            }
        }
        return missing;
    }

    private static Map<Item, Integer> collectOwnedCounts(Minecraft client, LoomMenu menu) {
        Map<Item, Integer> counts = new HashMap<>();
        if (client != null && client.player != null) {
            Inventory inv = client.player.getInventory();
            for (int i = 0; i < 36; i++) {
                ItemStack st = inv.getItem(i);
                if (!st.isEmpty()) counts.merge(st.getItem(), st.getCount(), Integer::sum);
            }
            ItemStack off = client.player.getOffhandItem();
            if (!off.isEmpty()) counts.merge(off.getItem(), off.getCount(), Integer::sum);
        }
        if (menu != null) {
            ItemStack b = menu.getBannerSlot().getItem();
            if (!b.isEmpty()) counts.merge(b.getItem(), b.getCount(), Integer::sum);
            ItemStack d = menu.getDyeSlot().getItem();
            if (!d.isEmpty()) counts.merge(d.getItem(), d.getCount(), Integer::sum);
            ItemStack p = menu.getPatternSlot().getItem();
            if (!p.isEmpty()) counts.merge(p.getItem(), p.getCount(), Integer::sum);
        }
        return counts;
    }

    private static void setFeedback(String msg) {
        feedback = msg;
        feedbackUntilMs = System.currentTimeMillis() + 2400L;
    }

    private static boolean hasFeedback() {
        return !feedback.isEmpty() && System.currentTimeMillis() < feedbackUntilMs;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean hovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
