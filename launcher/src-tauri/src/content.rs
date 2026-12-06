use std::fs;
use std::path::{Path, PathBuf};

use reqwest::Client;
use serde::Deserialize;

use crate::models::{InstalledContentItem, ModrinthSearchHit};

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
struct ModrinthVersionRaw {
    #[allow(dead_code)]
    id: String,
    version_number: String,
    game_versions: Vec<String>,
    loaders: Vec<String>,
    files: Vec<ModrinthFileRaw>,
}

#[derive(Deserialize)]
struct ModrinthFileRaw {
    url: String,
    filename: String,
    primary: bool,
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
    let sub = kind_subdir(kind)?;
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

    let is_mod = kind == "mods";
    let mc = mc_version.trim();

    let chosen = versions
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
        .ok_or_else(|| format!("No compatible release found for {project_id} on MC {mc}"))?;

    let file = chosen
        .files
        .iter()
        .find(|f| f.primary)
        .or_else(|| chosen.files.first())
        .ok_or_else(|| format!("Version {} has no downloadable files", chosen.version_number))?;

    let dest_dir = profile_dir.join(sub);
    fs::create_dir_all(&dest_dir)
        .map_err(|e| format!("Failed creating {sub} folder: {e}"))?;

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

    let dest = dest_dir.join(&file.filename);
    fs::write(&dest, &bytes)
        .map_err(|e| format!("Failed saving {}: {e}", file.filename))?;

    Ok(file.filename.clone())
}
