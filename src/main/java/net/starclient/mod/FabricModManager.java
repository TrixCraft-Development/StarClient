package net.starclient.mod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import net.starclient.StarClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class FabricModManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> BUILTIN_LIBRARIES = Set.of(
            "minecraft", "java", "fabricloader", "fabric-api", "fabric-api-base", "mixinextras"
    );

    public record InstalledModInfo(
            String id,
            String name,
            String version,
            String description,
            List<String> authors,
            String homepageUrl,
            String sourcesUrl,
            Path iconFile,
            boolean isLibrary,
            boolean isStarClient,
            boolean hasNativeConfig,
            List<Path> configFiles
    ) {
        public boolean isConfigurable() {
            return isStarClient || hasNativeConfig || (configFiles != null && !configFiles.isEmpty());
        }
    }

    private final ModConfigBridge configBridge = new ModConfigBridge();
    private final Set<String> pinnedModIds = ConcurrentHashMap.newKeySet();
    private volatile boolean pinsLoaded = false;
    private volatile List<InstalledModInfo> installedMods = List.of();
    private volatile boolean scanned = false;

    public synchronized void scanInstalledMods() {
        ensurePinsLoaded();
        configBridge.scanConfigFactories();

        var allContainers = FabricLoader.getInstance().getAllMods();
        List<String> allIds = new ArrayList<>(allContainers.size());
        for (ModContainer container : allContainers) {
            allIds.add(container.getMetadata().getId());
        }

        Path configDir = getConfigDirectory();
        Map<String, List<Path>> configFilesByMod = ModConfigFileScanner.scan(configDir, allIds);

        List<InstalledModInfo> scannedList = new ArrayList<>(allContainers.size());
        for (ModContainer mod : allContainers) {
            ModMetadata meta = mod.getMetadata();
            String id = meta.getId();
            String name = meta.getName() != null && !meta.getName().isBlank() ? meta.getName() : id;
            String version = meta.getVersion().getFriendlyString();
            String description = meta.getDescription() != null ? meta.getDescription().trim() : "";

            List<String> authors = new ArrayList<>();
            for (Person person : meta.getAuthors()) {
                if (person.getName() != null && !person.getName().isBlank()) {
                    authors.add(person.getName().trim());
                }
            }

            String homepageUrl = meta.getContact().get("homepage").orElse("").trim();
            String sourcesUrl = meta.getContact().get("sources").orElse("").trim();

            Path iconFile = meta.getIconPath(64)
                    .flatMap(mod::findPath)
                    .or(() -> meta.getIconPath(32).flatMap(mod::findPath))
                    .orElse(null);

            boolean isStarClient = id.equals("starclient") || id.equals("starclient_lite");
            boolean isLibrary = !isStarClient && detectLibrary(id, meta);
            boolean hasNativeConfig = !isStarClient && configBridge.hasConfigScreen(id);
            List<Path> configFiles = configFilesByMod.getOrDefault(id, List.of());

            scannedList.add(new InstalledModInfo(
                    id,
                    name,
                    version,
                    description,
                    Collections.unmodifiableList(authors),
                    homepageUrl,
                    sourcesUrl,
                    iconFile,
                    isLibrary,
                    isStarClient,
                    hasNativeConfig,
                    configFiles
            ));
        }

        scannedList.sort(Comparator.comparing(m -> m.name().toLowerCase(Locale.ROOT)));
        this.installedMods = List.copyOf(scannedList);
        this.scanned = true;
        StarClient.LOGGER.info("Fabric Mod Manager detected {} loaded mods ({} visible, {} with config screens).",
                scannedList.size(), getVisibleModCount(), configBridge.getConfigurableModCount());
    }

    public synchronized void rescan() {
        scanInstalledMods();
    }

    public List<InstalledModInfo> getInstalledMods() {
        if (!this.scanned) {
            scanInstalledMods();
        }
        return this.installedMods;
    }

    public int getVisibleModCount() {
        List<InstalledModInfo> list = getInstalledMods();
        int count = 0;
        for (InstalledModInfo mod : list) {
            if (!mod.isLibrary()) {
                count++;
            }
        }
        return count;
    }

    public int getConfigurableVisibleModCount() {
        List<InstalledModInfo> list = getInstalledMods();
        int count = 0;
        for (InstalledModInfo mod : list) {
            if (!mod.isLibrary() && mod.isConfigurable()) {
                count++;
            }
        }
        return count;
    }

    public ModConfigBridge getConfigBridge() {
        return this.configBridge;
    }

    public Path getConfigDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public Path getModsDirectory() {
        return FabricLoader.getInstance().getGameDir().resolve("mods");
    }

    public boolean isPinned(String modId) {
        ensurePinsLoaded();
        return modId != null && pinnedModIds.contains(modId);
    }

    public synchronized void togglePinned(String modId) {
        ensurePinsLoaded();
        if (modId == null || modId.isBlank()) {
            return;
        }
        if (!pinnedModIds.remove(modId)) {
            pinnedModIds.add(modId);
        }
        savePins();
    }

    private synchronized void ensurePinsLoaded() {
        if (pinsLoaded) {
            return;
        }
        pinsLoaded = true;
        pinnedModIds.clear();
        Path file = getPinnedFile();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (parsed.isJsonArray()) {
                for (JsonElement el : parsed.getAsJsonArray()) {
                    if (el.isJsonPrimitive()) {
                        String id = el.getAsString().trim();
                        if (!id.isEmpty()) {
                            pinnedModIds.add(id);
                        }
                    }
                }
            }
        } catch (Exception e) {
            StarClient.LOGGER.warn("Failed loading pinned mods list: {}", e.toString());
        }
    }

    private synchronized void savePins() {
        Path file = getPinnedFile();
        try {
            Files.createDirectories(file.getParent());
            JsonArray arr = new JsonArray();
            List<String> sorted = new ArrayList<>(new LinkedHashSet<>(pinnedModIds));
            sorted.sort(String::compareTo);
            for (String id : sorted) {
                arr.add(id);
            }
            Path tmp = file.resolveSibling(file.getFileName().toString() + ".tmp");
            Files.writeString(tmp, GSON.toJson(arr), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                JsonArray arr = new JsonArray();
                List<String> sorted = new ArrayList<>(new LinkedHashSet<>(pinnedModIds));
                sorted.sort(String::compareTo);
                for (String id : sorted) {
                    arr.add(id);
                }
                Files.writeString(file, GSON.toJson(arr), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                StarClient.LOGGER.warn("Failed saving pinned mods list: {}", ex.toString());
            }
        }
    }

    private Path getPinnedFile() {
        return getConfigDirectory().resolve(StarClient.MOD_ID).resolve("pinned_mods.json");
    }

    private static boolean detectLibrary(String id, ModMetadata meta) {
        String lower = id.toLowerCase(Locale.ROOT);
        if (BUILTIN_LIBRARIES.contains(lower)) {
            return true;
        }
        if (meta.containsCustomValue("fabric-loom:generated")) {
            CustomValue generated = meta.getCustomValue("fabric-loom:generated");
            if (generated != null && generated.getType() == CustomValue.CvType.BOOLEAN && generated.getAsBoolean()) {
                return true;
            }
        }
        if (meta.containsCustomValue("modmenu")) {
            CustomValue modmenuVal = meta.getCustomValue("modmenu");
            if (modmenuVal != null && modmenuVal.getType() == CustomValue.CvType.OBJECT) {
                CustomValue.CvObject obj = modmenuVal.getAsObject();
                if (obj.containsKey("parent")) {
                    return true;
                }
                if (obj.containsKey("badges")) {
                    CustomValue badges = obj.get("badges");
                    if (badges != null && badges.getType() == CustomValue.CvType.ARRAY) {
                        for (CustomValue b : badges.getAsArray()) {
                            if (b.getType() == CustomValue.CvType.STRING) {
                                String badgeStr = b.getAsString().toLowerCase(Locale.ROOT);
                                if (badgeStr.equals("library") || badgeStr.equals("minecraft")) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
        }
        if (lower.startsWith("fabric-") && meta.containsCustomValue("fabric-api:module-lifecycle")) {
            return true;
        }
        if (lower.startsWith("org_") || lower.startsWith("com_") || lower.startsWith("net_")) {
            // Common bundled JiJ library ID convention
            return lower.contains("_") && lower.split("_").length >= 3;
        }
        return false;
    }
}
