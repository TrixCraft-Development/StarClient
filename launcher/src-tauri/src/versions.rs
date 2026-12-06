use std::fs;
use std::path::Path;

use reqwest::Client;
use serde::Deserialize;
use serde_json::Value;

use crate::models::{FabricLoaderInfo, McVersionInfo};
use crate::storage::is_starclient_compatible;

const MOJANG_MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

#[derive(Deserialize)]
struct MojangManifest {
    versions: Vec<MojangManifestEntry>,
}

#[derive(Deserialize)]
struct MojangManifestEntry {
    id: String,
    #[serde(rename = "type")]
    version_type: String,
    url: String,
    #[serde(rename = "releaseTime")]
    release_time: String,
}

#[derive(Deserialize)]
struct FabricLoaderApiRow {
    loader: FabricLoaderMeta,
}

#[derive(Deserialize)]
struct FabricLoaderMeta {
    version: String,
    stable: bool,
}

pub async fn fetch_minecraft_versions(
    client: &Client,
    include_snapshots: bool,
) -> Result<Vec<McVersionInfo>, String> {
    let manifest: MojangManifest = client
        .get(MOJANG_MANIFEST_URL)
        .send()
        .await
        .map_err(|e| format!("Failed fetching Mojang manifest: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Mojang manifest returned error: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Failed parsing Mojang manifest: {e}"))?;

    let mut result = Vec::new();
    let mut snapshot_count = 0usize;

    for v in manifest.versions {
        let is_release = v.version_type == "release";
        let is_star_compat = is_starclient_compatible(&v.id);

        if is_release || is_star_compat {
            result.push(McVersionInfo {
                star_client_compatible: is_star_compat,
                id: v.id,
                version_type: v.version_type,
                url: v.url,
                release_time: v.release_time,
            });
        } else if include_snapshots && snapshot_count < 60 {
            snapshot_count += 1;
            result.push(McVersionInfo {
                star_client_compatible: is_star_compat,
                id: v.id,
                version_type: v.version_type,
                url: v.url,
                release_time: v.release_time,
            });
        }
    }

    Ok(result)
}

pub async fn fetch_fabric_loaders(
    client: &Client,
    mc_version: &str,
) -> Result<Vec<FabricLoaderInfo>, String> {
    let url = format!("https://meta.fabricmc.net/v2/versions/loader/{mc_version}");
    let rows: Vec<FabricLoaderApiRow> = client
        .get(&url)
        .send()
        .await
        .map_err(|e| format!("Failed fetching Fabric loaders for {mc_version}: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Fabric Meta API error for {mc_version}: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Failed parsing Fabric loaders JSON: {e}"))?;

    Ok(rows
        .into_iter()
        .take(30)
        .map(|row| FabricLoaderInfo {
            version: row.loader.version,
            stable: row.loader.stable,
        })
        .collect())
}

pub async fn ensure_mojang_version_json(
    client: &Client,
    data_dir: &Path,
    mc_version: &str,
) -> Result<Value, String> {
    let version_dir = data_dir.join("versions").join(mc_version);
    fs::create_dir_all(&version_dir)
        .map_err(|e| format!("Failed creating versions/{mc_version}: {e}"))?;
    let json_path = version_dir.join(format!("{mc_version}.json"));

    if json_path.is_file() {
        if let Ok(raw) = fs::read_to_string(&json_path) {
            if let Ok(parsed) = serde_json::from_str::<Value>(&raw) {
                return Ok(parsed);
            }
        }
    }

    let manifest: MojangManifest = client
        .get(MOJANG_MANIFEST_URL)
        .send()
        .await
        .map_err(|e| format!("Failed fetching Mojang version manifest: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Mojang manifest error: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Failed parsing Mojang manifest: {e}"))?;

    let entry = manifest
        .versions
        .into_iter()
        .find(|v| v.id == mc_version)
        .ok_or_else(|| format!("Minecraft version '{mc_version}' was not found in Mojang manifest"))?;

    let raw = client
        .get(&entry.url)
        .send()
        .await
        .map_err(|e| format!("Failed downloading {mc_version}.json: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Mojang version JSON error: {e}"))?
        .text()
        .await
        .map_err(|e| format!("Failed reading {mc_version}.json body: {e}"))?;

    let parsed: Value = serde_json::from_str(&raw)
        .map_err(|e| format!("Invalid JSON in {mc_version}.json: {e}"))?;
    fs::write(&json_path, &raw)
        .map_err(|e| format!("Failed caching {mc_version}.json: {e}"))?;
    Ok(parsed)
}

pub async fn ensure_fabric_profile_json(
    client: &Client,
    data_dir: &Path,
    mc_version: &str,
    fabric_version: &str,
) -> Result<Value, String> {
    let cache_dir = data_dir.join("versions");
    fs::create_dir_all(&cache_dir)
        .map_err(|e| format!("Failed creating versions dir: {e}"))?;
    let json_path = cache_dir.join(format!("fabric-{mc_version}-{fabric_version}.json"));

    if json_path.is_file() {
        if let Ok(raw) = fs::read_to_string(&json_path) {
            if let Ok(parsed) = serde_json::from_str::<Value>(&raw) {
                return Ok(parsed);
            }
        }
    }

    let url = format!(
        "https://meta.fabricmc.net/v2/versions/loader/{mc_version}/{fabric_version}/profile/json"
    );
    let raw = client
        .get(&url)
        .send()
        .await
        .map_err(|e| format!("Failed fetching Fabric profile JSON: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Fabric profile API error: {e}"))?
        .text()
        .await
        .map_err(|e| format!("Failed reading Fabric profile JSON: {e}"))?;

    let parsed: Value = serde_json::from_str(&raw)
        .map_err(|e| format!("Invalid Fabric profile JSON: {e}"))?;
    fs::write(&json_path, &raw)
        .map_err(|e| format!("Failed caching Fabric profile JSON: {e}"))?;
    Ok(parsed)
}
