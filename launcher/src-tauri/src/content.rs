use std::collections::{HashMap, HashSet, VecDeque};
use std::fs;
use std::io::{Cursor, Read};
use std::path::{Path, PathBuf};

use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use sha1::{Digest, Sha1};
use zip::ZipArchive;

use crate::models::{
    InstalledContentItem, ModBatchUpdateResult, ModCompatIssue, ModCompatibilityReport,
    ModInstallResult, ModUpdateEntry, ModrinthSearchHit, PerformancePackResult,
};

fn kind_subdir(kind: &str) -> Result<&'static str, String> {
    match kind {
        "mods" => Ok("mods"),
        "resourcepacks" => Ok("resourcepacks"),
        "shaderpacks" => Ok("shaderpacks"),
        _ => Err(format!("Unsupported content kind: {kind}")),
    }
}

pub fn list_installed_content(profile_dir: &Path, kind: &str) -> Result<Vec<InstalledContentItem>, String> {
    let dir = profile_dir.join(kind_subdir(kind)?);
    if !dir.is_dir() {
        return Ok(Vec::new());
    }

    let mut items = Vec::new();
    for entry in fs::read_dir(&dir)
        .map_err(|e| format!("Failed reading {}: {e}", dir.display()))?
        .flatten()
    {
        let p = entry.path();
        let name = entry.file_name().to_string_lossy().to_string();
        if name.starts_with('.') {
            continue;
        }
        let lower = name.to_ascii_lowercase();
        let valid = if kind == "mods" {
            p.is_file() && (lower.ends_with(".jar") || lower.ends_with(".jar.disabled"))
        } else {
            p.is_dir()
                || lower.ends_with(".zip")
                || lower.ends_with(".zip.disabled")
        };
        if !valid {
            continue;
        }
        let enabled = !lower.ends_with(".disabled");
        let size_bytes = if p.is_file() {
            entry.metadata().map(|m| m.len()).unwrap_or(0)
        } else {
            0
        };

        items.push(InstalledContentItem {
            file_name: name,
            path: p.to_string_lossy().to_string(),
            size_bytes,
            enabled,
        });
    }

    items.sort_by(|a, b| a.file_name.to_ascii_lowercase().cmp(&b.file_name.to_ascii_lowercase()));
    Ok(items)
}

pub fn toggle_content_item(profile_dir: &Path, path_str: &str) -> Result<bool, String> {
    let path = PathBuf::from(path_str);
    if !path.starts_with(profile_dir) {
        return Err("Refusing to toggle file outside profile directory".to_string());
    }
    if !path.exists() {
        return Err("Item no longer exists".to_string());
    }
    let name = path
        .file_name()
        .ok_or_else(|| "Invalid file path".to_string())?
        .to_string_lossy()
        .to_string();

    let (new_name, now_enabled) = if let Some(stripped) = name.strip_suffix(".disabled") {
        (stripped.to_string(), true)
    } else {
        (format!("{name}.disabled"), false)
    };

    let dest = path.with_file_name(new_name);
    fs::rename(&path, &dest).map_err(|e| format!("Failed renaming content item: {e}"))?;
    Ok(now_enabled)
}

pub fn delete_content_item(profile_dir: &Path, path_str: &str) -> Result<(), String> {
    let path = PathBuf::from(path_str);
    if !path.starts_with(profile_dir) {
        return Err("Refusing to delete file outside profile directory".to_string());
    }
    if path.is_dir() {
        fs::remove_dir_all(&path).map_err(|e| format!("Failed deleting directory: {e}"))
    } else if path.is_file() {
        fs::remove_file(&path).map_err(|e| format!("Failed deleting file: {e}"))
    } else {
        Ok(())
    }
}

pub fn import_content_file(source_path: &Path, profile_dir: &Path, kind: &str) -> Result<String, String> {
    if !source_path.is_file() {
        return Err("Source file does not exist".to_string());
    }
    let sub = kind_subdir(kind)?;
    let dest_dir = profile_dir.join(sub);
    fs::create_dir_all(&dest_dir)
        .map_err(|e| format!("Failed creating {sub} directory: {e}"))?;
    let file_name = source_path
        .file_name()
        .ok_or_else(|| "Invalid source file name".to_string())?
        .to_string_lossy()
        .to_string();
    let dest = dest_dir.join(&file_name);
    fs::copy(source_path, &dest).map_err(|e| format!("Failed copying {file_name}: {e}"))?;
    Ok(file_name)
}

#[derive(Deserialize)]
struct ModrinthSearchResp {
    hits: Vec<ModrinthHitRaw>,
}

#[derive(Deserialize)]
struct ModrinthHitRaw {
    project_id: String,
    slug: String,
    title: String,
    description: String,
    author: String,
    icon_url: Option<String>,
    downloads: u64,
    categories: Vec<String>,
}

#[derive(Deserialize)]
struct ModrinthDependencyRaw {
    project_id: Option<String>,
    version_id: Option<String>,
    dependency_type: String,
}

#[derive(Deserialize)]
struct ModrinthProjectMetaRaw {
    #[allow(dead_code)]
    id: String,
    slug: String,
    #[allow(dead_code)]
    title: String,
}

#[derive(Deserialize)]
struct ModrinthHashesRaw {
    sha1: Option<String>,
}

#[derive(Deserialize)]
struct ModrinthVersionRaw {
    #[allow(dead_code)]
    id: String,
    project_id: Option<String>,
    version_number: String,
    game_versions: Vec<String>,
    loaders: Vec<String>,
    files: Vec<ModrinthFileRaw>,
    #[serde(default)]
    dependencies: Vec<ModrinthDependencyRaw>,
    #[serde(default)]
    changelog: Option<String>,
}

#[derive(Deserialize)]
struct ModrinthFileRaw {
    url: String,
    filename: String,
    primary: bool,
    #[serde(default)]
    hashes: Option<ModrinthHashesRaw>,
}

pub async fn search_modrinth(
    client: &Client,
    query: &str,
    kind: &str,
    mc_version: &str,
    limit: usize,
) -> Result<Vec<ModrinthSearchHit>, String> {
    let project_type = match kind {
        "mods" => "mod",
        "resourcepacks" => "resourcepack",
        "shaderpacks" => "shader",
        _ => return Err(format!("Unsupported content kind: {kind}")),
    };

    let mut facets: Vec<Vec<String>> = vec![vec![format!("project_type:{project_type}")]];
    if !mc_version.trim().is_empty() && kind == "mods" {
        facets.push(vec![format!("versions:{}", mc_version.trim())]);
    }
    if kind == "mods" {
        facets.push(vec!["categories:fabric".to_string()]);
    }

    let facets_json = serde_json::to_string(&facets).map_err(|e| e.to_string())?;
    let lim = limit.clamp(5, 40).to_string();

    let resp: ModrinthSearchResp = client
        .get("https://api.modrinth.com/v2/search")
        .query(&[
            ("query", query.trim()),
            ("facets", &facets_json),
            ("limit", &lim),
            ("index", "downloads"),
        ])
        .send()
        .await
        .map_err(|e| format!("Modrinth search failed: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Modrinth search returned error: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Failed parsing Modrinth search JSON: {e}"))?;

    Ok(resp
        .hits
        .into_iter()
        .map(|h| ModrinthSearchHit {
            project_id: h.project_id,
            slug: h.slug,
            title: h.title,
            description: h.description,
            author: h.author,
            icon_url: h.icon_url,
            downloads: h.downloads,
            categories: h.categories,
        })
        .collect())
}

pub async fn install_modrinth_project(
    client: &Client,
    profile_dir: &Path,
    project_id: &str,
    kind: &str,
    mc_version: &str,
) -> Result<String, String> {
    let res = install_modrinth_project_with_deps(client, profile_dir, project_id, kind, mc_version).await?;
    Ok(res.primary_file)
}

pub(crate) fn read_fabric_mod_json_from_zip<R: Read + std::io::Seek>(archive: &mut ZipArchive<R>) -> Option<Value> {
    let mut entry = archive.by_name("fabric.mod.json").ok()?;
    let mut raw = String::new();
    entry.read_to_string(&mut raw).ok()?;
    serde_json::from_str::<Value>(&raw).ok()
}

fn collect_ids_from_fabric_json(val: &Value, ids: &mut HashSet<String>) {
    if let Some(id) = val.get("id").and_then(|v| v.as_str()) {
        let lower = id.trim().to_ascii_lowercase();
        if !lower.is_empty() {
            ids.insert(lower);
        }
    }
    if let Some(arr) = val.get("provides").and_then(|v| v.as_array()) {
        for item in arr {
            if let Some(s) = item.as_str() {
                let lower = s.trim().to_ascii_lowercase();
                if !lower.is_empty() {
                    ids.insert(lower);
                }
            }
        }
    }
}

pub fn scan_installed_fabric_mod_ids(mods_dir: &Path) -> HashSet<String> {
    let mut ids = HashSet::new();
    let Ok(entries) = fs::read_dir(mods_dir) else {
        return ids;
    };
    for entry in entries.flatten() {
        let p = entry.path();
        let name = entry.file_name().to_string_lossy().to_ascii_lowercase();
        if !p.is_file() || !name.ends_with(".jar") {
            continue;
        }
        let Ok(file) = fs::File::open(&p) else {
            continue;
        };
        let Ok(mut zip) = ZipArchive::new(file) else {
            continue;
        };
        if let Some(val) = read_fabric_mod_json_from_zip(&mut zip) {
            collect_ids_from_fabric_json(&val, &mut ids);
        }
        // Also collect nested META-INF/jars/*.jar IDs
        let nested_names: Vec<String> = (0..zip.len())
            .filter_map(|i| zip.by_index(i).ok().map(|e| e.name().to_string()))
            .filter(|n| n.starts_with("META-INF/jars/") && n.to_ascii_lowercase().ends_with(".jar"))
            .collect();
        for n in nested_names {
            if let Ok(mut ne) = zip.by_name(&n) {
                let mut buf = Vec::new();
                if ne.read_to_end(&mut buf).is_ok() {
                    if let Ok(mut nzip) = ZipArchive::new(Cursor::new(buf)) {
                        if let Some(nval) = read_fabric_mod_json_from_zip(&mut nzip) {
                            collect_ids_from_fabric_json(&nval, &mut ids);
                        }
                    }
                }
            }
        }
    }
    ids
}

fn select_compatible_modrinth_version<'a>(
    versions: &'a [ModrinthVersionRaw],
    is_mod: bool,
    mc_version: &str,
) -> Option<&'a ModrinthVersionRaw> {
    let mc = mc_version.trim();
    versions
        .iter()
        .find(|v| {
            let ver_ok = mc.is_empty() || v.game_versions.iter().any(|g| g == mc);
            let loader_ok = !is_mod || v.loaders.iter().any(|l| l.eq_ignore_ascii_case("fabric"));
            ver_ok && loader_ok
        })
        .or_else(|| {
            if !is_mod {
                versions.first()
            } else {
                versions
                    .iter()
                    .find(|v| v.loaders.iter().any(|l| l.eq_ignore_ascii_case("fabric")))
            }
        })
}

async fn download_modrinth_version_file(
    client: &Client,
    dest_dir: &Path,
    chosen: &ModrinthVersionRaw,
) -> Result<(String, PathBuf), String> {
    let file = chosen
        .files
        .iter()
        .find(|f| f.primary)
        .or_else(|| chosen.files.first())
        .ok_or_else(|| format!("Version {} has no downloadable files", chosen.version_number))?;

    fs::create_dir_all(dest_dir)
        .map_err(|e| format!("Failed creating destination folder: {e}"))?;

    let dest = dest_dir.join(&file.filename);
    if dest.is_file() {
        return Ok((file.filename.clone(), dest));
    }

    let bytes = client
        .get(&file.url)
        .send()
        .await
        .map_err(|e| format!("Failed downloading {}: {e}", file.filename))?
        .error_for_status()
        .map_err(|e| format!("Download failed for {}: {e}", file.filename))?
        .bytes()
        .await
        .map_err(|e| format!("Failed reading bytes for {}: {e}", file.filename))?;

    fs::write(&dest, &bytes)
        .map_err(|e| format!("Failed saving {}: {e}", file.filename))?;

    Ok((file.filename.clone(), dest))
}

async fn fetch_project_slug(client: &Client, project_id: &str) -> Option<String> {
    let url = format!("https://api.modrinth.com/v2/project/{project_id}");
    let resp = client.get(&url).send().await.ok()?.error_for_status().ok()?;
    let meta = resp.json::<ModrinthProjectMetaRaw>().await.ok()?;
    Some(meta.slug.to_ascii_lowercase())
}

pub async fn install_modrinth_project_with_deps(
    client: &Client,
    profile_dir: &Path,
    project_id: &str,
    kind: &str,
    mc_version: &str,
) -> Result<ModInstallResult, String> {
    let sub = kind_subdir(kind)?;
    let is_mod = kind == "mods";
    let dest_dir = profile_dir.join(sub);

    let url = format!("https://api.modrinth.com/v2/project/{project_id}/version");
    let versions: Vec<ModrinthVersionRaw> = client
        .get(&url)
        .send()
        .await
        .map_err(|e| format!("Failed fetching versions for {project_id}: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Modrinth version API error: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Invalid Modrinth versions JSON: {e}"))?;

    let mc = mc_version.trim();
    let chosen = select_compatible_modrinth_version(&versions, is_mod, mc)
        .ok_or_else(|| format!("No compatible release found for {project_id} on MC {mc}"))?;

    let (primary_file, _) = download_modrinth_version_file(client, &dest_dir, chosen).await?;

    if !is_mod {
        return Ok(ModInstallResult {
            primary_file,
            installed_dependencies: Vec::new(),
            skipped_dependencies: Vec::new(),
        });
    }

    let mut installed_ids = scan_installed_fabric_mod_ids(&dest_dir);
    let mut visited: HashSet<String> = HashSet::new();
    visited.insert(project_id.to_string());

    let mut queue: VecDeque<(Option<String>, Option<String>, usize)> = VecDeque::new();
    for dep in &chosen.dependencies {
        if dep.dependency_type.eq_ignore_ascii_case("required") {
            queue.push_back((dep.project_id.clone(), dep.version_id.clone(), 1));
        }
    }

    let mut installed_dependencies: Vec<String> = Vec::new();
    let mut skipped_dependencies: Vec<String> = Vec::new();

    while let Some((dep_pid_opt, dep_vid_opt, depth)) = queue.pop_front() {
        if depth > 4 {
            continue;
        }
        let dep_pid = match dep_pid_opt {
            Some(pid) if !pid.is_empty() => pid,
            _ => {
                if let Some(vid) = dep_vid_opt {
                    let v_url = format!("https://api.modrinth.com/v2/version/{vid}");
                    if let Ok(resp) = client.get(&v_url).send().await {
                        if let Ok(ok_resp) = resp.error_for_status() {
                            if let Ok(vraw) = ok_resp.json::<ModrinthVersionRaw>().await {
                                if let Some(pid) = vraw.project_id.clone() {
                                    pid
                                } else {
                                    continue;
                                }
                            } else {
                                continue;
                            }
                        } else {
                            continue;
                        }
                    } else {
                        continue;
                    }
                } else {
                    continue;
                }
            }
        };

        if !visited.insert(dep_pid.clone()) {
            continue;
        }

        if let Some(slug) = fetch_project_slug(client, &dep_pid).await {
            let slug_under = slug.replace('-', "_");
            if installed_ids.contains(&slug) || installed_ids.contains(&slug_under) {
                skipped_dependencies.push(slug);
                continue;
            }
        }

        let dep_url = format!("https://api.modrinth.com/v2/project/{dep_pid}/version");
        let Ok(resp) = client.get(&dep_url).send().await else {
            continue;
        };
        let Ok(ok_resp) = resp.error_for_status() else {
            continue;
        };
        let Ok(dep_versions) = ok_resp.json::<Vec<ModrinthVersionRaw>>().await else {
            continue;
        };
        let Some(dep_chosen) = select_compatible_modrinth_version(&dep_versions, true, mc) else {
            continue;
        };
        let Some(dep_file) = dep_chosen
            .files
            .iter()
            .find(|f| f.primary)
            .or_else(|| dep_chosen.files.first())
        else {
            continue;
        };

        if dest_dir.join(&dep_file.filename).is_file() {
            skipped_dependencies.push(dep_file.filename.clone());
            continue;
        }

        match download_modrinth_version_file(client, &dest_dir, dep_chosen).await {
            Ok((dep_name, dep_path)) => {
                if let Ok(file) = fs::File::open(&dep_path) {
                    if let Ok(mut zip) = ZipArchive::new(file) {
                        if let Some(val) = read_fabric_mod_json_from_zip(&mut zip) {
                            collect_ids_from_fabric_json(&val, &mut installed_ids);
                        }
                    }
                }
                installed_dependencies.push(dep_name);
                for sub_dep in &dep_chosen.dependencies {
                    if sub_dep.dependency_type.eq_ignore_ascii_case("required") {
                        queue.push_back((sub_dep.project_id.clone(), sub_dep.version_id.clone(), depth + 1));
                    }
                }
            }
            Err(_) => {}
        }
    }

    Ok(ModInstallResult {
        primary_file,
        installed_dependencies,
        skipped_dependencies,
    })
}

pub fn sha1_hex_file(path: &Path) -> Result<String, String> {
    let bytes = fs::read(path).map_err(|e| format!("Failed reading {}: {e}", path.display()))?;
    let mut hasher = Sha1::new();
    hasher.update(&bytes);
    Ok(hex::encode(hasher.finalize()))
}

#[derive(Serialize)]
struct ModrinthBatchUpdateReq<'a> {
    hashes: &'a [String],
    algorithm: &'static str,
    loaders: [&'static str; 1],
    game_versions: [&'a str; 1],
}

pub async fn check_mod_updates(
    client: &Client,
    profile_dir: &Path,
    mc_version: &str,
) -> Result<Vec<ModUpdateEntry>, String> {
    let mods_dir = profile_dir.join("mods");
    if !mods_dir.is_dir() {
        return Ok(Vec::new());
    }

    struct LocalModFile {
        file_name: String,
        sha1: String,
        friendly_name: String,
        current_version: String,
    }

    let mut local_mods: Vec<LocalModFile> = Vec::new();
    let Ok(entries) = fs::read_dir(&mods_dir) else {
        return Ok(Vec::new());
    };

    for entry in entries.flatten() {
        let p = entry.path();
        if !p.is_file() {
            continue;
        }
        let file_name = entry.file_name().to_string_lossy().to_string();
        let lower = file_name.to_ascii_lowercase();
        if !lower.ends_with(".jar") || lower.starts_with("starclient") {
            continue;
        }
        let Ok(hash) = sha1_hex_file(&p) else {
            continue;
        };
        let mut friendly_name = file_name.clone();
        let mut current_version = "?".to_string();
        if let Ok(file) = fs::File::open(&p) {
            if let Ok(mut zip) = ZipArchive::new(file) {
                if let Some(val) = read_fabric_mod_json_from_zip(&mut zip) {
                    if let Some(n) = val.get("name").and_then(|v| v.as_str()) {
                        if !n.trim().is_empty() {
                            friendly_name = n.trim().to_string();
                        }
                    }
                    if let Some(v) = val.get("version").and_then(|v| v.as_str()) {
                        current_version = v.trim().to_string();
                    }
                }
            }
        }
        local_mods.push(LocalModFile {
            file_name,
            sha1: hash,
            friendly_name,
            current_version,
        });
    }

    if local_mods.is_empty() {
        return Ok(Vec::new());
    }

    let hashes: Vec<String> = local_mods.iter().map(|m| m.sha1.clone()).collect();
    let req_body = ModrinthBatchUpdateReq {
        hashes: &hashes,
        algorithm: "sha1",
        loaders: ["fabric"],
        game_versions: [mc_version.trim()],
    };

    let map: HashMap<String, ModrinthVersionRaw> = client
        .post("https://api.modrinth.com/v2/version_files/update")
        .json(&req_body)
        .send()
        .await
        .map_err(|e| format!("Failed checking Modrinth updates: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Modrinth update check returned error: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Invalid Modrinth update JSON: {e}"))?;

    let mut updates = Vec::new();
    for lm in local_mods {
        let Some(latest) = map.get(&lm.sha1) else {
            continue;
        };
        let Some(latest_file) = latest
            .files
            .iter()
            .find(|f| f.primary)
            .or_else(|| latest.files.first())
        else {
            continue;
        };
        let remote_sha1 = latest_file
            .hashes
            .as_ref()
            .and_then(|h| h.sha1.as_deref())
            .unwrap_or("");
        if remote_sha1.eq_ignore_ascii_case(&lm.sha1) && latest_file.filename == lm.file_name {
            continue;
        }
        if remote_sha1.eq_ignore_ascii_case(&lm.sha1) {
            continue;
        }
        updates.push(ModUpdateEntry {
            file_name: lm.file_name,
            project_id: latest.project_id.clone().unwrap_or_default(),
            project_name: lm.friendly_name,
            current_version: lm.current_version,
            latest_version: latest.version_number.clone(),
            latest_file_name: latest_file.filename.clone(),
            download_url: latest_file.url.clone(),
            changelog: latest.changelog.clone().unwrap_or_default(),
        });
    }

    updates.sort_by(|a, b| a.project_name.to_ascii_lowercase().cmp(&b.project_name.to_ascii_lowercase()));
    Ok(updates)
}

pub async fn apply_mod_updates(
    client: &Client,
    profile_dir: &Path,
    updates: Vec<ModUpdateEntry>,
) -> Result<ModBatchUpdateResult, String> {
    let mods_dir = profile_dir.join("mods");
    fs::create_dir_all(&mods_dir)
        .map_err(|e| format!("Failed preparing mods folder: {e}"))?;

    let mut updated = Vec::new();
    let mut failed = Vec::new();

    for entry in updates {
        let new_name = Path::new(&entry.latest_file_name)
            .file_name()
            .and_then(|s| s.to_str())
            .unwrap_or(&entry.latest_file_name)
            .to_string();
        let old_name = Path::new(&entry.file_name)
            .file_name()
            .and_then(|s| s.to_str())
            .unwrap_or(&entry.file_name)
            .to_string();

        let resp = match client.get(&entry.download_url).send().await {
            Ok(r) => match r.error_for_status() {
                Ok(ok) => ok,
                Err(e) => {
                    failed.push(format!("{} ({})", entry.project_name, e));
                    continue;
                }
            },
            Err(e) => {
                failed.push(format!("{} ({})", entry.project_name, e));
                continue;
            }
        };

        let bytes = match resp.bytes().await {
            Ok(b) => b,
            Err(e) => {
                failed.push(format!("{} ({})", entry.project_name, e));
                continue;
            }
        };

        let dest = mods_dir.join(&new_name);
        if let Err(e) = fs::write(&dest, &bytes) {
            failed.push(format!("{} ({})", entry.project_name, e));
            continue;
        }

        if old_name != new_name {
            let old_path = mods_dir.join(&old_name);
            if old_path.is_file() {
                let _ = fs::remove_file(&old_path);
            }
        }
        updated.push(new_name);
    }

    Ok(ModBatchUpdateResult { updated, failed })
}

pub async fn install_performance_pack(
    client: &Client,
    profile_dir: &Path,
    mc_version: &str,
) -> Result<PerformancePackResult, String> {
    let mods_dir = profile_dir.join("mods");
    fs::create_dir_all(&mods_dir)
        .map_err(|e| format!("Failed creating mods directory: {e}"))?;

    const PERF_PACK: [(&str, &str, &str); 6] = [
        ("P7dR8mSH", "fabric-api", "Fabric API"),
        ("AANobbMI", "sodium", "Sodium"),
        ("gvQqBUqZ", "lithium", "Lithium"),
        ("5ZwdcRci", "immediatelyfast", "ImmediatelyFast"),
        ("uXXizFIs", "ferritecore", "FerriteCore"),
        ("YL57xq9U", "iris", "Iris Shaders"),
    ];

    let mut installed_ids = scan_installed_fabric_mod_ids(&mods_dir);
    let mut installed = Vec::new();
    let mut already_present = Vec::new();
    let mut unavailable = Vec::new();
    let mut failed = Vec::new();

    for (project_id, mod_id, label) in PERF_PACK {
        if installed_ids.contains(mod_id) {
            already_present.push(label.to_string());
            continue;
        }
        match install_modrinth_project_with_deps(client, profile_dir, project_id, "mods", mc_version).await {
            Ok(res) => {
                installed.push(format!("{} ({})", label, res.primary_file));
                installed_ids = scan_installed_fabric_mod_ids(&mods_dir);
            }
            Err(err) => {
                if err.contains("No compatible release") {
                    unavailable.push(format!("{} (no MC {} build)", label, mc_version));
                } else {
                    failed.push(format!("{}: {}", label, err));
                }
            }
        }
    }

    Ok(PerformancePackResult {
        installed,
        already_present,
        unavailable,
        failed,
    })
}

#[derive(Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
struct SemVerNum {
    major: u64,
    minor: u64,
    patch: u64,
    pre: bool,
}

fn parse_mc_semver(raw: &str) -> Option<(SemVerNum, usize)> {
    let trimmed = raw.trim().split(['+']).next()?.trim();
    if trimmed.is_empty() {
        return None;
    }
    let (core, is_pre) = match trimmed.split_once('-') {
        Some((a, _)) => (a, true),
        None => (trimmed, false),
    };
    let mut parts = core.split('.');
    let major: u64 = parts.next()?.parse().ok()?;
    let minor_str = parts.next();
    let patch_str = parts.next();

    let mut specificity = 1usize;
    let minor = match minor_str {
        Some(s) if s == "x" || s == "X" || s == "*" => 0,
        Some(s) => {
            specificity = 2;
            s.parse().ok()?
        }
        None => 0,
    };
    let patch = match patch_str {
        Some(s) if s == "x" || s == "X" || s == "*" => 0,
        Some(s) => {
            specificity = 3;
            s.parse().ok()?
        }
        None => 0,
    };
    Some((
        SemVerNum {
            major,
            minor,
            patch,
            pre: is_pre,
        },
        specificity,
    ))
}

fn matches_single_predicate(actual: &str, pred: &str) -> bool {
    let p = pred.trim();
    if p.is_empty() || p == "*" || p == "x" || p == "X" {
        return true;
    }
    let Some((act, _)) = parse_mc_semver(actual) else {
        return true;
    };

    if p.ends_with(".x") || p.ends_with(".*") || p.ends_with(".X") {
        let prefix = &p[..p.len() - 2];
        if let Some((base, spec)) = parse_mc_semver(prefix) {
            return if spec <= 1 {
                act.major == base.major
            } else {
                act.major == base.major && act.minor == base.minor
            };
        }
    }

    if let Some(rest) = p.strip_prefix(">=") {
        if let Some((b, _)) = parse_mc_semver(rest) {
            return (act.major, act.minor, act.patch) >= (b.major, b.minor, b.patch);
        }
    } else if let Some(rest) = p.strip_prefix("<=") {
        if let Some((b, _)) = parse_mc_semver(rest) {
            return (act.major, act.minor, act.patch) <= (b.major, b.minor, b.patch);
        }
    } else if let Some(rest) = p.strip_prefix('>') {
        if let Some((b, _)) = parse_mc_semver(rest) {
            return (act.major, act.minor, act.patch) > (b.major, b.minor, b.patch);
        }
    } else if let Some(rest) = p.strip_prefix('<') {
        if let Some((b, _)) = parse_mc_semver(rest) {
            return (act.major, act.minor, act.patch) < (b.major, b.minor, b.patch);
        }
    } else if let Some(rest) = p.strip_prefix('~') {
        if let Some((b, spec)) = parse_mc_semver(rest) {
            if spec <= 1 {
                return act.major == b.major && (act.minor, act.patch) >= (b.minor, b.patch);
            }
            return act.major == b.major && act.minor == b.minor && act.patch >= b.patch;
        }
    } else if let Some(rest) = p.strip_prefix('^') {
        if let Some((b, _)) = parse_mc_semver(rest) {
            return act.major == b.major && (act.minor, act.patch) >= (b.minor, b.patch);
        }
    } else if let Some(rest) = p.strip_prefix('=') {
        if let Some((b, spec)) = parse_mc_semver(rest) {
            return match spec {
                1 => act.major == b.major,
                2 => act.major == b.major && act.minor == b.minor && (!b.pre || act.pre),
                _ => act.major == b.major && act.minor == b.minor && act.patch == b.patch,
            };
        }
    } else if let Some((b, spec)) = parse_mc_semver(p) {
        return match spec {
            1 => act.major == b.major,
            2 => act.major == b.major && act.minor == b.minor,
            _ => act.major == b.major && act.minor == b.minor && act.patch == b.patch,
        };
    }

    true
}

fn matches_fabric_constraint(actual_mc: &str, constraint: &Value) -> (bool, String) {
    let options: Vec<String> = match constraint {
        Value::String(s) => vec![s.clone()],
        Value::Array(arr) => arr
            .iter()
            .filter_map(|v| v.as_str().map(|s| s.to_string()))
            .collect(),
        _ => return (true, "*".to_string()),
    };

    if options.is_empty() {
        return (true, "*".to_string());
    }

    let display = options.join(" || ");
    for opt in &options {
        for or_branch in opt.split("||") {
            let trimmed_branch = or_branch.trim();
            if trimmed_branch.is_empty() {
                continue;
            }
            let all_and_match = trimmed_branch
                .split_whitespace()
                .all(|tok| matches_single_predicate(actual_mc, tok));
            if all_and_match {
                return (true, display);
            }
        }
    }
    (false, display)
}

fn filename_looks_like_different_mc(file_name: &str, mc_version: &str) -> Option<String> {
    let Some((actual_num, _)) = parse_mc_semver(mc_version) else {
        return None;
    };
    let lower = file_name.to_ascii_lowercase();
    for marker in ["+mc", "+26.", "-mc", "-26."] {
        if let Some(pos) = lower.find(marker) {
            let slice = &lower[pos..];
            let digits_start = if marker.ends_with("26.") {
                pos + marker.len() - 3
            } else {
                pos + marker.len()
            };
            let rest = &lower[digits_start..];
            let token: String = rest
                .chars()
                .take_while(|c| c.is_ascii_digit() || *c == '.')
                .collect();
            if let Some((tag_num, spec)) = parse_mc_semver(&token) {
                if spec >= 2 && (tag_num.major, tag_num.minor) != (actual_num.major, actual_num.minor) {
                    let _ = slice;
                    return Some(format!("{}.{}", tag_num.major, tag_num.minor));
                }
            }
        }
    }
    None
}

pub fn inspect_profile_mod_compatibility(
    profile_dir: &Path,
    mc_version: &str,
) -> Result<ModCompatibilityReport, String> {
    let mods_dir = profile_dir.join("mods");
    let mc = mc_version.trim();
    if !mods_dir.is_dir() {
        return Ok(ModCompatibilityReport {
            mc_version: mc.to_string(),
            checked_jars: 0,
            issues: Vec::new(),
        });
    }

    struct ScannedModMeta {
        jar_file_name: String,
        nested_jar: Option<String>,
        mod_id: String,
        mod_name: String,
        mod_version: String,
        depends: serde_json::Map<String, Value>,
    }

    let mut installed_ids = scan_installed_fabric_mod_ids(&mods_dir);
    for builtin in [
        "minecraft",
        "java",
        "fabricloader",
        "fabric-loader",
        "fabric",
        "mixinextras",
    ] {
        installed_ids.insert(builtin.to_string());
    }

    let mut scanned: Vec<ScannedModMeta> = Vec::new();
    let mut checked_jars = 0usize;

    let Ok(entries) = fs::read_dir(&mods_dir) else {
        return Ok(ModCompatibilityReport {
            mc_version: mc.to_string(),
            checked_jars: 0,
            issues: Vec::new(),
        });
    };

    for entry in entries.flatten() {
        let p = entry.path();
        if !p.is_file() {
            continue;
        }
        let jar_name = entry.file_name().to_string_lossy().to_string();
        if !jar_name.to_ascii_lowercase().ends_with(".jar") {
            continue;
        }
        checked_jars += 1;

        let Ok(file) = fs::File::open(&p) else {
            continue;
        };
        let Ok(mut zip) = ZipArchive::new(file) else {
            continue;
        };

        if let Some(val) = read_fabric_mod_json_from_zip(&mut zip) {
            let mod_id = val
                .get("id")
                .and_then(|v| v.as_str())
                .unwrap_or(&jar_name)
                .to_string();
            let mod_name = val
                .get("name")
                .and_then(|v| v.as_str())
                .unwrap_or(&mod_id)
                .to_string();
            let mod_version = val
                .get("version")
                .and_then(|v| v.as_str())
                .unwrap_or("?")
                .to_string();
            let depends = val
                .get("depends")
                .and_then(|v| v.as_object())
                .cloned()
                .unwrap_or_default();
            scanned.push(ScannedModMeta {
                jar_file_name: jar_name.clone(),
                nested_jar: None,
                mod_id,
                mod_name,
                mod_version,
                depends,
            });
        }

        let nested_names: Vec<String> = (0..zip.len())
            .filter_map(|i| zip.by_index(i).ok().map(|e| e.name().to_string()))
            .filter(|n| n.starts_with("META-INF/jars/") && n.to_ascii_lowercase().ends_with(".jar"))
            .collect();
        for n in nested_names {
            if let Ok(mut ne) = zip.by_name(&n) {
                let mut buf = Vec::new();
                if ne.read_to_end(&mut buf).is_ok() {
                    if let Ok(mut nzip) = ZipArchive::new(Cursor::new(buf)) {
                        if let Some(nval) = read_fabric_mod_json_from_zip(&mut nzip) {
                            let mod_id = nval
                                .get("id")
                                .and_then(|v| v.as_str())
                                .unwrap_or(&n)
                                .to_string();
                            let mod_name = nval
                                .get("name")
                                .and_then(|v| v.as_str())
                                .unwrap_or(&mod_id)
                                .to_string();
                            let mod_version = nval
                                .get("version")
                                .and_then(|v| v.as_str())
                                .unwrap_or("?")
                                .to_string();
                            let depends = nval
                                .get("depends")
                                .and_then(|v| v.as_object())
                                .cloned()
                                .unwrap_or_default();
                            scanned.push(ScannedModMeta {
                                jar_file_name: jar_name.clone(),
                                nested_jar: Some(
                                    Path::new(&n)
                                        .file_name()
                                        .and_then(|s| s.to_str())
                                        .unwrap_or(&n)
                                        .to_string(),
                                ),
                                mod_id,
                                mod_name,
                                mod_version,
                                depends,
                            });
                        }
                    }
                }
            }
        }
    }

    let mut issues: Vec<ModCompatIssue> = Vec::new();
    let mut seen_keys: HashSet<String> = HashSet::new();

    for meta in scanned {
        let mut mc_declared_match = false;
        if let Some(mc_dep) = meta.depends.get("minecraft") {
            let (ok, constraint_str) = matches_fabric_constraint(mc, mc_dep);
            if ok {
                mc_declared_match = true;
            } else {
                let reason = if let Some(ref nested) = meta.nested_jar {
                    format!(
                        "Bundled dependency {nested} ({}) targets Minecraft {constraint_str}, incompatible with {mc}",
                        meta.mod_version
                    )
                } else {
                    format!("Requires Minecraft {constraint_str} (profile is MC {mc})")
                };
                let dedup = format!("{}|{}|mc", meta.jar_file_name, meta.mod_id);
                if seen_keys.insert(dedup) {
                    issues.push(ModCompatIssue {
                        severity: "error".to_string(),
                        jar_file_name: meta.jar_file_name.clone(),
                        mod_id: meta.mod_id.clone(),
                        mod_name: meta.mod_name.clone(),
                        mod_version: meta.mod_version.clone(),
                        nested_jar: meta.nested_jar.clone(),
                        required_constraint: constraint_str,
                        reason,
                        can_disable: true,
                    });
                }
            }
        }

        if meta.nested_jar.is_none() && !mc_declared_match {
            if let Some(tag_series) = filename_looks_like_different_mc(&meta.jar_file_name, mc) {
                let dedup = format!("{}|{}|tag", meta.jar_file_name, meta.mod_id);
                if seen_keys.insert(dedup) {
                    issues.push(ModCompatIssue {
                        severity: "warning".to_string(),
                        jar_file_name: meta.jar_file_name.clone(),
                        mod_id: meta.mod_id.clone(),
                        mod_name: meta.mod_name.clone(),
                        mod_version: meta.mod_version.clone(),
                        nested_jar: None,
                        required_constraint: tag_series.clone(),
                        reason: format!(
                            "Filename appears targeted at MC {tag_series} while profile is MC {mc}"
                        ),
                        can_disable: true,
                    });
                }
            }
        }

        if meta.nested_jar.is_none() {
            for (dep_id, _) in &meta.depends {
                let dep_lower = dep_id.trim().to_ascii_lowercase();
                if dep_lower.is_empty()
                    || dep_lower == "minecraft"
                    || dep_lower == "java"
                    || dep_lower == "fabricloader"
                    || dep_lower == "fabric-loader"
                    || dep_lower == "fabric"
                    || dep_lower.starts_with("org_")
                    || dep_lower.starts_with("com_")
                    || dep_lower.starts_with("io_")
                {
                    continue;
                }
                // Check exact match or hyphen/underscore match
                let dep_alt = dep_lower.replace('_', "-");
                let has_dep = installed_ids.contains(&dep_lower)
                    || installed_ids.contains(&dep_alt)
                    || (dep_lower == "fabric-api" && installed_ids.contains("fabric"));
                if !has_dep {
                    let dedup = format!("{}|missing|{}", meta.jar_file_name, dep_lower);
                    if seen_keys.insert(dedup) {
                        issues.push(ModCompatIssue {
                            severity: "warning".to_string(),
                            jar_file_name: meta.jar_file_name.clone(),
                            mod_id: meta.mod_id.clone(),
                            mod_name: meta.mod_name.clone(),
                            mod_version: meta.mod_version.clone(),
                            nested_jar: None,
                            required_constraint: dep_id.clone(),
                            reason: format!("Requires missing dependency '{dep_id}'"),
                            can_disable: false,
                        });
                    }
                }
            }
        }
    }

    issues.sort_by(|a, b| {
        let a_err = a.severity == "error";
        let b_err = b.severity == "error";
        b_err
            .cmp(&a_err)
            .then_with(|| a.jar_file_name.cmp(&b.jar_file_name))
    });

    Ok(ModCompatibilityReport {
        mc_version: mc.to_string(),
        checked_jars,
        issues,
    })
}
