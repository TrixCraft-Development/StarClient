use std::collections::{HashMap, HashSet, VecDeque};
use std::fs;
use std::io::{Read, Write};
use std::path::{Component, Path};

use futures::stream::{self, StreamExt};
use reqwest::Client;
use serde::Deserialize;
use serde_json::{json, Value};
use zip::ZipArchive;

use crate::models::{
    CurseForgeInstallResult, CurseForgeModpackImportResult, CurseForgeSearchHit, GcPreset,
    LauncherSettings, Profile, RestrictedModInfo,
};
use crate::storage::{is_starclient_compatible, unique_profile_id};
use crate::versions::fetch_fabric_loaders;

const CF_API_BASE: &str = "https://api.curseforge.com/v1";
const CF_GAME_MINECRAFT: u32 = 432;
const CF_LOADER_FABRIC: u32 = 4;

fn cf_class_id(kind: &str) -> Result<u32, String> {
    match kind {
        "mods" => Ok(6),
        "resourcepacks" => Ok(12),
        "shaderpacks" => Ok(6552),
        _ => Err(format!("Unsupported content kind for CurseForge: {kind}")),
    }
}

pub fn resolve_curseforge_api_key(settings: &LauncherSettings) -> Option<String> {
    if let Some(ref key) = settings.curseforge_api_key {
        let trimmed = key.trim();
        if !trimmed.is_empty() {
            return Some(trimmed.to_string());
        }
    }
    if let Ok(val) = std::env::var("STARCLIENT_CURSEFORGE_API_KEY") {
        let trimmed = val.trim();
        if !trimmed.is_empty() {
            return Some(trimmed.to_string());
        }
    }
    if let Ok(val) = std::env::var("CURSEFORGE_API_KEY") {
        let trimmed = val.trim();
        if !trimmed.is_empty() {
            return Some(trimmed.to_string());
        }
    }
    if let Some(compiled) = option_env!("STARCLIENT_CURSEFORGE_API_KEY") {
        let trimmed = compiled.trim();
        if !trimmed.is_empty() {
            return Some(trimmed.to_string());
        }
    }
    None
}

pub fn require_curseforge_api_key(settings: &LauncherSettings) -> Result<String, String> {
    resolve_curseforge_api_key(settings).ok_or_else(|| {
        "No CurseForge API key configured. Paste your Eternal API key in Settings -> CurseForge Integration (or set STARCLIENT_CURSEFORGE_API_KEY).".to_string()
    })
}

fn safe_dest_filename(name: &str) -> String {
    let trimmed = name.trim();
    Path::new(trimmed)
        .file_name()
        .and_then(|s| s.to_str())
        .filter(|s| !s.is_empty())
        .unwrap_or("download.jar")
        .to_string()
}

pub async fn search_curseforge(
    client: &Client,
    api_key: &str,
    query: &str,
    kind: &str,
    mc_version: &str,
) -> Result<Vec<CurseForgeSearchHit>, String> {
    let class_id = cf_class_id(kind)?;
    let mut url = format!(
        "{CF_API_BASE}/mods/search?gameId={CF_GAME_MINECRAFT}&classId={class_id}&sortField=2&sortOrder=desc&pageSize=20"
    );
    let q = query.trim();
    if !q.is_empty() {
        url.push_str(&format!("&searchFilter={}", urlencoding_simple(q)));
    }
    let mc = mc_version.trim();
    if !mc.is_empty() {
        url.push_str(&format!("&gameVersion={}", urlencoding_simple(mc)));
    }
    if kind == "mods" {
        url.push_str(&format!("&modLoaderType={CF_LOADER_FABRIC}"));
    }

    let resp = client
        .get(&url)
        .header("x-api-key", api_key)
        .header("Accept", "application/json")
        .send()
        .await
        .map_err(|e| format!("CurseForge search failed: {e}"))?;

    if !resp.status().is_success() {
        let status = resp.status();
        let body = resp.text().await.unwrap_or_default();
        return Err(format!("CurseForge API returned {status}: {body}"));
    }

    let json: Value = resp
        .json()
        .await
        .map_err(|e| format!("Failed parsing CurseForge response: {e}"))?;

    let mut hits = Vec::new();
    if let Some(arr) = json.get("data").and_then(|v| v.as_array()) {
        for item in arr {
            let project_id = item.get("id").and_then(|v| v.as_u64()).unwrap_or(0);
            if project_id == 0 {
                continue;
            }
            let slug = item
                .get("slug")
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .to_string();
            let title = item
                .get("name")
                .and_then(|v| v.as_str())
                .unwrap_or(&slug)
                .to_string();
            let description = item
                .get("summary")
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .to_string();
            let author = item
                .get("authors")
                .and_then(|v| v.as_array())
                .and_then(|a| a.first())
                .and_then(|a| a.get("name"))
                .and_then(|v| v.as_str())
                .unwrap_or("Unknown")
                .to_string();
            let icon_url = item
                .get("logo")
                .and_then(|l| l.get("thumbnailUrl").or_else(|| l.get("url")))
                .and_then(|v| v.as_str())
                .map(|s| s.to_string());
            let downloads = item
                .get("downloadCount")
                .and_then(|v| v.as_u64())
                .unwrap_or(0);
            let website_url = item
                .get("links")
                .and_then(|l| l.get("websiteUrl"))
                .and_then(|v| v.as_str())
                .map(|s| s.to_string())
                .unwrap_or_else(|| format!("https://www.curseforge.com/minecraft/mc-mods/{slug}"));
            let categories = item
                .get("categories")
                .and_then(|v| v.as_array())
                .map(|arr| {
                    arr.iter()
                        .filter_map(|c| c.get("name").and_then(|n| n.as_str()).map(|s| s.to_string()))
                        .take(4)
                        .collect()
                })
                .unwrap_or_default();

            hits.push(CurseForgeSearchHit {
                project_id,
                slug,
                title,
                description,
                author,
                icon_url,
                downloads,
                website_url,
                categories,
            });
        }
    }
    Ok(hits)
}

#[derive(Debug, Clone, Deserialize)]
struct CfDependency {
    #[serde(rename = "modId")]
    mod_id: u64,
    #[serde(rename = "relationType")]
    relation_type: u32,
}

#[derive(Debug, Clone, Deserialize)]
struct CfFile {
    id: u64,
    #[serde(rename = "modId")]
    mod_id: u64,
    #[serde(rename = "fileName")]
    file_name: String,
    #[serde(rename = "displayName")]
    display_name: Option<String>,
    #[serde(rename = "downloadUrl")]
    download_url: Option<String>,
    #[serde(rename = "releaseType")]
    release_type: Option<u32>,
    #[serde(default)]
    dependencies: Vec<CfDependency>,
}

async fn fetch_cf_mod_meta(client: &Client, api_key: &str, project_id: u64) -> (String, String) {
    let url = format!("{CF_API_BASE}/mods/{project_id}");
    if let Ok(resp) = client
        .get(&url)
        .header("x-api-key", api_key)
        .header("Accept", "application/json")
        .send()
        .await
    {
        if let Ok(val) = resp.json::<Value>().await {
            if let Some(d) = val.get("data") {
                let name = d
                    .get("name")
                    .and_then(|v| v.as_str())
                    .unwrap_or("CurseForge Project")
                    .to_string();
                let web = d
                    .get("links")
                    .and_then(|l| l.get("websiteUrl"))
                    .and_then(|v| v.as_str())
                    .map(|s| s.to_string())
                    .unwrap_or_else(|| format!("https://www.curseforge.com/projects/{project_id}"));
                return (name, web);
            }
        }
    }
    (
        format!("Project #{project_id}"),
        format!("https://www.curseforge.com/projects/{project_id}"),
    )
}

async fn fetch_cf_project_files(
    client: &Client,
    api_key: &str,
    project_id: u64,
    kind: &str,
    mc_version: &str,
) -> Result<Vec<CfFile>, String> {
    let mut url = format!("{CF_API_BASE}/mods/{project_id}/files?pageSize=25");
    let mc = mc_version.trim();
    if !mc.is_empty() {
        url.push_str(&format!("&gameVersion={}", urlencoding_simple(mc)));
    }
    if kind == "mods" {
        url.push_str(&format!("&modLoaderType={CF_LOADER_FABRIC}"));
    }

    let resp = client
        .get(&url)
        .header("x-api-key", api_key)
        .header("Accept", "application/json")
        .send()
        .await
        .map_err(|e| format!("Failed fetching CurseForge files: {e}"))?;

    if !resp.status().is_success() {
        return Err(format!("CurseForge files API returned {}", resp.status()));
    }
    let val: Value = resp
        .json()
        .await
        .map_err(|e| format!("Invalid CurseForge files JSON: {e}"))?;

    let mut files = Vec::new();
    if let Some(arr) = val.get("data").and_then(|v| v.as_array()) {
        for item in arr {
            if let Ok(cf) = serde_json::from_value::<CfFile>(item.clone()) {
                files.push(cf);
            }
        }
    }
    Ok(files)
}

fn pick_best_cf_file(files: &[CfFile]) -> Option<&CfFile> {
    files
        .iter()
        .find(|f| f.release_type == Some(1))
        .or_else(|| files.iter().find(|f| f.release_type == Some(2)))
        .or_else(|| files.first())
}

async fn download_to_path(client: &Client, url: &str, dest: &Path) -> Result<(), String> {
    let resp = client
        .get(url)
        .send()
        .await
        .map_err(|e| format!("Download failed: {e}"))?;
    if !resp.status().is_success() {
        return Err(format!("Download returned HTTP {}", resp.status()));
    }
    let bytes = resp
        .bytes()
        .await
        .map_err(|e| format!("Failed reading download stream: {e}"))?;
    fs::write(dest, &bytes).map_err(|e| format!("Failed writing {}: {e}", dest.display()))?;
    Ok(())
}

pub async fn install_curseforge_project(
    client: &Client,
    api_key: &str,
    profile_dir: &Path,
    project_id: u64,
    kind: &str,
    mc_version: &str,
) -> Result<CurseForgeInstallResult, String> {
    let _ = cf_class_id(kind)?;
    let dest_dir = profile_dir.join(kind);
    fs::create_dir_all(&dest_dir)
        .map_err(|e| format!("Failed creating {}: {e}", dest_dir.display()))?;

    let mut visited: HashSet<u64> = HashSet::new();
    let mut queue: VecDeque<u64> = VecDeque::new();
    visited.insert(project_id);
    queue.push_back(project_id);

    let mut primary_file: Option<String> = None;
    let mut installed_dependencies: Vec<String> = Vec::new();
    let mut restricted_items: Vec<RestrictedModInfo> = Vec::new();

    while let Some(pid) = queue.pop_front() {
        let is_primary = pid == project_id;
        let files = fetch_cf_project_files(client, api_key, pid, kind, mc_version).await?;
        let Some(chosen) = pick_best_cf_file(&files) else {
            if is_primary {
                return Err(format!(
                    "No compatible CurseForge release found for MC {mc_version}"
                ));
            }
            continue;
        };

        let file_name = safe_dest_filename(&chosen.file_name);
        let download_url = chosen
            .download_url
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty());

        let Some(url) = download_url else {
            let (mod_name, web_url) = fetch_cf_mod_meta(client, api_key, pid).await;
            restricted_items.push(RestrictedModInfo {
                name: mod_name,
                file_name,
                website_url: format!("{web_url}/files/{}", chosen.id),
            });
            continue;
        };

        let dest = dest_dir.join(&file_name);
        if !dest.is_file() {
            download_to_path(client, url, &dest).await?;
            if is_primary {
                primary_file = Some(file_name.clone());
            } else {
                installed_dependencies.push(
                    chosen
                        .display_name
                        .clone()
                        .unwrap_or_else(|| file_name.clone()),
                );
            }
        } else if is_primary {
            primary_file = Some(file_name.clone());
        }

        if kind == "mods" {
            for dep in &chosen.dependencies {
                // relationType 3 == RequiredDependency
                if dep.relation_type == 3 && visited.insert(dep.mod_id) {
                    queue.push_back(dep.mod_id);
                }
            }
        }
    }

    Ok(CurseForgeInstallResult {
        primary_file,
        installed_dependencies,
        restricted_items,
    })
}

#[derive(Deserialize)]
struct CfManifestModLoader {
    id: String,
    #[serde(default)]
    primary: bool,
}

#[derive(Deserialize)]
struct CfManifestMinecraft {
    version: String,
    #[serde(rename = "modLoaders", default)]
    mod_loaders: Vec<CfManifestModLoader>,
}

#[derive(Deserialize)]
struct CfManifestFile {
    #[serde(rename = "projectID")]
    project_id: u64,
    #[serde(rename = "fileID")]
    file_id: u64,
    #[serde(default = "default_true_cf")]
    required: bool,
}

fn default_true_cf() -> bool {
    true
}

#[derive(Deserialize)]
struct CfManifest {
    name: Option<String>,
    minecraft: CfManifestMinecraft,
    #[serde(default)]
    files: Vec<CfManifestFile>,
    overrides: Option<String>,
}

pub async fn import_curseforge_zip_profile(
    client: &Client,
    api_key: &str,
    data_dir: &Path,
    existing_ids: &[String],
    zip_path: &Path,
    custom_name: Option<String>,
    default_ram_mb: u32,
    default_gc_preset: GcPreset,
) -> Result<CurseForgeModpackImportResult, String> {
    if !zip_path.is_file() {
        return Err(format!(
            "CurseForge modpack zip not found: {}",
            zip_path.display()
        ));
    }

    let file =
        fs::File::open(zip_path).map_err(|e| format!("Failed opening modpack zip: {e}"))?;
    let mut archive =
        ZipArchive::new(file).map_err(|e| format!("Invalid zip archive: {e}"))?;

    let manifest_raw = {
        let mut entry = archive
            .by_name("manifest.json")
            .map_err(|_| "Zip does not contain a CurseForge manifest.json".to_string())?;
        let mut buf = String::new();
        entry
            .read_to_string(&mut buf)
            .map_err(|e| format!("Failed reading manifest.json: {e}"))?;
        buf
    };

    let manifest: CfManifest = serde_json::from_str(&manifest_raw)
        .map_err(|e| format!("Invalid CurseForge manifest.json: {e}"))?;

    let mc_version = manifest.minecraft.version.trim().to_string();
    let mut fabric_version = manifest
        .minecraft
        .mod_loaders
        .iter()
        .find(|l| l.id.starts_with("fabric-") && l.primary)
        .or_else(|| {
            manifest
                .minecraft
                .mod_loaders
                .iter()
                .find(|l| l.id.starts_with("fabric-"))
        })
        .map(|l| l.id.trim_start_matches("fabric-").to_string())
        .unwrap_or_default();

    if fabric_version.is_empty() {
        if let Ok(loaders) = fetch_fabric_loaders(client, &mc_version).await {
            if let Some(stable) = loaders.iter().find(|l| l.stable).or_else(|| loaders.first()) {
                fabric_version = stable.version.clone();
            }
        }
    }

    let pack_name = custom_name
        .filter(|s| !s.trim().is_empty())
        .or(manifest.name)
        .unwrap_or_else(|| "CurseForge Modpack".to_string());
    let id = unique_profile_id(existing_ids, &pack_name);
    let profile_dir = data_dir.join("instances").join(&id);
    let mods_dir = profile_dir.join("mods");
    fs::create_dir_all(&mods_dir)
        .map_err(|e| format!("Failed creating instance directory: {e}"))?;

    // Extract overrides safely
    let overrides_prefix = manifest
        .overrides
        .unwrap_or_else(|| "overrides".to_string())
        .trim_matches('/')
        .to_string();
    let prefix_with_slash = format!("{overrides_prefix}/");
    for idx in 0..archive.len() {
        let Ok(mut entry) = archive.by_index(idx) else {
            continue;
        };
        if entry.is_dir() {
            continue;
        }
        let name = entry.name().replace('\\', "/");
        let Some(rel) = name.strip_prefix(&prefix_with_slash) else {
            continue;
        };
        let mut clean_rel = std::path::PathBuf::new();
        for comp in Path::new(rel).components() {
            match comp {
                Component::Normal(c) => clean_rel.push(c),
                _ => {
                    clean_rel.clear();
                    break;
                }
            }
        }
        if clean_rel.as_os_str().is_empty() {
            continue;
        }
        let out_path = profile_dir.join(&clean_rel);
        if let Some(parent) = out_path.parent() {
            let _ = fs::create_dir_all(parent);
        }
        if let Ok(mut out_f) = fs::File::create(&out_path) {
            let mut buf = Vec::new();
            if entry.read_to_end(&mut buf).is_ok() {
                let _ = out_f.write_all(&buf);
            }
        }
    }

    // Batch-resolve CurseForge file records
    let file_ids: Vec<u64> = manifest
        .files
        .iter()
        .filter(|f| f.required)
        .map(|f| f.file_id)
        .collect();
    let mut resolved_files: Vec<CfFile> = Vec::new();
    for chunk in file_ids.chunks(50) {
        let body = json!({ "fileIds": chunk });
        let resp = client
            .post(format!("{CF_API_BASE}/mods/files"))
            .header("x-api-key", api_key)
            .header("Accept", "application/json")
            .json(&body)
            .send()
            .await
            .map_err(|e| format!("Failed resolving CurseForge modpack files: {e}"))?;
        if resp.status().is_success() {
            if let Ok(val) = resp.json::<Value>().await {
                if let Some(arr) = val.get("data").and_then(|v| v.as_array()) {
                    for item in arr {
                        if let Ok(cf) = serde_json::from_value::<CfFile>(item.clone()) {
                            resolved_files.push(cf);
                        }
                    }
                }
            }
        }
    }

    let mut project_ids_needed: Vec<u64> = Vec::new();
    for cf in &resolved_files {
        if cf
            .download_url
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .is_none()
        {
            project_ids_needed.push(cf.mod_id);
        }
    }

    let mut mod_meta_map: HashMap<u64, (String, String)> = HashMap::new();
    for pid in project_ids_needed {
        if !mod_meta_map.contains_key(&pid) {
            mod_meta_map.insert(pid, fetch_cf_mod_meta(client, api_key, pid).await);
        }
    }

    let mut restricted_items: Vec<RestrictedModInfo> = Vec::new();
    let mut to_download: Vec<(String, String)> = Vec::new();
    for cf in resolved_files {
        let fname = safe_dest_filename(&cf.file_name);
        if let Some(url) = cf
            .download_url
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
        {
            to_download.push((fname, url.to_string()));
        } else {
            let (mname, murl) = mod_meta_map
                .get(&cf.mod_id)
                .cloned()
                .unwrap_or_else(|| (format!("Project #{}", cf.mod_id), format!("https://www.curseforge.com/projects/{}", cf.mod_id)));
            restricted_items.push(RestrictedModInfo {
                name: mname,
                file_name: fname,
                website_url: format!("{murl}/files/{}", cf.id),
            });
        }
    }

    let mods_dir_clone = mods_dir.clone();
    let client_clone = client.clone();
    let dl_results: Vec<Result<String, String>> = stream::iter(to_download)
        .map(|(fname, url)| {
            let c = client_clone.clone();
            let dest = mods_dir_clone.join(&fname);
            async move {
                download_to_path(&c, &url, &dest).await?;
                Ok(fname)
            }
        })
        .buffer_unordered(8)
        .collect()
        .await;

    let mut installed_count = 0usize;
    let mut failed = Vec::new();
    for res in dl_results {
        match res {
            Ok(_) => installed_count += 1,
            Err(e) => failed.push(e),
        }
    }

    let compat = is_starclient_compatible(&mc_version);
    let profile = Profile {
        id,
        name: pack_name,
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
        dlss_interposer_arg: false,
        imported_from: Some(zip_path.to_string_lossy().to_string()),
        last_played_at: None,
        created_at: chrono::Utc::now().to_rfc3339(),
    };

    Ok(CurseForgeModpackImportResult {
        profile,
        installed_count,
        restricted_items,
        failed,
    })
}

fn urlencoding_simple(s: &str) -> String {
    let mut out = String::with_capacity(s.len() * 2);
    for b in s.bytes() {
        if b.is_ascii_alphanumeric() || matches!(b, b'-' | b'_' | b'.' | b'~') {
            out.push(b as char);
        } else if b == b' ' {
            out.push_str("%20");
        } else {
            out.push_str(&format!("%{b:02X}"));
        }
    }
    out
}
