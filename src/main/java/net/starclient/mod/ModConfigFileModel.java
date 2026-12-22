package net.starclient.mod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.starclient.StarClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses and safely saves {@code .json}, {@code .json5}, {@code .toml}, {@code .properties},
 * and {@code .cfg} mod configuration files in-place while creating automatic {@code .bak} backups.
 */
public final class ModConfigFileModel {
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Pattern SECTION_PATTERN = Pattern.compile("^\\s*\\[+\\s*([^\\]]+?)\\s*\\]+\\s*(?:#.*)?$");
    private static final Pattern KEY_VAL_PATTERN = Pattern.compile("^(\\s*)([A-Za-z0-9_.\"-]+)(\\s*[=:]\\s*)(.*)$");

    public enum ValueType {
        BOOLEAN,
        INTEGER,
        DECIMAL,
        STRING,
        READONLY
    }

    public static final class ConfigEntry {
        public final String section;
        public final String key;
        public final String displayKey;
        public final ValueType type;
        public final List<String> jsonPath;
        public final int lineIndex;
        public final String linePrefix;
        public final String quoteChar;
        public final String trailingComment;
        public String value;
        public String originalValue;

        ConfigEntry(String section, String key, String displayKey, ValueType type,
                    List<String> jsonPath, int lineIndex, String linePrefix,
                    String quoteChar, String trailingComment, String value) {
            this.section = section;
            this.key = key;
            this.displayKey = displayKey;
            this.type = type;
            this.jsonPath = jsonPath;
            this.lineIndex = lineIndex;
            this.linePrefix = linePrefix;
            this.quoteChar = quoteChar;
            this.trailingComment = trailingComment;
            this.value = value;
            this.originalValue = value;
        }

        public boolean isDirty() {
            return type != ValueType.READONLY && !value.equals(originalValue);
        }

        public void resetValue() {
            this.value = this.originalValue;
        }
    }

    private final Path file;
    private final boolean jsonMode;
    private JsonObject jsonRoot;
    private List<String> rawLines = new ArrayList<>();
    private final List<ConfigEntry> entries = new ArrayList<>();
    private String parseError;

    private ModConfigFileModel(Path file, boolean jsonMode) {
        this.file = file;
        this.jsonMode = jsonMode;
    }

    public static ModConfigFileModel load(Path file, Path configRoot) {
        String lower = file.getFileName().toString().toLowerCase(Locale.ROOT);
        boolean isJson = lower.endsWith(".json");
        ModConfigFileModel model = new ModConfigFileModel(file, isJson);
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            if (isJson) {
                model.parseJson(content);
            } else {
                model.parseLines(content, lower.endsWith(".properties"));
            }
        } catch (Exception e) {
            model.parseError = e.getMessage() != null ? e.getMessage() : e.toString();
        }
        return model;
    }

    private void parseJson(String content) {
        JsonElement parsed = JsonParser.parseString(content);
        if (!parsed.isJsonObject()) {
            this.parseError = "Root JSON element is not an object (open externally to edit).";
            return;
        }
        this.jsonRoot = parsed.getAsJsonObject();
        flattenJsonObject("General", List.of(), this.jsonRoot);
    }

    private void flattenJsonObject(String section, List<String> pathPrefix, JsonObject obj) {
        for (String key : obj.keySet()) {
            JsonElement el = obj.get(key);
            List<String> nextPath = new ArrayList<>(pathPrefix.size() + 1);
            nextPath.addAll(pathPrefix);
            nextPath.add(key);
            String currentSection = pathPrefix.isEmpty() ? section : String.join(" › ", pathPrefix);

            if (el == null || el.isJsonNull()) {
                entries.add(new ConfigEntry(currentSection, key, key, ValueType.READONLY,
                        nextPath, -1, "", "", "", "null"));
            } else if (el.isJsonPrimitive()) {
                JsonPrimitive prim = el.getAsJsonPrimitive();
                if (prim.isBoolean()) {
                    entries.add(new ConfigEntry(currentSection, key, key, ValueType.BOOLEAN,
                            nextPath, -1, "", "", "", String.valueOf(prim.getAsBoolean())));
                } else if (prim.isNumber()) {
                    String numStr = prim.getAsNumber().toString();
                    ValueType vt = (numStr.contains(".") || numStr.contains("e") || numStr.contains("E"))
                            ? ValueType.DECIMAL : ValueType.INTEGER;
                    entries.add(new ConfigEntry(currentSection, key, key, vt,
                            nextPath, -1, "", "", "", numStr));
                } else {
                    entries.add(new ConfigEntry(currentSection, key, key, ValueType.STRING,
                            nextPath, -1, "", "", "", prim.getAsString()));
                }
            } else if (el.isJsonObject()) {
                JsonObject child = el.getAsJsonObject();
                if (child.isEmpty()) {
                    entries.add(new ConfigEntry(currentSection, key, key, ValueType.READONLY,
                            nextPath, -1, "", "", "", "{}"));
                } else if (nextPath.size() <= 4) {
                    flattenJsonObject(key, nextPath, child);
                } else {
                    entries.add(new ConfigEntry(currentSection, key, key, ValueType.READONLY,
                            nextPath, -1, "", "", "", "{...}"));
                }
            } else if (el.isJsonArray()) {
                int sz = el.getAsJsonArray().size();
                entries.add(new ConfigEntry(currentSection, key, key, ValueType.READONLY,
                        nextPath, -1, "", "", "", "[Array: " + sz + " item" + (sz == 1 ? "" : "s") + "]"));
            }
        }
    }

    private void parseLines(String content, boolean isProperties) {
        String[] split = content.split("\\r?\\n", -1);
        this.rawLines = new ArrayList<>(List.of(split));
        String currentSection = "General";

        for (int i = 0; i < rawLines.size(); i++) {
            String line = rawLines.get(i);
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith("#") || trimmed.startsWith("//") || trimmed.startsWith(";")) {
                continue;
            }

            if (!isProperties) {
                Matcher sm = SECTION_PATTERN.matcher(line);
                if (sm.matches()) {
                    currentSection = sm.group(1).trim();
                    continue;
                }
            }

            Matcher kvm = KEY_VAL_PATTERN.matcher(line);
            if (!kvm.matches()) {
                continue;
            }

            String indent = kvm.group(1);
            String key = kvm.group(2).trim();
            String sep = kvm.group(3);
            String rawValPart = kvm.group(4);
            String prefix = indent + key + sep;

            String trailingComment = "";
            String valToken = rawValPart.trim();

            String quoteChar = "";
            if (!isProperties && (valToken.startsWith("\"") || valToken.startsWith("'"))) {
                char q = valToken.charAt(0);
                int closeIdx = findClosingQuote(valToken, q);
                if (closeIdx > 0) {
                    quoteChar = String.valueOf(q);
                    String inner = valToken.substring(1, closeIdx);
                    String rest = valToken.substring(closeIdx + 1);
                    int hashIdx = rest.indexOf('#');
                    if (hashIdx >= 0) {
                        trailingComment = rest.substring(0, hashIdx) + rest.substring(hashIdx);
                    }
                    entries.add(new ConfigEntry(currentSection, key, key, ValueType.STRING,
                            List.of(), i, prefix, quoteChar, trailingComment, inner));
                    continue;
                }
            }

            if (!isProperties) {
                int commentIdx = findInlineComment(rawValPart);
                if (commentIdx >= 0) {
                    trailingComment = rawValPart.substring(commentIdx);
                    valToken = rawValPart.substring(0, commentIdx).trim();
                }
            }

            if (valToken.startsWith("[") || valToken.startsWith("{")) {
                entries.add(new ConfigEntry(currentSection, key, key, ValueType.READONLY,
                        List.of(), i, prefix, "", trailingComment, valToken));
                continue;
            }

            ValueType type = classifyValue(valToken);
            if (isProperties && type == ValueType.STRING) {
                entries.add(new ConfigEntry(currentSection, key, key, ValueType.STRING,
                        List.of(), i, prefix, "", "", valToken));
            } else {
                entries.add(new ConfigEntry(currentSection, key, key, type,
                        List.of(), i, prefix, quoteChar, trailingComment, valToken));
            }
        }
    }

    private static int findClosingQuote(String s, char q) {
        boolean escaped = false;
        for (int i = 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\' && q == '"') {
                escaped = true;
                continue;
            }
            if (c == q) {
                return i;
            }
        }
        return -1;
    }

    private static int findInlineComment(String s) {
        boolean inDouble = false;
        boolean inSingle = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' && !inSingle) inDouble = !inDouble;
            else if (c == '\'' && !inDouble) inSingle = !inSingle;
            else if (!inDouble && !inSingle && (c == '#' || (c == '/' && i + 1 < s.length() && s.charAt(i + 1) == '/'))) {
                // Keep a preceding space in trailingComment for clean formatting
                return (i > 0 && s.charAt(i - 1) == ' ') ? i - 1 : i;
            }
        }
        return -1;
    }

    private static ValueType classifyValue(String val) {
        if (val.equalsIgnoreCase("true") || val.equalsIgnoreCase("false")) {
            return ValueType.BOOLEAN;
        }
        if (val.matches("-?\\d+")) {
            return ValueType.INTEGER;
        }
        if (val.matches("-?\\d+\\.\\d+([eE][+-]?\\d+)?")) {
            return ValueType.DECIMAL;
        }
        return ValueType.STRING;
    }

    public Path getFile() {
        return file;
    }

    public List<ConfigEntry> getEntries() {
        return entries;
    }

    public String getParseError() {
        return parseError;
    }

    public boolean isDirty() {
        for (ConfigEntry entry : entries) {
            if (entry.isDirty()) {
                return true;
            }
        }
        return false;
    }

    public void save(Path configDir) throws IOException {
        ensureBackupExists(file, configDir);

        String output;
        if (jsonMode && jsonRoot != null) {
            for (ConfigEntry entry : entries) {
                if (!entry.isDirty()) {
                    continue;
                }
                applyJsonEntry(jsonRoot, entry);
            }
            output = PRETTY_GSON.toJson(jsonRoot) + "\n";
        } else {
            for (ConfigEntry entry : entries) {
                if (!entry.isDirty() || entry.lineIndex < 0 || entry.lineIndex >= rawLines.size()) {
                    continue;
                }
                String formattedVal;
                if (!entry.quoteChar.isEmpty()) {
                    formattedVal = entry.quoteChar + entry.value + entry.quoteChar;
                } else {
                    formattedVal = entry.value;
                }
                rawLines.set(entry.lineIndex, entry.linePrefix + formattedVal + entry.trailingComment);
            }
            output = String.join("\n", rawLines);
        }

        Path tmp = file.resolveSibling(file.getFileName().toString() + ".star.tmp");
        Files.writeString(tmp, output, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }

        for (ConfigEntry entry : entries) {
            entry.originalValue = entry.value;
        }
    }

    private static void applyJsonEntry(JsonObject root, ConfigEntry entry) {
        JsonObject cur = root;
        for (int i = 0; i < entry.jsonPath.size() - 1; i++) {
            JsonElement next = cur.get(entry.jsonPath.get(i));
            if (next != null && next.isJsonObject()) {
                cur = next.getAsJsonObject();
            } else {
                return;
            }
        }
        String leaf = entry.jsonPath.getLast();
        switch (entry.type) {
            case BOOLEAN -> cur.addProperty(leaf, Boolean.parseBoolean(entry.value));
            case INTEGER -> {
                try {
                    cur.addProperty(leaf, Long.parseLong(entry.value.trim()));
                } catch (NumberFormatException ignored) {
                    cur.addProperty(leaf, entry.value);
                }
            }
            case DECIMAL -> {
                try {
                    cur.addProperty(leaf, Double.parseDouble(entry.value.trim()));
                } catch (NumberFormatException ignored) {
                    cur.addProperty(leaf, entry.value);
                }
            }
            case STRING -> cur.addProperty(leaf, entry.value);
            default -> {
            }
        }
    }

    public static Path getBackupPath(Path file, Path configDir) {
        String rawName;
        try {
            Path rel = configDir.toAbsolutePath().normalize().relativize(file.toAbsolutePath().normalize());
            rawName = rel.toString().replace('\\', '_').replace('/', '_');
        } catch (Exception e) {
            rawName = file.getFileName().toString();
        }
        String safe = rawName.replaceAll("[^A-Za-z0-9._-]", "_");
        return configDir.resolve(StarClient.MOD_ID).resolve("mod_config_backups").resolve(safe + ".bak");
    }

    public static boolean hasBackup(Path file, Path configDir) {
        return Files.isRegularFile(getBackupPath(file, configDir));
    }

    private static void ensureBackupExists(Path file, Path configDir) {
        Path bak = getBackupPath(file, configDir);
        if (Files.exists(bak)) {
            return;
        }
        try {
            Files.createDirectories(bak.getParent());
            Files.copy(file, bak, StandardCopyOption.COPY_ATTRIBUTES);
        } catch (IOException e) {
            StarClient.LOGGER.warn("Could not create config backup for '{}': {}", file, e.toString());
        }
    }

    public static boolean restoreBackup(Path file, Path configDir) {
        Path bak = getBackupPath(file, configDir);
        if (!Files.isRegularFile(bak)) {
            return false;
        }
        try {
            Files.copy(bak, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            StarClient.LOGGER.warn("Could not restore config backup for '{}': {}", file, e.toString());
            return false;
        }
    }
}
