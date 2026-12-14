use std::fs;
use std::path::Path;
use std::sync::OnceLock;
use std::time::{Duration, SystemTime};
use regex::Regex;

use crate::models::{CrashDiagnosis, StartupTiming};

static TIMING_RE: OnceLock<Regex> = OnceLock::new();
static MIXIN_MOD_RE: OnceLock<Regex> = OnceLock::new();
static MIXIN_CFG_RE: OnceLock<Regex> = OnceLock::new();
static LINKAGE_SYM_RE: OnceLock<Regex> = OnceLock::new();

fn timing_regex() -> &'static Regex {
    TIMING_RE.get_or_init(|| {
        Regex::new(
            r"Startup Timing Summary\s*\|\s*Pre-Window:\s*([\d.]+)\s*ms\s*\|\s*DataFixer \(bg\):\s*([^|]+)\|\s*Vulkan/Streamline:\s*([^|]+)\|\s*StarClient Init:\s*([\d.]+)\s*ms\s*\|\s*Config Load:\s*([\d.]+)\s*ms\s*\|\s*Total to Title Screen:\s*([\d.]+)\s*ms"
        ).expect("valid startup timing regex")
    })
}

fn mixin_mod_regex() -> &'static Regex {
    MIXIN_MOD_RE.get_or_init(|| Regex::new(r"(?i)from mod ([a-z0-9_\-]+)").expect("valid regex"))
}

fn mixin_cfg_regex() -> &'static Regex {
    MIXIN_CFG_RE.get_or_init(|| Regex::new(r"([a-zA-Z0-9_.\-]+\.mixins\.json)").expect("valid regex"))
}

fn linkage_sym_regex() -> &'static Regex {
    LINKAGE_SYM_RE.get_or_init(|| {
        Regex::new(r"(?:NoSuchMethodError|NoClassDefFoundError|ClassNotFoundException)[:\s']+([a-zA-Z0-9_.$\\/]+)")
            .expect("valid regex")
    })
}

fn extract_first_ms(text: &str) -> Option<f64> {
    for token in text.split_whitespace() {
        if let Ok(val) = token.parse::<f64>() {
            return Some(val);
        }
    }
    None
}

pub fn parse_startup_timing(instance_id: &str, profile_id: &str, line: &str) -> Option<StartupTiming> {
    if !line.contains("Startup Timing Summary |") {
        return None;
    }
    let caps = timing_regex().captures(line)?;
    let pre_window_ms = caps.get(1)?.as_str().parse::<f64>().ok()?;
    let dfu_text = caps.get(2)?.as_str().trim().to_string();
    let streamline_text = caps.get(3)?.as_str().trim().to_string();
    let starclient_init_ms = caps.get(4)?.as_str().parse::<f64>().ok()?;
    let config_load_ms = caps.get(5)?.as_str().parse::<f64>().ok()?;
    let total_ms = caps.get(6)?.as_str().parse::<f64>().ok()?;

    let mut resource_reload_ms: Option<f64> = None;
    let mut sound_init_text: Option<String> = None;
    let mut sound_init_ms: Option<f64> = None;
    let mut aot_mode: Option<String> = None;

    for segment in line.split('|') {
        let trimmed = segment.trim();
        if let Some(rest) = trimmed.strip_prefix("Resource Reload:") {
            resource_reload_ms = extract_first_ms(rest.trim());
        } else if let Some(rest) = trimmed.strip_prefix("SoundEngine:") {
            let val = rest.trim().to_string();
            sound_init_ms = extract_first_ms(&val);
            sound_init_text = Some(val);
        } else if let Some(rest) = trimmed.strip_prefix("AOT:") {
            aot_mode = Some(rest.trim().to_string());
        }
    }

    Some(StartupTiming {
        instance_id: instance_id.to_string(),
        profile_id: profile_id.to_string(),
        pre_window_ms,
        datafixer_ms: extract_first_ms(&dfu_text),
        datafixer_text: dfu_text,
        streamline_ms: extract_first_ms(&streamline_text),
        streamline_text,
        starclient_init_ms,
        config_load_ms,
        total_ms,
        resource_reload_ms,
        sound_init_text,
        sound_init_ms,
        aot_mode,
        raw_line: line.to_string(),
    })
}

fn read_recent_crash_report(profile_dir: &Path) -> Option<(String, String)> {
    let dir = profile_dir.join("crash-reports");
    let entries = fs::read_dir(dir).ok()?;
    let now = SystemTime::now();
    let mut best: Option<(SystemTime, std::path::PathBuf)> = None;
    for entry in entries.flatten() {
        let p = entry.path();
        if !p.is_file() {
            continue;
        }
        let name = entry.file_name().to_string_lossy().to_ascii_lowercase();
        if !name.ends_with(".txt") {
            continue;
        }
        let Ok(meta) = entry.metadata() else { continue };
        let Ok(modified) = meta.modified() else { continue };
        if let Ok(age) = now.duration_since(modified) {
            if age > Duration::from_secs(120) {
                continue;
            }
        }
        if best.as_ref().map(|(t, _)| modified > *t).unwrap_or(true) {
            best = Some((modified, p));
        }
    }
    let (_, path) = best?;
    let content = fs::read_to_string(&path).ok()?;
    let preview: String = content.lines().take(65).collect::<Vec<_>>().join("\n");
    Some((path.to_string_lossy().to_string(), preview))
}

fn find_matching_mod_jar(profile_dir: Option<&Path>, hint: Option<&str>) -> Option<String> {
    let dir = profile_dir?;
    let hint = hint?.trim().to_ascii_lowercase();
    if hint.is_empty() || hint == "minecraft" || hint == "fabricloader" {
        return None;
    }
    let mods_dir = dir.join("mods");
    let entries = fs::read_dir(mods_dir).ok()?;
    let mut candidates = Vec::new();
    for entry in entries.flatten() {
        let p = entry.path();
        if !p.is_file() {
            continue;
        }
        let name = entry.file_name().to_string_lossy().to_string();
        let lower = name.to_ascii_lowercase();
        if !lower.ends_with(".jar") {
            continue;
        }
        if lower.contains(&hint) || (hint == "midnightlib" && (lower.contains("cullleaves") || lower.contains("visiblebarriers"))) {
            candidates.push(name);
        }
    }
    candidates.sort();
    candidates.into_iter().next()
}

fn build_raw_excerpt(lines: &[String], crash_preview: Option<&str>) -> String {
    let mut picked: Vec<String> = lines
        .iter()
        .filter(|l| {
            let low = l.to_ascii_lowercase();
            l.contains("/ERROR]")
                || l.contains("/FATAL]")
                || low.contains("exception")
                || low.contains("error:")
                || l.trim_start().starts_with("at ")
                || l.trim_start().starts_with("Caused by:")
        })
        .take(24)
        .cloned()
        .collect();
    if picked.is_empty() {
        let start = lines.len().saturating_sub(20);
        picked = lines[start..].to_vec();
    }
    if let Some(preview) = crash_preview {
        picked.push("--- Crash Report ---".to_string());
        for line in preview.lines().take(20) {
            picked.push(line.to_string());
        }
    }
    picked.join("\n")
}

fn extract_suspected_mod(text: &str) -> Option<String> {
    if let Some(caps) = mixin_mod_regex().captures(text) {
        if let Some(m) = caps.get(1) {
            return Some(m.as_str().to_string());
        }
    }
    if let Some(caps) = mixin_cfg_regex().captures(text) {
        if let Some(m) = caps.get(1) {
            let clean = m
                .as_str()
                .trim_end_matches(".mixins.json")
                .trim_start_matches("mixins.");
            if !clean.is_empty() {
                return Some(clean.to_string());
            }
        }
    }
    let low = text.to_ascii_lowercase();
    if low.contains("eu/midnightdust") || low.contains("eu.midnightdust") {
        return Some("midnightlib".to_string());
    }
    if low.contains("seibel/distanthorizons") || low.contains("distanthorizons") {
        return Some("distanthorizons".to_string());
    }
    None
}

pub fn analyze_crash_lines(
    instance_id: &str,
    profile_id: &str,
    lines: &[String],
    exit_code: Option<i32>,
) -> Option<CrashDiagnosis> {
    analyze_crash_with_profile(instance_id, profile_id, lines, exit_code, None, 8192)
}

pub fn analyze_crash_with_profile(
    instance_id: &str,
    profile_id: &str,
    lines: &[String],
    exit_code: Option<i32>,
    profile_dir: Option<&Path>,
    system_ram_mb: u32,
) -> Option<CrashDiagnosis> {
    if exit_code == Some(0) {
        return None;
    }

    let crash_info = profile_dir.and_then(read_recent_crash_report);
    let crash_path = crash_info.as_ref().map(|(p, _)| p.clone()).or_else(|| {
        profile_dir.and_then(|d| {
            let log = d.join("logs").join("latest.log");
            if log.is_file() {
                Some(log.to_string_lossy().to_string())
            } else {
                None
            }
        })
    });
    let crash_preview = crash_info.as_ref().map(|(_, s)| s.as_str());

    let filtered_lines: Vec<&String> = lines
        .iter()
        .filter(|l| {
            let trimmed = l.trim_start();
            !trimmed.starts_with("[Launcher]") && !trimmed.starts_with("Picked up JAVA_TOOL_OPTIONS:")
        })
        .collect();

    let mut joined = filtered_lines
        .iter()
        .map(|s| s.as_str())
        .collect::<Vec<_>>()
        .join("\n");
    if let Some(preview) = crash_preview {
        joined.push('\n');
        joined.push_str(preview);
    }
    let lower = joined.to_ascii_lowercase();
    let excerpt = build_raw_excerpt(lines, crash_preview);

    if joined.contains("cannot be used since it's API doesn't match")
        || (lower.contains("distant horizons") && lower.contains("[opengl]") && lower.contains("[vulkan]"))
    {
        let jar = find_matching_mod_jar(profile_dir, Some("distanthorizons"));
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Rendering API Mismatch (Vulkan vs OpenGL)".to_string(),
            explanation: "Minecraft is running with Vulkan while Distant Horizons or another graphics mod attempted to initialize OpenGL (or vice-versa).".to_string(),
            recommendation: "Match Minecraft's Graphics API and Distant Horizons' rendering definition, or disable Distant Horizons on Vulkan builds.".to_string(),
            exit_code,
            severity: "CRITICAL".to_string(),
            suspected_mod: Some("Distant Horizons".to_string()),
            suspected_jar: jar,
            fix_steps: vec![
                "Disable Distant Horizons if it lacks native Vulkan support for this MC version.".to_string(),
                "Or switch to a Vulkan-compatible build of the rendering mod.".to_string(),
            ],
            suggested_ram_mb: None,
            crash_report_path: crash_path,
            raw_excerpt: excerpt,
        });
    }

    if lower.contains("mixinapplyerror")
        || lower.contains("invalidinjectionexception")
        || lower.contains("mixintransformererror")
    {
        let culprit = extract_suspected_mod(&joined);
        let jar = find_matching_mod_jar(profile_dir, culprit.as_deref());
        let title = match &culprit {
            Some(c) => format!("Conflicting Mixin ({c})"),
            None => "Conflicting Mixin Injection".to_string(),
        };
        let mut steps = Vec::new();
        if let Some(ref c) = culprit {
            steps.push(format!("Update or temporarily disable '{c}' — its Mixin patch failed against this Minecraft/mod combination."));
        }
        steps.push("Verify every mod in mods/ matches the profile's Minecraft version.".to_string());
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title,
            explanation: "A SpongePowered Mixin failed to inject into a target class, usually due to a mod version mismatch or conflicting mod hook.".to_string(),
            recommendation: steps.first().cloned().unwrap_or_default(),
            exit_code,
            severity: "CRITICAL".to_string(),
            suspected_mod: culprit,
            suspected_jar: jar,
            fix_steps: steps,
            suggested_ram_mb: None,
            crash_report_path: crash_path,
            raw_excerpt: excerpt,
        });
    }

    if lower.contains("nosuchmethoderror")
        || lower.contains("noclassdeffounderror")
        || lower.contains("incompatibleclasschangeerror")
    {
        let symbol = linkage_sym_regex()
            .captures(&joined)
            .and_then(|c| c.get(1).map(|m| m.as_str().to_string()));
        let culprit = extract_suspected_mod(&joined);
        let jar = find_matching_mod_jar(profile_dir, culprit.as_deref());
        let title = match &culprit {
            Some(c) => format!("Mod Version Mismatch ({c})"),
            None => "Outdated Mod API / Linkage Error".to_string(),
        };
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title,
            explanation: format!(
                "A loaded mod referenced a class or method signature that does not exist in this Minecraft version{}.",
                symbol.as_deref().map(|s| format!(" ({s})")).unwrap_or_default()
            ),
            recommendation: "Disable or update the suspected mod to a build compiled specifically for this Minecraft release.".to_string(),
            exit_code,
            severity: "CRITICAL".to_string(),
            suspected_mod: culprit,
            suspected_jar: jar,
            fix_steps: vec![
                "Check for any mods labeled for an older minor version (e.g. 26.3 mod on 26.4).".to_string(),
                "Disable the suspected JAR below or update it in Mods & Packs.".to_string(),
            ],
            suggested_ram_mb: None,
            crash_report_path: crash_path,
            raw_excerpt: excerpt,
        });
    }

    if lower.contains("classnotfoundexception") && lower.contains("could not find or load main class") {
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Malformed JVM Argument (Main Class Split)".to_string(),
            explanation: "An unquoted JVM argument containing spaces (often a file path) split the command line before the Minecraft/Fabric main class.".to_string(),
            recommendation: "Inspect your Custom JVM Args in Profile Settings and wrap any path with spaces in quotes or use relative config\\ paths.".to_string(),
            exit_code,
            severity: "HIGH".to_string(),
            suspected_mod: None,
            suspected_jar: None,
            fix_steps: vec![
                "Open Profiles -> Edit Profile -> Custom JVM Arguments.".to_string(),
                "Wrap any path containing spaces in double quotes or use config\\starclient\\dlss\\...".to_string(),
            ],
            suggested_ram_mb: None,
            crash_report_path: crash_path,
            raw_excerpt: excerpt,
        });
    }

    if lower.contains("unsupportedclassversionerror") {
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Incompatible Java Version".to_string(),
            explanation: "One or more mods or Minecraft itself requires a newer JDK major version than the runtime currently selected.".to_string(),
            recommendation: "Switch the profile's Java Runtime to Auto or install Adoptium JDK 25 in Launcher Settings.".to_string(),
            exit_code,
            severity: "CRITICAL".to_string(),
            suspected_mod: Some("Java Runtime".to_string()),
            suspected_jar: None,
            fix_steps: vec![
                "Open Settings -> Java Runtimes and install JDK 25.".to_string(),
                "Set the profile's Java Runtime dropdown back to Auto.".to_string(),
            ],
            suggested_ram_mb: None,
            crash_report_path: crash_path,
            raw_excerpt: excerpt,
        });
    }

    if lower.contains("incompatible mods found") || lower.contains("modresolutionexception") {
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Fabric Mod Dependency Error".to_string(),
            explanation: "Fabric Loader failed to resolve mod dependencies or detected incompatible mod versions in the mods folder.".to_string(),
            recommendation: "Check the highlighted mod IDs below and ensure Fabric API and companion mods match this Minecraft version.".to_string(),
            exit_code,
            severity: "CRITICAL".to_string(),
            suspected_mod: Some("Fabric Dependency Resolver".to_string()),
            suspected_jar: None,
            fix_steps: vec![
                "Review the exact missing/incompatible mod version in the Raw Excerpt below.".to_string(),
                "Update Fabric API or remove the mismatched mod in Mods & Packs.".to_string(),
            ],
            suggested_ram_mb: None,
            crash_report_path: crash_path,
            raw_excerpt: excerpt,
        });
    }

    if lower.contains("outofmemoryerror") || lower.contains("java heap space") || lower.contains("gc overhead limit exceeded") {
        let suggested = if system_ram_mb >= 16384 {
            6144
        } else {
            4096
        };
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: format!("Out of RAM — Allocate {} GB", suggested / 1024),
            explanation: "Minecraft ran out of allocated Java heap RAM during loading or gameplay.".to_string(),
            recommendation: format!("Increase profile RAM allocation to {} MB ({} GB) using the helper below.", suggested, suggested / 1024),
            exit_code,
            severity: "CRITICAL".to_string(),
            suspected_mod: Some("JVM Heap Memory".to_string()),
            suspected_jar: None,
            fix_steps: vec![
                format!("Click 'Increase RAM to {} GB' below.", suggested / 1024),
                "If using HD shaders/resource packs, keep Render Distance <= 16 chunks.".to_string(),
            ],
            suggested_ram_mb: Some(suggested),
            crash_report_path: crash_path,
            raw_excerpt: excerpt,
        });
    }

    if lower.contains("exception_access_violation")
        || lower.contains("problematic frame:")
        || lower.contains("slinit failed")
        || lower.contains("slinit threw")
        || (lower.contains("sl.interposer")
            && (lower.contains("error")
                || lower.contains("fatal")
                || lower.contains("crash")
                || lower.contains("exception")))
    {
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Native Driver / DLSS DLL Crash".to_string(),
            explanation: "A native graphics driver, Vulkan layer, Streamline/DLSS binary, or GLFW library crashed outside the JVM.".to_string(),
            recommendation: "Re-sync matching Streamline DLLs in Profile Settings, disable the DLSS interposer JVM arg, or update your GPU drivers.".to_string(),
            exit_code,
            severity: "HIGH".to_string(),
            suspected_mod: Some("Streamline / GPU Driver".to_string()),
            suspected_jar: None,
            fix_steps: vec![
                "Edit Profile -> DLSS Setup: verify sl.interposer.dll matches your sl.dlss*.dll version (Streamline v2.14).".to_string(),
                "Try toggling off 'Enable Streamline Interposer JVM Arg' temporarily to isolate the crash.".to_string(),
                "Update NVIDIA / GPU drivers if the problematic frame points to nvoglv64 / vulkan-1.".to_string(),
            ],
            suggested_ram_mb: None,
            crash_report_path: crash_path,
            raw_excerpt: excerpt,
        });
    }

    if let Some(code) = exit_code {
        if code != 0 {
            return Some(CrashDiagnosis {
                instance_id: instance_id.to_string(),
                profile_id: profile_id.to_string(),
                title: format!("Minecraft Exited Unexpectedly (Exit Code {code})"),
                explanation: "The game process terminated with a non-zero exit status.".to_string(),
                recommendation: "Inspect the excerpt below or open the full crash log for details.".to_string(),
                exit_code,
                severity: "HIGH".to_string(),
                suspected_mod: None,
                suspected_jar: None,
                fix_steps: vec![
                    "Open the Crash Log / Console tab to inspect the final lines before shutdown.".to_string(),
                    "If the crash started after adding a mod, disable the newest mod in Mods & Packs.".to_string(),
                ],
                suggested_ram_mb: None,
                crash_report_path: crash_path,
                raw_excerpt: excerpt,
            });
        }
    }

    None
}
