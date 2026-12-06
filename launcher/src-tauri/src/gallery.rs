use std::fs;
use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

use base64::engine::general_purpose::STANDARD;
use base64::Engine;

use crate::models::ScreenshotItem;

pub fn list_screenshots(data_dir: &Path, profile_filter: Option<&str>) -> Vec<ScreenshotItem> {
    let instances_dir = data_dir.join("instances");
    let mut items = Vec::new();

    let dirs_to_scan: Vec<(String, PathBuf)> = if let Some(pid) = profile_filter {
        vec![(pid.to_string(), instances_dir.join(pid).join("screenshots"))]
    } else if let Ok(entries) = fs::read_dir(&instances_dir) {
        entries
            .flatten()
            .filter(|e| e.path().is_dir())
            .map(|e| {
                let id = e.file_name().to_string_lossy().to_string();
                let dir = e.path().join("screenshots");
                (id, dir)
            })
            .collect()
    } else {
        Vec::new()
    };

    for (profile_id, ss_dir) in dirs_to_scan {
        if !ss_dir.is_dir() {
            continue;
        }
        if let Ok(files) = fs::read_dir(&ss_dir) {
            for entry in files.flatten() {
                let p = entry.path();
                if !p.is_file() {
                    continue;
                }
                let name = entry.file_name().to_string_lossy().to_string();
                if !name.to_ascii_lowercase().ends_with(".png") {
                    continue;
                }
                let Ok(meta) = entry.metadata() else {
                    continue;
                };
                let modified_ms = meta
                    .modified()
                    .ok()
                    .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                    .map(|d| d.as_millis() as u64)
                    .unwrap_or(0);
                let size_bytes = meta.len();
                items.push((
                    modified_ms,
                    ScreenshotItem {
                        profile_id: profile_id.clone(),
                        file_name: name,
                        path: p.to_string_lossy().to_string(),
                        size_bytes,
                        modified_ms,
                        data_url: String::new(),
                    },
                ));
            }
        }
    }

    items.sort_by(|a, b| b.0.cmp(&a.0));
    items
        .into_iter()
        .take(96)
        .filter_map(|(_, mut item)| {
            let bytes = fs::read(&item.path).ok()?;
            item.data_url = format!("data:image/png;base64,{}", STANDARD.encode(bytes));
            Some(item)
        })
        .collect()
}

pub fn delete_screenshot(data_dir: &Path, path_str: &str) -> Result<(), String> {
    let instances_dir = data_dir.join("instances");
    let path = PathBuf::from(path_str);
    if !path.starts_with(&instances_dir) {
        return Err("Refusing to delete file outside launcher instances".to_string());
    }
    if path.is_file() {
        fs::remove_file(&path).map_err(|e| format!("Failed deleting screenshot: {e}"))?;
    }
    Ok(())
}
