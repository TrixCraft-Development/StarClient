use std::collections::{HashMap, HashSet, VecDeque};
use std::fs;
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::sync::{Arc, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

use reqwest::Client;
use tauri::{AppHandle, Emitter};
use tokio::io::{AsyncBufReadExt, BufReader};
use tokio::process::{Child, Command};
use tokio::sync::Mutex;
use uuid::Uuid;

use crate::auth::{load_account_secrets, refresh_microsoft_account, sync_accounts_to_profile};
use crate::diagnostics::{analyze_crash_with_profile, parse_startup_timing};
use crate::downloader::resolve_and_download;
use crate::java::{discover_java_runtimes, install_adoptium_jdk, pick_best_java_for_major};
use crate::models::{
    AccountType, GameExitEvent, GameLogEvent, GcPreset, LaunchProgressEvent, LauncherData,
    Profile, RunningInstanceState, StarClientEdition,
};
use crate::storage::{
    find_dev_starclient_jar_for_mc, get_data_dir, get_instance_dir, save_launcher_data,
};
use crate::versions::{ensure_fabric_profile_json, ensure_mojang_version_json, fetch_fabric_loaders};

const CREATE_NO_WINDOW: u32 = 0x0800_0000;
const JUNCTION_FOLDERS: [&str; 4] = ["mods", "resourcepacks", "shaderpacks", "natives"];
const ROOT_SNAPSHOT_FILES: [&str; 3] = ["options.txt", "servers.dat", "hotbar.nbt"];

pub struct RunningInstanceEntry {
    pub state: RunningInstanceState,
    pub child: Child,
}

pub type RunningInstancesMap = Arc<Mutex<HashMap<String, RunningInstanceEntry>>>;

static SLOT_RESERVATIONS: OnceLock<std::sync::Mutex<HashMap<String, HashSet<u32>>>> =
    OnceLock::new();

fn slot_reservations() -> &'static std::sync::Mutex<HashMap<String, HashSet<u32>>> {
    SLOT_RESERVATIONS.get_or_init(|| std::sync::Mutex::new(HashMap::new()))
}

struct SlotReservationGuard {
    profile_id: String,
    slot_number: u32,
    active: bool,
}

impl SlotReservationGuard {
    fn release(&mut self) {
        if !self.active {
            return;
        }
        self.active = false;
        if let Ok(mut guard) = slot_reservations().lock() {
            if let Some(set) = guard.get_mut(&self.profile_id) {
                set.remove(&self.slot_number);
                if set.is_empty() {
                    guard.remove(&self.profile_id);
                }
            }
        }
    }
}

impl Drop for SlotReservationGuard {
    fn drop(&mut self) {
        self.release();
    }
}

pub async fn reap_exited_instances(running_instances: &RunningInstancesMap) {
    let mut guard = running_instances.lock().await;
    let mut dead = Vec::new();
    for (id, entry) in guard.iter_mut() {
        match entry.child.try_wait() {
            Ok(Some(_)) | Err(_) => dead.push(id.clone()),
            Ok(None) => {}
        }
    }
    for id in dead {
        guard.remove(&id);
    }
}

fn allocate_slot(used: &HashSet<u32>) -> u32 {
    let mut s = 1u32;
    while used.contains(&s) {
        s += 1;
    }
    s
}

fn is_reparse_point(path: &Path) -> bool {
    let Ok(meta) = fs::symlink_metadata(path) else {
        return false;
    };
    if meta.file_type().is_symlink() {
        return true;
    }
    #[cfg(windows)]
    {
        use std::os::windows::fs::MetadataExt;
        return (meta.file_attributes() & 0x0400) != 0;
    }
    #[cfg(not(windows))]
    {
        false
    }
}

fn create_dir_junction(link_path: &Path, target_path: &Path) -> Result<(), String> {
    fs::create_dir_all(target_path)
        .map_err(|e| format!("Failed preparing junction target {}: {e}", target_path.display()))?;

    if link_path.exists() || is_reparse_point(link_path) {
        if is_reparse_point(link_path) {
            let _ = fs::remove_dir(link_path);
        } else {
            let _ = fs::remove_dir_all(link_path);
        }
    }

    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        let output = std::process::Command::new("cmd")
            .args([
                "/C",
                "mklink",
                "/J",
                &link_path.to_string_lossy(),
                &target_path.to_string_lossy(),
            ])
            .creation_flags(CREATE_NO_WINDOW)
            .output()
            .map_err(|e| format!("Failed invoking mklink /J: {e}"))?;

        if !output.status.success() {
            let stderr = String::from_utf8_lossy(&output.stderr);
            let stdout = String::from_utf8_lossy(&output.stdout);
            return Err(format!(
                "Failed creating directory junction {} -> {}: {} {}",
                link_path.display(),
                target_path.display(),
                stdout.trim(),
                stderr.trim()
            ));
        }
        Ok(())
    }
    #[cfg(not(windows))]
    {
        std::os::unix::fs::symlink(target_path, link_path)
            .map_err(|e| format!("Failed creating symlink: {e}"))
    }
}

fn copy_dir_recursive_safe(src: &Path, dst: &Path) -> Result<(), String> {
    if !src.is_dir() || is_reparse_point(src) {
        return Ok(());
    }
    fs::create_dir_all(dst)
        .map_err(|e| format!("Failed creating {}: {e}", dst.display()))?;

    let Ok(entries) = fs::read_dir(src) else {
        return Ok(());
    };
    for entry in entries.flatten() {
        let p = entry.path();
        if is_reparse_point(&p) {
            continue;
        }
        let target = dst.join(entry.file_name());
        if p.is_dir() {
            copy_dir_recursive_safe(&p, &target)?;
        } else if p.is_file() {
            let name = entry.file_name().to_string_lossy().to_ascii_lowercase();
            if name.ends_with(".lock") || name.ends_with(".tmp") {
                continue;
            }
            // Skip transiently locked files gracefully
            let _ = fs::copy(&p, &target);
        }
    }
    Ok(())
}

fn unlink_reparse_points_in_dir(dir: &Path) {
    for folder in JUNCTION_FOLDERS {
        let j = dir.join(folder);
        if is_reparse_point(&j) {
            let _ = fs::remove_dir(&j);
        }
    }
    if let Ok(entries) = fs::read_dir(dir) {
        for entry in entries.flatten() {
            let p = entry.path();
            if is_reparse_point(&p) {
                if p.is_dir() {
                    let _ = fs::remove_dir(&p);
                } else {
                    let _ = fs::remove_file(&p);
                }
            }
        }
    }
}

fn safe_remove_sandbox_dir(sandbox_dir: &Path) {
    if !sandbox_dir.exists() {
        return;
    }
    unlink_reparse_points_in_dir(sandbox_dir);

    // Abort deletion if any directory junction somehow still remains
    for folder in JUNCTION_FOLDERS {
        if is_reparse_point(&sandbox_dir.join(folder)) {
            return;
        }
    }
    if let Ok(entries) = fs::read_dir(sandbox_dir) {
        for entry in entries.flatten() {
            if is_reparse_point(&entry.path()) {
                return;
            }
        }
    }
    let _ = fs::remove_dir_all(sandbox_dir);
}

fn unique_dest_path(dir: &Path, file_name: &str) -> PathBuf {
    let candidate = dir.join(file_name);
    if !candidate.exists() {
        return candidate;
    }
    let stem = Path::new(file_name)
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("screenshot");
    let ext = Path::new(file_name)
        .extension()
        .and_then(|e| e.to_str())
        .unwrap_or("png");
    let mut idx = 2u32;
    loop {
        let p = dir.join(format!("{stem}-{idx}.{ext}"));
        if !p.exists() {
            return p;
        }
        idx += 1;
    }
}

fn rescue_sandbox_screenshots(sandbox_dir: &Path, profile_dir: &Path) {
    let src_shots = sandbox_dir.join("screenshots");
    if !src_shots.is_dir() || is_reparse_point(&src_shots) {
        return;
    }
    let dst_shots = profile_dir.join("screenshots");
    let _ = fs::create_dir_all(&dst_shots);
    if let Ok(entries) = fs::read_dir(&src_shots) {
        for entry in entries.flatten() {
            let src = entry.path();
            if !src.is_file() {
                continue;
            }
            let name = entry.file_name().to_string_lossy().to_string();
            let dst = unique_dest_path(&dst_shots, &name);
            if fs::rename(&src, &dst).is_err() {
                let _ = fs::copy(&src, &dst);
                let _ = fs::remove_file(&src);
            }
        }
    }
}

fn sync_back_sandbox_starclient_configs(sandbox_dir: &Path, profile_dir: &Path) {
    let files = ["client_config.json", "cosmetic_accounts.json"];
    let src_cfg_dir = sandbox_dir.join("config").join("starclient");
    if !src_cfg_dir.is_dir() {
        return;
    }
    let dst_cfg_dir = profile_dir.join("config").join("starclient");
    let _ = fs::create_dir_all(&dst_cfg_dir);

    for fname in files {
        let src = src_cfg_dir.join(fname);
        if !src.is_file() {
            continue;
        }
        let dst = dst_cfg_dir.join(fname);
        let should_copy = match (
            fs::metadata(&src).and_then(|m| m.modified()),
            fs::metadata(&dst).and_then(|m| m.modified()),
        ) {
            (Ok(sm), Ok(dm)) => sm > dm,
            (Ok(_), Err(_)) => true,
            _ => false,
        };
        if should_copy {
            let tmp = dst_cfg_dir.join(format!("{fname}.tmp"));
            if fs::copy(&src, &tmp).is_ok() {
                if dst.exists() {
                    let _ = fs::remove_file(&dst);
                }
                let _ = fs::rename(&tmp, &dst);
            }
        }
    }
}

fn prepare_sandbox_dir(
    data_dir: &Path,
    profile_dir: &Path,
    profile_id: &str,
    instance_id: &str,
) -> Result<PathBuf, String> {
    let short8: String = instance_id.chars().filter(|c| *c != '-').take(8).collect();
    let sandbox_dir = data_dir
        .join("instances")
        .join("_sandboxes")
        .join(format!("{profile_id}-{short8}"));

    if sandbox_dir.exists() {
        safe_remove_sandbox_dir(&sandbox_dir);
    }
    fs::create_dir_all(&sandbox_dir)
        .map_err(|e| format!("Failed creating sandbox directory: {e}"))?;

    // Isolated empty directories for saves, logs, and screenshots
    for isolated in ["saves", "logs", "screenshots"] {
        fs::create_dir_all(sandbox_dir.join(isolated))
            .map_err(|e| format!("Failed creating sandbox/{isolated}: {e}"))?;
    }

    // NTFS directory junctions to heavy read-only / native folders
    for folder in JUNCTION_FOLDERS {
        let link = sandbox_dir.join(folder);
        let target = profile_dir.join(folder);
        create_dir_junction(&link, &target)?;
    }

    // Snapshot copy config/ so keybinds, HUD, cosmetics, and DLSS DLLs are available safely
    let src_config = profile_dir.join("config");
    if src_config.is_dir() {
        copy_dir_recursive_safe(&src_config, &sandbox_dir.join("config"))?;
    }

    // Snapshot root game settings files
    for file in ROOT_SNAPSHOT_FILES {
        let src = profile_dir.join(file);
        if src.is_file() {
            let _ = fs::copy(&src, sandbox_dir.join(file));
        }
    }

    Ok(sandbox_dir)
}

pub fn cleanup_orphaned_sandboxes(data_dir: &Path) {
    let sandboxes_root = data_dir.join("instances").join("_sandboxes");
    if !sandboxes_root.is_dir() {
        return;
    }
    let Ok(entries) = fs::read_dir(&sandboxes_root) else {
        return;
    };
    for entry in entries.flatten() {
        let path = entry.path();
        if !path.is_dir() {
            continue;
        }
        // Check if logs/latest.log is actively held open by a live Minecraft process
        let latest_log = path.join("logs").join("latest.log");
        if latest_log.is_file() {
            if fs::OpenOptions::new().write(true).open(&latest_log).is_err() {
                continue;
            }
        }

        // Recover profile_id from "<profileId>-<8hex>"
        let dir_name = entry.file_name().to_string_lossy().to_string();
        if let Some((profile_id, _short)) = dir_name.rsplit_once('-') {
            let profile_dir = get_instance_dir(data_dir, profile_id);
            if profile_dir.is_dir() {
                rescue_sandbox_screenshots(&path, &profile_dir);
            }
        }
        safe_remove_sandbox_dir(&path);
    }
}

fn split_quoted_args(input: &str) -> Vec<String> {
    let mut args = Vec::new();
    let mut cur = String::new();
    let mut in_quotes = false;
    for ch in input.chars() {
        match ch {
            '"' => in_quotes = !in_quotes,
            c if c.is_whitespace() && !in_quotes => {
                if !cur.is_empty() {
                    args.push(std::mem::take(&mut cur));
                }
            }
            c => cur.push(c),
        }
    }
    if !cur.is_empty() {
        args.push(cur);
    }
    args
}

fn classify_log_level(line: &str, stream: &str) -> String {
    if line.contains("/ERROR]")
        || line.contains("[FATAL]")
        || line.contains("Exception")
        || line.contains("Error:")
    {
        "ERROR".to_string()
    } else if line.contains("/WARN]") || stream == "stderr" {
        "WARN".to_string()
    } else {
        "INFO".to_string()
    }
}

fn sync_dev_starclient_jar(
    profile_dir: &Path,
    settings: &crate::models::LauncherSettings,
    mc_version: &str,
    edition: StarClientEdition,
) -> Result<Option<String>, String> {
    let Some(dev_jar) = find_dev_starclient_jar_for_mc(settings, mc_version, Some(edition)) else {
        return Ok(None);
    };
    let mods_dir = profile_dir.join("mods");
    fs::create_dir_all(&mods_dir).map_err(|e| format!("Failed creating mods dir: {e}"))?;

    let target = mods_dir.join(&dev_jar.file_name);
    if let Ok(entries) = fs::read_dir(&mods_dir) {
        for entry in entries.flatten() {
            let p = entry.path();
            if !p.is_file() {
                continue;
            }
            let name = entry.file_name().to_string_lossy().to_string();
            let lower = name.to_ascii_lowercase();
            if lower.starts_with("starclient-")
                && lower.ends_with(".jar")
                && name != dev_jar.file_name
            {
                let _ = fs::remove_file(&p);
            }
        }
    }

    let src_meta = fs::metadata(&dev_jar.path).ok();
    let dst_meta = fs::metadata(&target).ok();
    let same = match (src_meta, dst_meta) {
        (Some(sm), Some(dm)) => sm.len() == dm.len() && sm.modified().ok() <= dm.modified().ok(),
        _ => false,
    };
    if !same {
        fs::copy(&dev_jar.path, &target)
            .map_err(|e| format!("Failed syncing {}: {e}", dev_jar.file_name))?;
    }

    Ok(Some(dev_jar.file_name))
}

fn build_jvm_args(
    profile: &Profile,
    natives_dir: &Path,
    mojang_jvm_args: &[String],
    fabric_jvm_args: &[String],
) -> Vec<String> {
    let mut args = Vec::new();
    let xms_mb = profile.ram_mb.min(1024).max(512);
    args.push(format!("-Xms{xms_mb}M"));
    args.push(format!("-Xmx{}M", profile.ram_mb.max(1024)));

    match profile.gc_preset {
        GcPreset::Zgc => {
            args.push("-XX:+UseZGC".to_string());
            args.push("-XX:+AlwaysPreTouch".to_string());
        }
        GcPreset::G1gc => {
            args.push("-XX:+UseG1GC".to_string());
            args.push("-XX:+ParallelRefProcEnabled".to_string());
            args.push("-XX:MaxGCPauseMillis=200".to_string());
            args.push("-XX:+UnlockExperimentalVMOptions".to_string());
            args.push("-XX:+DisableExplicitGC".to_string());
            args.push("-XX:G1NewSizePercent=30".to_string());
            args.push("-XX:G1MaxNewSizePercent=40".to_string());
            args.push("-XX:G1HeapRegionSize=8M".to_string());
        }
        GcPreset::Custom => {}
    }

    if profile.dlss_interposer_arg {
        args.push(r"-Dorg.lwjgl.vulkan.libname=config\starclient\dlss\sl.interposer.dll".to_string());
    }

    args.push(format!("-Djava.library.path={}", natives_dir.to_string_lossy()));
    args.push("-Dminecraft.launcher.brand=StarClientLauncher".to_string());
    args.push("-Dminecraft.launcher.version=0.2.0".to_string());

    for extra in fabric_jvm_args.iter().chain(mojang_jvm_args.iter()) {
        if extra == "-cp"
            || extra == "${classpath}"
            || extra.contains("${natives_directory}")
            || extra.contains("${launcher_name}")
            || extra.contains("${launcher_version}")
            || extra == "-XstartOnFirstThread"
        {
            continue;
        }
        args.push(extra.clone());
    }

    if !profile.custom_jvm_args.trim().is_empty() {
        args.extend(split_quoted_args(&profile.custom_jvm_args));
    }

    args
}

pub async fn launch_profile_task(
    app: AppHandle,
    http: Client,
    data_lock: Arc<Mutex<LauncherData>>,
    running_instances: RunningInstancesMap,
    profile_id: String,
    account_uuid_override: Option<String>,
    quick_play_server: Option<String>,
) -> Result<(), String> {
    let data_dir = get_data_dir()?;

    // Reap dead children and atomically reserve a unique slot + primary/sandbox mode
    reap_exited_instances(&running_instances).await;
    let instance_id = Uuid::new_v4().to_string();
    let (slot_number, is_sandbox, mut slot_guard) = {
        let running_guard = running_instances.lock().await;
        let mut res_guard = slot_reservations()
            .lock()
            .map_err(|_| "Slot reservation lock poisoned".to_string())?;

        let mut used = HashSet::new();
        for entry in running_guard.values() {
            if entry.state.profile_id == profile_id {
                used.insert(entry.state.slot_number);
            }
        }
        if let Some(reserved) = res_guard.get(&profile_id) {
            used.extend(reserved.iter().copied());
        }

        let is_sandbox = !used.is_empty();
        let slot_number = allocate_slot(&used);
        res_guard
            .entry(profile_id.clone())
            .or_default()
            .insert(slot_number);

        (
            slot_number,
            is_sandbox,
            SlotReservationGuard {
                profile_id: profile_id.clone(),
                slot_number,
                active: true,
            },
        )
    };

    let (mut profile, active_acc, all_accounts, settings) = {
        let data = data_lock.lock().await;
        let profile = data
            .profiles
            .iter()
            .find(|p| p.id == profile_id)
            .cloned()
            .ok_or_else(|| format!("Profile '{profile_id}' not found"))?;
        let acc_uuid = account_uuid_override
            .filter(|s| !s.trim().is_empty())
            .or_else(|| data.active_account_uuid.clone())
            .ok_or_else(|| {
                "No active account selected. Add or select an account first.".to_string()
            })?;
        let acc = data
            .accounts
            .iter()
            .find(|a| a.uuid == acc_uuid)
            .cloned()
            .ok_or_else(|| "Selected account not found. Please select an account.".to_string())?;
        (profile, acc, data.accounts.clone(), data.settings.clone())
    };

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            profile_id: profile.id.clone(),
            stage: "auth".to_string(),
            message: format!(
                "Preparing {} #{} for {}...",
                profile.name, slot_number, active_acc.username
            ),
            current: 0,
            total: 1,
            indeterminate: true,
        },
    );

    // Prepare credentials
    let (username, mc_uuid, mc_token, user_type) =
        if active_acc.account_type == AccountType::Microsoft {
            let secrets = load_account_secrets(&active_acc.uuid);
            let refreshed = if secrets
                .as_ref()
                .map(|s| !s.refresh_token.is_empty())
                .unwrap_or(false)
            {
                match refresh_microsoft_account(&http, &active_acc).await {
                    Ok((updated_acc, new_secrets)) => {
                        let mut data = data_lock.lock().await;
                        if let Some(slot) = data.accounts.iter_mut().find(|a| a.uuid == updated_acc.uuid) {
                            *slot = updated_acc.clone();
                        }
                        let _ = save_launcher_data(&data_dir, &data);
                        (updated_acc.username, updated_acc.uuid, new_secrets.access_token)
                    }
                    Err(err) => {
                        if let Ok(existing) = secrets {
                            if !existing.access_token.is_empty() {
                                (
                                    active_acc.username.clone(),
                                    active_acc.uuid.clone(),
                                    existing.access_token,
                                )
                            } else {
                                return Err(err);
                            }
                        } else {
                            return Err(err);
                        }
                    }
                }
            } else if let Ok(existing) = secrets {
                (
                    active_acc.username.clone(),
                    active_acc.uuid.clone(),
                    existing.access_token,
                )
            } else {
                return Err("Missing stored Microsoft session. Please sign in again.".to_string());
            };
            (refreshed.0, refreshed.1, refreshed.2, "msa")
        } else {
            (
                active_acc.username.clone(),
                active_acc.uuid.clone(),
                "0".to_string(),
                "legacy",
            )
        };

    let profile_dir = get_instance_dir(&data_dir, &profile.id);
    fs::create_dir_all(profile_dir.join("mods"))
        .map_err(|e| format!("Failed creating instance directories: {e}"))?;

    // Sync Star Client accounts.json and dev StarClient.jar only when primary
    if !is_sandbox {
        let _ = sync_accounts_to_profile(&profile_dir, &all_accounts);
        if profile.auto_sync_dev_jar
            && profile.star_client_compatible
            && settings.auto_sync_dev_starclient
        {
            let ed_label = match profile.star_client_edition {
                StarClientEdition::Lite => "Lite",
                StarClientEdition::Full => "Full",
            };
            let _ = app.emit(
                "launch-progress",
                LaunchProgressEvent {
                    profile_id: profile.id.clone(),
                    stage: "sync".to_string(),
                    message: format!("Syncing latest StarClient {ed_label} jar..."),
                    current: 0,
                    total: 1,
                    indeterminate: true,
                },
            );
            let _ = sync_dev_starclient_jar(
                &profile_dir,
                &settings,
                &profile.mc_version,
                profile.star_client_edition,
            );
        }
    }

    // Resolve Fabric loader if empty
    if profile.fabric_version.trim().is_empty() {
        let loaders = fetch_fabric_loaders(&http, &profile.mc_version).await?;
        let best = loaders
            .iter()
            .find(|l| l.stable)
            .or_else(|| loaders.first())
            .ok_or_else(|| {
                format!("No Fabric loader available for Minecraft {}", profile.mc_version)
            })?;
        profile.fabric_version = best.version.clone();
        let mut data = data_lock.lock().await;
        if let Some(p) = data.profiles.iter_mut().find(|p| p.id == profile.id) {
            p.fabric_version = profile.fabric_version.clone();
        }
        let _ = save_launcher_data(&data_dir, &data);
    }

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            profile_id: profile.id.clone(),
            stage: "metadata".to_string(),
            message: format!(
                "Resolving Minecraft {} + Fabric {}...",
                profile.mc_version, profile.fabric_version
            ),
            current: 0,
            total: 1,
            indeterminate: true,
        },
    );

    let mojang_json = ensure_mojang_version_json(&http, &data_dir, &profile.mc_version).await?;
    let fabric_json =
        ensure_fabric_profile_json(&http, &data_dir, &profile.mc_version, &profile.fabric_version)
            .await?;

    let resolved = resolve_and_download(
        &http,
        &data_dir,
        &profile_dir,
        &profile.mc_version,
        &mojang_json,
        &fabric_json,
        settings.download_concurrency,
        &app,
        &profile.id,
        is_sandbox,
    )
    .await?;

    // Resolve Java runtime
    let java_exe = if let Some(custom_java) = &profile.java_path {
        let p = PathBuf::from(custom_java);
        if p.is_file() {
            p
        } else {
            return Err(format!(
                "Configured Java executable was not found: {custom_java}"
            ));
        }
    } else {
        let runtimes = discover_java_runtimes(&data_dir);
        if let Some(rt) = pick_best_java_for_major(&runtimes, resolved.required_java_major) {
            PathBuf::from(rt.path)
        } else {
            let installed = install_adoptium_jdk(
                &http,
                &data_dir,
                resolved.required_java_major,
                &app,
                &profile.id,
            )
            .await?;
            PathBuf::from(installed.path)
        }
    };

    // Prepare gameDir (main profile dir for primary, ephemeral sandbox for #2+)
    let (game_dir, sandbox_dir_opt) = if is_sandbox {
        let _ = app.emit(
            "launch-progress",
            LaunchProgressEvent {
                profile_id: profile.id.clone(),
                stage: "sandbox".to_string(),
                message: format!("Creating isolated sandbox #{}...", slot_number),
                current: 0,
                total: 1,
                indeterminate: true,
            },
        );
        let sb = prepare_sandbox_dir(&data_dir, &profile_dir, &profile.id, &instance_id)?;
        let _ = sync_accounts_to_profile(&sb, &all_accounts);
        (sb.clone(), Some(sb))
    } else {
        (profile_dir.clone(), None)
    };

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            profile_id: profile.id.clone(),
            stage: "launching".to_string(),
            message: format!(
                "Launching {} #{}{}...",
                profile.name,
                slot_number,
                if is_sandbox { " [Sandbox]" } else { "" }
            ),
            current: 1,
            total: 1,
            indeterminate: true,
        },
    );

    let natives_dir = profile_dir.join("natives");
    let jvm_args = build_jvm_args(
        &profile,
        &natives_dir,
        &resolved.mojang_jvm_args,
        &resolved.fabric_jvm_args,
    );

    let cp_joined = resolved
        .classpath_jars
        .iter()
        .map(|p| p.to_string_lossy().to_string())
        .collect::<Vec<_>>()
        .join(";");

    let assets_root = data_dir.join("assets").to_string_lossy().to_string();
    let mut vars: HashMap<&str, String> = HashMap::new();
    vars.insert("${auth_player_name}", username.clone());
    vars.insert(
        "${version_name}",
        format!("fabric-loader-{}-{}", profile.fabric_version, profile.mc_version),
    );
    vars.insert("${game_directory}", game_dir.to_string_lossy().to_string());
    vars.insert("${assets_root}", assets_root.clone());
    vars.insert("${game_assets}", assets_root);
    vars.insert("${assets_index_name}", resolved.asset_index_id.clone());
    vars.insert("${auth_uuid}", mc_uuid.clone());
    vars.insert("${auth_access_token}", mc_token);
    vars.insert("${user_type}", user_type.to_string());
    vars.insert("${version_type}", "release".to_string());
    vars.insert("${clientid}", "00000000402b5328".to_string());
    vars.insert("${auth_xuid}", "0".to_string());
    vars.insert("${user_properties}", "{}".to_string());

    let mut game_args = Vec::new();
    for raw_arg in resolved
        .mojang_game_args
        .iter()
        .chain(resolved.fabric_game_args.iter())
    {
        let mut expanded = raw_arg.clone();
        for (k, v) in &vars {
            if expanded.contains(k) {
                expanded = expanded.replace(k, v);
            }
        }
        game_args.push(expanded);
    }

    if let Some(server_ip) = quick_play_server {
        let clean_ip = server_ip.trim();
        if !clean_ip.is_empty() {
            game_args.push("--quickPlayMultiplayer".to_string());
            game_args.push(clean_ip.to_string());
        }
    }

    let mut cmd = Command::new(&java_exe);
    cmd.current_dir(&game_dir)
        .creation_flags(CREATE_NO_WINDOW)
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .args(&jvm_args)
        .arg("-cp")
        .arg(&cp_joined)
        .arg(&resolved.main_class)
        .args(&game_args);

    let mut child = match cmd.spawn() {
        Ok(c) => c,
        Err(e) => {
            if let Some(ref sb) = sandbox_dir_opt {
                safe_remove_sandbox_dir(sb);
            }
            return Err(format!("Failed starting Java process: {e}"));
        }
    };

    let pid = child.id().unwrap_or(0);
    let stdout = child.stdout.take();
    let stderr = child.stderr.take();
    let started_at_ms = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as u64)
        .unwrap_or(0);

    let instance_state = RunningInstanceState {
        instance_id: instance_id.clone(),
        profile_id: profile.id.clone(),
        profile_name: profile.name.clone(),
        slot_number,
        account_uuid: mc_uuid,
        account_username: username,
        ram_mb: profile.ram_mb,
        pid,
        is_sandbox,
        sandbox_dir: sandbox_dir_opt
            .as_ref()
            .map(|p| p.to_string_lossy().to_string()),
        started_at_ms,
    };

    {
        let mut guard = running_instances.lock().await;
        guard.insert(
            instance_id.clone(),
            RunningInstanceEntry {
                state: instance_state.clone(),
                child,
            },
        );
        slot_guard.release();
    }

    // Update last_played_at
    {
        let mut data = data_lock.lock().await;
        if let Some(p) = data.profiles.iter_mut().find(|p| p.id == profile.id) {
            p.last_played_at = Some(chrono::Utc::now().to_rfc3339());
        }
        let _ = save_launcher_data(&data_dir, &data);
    }

    let _ = app.emit("game-started", instance_state);

    let tail_lines = Arc::new(Mutex::new(VecDeque::<String>::with_capacity(140)));

    let spawn_reader = |reader_opt: Option<Box<dyn tokio::io::AsyncRead + Unpin + Send>>,
                        stream_name: &'static str,
                        app: AppHandle,
                        instance_id: String,
                        profile_id: String,
                        tail_lines: Arc<Mutex<VecDeque<String>>>| {
        tokio::spawn(async move {
            let Some(reader) = reader_opt else {
                return;
            };
            let mut lines = BufReader::new(reader).lines();
            while let Ok(Some(line)) = lines.next_line().await {
                if let Some(timing) = parse_startup_timing(&instance_id, &profile_id, &line) {
                    let _ = app.emit("startup-timing", timing);
                }
                let level = classify_log_level(&line, stream_name);
                let _ = app.emit(
                    "game-log",
                    GameLogEvent {
                        instance_id: instance_id.clone(),
                        profile_id: profile_id.clone(),
                        timestamp: chrono::Local::now().format("%H:%M:%S").to_string(),
                        level,
                        stream: stream_name.to_string(),
                        line: line.clone(),
                    },
                );
                let mut tail = tail_lines.lock().await;
                if tail.len() >= 140 {
                    tail.pop_front();
                }
                tail.push_back(line);
            }
        })
    };

    let out_handle = spawn_reader(
        stdout.map(|s| Box::new(s) as Box<dyn tokio::io::AsyncRead + Unpin + Send>),
        "stdout",
        app.clone(),
        instance_id.clone(),
        profile.id.clone(),
        Arc::clone(&tail_lines),
    );
    let err_handle = spawn_reader(
        stderr.map(|s| Box::new(s) as Box<dyn tokio::io::AsyncRead + Unpin + Send>),
        "stderr",
        app.clone(),
        instance_id.clone(),
        profile.id.clone(),
        Arc::clone(&tail_lines),
    );

    // Poll process exit without holding lock continuously
    let exit_code: Option<i32> = loop {
        tokio::time::sleep(std::time::Duration::from_millis(300)).await;
        let mut guard = running_instances.lock().await;
        match guard.get_mut(&instance_id) {
            Some(entry) => match entry.child.try_wait() {
                Ok(Some(status)) => {
                    guard.remove(&instance_id);
                    break status.code();
                }
                Ok(None) => {}
                Err(_) => {
                    guard.remove(&instance_id);
                    break None;
                }
            },
            None => break None,
        }
    };

    let _ = out_handle.await;
    let _ = err_handle.await;

    // Sandbox smart cleanup on exit
    if let Some(ref sb) = sandbox_dir_opt {
        rescue_sandbox_screenshots(sb, &profile_dir);
        let any_other_running_for_profile = {
            reap_exited_instances(&running_instances).await;
            let guard = running_instances.lock().await;
            guard.values().any(|e| e.state.profile_id == profile.id)
        };
        if !any_other_running_for_profile {
            sync_back_sandbox_starclient_configs(sb, &profile_dir);
        }
        safe_remove_sandbox_dir(sb);
    }

    let snapshot: Vec<String> = tail_lines.lock().await.iter().cloned().collect();
    let mut sys = sysinfo::System::new();
    sys.refresh_memory();
    let total_ram_mb = (sys.total_memory() / (1024 * 1024)) as u32;
    if let Some(diagnosis) = analyze_crash_with_profile(
        &instance_id,
        &profile.id,
        &snapshot,
        exit_code,
        Some(&profile_dir),
        total_ram_mb,
    ) {
        let _ = app.emit("crash-diagnosis", diagnosis);
    }
    let _ = app.emit(
        "game-exit",
        GameExitEvent {
            instance_id,
            profile_id: profile.id,
            exit_code,
        },
    );

    Ok(())
}
