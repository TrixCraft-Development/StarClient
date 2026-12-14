use std::collections::HashMap;
use std::fs;
use std::io::{Read, Write};
use std::path::{Component, Path, PathBuf};

use futures::stream::{self, StreamExt};
use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use zip::write::SimpleFileOptions;
use zip::{ZipArchive, ZipWriter};

use crate::content::sha1_hex_file;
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
        aot_fast_boot: false,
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

#[derive(Deserialize)]
struct MrpackEnv {
    client: Option<String>,
}

#[derive(Deserialize)]
struct MrpackIndexFile {
    path: String,
    #[serde(default)]
    downloads: Vec<String>,
    #[serde(default)]
    env: Option<MrpackEnv>,
}

#[derive(Deserialize)]
struct MrpackIndex {
    name: Option<String>,
    #[serde(default)]
    dependencies: HashMap<String, String>,
    #[serde(default)]
    files: Vec<MrpackIndexFile>,
}

fn resolve_safe_rel_path(root: &Path, rel: &str) -> Result<PathBuf, String> {
    let trimmed = rel.trim().replace('\\', "/");
    if trimmed.is_empty() {
        return Err("Empty archive entry path".to_string());
    }
    let rel_path = Path::new(&trimmed);
    let mut clean = PathBuf::new();
    for comp in rel_path.components() {
        match comp {
            Component::Normal(part) => clean.push(part),
            Component::CurDir => {}
            Component::ParentDir | Component::RootDir | Component::Prefix(_) => {
                return Err(format!("Blocked unsafe path traversal in archive: {rel}"));
            }
        }
    }
    if clean.as_os_str().is_empty() {
        return Err(format!("Invalid archive entry path: {rel}"));
    }
    Ok(root.join(clean))
}

pub async fn import_mrpack_profile(
    client: &Client,
    data_dir: &Path,
    existing_ids: &[String],
    mrpack_path: &Path,
    custom_name: Option<String>,
    concurrency: usize,
    default_ram_mb: u32,
    default_gc_preset: GcPreset,
) -> Result<Profile, String> {
    if !mrpack_path.is_file() {
        return Err(format!(".mrpack file not found: {}", mrpack_path.display()));
    }

    let zip_file = fs::File::open(mrpack_path)
        .map_err(|e| format!("Failed opening .mrpack archive: {e}"))?;
    let mut archive = ZipArchive::new(zip_file)
        .map_err(|e| format!("Invalid .mrpack zip archive: {e}"))?;

    let index_raw = {
        let mut idx_entry = archive
            .by_name("modrinth.index.json")
            .map_err(|_| "Archive is missing modrinth.index.json".to_string())?;
        let mut s = String::new();
        idx_entry
            .read_to_string(&mut s)
            .map_err(|e| format!("Failed reading modrinth.index.json: {e}"))?;
        s
    };

    let index: MrpackIndex = serde_json::from_str(&index_raw)
        .map_err(|e| format!("Failed parsing modrinth.index.json: {e}"))?;

    let mc_version = index
        .dependencies
        .get("minecraft")
        .cloned()
        .unwrap_or_else(|| "26.4".to_string());
    let fabric_version = index
        .dependencies
        .get("fabric-loader")
        .cloned()
        .unwrap_or_else(|| "0.20.1".to_string());

    let fallback_stem = mrpack_path
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("Imported Modpack");
    let final_name = custom_name
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
        .or_else(|| index.name.clone().filter(|s| !s.trim().is_empty()))
        .unwrap_or_else(|| fallback_stem.to_string());

    let id = unique_profile_id(existing_ids, &final_name);
    let target_dir = data_dir.join("instances").join(&id);
    fs::create_dir_all(&target_dir)
        .map_err(|e| format!("Failed creating instance directory: {e}"))?;

    // Collect download tasks first (skipping server-only files)
    let mut download_jobs: Vec<(String, PathBuf)> = Vec::new();
    for item in &index.files {
        if let Some(env) = &item.env {
            if env
                .client
                .as_deref()
                .map(|c| c.eq_ignore_ascii_case("unsupported"))
                .unwrap_or(false)
            {
                continue;
            }
        }
        let Some(url) = item.downloads.first() else {
            continue;
        };
        let dest = resolve_safe_rel_path(&target_dir, &item.path)?;
        download_jobs.push((url.clone(), dest));
    }

    let par = concurrency.clamp(2, 16);
    let results: Vec<Result<(), String>> = stream::iter(download_jobs.into_iter().map(|(url, dest)| {
        let http = client.clone();
        async move {
            if let Some(parent) = dest.parent() {
                fs::create_dir_all(parent)
                    .map_err(|e| format!("Failed creating {}: {e}", parent.display()))?;
            }
            let bytes = http
                .get(&url)
                .send()
                .await
                .map_err(|e| format!("Failed downloading {url}: {e}"))?
                .error_for_status()
                .map_err(|e| format!("Modpack file HTTP error ({url}): {e}"))?
                .bytes()
                .await
                .map_err(|e| format!("Failed reading bytes from {url}: {e}"))?;
            fs::write(&dest, &bytes)
                .map_err(|e| format!("Failed saving {}: {e}", dest.display()))?;
            Ok(())
        }
    }))
    .buffer_unordered(par)
    .collect()
    .await;

    for r in results {
        if let Err(err) = r {
            let _ = fs::remove_dir_all(&target_dir);
            return Err(err);
        }
    }

    // Extract overrides/ and client-overrides/
    for i in 0..archive.len() {
        let Ok(mut entry) = archive.by_index(i) else {
            continue;
        };
        if entry.is_dir() {
            continue;
        }
        let entry_name = entry.name().replace('\\', "/");
        let rel_opt = entry_name
            .strip_prefix("overrides/")
            .or_else(|| entry_name.strip_prefix("client-overrides/"));
        let Some(rel) = rel_opt else {
            continue;
        };
        if rel.is_empty() {
            continue;
        }
        let dest = resolve_safe_rel_path(&target_dir, rel)?;
        if let Some(parent) = dest.parent() {
            fs::create_dir_all(parent)
                .map_err(|e| format!("Failed creating override folder: {e}"))?;
        }
        let mut buf = Vec::new();
        entry
            .read_to_end(&mut buf)
            .map_err(|e| format!("Failed reading override {entry_name}: {e}"))?;
        fs::write(&dest, &buf)
            .map_err(|e| format!("Failed writing override {}: {e}", dest.display()))?;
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
        name: final_name,
        mc_version,
        fabric_version,
        star_client_compatible: compat,
        star_client_edition: crate::models::StarClientEdition::Full,
        auto_sync_dev_jar: compat,
        aot_fast_boot: false,
        ram_mb: default_ram_mb,
        gc_preset: default_gc_preset,
        custom_jvm_args: String::new(),
        java_path: None,
        dlss_interposer_arg: has_interposer,
        imported_from: Some(mrpack_path.to_string_lossy().to_string()),
        last_played_at: None,
        created_at: chrono::Utc::now().to_rfc3339(),
    })
}

#[derive(Serialize)]
struct VersionFilesLookupReq<'a> {
    hashes: &'a [String],
    algorithm: &'static str,
}

#[derive(Deserialize)]
struct LookupFileHashInfo {
    sha1: Option<String>,
    sha512: Option<String>,
}

#[derive(Deserialize)]
struct LookupFileEntry {
    url: String,
    size: u64,
    #[serde(default)]
    hashes: Option<LookupFileHashInfo>,
    primary: bool,
}

#[derive(Deserialize)]
struct LookupVersionResp {
    files: Vec<LookupFileEntry>,
}

fn add_dir_to_mrpack_overrides<W: Write + std::io::Seek>(
    zip: &mut ZipWriter<W>,
    src_dir: &Path,
    zip_prefix: &str,
    options: SimpleFileOptions,
) -> Result<(), String> {
    if !src_dir.is_dir() {
        return Ok(());
    }
    let entries = fs::read_dir(src_dir)
        .map_err(|e| format!("Failed reading {}: {e}", src_dir.display()))?;
    for entry in entries.flatten() {
        let p = entry.path();
        let name = entry.file_name().to_string_lossy().to_string();
        if name.starts_with('.') {
            continue;
        }
        let zip_path = format!("{zip_prefix}/{name}");
        if p.is_dir() {
            add_dir_to_mrpack_overrides(zip, &p, &zip_path, options)?;
        } else if p.is_file() {
            let bytes = fs::read(&p)
                .map_err(|e| format!("Failed reading {}: {e}", p.display()))?;
            zip.start_file(&zip_path, options)
                .map_err(|e| format!("Failed starting zip entry {zip_path}: {e}"))?;
            zip.write_all(&bytes)
                .map_err(|e| format!("Failed writing zip entry {zip_path}: {e}"))?;
        }
    }
    Ok(())
}

pub async fn export_profile_mrpack(
    client: &Client,
    profile: &Profile,
    instance_dir: &Path,
    output_path: &Path,
) -> Result<String, String> {
    if let Some(parent) = output_path.parent() {
        fs::create_dir_all(parent)
            .map_err(|e| format!("Failed creating export directory: {e}"))?;
    }

    let mods_dir = instance_dir.join("mods");
    let mut mod_hashes: Vec<(String, PathBuf, String)> = Vec::new();
    if mods_dir.is_dir() {
        if let Ok(entries) = fs::read_dir(&mods_dir) {
            for entry in entries.flatten() {
                let p = entry.path();
                if !p.is_file() {
                    continue;
                }
                let fname = entry.file_name().to_string_lossy().to_string();
                let lower = fname.to_ascii_lowercase();
                if !lower.ends_with(".jar") {
                    continue;
                }
                if let Ok(h) = sha1_hex_file(&p) {
                    mod_hashes.push((fname, p, h));
                }
            }
        }
    }

    let hashes_only: Vec<String> = mod_hashes
        .iter()
        .filter(|(n, _, _)| !n.to_ascii_lowercase().starts_with("starclient"))
        .map(|(_, _, h)| h.clone())
        .collect();

    let resolved: HashMap<String, LookupVersionResp> = if hashes_only.is_empty() {
        HashMap::new()
    } else {
        let req = VersionFilesLookupReq {
            hashes: &hashes_only,
            algorithm: "sha1",
        };
        match client
            .post("https://api.modrinth.com/v2/version_files")
            .json(&req)
            .send()
            .await
        {
            Ok(resp) => match resp.error_for_status() {
                Ok(ok_resp) => ok_resp.json().await.unwrap_or_default(),
                Err(_) => HashMap::new(),
            },
            Err(_) => HashMap::new(),
        }
    };

    let mut index_files: Vec<Value> = Vec::new();
    let mut override_mods: Vec<(String, PathBuf)> = Vec::new();

    for (fname, path, sha1) in mod_hashes {
        let is_starclient = fname.to_ascii_lowercase().starts_with("starclient");
        if !is_starclient {
            if let Some(ver) = resolved.get(&sha1) {
                if let Some(f) = ver.files.iter().find(|f| f.primary).or_else(|| ver.files.first()) {
                    let sha512 = f
                        .hashes
                        .as_ref()
                        .and_then(|h| h.sha512.clone())
                        .unwrap_or_default();
                    let f_sha1 = f
                        .hashes
                        .as_ref()
                        .and_then(|h| h.sha1.clone())
                        .unwrap_or_else(|| sha1.clone());
                    let mut hashes_obj = serde_json::Map::new();
                    hashes_obj.insert("sha1".to_string(), Value::String(f_sha1));
                    if !sha512.is_empty() {
                        hashes_obj.insert("sha512".to_string(), Value::String(sha512));
                    }
                    index_files.push(serde_json::json!({
                        "path": format!("mods/{fname}"),
                        "hashes": Value::Object(hashes_obj),
                        "env": { "client": "required", "server": "optional" },
                        "downloads": [f.url],
                        "fileSize": f.size
                    }));
                    continue;
                }
            }
        }
        override_mods.push((fname, path));
    }

    let index_json = serde_json::json!({
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": "1.0.0",
        "name": profile.name,
        "summary": format!("Star Client profile export for MC {}", profile.mc_version),
        "files": index_files,
        "dependencies": {
            "minecraft": profile.mc_version,
            "fabric-loader": profile.fabric_version
        }
    });

    let out_file = fs::File::create(output_path)
        .map_err(|e| format!("Failed creating {}: {e}", output_path.display()))?;
    let mut zip = ZipWriter::new(out_file);
    let options = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated);

    let idx_bytes = serde_json::to_vec_pretty(&index_json)
        .map_err(|e| format!("Failed serializing modrinth.index.json: {e}"))?;
    zip.start_file("modrinth.index.json", options)
        .map_err(|e| format!("Failed writing modrinth.index.json: {e}"))?;
    zip.write_all(&idx_bytes)
        .map_err(|e| format!("Failed writing modrinth.index.json: {e}"))?;

    for (fname, path) in override_mods {
        let entry_path = format!("overrides/mods/{fname}");
        let bytes = fs::read(&path)
            .map_err(|e| format!("Failed reading {}: {e}", path.display()))?;
        zip.start_file(&entry_path, options)
            .map_err(|e| format!("Failed starting {entry_path}: {e}"))?;
        zip.write_all(&bytes)
            .map_err(|e| format!("Failed writing {entry_path}: {e}"))?;
    }

    let sc_cfg = instance_dir.join("config").join("starclient").join("client_config.json");
    if sc_cfg.is_file() {
        let bytes = fs::read(&sc_cfg)
            .map_err(|e| format!("Failed reading client_config.json: {e}"))?;
        zip.start_file("overrides/config/starclient/client_config.json", options)
            .map_err(|e| format!("Failed writing client_config.json to zip: {e}"))?;
        zip.write_all(&bytes)
            .map_err(|e| format!("Failed writing client_config.json bytes: {e}"))?;
    }

    let options_txt = instance_dir.join("options.txt");
    if options_txt.is_file() {
        let bytes = fs::read(&options_txt)
            .map_err(|e| format!("Failed reading options.txt: {e}"))?;
        zip.start_file("overrides/options.txt", options)
            .map_err(|e| format!("Failed writing options.txt to zip: {e}"))?;
        zip.write_all(&bytes)
            .map_err(|e| format!("Failed writing options.txt bytes: {e}"))?;
    }

    add_dir_to_mrpack_overrides(&mut zip, &instance_dir.join("resourcepacks"), "overrides/resourcepacks", options)?;
    add_dir_to_mrpack_overrides(&mut zip, &instance_dir.join("shaderpacks"), "overrides/shaderpacks", options)?;

    zip.finish()
        .map_err(|e| format!("Failed finalizing .mrpack archive: {e}"))?;

    Ok(output_path.to_string_lossy().to_string())
}
