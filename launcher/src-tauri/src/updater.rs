use std::collections::HashMap;
use std::fs;
use std::path::Path;
use std::time::{Duration, UNIX_EPOCH};

use reqwest::Client;
use serde::Deserialize;

use crate::models::{LauncherSettings, Profile, UpdateCheckResult};
use crate::storage::{find_dev_starclient_jar_for_mc, get_instance_dir};

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct RemoteManifestModEntry {
    version: String,
    url: String,
    file_name: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct RemoteUpdateManifest {
    launcher_version: Option<String>,
    launcher_download_url: Option<String>,
    changelog: Option<String>,
    #[serde(default)]
    mod_jars: HashMap<String, RemoteManifestModEntry>,
}

fn parse_semver_tuple(raw: &str) -> (u64, u64, u64) {
    let trimmed = raw
        .trim()
        .trim_start_matches(['v', 'V'])
        .split(['+', '-', ' '])
        .next()
        .unwrap_or("");
    let mut parts = trimmed.split('.');
    let a = parts.next().and_then(|p| p.parse().ok()).unwrap_or(0);
    let b = parts.next().and_then(|p| p.parse().ok()).unwrap_or(0);
    let c = parts.next().and_then(|p| p.parse().ok()).unwrap_or(0);
    (a, b, c)
}

fn is_newer_version(candidate: &str, current: &str) -> bool {
    parse_semver_tuple(candidate) > parse_semver_tuple(current)
}

fn find_installed_starclient_jar(mods_dir: &Path) -> Option<(String, u64, u64)> {
    let Ok(entries) = fs::read_dir(mods_dir) else {
        return None;
    };
    let mut best: Option<(String, u64, u64)> = None;
    for entry in entries.flatten() {
        let p = entry.path();
        if !p.is_file() {
            continue;
        }
        let name = entry.file_name().to_string_lossy().to_string();
        let lower = name.to_ascii_lowercase();
        if !lower.starts_with("starclient-") || !lower.ends_with(".jar") {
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
        let replace = match &best {
            None => true,
            Some((_, prev_ms, _)) => modified_ms > *prev_ms,
        };
        if replace {
            best = Some((name, modified_ms, meta.len()));
        }
    }
    best
}

fn extract_starclient_version_from_jar_name(jar_name: &str) -> String {
    let stem = jar_name
        .strip_suffix(".jar")
        .or_else(|| jar_name.strip_suffix(".JAR"))
        .unwrap_or(jar_name);
    let after_prefix = stem
        .strip_prefix("StarClient-Lite-")
        .or_else(|| stem.strip_prefix("StarClient-Full-"))
        .or_else(|| stem.strip_prefix("StarClient-"))
        .or_else(|| stem.strip_prefix("starclient-lite-"))
        .or_else(|| stem.strip_prefix("starclient-full-"))
        .or_else(|| stem.strip_prefix("starclient-"))
        .unwrap_or(stem);
    after_prefix
        .split(['+', ' '])
        .next()
        .unwrap_or(after_prefix)
        .to_string()
}

pub async fn check_for_updates(
    client: &Client,
    data_dir: &Path,
    settings: &LauncherSettings,
    active_profile: Option<&Profile>,
) -> UpdateCheckResult {
    let current_launcher_version = env!("CARGO_PKG_VERSION").to_string();
    let mut latest_launcher_version: Option<String> = None;
    let mut launcher_update_available = false;
    let mut launcher_download_url: Option<String> = None;
    let mut launcher_changelog = String::new();

    let mut mod_update_available = false;
    let mut current_mod_jar: Option<String> = None;
    let mut latest_mod_label: Option<String> = None;
    let mut latest_mod_source: Option<String> = None;

    if let Some(prof) = active_profile {
        let mods_dir = get_instance_dir(data_dir, &prof.id).join("mods");
        let installed = find_installed_starclient_jar(&mods_dir);
        current_mod_jar = installed.as_ref().map(|(n, _, _)| n.clone());

        if let Some(dev) = find_dev_starclient_jar_for_mc(
            settings,
            &prof.mc_version,
            Some(prof.star_client_edition),
        ) {
            let needs_sync = match installed {
                None => prof.star_client_compatible,
                Some((ref name, inst_ms, inst_len)) => {
                    *name != dev.file_name || dev.modified_ms > inst_ms + 1500 || dev.size_bytes != inst_len
                }
            };
            if needs_sync {
                mod_update_available = true;
                latest_mod_label = Some(format!("{} (local build)", dev.file_name));
                latest_mod_source = Some(dev.path);
            }
        }
    }

    let manifest_url = settings
        .update_manifest_url
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty());

    let mut checked_remote = false;
    let note;

    if let Some(url) = manifest_url {
        match client
            .get(url)
            .timeout(Duration::from_secs(5))
            .send()
            .await
        {
            Ok(resp) => match resp.error_for_status() {
                Ok(ok_resp) => match ok_resp.json::<RemoteUpdateManifest>().await {
                    Ok(manifest) => {
                        checked_remote = true;
                        if let Some(remote_ver) = manifest.launcher_version {
                            if is_newer_version(&remote_ver, &current_launcher_version) {
                                launcher_update_available = true;
                            }
                            latest_launcher_version = Some(remote_ver);
                        }
                        launcher_download_url = manifest.launcher_download_url;
                        launcher_changelog = manifest.changelog.unwrap_or_default();

                        if !mod_update_available {
                            if let Some(prof) = active_profile {
                                if let Some(entry) = manifest.mod_jars.get(prof.mc_version.trim()) {
                                    let current_ver = current_mod_jar
                                        .as_deref()
                                        .map(extract_starclient_version_from_jar_name)
                                        .unwrap_or_default();
                                    if current_ver.is_empty()
                                        || is_newer_version(&entry.version, &current_ver)
                                    {
                                        mod_update_available = true;
                                        let fname = entry
                                            .file_name
                                            .clone()
                                            .unwrap_or_else(|| {
                                                format!(
                                                    "StarClient-{}+mc{}.jar",
                                                    entry.version, prof.mc_version
                                                )
                                            });
                                        latest_mod_label = Some(format!("{fname} (v{})", entry.version));
                                        latest_mod_source = Some(entry.url.clone());
                                    }
                                }
                            }
                        }

                        note = if launcher_update_available || mod_update_available {
                            "Update available.".to_string()
                        } else {
                            "Launcher and Star Client mod are up to date.".to_string()
                        };
                    }
                    Err(e) => {
                        note = format!("Invalid update manifest JSON: {e}");
                    }
                },
                Err(e) => {
                    note = format!("Update manifest returned HTTP error: {e}");
                }
            },
            Err(e) => {
                note = format!("Could not reach update manifest (offline?): {e}");
            }
        }
    } else {
        note = if mod_update_available {
            "A newer compiled Star Client JAR is ready in your local workspace build folder."
                .to_string()
        } else {
            "Local build check complete. Configure an Update Manifest URL in Settings to check remote releases."
                .to_string()
        };
    }

    UpdateCheckResult {
        current_launcher_version,
        latest_launcher_version,
        launcher_update_available,
        launcher_download_url,
        launcher_changelog,
        mod_update_available,
        current_mod_jar,
        latest_mod_label,
        latest_mod_source,
        checked_remote,
        note,
    }
}

pub async fn apply_starclient_mod_update(
    client: &Client,
    profile_dir: &Path,
    source: &str,
) -> Result<String, String> {
    let mods_dir = profile_dir.join("mods");
    fs::create_dir_all(&mods_dir)
        .map_err(|e| format!("Failed preparing mods directory: {e}"))?;

    let src = source.trim();
    if src.is_empty() {
        return Err("Update source path/URL is empty".to_string());
    }

    let (target_name, bytes_opt, local_path_opt) =
        if src.starts_with("http://") || src.starts_with("https://") {
            let file_name = src
                .split('/')
                .last()
                .and_then(|s| s.split('?').next())
                .filter(|s| s.to_ascii_lowercase().ends_with(".jar"))
                .unwrap_or("StarClient-updated.jar")
                .to_string();
            let bytes = client
                .get(src)
                .timeout(Duration::from_secs(60))
                .send()
                .await
                .map_err(|e| format!("Failed downloading Star Client update: {e}"))?
                .error_for_status()
                .map_err(|e| format!("Star Client download returned error: {e}"))?
                .bytes()
                .await
                .map_err(|e| format!("Failed reading update bytes: {e}"))?;
            (file_name, Some(bytes), None)
        } else {
            let p = Path::new(src);
            if !p.is_file() {
                return Err(format!("Local update JAR not found: {}", p.display()));
            }
            let file_name = p
                .file_name()
                .and_then(|n| n.to_str())
                .ok_or_else(|| "Invalid update JAR filename".to_string())?
                .to_string();
            if !file_name.to_ascii_lowercase().ends_with(".jar") {
                return Err("Update file must be a .jar archive".to_string());
            }
            (file_name, None, Some(p.to_path_buf()))
        };

    // Remove older StarClient JARs in mods/ (preserving .disabled? remove only active StarClient-*.jar)
    if let Ok(entries) = fs::read_dir(&mods_dir) {
        for entry in entries.flatten() {
            let p = entry.path();
            if !p.is_file() {
                continue;
            }
            let name = entry.file_name().to_string_lossy().to_string();
            let lower = name.to_ascii_lowercase();
            if lower.starts_with("starclient-") && lower.ends_with(".jar") && name != target_name {
                let _ = fs::remove_file(&p);
            }
        }
    }

    let dest = mods_dir.join(&target_name);
    if let Some(bytes) = bytes_opt {
        fs::write(&dest, &bytes)
            .map_err(|e| format!("Failed writing updated JAR {}: {e}", dest.display()))?;
    } else if let Some(local_p) = local_path_opt {
        fs::copy(&local_p, &dest)
            .map_err(|e| format!("Failed copying updated JAR {}: {e}", dest.display()))?;
    }

    Ok(target_name)
}
