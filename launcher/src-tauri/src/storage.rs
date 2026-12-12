use std::fs;
use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

use crate::models::{DevJarInfo, LauncherData, LauncherSettings, StarClientEdition};

pub const STARCLIENT_COMPAT_MC: &str = "26.2";

fn parse_mc_major_minor(mc_version: &str) -> Option<(u32, u32)> {
    let base = mc_version.trim().split(&['-', '+', ' '][..]).next()?;
    let mut parts = base.split('.');
    let major: u32 = parts.next()?.parse().ok()?;
    let minor: u32 = parts.next()?.parse().ok()?;
    Some((major, minor))
}

fn mc_minor_series(mc_version: &str) -> Option<String> {
    let (major, minor) = parse_mc_major_minor(mc_version)?;
    Some(format!("{major}.{minor}"))
}

fn parse_jar_mc_target(file_name: &str) -> Option<String> {
    let stem = file_name
        .strip_suffix(".jar")
        .or_else(|| file_name.strip_suffix(".JAR"))?;
    let lower = stem.to_ascii_lowercase();
    let idx = lower.rfind("+mc")?;
    let target = &stem[idx + 3..];
    if target.is_empty() {
        None
    } else {
        Some(target.to_string())
    }
}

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
    matches!(
        parse_mc_major_minor(mc_version),
        Some((major, minor)) if major > 26 || (major == 26 && minor >= 2)
    )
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

fn collect_version_build_dirs(repo_root: &Path, dirs: &mut Vec<PathBuf>) {
    let root_libs = repo_root.join("build").join("libs");
    if root_libs.is_dir() && !dirs.contains(&root_libs) {
        dirs.push(root_libs);
    }
    let versions_dir = repo_root.join("versions");
    if let Ok(entries) = fs::read_dir(&versions_dir) {
        for entry in entries.flatten() {
            let ver_libs = entry.path().join("build").join("libs");
            if ver_libs.is_dir() && !dirs.contains(&ver_libs) {
                dirs.push(ver_libs);
            }
        }
    }
}

pub fn detect_repo_build_dirs(settings: &LauncherSettings) -> Vec<PathBuf> {
    let mut dirs: Vec<PathBuf> = Vec::new();
    if let Some(custom) = &settings.dev_build_libs_dir {
        let trimmed = custom.trim();
        if !trimmed.is_empty() {
            let p = PathBuf::from(trimmed);
            if p.is_dir() {
                dirs.push(p.clone());
                if let Some(repo_root) = p.parent().and_then(|b| b.parent()) {
                    collect_version_build_dirs(repo_root, &mut dirs);
                }
            }
        }
    }

    if let Ok(cwd) = std::env::current_dir() {
        for ancestor in cwd.ancestors().take(5) {
            collect_version_build_dirs(ancestor, &mut dirs);
        }
    }
    if let Ok(exe) = std::env::current_exe() {
        for ancestor in exe.ancestors().take(6) {
            collect_version_build_dirs(ancestor, &mut dirs);
        }
    }
    collect_version_build_dirs(
        Path::new(r"c:\Users\Administrator\Desktop\Coding\MC_Client"),
        &mut dirs,
    );

    dirs
}

pub fn detect_dev_build_libs_dir(settings: &LauncherSettings) -> Option<PathBuf> {
    detect_repo_build_dirs(settings).into_iter().next()
}

pub fn find_all_dev_starclient_jars(settings: &LauncherSettings) -> Vec<DevJarInfo> {
    let mut jars: Vec<DevJarInfo> = Vec::new();
    let mut seen_paths: Vec<PathBuf> = Vec::new();

    for dir in detect_repo_build_dirs(settings) {
        let Ok(entries) = fs::read_dir(&dir) else {
            continue;
        };
        for entry in entries.flatten() {
            let path = entry.path();
            if !path.is_file() || seen_paths.contains(&path) {
                continue;
            }
            let Some(name) = path.file_name().map(|n| n.to_string_lossy().to_string()) else {
                continue;
            };
            let lower = name.to_ascii_lowercase();
            if !lower.starts_with("starclient-")
                || !lower.ends_with(".jar")
                || lower.contains("-dev")
                || lower.contains("sources")
            {
                continue;
            }
            let Ok(meta) = entry.metadata() else {
                continue;
            };
            let size_bytes = meta.len();
            if size_bytes == 0 {
                continue;
            }
            let modified_ms = meta
                .modified()
                .ok()
                .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                .map(|d| d.as_millis() as u64)
                .unwrap_or(0);

            seen_paths.push(path.clone());
            jars.push(DevJarInfo {
                path: path.to_string_lossy().to_string(),
                file_name: name,
                size_bytes,
                modified_ms,
            });
        }
    }

    jars.sort_by(|a, b| {
        b.modified_ms.cmp(&a.modified_ms).then_with(|| {
            let a_tagged = parse_jar_mc_target(&a.file_name).is_some();
            let b_tagged = parse_jar_mc_target(&b.file_name).is_some();
            b_tagged.cmp(&a_tagged)
        })
    });

    jars
}

fn jar_matches_edition(file_name: &str, edition: StarClientEdition) -> bool {
    let lower = file_name.to_ascii_lowercase();
    match edition {
        StarClientEdition::Lite => {
            lower.starts_with("starclient-lite-") || lower.starts_with("starclient-legit-")
        }
        StarClientEdition::Full => {
            lower.starts_with("starclient-full-")
                || (!lower.starts_with("starclient-lite-") && !lower.starts_with("starclient-legit-"))
        }
    }
}

pub fn find_dev_starclient_jar_for_mc(
    settings: &LauncherSettings,
    mc_version: &str,
    edition: Option<StarClientEdition>,
) -> Option<DevJarInfo> {
    let mc_trimmed = mc_version.trim();
    let all_jars = find_all_dev_starclient_jars(settings);
    let jars: Vec<DevJarInfo> = match edition {
        Some(ed) => {
            let mut filtered: Vec<DevJarInfo> = all_jars
                .iter()
                .filter(|j| jar_matches_edition(&j.file_name, ed))
                .cloned()
                .collect();
            if ed == StarClientEdition::Full {
                filtered.sort_by_key(|j| {
                    if j.file_name.to_ascii_lowercase().starts_with("starclient-full-") {
                        0
                    } else {
                        1
                    }
                });
            }
            filtered
        }
        None => all_jars,
    };

    if let Some(exact) = jars
        .iter()
        .find(|j| parse_jar_mc_target(&j.file_name).as_deref() == Some(mc_trimmed))
    {
        return Some(exact.clone());
    }

    if let Some(target_series) = mc_minor_series(mc_trimmed) {
        if let Some(series_match) = jars.iter().find(|j| {
            parse_jar_mc_target(&j.file_name)
                .and_then(|t| mc_minor_series(&t))
                .as_deref()
                == Some(target_series.as_str())
        }) {
            return Some(series_match.clone());
        }

        if target_series == "26.2" {
            if let Some(legacy) = jars
                .iter()
                .find(|j| parse_jar_mc_target(&j.file_name).is_none())
            {
                return Some(legacy.clone());
            }
        }
    }

    None
}

pub fn find_latest_dev_starclient_jar(settings: &LauncherSettings) -> Option<DevJarInfo> {
    find_all_dev_starclient_jars(settings).into_iter().next()
}
