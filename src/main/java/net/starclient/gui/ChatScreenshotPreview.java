package net.starclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.ActiveTextCollector;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.module.BetterScreenshotsState;
import net.starclient.module.ChatPlusState;
import net.starclient.util.DynamicTextureCompat;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Floating thumbnail preview card when hovering screenshot links/chips in chat.
 * Decodes local PNG thumbnails asynchronously and caches up to 16 GPU textures.
 */
public final class ChatScreenshotPreview {
    private static final int MAX_CACHE = 16;
    private static final int PREVIEW_MAX_W = 192;
    private static final int PREVIEW_MAX_H = 108;

    private static final AtomicInteger TEX_SEQ = new AtomicInteger(1);
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Star-ChatShotPreview");
        t.setDaemon(true);
        return t;
    });

    private record CachedThumb(Identifier id, DynamicTextureCompat tex, int w, int h) {}
    private record PendingUpload(String key, NativeImage image, int w, int h) {}

    private static final Map<String, CachedThumb> CACHE = new LinkedHashMap<>(16, 0.75F, true);
    private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();
    private static final ConcurrentLinkedQueue<PendingUpload> PENDING = new ConcurrentLinkedQueue<>();

    private static volatile String hoveredPath = null;

    private ChatScreenshotPreview() {
    }

    public static void render(GuiGraphicsExtractor graphics, Font font, int screenW, int screenH, int mouseX, int mouseY) {
        if (!ChatPlusState.isScreenshotHoverPreviewEnabled()) {
            hoveredPath = null;
            return;
        }
        drainUploads();

        Minecraft mc = Minecraft.getInstance();
        if (mc.gui == null || mc.gui.hud == null || mc.gui.hud.getChat() == null) return;

        // Probe the hovered chat component's Style for a screenshot file link
        String foundPath = null;
        try {
            ActiveTextCollector.ClickableStyleFinder finder = new ActiveTextCollector.ClickableStyleFinder(font, mouseX, mouseY);
            mc.gui.hud.getChat().captureClickableText(finder, screenH, mc.gui.hud.getGuiTicks(), ChatComponent.DisplayMode.FOREGROUND);
            Style style = finder.result();
            if (style != null && style.getClickEvent() != null) {
                ClickEvent evt = style.getClickEvent();
                if (evt instanceof ClickEvent.OpenFile openFile) {
                    String p = openFile.file().getAbsolutePath();
                    if (isImagePath(p)) foundPath = p;
                } else if (evt instanceof ClickEvent.CopyToClipboard copyEvt) {
                    String val = copyEvt.value();
                    if (val != null && val.startsWith(BetterScreenshotsState.COPY_ACTION_PREFIX)) {
                        String p = val.substring(BetterScreenshotsState.COPY_ACTION_PREFIX.length());
                        if (isImagePath(p)) foundPath = p;
                    }
                }
            }
        } catch (Throwable ignored) {
            return;
        }

        hoveredPath = foundPath;
        if (foundPath == null) return;

        Path path = Path.of(foundPath);
        if (!Files.isRegularFile(path)) return;

        CachedThumb thumb = CACHE.get(foundPath);
        if (thumb == null) {
            if (LOADING.add(foundPath)) {
                String key = foundPath;
                DECODER.execute(() -> {
                    try (InputStream is = Files.newInputStream(path)) {
                        NativeImage img = NativeImage.read(is);
                        PENDING.add(new PendingUpload(key, img, img.getWidth(), img.getHeight()));
                    } catch (Throwable ignored) {
                    } finally {
                        LOADING.remove(key);
                    }
                });
            }
            return;
        }

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int bg = 0xEE000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int border = cs.getMenuBorderColor();
        int accent = cs.getMenuAccentColor();

        float scale = Math.min((float) PREVIEW_MAX_W / Math.max(1, thumb.w), (float) PREVIEW_MAX_H / Math.max(1, thumb.h));
        int dw = Math.max(48, Math.round(thumb.w * scale));
        int dh = Math.max(32, Math.round(thumb.h * scale));
        int cardW = dw + 8;
        int cardH = dh + 22;
        int cx = Math.min(screenW - cardW - 6, Math.max(6, mouseX + 10));
        int cy = Math.max(6, mouseY - cardH - 10);

        GuiRenderUtils.drawDropShadow(graphics, cx, cy, cardW, cardH, 6, 4, 110);
        GuiRenderUtils.fillRoundedRect(graphics, cx, cy, cardW, cardH, 6, bg);
        GuiRenderUtils.drawRoundedOutline(graphics, cx, cy, cardW, cardH, 6, accent);
        graphics.blit(thumb.id, cx + 4, cy + 4, cx + 4 + dw, cy + 4 + dh, 0.0F, 1.0F, 0.0F, 1.0F);
        String name = new File(foundPath).getName();
        GuiRenderUtils.drawText(graphics, font,
                GuiRenderUtils.truncateWithEllipsis(font, name + " • " + thumb.w + "x" + thumb.h, cardW - 10),
                cx + 5, cy + dh + 8, 0xFFCBD5E1);
    }

    private static void drainUploads() {
        Minecraft mc = Minecraft.getInstance();
        PendingUpload p;
        while ((p = PENDING.poll()) != null) {
            if (CACHE.containsKey(p.key)) {
                p.image.close();
                continue;
            }
            try {
                Identifier id = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "chat_shot_" + TEX_SEQ.getAndIncrement());
                DynamicTextureCompat tex = new DynamicTextureCompat(() -> "starclient_chat_shot", p.image);
                tex.register(mc.getTextureManager(), id);
                CACHE.put(p.key, new CachedThumb(id, tex, p.w, p.h));
                if (CACHE.size() > MAX_CACHE) {
                    var it = CACHE.entrySet().iterator();
                    if (it.hasNext()) {
                        CachedThumb old = it.next().getValue();
                        it.remove();
                        mc.getTextureManager().release(old.id);
                        old.tex.close();
                    }
                }
            } catch (Throwable t) {
                try {
                    p.image.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean isImagePath(String p) {
        if (p == null) return false;
        String lower = p.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
    }
}
