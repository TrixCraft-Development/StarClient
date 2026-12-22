package net.starclient.theme;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.GlyphStitcher;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.mixin.FontAccessor;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Manages bundled open-source TTF fonts and user drop-in {@code .ttf} / {@code .otf} fonts
 * under {@code config/starclient/fonts/}, with automatic fallback to Minecraft's default font
 * for missing symbols, emojis, and custom resource fonts (such as {@code starclient:badges}).
 */
public final class CustomFontManager {
    public static final String VANILLA_ID = "vanilla";
    private static final String FONTS_SUBDIR = "fonts";

    public record FontOptionEntry(
            String id,
            String displayName,
            boolean bundled,
            String resourcePath,
            Path externalFile
    ) {
    }

    private static final class CachedFontEntry implements AutoCloseable {
        final FontSet fontSet;
        final Font font;

        CachedFontEntry(FontSet fontSet, Font font) {
            this.fontSet = fontSet;
            this.font = font;
        }

        @Override
        public void close() {
            try {
                fontSet.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static final List<FontOptionEntry> BUILTIN_FONTS = List.of(
            new FontOptionEntry(VANILLA_ID, "Minecraft Vanilla", true, null, null),
            new FontOptionEntry("roboto", "Roboto", true, "assets/starclient/fonts/roboto.ttf", null),
            new FontOptionEntry("bai_jamjuree", "Bai Jamjuree", true, "assets/starclient/fonts/bai_jamjuree.ttf", null),
            new FontOptionEntry("bai_jamjuree_semibold", "Bai Jamjuree Bold", true, "assets/starclient/fonts/bai_jamjuree_semibold.ttf", null)
    );

    private static final AtomicInteger TEXTURE_SEQ = new AtomicInteger(1);
    private static final Map<String, CachedFontEntry> FONT_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> FAILED_FONTS = ConcurrentHashMap.newKeySet();
    private static volatile List<FontOptionEntry> availableFonts = new ArrayList<>(BUILTIN_FONTS);
    private static volatile boolean scanned = false;
    private static volatile Font lastFallbackRef = null;

    private CustomFontManager() {
    }

    public static Path getFontsDirectory() {
        Minecraft mc = Minecraft.getInstance();
        Path base = (mc != null && mc.gameDirectory != null)
                ? mc.gameDirectory.toPath()
                : Path.of(".");
        return base.resolve(StarClient.CONFIG_FOLDER).resolve(FONTS_SUBDIR);
    }

    public static synchronized List<FontOptionEntry> scanAvailableFonts() {
        Path dir = getFontsDirectory();
        try {
            Files.createDirectories(dir);
            Path readme = dir.resolve("README.txt");
            if (!Files.exists(readme)) {
                Files.writeString(readme,
                        "Drop any .ttf or .otf font files into this folder, then click Rescan in Star Client's Theme & Font Studio.\n"
                                + "Bundled fonts (Roboto, Bai Jamjuree) are always available without copying files here.\n",
                        StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
        }

        List<FontOptionEntry> list = new ArrayList<>(BUILTIN_FONTS);
        if (Files.isDirectory(dir)) {
            List<FontOptionEntry> custom = new ArrayList<>();
            try (Stream<Path> stream = Files.list(dir)) {
                for (Path p : stream.toList()) {
                    if (!Files.isRegularFile(p)) {
                        continue;
                    }
                    String fileName = p.getFileName().toString();
                    String lower = fileName.toLowerCase(Locale.ROOT);
                    if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) {
                        continue;
                    }
                    String id = "file:" + lower;
                    int dot = fileName.lastIndexOf('.');
                    String label = (dot > 0 ? fileName.substring(0, dot) : fileName)
                            .replace('_', ' ')
                            .replace('-', ' ')
                            .trim();
                    if (label.isEmpty()) {
                        label = fileName;
                    }
                    custom.add(new FontOptionEntry(id, label, false, null, p));
                }
            } catch (IOException e) {
                StarClient.LOGGER.warn("Failed scanning custom fonts folder: {}", e.toString());
            }
            custom.sort(Comparator.comparing(e -> e.displayName().toLowerCase(Locale.ROOT)));
            list.addAll(custom);
        }

        availableFonts = List.copyOf(list);
        scanned = true;
        return availableFonts;
    }

    public static List<FontOptionEntry> getAvailableFonts() {
        if (!scanned) {
            return scanAvailableFonts();
        }
        return availableFonts;
    }

    public static FontOptionEntry findEntry(String fontId) {
        if (fontId == null || fontId.isBlank()) {
            return BUILTIN_FONTS.getFirst();
        }
        for (FontOptionEntry entry : getAvailableFonts()) {
            if (entry.id().equalsIgnoreCase(fontId)) {
                return entry;
            }
        }
        return null;
    }

    public static boolean hasFont(String fontId) {
        return findEntry(fontId) != null;
    }

    public static Font resolveFont(Font fallback) {
        if (fallback == null) {
            return null;
        }
        StarClient sc = StarClient.getInstance();
        if (sc == null || sc.getClientSettings() == null) {
            return fallback;
        }
        ClientSettings cs = sc.getClientSettings();
        String fontId = cs.getClientFontId();
        if (fontId == null || fontId.isBlank() || VANILLA_ID.equalsIgnoreCase(fontId)) {
            return fallback;
        }
        return getFontById(fontId, (float) cs.getClientFontSize(), fallback);
    }

    public static Font getFontById(String fontId, float size, Font fallback) {
        if (fallback == null || fontId == null || fontId.isBlank() || VANILLA_ID.equalsIgnoreCase(fontId)) {
            return fallback;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread()) {
            return fallback;
        }
        // Invalidate cache if Minecraft reloaded its vanilla Font instance
        if (lastFallbackRef != null && lastFallbackRef != fallback) {
            clearCache();
        }
        lastFallbackRef = fallback;

        float clampedSize = Math.clamp(size, 8.0F, 16.0F);
        String cacheKey = fontId.toLowerCase(Locale.ROOT) + "@" + Math.round(clampedSize * 2.0F);
        if (FAILED_FONTS.contains(cacheKey)) {
            return fallback;
        }
        CachedFontEntry cached = FONT_CACHE.get(cacheKey);
        if (cached != null) {
            return cached.font;
        }

        FontOptionEntry entry = findEntry(fontId);
        if (entry == null) {
            return fallback;
        }

        CachedFontEntry loaded = loadCustomFont(entry, clampedSize, fallback, mc);
        if (loaded == null) {
            FAILED_FONTS.add(cacheKey);
            return fallback;
        }
        FONT_CACHE.put(cacheKey, loaded);
        return loaded.font;
    }

    public static synchronized void reloadFonts() {
        clearCache();
        scanAvailableFonts();
    }

    public static synchronized void clearCache() {
        for (CachedFontEntry entry : FONT_CACHE.values()) {
            entry.close();
        }
        FONT_CACHE.clear();
        FAILED_FONTS.clear();
    }

    private static CachedFontEntry loadCustomFont(FontOptionEntry entry, float size, Font fallback, Minecraft mc) {
        byte[] bytes;
        try {
            if (entry.resourcePath() != null) {
                try (InputStream is = CustomFontManager.class.getClassLoader().getResourceAsStream(entry.resourcePath())) {
                    if (is == null) {
                        StarClient.LOGGER.warn("Bundled font resource missing: {}", entry.resourcePath());
                        return null;
                    }
                    bytes = is.readAllBytes();
                }
            } else if (entry.externalFile() != null && Files.isRegularFile(entry.externalFile())) {
                bytes = Files.readAllBytes(entry.externalFile());
            } else {
                return null;
            }
        } catch (Throwable t) {
            StarClient.LOGGER.warn("Failed reading font '{}': {}", entry.displayName(), t.toString());
            return null;
        }

        if (bytes.length == 0) {
            return null;
        }

        ByteBuffer nativeBuf = MemoryUtil.memAlloc(bytes.length);
        TrueTypeGlyphProvider ttfProvider = null;
        FontSet fontSet = null;
        try {
            nativeBuf.put(bytes).flip();
            synchronized (FreeTypeUtil.LIBRARY_LOCK) {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    PointerBuffer facePtr = stack.mallocPointer(1);
                    int err = FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), nativeBuf, 0L, facePtr);
                    if (FreeTypeUtil.checkError(err, "Loading custom font " + entry.displayName())) {
                        MemoryUtil.memFree(nativeBuf);
                        return null;
                    }
                    FT_Face face = FT_Face.create(facePtr.get(0));
                    ttfProvider = new TrueTypeGlyphProvider(nativeBuf, face, size, 4.0F, 0.0F, 0.5F, "");
                }
            }

            IntSet supported = ttfProvider.getSupportedGlyphs();
            int seq = TEXTURE_SEQ.getAndIncrement();
            GlyphStitcher stitcher = new GlyphStitcher(
                    mc.getTextureManager(),
                    Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "custom_font/" + seq)
            );
            fontSet = new FontSet(stitcher);
            fontSet.reload(List.of(new GlyphProvider.Conditional(ttfProvider, FontOption.Filter.ALWAYS_PASS)), Set.of());

            Font.Provider vanillaProvider = ((FontAccessor) fallback).starclient$getProvider();
            GlyphSource customSource = fontSet.source(false);
            GlyphSource vanillaDefaultSource = vanillaProvider.glyphs(FontDescription.DEFAULT);

            GlyphSource compositeSource = new GlyphSource() {
                @Override
                public BakedGlyph getGlyph(int codePoint) {
                    if (codePoint >= 32 && supported.contains(codePoint)) {
                        return customSource.getGlyph(codePoint);
                    }
                    return vanillaDefaultSource.getGlyph(codePoint);
                }

                @Override
                public BakedGlyph getRandomGlyph(RandomSource rng, int width) {
                    return vanillaDefaultSource.getRandomGlyph(rng, width);
                }
            };

            Font.Provider compositeProvider = new Font.Provider() {
                @Override
                public GlyphSource glyphs(FontDescription description) {
                    if (FontDescription.DEFAULT.equals(description)) {
                        return compositeSource;
                    }
                    return vanillaProvider.glyphs(description);
                }

                @Override
                public EffectGlyph effect() {
                    return vanillaProvider.effect();
                }
            };

            Font customFont = new Font(compositeProvider);
            StarClient.LOGGER.info("Loaded custom font '{}' (size {}px).", entry.displayName(), size);
            return new CachedFontEntry(fontSet, customFont);
        } catch (Throwable t) {
            StarClient.LOGGER.warn("Failed initializing custom font '{}': {}", entry.displayName(), t.toString());
            if (fontSet != null) {
                try {
                    fontSet.close();
                } catch (Throwable ignored) {
                }
            } else if (ttfProvider != null) {
                try {
                    ttfProvider.close();
                } catch (Throwable ignored) {
                }
            } else {
                MemoryUtil.memFree(nativeBuf);
            }
            return null;
        }
    }
}
