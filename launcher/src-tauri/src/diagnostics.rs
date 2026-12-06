use std::sync::OnceLock;
use regex::Regex;

use crate::models::{CrashDiagnosis, StartupTiming};

static TIMING_RE: OnceLock<Regex> = OnceLock::new();

fn timing_regex() -> &'static Regex {
    TIMING_RE.get_or_init(|| {
        Regex::new(
            r"Startup Timing Summary\s*\|\s*Pre-Window:\s*([\d.]+)\s*ms\s*\|\s*DataFixer \(bg\):\s*([^|]+)\|\s*Vulkan/Streamline:\s*([^|]+)\|\s*StarClient Init:\s*([\d.]+)\s*ms\s*\|\s*Config Load:\s*([\d.]+)\s*ms\s*\|\s*Total to Title Screen:\s*([\d.]+)\s*ms"
        ).expect("valid startup timing regex")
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
        raw_line: line.to_string(),
    })
}

pub fn analyze_crash_lines(
    instance_id: &str,
    profile_id: &str,
    lines: &[String],
    exit_code: Option<i32>,
) -> Option<CrashDiagnosis> {
    let joined = lines.join("\n");
    let lower = joined.to_ascii_lowercase();

    if joined.contains("cannot be used since it's API doesn't match")
        || (lower.contains("distant horizons") && lower.contains("[opengl]") && lower.contains("[vulkan]"))
    {
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Rendering API Mismatch (Vulkan vs OpenGL)".to_string(),
            explanation: "Minecraft is running with Vulkan while Distant Horizons or another graphics mod attempted to initialize OpenGL (or vice-versa).".to_string(),
            recommendation: "Match Minecraft's Graphics API and Distant Horizons' rendering definition, or update Distant Horizons to a Vulkan-compatible build.".to_string(),
            exit_code,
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
        });
    }

    if lower.contains("incompatible mods found") || lower.contains("modresolutionexception") {
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Fabric Mod Dependency Error".to_string(),
            explanation: "Fabric Loader failed to resolve mod dependencies or detected incompatible mod versions in the mods folder.".to_string(),
            recommendation: "Check the highlighted mod IDs in the Console tab and ensure Fabric API and companion mods match this Minecraft version.".to_string(),
            exit_code,
        });
    }

    if lower.contains("outofmemoryerror") || lower.contains("java heap space") {
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Out of Memory (Heap Exhausted)".to_string(),
            explanation: "Minecraft ran out of allocated Java heap RAM during loading or gameplay.".to_string(),
            recommendation: "Increase the RAM slider in Profile Settings (recommended 4–8 GB depending on mods and shaders).".to_string(),
            exit_code,
        });
    }

    if lower.contains("exception_access_violation") || lower.contains("problematic frame:") {
        return Some(CrashDiagnosis {
            instance_id: instance_id.to_string(),
            profile_id: profile_id.to_string(),
            title: "Native Driver / JNI Crash (Access Violation)".to_string(),
            explanation: "A native graphics driver, Vulkan layer, Streamline/DLSS binary, or GLFW library crashed outside the JVM.".to_string(),
            recommendation: "Check your NVIDIA GPU drivers, verify config/starclient/dlss DLL versions, or temporarily disable the DLSS interposer JVM arg.".to_string(),
            exit_code,
        });
    }

    if let Some(code) = exit_code {
        if code != 0 {
            return Some(CrashDiagnosis {
                instance_id: instance_id.to_string(),
                profile_id: profile_id.to_string(),
                title: format!("Minecraft Exited Unexpectedly (Exit Code {code})"),
                explanation: "The game process terminated with a non-zero exit status.".to_string(),
                recommendation: "Review the latest WARN/ERROR lines above in the Live Console for the exact exception stack trace.".to_string(),
                exit_code,
            });
        }
    }

    None
}
