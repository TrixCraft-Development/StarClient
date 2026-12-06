use std::fs;
use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

use crate::models::{DevJarInfo, LauncherData, LauncherSettings};

pub const STARCLIENT_COMPAT_MC: &str = "26.2";

pub fn get_data_dir() -> Result<PathBuf, String> {
    let base = dirs::config_dir()
        .or_else(dirs::data_dir)
        .ok_or_else(|| "Could not resolve AppData directory".to_string())?;
    let dir = base.join("StarClientLauncher");
    ensure_base_layout(&dir)?;
    Ok(dir)
}

pub fn ensure_base_layout(base: &Path) -> Result<(), String> {
    for sub in ["instances", "assets", "libraries", "versions", "java", "cache"] {
        fs::create_dir_all(base.join(sub))
            .map_err(|e| format!("Failed creating launcher directory {sub}: {e}"))?;
    }
    Ok(())
}

pub fn get_instance_dir(base: &Path, profile_id: &str) -> PathBuf {
    base.join("instances").join(profile_id)
}

pub fn is_starclient_compatible(mc_version: &str) -> bool {
    mc_version.trim() == STARCLIENT_COMPAT_MC
}

pub fn sanitize_id_slug(name: &str) -> String {
    let mut out = String::with_capacity(name.len());
    let mut prev_dash = false;
    for ch in name.chars() {
        let lower = ch.to_ascii_lowercase();
        if lower.is_ascii_alphanumeric() {
            out.push(lower);
            prev_dash = false;
        } else if !prev_dash && !out.is_empty() {
            out.push('-');
            prev_dash = true;
        }
    }
    while out.ends_with('-') {
        out.pop();
    }
    if out.is_empty() {
        "profile".to_string()
    } else {
        out
    }
}

pub fn unique_profile_id(existing_ids: &[String], name: &str) -> String {
    let base = sanitize_id_slug(name);
    if !existing_ids.iter().any(|id| id == &base) {
        return base;
    }
    let mut n = 2usize;
    loop {
        let candidate = format!("{base}-{n}");
        if !existing_ids.iter().any(|id| id == &candidate) {
            return candidate;
        }
        n += 1;
    }
}

pub fn load_launcher_data(base: &Path) -> Result<LauncherData, String> {
    let path = base.join("launcher.json");
    if !path.is_file() {
        let data = LauncherData::default();
        save_launcher_data(base, &data)?;
        return Ok(data);
    }
    let raw = fs::read_to_string(&path)
        .map_err(|e| format!("Failed reading launcher.json: {e}"))?;
    let data: LauncherData = serde_json::from_str(&raw)
        .map_err(|e| format!("Failed parsing launcher.json: {e}"))?;
    Ok(data)
}

pub fn save_launcher_data(base: &Path, data: &LauncherData) -> Result<(), String> {
    fs::create_dir_all(base).map_err(|e| format!("Failed creating data dir: {e}"))?;
    let final_path = base.join("launcher.json");
    let tmp_path = base.join("launcher.json.tmp");
    let json = serde_json::to_string_pretty(data)
        .map_err(|e| format!("Failed serializing launcher.json: {e}"))?;
    fs::write(&tmp_path, json)
        .map_err(|e| format!("Failed writing launcher.json.tmp: {e}"))?;
    if final_path.exists() {
        let _ = fs::remove_file(&final_path);
    }
    fs::rename(&tmp_path, &final_path)
        .map_err(|e| format!("Failed replacing launcher.json: {e}"))?;
    Ok(())
}

pub fn detect_dev_build_libs_dir(settings: &LauncherSettings) -> Option<PathBuf> {
    if let Some(custom) = &settings.dev_build_libs_dir {
        let trimmed = custom.trim();
        if !trimmed.is_empty() {
            let p = PathBuf::from(trimmed);
            if p.is_dir() {
                return Some(p);
            }
        }
    }

    let mut candidates: Vec<PathBuf> = Vec::new();
    if let Ok(cwd) = std::env::current_dir() {
        for ancestor in cwd.ancestors().take(5) {
            candidates.push(ancestor.join("build").join("libs"));
        }
    }
    if let Ok(exe) = std::env::current_exe() {
        for ancestor in exe.ancestors().take(6) {
            candidates.push(ancestor.join("build").join("libs"));
        }
    }
    candidates.push(PathBuf::from(r"c:\Users\Administrator\Desktop\Coding\MC_Client\build\libs"));

    candidates.into_iter().find(|p| p.is_dir())
}

pub fn find_latest_dev_starclient_jar(settings: &LauncherSettings) -> Option<DevJarInfo> {
    let dir = detect_dev_build_libs_dir(settings)?;
    let entries = fs::read_dir(&dir).ok()?;
    let mut best: Option<(u64, PathBuf, String, u64)> = None;

    for entry in entries.flatten() {
        let path = entry.path();
        if !path.is_file() {
            continue;
        }
        let name = path.file_name()?.to_string_lossy().to_string();
        let lower = name.to_ascii_lowercase();
        if !lower.starts_with("starclient-")
            || !lower.ends_with(".jar")
            || lower.contains("-dev")
            || lower.contains("sources")
        {
            continue;
        }
        let meta = entry.metadata().ok()?;
        let modified_ms = meta
            .modified()
            .ok()
            .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
            .map(|d| d.as_millis() as u64)
            .unwrap_or(0);
        let size = meta.len();
        if size == 0 {
            continue;
        }
        if best.as_ref().map(|b| modified_ms > b.0).unwrap_or(true) {
            best = Some((modified_ms, path, name, size));
        }
    }

    best.map(|(modified_ms, path, file_name, size_bytes)| DevJarInfo {
        path: path.to_string_lossy().to_string(),
        file_name,
        size_bytes,
        modified_ms,
    })
}
