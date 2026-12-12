package net.starclient.gui;

import net.starclient.util.GuiCompat;
import net.starclient.util.SoundCompat;
import com.mojang.blaze3d.platform.InputConstants;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.OptimizeWorldScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FileUtil;
import net.minecraft.util.Util;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.mixin.EditWorldScreenAccessor;
import net.starclient.module.WorldMetadataManager;
import net.starclient.util.PlatformCompat;
import org.jspecify.annotations.NonNull;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Star Client's custom glassmorphic Edit World screen wrapping vanilla EditWorldScreen's
 * LevelStorageAccess and callback while adding world info, metadata editing, duplication, and export.
 */
public class StarEditWorldScreen extends Screen {

    private record ButtonRect(String id, int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
    private static volatile boolean bypassRedirectOnce = false;

    private final EditWorldScreen vanilla;
    private final LevelStorageSource.LevelStorageAccess levelAccess;
    private final BooleanConsumer callback;
    private final String levelId;

    private LevelSummary summary;
    private FaviconTexture iconTexture;
    private boolean iconLoaded = false;
    private boolean hasIcon = false;

    private EditBox nameBox;
    private EditBox noteBox;
    private String initialName = "";
    private String selectedFolderId = "";
    private boolean pinned = false;
    private boolean busyAction = false;

    private String statusToast = "";
    private long statusToastUntilMs = 0L;

    private final List<ButtonRect> clickableRegions = new ArrayList<>();

    public StarEditWorldScreen(EditWorldScreen vanilla) {
        super(Component.literal("Edit World"));
        this.vanilla = vanilla;
        EditWorldScreenAccessor acc = (EditWorldScreenAccessor) vanilla;
        this.levelAccess = acc.starclient$getLevelAccess();
        this.callback = acc.starclient$getCallback();
        this.levelId = this.levelAccess.getLevelId();
    }

    public static boolean consumeBypassRedirectOnce() {
        boolean v = bypassRedirectOnce;
        bypassRedirectOnce = false;
        return v;
    }

    @Override
    protected void init() {
        super.init();
        WorldMetadataManager.ensureLoaded();
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();

        try {
            this.summary = this.levelAccess.fixAndGetSummary();
        } catch (Exception ignored) {
        }

        this.initialName = this.summary != null ? this.summary.getLevelName() : this.levelId;
        var meta = WorldMetadataManager.getOrCreateMeta(this.levelId);
        this.selectedFolderId = meta.folderId != null ? meta.folderId : "";
        this.pinned = meta.pinned;

        long lastPlayed = this.summary != null ? this.summary.getLastPlayed() : 0L;
        WorldMetadataManager.requestInspect(this.levelAccess.getLevelPath(LevelResource.ROOT), this.levelId, lastPlayed);

        if (this.iconTexture == null) {
            this.iconTexture = FaviconTexture.forWorld(client.getTextureManager(), this.levelId);
        }
        loadIconFromDisk();

        PanelBounds pb = computePanelBounds();
        int cw = pb.w - 32;

        String prevName = this.nameBox != null ? this.nameBox.getValue() : this.initialName;
        String prevNote = this.noteBox != null ? this.noteBox.getValue() : (meta.note != null ? meta.note : "");

        this.nameBox = new EditBox(this.font, pb.x + 20, pb.y + 116, cw - 80, 12, Component.literal(""));
        this.nameBox.setMaxLength(64);
        this.nameBox.setBordered(false);
        this.nameBox.setTextColor(0xFFF8FAFC);
        this.nameBox.setValue(prevName);
        addWidget(this.nameBox);

        this.noteBox = new EditBox(this.font, pb.x + 20, pb.y + 156, cw - 8, 12, Component.literal(""));
        this.noteBox.setMaxLength(96);
        this.noteBox.setBordered(false);
        this.noteBox.setTextColor(0xFFF8FAFC);
        this.noteBox.setHint(Component.literal("Optional world note..."));
        this.noteBox.setValue(prevNote);
        addWidget(this.noteBox);
    }

    private void loadIconFromDisk() {
        this.iconLoaded = true;
        this.hasIcon = false;
        this.levelAccess.getIconFile().ifPresent(path -> {
            if (Files.isRegularFile(path)) {
                try (InputStream in = Files.newInputStream(path)) {
                    this.iconTexture.upload(NativeImage.read(in));
                    this.hasIcon = true;
                } catch (Throwable ignored) {
                    this.iconTexture.clear();
                    this.hasIcon = false;
                }
            }
        });
    }

    @Override
    public void removed() {
        // Only dispose FaviconTexture; never close levelAccess here so Vanilla View switch keeps it valid.
        if (this.iconTexture != null) {
            this.iconTexture.close();
            this.iconTexture = null;
        }
        super.removed();
    }

    @Override
    public void onClose() {
        this.callback.accept(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private PanelBounds computePanelBounds() {
        int pw = Math.min(620, this.width - 32);
        int ph = Math.min(390, Math.max(320, this.height - 40));
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;
        return new PanelBounds(px, py, pw, ph);
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float delta = graphics.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    //?}
        //? if >=26.4 {
        /*
        super.extractRenderState(graphics);
        */
        //?} else {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        //?}
        graphics.fill(0, 0, this.width, this.height, 0x99040814);

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = cs.getMenuAccentColor();
        int accentDark = cs.getMenuAccentDarkColor();
        int bg = 0xF0000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        PanelBounds pb = computePanelBounds();
        this.clickableRegions.clear();

        GuiRenderUtils.drawDropShadow(graphics, pb.x, pb.y, pb.w, pb.h, 10, 10, 150);
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, pb.y, pb.w, pb.h, 10, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, pb.x, pb.y, pb.w, pb.h, 10, border);

        // Header
        int headerH = 34;
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, pb.y, pb.w, headerH, 10, surface);
        graphics.fill(pb.x, pb.y + headerH - 1, pb.x + pb.w, pb.y + headerH, border);
        GuiRenderUtils.drawText(graphics, this.font, "✦ Edit World", pb.x + 14, pb.y + 12, accent, true);
        drawChipButton(graphics, "btn_vanilla", "Vanilla View", pb.x + pb.w - 90, pb.y + 8, 78, 18,
                bgDark, surfaceHover, border, 0xFFCBD5E1, mouseX, mouseY);

        int x = pb.x + 16;
        int w = pb.w - 32;
        int y = pb.y + 44;

        // World Info Card
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, 52, 6, surface);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, 52, 6, border);
        int iconX = x + 8;
        int iconY = y + 8;
        if (this.hasIcon && this.iconTexture != null) {
            graphics.blit(this.iconTexture.textureLocation(), iconX, iconY, iconX + 36, iconY + 36, 0.0F, 1.0F, 0.0F, 1.0F);
            GuiRenderUtils.drawRoundedOutline(graphics, iconX, iconY, 36, 36, 3, border);
        } else {
            GuiRenderUtils.fillRoundedRect(graphics, iconX, iconY, 36, 36, 5, bgDark);
            GuiRenderUtils.drawRoundedOutline(graphics, iconX, iconY, 36, 36, 5, border);
            String initChar = this.initialName.isEmpty() ? "W" : this.initialName.substring(0, 1).toUpperCase(Locale.ROOT);
            GuiRenderUtils.drawCenteredText(graphics, this.font, initChar, iconX + 18, iconY + 14, accent);
        }

        long lastPlayed = this.summary != null ? this.summary.getLastPlayed() : 0L;
        var inspect = WorldMetadataManager.getCachedInspect(this.levelId, lastPlayed);
        String ver = this.summary != null ? this.summary.getWorldVersionName().getString() : "";
        String mode = this.summary != null ? (this.summary.isHardcore() ? "Hardcore" : this.summary.getGameMode().getShortDisplayName().getString()) : "Unknown";
        String sizeStr = inspect != null ? inspect.formattedSize : "Calculating...";
        String dateStr = lastPlayed > 0L ? DATE_FMT.format(new Date(lastPlayed)) : "Never";

        int infoX = iconX + 44;
        GuiRenderUtils.drawText(graphics, this.font, mode + (ver.isBlank() ? "" : "  •  " + ver) + "  •  " + sizeStr,
                infoX, y + 10, 0xFFF8FAFC, true);
        GuiRenderUtils.drawText(graphics, this.font, "Folder: " + this.levelId + "  •  Last Played: " + dateStr,
                infoX, y + 23, 0xFF94A3B8, false);
        String seedDisplay = (inspect != null && inspect.hasSeed) ? ("Seed: " + inspect.seedText) : "Seed: ...";
        GuiRenderUtils.drawText(graphics, this.font, seedDisplay, infoX, y + 36, 0xFF7DD3FC, false);

        if (inspect != null && inspect.hasSeed) {
            drawChipButton(graphics, "btn_copy_seed", "📋 Copy Seed", x + w - 88, y + 17, 80, 18,
                    bgDark, surfaceHover, border, 0xFF34D399, mouseX, mouseY);
        }

        // Metadata Form: Name + Pin + Note + Folder
        int ny = y + 60;
        GuiRenderUtils.drawText(graphics, this.font, "World Name", x, ny, 0xFFCBD5E1, false);
        GuiRenderUtils.fillRoundedRect(graphics, x, ny + 11, w - 76, 20, 4, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, x, ny + 11, w - 76, 20, 4, this.nameBox.isFocused() ? accent : border);
        this.nameBox.setX(x + 6);
        this.nameBox.setY(ny + 17);
        this.nameBox.setWidth(w - 88);
        GuiCompat.extractWidget(this.nameBox, graphics, mouseX, mouseY, delta);

        drawChipButton(graphics, "btn_pin", this.pinned ? "★ Pinned" : "☆ Pin", x + w - 70, ny + 11, 70, 20,
                this.pinned ? 0x33FACC15 : bgDark, surfaceHover, this.pinned ? 0xFFFACC15 : border,
                this.pinned ? 0xFFFACC15 : 0xFFCBD5E1, mouseX, mouseY);

        int notey = ny + 39;
        GuiRenderUtils.drawText(graphics, this.font, "Custom Note", x, notey, 0xFFCBD5E1, false);
        GuiRenderUtils.fillRoundedRect(graphics, x, notey + 11, w, 20, 4, bgDark);
        GuiRenderUtils.drawRoundedOutline(graphics, x, notey + 11, w, 20, 4, this.noteBox.isFocused() ? accent : border);
        this.noteBox.setX(x + 6);
        this.noteBox.setY(notey + 17);
        this.noteBox.setWidth(w - 12);
        GuiCompat.extractWidget(this.noteBox, graphics, mouseX, mouseY, delta);

        int fRowY = notey + 39;
        int fx = x;
        boolean noneSel = this.selectedFolderId.isEmpty();
        drawChipButton(graphics, "folder_none", "Ungrouped", fx, fRowY, 64, 18,
                noneSel ? accentDark : bgDark, noneSel ? accent : surfaceHover, noneSel ? accent : border,
                noneSel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
        fx += 68;
        for (var f : WorldMetadataManager.getFolders()) {
            int fw = Math.min(82, this.font.width(f.name) + 14);
            if (fx + fw > x + w) break;
            boolean sel = f.id.equals(this.selectedFolderId);
            drawChipButton(graphics, "folder_" + f.id, GuiRenderUtils.truncateWithEllipsis(this.font, f.name, fw - 10),
                    fx, fRowY, fw, 18,
                    sel ? accentDark : bgDark, sel ? accent : surfaceHover, sel ? accent : border,
                    sel ? 0xFFFFFFFF : 0xFFCBD5E1, mouseX, mouseY);
            fx += fw + 4;
        }

        // Actions Grid (2 rows of 3-4 compact action pills)
        int ay = fRowY + 28;
        int colW = (w - 12) / 3;
        drawChipButton(graphics, "act_backup", "💾 Make Backup (.zip)", x, ay, colW, 22, bgDark, surfaceHover, border, 0xFF7DD3FC, mouseX, mouseY);
        drawChipButton(graphics, "act_duplicate", this.busyAction ? "Duplicating..." : "⧉ Duplicate World", x + colW + 6, ay, colW, 22, bgDark, surfaceHover, border, 0xFF34D399, mouseX, mouseY);
        drawChipButton(graphics, "act_optimize", "⚙ Optimize World", x + (colW + 6) * 2, ay, colW, 22, bgDark, surfaceHover, border, 0xFFFACC15, mouseX, mouseY);

        int ay2 = ay + 28;
        int colW4 = (w - 18) / 4;
        drawChipButton(graphics, "act_open_folder", "📁 World Folder", x, ay2, colW4, 22, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        drawChipButton(graphics, "act_open_backups", "🗄 Backups Folder", x + colW4 + 6, ay2, colW4, 22, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        drawChipButton(graphics, "act_reset_icon", "🖼 Reset Icon", x + (colW4 + 6) * 2, ay2, colW4, 22, bgDark, this.hasIcon ? 0x44EF4444 : bgDark, border, this.hasIcon ? 0xFFFCA5A5 : 0xFF64748B, mouseX, mouseY);
        drawChipButton(graphics, "act_export", "📤 Export Info", x + (colW4 + 6) * 3, ay2, colW4, 22, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);

        // Footer
        int footerH = 36;
        int footerY = pb.y + pb.h - footerH;
        GuiRenderUtils.fillRoundedRect(graphics, pb.x, footerY, pb.w, footerH, 10, surface);
        graphics.fill(pb.x, footerY, pb.x + pb.w, footerY + 1, border);
        drawChipButton(graphics, "btn_cancel", "Cancel", pb.x + pb.w - 168, footerY + 8, 72, 20, bgDark, surfaceHover, border, 0xFFE2E8F0, mouseX, mouseY);
        drawChipButton(graphics, "btn_save", "Save Changes", pb.x + pb.w - 90, footerY + 8, 76, 20, accentDark, accent, accent, 0xFFFFFFFF, mouseX, mouseY);

        if (!this.statusToast.isEmpty() && System.currentTimeMillis() < this.statusToastUntilMs) {
            int tw = this.font.width(this.statusToast) + 18;
            int tx = (this.width - tw) / 2;
            int ty = pb.y - 24;
            GuiRenderUtils.fillRoundedRect(graphics, tx, ty, tw, 18, 5, 0xEE0F172A);
            GuiRenderUtils.drawRoundedOutline(graphics, tx, ty, tw, 18, 5, accent);
            GuiRenderUtils.drawCenteredText(graphics, this.font, this.statusToast, tx + tw / 2, ty + 5, 0xFFF8FAFC);
        }
    }

    private void drawChipButton(
            GuiGraphicsExtractor graphics, String id, String label,
            int x, int y, int w, int h,
            int fill, int hoverFill, int border, int textCol,
            int mouseX, int mouseY
    ) {
        boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        GuiRenderUtils.fillRoundedRect(graphics, x, y, w, h, 4, hov ? hoverFill : fill);
        GuiRenderUtils.drawRoundedOutline(graphics, x, y, w, h, 4, border);
        GuiRenderUtils.drawCenteredText(graphics, this.font, label, x + w / 2, y + (h - this.font.lineHeight) / 2 + 1, textCol);
        this.clickableRegions.add(new ButtonRect(id, x, y, w, h));
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        for (int i = this.clickableRegions.size() - 1; i >= 0; i--) {
            ButtonRect btn = this.clickableRegions.get(i);
            if (btn.contains(mx, my)) {
                if (handleButtonClick(btn.id())) {
                    playClick();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        return super.charTyped(event);
    }

    private boolean handleButtonClick(String id) {
        Minecraft client = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (id.equals("btn_vanilla")) {
            bypassRedirectOnce = true;
            client.gui.setScreen(this.vanilla);
            return true;
        }
        if (id.equals("btn_cancel")) {
            onClose();
            return true;
        }
        if (id.equals("btn_save")) {
            String newName = this.nameBox.getValue().trim();
            if (!newName.isEmpty() && !newName.equals(this.initialName)) {
                ((EditWorldScreenAccessor) this.vanilla).starclient$invokeOnRename(newName);
            }
            WorldMetadataManager.setWorldNote(this.levelId, this.noteBox.getValue());
            WorldMetadataManager.setWorldFolder(this.levelId, this.selectedFolderId);
            WorldMetadataManager.setPinned(this.levelId, this.pinned);
            this.callback.accept(true);
            return true;
        }
        if (id.equals("btn_pin")) {
            this.pinned = !this.pinned;
            return true;
        }
        if (id.equals("btn_copy_seed")) {
            long lp = this.summary != null ? this.summary.getLastPlayed() : 0L;
            var inspect = WorldMetadataManager.getCachedInspect(this.levelId, lp);
            if (inspect != null && inspect.hasSeed) {
                client.keyboardHandler.setClipboard(inspect.seedText);
                showToast("Copied seed: " + inspect.seedText);
            }
            return true;
        }
        if (id.equals("folder_none")) {
            this.selectedFolderId = "";
            return true;
        }
        if (id.startsWith("folder_")) {
            this.selectedFolderId = id.substring("folder_".length());
            return true;
        }
        if (id.equals("act_backup")) {
            showToast("Creating backup...");
            EditWorldScreen.makeBackupAndShowToast(this.levelAccess).whenComplete((ok, err) ->
                    client.execute(() -> showToast(Boolean.TRUE.equals(ok) ? "Backup created!" : "Backup failed")));
            return true;
        }
        if (id.equals("act_duplicate") && !this.busyAction) {
            duplicateWorld(client);
            return true;
        }
        if (id.equals("act_optimize")) {
            client.gui.setScreen(OptimizeWorldScreen.create(client, this.callback, client.getFixerUpper(), this.levelAccess, false));
            return true;
        }
        if (id.equals("act_open_folder")) {
            PlatformCompat.openPath(this.levelAccess.getLevelPath(LevelResource.ROOT));
            return true;
        }
        if (id.equals("act_open_backups")) {
            try {
                Path bp = client.getLevelSource().getBackupPath();
                Files.createDirectories(bp);
                PlatformCompat.openPath(bp);
            } catch (Exception e) {
                showToast("Cannot open backups folder");
            }
            return true;
        }
        if (id.equals("act_reset_icon") && this.hasIcon) {
            this.levelAccess.getIconFile().ifPresent(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (Exception ignored) {
                }
            });
            loadIconFromDisk();
            showToast("World icon cleared");
            return true;
        }
        if (id.equals("act_export")) {
            exportWorldInfo();
            return true;
        }
        return false;
    }

    private void duplicateWorld(Minecraft client) {
        this.busyAction = true;
        showToast("Duplicating world...");
        String baseName = this.nameBox.getValue().trim();
        String worldDisplay = baseName.isEmpty() ? this.initialName : baseName;
        Path srcDir = this.levelAccess.getLevelPath(LevelResource.ROOT);
        LevelStorageSource source = client.getLevelSource();

        CompletableFuture.runAsync(() -> {
            try {
                String targetFolder = FileUtil.findAvailableName(source.getBaseDir(), this.levelId + " Copy", "");
                Path dstDir = source.getLevelPath(targetFolder);
                try (var stream = Files.walk(srcDir)) {
                    var it = stream.iterator();
                    while (it.hasNext()) {
                        Path srcPath = it.next();
                        if ("session.lock".equals(srcPath.getFileName().toString())) {
                            continue;
                        }
                        Path rel = srcDir.relativize(srcPath);
                        Path dstPath = dstDir.resolve(rel.toString());
                        if (Files.isDirectory(srcPath)) {
                            Files.createDirectories(dstPath);
                        } else {
                            Files.createDirectories(dstPath.getParent());
                            Files.copy(srcPath, dstPath, StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
                try (var dupAccess = source.validateAndCreateAccess(targetFolder)) {
                    dupAccess.renameLevel(worldDisplay + " (Copy)");
                }
                if (!this.selectedFolderId.isEmpty()) {
                    WorldMetadataManager.setWorldFolder(targetFolder, this.selectedFolderId);
                }
                if (!this.noteBox.getValue().isBlank()) {
                    WorldMetadataManager.setWorldNote(targetFolder, this.noteBox.getValue());
                }
                client.execute(() -> {
                    this.busyAction = false;
                    showToast("Duplicated to '" + targetFolder + "'");
                });
            } catch (Exception e) {
                client.execute(() -> {
                    this.busyAction = false;
                    showToast("Duplicate failed: " + e.getMessage());
                });
            }
        });
    }

    private void exportWorldInfo() {
        try {
            Path worldDir = this.levelAccess.getLevelPath(LevelResource.ROOT);
            long lp = this.summary != null ? this.summary.getLastPlayed() : 0L;
            var inspect = WorldMetadataManager.getCachedInspect(this.levelId, lp);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("levelId", this.levelId);
            out.put("name", this.nameBox.getValue().trim());
            out.put("version", this.summary != null ? this.summary.getWorldVersionName().getString() : "");
            out.put("gameMode", this.summary != null ? this.summary.getGameMode().getName() : "");
            out.put("hardcore", this.summary != null && this.summary.isHardcore());
            out.put("seed", (inspect != null && inspect.hasSeed) ? inspect.seedText : "");
            out.put("diskSize", inspect != null ? inspect.formattedSize : "");
            out.put("note", this.noteBox.getValue().trim());
            out.put("folderId", this.selectedFolderId);
            out.put("pinned", this.pinned);
            out.put("exportedAt", DATE_FMT.format(new Date()));

            Path target = worldDir.resolve("world_export.json");
            Files.writeString(target, GSON.toJson(out), StandardCharsets.UTF_8);
            showToast("Exported world_export.json");
        } catch (Exception e) {
            showToast("Export failed: " + e.getMessage());
        }
    }

    private void showToast(String msg) {
        this.statusToast = msg != null ? msg : "";
        this.statusToastUntilMs = System.currentTimeMillis() + 2600L;
    }

    private void playClick() {
        Minecraft.getInstance().getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private record PanelBounds(int x, int y, int w, int h) {}
}
