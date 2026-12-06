use std::fs;
use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

use serde_json::Value;

use crate::models::{StarClientBackupEntry, StarClientModuleProfile};

fn star_cfg_dir(profile_dir: &Path) -> PathBuf {
    profile_dir.join("config").join("starclient")
}

fn classify_backup_kind(file_name: &str, is_bak: bool) -> String {
    if is_bak {
        return "last_good".to_string();
    }
    let lower = file_name.to_ascii_lowercase();
    if lower.starts_with("manual_") {
        "manual".to_string()
    } else if lower.starts_with("startup_") {
        "startup".to_string()
    } else if lower.starts_with("auto_") {
        "auto".to_string()
    } else if lower.starts_with("pre_restore_") {
        "pre_restore".to_string()
    } else {
        "backup".to_string()
    }
}

fn inspect_backup_file(path: &Path, is_bak: bool) -> Option<StarClientBackupEntry> {
    if !path.is_file() {
        return None;
    }
    let meta = fs::metadata(path).ok()?;
    let size_bytes = meta.len();
    if size_bytes == 0 {
        return None;
    }
    let last_modified_ms = meta
        .modified()
        .ok()
        .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
        .map(|d| d.as_millis() as u64)
        .unwrap_or(0);

    let raw = fs::read_to_string(path).ok()?;
    let root: Value = serde_json::from_str(&raw).ok()?;
    let modules = root.get("modules")?.as_object()?;

    let mut enabled_modules = 0usize;
    for mod_val in modules.values() {
        if mod_val.get("enabled").and_then(|v| v.as_bool()).unwrap_or(false) {
            enabled_modules += 1;
        }
    }

    let profile_count = root
        .get("profiles")
        .and_then(|p| p.as_array())
        .map(|a| a.len())
        .unwrap_or(1);

    let file_name = path.file_name()?.to_string_lossy().to_string();
    Some(StarClientBackupEntry {
        kind: classify_backup_kind(&file_name, is_bak),
        file_name,
        last_modified_ms,
        size_bytes,
        enabled_modules,
        profile_count,
        is_last_good_bak: is_bak,
    })
}

pub fn list_starclient_backups(profile_dir: &Path) -> Vec<StarClientBackupEntry> {
    let cfg_dir = star_cfg_dir(profile_dir);
    let mut entries = Vec::new();

    let bak = cfg_dir.join("client_config.json.bak");
    if let Some(item) = inspect_backup_file(&bak, true) {
        entries.push(item);
    }

    let backups_dir = cfg_dir.join("backups");
    if backups_dir.is_dir() {
        if let Ok(read) = fs::read_dir(&backups_dir) {
            for entry in read.flatten() {
                let p = entry.path();
                let name = entry.file_name().to_string_lossy().to_string();
                if p.is_file() && name.ends_with(".json") && !name.starts_with("corrupted_") {
                    if let Some(item) = inspect_backup_file(&p, false) {
                        entries.push(item);
                    }
                }
            }
        }
    }

    entries.sort_by(|a, b| b.last_modified_ms.cmp(&a.last_modified_ms));
    entries
}

pub fn create_starclient_backup(profile_dir: &Path) -> Result<StarClientBackupEntry, String> {
    let cfg_dir = star_cfg_dir(profile_dir);
    let primary = cfg_dir.join("client_config.json");
    if !primary.is_file() {
        return Err("No client_config.json found in this profile yet (launch Star Client once first).".to_string());
    }
    let raw = fs::read_to_string(&primary)
        .map_err(|e| format!("Failed reading client_config.json: {e}"))?;
    let parsed: Value = serde_json::from_str(&raw)
        .map_err(|e| format!("client_config.json is invalid JSON: {e}"))?;
    if parsed.get("modules").and_then(|m| m.as_object()).is_none() {
        return Err("client_config.json has no valid modules object".to_string());
    }

    let backups_dir = cfg_dir.join("backups");
    fs::create_dir_all(&backups_dir)
        .map_err(|e| format!("Failed creating backups dir: {e}"))?;

    let ts = chrono::Local::now().format("%Y-%m-%d_%H-%M-%S");
    let dest = backups_dir.join(format!("manual_{ts}.json"));
    fs::write(&dest, raw).map_err(|e| format!("Failed writing backup: {e}"))?;

    inspect_backup_file(&dest, false)
        .ok_or_else(|| "Failed inspecting created backup".to_string())
}

pub fn restore_starclient_backup(profile_dir: &Path, file_name: &str) -> Result<(), String> {
    let cfg_dir = star_cfg_dir(profile_dir);
    let source = if file_name == "client_config.json.bak" {
        cfg_dir.join("client_config.json.bak")
    } else {
        let backups_dir = cfg_dir.join("backups");
        let cand = backups_dir.join(file_name);
        if !cand.starts_with(&backups_dir) {
            return Err("Invalid backup filename".to_string());
        }
        cand
    };

    if !source.is_file() {
        return Err("Selected backup file no longer exists".to_string());
    }

    let raw = fs::read_to_string(&source)
        .map_err(|e| format!("Failed reading backup: {e}"))?;
    let parsed: Value = serde_json::from_str(&raw)
        .map_err(|e| format!("Backup file is not valid JSON: {e}"))?;
    if parsed.get("modules").and_then(|m| m.as_object()).is_none() {
        return Err("Backup file is missing Star Client modules data".to_string());
    }

    let primary = cfg_dir.join("client_config.json");
    if primary.is_file() {
        if let Ok(cur_raw) = fs::read_to_string(&primary) {
            let backups_dir = cfg_dir.join("backups");
            let _ = fs::create_dir_all(&backups_dir);
            let ts = chrono::Local::now().format("%Y-%m-%d_%H-%M-%S");
            let _ = fs::write(backups_dir.join(format!("pre_restore_{ts}.json")), cur_raw);
        }
    }

    let tmp = cfg_dir.join("client_config.json.tmp");
    fs::write(&tmp, &raw).map_err(|e| format!("Failed writing temp config: {e}"))?;
    if primary.exists() {
        let _ = fs::remove_file(&primary);
    }
    fs::rename(&tmp, &primary).map_err(|e| format!("Failed replacing client_config.json: {e}"))?;
    let _ = fs::write(cfg_dir.join("client_config.json.bak"), &raw);
    Ok(())
}

pub fn delete_starclient_backup(profile_dir: &Path, file_name: &str) -> Result<(), String> {
    if file_name == "client_config.json.bak" {
        return Err("Cannot delete primary .bak safety file".to_string());
    }
    let backups_dir = star_cfg_dir(profile_dir).join("backups");
    let target = backups_dir.join(file_name);
    if !target.starts_with(&backups_dir) {
        return Err("Invalid backup path".to_string());
    }
    if target.is_file() {
        fs::remove_file(&target).map_err(|e| format!("Failed deleting backup: {e}"))?;
    }
    Ok(())
}

pub fn get_starclient_profiles(
    profile_dir: &Path,
) -> Result<(Vec<StarClientModuleProfile>, String), String> {
    let primary = star_cfg_dir(profile_dir).join("client_config.json");
    if !primary.is_file() {
        return Ok((Vec::new(), "default".to_string()));
    }
    let raw = fs::read_to_string(&primary)
        .map_err(|e| format!("Failed reading client_config.json: {e}"))?;
    let root: Value = serde_json::from_str(&raw)
        .map_err(|e| format!("Failed parsing client_config.json: {e}"))?;

    let active_id = root
        .get("activeProfileId")
        .and_then(|v| v.as_str())
        .unwrap_or("default")
        .to_string();

    let mut list = Vec::new();
    if let Some(arr) = root.get("profiles").and_then(|v| v.as_array()) {
        for p in arr {
            let id = p.get("id").and_then(|v| v.as_str()).unwrap_or("").to_string();
            let name = p.get("name").and_then(|v| v.as_str()).unwrap_or(&id).to_string();
            let icon = p.get("icon").and_then(|v| v.as_str()).unwrap_or("★").to_string();
            let enabled_modules = p
                .get("data")
                .and_then(|d| d.get("modules"))
                .and_then(|m| m.as_object())
                .map(|m| {
                    m.values()
                        .filter(|v| v.get("enabled").and_then(|b| b.as_bool()).unwrap_or(false))
                        .count()
                })
                .unwrap_or(0);
            if !id.is_empty() {
                list.push(StarClientModuleProfile {
                    id: id.clone(),
                    name,
                    icon,
                    active: id == active_id,
                    enabled_modules,
                });
            }
        }
    }

    Ok((list, active_id))
}

pub fn set_active_starclient_profile(profile_dir: &Path, star_profile_id: &str) -> Result<(), String> {
    let cfg_dir = star_cfg_dir(profile_dir);
    let primary = cfg_dir.join("client_config.json");
    if !primary.is_file() {
        return Err("client_config.json not found".to_string());
    }
    let raw = fs::read_to_string(&primary)
        .map_err(|e| format!("Failed reading client_config.json: {e}"))?;
    let mut root: Value = serde_json::from_str(&raw)
        .map_err(|e| format!("Invalid client_config.json: {e}"))?;

    let target_data = root
        .get("profiles")
        .and_then(|v| v.as_array())
        .and_then(|arr| {
            arr.iter()
                .find(|p| p.get("id").and_then(|id| id.as_str()) == Some(star_profile_id))
        })
        .and_then(|p| p.get("data"))
        .cloned()
        .ok_or_else(|| format!("Star Client module profile '{star_profile_id}' not found"))?;

    if let Some(root_obj) = root.as_object_mut() {
        root_obj.insert(
            "activeProfileId".to_string(),
            Value::String(star_profile_id.to_string()),
        );
        if let Some(data_obj) = target_data.as_object() {
            for key in ["modules", "hudLayout", "clientSettings", "lockedSlots"] {
                if let Some(val) = data_obj.get(key) {
                    root_obj.insert(key.to_string(), val.clone());
                }
            }
        }
    }

    let out = serde_json::to_string_pretty(&root)
        .map_err(|e| format!("Failed serializing client_config.json: {e}"))?;
    let tmp = cfg_dir.join("client_config.json.tmp");
    fs::write(&tmp, &out).map_err(|e| format!("Failed writing temp config: {e}"))?;
    let _ = fs::remove_file(&primary);
    fs::rename(&tmp, &primary).map_err(|e| format!("Failed saving client_config.json: {e}"))?;
    Ok(())
}
