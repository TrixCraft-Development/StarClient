package net.starclient;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;
import net.starclient.module.Module;
import net.starclient.module.ModuleManager;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In-Game Crash Doctor: rule-based analyzer that translates raw JVM / Minecraft / Mixin
 * stack traces and logs into plain-English explanations, suspected mod/module attribution,
 * actionable fix steps, and safe one-click recovery helpers.
 */
public final class CrashDoctor {

    public record Diagnosis(
            String id,
            String title,
            String severity,
            String summary,
            String suspectedSource,
            String suspectedStarModule,
            List<String> fixSteps,
            String rawExcerpt,
            String crashReportPath,
            long timestampMs
    ) {
    }

    private static final int MAX_HISTORY = 12;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Diagnosis> HISTORY = new ArrayList<>();
    private static boolean historyLoaded = false;

    private static final Pattern MIXIN_FROM_MOD_RE = Pattern.compile("from mod ([a-z0-9_\\-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern MIXIN_CFG_RE = Pattern.compile("([a-zA-Z0-9_.\\-]+\\.mixins\\.json)");
    private static final Pattern NO_SUCH_METHOD_RE = Pattern.compile("(?:NoSuchMethodError|NoClassDefFoundError|ClassNotFoundException)[:\\s']+([a-zA-Z0-9_.$\\/]+)");

    private CrashDoctor() {
    }

    public static synchronized void ensureLoaded() {
        if (historyLoaded) {
            return;
        }
        historyLoaded = true;
        File file = getHistoryFile();
        if (file == null || !file.isFile()) {
            return;
        }
        try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonArray()) {
                return;
            }
            HISTORY.clear();
            for (JsonElement el : parsed.getAsJsonArray()) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                List<String> steps = new ArrayList<>();
                if (obj.has("fixSteps") && obj.get("fixSteps").isJsonArray()) {
                    for (JsonElement s : obj.getAsJsonArray("fixSteps")) {
                        if (s.isJsonPrimitive()) {
                            steps.add(s.getAsString());
                        }
                    }
                }
                HISTORY.add(new Diagnosis(
                        str(obj, "id", "diag"),
                        str(obj, "title", "Unknown Crash"),
                        str(obj, "severity", "WARN"),
                        str(obj, "summary", ""),
                        str(obj, "suspectedSource", ""),
                        emptyToNull(str(obj, "suspectedStarModule", "")),
                        steps,
                        str(obj, "rawExcerpt", ""),
                        str(obj, "crashReportPath", ""),
                        obj.has("timestampMs") ? obj.get("timestampMs").getAsLong() : 0L
                ));
            }
        } catch (Throwable ignored) {
        }
    }

    public static synchronized List<Diagnosis> getHistory() {
        ensureLoaded();
        return Collections.unmodifiableList(new ArrayList<>(HISTORY));
    }

    public static synchronized Diagnosis analyze(Throwable root, CrashReport report, Path savedReportPath) {
        StringBuilder combined = new StringBuilder();
        if (root != null) {
            StringWriter sw = new StringWriter();
            root.printStackTrace(new PrintWriter(sw));
            combined.append(sw);
        }
        if (report != null) {
            try {
                combined.append("\n--- Crash Report ---\n").append(report.getFriendlyReport(net.minecraft.ReportType.CRASH));
            } catch (Throwable t) {
                if (report.getTitle() != null) {
                    combined.append('\n').append(report.getTitle());
                }
            }
        }
        Diagnosis diag = analyzeText(combined.toString(), root, savedReportPath != null ? savedReportPath.toString() : "");
        record(diag);
        return diag;
    }

    public static synchronized Diagnosis scanLatestLog() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameDirectory == null) {
            return null;
        }
        File logFile = new File(new File(mc.gameDirectory, "logs"), "latest.log");
        if (!logFile.isFile()) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(logFile.toPath(), StandardCharsets.UTF_8);
            int start = Math.max(0, lines.size() - 350);
            StringBuilder snippet = new StringBuilder();
            for (int i = start; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.contains("/ERROR]") || line.contains("/FATAL]") || line.contains("Exception")
                        || line.contains("Error:") || line.contains("\tat ") || line.contains("Caused by:")) {
                    snippet.append(line).append('\n');
                }
            }
            if (snippet.isEmpty()) {
                return new Diagnosis(
                        "log-clean",
                        "No Recent Errors in latest.log",
                        "INFO",
                        "Crash Doctor scanned the tail of logs/latest.log and found no fatal errors or stack traces.",
                        "Healthy Session",
                        null,
                        List.of("Everything in your current session log looks clean."),
                        "",
                        logFile.getAbsolutePath(),
                        System.currentTimeMillis()
                );
            }
            Diagnosis diag = analyzeText(snippet.toString(), null, logFile.getAbsolutePath());
            record(diag);
            return diag;
        } catch (Throwable t) {
            return null;
        }
    }

    public static Diagnosis analyzeText(String rawText, Throwable root, String reportPath) {
        String text = rawText == null ? "" : rawText;
        String lower = text.toLowerCase(Locale.ROOT);
        String excerpt = buildExcerpt(text);
        String starModule = detectSuspectedStarModule(text);
        long now = System.currentTimeMillis();

        // 1. Out of Memory
        if (lower.contains("outofmemoryerror") || lower.contains("java heap space") || lower.contains("gc overhead limit exceeded")) {
            long maxBytes = Runtime.getRuntime().maxMemory();
            double allocGb = maxBytes > 0 ? (maxBytes / (1024.0 * 1024.0 * 1024.0)) : 2.0;
            String allocStr = String.format(Locale.ROOT, "%.1f GB", allocGb);
            int recGb = allocGb < 4.0 ? 4 : 6;
            return new Diagnosis(
                    "oom",
                    "Out of RAM — Allocate " + recGb + " GB+",
                    "CRITICAL",
                    "Minecraft ran out of Java heap memory (currently capped at " + allocStr + "). Heavy modpacks, HD resource packs, or shaders need at least " + recGb + " GB.",
                    "JVM Heap Memory (" + allocStr + ")",
                    starModule,
                    List.of(
                            "Open the Star Client Launcher -> Profiles -> Edit Profile.",
                            "Raise the Allocated Memory (RAM) slider to " + recGb + " GB (4096–6144 MB).",
                            "If using high-res resource packs or shaders, set Render Distance <= 16 chunks."
                    ),
                    excerpt,
                    reportPath,
                    now
            );
        }

        // 2. Conflicting Mixin
        if (lower.contains("mixinapplyerror") || lower.contains("invalidinjectionexception") || lower.contains("mixintransformererror")) {
            String culpritMod = extractModFromMixin(text);
            String title = culpritMod != null ? ("Conflicting Mixin (" + culpritMod + ")") : "Conflicting Mixin Injection";
            List<String> steps = new ArrayList<>();
            if (culpritMod != null && !culpritMod.equalsIgnoreCase("starclient") && !culpritMod.equalsIgnoreCase("starclient_legit")) {
                steps.add("Update or temporarily disable mod '" + culpritMod + "' — its bytecode hook does not match this Minecraft version.");
            } else {
                steps.add("Check if another optimization or rendering mod conflicts with the patched class.");
            }
            steps.add("Verify all mods in mods/ target Minecraft " + StarClient.MC_VERSION + ".");
            steps.add("If using Distant Horizons with Vulkan, ensure a Vulkan-compatible DH build is installed.");
            return new Diagnosis(
                    "mixin",
                    title,
                    "CRITICAL",
                    "A SpongePowered Mixin failed to inject into a Minecraft class, usually caused by an outdated mod or two mods modifying the same method.",
                    culpritMod != null ? ("Mod: " + culpritMod) : "Mixin Subsystem",
                    starModule,
                    steps,
                    excerpt,
                    reportPath,
                    now
            );
        }

        // 3. NoSuchMethodError / NoClassDefFoundError
        if (lower.contains("nosuchmethoderror") || lower.contains("noclassdeffounderror") || lower.contains("incompatibleclasschangeerror")) {
            String symbol = extractFailingSymbol(text);
            String modGuess = guessModFromPackage(symbol, text);
            String title = modGuess != null
                    ? ("Mod Version Mismatch (" + modGuess + ")")
                    : "Outdated or Incompatible Mod API";
            return new Diagnosis(
                    "linkage",
                    title,
                    "CRITICAL",
                    "A mod called a Minecraft or library method that changed in Minecraft " + StarClient.MC_VERSION + (symbol != null ? (" (" + symbol + ")") : "") + ".",
                    modGuess != null ? ("Mod: " + modGuess) : (symbol != null ? symbol : "Mod Linkage"),
                    starModule,
                    List.of(
                            modGuess != null
                                    ? "Update or disable '" + modGuess + "' — it appears compiled against a different Minecraft minor release."
                                    : "Look at the first non-Minecraft package in the stack trace and update that mod to MC " + StarClient.MC_VERSION + ".",
                            "Verify Fabric API is updated to the latest release for MC " + StarClient.MC_VERSION + "."
                    ),
                    excerpt,
                    reportPath,
                    now
            );
        }

        // 4. NVIDIA DLSS / Streamline DLL mismatch
        if (lower.contains("vulkandlssbridge") || lower.contains("sl.interposer") || lower.contains("streamline")
                || lower.contains("wrongmethodtypeexception") && lower.contains("dlss")) {
            return new Diagnosis(
                    "dlss",
                    "DLSS / Streamline DLL Mismatch",
                    "HIGH",
                    "NVIDIA Streamline / DLSS encountered a native binary mismatch or evaluation error during upscaling.",
                    "Resolution Scale / Streamline",
                    "Resolution Scale",
                    List.of(
                            "Re-copy matching NVIDIA Streamline v2.14 DLLs via Launcher -> Profile Settings -> DLSS Setup.",
                            "Or disable the 'Resolution Scale' module in Star Client (or switch to FSR 1.0 mode).",
                            "Ensure your NVIDIA GPU driver is up to date."
                    ),
                    excerpt,
                    reportPath,
                    now
            );
        }

        // 5. Shader / Post-Effect / Vulkan pipeline failure
        if (lower.contains("shadercompileexception") || lower.contains("compilationexception")
                || lower.contains("post_effect") || lower.contains("motion_blur")
                || lower.contains("renderpearl") || lower.contains("destination texture is closed")) {
            String inferredModule = starModule != null ? starModule : (lower.contains("motion_blur") ? "Motion Blur" : null);
            return new Diagnosis(
                    "shader",
                    "Shader / Graphics Pipeline Error",
                    "HIGH",
                    "A rendering shader, post-processing effect, or GPU texture failed to compile or bind under the active graphics backend.",
                    inferredModule != null ? ("Star Client: " + inferredModule) : "Graphics / Shader Pipeline",
                    inferredModule,
                    List.of(
                            inferredModule != null
                                    ? "Try disabling '" + inferredModule + "' below and reload your world."
                                    : "Disable custom Iris shaderpacks or post-processing modules (Motion Blur / Resolution Scale) to isolate the shader.",
                            "Ensure your GPU driver supports the active Vulkan/OpenGL feature set."
                    ),
                    excerpt,
                    reportPath,
                    now
            );
        }

        // 6. Corrupted JSON / Config / World NBT
        if (lower.contains("jsonsyntaxexception") || lower.contains("malformedjsonexception") || lower.contains("reportednbtexception")) {
            return new Diagnosis(
                    "corrupt-data",
                    "Corrupted Config or World File",
                    "HIGH",
                    "A JSON configuration file or NBT world chunk failed validation while reading from disk.",
                    "Config / World Storage",
                    starModule,
                    List.of(
                            "Back up your world save and check recently edited files in config/starclient/ or config/.",
                            "Delete or rename any zero-byte or truncated .json file so Star Client regenerates defaults."
                    ),
                    excerpt,
                    reportPath,
                    now
            );
        }

        // 7. Star Client Module Exception
        if (starModule != null) {
            return new Diagnosis(
                    "star-module",
                    "Module Error in " + starModule,
                    "WARN",
                    "An unhandled exception occurred inside Star Client's '" + starModule + "' module and was safely intercepted before closing the game.",
                    "Star Client: " + starModule,
                    starModule,
                    List.of(
                            "Click 'Disable " + starModule + "' below so it cannot trigger again.",
                            "Open Crash Doctor from Settings anytime to copy this report for debugging."
                    ),
                    excerpt,
                    reportPath,
                    now
            );
        }

        // 8. Generic Fallback
        String errName = root != null ? root.getClass().getSimpleName() : "Runtime Error";
        String msg = root != null && root.getMessage() != null ? root.getMessage().trim() : "An unexpected runtime error occurred.";
        if (msg.length() > 140) {
            msg = msg.substring(0, 137) + "...";
        }
        return new Diagnosis(
                "generic",
                errName + " Intercepted",
                "WARN",
                msg,
                "Minecraft Runtime",
                null,
                List.of(
                        "Click 'Copy Diagnosis' to inspect the full stack trace.",
                        "If it repeats when joining a world, test without recently added mods or shaders."
                ),
                excerpt,
                reportPath,
                now
        );
    }

    private static String extractModFromMixin(String text) {
        Matcher m = MIXIN_FROM_MOD_RE.matcher(text);
        if (m.find()) {
            return m.group(1);
        }
        Matcher cfg = MIXIN_CFG_RE.matcher(text);
        if (cfg.find()) {
            String raw = cfg.group(1).replace(".mixins.json", "").replace("mixins.", "");
            if (!raw.isBlank()) {
                return raw;
            }
        }
        return null;
    }

    private static String extractFailingSymbol(String text) {
        Matcher m = NO_SUCH_METHOD_RE.matcher(text);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private static String guessModFromPackage(String symbol, String text) {
        String search = (symbol != null ? symbol : "") + "\n" + text;
        String lower = search.toLowerCase(Locale.ROOT);
        if (lower.contains("eu/midnightdust") || lower.contains("eu.midnightdust")) return "midnightlib / cullleaves";
        if (lower.contains("seibel/distanthorizons") || lower.contains("distanthorizons")) return "distanthorizons";
        if (lower.contains("irisshaders") || lower.contains("net/irisshaders")) return "iris";
        if (lower.contains("caffeinemc/mods/sodium") || lower.contains("sodium")) return "sodium";
        if (lower.contains("terraformersmc/modmenu")) return "modmenu";
        if (lower.contains("net/starclient")) return "starclient";

        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            String id = mod.getMetadata().getId();
            if (id.equals("minecraft") || id.equals("java") || id.equals("fabricloader") || id.startsWith("fabric-")) {
                continue;
            }
            if (id.length() >= 4 && lower.contains("." + id.replace("-", "") + ".") || lower.contains("/" + id + "/")) {
                return id;
            }
        }
        return null;
    }

    private static String detectSuspectedStarModule(String text) {
        if (text == null) return null;
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("motionblur") || lower.contains("motion_blur")) return "Motion Blur";
        if (lower.contains("resolutionscale") || lower.contains("upscaler") || lower.contains("vulkandlss")) return "Resolution Scale";
        if (lower.contains("freelook")) return "Free Look";
        if (lower.contains("freecam")) return "Free Cam";
        if (lower.contains("soundradar")) return "Sound Radar";
        if (lower.contains("fogcustomizer")) return "Fog Customizer";
        if (lower.contains("worldmap")) return "World Map";
        if (lower.contains("nametags")) return "Nametags";
        if (lower.contains("minimap")) return "Minimap";
        if (lower.contains("storagefinder")) return "Storage Finder";
        if (lower.contains("lightoverlay")) return "Light Overlay";
        if (lower.contains("entityesp")) return "Entity ESP";
        if (lower.contains("chestesp")) return "Chest ESP";
        if (lower.contains("oreesp")) return "Ore ESP";
        if (lower.contains("itemesp")) return "Item ESP";

        StarClient sc = StarClient.getInstance();
        ModuleManager mm = sc != null ? sc.getModuleManager() : null;
        if (mm != null) {
            for (Module mod : mm.getModules()) {
                String compact = mod.getName().replaceAll("[^a-zA-Z0-9]", "").toLowerCase(Locale.ROOT);
                if (compact.length() >= 5 && lower.contains("starclient." + compact) || lower.contains(compact + "state")) {
                    return mod.getName();
                }
            }
        }
        return null;
    }

    private static String buildExcerpt(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String[] lines = text.split("\\r?\\n");
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (String line : lines) {
            if (count >= 18) break;
            String trimmed = line.stripTrailing();
            if (!trimmed.isEmpty()) {
                sb.append(trimmed).append('\n');
                count++;
            }
        }
        return sb.toString().trim();
    }

    private static void record(Diagnosis diag) {
        if (diag == null) return;
        HISTORY.add(0, diag);
        while (HISTORY.size() > MAX_HISTORY) {
            HISTORY.remove(HISTORY.size() - 1);
        }
        saveHistory();
    }

    private static void saveHistory() {
        File file = getHistoryFile();
        if (file == null) return;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            JsonArray arr = new JsonArray();
            for (Diagnosis d : HISTORY) {
                JsonObject obj = new JsonObject();
                obj.addProperty("id", d.id());
                obj.addProperty("title", d.title());
                obj.addProperty("severity", d.severity());
                obj.addProperty("summary", d.summary());
                obj.addProperty("suspectedSource", d.suspectedSource());
                obj.addProperty("suspectedStarModule", d.suspectedStarModule() != null ? d.suspectedStarModule() : "");
                JsonArray steps = new JsonArray();
                for (String s : d.fixSteps()) steps.add(s);
                obj.add("fixSteps", steps);
                obj.addProperty("rawExcerpt", d.rawExcerpt());
                obj.addProperty("crashReportPath", d.crashReportPath());
                obj.addProperty("timestampMs", d.timestampMs());
                arr.add(obj);
            }
            try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(arr, writer);
            }
        } catch (Throwable ignored) {
        }
    }

    private static File getHistoryFile() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameDirectory == null) {
            return null;
        }
        return new File(new File(mc.gameDirectory, StarClient.CONFIG_FOLDER), "crash_doctor_history.json");
    }

    private static String str(JsonObject obj, String key, String def) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : def;
    }

    private static String emptyToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
