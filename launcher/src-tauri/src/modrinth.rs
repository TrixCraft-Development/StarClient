use std::fs;
use std::path::Path;

use serde_json::Value;

use crate::dlss::modrinth_profiles_root;
use crate::models::{GcPreset, ModrinthCandidate, Profile};
use crate::storage::{is_starclient_compatible, unique_profile_id};

fn count_entries(dir: &Path, jar_only: bool) -> usize {
    let Ok(entries) = fs::read_dir(dir) else {
        return 0;
    };
    entries
        .flatten()
        .filter(|e| {
            let p = e.path();
            if jar_only {
                p.is_file()
                    && p.extension()
                        .and_then(|s| s.to_str())
                        .map(|ext| ext.eq_ignore_ascii_case("jar"))
                        .unwrap_or(false)
            } else {
                !e.file_name().to_string_lossy().starts_with('.')
            }
        })
        .count()
}

pub fn scan_modrinth_profiles() -> Vec<ModrinthCandidate> {
    let Some(root) = modrinth_profiles_root() else {
        return Vec::new();
    };
    let Ok(entries) = fs::read_dir(&root) else {
        return Vec::new();
    };

    let mut out = Vec::new();
    for entry in entries.flatten() {
        let path = entry.path();
        if !path.is_dir() {
            continue;
        }
        let folder_name = entry.file_name().to_string_lossy().to_string();
        let mut name = folder_name.clone();
        let mut mc_version = String::new();
        let mut fabric_version = String::new();

        let profile_json = path.join("profile.json");
        if profile_json.is_file() {
            if let Ok(raw) = fs::read_to_string(&profile_json) {
                if let Ok(val) = serde_json::from_str::<Value>(&raw) {
                    if let Some(n) = val.get("name").and_then(|v| v.as_str()) {
                        if !n.trim().is_empty() {
                            name = n.trim().to_string();
                        }
                    }
                    if let Some(gv) = val
                        .get("metadata")
                        .and_then(|m| m.get("game_version"))
                        .and_then(|v| v.as_str())
                        .or_else(|| val.get("game_version").and_then(|v| v.as_str()))
                    {
                        mc_version = gv.to_string();
                    }
                    if let Some(lv) = val
                        .get("metadata")
                        .and_then(|m| m.get("loader_version"))
                        .and_then(|v| v.as_str())
                        .or_else(|| val.get("loader_version").and_then(|v| v.as_str()))
                    {
                        fabric_version = lv.to_string();
                    }
                }
            }
        }

        if mc_version.is_empty() {
            for token in folder_name.split_whitespace() {
                if token.chars().all(|c| c.is_ascii_digit() || c == '.') && token.contains('.') {
                    mc_version = token.to_string();
                    break;
                }
            }
            if mc_version.is_empty() {
                mc_version = "26.2".to_string();
            }
        }

        out.push(ModrinthCandidate {
            source_path: path.to_string_lossy().to_string(),
            name,
            mc_version,
            fabric_version,
            mod_count: count_entries(&path.join("mods"), true),
            world_count: count_entries(&path.join("saves"), false),
            resourcepack_count: count_entries(&path.join("resourcepacks"), false),
            shader_count: count_entries(&path.join("shaderpacks"), false),
        });
    }

    out.sort_by(|a, b| a.name.cmp(&b.name));
    out
}

fn copy_dir_recursive(src: &Path, dst: &Path) -> Result<(), String> {
    if !src.is_dir() {
        return Ok(());
    }
    fs::create_dir_all(dst)
        .map_err(|e| format!("Failed creating {}: {e}", dst.display()))?;
    let entries = fs::read_dir(src)
        .map_err(|e| format!("Failed reading {}: {e}", src.display()))?;
    for entry in entries.flatten() {
        let from = entry.path();
        let to = dst.join(entry.file_name());
        if from.is_dir() {
            copy_dir_recursive(&from, &to)?;
        } else if from.is_file() {
            fs::copy(&from, &to)
                .map_err(|e| format!("Failed copying {}: {e}", from.display()))?;
        }
    }
    Ok(())
}

pub fn import_modrinth_profile_sync(
    data_dir: &Path,
    existing_ids: &[String],
    source_path: &Path,
    name: String,
    mc_version: String,
    fabric_version: String,
    default_ram_mb: u32,
    default_gc_preset: GcPreset,
) -> Result<Profile, String> {
    if !source_path.is_dir() {
        return Err("Modrinth source profile folder no longer exists".to_string());
    }

    let id = unique_profile_id(existing_ids, &name);
    let target_dir = data_dir.join("instances").join(&id);
    fs::create_dir_all(&target_dir)
        .map_err(|e| format!("Failed creating instance directory: {e}"))?;

    for sub in ["mods", "config", "saves", "resourcepacks", "shaderpacks"] {
        let src_sub = source_path.join(sub);
        if src_sub.is_dir() {
            copy_dir_recursive(&src_sub, &target_dir.join(sub))?;
        }
    }
    for file in ["options.txt", "servers.dat"] {
        let src_f = source_path.join(file);
        if src_f.is_file() {
            fs::copy(&src_f, target_dir.join(file))
                .map_err(|e| format!("Failed copying {file}: {e}"))?;
        }
    }

    let compat = is_starclient_compatible(&mc_version);
    let has_interposer = target_dir
        .join("config")
        .join("starclient")
        .join("dlss")
        .join("sl.interposer.dll")
        .is_file();

    Ok(Profile {
        id,
        name,
        mc_version,
        fabric_version,
        star_client_compatible: compat,
        star_client_edition: crate::models::StarClientEdition::Full,
        auto_sync_dev_jar: compat,
        ram_mb: default_ram_mb,
        gc_preset: default_gc_preset,
        custom_jvm_args: String::new(),
        java_path: None,
        dlss_interposer_arg: has_interposer,
        imported_from: Some(source_path.to_string_lossy().to_string()),
        last_played_at: None,
        created_at: chrono::Utc::now().to_rfc3339(),
    })
}
