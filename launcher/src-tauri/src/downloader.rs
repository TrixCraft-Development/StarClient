use std::collections::{BTreeMap, HashMap};
use std::fs;
use std::io::Read;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;

use futures::{stream, StreamExt};
use reqwest::Client;
use serde_json::Value;
use sha1::{Digest, Sha1};
use tauri::{AppHandle, Emitter};

use crate::models::LaunchProgressEvent;

#[derive(Debug, Clone)]
pub struct ResolvedLaunchSpec {
    pub main_class: String,
    pub asset_index_id: String,
    pub required_java_major: u32,
    pub classpath_jars: Vec<PathBuf>,
    pub mojang_jvm_args: Vec<String>,
    pub fabric_jvm_args: Vec<String>,
    pub mojang_game_args: Vec<String>,
    pub fabric_game_args: Vec<String>,
}

#[derive(Clone)]
struct DownloadJob {
    url: String,
    dest: PathBuf,
    sha1: Option<String>,
}

fn sha1_hex_file(path: &Path) -> Option<String> {
    let mut file = fs::File::open(path).ok()?;
    let mut hasher = Sha1::new();
    let mut buf = [0u8; 65536];
    loop {
        let n = file.read(&mut buf).ok()?;
        if n == 0 {
            break;
        }
        hasher.update(&buf[..n]);
    }
    Some(hex::encode(hasher.finalize()))
}

fn file_matches_sha1(path: &Path, expected: Option<&str>) -> bool {
    if !path.is_file() {
        return false;
    }
    match expected {
        Some(exp) if !exp.is_empty() => sha1_hex_file(path)
            .map(|actual| actual.eq_ignore_ascii_case(exp))
            .unwrap_or(false),
        _ => fs::metadata(path).map(|m| m.len() > 0).unwrap_or(false),
    }
}

fn eval_mojang_rules(rules: Option<&Vec<Value>>) -> bool {
    let Some(rules) = rules else {
        return true;
    };
    let mut allowed = false;
    for rule in rules {
        if rule.get("features").is_some() {
            return false;
        }
        let action = rule
            .get("action")
            .and_then(|v| v.as_str())
            .unwrap_or("allow");
        let os_matches = match rule.get("os") {
            None => true,
            Some(os_obj) => {
                let name_ok = os_obj
                    .get("name")
                    .and_then(|v| v.as_str())
                    .map(|n| n == "windows")
                    .unwrap_or(true);
                let arch_ok = os_obj
                    .get("arch")
                    .and_then(|v| v.as_str())
                    .map(|a| a != "x86")
                    .unwrap_or(true);
                name_ok && arch_ok
            }
        };
        if os_matches {
            allowed = action == "allow";
        }
    }
    allowed
}

/// Converts Maven coordinates `group:artifact:version[:classifier][@ext]` into `(dedup_key, rel_path)`.
fn maven_coords_to_key_and_path(coords: &str) -> Option<(String, String)> {
    let (main_part, ext) = match coords.split_once('@') {
        Some((left, right)) => (left, right),
        None => (coords, "jar"),
    };
    let parts: Vec<&str> = main_part.split(':').collect();
    if parts.len() < 3 {
        return None;
    }
    let group = parts[0];
    let artifact = parts[1];
    let version = parts[2];
    let classifier = if parts.len() >= 4 { parts[3] } else { "" };

    let key = format!("{group}:{artifact}:{classifier}");
    let group_path = group.replace('.', "/");
    let file_name = if classifier.is_empty() {
        format!("{artifact}-{version}.{ext}")
    } else {
        format!("{artifact}-{version}-{classifier}.{ext}")
    };
    let rel_path = format!("{group_path}/{artifact}/{version}/{file_name}");
    Some((key, rel_path))
}

async fn download_one_with_retry(
    client: &Client,
    job: &DownloadJob,
) -> Result<(), String> {
    if file_matches_sha1(&job.dest, job.sha1.as_deref()) {
        return Ok(());
    }
    if let Some(parent) = job.dest.parent() {
        fs::create_dir_all(parent)
            .map_err(|e| format!("Failed creating parent dir {}: {e}", parent.display()))?;
    }

    let tmp_path = job.dest.with_extension("download.tmp");
    let mut last_err = String::new();

    for attempt in 1..=3 {
        match client.get(&job.url).send().await {
            Ok(resp) => {
                if !resp.status().is_success() {
                    last_err = format!("HTTP {} for {}", resp.status(), job.url);
                } else {
                    match resp.bytes().await {
                        Ok(bytes) => {
                            if let Some(expected) = &job.sha1 {
                                let actual = hex::encode(Sha1::digest(&bytes));
                                if !actual.eq_ignore_ascii_case(expected) {
                                    last_err = format!(
                                        "SHA-1 mismatch for {} (attempt {attempt})",
                                        job.url
                                    );
                                    tokio::time::sleep(std::time::Duration::from_millis(250)).await;
                                    continue;
                                }
                            }
                            fs::write(&tmp_path, &bytes)
                                .map_err(|e| format!("Failed writing {}: {e}", tmp_path.display()))?;
                            if job.dest.exists() {
                                let _ = fs::remove_file(&job.dest);
                            }
                            fs::rename(&tmp_path, &job.dest)
                                .map_err(|e| format!("Failed moving {}: {e}", job.dest.display()))?;
                            return Ok(());
                        }
                        Err(e) => {
                            last_err = format!("Read error for {} (attempt {attempt}): {e}", job.url);
                        }
                    }
                }
            }
            Err(e) => {
                last_err = format!("Request error for {} (attempt {attempt}): {e}", job.url);
            }
        }
        tokio::time::sleep(std::time::Duration::from_millis(300 * attempt as u64)).await;
    }

    let _ = fs::remove_file(&tmp_path);
    Err(last_err)
}

async fn run_parallel_downloads(
    client: &Client,
    jobs: Vec<DownloadJob>,
    concurrency: usize,
    app: &AppHandle,
    profile_id: &str,
    stage: &str,
    label: &str,
) -> Result<(), String> {
    let pending: Vec<DownloadJob> = jobs
        .into_iter()
        .filter(|j| !file_matches_sha1(&j.dest, j.sha1.as_deref()))
        .collect();

    let total = pending.len() as u64;
    if total == 0 {
        return Ok(());
    }

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            profile_id: profile_id.to_string(),
            stage: stage.to_string(),
            message: format!("Downloading {total} {label}..."),
            current: 0,
            total,
            indeterminate: false,
        },
    );

    let done = Arc::new(AtomicU64::new(0));
    let conc = concurrency.clamp(2, 24);

    let mut results = stream::iter(pending.into_iter().map(|job| {
        let client = client.clone();
        let done = Arc::clone(&done);
        let app = app.clone();
        let profile_id = profile_id.to_string();
        let stage = stage.to_string();
        let label = label.to_string();
        async move {
            let res = download_one_with_retry(&client, &job).await;
            let count = done.fetch_add(1, Ordering::Relaxed) + 1;
            if count == total || count % 15 == 0 {
                let _ = app.emit(
                    "launch-progress",
                    LaunchProgressEvent {
                        profile_id,
                        stage,
                        message: format!("Downloaded {count} / {total} {label}"),
                        current: count,
                        total,
                        indeterminate: false,
                    },
                );
            }
            res
        }
    }))
    .buffer_unordered(conc);

    while let Some(res) = results.next().await {
        res?;
    }

    Ok(())
}

fn collect_string_args(args_array: Option<&Vec<Value>>) -> Vec<String> {
    let mut out = Vec::new();
    let Some(arr) = args_array else {
        return out;
    };
    for item in arr {
        if let Some(s) = item.as_str() {
            out.push(s.to_string());
        } else if let Some(obj) = item.as_object() {
            let rules = obj.get("rules").and_then(|r| r.as_array());
            if !eval_mojang_rules(rules) {
                continue;
            }
            if let Some(val) = obj.get("value") {
                if let Some(s) = val.as_str() {
                    out.push(s.to_string());
                } else if let Some(list) = val.as_array() {
                    for entry in list {
                        if let Some(s) = entry.as_str() {
                            out.push(s.to_string());
                        }
                    }
                }
            }
        }
    }
    out
}

fn extract_natives_jar(jar_path: &Path, natives_dir: &Path) -> Result<(), String> {
    if !jar_path.is_file() {
        return Ok(());
    }
    fs::create_dir_all(natives_dir)
        .map_err(|e| format!("Failed creating natives dir: {e}"))?;
    let file = fs::File::open(jar_path)
        .map_err(|e| format!("Failed opening native jar {}: {e}", jar_path.display()))?;
    let mut archive = zip::ZipArchive::new(file)
        .map_err(|e| format!("Invalid native jar {}: {e}", jar_path.display()))?;
    for i in 0..archive.len() {
        let mut entry = archive.by_index(i).map_err(|e| e.to_string())?;
        let Some(name) = entry.enclosed_name().map(|p| p.to_path_buf()) else {
            continue;
        };
        let s = name.to_string_lossy();
        if s.starts_with("META-INF") || entry.is_dir() {
            continue;
        }
        let dest = natives_dir.join(name);
        if let Some(parent) = dest.parent() {
            fs::create_dir_all(parent).map_err(|e| e.to_string())?;
        }
        let mut out = fs::File::create(&dest).map_err(|e| e.to_string())?;
        std::io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
    }
    Ok(())
}

pub async fn resolve_and_download(
    client: &Client,
    data_dir: &Path,
    profile_dir: &Path,
    mc_version: &str,
    mojang_json: &Value,
    fabric_json: &Value,
    concurrency: usize,
    app: &AppHandle,
    profile_id: &str,
    skip_natives_extract: bool,
) -> Result<ResolvedLaunchSpec, String> {
    let required_java_major = mojang_json
        .get("javaVersion")
        .and_then(|j| j.get("majorVersion"))
        .and_then(|v| v.as_u64())
        .map(|v| v as u32)
        .unwrap_or(21);

    let main_class = fabric_json
        .get("mainClass")
        .and_then(|v| v.as_str())
        .or_else(|| mojang_json.get("mainClass").and_then(|v| v.as_str()))
        .ok_or_else(|| "Missing mainClass in Fabric/Mojang profile JSON".to_string())?
        .to_string();

    let libraries_dir = data_dir.join("libraries");
    let mut classpath_map: BTreeMap<String, PathBuf> = BTreeMap::new();
    let mut lib_jobs: Vec<DownloadJob> = Vec::new();
    let mut native_jars_to_extract: Vec<PathBuf> = Vec::new();

    // 1. Mojang libraries
    if let Some(libs) = mojang_json.get("libraries").and_then(|v| v.as_array()) {
        for lib in libs {
            let rules = lib.get("rules").and_then(|r| r.as_array());
            if !eval_mojang_rules(rules) {
                continue;
            }
            let name = lib.get("name").and_then(|v| v.as_str()).unwrap_or("");
            let key = maven_coords_to_key_and_path(name)
                .map(|(k, _)| k)
                .unwrap_or_else(|| name.to_string());

            if let Some(artifact) = lib.get("downloads").and_then(|d| d.get("artifact")) {
                if let (Some(url), Some(rel)) = (
                    artifact.get("url").and_then(|v| v.as_str()),
                    artifact.get("path").and_then(|v| v.as_str()),
                ) {
                    let sha1 = artifact.get("sha1").and_then(|v| v.as_str()).map(str::to_string);
                    let dest = libraries_dir.join(rel.replace('/', std::path::MAIN_SEPARATOR_STR));
                    classpath_map.insert(key.clone(), dest.clone());
                    lib_jobs.push(DownloadJob {
                        url: url.to_string(),
                        dest,
                        sha1,
                    });
                }
            }

            if let Some(native_cls) = lib
                .get("natives")
                .and_then(|n| n.get("windows"))
                .and_then(|v| v.as_str())
            {
                let resolved_cls = native_cls.replace("${arch}", "64");
                if let Some(cls_obj) = lib
                    .get("downloads")
                    .and_then(|d| d.get("classifiers"))
                    .and_then(|c| c.get(&resolved_cls))
                {
                    if let (Some(url), Some(rel)) = (
                        cls_obj.get("url").and_then(|v| v.as_str()),
                        cls_obj.get("path").and_then(|v| v.as_str()),
                    ) {
                        let sha1 = cls_obj.get("sha1").and_then(|v| v.as_str()).map(str::to_string);
                        let dest = libraries_dir.join(rel.replace('/', std::path::MAIN_SEPARATOR_STR));
                        native_jars_to_extract.push(dest.clone());
                        lib_jobs.push(DownloadJob {
                            url: url.to_string(),
                            dest,
                            sha1,
                        });
                    }
                }
            }
        }
    }

    // 2. Fabric libraries (take precedence over Mojang for overlapping group:artifact)
    if let Some(libs) = fabric_json.get("libraries").and_then(|v| v.as_array()) {
        for lib in libs {
            let Some(name) = lib.get("name").and_then(|v| v.as_str()) else {
                continue;
            };
            let base_url = lib
                .get("url")
                .and_then(|v| v.as_str())
                .unwrap_or("https://maven.fabricmc.net/");
            let Some((key, rel)) = maven_coords_to_key_and_path(name) else {
                continue;
            };
            let url = format!("{}{}", base_url.trim_end_matches('/'), format!("/{rel}"));
            let sha1 = lib.get("sha1").and_then(|v| v.as_str()).map(str::to_string);
            let dest = libraries_dir.join(rel.replace('/', std::path::MAIN_SEPARATOR_STR));
            classpath_map.insert(key, dest.clone());
            lib_jobs.push(DownloadJob { url, dest, sha1 });
        }
    }

    // 3. Minecraft client JAR
    let client_dl = mojang_json
        .get("downloads")
        .and_then(|d| d.get("client"))
        .ok_or_else(|| "Missing downloads.client in Mojang version JSON".to_string())?;
    let client_url = client_dl
        .get("url")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing client jar url".to_string())?
        .to_string();
    let client_sha1 = client_dl
        .get("sha1")
        .and_then(|v| v.as_str())
        .map(str::to_string);
    let client_jar = data_dir
        .join("versions")
        .join(mc_version)
        .join(format!("{mc_version}.jar"));

    lib_jobs.push(DownloadJob {
        url: client_url,
        dest: client_jar.clone(),
        sha1: client_sha1,
    });

    run_parallel_downloads(
        client,
        lib_jobs,
        concurrency,
        app,
        profile_id,
        "libraries",
        "libraries & client jar",
    )
    .await?;

    if !skip_natives_extract && !native_jars_to_extract.is_empty() {
        let natives_dir = profile_dir.join("natives");
        tokio::task::spawn_blocking(move || -> Result<(), String> {
            for jar in native_jars_to_extract {
                extract_natives_jar(&jar, &natives_dir)?;
            }
            Ok(())
        })
        .await
        .map_err(|e| format!("Native extraction panicked: {e}"))??;
    }

    // 4. Assets index + asset objects
    let asset_index_obj = mojang_json
        .get("assetIndex")
        .ok_or_else(|| "Missing assetIndex in Mojang version JSON".to_string())?;
    let asset_index_id = asset_index_obj
        .get("id")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing assetIndex.id".to_string())?
        .to_string();
    let asset_index_url = asset_index_obj
        .get("url")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing assetIndex.url".to_string())?
        .to_string();
    let asset_index_sha1 = asset_index_obj
        .get("sha1")
        .and_then(|v| v.as_str())
        .map(str::to_string);

    let index_dest = data_dir
        .join("assets")
        .join("indexes")
        .join(format!("{asset_index_id}.json"));
    download_one_with_retry(
        client,
        &DownloadJob {
            url: asset_index_url,
            dest: index_dest.clone(),
            sha1: asset_index_sha1,
        },
    )
    .await?;

    let index_raw = fs::read_to_string(&index_dest)
        .map_err(|e| format!("Failed reading asset index: {e}"))?;
    let index_json: Value = serde_json::from_str(&index_raw)
        .map_err(|e| format!("Invalid asset index JSON: {e}"))?;

    let mut asset_jobs: Vec<DownloadJob> = Vec::new();
    let objects_dir = data_dir.join("assets").join("objects");
    if let Some(objects) = index_json.get("objects").and_then(|o| o.as_object()) {
        let mut seen_hashes: HashMap<&str, ()> = HashMap::with_capacity(objects.len());
        for obj in objects.values() {
            let Some(hash) = obj.get("hash").and_then(|v| v.as_str()) else {
                continue;
            };
            if hash.len() < 2 || seen_hashes.contains_key(hash) {
                continue;
            }
            seen_hashes.insert(hash, ());
            let prefix = &hash[..2];
            let dest = objects_dir.join(prefix).join(hash);
            if !file_matches_sha1(&dest, Some(hash)) {
                asset_jobs.push(DownloadJob {
                    url: format!("https://resources.download.minecraft.net/{prefix}/{hash}"),
                    dest,
                    sha1: Some(hash.to_string()),
                });
            }
        }
    }

    run_parallel_downloads(
        client,
        asset_jobs,
        concurrency,
        app,
        profile_id,
        "assets",
        "game assets",
    )
    .await?;

    let mut classpath_jars: Vec<PathBuf> = classpath_map.into_values().collect();
    classpath_jars.push(client_jar);

    let mojang_jvm_args = collect_string_args(
        mojang_json
            .get("arguments")
            .and_then(|a| a.get("jvm"))
            .and_then(|j| j.as_array()),
    );
    let fabric_jvm_args = collect_string_args(
        fabric_json
            .get("arguments")
            .and_then(|a| a.get("jvm"))
            .and_then(|j| j.as_array()),
    );
    let mojang_game_args = collect_string_args(
        mojang_json
            .get("arguments")
            .and_then(|a| a.get("game"))
            .and_then(|g| g.as_array()),
    );
    let fabric_game_args = collect_string_args(
        fabric_json
            .get("arguments")
            .and_then(|a| a.get("game"))
            .and_then(|g| g.as_array()),
    );

    Ok(ResolvedLaunchSpec {
        main_class,
        asset_index_id,
        required_java_major,
        classpath_jars,
        mojang_jvm_args,
        fabric_jvm_args,
        mojang_game_args,
        fabric_game_args,
    })
}
