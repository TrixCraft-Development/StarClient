package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.StarClient;
import net.starclient.module.Module;
import net.starclient.module.ModuleManager;
import net.starclient.module.QuickCommandsState;
import net.starclient.setting.MacroListSetting;
import net.starclient.util.GuiCompat;
import net.starclient.util.InputCompat;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Interactive Visual QWERTY Keybind Map &amp; Conflict Detector aggregating
 * Star Client module keybinds, Command Macros, and Minecraft vanilla/modded KeyMappings.
 */
public class KeybindMapScreen extends Screen {

    private static final int TARGET_W = 640;
    private static final int TARGET_H = 408;

    private enum FilterMode {
        ALL("All"),
        CONFLICTS("Conflicts"),
        STARCLIENT("Star Client"),
        MINECRAFT("Minecraft");

        final String label;

        FilterMode(String label) {
            this.label = label;
        }
    }

    private enum Source {
        STARCLIENT("MOD", 0xFF38BDF8),
        MACRO("MACRO", 0xFFA78BFA),
        MINECRAFT("MC", 0xFF34D399);

        final String tag;
        final int color;

        Source(String tag, int color) {
            this.tag = tag;
            this.color = color;
        }
    }

    private record BindingEntry(
            Source source,
            int keyCode,
            String name,
            String category,
            Module module,
            KeyMapping keyMapping,
            MacroListSetting.MacroEntry macroEntry
    ) {
    }

    private record KeyTile(int keyCode, String label, int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private record KeySpec(int keyCode, String label, float widthUnits) {
    }

    private static final List<List<KeySpec>> QWERTY_ROWS = List.of(
            List.of(
                    new KeySpec(InputConstants.KEY_ESCAPE, "ESC", 1.15F),
                    new KeySpec(-1, "", 0.45F),
                    new KeySpec(InputConstants.KEY_F1, "F1", 1.0F),
                    new KeySpec(InputConstants.KEY_F2, "F2", 1.0F),
                    new KeySpec(InputConstants.KEY_F3, "F3", 1.0F),
                    new KeySpec(InputConstants.KEY_F4, "F4", 1.0F),
                    new KeySpec(-1, "", 0.28F),
                    new KeySpec(InputConstants.KEY_F5, "F5", 1.0F),
                    new KeySpec(InputConstants.KEY_F6, "F6", 1.0F),
                    new KeySpec(InputConstants.KEY_F7, "F7", 1.0F),
                    new KeySpec(InputConstants.KEY_F8, "F8", 1.0F),
                    new KeySpec(-1, "", 0.28F),
                    new KeySpec(InputConstants.KEY_F9, "F9", 1.0F),
                    new KeySpec(InputConstants.KEY_F10, "F10", 1.0F),
                    new KeySpec(InputConstants.KEY_F11, "F11", 1.0F),
                    new KeySpec(InputConstants.KEY_F12, "F12", 1.0F)
            ),
            List.of(
                    new KeySpec(InputConstants.KEY_GRAVE, "`", 1.0F),
                    new KeySpec(InputConstants.KEY_1, "1", 1.0F),
                    new KeySpec(InputConstants.KEY_2, "2", 1.0F),
                    new KeySpec(InputConstants.KEY_3, "3", 1.0F),
                    new KeySpec(InputConstants.KEY_4, "4", 1.0F),
                    new KeySpec(InputConstants.KEY_5, "5", 1.0F),
                    new KeySpec(InputConstants.KEY_6, "6", 1.0F),
                    new KeySpec(InputConstants.KEY_7, "7", 1.0F),
                    new KeySpec(InputConstants.KEY_8, "8", 1.0F),
                    new KeySpec(InputConstants.KEY_9, "9", 1.0F),
                    new KeySpec(InputConstants.KEY_0, "0", 1.0F),
                    new KeySpec(InputConstants.KEY_MINUS, "-", 1.0F),
                    new KeySpec(InputConstants.KEY_EQUALS, "=", 1.0F),
                    new KeySpec(InputConstants.KEY_BACKSPACE, "BKSP", 1.7F)
            ),
            List.of(
                    new KeySpec(InputConstants.KEY_TAB, "TAB", 1.35F),
                    new KeySpec(InputConstants.KEY_Q, "Q", 1.0F),
                    new KeySpec(InputConstants.KEY_W, "W", 1.0F),
                    new KeySpec(InputConstants.KEY_E, "E", 1.0F),
                    new KeySpec(InputConstants.KEY_R, "R", 1.0F),
                    new KeySpec(InputConstants.KEY_T, "T", 1.0F),
                    new KeySpec(InputConstants.KEY_Y, "Y", 1.0F),
                    new KeySpec(InputConstants.KEY_U, "U", 1.0F),
                    new KeySpec(InputConstants.KEY_I, "I", 1.0F),
                    new KeySpec(InputConstants.KEY_O, "O", 1.0F),
                    new KeySpec(InputConstants.KEY_P, "P", 1.0F),
                    new KeySpec(InputConstants.KEY_LBRACKET, "[", 1.0F),
                    new KeySpec(InputConstants.KEY_RBRACKET, "]", 1.0F),
                    new KeySpec(InputConstants.KEY_BACKSLASH, "\\", 1.35F)
            ),
            List.of(
                    new KeySpec(InputConstants.KEY_CAPSLOCK, "CAPS", 1.6F),
                    new KeySpec(InputConstants.KEY_A, "A", 1.0F),
                    new KeySpec(InputConstants.KEY_S, "S", 1.0F),
                    new KeySpec(InputConstants.KEY_D, "D", 1.0F),
                    new KeySpec(InputConstants.KEY_F, "F", 1.0F),
                    new KeySpec(InputConstants.KEY_G, "G", 1.0F),
                    new KeySpec(InputConstants.KEY_H, "H", 1.0F),
                    new KeySpec(InputConstants.KEY_J, "J", 1.0F),
                    new KeySpec(InputConstants.KEY_K, "K", 1.0F),
                    new KeySpec(InputConstants.KEY_L, "L", 1.0F),
                    new KeySpec(InputConstants.KEY_SEMICOLON, ";", 1.0F),
                    new KeySpec(InputConstants.KEY_APOSTROPHE, "'", 1.0F),
                    new KeySpec(InputConstants.KEY_RETURN, "ENTER", 2.1F)
            ),
            List.of(
                    new KeySpec(InputConstants.KEY_LSHIFT, "LSHIFT", 2.05F),
                    new KeySpec(InputConstants.KEY_Z, "Z", 1.0F),
                    new KeySpec(InputConstants.KEY_X, "X", 1.0F),
                    new KeySpec(InputConstants.KEY_C, "C", 1.0F),
                    new KeySpec(InputConstants.KEY_V, "V", 1.0F),
                    new KeySpec(InputConstants.KEY_B, "B", 1.0F),
                    new KeySpec(InputConstants.KEY_N, "N", 1.0F),
                    new KeySpec(InputConstants.KEY_M, "M", 1.0F),
                    new KeySpec(InputConstants.KEY_COMMA, ",", 1.0F),
                    new KeySpec(InputConstants.KEY_PERIOD, ".", 1.0F),
                    new KeySpec(InputConstants.KEY_SLASH, "/", 1.0F),
                    new KeySpec(InputConstants.KEY_RSHIFT, "RSHIFT", 1.65F),
                    new KeySpec(-1, "", 0.25F),
                    new KeySpec(InputConstants.KEY_UP, "↑", 1.0F)
            ),
            List.of(
                    new KeySpec(InputConstants.KEY_LCONTROL, "LCTRL", 1.35F),
                    new KeySpec(InputConstants.KEY_LALT, "LALT", 1.25F),
                    new KeySpec(InputConstants.KEY_SPACE, "SPACE", 5.85F),
                    new KeySpec(InputConstants.KEY_RALT, "RALT", 1.25F),
                    new KeySpec(InputConstants.KEY_RCONTROL, "RCTRL", 1.35F),
                    new KeySpec(-1, "", 0.35F),
                    new KeySpec(InputConstants.KEY_LEFT, "←", 1.0F),
                    new KeySpec(InputConstants.KEY_DOWN, "↓", 1.0F),
                    new KeySpec(InputConstants.KEY_RIGHT, "→", 1.0F)
            )
    );

    private final Screen parent;
    private final Map<Integer, List<BindingEntry>> bindingsByKey = new LinkedHashMap<>();
    private final List<BindingEntry> allBindings = new ArrayList<>();
    private int conflictKeyCount = 0;

    private FilterMode filterMode = FilterMode.ALL;
    private int selectedKeyCode = InputCompat.KEY_UNKNOWN;
    private BindingEntry listeningEntry = null;
    private double listScroll = 0.0;
    private EditBox searchBox;
    private String searchQuery = "";

    private int winW = TARGET_W;
    private int winH = TARGET_H;

    public KeybindMapScreen(Screen parent) {
        super(Component.literal("Star Client Keybind Map"));
        this.parent = parent;
    }

    private static int cachedConflictCount = 0;
    private static long lastConflictCheckMs = 0L;

    public static int countConflictingKeys() {
        long now = System.currentTimeMillis();
        if ((now - lastConflictCheckMs) < 500L) {
            return cachedConflictCount;
        }
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        StarClient sc = StarClient.getInstance();
        if (sc != null && sc.getModuleManager() != null) {
            for (Module mod : sc.getModuleManager().getModules()) {
                int code = mod.getKeyBind();
                if (code != InputCompat.KEY_UNKNOWN && code > 0) {
                    counts.merge(code, 1, Integer::sum);
                }
            }
        }
        for (MacroListSetting.MacroEntry macro : QuickCommandsState.getEntries()) {
            if (macro != null && macro.isEnabled() && macro.getKeyBind() > 0) {
                counts.merge(macro.getKeyBind(), 1, Integer::sum);
            }
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && mc.options.keyMappings != null) {
            for (KeyMapping km : mc.options.keyMappings) {
                if (km == null || km.isUnbound()) continue;
                String saved = km.saveString();
                if (saved == null || saved.isEmpty()) continue;
                InputConstants.Key parsed = InputConstants.getKey(saved);
                if (parsed.getType() == InputCompat.keyboardType() && parsed.getValue() > 0) {
                    counts.merge(parsed.getValue(), 1, Integer::sum);
                }
            }
        }
        int conflicts = 0;
        for (int c : counts.values()) {
            if (c >= 2) conflicts++;
        }
        cachedConflictCount = conflicts;
        lastConflictCheckMs = now;
        return conflicts;
    }

    public static void invalidateConflictCache() {
        lastConflictCheckMs = 0L;
    }

    private static void collectAllBindings(Map<Integer, List<BindingEntry>> byKey, List<BindingEntry> flat) {
        byKey.clear();
        flat.clear();

        StarClient sc = StarClient.getInstance();
        if (sc != null && sc.getModuleManager() != null) {
            for (Module mod : sc.getModuleManager().getModules()) {
                int code = mod.getKeyBind();
                if (code != InputCompat.KEY_UNKNOWN && code > 0) {
                    BindingEntry entry = new BindingEntry(
                            Source.STARCLIENT, code, mod.getName(), mod.getCategory().getName(), mod, null, null);
                    byKey.computeIfAbsent(code, k -> new ArrayList<>()).add(entry);
                    flat.add(entry);
                }
            }
        }

        for (MacroListSetting.MacroEntry macro : QuickCommandsState.getEntries()) {
            if (macro != null && macro.isEnabled() && macro.getKeyBind() > 0) {
                int code = macro.getKeyBind();
                BindingEntry entry = new BindingEntry(
                        Source.MACRO, code, "Macro: " + macro.getCommand(), "Quick Commands", null, null, macro);
                byKey.computeIfAbsent(code, k -> new ArrayList<>()).add(entry);
                flat.add(entry);
            }
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && mc.options.keyMappings != null) {
            for (KeyMapping km : mc.options.keyMappings) {
                if (km == null || km.isUnbound()) {
                    continue;
                }
                String saved = km.saveString();
                if (saved == null || saved.isEmpty()) {
                    continue;
                }
                InputConstants.Key parsed = InputConstants.getKey(saved);
                if (parsed.getType() == InputCompat.keyboardType() && parsed.getValue() > 0) {
                    int code = parsed.getValue();
                    String actionName = Component.translatable(km.getName()).getString();
                    String catName = km.getCategory() != null ? km.getCategory().label().getString() : "Minecraft";
                    BindingEntry entry = new BindingEntry(
                            Source.MINECRAFT, code, actionName, catName, null, km, null);
                    byKey.computeIfAbsent(code, k -> new ArrayList<>()).add(entry);
                    flat.add(entry);
                }
            }
        }
    }

    private void rebuildBindings() {
        collectAllBindings(this.bindingsByKey, this.allBindings);
        int conflicts = 0;
        for (List<BindingEntry> list : this.bindingsByKey.values()) {
            if (list.size() >= 2) {
                conflicts++;
            }
        }
        this.conflictKeyCount = conflicts;
    }

    @Override
    protected void init() {
        super.init();
        this.winW = Math.clamp(this.width - 20, 500, TARGET_W);
        this.winH = Math.clamp(this.height - 20, 340, TARGET_H);
        rebuildBindings();

        int wx = (this.width - winW) / 2;
        int wy = (this.height - winH) / 2;

        String prev = this.searchQuery;
        this.searchBox = new EditBox(this.font, wx + 12, wy + 34, 155, 18, Component.literal(""));
        this.searchBox.setValue(prev);
        this.searchBox.setResponder(v -> {
            this.searchQuery = v;
            this.listScroll = 0.0;
        });
        this.searchBox.setHint(Component.literal("Search action or key..."));
        this.searchBox.setMaxLength(48);
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(0xFFF8FAFC);
        addWidget(this.searchBox);
    }

    private int menuAccent() {
        StarClient sc = StarClient.getInstance();
        return sc != null && sc.getClientSettings() != null
                ? sc.getClientSettings().getMenuAccentColor()
                : 0xFF38BDF8;
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor) {
        int mouseX = extractor.mouseX();
        int mouseY = extractor.mouseY();
        float delta = extractor.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
    //?}
        //? if >=26.4 {
        /*
        super.extractRenderState(extractor);
        */
        //?} else {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        //?}

        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            TitleBackgroundOverlay.renderBackground(extractor, this.width, this.height, delta, "Modern Dark");
        }
        extractor.fill(0, 0, this.width, this.height, 0xB8050914);

        int accent = menuAccent();
        int wx = (this.width - winW) / 2;
        int wy = (this.height - winH) / 2;

        GuiRenderUtils.drawDropShadow(extractor, wx, wy, winW, winH, 10, 6, 145);
        GuiRenderUtils.fillRoundedRect(extractor, wx, wy, winW, winH, 8, 0xF50B1324);
        GuiRenderUtils.drawRoundedOutline(extractor, wx, wy, winW, winH, 8, 0xFF1E293B);

        // Header bar
        GuiRenderUtils.fillRoundedRect(extractor, wx, wy, winW, 28, 8, 0xFF10192D);
        extractor.fill(wx, wy + 27, wx + winW, wy + 28, 0xFF1E293B);

        boolean backHov = isHovered(mouseX, mouseY, wx + 8, wy + 5, 52, 18);
        GuiRenderUtils.fillRoundedRect(extractor, wx + 8, wy + 5, 52, 18, 4, backHov ? 0xFF1E293B : 0xFF0B1324);
        GuiRenderUtils.drawRoundedOutline(extractor, wx + 8, wy + 5, 52, 18, 4, backHov ? accent : 0xFF334155);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "← Back", wx + 34, wy + 10, 0xFFE2E8F0);

        GuiRenderUtils.drawText(extractor, this.font, "⌨ Visual Keybind Map & Conflict Detector", wx + 70, wy + 10, 0xFFF8FAFC, true);

        String conflictLabel = conflictKeyCount == 0
                ? "✓ No Conflicts"
                : "⚠ " + conflictKeyCount + " Conflicting Key" + (conflictKeyCount == 1 ? "" : "s");
        int confW = GuiRenderUtils.textWidth(this.font, conflictLabel) + 14;
        int confX = wx + winW - confW - 10;
        GuiRenderUtils.fillRoundedRect(extractor, confX, wy + 6, confW, 16, 4,
                conflictKeyCount == 0 ? 0x2210B981 : 0x33EF4444);
        GuiRenderUtils.drawRoundedOutline(extractor, confX, wy + 6, confW, 16, 4,
                conflictKeyCount == 0 ? 0xFF10B981 : 0xFFEF4444);
        GuiRenderUtils.drawCenteredText(extractor, this.font, conflictLabel,
                confX + confW / 2, wy + 10, conflictKeyCount == 0 ? 0xFF34D399 : 0xFFFCA5A5);

        // Toolbar: Search + Filter pills
        int barY = wy + 34;
        GuiRenderUtils.fillRoundedRect(extractor, wx + 10, barY, 162, 18, 5, 0xFF080F1D);
        GuiRenderUtils.drawRoundedOutline(extractor, wx + 10, barY, 162, 18, 5,
                this.searchBox != null && this.searchBox.isFocused() ? accent : 0xFF23304A);
        if (this.searchBox != null) {
            this.searchBox.setX(wx + 16);
            this.searchBox.setY(barY + 5);
            this.searchBox.setWidth(148);
            this.searchBox.setHeight(14);
            GuiCompat.extractWidget(this.searchBox, extractor, mouseX, mouseY, delta);
        }

        int fx = wx + 180;
        for (FilterMode fm : FilterMode.values()) {
            String lbl = fm == FilterMode.CONFLICTS ? ("Conflicts (" + conflictKeyCount + ")") : fm.label;
            int fw = GuiRenderUtils.textWidth(this.font, lbl) + 12;
            boolean active = (this.filterMode == fm);
            boolean hov = isHovered(mouseX, mouseY, fx, barY, fw, 18);
            int bg = active
                    ? (fm == FilterMode.CONFLICTS && conflictKeyCount > 0 ? 0x55EF4444 : (0x33000000 | (accent & 0x00FFFFFF)))
                    : (hov ? 0xFF17233B : 0xFF10192D);
            int outline = active
                    ? (fm == FilterMode.CONFLICTS && conflictKeyCount > 0 ? 0xFFEF4444 : accent)
                    : 0xFF23304A;
            GuiRenderUtils.fillRoundedRect(extractor, fx, barY, fw, 18, 5, bg);
            GuiRenderUtils.drawRoundedOutline(extractor, fx, barY, fw, 18, 5, outline);
            GuiRenderUtils.drawCenteredText(extractor, this.font, lbl, fx + fw / 2, barY + 5,
                    active ? 0xFFFFFFFF : 0xFF94A3B8);
            fx += fw + 5;
        }

        if (selectedKeyCode != InputCompat.KEY_UNKNOWN) {
            String clearLbl = "Clear Key";
            int cw = GuiRenderUtils.textWidth(this.font, clearLbl) + 12;
            int cx = wx + winW - cw - 10;
            boolean hov = isHovered(mouseX, mouseY, cx, barY, cw, 18);
            GuiRenderUtils.fillRoundedRect(extractor, cx, barY, cw, 18, 5, hov ? 0xFF1E293B : 0xFF10192D);
            GuiRenderUtils.drawRoundedOutline(extractor, cx, barY, cw, 18, 5, hov ? accent : 0xFF334155);
            GuiRenderUtils.drawCenteredText(extractor, this.font, clearLbl, cx + cw / 2, barY + 5, 0xFFCBD5E1);
        }

        // Visual QWERTY keyboard grid
        List<KeyTile> tiles = buildKeyboardTiles(wx, wy + 58);
        String hoveredTip = null;
        for (KeyTile tile : tiles) {
            List<BindingEntry> rawEntries = bindingsByKey.getOrDefault(tile.keyCode, List.of());
            List<BindingEntry> filtered = filterEntries(rawEntries);
            int count = filtered.size();
            boolean conflict = rawEntries.size() >= 2;
            boolean selected = (this.selectedKeyCode == tile.keyCode);
            boolean hov = tile.contains(mouseX, mouseY);

            int bg = 0xFF10192D;
            int border = 0xFF23304A;
            int fg = 0xFF64748B;

            if (conflict && (filterMode == FilterMode.ALL || filterMode == FilterMode.CONFLICTS)) {
                bg = 0x44EF4444;
                border = 0xFFEF4444;
                fg = 0xFFFCA5A5;
            } else if (count > 0) {
                boolean hasStar = filtered.stream().anyMatch(e -> e.source != Source.MINECRAFT);
                bg = hasStar ? (0x2A000000 | (accent & 0x00FFFFFF)) : 0x2A10B981;
                border = hasStar ? accent : 0xFF10B981;
                fg = 0xFFF8FAFC;
            }

            if (selected) {
                border = 0xFFFACC15;
                fg = 0xFFFFFFFF;
            } else if (hov) {
                border = 0xFFE2E8F0;
            }

            GuiRenderUtils.fillRoundedRect(extractor, tile.x, tile.y, tile.w, tile.h, 3, bg);
            GuiRenderUtils.drawRoundedOutline(extractor, tile.x, tile.y, tile.w, tile.h, 3, border);
            GuiRenderUtils.drawCenteredText(extractor, this.font, tile.label,
                    tile.x + tile.w / 2, tile.y + (tile.h - 8) / 2, fg);

            if (count > 0) {
                String badge = String.valueOf(count);
                GuiRenderUtils.drawText(extractor, this.font, badge,
                        tile.x + tile.w - GuiRenderUtils.textWidth(this.font, badge) - 2,
                        tile.y + 1,
                        conflict ? 0xFFFACC15 : 0xFFCBD5E1);
            }

            if (hov) {
                hoveredTip = buildKeyHoverSummary(tile.label, filtered);
            }
        }

        // Bottom Inspector Panel
        int inspX = wx + 10;
        int inspY = wy + 188;
        int inspW = winW - 20;
        int inspH = winH - 198;
        GuiRenderUtils.fillRoundedRect(extractor, inspX, inspY, inspW, inspH, 6, 0xFF080F1D);
        GuiRenderUtils.drawRoundedOutline(extractor, inspX, inspY, inspW, inspH, 6, 0xFF1E293B);

        String inspTitle;
        if (listeningEntry != null) {
            inspTitle = "⌨ Press a new key for \"" + listeningEntry.name + "\"... (ESC cancels)";
        } else if (selectedKeyCode != InputCompat.KEY_UNKNOWN) {
            inspTitle = "Selected Key: " + prettyKeyName(selectedKeyCode)
                    + " (" + getInspectorEntries().size() + " binding(s))";
        } else if (filterMode == FilterMode.CONFLICTS) {
            inspTitle = "All Conflicting Keybindings (" + getInspectorEntries().size() + ")";
        } else {
            inspTitle = "All Keybindings (" + getInspectorEntries().size() + ") — Click a key above or a row below";
        }
        GuiRenderUtils.drawText(extractor, this.font, inspTitle,
                inspX + 10, inspY + 8, listeningEntry != null ? 0xFFFACC15 : 0xFFE2E8F0, true);

        int listTop = inspY + 24;
        int listBottom = inspY + inspH - 6;
        int rowH = 22;
        List<BindingEntry> inspList = getInspectorEntries();
        int maxScroll = Math.max(0, inspList.size() * rowH - (listBottom - listTop));
        this.listScroll = Math.clamp(this.listScroll, 0.0, maxScroll);

        extractor.enableScissor(inspX + 4, listTop, inspX + inspW - 4, listBottom);
        if (inspList.isEmpty()) {
            GuiRenderUtils.drawCenteredText(extractor, this.font,
                    "No bindings match the current selection/filter.",
                    inspX + inspW / 2, listTop + Math.max(10, (listBottom - listTop) / 2 - 4), 0xFF64748B);
        } else {
            for (int i = 0; i < inspList.size(); i++) {
                BindingEntry entry = inspList.get(i);
                int ry = (int) (listTop + i * rowH - listScroll);
                if (ry + rowH < listTop || ry > listBottom) continue;

                boolean isListening = (this.listeningEntry == entry);
                boolean isConf = bindingsByKey.getOrDefault(entry.keyCode, List.of()).size() >= 2;
                GuiRenderUtils.fillRoundedRect(extractor, inspX + 8, ry + 1, inspW - 16, rowH - 2, 4,
                        isListening ? (0x33000000 | (accent & 0x00FFFFFF)) : 0xFF10192D);
                GuiRenderUtils.drawRoundedOutline(extractor, inspX + 8, ry + 1, inspW - 16, rowH - 2, 4,
                        isListening ? 0xFFFACC15 : (isConf ? 0x88EF4444 : 0xFF1E293B));

                // Source tag
                int tagW = 38;
                GuiRenderUtils.fillRoundedRect(extractor, inspX + 12, ry + 4, tagW, 14, 3,
                        0x26000000 | (entry.source.color & 0x00FFFFFF));
                GuiRenderUtils.drawCenteredText(extractor, this.font, entry.source.tag,
                        inspX + 12 + tagW / 2, ry + 7, entry.source.color);

                // Action name & category
                String info = entry.name + "  (" + entry.category + ")";
                int rightButtonsX = inspX + inspW - 148;
                String clipped = GuiRenderUtils.truncateWithEllipsis(this.font, info, Math.max(60, rightButtonsX - (inspX + 58)));
                GuiRenderUtils.drawText(extractor, this.font, clipped, inspX + 56, ry + 7, 0xFFF1F5F9);

                // Key badge
                String kName = prettyKeyName(entry.keyCode);
                int kW = Math.min(54, GuiRenderUtils.textWidth(this.font, kName) + 10);
                int kX = rightButtonsX - kW - 6;
                GuiRenderUtils.fillRoundedRect(extractor, kX, ry + 4, kW, 14, 3, 0xFF080F1D);
                GuiRenderUtils.drawCenteredText(extractor, this.font, kName, kX + kW / 2, ry + 7,
                        isConf ? 0xFFFCA5A5 : accent);

                // Rebind button
                int rebX = inspX + inspW - 112;
                int rebW = 50;
                boolean rebHov = isHovered(mouseX, mouseY, rebX, ry + 3, rebW, 16);
                GuiRenderUtils.fillRoundedRect(extractor, rebX, ry + 3, rebW, 16, 4, rebHov ? accent : 0xFF17233B);
                GuiRenderUtils.drawCenteredText(extractor, this.font, isListening ? "..." : "Rebind",
                        rebX + rebW / 2, ry + 7, rebHov ? 0xFF06101F : 0xFFE2E8F0);

                // Unbind button
                int unbX = inspX + inspW - 58;
                int unbW = 46;
                boolean unbHov = isHovered(mouseX, mouseY, unbX, ry + 3, unbW, 16);
                GuiRenderUtils.fillRoundedRect(extractor, unbX, ry + 3, unbW, 16, 4, unbHov ? 0x55EF4444 : 0xFF17233B);
                GuiRenderUtils.drawCenteredText(extractor, this.font, "Unbind",
                        unbX + unbW / 2, ry + 7, unbHov ? 0xFFFCA5A5 : 0xFF94A3B8);
            }
        }
        extractor.disableScissor();

        if (hoveredTip != null && !hoveredTip.isEmpty()) {
            int tipW = Math.min(260, GuiRenderUtils.textWidth(this.font, hoveredTip) + 14);
            int tipX = Math.min(mouseX + 10, this.width - tipW - 6);
            int tipY = Math.max(4, mouseY - 22);
            GuiRenderUtils.fillRoundedRect(extractor, tipX, tipY, tipW, 16, 4, 0xF00B1324);
            GuiRenderUtils.drawRoundedOutline(extractor, tipX, tipY, tipW, 16, 4, accent);
            GuiRenderUtils.drawText(extractor, this.font,
                    GuiRenderUtils.truncateWithEllipsis(this.font, hoveredTip, tipW - 10),
                    tipX + 6, tipY + 4, 0xFFF8FAFC);
        }
    }

    private List<KeyTile> buildKeyboardTiles(int wx, int startY) {
        List<KeyTile> out = new ArrayList<>();
        int innerW = winW - 20;
        float maxUnits = 0.0F;
        for (List<KeySpec> row : QWERTY_ROWS) {
            float u = 0.0F;
            for (KeySpec ks : row) u += ks.widthUnits;
            if (u > maxUnits) maxUnits = u;
        }
        int gap = 2;
        float unitPx = (innerW - (15 * gap)) / Math.max(15.0F, maxUnits);
        int rowH = 19;

        for (int r = 0; r < QWERTY_ROWS.size(); r++) {
            int y = startY + r * (rowH + 2);
            float curX = wx + 10.0F;
            for (KeySpec ks : QWERTY_ROWS.get(r)) {
                int w = Math.max(10, Math.round(ks.widthUnits * unitPx));
                if (ks.keyCode > 0) {
                    out.add(new KeyTile(ks.keyCode, ks.label, Math.round(curX), y, w, rowH));
                }
                curX += w + gap;
            }
        }
        return out;
    }

    private List<BindingEntry> filterEntries(List<BindingEntry> src) {
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        List<BindingEntry> out = new ArrayList<>();
        for (BindingEntry e : src) {
            if (filterMode == FilterMode.STARCLIENT && e.source == Source.MINECRAFT) continue;
            if (filterMode == FilterMode.MINECRAFT && e.source != Source.MINECRAFT) continue;
            if (filterMode == FilterMode.CONFLICTS
                    && bindingsByKey.getOrDefault(e.keyCode, List.of()).size() < 2) continue;
            if (!q.isEmpty()) {
                String k = prettyKeyName(e.keyCode).toLowerCase(Locale.ROOT);
                if (!e.name.toLowerCase(Locale.ROOT).contains(q)
                        && !e.category.toLowerCase(Locale.ROOT).contains(q)
                        && !k.contains(q)) {
                    continue;
                }
            }
            out.add(e);
        }
        return out;
    }

    private List<BindingEntry> getInspectorEntries() {
        if (selectedKeyCode != InputCompat.KEY_UNKNOWN) {
            return filterEntries(bindingsByKey.getOrDefault(selectedKeyCode, List.of()));
        }
        return filterEntries(allBindings);
    }

    private String buildKeyHoverSummary(String label, List<BindingEntry> entries) {
        if (entries.isEmpty()) {
            return label + " — Unbound (click to filter)";
        }
        StringBuilder sb = new StringBuilder(label).append(": ");
        for (int i = 0; i < Math.min(entries.size(), 3); i++) {
            if (i > 0) sb.append(" + ");
            sb.append(entries.get(i).name);
        }
        if (entries.size() > 3) {
            sb.append(" (+").append(entries.size() - 3).append(")");
        }
        return sb.toString();
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mouseX = event.x();
            double mouseY = event.y();

            int wx = (this.width - winW) / 2;
            int wy = (this.height - winH) / 2;

            // Back button
            if (isHovered(mouseX, mouseY, wx + 8, wy + 5, 52, 18)) {
                playClick();
                onClose();
                return true;
            }

            // Filter pills
            int barY = wy + 34;
            int fx = wx + 180;
            for (FilterMode fm : FilterMode.values()) {
                String lbl = fm == FilterMode.CONFLICTS ? ("Conflicts (" + conflictKeyCount + ")") : fm.label;
                int fw = GuiRenderUtils.textWidth(this.font, lbl) + 12;
                if (isHovered(mouseX, mouseY, fx, barY, fw, 18)) {
                    playClick();
                    this.filterMode = fm;
                    this.listScroll = 0.0;
                    return true;
                }
                fx += fw + 5;
            }

            // Clear Key button
            if (selectedKeyCode != InputCompat.KEY_UNKNOWN) {
                int cw = GuiRenderUtils.textWidth(this.font, "Clear Key") + 12;
                int cx = wx + winW - cw - 10;
                if (isHovered(mouseX, mouseY, cx, barY, cw, 18)) {
                    playClick();
                    this.selectedKeyCode = InputCompat.KEY_UNKNOWN;
                    this.listScroll = 0.0;
                    return true;
                }
            }

            // Keyboard tile click
            for (KeyTile tile : buildKeyboardTiles(wx, wy + 58)) {
                if (tile.contains(mouseX, mouseY)) {
                    playClick();
                    this.listeningEntry = null;
                    this.selectedKeyCode = (this.selectedKeyCode == tile.keyCode)
                            ? InputCompat.KEY_UNKNOWN
                            : tile.keyCode;
                    this.listScroll = 0.0;
                    return true;
                }
            }

            // Inspector rows Rebind / Unbind
            int inspX = wx + 10;
            int inspY = wy + 188;
            int inspW = winW - 20;
            int inspH = winH - 198;
            int listTop = inspY + 24;
            int listBottom = inspY + inspH - 6;
            int rowH = 22;

            if (isHovered(mouseX, mouseY, inspX, listTop, inspW, listBottom - listTop)) {
                List<BindingEntry> inspList = getInspectorEntries();
                for (int i = 0; i < inspList.size(); i++) {
                    int ry = (int) (listTop + i * rowH - listScroll);
                    if (ry + rowH < listTop || ry > listBottom) continue;
                    BindingEntry entry = inspList.get(i);

                    int rebX = inspX + inspW - 112;
                    int rebW = 50;
                    if (isHovered(mouseX, mouseY, rebX, ry + 3, rebW, 16)) {
                        playClick();
                        this.listeningEntry = (this.listeningEntry == entry) ? null : entry;
                        return true;
                    }

                    int unbX = inspX + inspW - 58;
                    int unbW = 46;
                    if (isHovered(mouseX, mouseY, unbX, ry + 3, unbW, 16)) {
                        playClick();
                        this.listeningEntry = null;
                        applyRebind(entry, InputCompat.KEY_UNKNOWN);
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        this.listScroll = Math.max(0.0, this.listScroll - verticalAmount * 24.0);
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (this.listeningEntry != null) {
            BindingEntry target = this.listeningEntry;
            this.listeningEntry = null;
            if (key != InputConstants.KEY_ESCAPE) {
                applyRebind(target, key);
                if (this.selectedKeyCode != InputCompat.KEY_UNKNOWN) {
                    this.selectedKeyCode = key;
                }
            }
            return true;
        }

        if (key == InputConstants.KEY_ESCAPE) {
            if (this.searchBox != null && this.searchBox.isFocused()) {
                this.searchBox.setFocused(false);
                this.setFocused(null);
                return true;
            }
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        if (this.listeningEntry == null && this.searchBox != null && this.searchBox.isFocused()) {
            return this.searchBox.charTyped(event);
        }
        return super.charTyped(event);
    }

    private void applyRebind(BindingEntry entry, int newKeyCode) {
        if (entry.source == Source.STARCLIENT && entry.module != null) {
            entry.module.setKeyBind(newKeyCode);
            if (StarClient.getInstance() != null && StarClient.getInstance().getConfigManager() != null) {
                StarClient.getInstance().getConfigManager().saveConfig();
            }
        } else if (entry.source == Source.MACRO && entry.macroEntry != null) {
            entry.macroEntry.setKeyBind(newKeyCode);
            QuickCommandsState.save();
        } else if (entry.source == Source.MINECRAFT && entry.keyMapping != null) {
            InputConstants.Key newKey = (newKeyCode == InputCompat.KEY_UNKNOWN || newKeyCode <= 0)
                    ? InputConstants.UNKNOWN
                    : InputCompat.getKey(newKeyCode);
            entry.keyMapping.setKey(newKey);
            KeyMapping.resetMapping();
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.options != null) {
                mc.options.save();
            }
        }
        rebuildBindings();
        invalidateConflictCache();
    }

    private static String prettyKeyName(int key) {
        if (key == InputCompat.KEY_UNKNOWN || key <= 0) {
            return "None";
        }
        String n = InputCompat.getKeyName(key);
        if (n != null && !n.isBlank()) {
            return n.toUpperCase(Locale.ROOT);
        }
        return switch (key) {
            case InputConstants.KEY_ESCAPE -> "ESC";
            case InputConstants.KEY_LSHIFT -> "LSHIFT";
            case InputConstants.KEY_RSHIFT -> "RSHIFT";
            case InputConstants.KEY_LCONTROL -> "LCTRL";
            case InputConstants.KEY_RCONTROL -> "RCTRL";
            case InputConstants.KEY_LALT -> "LALT";
            case InputConstants.KEY_RALT -> "RALT";
            case InputConstants.KEY_TAB -> "TAB";
            case InputConstants.KEY_CAPSLOCK -> "CAPS";
            case InputConstants.KEY_RETURN -> "ENTER";
            case InputConstants.KEY_BACKSPACE -> "BKSP";
            case InputConstants.KEY_SPACE -> "SPACE";
            default -> "K" + key;
        };
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public void onClose() {
        if (this.parent != null) {
            Minecraft.getInstance().gui.setScreen(this.parent);
        } else {
            super.onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
