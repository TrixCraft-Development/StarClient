use std::collections::HashSet;
use std::fs;
use std::os::windows::process::CommandExt;
use std::path::{Path, PathBuf};
use std::process::Command;

use futures::StreamExt;
use reqwest::Client;
use tauri::{AppHandle, Emitter};
use tokio::io::AsyncWriteExt;

use crate::models::{JavaRuntime, LaunchProgressEvent};

const CREATE_NO_WINDOW: u32 = 0x0800_0000;

pub(crate) fn probe_java_exe(java_exe: &Path, managed: bool) -> Option<JavaRuntime> {
    if !java_exe.is_file() {
        return None;
    }
    let output = Command::new(java_exe)
        .arg("-version")
        .creation_flags(CREATE_NO_WINDOW)
        .output()
        .ok()?;

    let mut combined = String::from_utf8_lossy(&output.stderr).to_string();
    if combined.trim().is_empty() {
        combined = String::from_utf8_lossy(&output.stdout).to_string();
    }

    let mut version_str = String::new();
    for line in combined.lines() {
        if let Some(start) = line.find('"') {
            if let Some(end) = line[start + 1..].find('"') {
                version_str = line[start + 1..start + 1 + end].to_string();
                break;
            }
        }
    }
    if version_str.is_empty() {
        return None;
    }

    let major_version = parse_major_version(&version_str)?;
    let lower = combined.to_ascii_lowercase();
    let vendor = if lower.contains("temurin") || lower.contains("adoptium") {
        "Eclipse Temurin"
    } else if lower.contains("zulu") || lower.contains("azul") {
        "Azul Zulu"
    } else if lower.contains("graal") {
        "GraalVM"
    } else if lower.contains("microsoft") {
        "Microsoft OpenJDK"
    } else if lower.contains("oracle") || lower.contains("java(tm)") {
        "Oracle JDK"
    } else {
        "OpenJDK"
    }
    .to_string();

    Some(JavaRuntime {
        path: java_exe.to_string_lossy().to_string(),
        version: version_str,
        major_version,
        vendor,
        managed,
    })
}

fn parse_major_version(ver: &str) -> Option<u32> {
    let trimmed = ver.trim();
    if let Some(rest) = trimmed.strip_prefix("1.") {
        return rest.split(|c: char| !c.is_ascii_digit()).next()?.parse::<u32>().ok();
    }
    trimmed
        .split(|c: char| !c.is_ascii_digit())
        .next()?
        .parse::<u32>()
        .ok()
}

fn collect_java_exes_in_dir(dir: &Path, out: &mut Vec<PathBuf>) {
    if !dir.is_dir() {
        return;
    }
    let direct = dir.join("bin").join("java.exe");
    if direct.is_file() {
        out.push(direct);
    }
    if let Ok(entries) = fs::read_dir(dir) {
        for entry in entries.flatten() {
            let sub = entry.path();
            if sub.is_dir() {
                let candidate = sub.join("bin").join("java.exe");
                if candidate.is_file() {
                    out.push(candidate);
                }
                if let Ok(inner) = fs::read_dir(&sub) {
                    for e2 in inner.flatten() {
                        let p2 = e2.path().join("bin").join("java.exe");
                        if p2.is_file() {
                            out.push(p2);
                        }
                    }
                }
            }
        }
    }
}

pub fn discover_java_runtimes(data_dir: &Path) -> Vec<JavaRuntime> {
    let mut seen = HashSet::new();
    let mut runtimes = Vec::new();

    let managed_root = data_dir.join("java");
    let mut managed_candidates = Vec::new();
    collect_java_exes_in_dir(&managed_root, &mut managed_candidates);
    for exe in managed_candidates {
        let key = exe.to_string_lossy().to_ascii_lowercase();
        if seen.insert(key) {
            if let Some(rt) = probe_java_exe(&exe, true) {
                runtimes.push(rt);
            }
        }
    }

    let mut sys_roots: Vec<PathBuf> = Vec::new();
    if let Ok(jh) = std::env::var("JAVA_HOME") {
        if !jh.trim().is_empty() {
            sys_roots.push(PathBuf::from(jh));
        }
    }
    for fixed in [
        r"C:\Program Files\Java",
        r"C:\Program Files\Eclipse Adoptium",
        r"C:\Program Files\Zulu",
        r"C:\Program Files\Microsoft",
        r"C:\Program Files\BellSoft",
    ] {
        sys_roots.push(PathBuf::from(fixed));
    }
    if let Some(appdata) = dirs::config_dir() {
        sys_roots.push(appdata.join("com.modrinth.theseus").join("meta").join("java_versions"));
    }

    let mut sys_candidates = Vec::new();
    for root in sys_roots {
        collect_java_exes_in_dir(&root, &mut sys_candidates);
    }
    for exe in sys_candidates {
        let key = exe.to_string_lossy().to_ascii_lowercase();
        if seen.insert(key) {
            if let Some(rt) = probe_java_exe(&exe, false) {
                runtimes.push(rt);
            }
        }
    }

    runtimes.sort_by(|a, b| {
        b.major_version
            .cmp(&a.major_version)
            .then_with(|| b.managed.cmp(&a.managed))
            .then_with(|| a.path.cmp(&b.path))
    });
    runtimes
}

pub fn pick_best_java_for_major(runtimes: &[JavaRuntime], required_major: u32) -> Option<JavaRuntime> {
    if let Some(exact) = runtimes.iter().find(|r| r.major_version == required_major) {
        return Some(exact.clone());
    }
    runtimes
        .iter()
        .filter(|r| r.major_version >= required_major)
        .min_by_key(|r| r.major_version)
        .cloned()
}

pub async fn install_adoptium_jdk(
    client: &Client,
    data_dir: &Path,
    major: u32,
    app: &AppHandle,
    profile_id: &str,
) -> Result<JavaRuntime, String> {
    let java_dir = data_dir.join("java");
    fs::create_dir_all(&java_dir)
        .map_err(|e| format!("Failed creating java dir: {e}"))?;

    let target_dir = java_dir.join(format!("temurin-{major}"));
    let zip_path = java_dir.join(format!("temurin-{major}.zip"));

    let url = format!(
        "https://api.adoptium.net/v3/binary/latest/{major}/ga/windows/x64/jdk/hotspot/normal/eclipse"
    );

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            profile_id: profile_id.to_string(),
            stage: "java".to_string(),
            message: format!("Downloading Eclipse Temurin JDK {major}..."),
            current: 0,
            total: 100,
            indeterminate: true,
        },
    );

    let resp = client
        .get(&url)
        .send()
        .await
        .map_err(|e| format!("Failed connecting to Adoptium API for JDK {major}: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Adoptium API returned error for JDK {major}: {e}"))?;

    let total_bytes = resp.content_length().unwrap_or(0);
    let mut downloaded: u64 = 0;
    let mut last_emit: u64 = 0;

    {
        let mut file = tokio::fs::File::create(&zip_path)
            .await
            .map_err(|e| format!("Failed creating temp JDK archive: {e}"))?;
        let mut stream = resp.bytes_stream();
        while let Some(chunk_res) = stream.next().await {
            let chunk = chunk_res.map_err(|e| format!("Error downloading JDK {major}: {e}"))?;
            file.write_all(&chunk)
                .await
                .map_err(|e| format!("Error writing JDK archive: {e}"))?;
            downloaded += chunk.len() as u64;
            if downloaded - last_emit >= 1024 * 1024 || (total_bytes > 0 && downloaded >= total_bytes) {
                last_emit = downloaded;
                let _ = app.emit(
                    "launch-progress",
                    LaunchProgressEvent {
                        profile_id: profile_id.to_string(),
                        stage: "java".to_string(),
                        message: if total_bytes > 0 {
                            format!(
                                "Downloading Temurin JDK {major}: {:.1} / {:.1} MB",
                                downloaded as f64 / 1_048_576.0,
                                total_bytes as f64 / 1_048_576.0
                            )
                        } else {
                            format!(
                                "Downloading Temurin JDK {major}: {:.1} MB",
                                downloaded as f64 / 1_048_576.0
                            )
                        },
                        current: downloaded,
                        total: total_bytes.max(1),
                        indeterminate: total_bytes == 0,
                    },
                );
            }
        }
        file.flush().await.map_err(|e| format!("Failed flushing JDK archive: {e}"))?;
    }

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            profile_id: profile_id.to_string(),
            stage: "java".to_string(),
            message: format!("Extracting Eclipse Temurin JDK {major}..."),
            current: 1,
            total: 1,
            indeterminate: true,
        },
    );

    let zip_clone = zip_path.clone();
    let target_clone = target_dir.clone();
    tokio::task::spawn_blocking(move || -> Result<(), String> {
        if target_clone.exists() {
            let _ = fs::remove_dir_all(&target_clone);
        }
        fs::create_dir_all(&target_clone)
            .map_err(|e| format!("Failed creating target JDK dir: {e}"))?;

        let file = fs::File::open(&zip_clone)
            .map_err(|e| format!("Failed opening JDK zip: {e}"))?;
        let mut archive = zip::ZipArchive::new(file)
            .map_err(|e| format!("Invalid JDK zip archive: {e}"))?;

        for i in 0..archive.len() {
            let mut entry = archive
                .by_index(i)
                .map_err(|e| format!("Failed reading zip entry: {e}"))?;
            let Some(enclosed) = entry.enclosed_name().map(|p| p.to_path_buf()) else {
                continue;
            };
            // Strip top-level directory (e.g. jdk-25.0.3+.../) if present
            let rel: PathBuf = {
                let mut comps = enclosed.components();
                comps.next();
                let rest: PathBuf = comps.collect();
                if rest.as_os_str().is_empty() {
                    enclosed
                } else {
                    rest
                }
            };
            let out_path = target_clone.join(rel);
            if entry.is_dir() {
                fs::create_dir_all(&out_path)
                    .map_err(|e| format!("Failed creating dir in JDK extract: {e}"))?;
            } else {
                if let Some(parent) = out_path.parent() {
                    fs::create_dir_all(parent)
                        .map_err(|e| format!("Failed creating parent dir: {e}"))?;
                }
                let mut outfile = fs::File::create(&out_path)
                    .map_err(|e| format!("Failed creating extracted file: {e}"))?;
                std::io::copy(&mut entry, &mut outfile)
                    .map_err(|e| format!("Failed writing extracted file: {e}"))?;
            }
        }
        Ok(())
    })
    .await
    .map_err(|e| format!("JDK extraction task panicked: {e}"))??;

    let _ = fs::remove_file(&zip_path);

    let java_exe = target_dir.join("bin").join("java.exe");
    probe_java_exe(&java_exe, true)
        .ok_or_else(|| format!("Extracted JDK {major}, but bin/java.exe did not respond properly"))
}
