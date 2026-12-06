use std::fs;
use std::path::{Path, PathBuf};

use crate::models::{DlssDonorSource, DlssStatus, Profile};

const DLSS_FILES: [&str; 6] = [
    "sl.interposer.dll",
    "sl.dlss.dll",
    "sl.dlss_g.dll",
    "sl.pcl.dll",
    "sl.reflex.dll",
    "nvngx_dlss.dll",
];

pub fn profile_dlss_dir(profile_dir: &Path) -> PathBuf {
    profile_dir.join("config").join("starclient").join("dlss")
}

pub fn modrinth_profiles_root() -> Option<PathBuf> {
    let appdata = dirs::config_dir()?;
    let dir = appdata.join("com.modrinth.theseus").join("profiles");
    if dir.is_dir() {
        Some(dir)
    } else {
        None
    }
}

fn count_dlss_dlls(dir: &Path) -> usize {
    if !dir.is_dir() {
        return 0;
    }
    DLSS_FILES
        .iter()
        .filter(|name| dir.join(name).is_file())
        .count()
}

pub fn discover_donor_sources(data_dir: &Path, current_profile_id: &str) -> Vec<DlssDonorSource> {
    let mut sources = Vec::new();

    if let Some(mr_root) = modrinth_profiles_root() {
        if let Ok(entries) = fs::read_dir(&mr_root) {
            for entry in entries.flatten() {
                let p = entry.path();
                if !p.is_dir() {
                    continue;
                }
                let dlss_dir = profile_dlss_dir(&p);
                let count = count_dlss_dlls(&dlss_dir);
                if count > 0 {
                    let name = entry.file_name().to_string_lossy().to_string();
                    sources.push(DlssDonorSource {
                        label: format!("Modrinth: {name}"),
                        path: dlss_dir.to_string_lossy().to_string(),
                        file_count: count,
                    });
                }
            }
        }
    }

    let instances_dir = data_dir.join("instances");
    if let Ok(entries) = fs::read_dir(&instances_dir) {
        for entry in entries.flatten() {
            let p = entry.path();
            if !p.is_dir() {
                continue;
            }
            let id = entry.file_name().to_string_lossy().to_string();
            if id == current_profile_id {
                continue;
            }
            let dlss_dir = profile_dlss_dir(&p);
            let count = count_dlss_dlls(&dlss_dir);
            if count > 0 {
                sources.push(DlssDonorSource {
                    label: format!("Profile: {id}"),
                    path: dlss_dir.to_string_lossy().to_string(),
                    file_count: count,
                });
            }
        }
    }

    sources
}

pub fn inspect_dlss_status(data_dir: &Path, profile: &Profile) -> DlssStatus {
    let profile_dir = data_dir.join("instances").join(&profile.id);
    let dlss_dir = profile_dlss_dir(&profile_dir);

    let has_file = |name: &str| dlss_dir.join(name).is_file();

    DlssStatus {
        dlss_dir: dlss_dir.to_string_lossy().to_string(),
        has_interposer: has_file("sl.interposer.dll"),
        has_dlss_sr: has_file("sl.dlss.dll") || has_file("nvngx_dlss.dll"),
        has_dlss_fg: has_file("sl.dlss_g.dll"),
        has_pcl: has_file("sl.pcl.dll"),
        has_reflex: has_file("sl.reflex.dll"),
        interposer_jvm_arg_enabled: profile.dlss_interposer_arg,
        available_donor_sources: discover_donor_sources(data_dir, &profile.id),
    }
}

pub fn copy_dlss_dlls_from_folder(source_dir: &Path, target_profile_dir: &Path) -> Result<usize, String> {
    if !source_dir.is_dir() {
        return Err("Selected source folder does not exist".to_string());
    }
    let dest_dir = profile_dlss_dir(target_profile_dir);
    fs::create_dir_all(&dest_dir)
        .map_err(|e| format!("Failed creating target DLSS folder: {e}"))?;

    let mut copied = 0usize;
    let entries = fs::read_dir(source_dir)
        .map_err(|e| format!("Failed reading source DLSS folder: {e}"))?;
    for entry in entries.flatten() {
        let p = entry.path();
        if !p.is_file() {
            continue;
        }
        let name = entry.file_name().to_string_lossy().to_string();
        if name.to_ascii_lowercase().ends_with(".dll") || name.to_ascii_lowercase().ends_with(".bin") {
            let dest = dest_dir.join(&name);
            fs::copy(&p, &dest)
                .map_err(|e| format!("Failed copying {name}: {e}"))?;
            copied += 1;
        }
    }

    if copied == 0 {
        return Err("No .dll files found in source folder".to_string());
    }
    Ok(copied)
}
