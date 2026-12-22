package net.starclient.mod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Discovers editable configuration files inside {@code .minecraft/config/} and matches them
 * to installed Fabric mod IDs.
 */
public final class ModConfigFileScanner {
    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of(
            ".json", ".json5", ".toml", ".properties", ".cfg"
    );
    private static final long MAX_FILE_BYTES = 512L * 1024L;
    private static final int MAX_FILES_PER_MOD = 12;

    private static final Set<String> SKIPPED_TOP_DIRS = Set.of(
            "backups", "worldmap", "mod_config_backups", "logs", "cache", "crash-reports"
    );

    private ModConfigFileScanner() {
    }

    public static Map<String, List<Path>> scan(Path configDir, Collection<String> modIds) {
        Map<String, List<Path>> matched = new HashMap<>();
        if (configDir == null || !Files.isDirectory(configDir) || modIds == null || modIds.isEmpty()) {
            return matched;
        }

        List<Path> directFiles = new ArrayList<>();
        Map<String, List<Path>> subDirFiles = new HashMap<>();

        try (Stream<Path> level1 = Files.list(configDir)) {
            for (Path entry : level1.toList()) {
                String name = entry.getFileName().toString();
                String lower = name.toLowerCase(Locale.ROOT);
                if (Files.isRegularFile(entry)) {
                    if (isSupportedConfigFile(entry, lower)) {
                        directFiles.add(entry);
                    }
                } else if (Files.isDirectory(entry) && !SKIPPED_TOP_DIRS.contains(lower)) {
                    List<Path> inside = new ArrayList<>();
                    try (Stream<Path> level2 = Files.list(entry)) {
                        for (Path child : level2.toList()) {
                            String childName = child.getFileName().toString().toLowerCase(Locale.ROOT);
                            if (Files.isDirectory(child) && SKIPPED_TOP_DIRS.contains(childName)) {
                                continue;
                            }
                            if (Files.isRegularFile(child) && isSupportedConfigFile(child, childName)) {
                                inside.add(child);
                            }
                        }
                    } catch (IOException ignored) {
                    }
                    if (!inside.isEmpty()) {
                        inside.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)));
                        subDirFiles.put(lower, inside);
                    }
                }
            }
        } catch (IOException ignored) {
        }

        directFiles.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)));

        for (String modId : modIds) {
            if (modId == null || modId.isBlank()) {
                continue;
            }
            Set<String> variants = buildVariants(modId);
            LinkedHashSet<Path> files = new LinkedHashSet<>();

            // Direct files in config/
            for (Path file : directFiles) {
                if (files.size() >= MAX_FILES_PER_MOD) {
                    break;
                }
                String baseName = stripExtension(file.getFileName().toString().toLowerCase(Locale.ROOT));
                if (matchesVariant(baseName, variants)) {
                    files.add(file);
                }
            }

            // Subdirectories config/<modId>/
            for (Map.Entry<String, List<Path>> dirEntry : subDirFiles.entrySet()) {
                if (files.size() >= MAX_FILES_PER_MOD) {
                    break;
                }
                String dirName = dirEntry.getKey();
                if (variants.contains(dirName)) {
                    for (Path child : dirEntry.getValue()) {
                        if (files.size() >= MAX_FILES_PER_MOD) {
                            break;
                        }
                        files.add(child);
                    }
                }
            }

            if (!files.isEmpty()) {
                matched.put(modId, List.copyOf(files));
            }
        }

        return matched;
    }

    private static boolean isSupportedConfigFile(Path path, String lowerName) {
        boolean extOk = false;
        for (String ext : SUPPORTED_EXTENSIONS) {
            if (lowerName.endsWith(ext)) {
                extOk = true;
                break;
            }
        }
        if (!extOk || lowerName.endsWith(".bak")) {
            return false;
        }
        try {
            return Files.size(path) <= MAX_FILE_BYTES;
        } catch (IOException e) {
            return false;
        }
    }

    private static Set<String> buildVariants(String modId) {
        String lower = modId.toLowerCase(Locale.ROOT);
        LinkedHashSet<String> out = new LinkedHashSet<>();
        out.add(lower);
        out.add(lower.replace('-', '_'));
        String stripped = lower.replace("-", "").replace("_", "");
        if (stripped.length() >= 3) {
            out.add(stripped);
        }
        // Star Client Lite shares config/starclient/
        if (lower.equals("starclient_lite")) {
            out.add("starclient");
        }
        return out;
    }

    private static boolean matchesVariant(String baseName, Set<String> variants) {
        for (String v : variants) {
            if (baseName.equals(v)) {
                return true;
            }
            if (v.length() >= 3) {
                if (baseName.startsWith(v + "-")
                        || baseName.startsWith(v + "_")
                        || baseName.startsWith(v + ".")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }
}
