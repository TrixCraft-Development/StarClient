pub mod auth;
pub mod bundles;
pub mod content;
pub mod curseforge;
pub mod diagnostics;
pub mod dlss;
pub mod downloader;
pub mod gallery;
pub mod java;
pub mod launch;
pub mod models;
pub mod modrinth;
pub mod servers;
pub mod star_pass;
pub mod starclient_cfg;
pub mod storage;
pub mod studio;
pub mod updater;
pub mod versions;
pub mod worlds;

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;

use reqwest::Client;
use sysinfo::System;
use tauri::{AppHandle, Emitter, State};
use tauri_plugin_opener::OpenerExt;
use tokio::sync::Mutex;

use crate::auth::{
    create_offline_account, delete_account_secrets, poll_and_complete_login,
    refresh_microsoft_account, request_device_code,
};
use crate::content::{
    apply_mod_updates, check_mod_updates, delete_content_item, import_content_file,
    inspect_profile_mod_compatibility, install_modrinth_project, install_modrinth_project_with_deps,
    install_performance_pack, list_installed_content, search_modrinth, toggle_content_item,
};
use crate::dlss::{copy_dlss_dlls_from_folder, inspect_dlss_status, profile_dlss_dir};
use crate::gallery::{delete_screenshot, list_screenshots};
use crate::java::{discover_java_runtimes, install_adoptium_jdk};
use crate::launch::{
    cleanup_orphaned_sandboxes, launch_profile_task, reap_exited_instances, RunningInstancesMap,
};
use crate::models::{
    AccountPublic, DailyClaimResponse, DeviceCodeSession, DevJarInfo, DlssStatus,
    FabricLoaderInfo, FetchedPlayerSkin, InstalledContentItem, JavaRuntime, LauncherData,
    LauncherSettings, McVersionInfo, ModBatchUpdateResult, ModCompatibilityReport,
    ModInstallResult, ModUpdateEntry, ModrinthCandidate, ModrinthSearchHit, MojangCape,
    PerformancePackResult, Profile, RegionFileInfo, RegionMapData, RunningInstanceState,
    SavedServer, ScreenshotItem, StarAccountCosmetics, StarClientBackupEntry,
    StarClientModuleProfile, StarCoinsBundlePurchaseResponse, StarCosmeticsBundle, SystemInfo,
    UpdateCheckResult, WardrobeSkin, WorldDetails, WorldSummary,
};
use crate::modrinth::{
    export_profile_mrpack, import_modrinth_profile_sync, import_mrpack_profile,
    scan_modrinth_profiles,
};
use crate::servers::{add_saved_server, list_saved_servers, remove_saved_server};
use crate::starclient_cfg::{
    create_starclient_backup, delete_starclient_backup, get_starclient_profiles,
    list_starclient_backups, restore_starclient_backup, set_active_starclient_profile,
};
use crate::storage::{
    find_latest_dev_starclient_jar, get_data_dir, get_instance_dir, is_starclient_compatible,
    load_launcher_data, save_launcher_data, unique_profile_id,
};
use crate::studio::{
    buy_starclient_cosmetic, claim_daily_star_coins, delete_wardrobe_skin, fetch_player_skin,
    get_mojang_capes, get_starclient_cosmetics, get_starclient_store_url, list_wardrobe_skins,
    purchase_star_coins_bundle, resolve_account_rank_name, save_starclient_cosmetics,
    save_wardrobe_skin, set_mojang_cape, upload_skin_to_mojang,
};
use crate::versions::{fetch_fabric_loaders, fetch_minecraft_versions};
use crate::worlds::{
    backup_world, clone_world, delete_world, import_world_zip, list_world_regions, list_worlds,
    load_world_details, prune_region_chunks, render_region_map, save_world_details,
};

pub struct AppState {
    pub data_dir: PathBuf,
    pub data: Arc<Mutex<LauncherData>>,
    pub http: Client,
    pub running_instances: RunningInstancesMap,
    pub auth_cancel: Arc<Mutex<Option<Arc<AtomicBool>>>>,
}

async fn assert_profile_not_running(
    state: &State<'_, AppState>,
    profile_id: &str,
) -> Result<(), String> {
    reap_exited_instances(&state.running_instances).await;
    let guard = state.running_instances.lock().await;
    if guard.values().any(|e| e.state.profile_id == profile_id) {
        return Err(
            "Stop all running instances of this profile before modifying its mods or worlds."
                .to_string(),
        );
    }
    Ok(())
}

fn to_public_accounts(data: &LauncherData, data_dir: &Path) -> Vec<AccountPublic> {
    let active_dir = data
        .active_profile_id
        .as_deref()
        .map(|id| get_instance_dir(data_dir, id));
    let active_uuid = data.active_account_uuid.as_deref();
    data.accounts
        .iter()
        .map(|a| AccountPublic {
            id: a.id.clone(),
            account_type: a.account_type,
            username: a.username.clone(),
            uuid: a.uuid.clone(),
            active: active_uuid == Some(a.uuid.as_str()),
            has_refresh_token: a.has_refresh_token,
            rank: resolve_account_rank_name(
                active_dir.as_deref(),
                &data.settings,
                &a.uuid,
                Some(&a.username),
            ),
        })
        .collect()
}

#[tauri::command]
async fn get_system_info(state: State<'_, AppState>) -> Result<SystemInfo, String> {
    let mut sys = System::new();
    sys.refresh_memory();
    let total_mb = (sys.total_memory() / (1024 * 1024)) as u32;
    let rec_max = (total_mb.saturating_sub(2048)).clamp(2048, 16384);
    let cpu_cores = std::thread::available_parallelism()
        .map(|n| n.get())
        .unwrap_or(4);
    let data = state.data.lock().await;
    let dev_jar = find_latest_dev_starclient_jar(&data.settings).map(|j| j.path);
    Ok(SystemInfo {
        total_ram_mb: total_mb,
        recommended_max_ram_mb: rec_max,
        cpu_cores,
        data_dir: state.data_dir.to_string_lossy().to_string(),
        dev_jar_path: dev_jar,
    })
}

#[tauri::command]
async fn get_dev_jar_info(state: State<'_, AppState>) -> Result<Option<DevJarInfo>, String> {
    let data = state.data.lock().await;
    Ok(find_latest_dev_starclient_jar(&data.settings))
}

#[tauri::command]
async fn get_profiles(state: State<'_, AppState>) -> Result<(Vec<Profile>, Option<String>), String> {
    let data = state.data.lock().await;
    Ok((data.profiles.clone(), data.active_profile_id.clone()))
}

#[tauri::command]
async fn create_profile(
    state: State<'_, AppState>,
    name: String,
    mc_version: String,
    fabric_version: String,
) -> Result<Profile, String> {
    let clean_name = name.trim().to_string();
    if clean_name.is_empty() {
        return Err("Profile name cannot be empty".to_string());
    }

    let mut data = state.data.lock().await;
    let existing_ids: Vec<String> = data.profiles.iter().map(|p| p.id.clone()).collect();
    let id = unique_profile_id(&existing_ids, &clean_name);
    let instance_dir = get_instance_dir(&state.data_dir, &id);
    std::fs::create_dir_all(instance_dir.join("mods"))
        .map_err(|e| format!("Failed creating instance folder: {e}"))?;

    let compat = is_starclient_compatible(&mc_version);
    let profile = Profile {
        id: id.clone(),
        name: clean_name,
        mc_version,
        fabric_version,
        star_client_compatible: compat,
        star_client_edition: crate::models::StarClientEdition::Full,
        auto_sync_dev_jar: compat,
        aot_fast_boot: false,
        ram_mb: data.settings.default_ram_mb,
        gc_preset: data.settings.default_gc_preset,
        custom_jvm_args: String::new(),
        java_path: None,
        dlss_interposer_arg: false,
        imported_from: None,
        last_played_at: None,
        created_at: chrono::Utc::now().to_rfc3339(),
    };

    data.profiles.push(profile.clone());
    if data.active_profile_id.is_none() {
        data.active_profile_id = Some(id);
    }
    save_launcher_data(&state.data_dir, &data)?;
    Ok(profile)
}

#[tauri::command]
async fn update_profile(state: State<'_, AppState>, profile: Profile) -> Result<Profile, String> {
    let mut data = state.data.lock().await;
    let Some(slot) = data.profiles.iter_mut().find(|p| p.id == profile.id) else {
        return Err("Profile not found".to_string());
    };
    *slot = profile.clone();
    save_launcher_data(&state.data_dir, &data)?;
    Ok(profile)
}

#[tauri::command]
async fn delete_profile(state: State<'_, AppState>, profile_id: String) -> Result<(), String> {
    let mut data = state.data.lock().await;
    data.profiles.retain(|p| p.id != profile_id);
    if data.active_profile_id.as_deref() == Some(profile_id.as_str()) {
        data.active_profile_id = data.profiles.first().map(|p| p.id.clone());
    }
    save_launcher_data(&state.data_dir, &data)?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    if dir.is_dir() {
        let _ = std::fs::remove_dir_all(dir);
    }
    Ok(())
}

#[tauri::command]
async fn duplicate_profile(state: State<'_, AppState>, profile_id: String) -> Result<Profile, String> {
    let data_dir = state.data_dir.clone();
    let (src_profile, existing_ids) = {
        let data = state.data.lock().await;
        let src = data
            .profiles
            .iter()
            .find(|p| p.id == profile_id)
            .cloned()
            .ok_or_else(|| "Source profile not found".to_string())?;
        let ids: Vec<String> = data.profiles.iter().map(|p| p.id.clone()).collect();
        (src, ids)
    };

    let new_name = format!("{} (Copy)", src_profile.name);
    let new_id = unique_profile_id(&existing_ids, &new_name);
    let src_dir = get_instance_dir(&data_dir, &src_profile.id);
    let dst_dir = get_instance_dir(&data_dir, &new_id);

    tokio::task::spawn_blocking(move || -> Result<(), String> {
        if src_dir.is_dir() {
            copy_dir_all(&src_dir, &dst_dir)?;
        } else {
            std::fs::create_dir_all(dst_dir.join("mods")).map_err(|e| e.to_string())?;
        }
        Ok(())
    })
    .await
    .map_err(|e| e.to_string())??;

    let mut cloned = src_profile;
    cloned.id = new_id;
    cloned.name = new_name;
    cloned.last_played_at = None;
    cloned.created_at = chrono::Utc::now().to_rfc3339();

    let mut data = state.data.lock().await;
    data.profiles.push(cloned.clone());
    save_launcher_data(&data_dir, &data)?;
    Ok(cloned)
}

fn copy_dir_all(src: &std::path::Path, dst: &std::path::Path) -> Result<(), String> {
    std::fs::create_dir_all(dst).map_err(|e| e.to_string())?;
    for entry in std::fs::read_dir(src).map_err(|e| e.to_string())?.flatten() {
        let p = entry.path();
        let target = dst.join(entry.file_name());
        if p.is_dir() {
            copy_dir_all(&p, &target)?;
        } else if p.is_file() {
            std::fs::copy(&p, &target).map_err(|e| e.to_string())?;
        }
    }
    Ok(())
}

#[tauri::command]
async fn set_active_profile(state: State<'_, AppState>, profile_id: String) -> Result<(), String> {
    let mut data = state.data.lock().await;
    if !data.profiles.iter().any(|p| p.id == profile_id) {
        return Err("Profile not found".to_string());
    }
    data.active_profile_id = Some(profile_id);
    save_launcher_data(&state.data_dir, &data)?;
    Ok(())
}

#[tauri::command]
async fn get_minecraft_versions(
    state: State<'_, AppState>,
    include_snapshots: bool,
) -> Result<Vec<McVersionInfo>, String> {
    fetch_minecraft_versions(&state.http, include_snapshots).await
}

#[tauri::command]
async fn get_fabric_loaders(
    state: State<'_, AppState>,
    mc_version: String,
) -> Result<Vec<FabricLoaderInfo>, String> {
    fetch_fabric_loaders(&state.http, &mc_version).await
}

#[tauri::command]
async fn scan_modrinth_candidates() -> Result<Vec<ModrinthCandidate>, String> {
    tokio::task::spawn_blocking(scan_modrinth_profiles)
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn import_modrinth_profile(
    state: State<'_, AppState>,
    source_path: String,
    name: String,
    mc_version: String,
    fabric_version: String,
) -> Result<Profile, String> {
    let data_dir = state.data_dir.clone();
    let (existing_ids, default_ram, default_gc) = {
        let data = state.data.lock().await;
        (
            data.profiles.iter().map(|p| p.id.clone()).collect::<Vec<_>>(),
            data.settings.default_ram_mb,
            data.settings.default_gc_preset,
        )
    };

    let src = PathBuf::from(source_path);
    let profile = tokio::task::spawn_blocking(move || {
        import_modrinth_profile_sync(
            &data_dir,
            &existing_ids,
            &src,
            name,
            mc_version,
            fabric_version,
            default_ram,
            default_gc,
        )
    })
    .await
    .map_err(|e| e.to_string())??;

    let mut data = state.data.lock().await;
    data.profiles.push(profile.clone());
    data.active_profile_id = Some(profile.id.clone());
    save_launcher_data(&state.data_dir, &data)?;
    Ok(profile)
}

#[tauri::command]
async fn get_accounts(state: State<'_, AppState>) -> Result<Vec<AccountPublic>, String> {
    let data = state.data.lock().await;
    Ok(to_public_accounts(&data, &state.data_dir))
}

#[tauri::command]
async fn add_offline_account(
    state: State<'_, AppState>,
    username: String,
) -> Result<Vec<AccountPublic>, String> {
    let created = create_offline_account(&username)?;
    let mut data = state.data.lock().await;
    if !data.accounts.iter().any(|a| a.uuid == created.uuid) {
        data.accounts.push(created.clone());
    }
    data.active_account_uuid = Some(created.uuid);
    save_launcher_data(&state.data_dir, &data)?;
    Ok(to_public_accounts(&data, &state.data_dir))
}

#[tauri::command]
async fn start_microsoft_login(state: State<'_, AppState>) -> Result<DeviceCodeSession, String> {
    request_device_code(&state.http).await
}

#[tauri::command]
async fn poll_microsoft_login(
    app: AppHandle,
    state: State<'_, AppState>,
    session: DeviceCodeSession,
) -> Result<Vec<AccountPublic>, String> {
    let cancel_flag = Arc::new(AtomicBool::new(false));
    {
        let mut guard = state.auth_cancel.lock().await;
        if let Some(prev) = guard.take() {
            prev.store(true, Ordering::Relaxed);
        }
        *guard = Some(Arc::clone(&cancel_flag));
    }

    let res = poll_and_complete_login(&state.http, &session, Arc::clone(&cancel_flag), &app).await;
    {
        let mut guard = state.auth_cancel.lock().await;
        *guard = None;
    }

    let (stored, _) = res?;
    let mut data = state.data.lock().await;
    if let Some(slot) = data.accounts.iter_mut().find(|a| a.uuid == stored.uuid) {
        *slot = stored.clone();
    } else {
        data.accounts.push(stored.clone());
    }
    data.active_account_uuid = Some(stored.uuid);
    save_launcher_data(&state.data_dir, &data)?;
    Ok(to_public_accounts(&data, &state.data_dir))
}

#[tauri::command]
async fn cancel_microsoft_login(state: State<'_, AppState>) -> Result<(), String> {
    let mut guard = state.auth_cancel.lock().await;
    if let Some(flag) = guard.take() {
        flag.store(true, Ordering::Relaxed);
    }
    Ok(())
}

#[tauri::command]
async fn refresh_account_token(
    state: State<'_, AppState>,
    uuid: String,
) -> Result<Vec<AccountPublic>, String> {
    let acc = {
        let data = state.data.lock().await;
        data.accounts
            .iter()
            .find(|a| a.uuid == uuid)
            .cloned()
            .ok_or_else(|| "Account not found".to_string())?
    };
    let (updated, _) = refresh_microsoft_account(&state.http, &acc).await?;
    let mut data = state.data.lock().await;
    if let Some(slot) = data.accounts.iter_mut().find(|a| a.uuid == updated.uuid) {
        *slot = updated;
    }
    save_launcher_data(&state.data_dir, &data)?;
    Ok(to_public_accounts(&data, &state.data_dir))
}

#[tauri::command]
async fn set_active_account(
    state: State<'_, AppState>,
    uuid: String,
) -> Result<Vec<AccountPublic>, String> {
    let mut data = state.data.lock().await;
    if !data.accounts.iter().any(|a| a.uuid == uuid) {
        return Err("Account not found".to_string());
    }
    data.active_account_uuid = Some(uuid);
    save_launcher_data(&state.data_dir, &data)?;
    Ok(to_public_accounts(&data, &state.data_dir))
}

#[tauri::command]
async fn remove_account(
    state: State<'_, AppState>,
    uuid: String,
) -> Result<Vec<AccountPublic>, String> {
    delete_account_secrets(&uuid);
    let mut data = state.data.lock().await;
    data.accounts.retain(|a| a.uuid != uuid);
    if data.active_account_uuid.as_deref() == Some(uuid.as_str()) {
        data.active_account_uuid = data.accounts.first().map(|a| a.uuid.clone());
    }
    save_launcher_data(&state.data_dir, &data)?;
    Ok(to_public_accounts(&data, &state.data_dir))
}

#[tauri::command]
async fn list_java_runtimes(state: State<'_, AppState>) -> Result<Vec<JavaRuntime>, String> {
    let data_dir = state.data_dir.clone();
    tokio::task::spawn_blocking(move || discover_java_runtimes(&data_dir))
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn install_java_runtime(
    app: AppHandle,
    state: State<'_, AppState>,
    major_version: u32,
) -> Result<JavaRuntime, String> {
    install_adoptium_jdk(&state.http, &state.data_dir, major_version, &app, "").await
}

#[tauri::command]
async fn inspect_profile_dlss(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<DlssStatus, String> {
    let data = state.data.lock().await;
    let profile = data
        .profiles
        .iter()
        .find(|p| p.id == profile_id)
        .ok_or_else(|| "Profile not found".to_string())?;
    Ok(inspect_dlss_status(&state.data_dir, profile))
}

#[tauri::command]
async fn copy_dlss_from_folder(
    state: State<'_, AppState>,
    profile_id: String,
    source_dir: String,
) -> Result<DlssStatus, String> {
    let profile_dir = get_instance_dir(&state.data_dir, &profile_id);
    copy_dlss_dlls_from_folder(&PathBuf::from(source_dir), &profile_dir)?;
    let data = state.data.lock().await;
    let profile = data
        .profiles
        .iter()
        .find(|p| p.id == profile_id)
        .ok_or_else(|| "Profile not found".to_string())?;
    Ok(inspect_dlss_status(&state.data_dir, profile))
}

#[tauri::command]
async fn open_profile_folder(
    app: AppHandle,
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<(), String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    std::fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    app.opener()
        .open_path(dir.to_string_lossy(), None::<&str>)
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn open_dlss_folder(
    app: AppHandle,
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<(), String> {
    let dlss_dir = profile_dlss_dir(&get_instance_dir(&state.data_dir, &profile_id));
    std::fs::create_dir_all(&dlss_dir).map_err(|e| e.to_string())?;
    app.opener()
        .open_path(dlss_dir.to_string_lossy(), None::<&str>)
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn open_launcher_data_folder(
    app: AppHandle,
    state: State<'_, AppState>,
) -> Result<(), String> {
    app.opener()
        .open_path(state.data_dir.to_string_lossy(), None::<&str>)
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn get_settings(state: State<'_, AppState>) -> Result<LauncherSettings, String> {
    Ok(state.data.lock().await.settings.clone())
}

#[tauri::command]
async fn update_settings(
    state: State<'_, AppState>,
    settings: LauncherSettings,
) -> Result<LauncherSettings, String> {
    let mut data = state.data.lock().await;
    data.settings = LauncherSettings {
        default_ram_mb: settings.default_ram_mb.clamp(1024, 65536),
        default_gc_preset: settings.default_gc_preset,
        download_concurrency: settings.download_concurrency.clamp(2, 24),
        dev_build_libs_dir: settings.dev_build_libs_dir,
        auto_sync_dev_starclient: settings.auto_sync_dev_starclient,
        update_manifest_url: settings
            .update_manifest_url
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty()),
        auto_check_updates: settings.auto_check_updates,
        curseforge_api_key: settings
            .curseforge_api_key
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty()),
    };
    save_launcher_data(&state.data_dir, &data)?;
    Ok(data.settings.clone())
}

#[tauri::command]
async fn get_running_instances(
    state: State<'_, AppState>,
) -> Result<Vec<RunningInstanceState>, String> {
    reap_exited_instances(&state.running_instances).await;
    let guard = state.running_instances.lock().await;
    let mut list: Vec<RunningInstanceState> =
        guard.values().map(|e| e.state.clone()).collect();
    list.sort_by(|a, b| a.started_at_ms.cmp(&b.started_at_ms));
    Ok(list)
}

#[tauri::command]
async fn launch_game(
    app: AppHandle,
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: Option<String>,
    quick_play_server: Option<String>,
) -> Result<(), String> {
    let http = state.http.clone();
    let data = Arc::clone(&state.data);
    let running_instances = Arc::clone(&state.running_instances);

    tokio::spawn(async move {
        if let Err(err) = launch_profile_task(
            app.clone(),
            http,
            data,
            running_instances,
            profile_id.clone(),
            account_uuid,
            quick_play_server,
        )
        .await
        {
            let _ = app.emit("launch-error", (profile_id, err));
        }
    });

    Ok(())
}

#[tauri::command]
async fn kill_running_instance(
    state: State<'_, AppState>,
    instance_id: String,
) -> Result<(), String> {
    let mut guard = state.running_instances.lock().await;
    if let Some(mut entry) = guard.remove(&instance_id) {
        entry
            .child
            .kill()
            .await
            .map_err(|e| format!("Failed stopping Minecraft process: {e}"))?;
    }
    Ok(())
}

#[tauri::command]
async fn kill_all_running_instances(state: State<'_, AppState>) -> Result<(), String> {
    let mut guard = state.running_instances.lock().await;
    let entries: Vec<_> = guard.drain().collect();
    drop(guard);
    for (_, mut entry) in entries {
        let _ = entry.child.kill().await;
    }
    Ok(())
}

// --- Milestone 2 Commands ---

#[tauri::command]
async fn cmd_list_installed_content(
    state: State<'_, AppState>,
    profile_id: String,
    kind: String,
) -> Result<Vec<InstalledContentItem>, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    list_installed_content(&dir, &kind)
}

#[tauri::command]
async fn cmd_toggle_content_item(
    state: State<'_, AppState>,
    profile_id: String,
    path: String,
) -> Result<bool, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    toggle_content_item(&dir, &path)
}

#[tauri::command]
async fn cmd_delete_content_item(
    state: State<'_, AppState>,
    profile_id: String,
    path: String,
) -> Result<(), String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    delete_content_item(&dir, &path)
}

#[tauri::command]
async fn cmd_import_content_file(
    state: State<'_, AppState>,
    profile_id: String,
    source_path: String,
    kind: String,
) -> Result<String, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    import_content_file(&PathBuf::from(source_path), &dir, &kind)
}

#[tauri::command]
async fn cmd_search_modrinth(
    state: State<'_, AppState>,
    query: String,
    kind: String,
    mc_version: String,
) -> Result<Vec<ModrinthSearchHit>, String> {
    search_modrinth(&state.http, &query, &kind, &mc_version, 24).await
}

#[tauri::command]
async fn cmd_install_modrinth_project(
    state: State<'_, AppState>,
    profile_id: String,
    project_id: String,
    kind: String,
    mc_version: String,
) -> Result<String, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    install_modrinth_project(&state.http, &dir, &project_id, &kind, &mc_version).await
}

#[tauri::command]
async fn cmd_install_modrinth_project_with_deps(
    state: State<'_, AppState>,
    profile_id: String,
    project_id: String,
    kind: String,
    mc_version: String,
) -> Result<ModInstallResult, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    install_modrinth_project_with_deps(&state.http, &dir, &project_id, &kind, &mc_version).await
}

#[tauri::command]
async fn cmd_check_mod_updates(
    state: State<'_, AppState>,
    profile_id: String,
    mc_version: String,
) -> Result<Vec<ModUpdateEntry>, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    check_mod_updates(&state.http, &dir, &mc_version).await
}

#[tauri::command]
async fn cmd_apply_mod_updates(
    state: State<'_, AppState>,
    profile_id: String,
    updates: Vec<ModUpdateEntry>,
) -> Result<ModBatchUpdateResult, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    apply_mod_updates(&state.http, &dir, updates).await
}

#[tauri::command]
async fn cmd_inspect_mod_compatibility(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<ModCompatibilityReport, String> {
    let mc_version = {
        let data = state.data.lock().await;
        data.profiles
            .iter()
            .find(|p| p.id == profile_id)
            .map(|p| p.mc_version.clone())
            .ok_or_else(|| "Profile not found".to_string())?
    };
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    inspect_profile_mod_compatibility(&dir, &mc_version)
}

#[tauri::command]
async fn cmd_install_performance_pack(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<PerformancePackResult, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let mc_version = {
        let data = state.data.lock().await;
        data.profiles
            .iter()
            .find(|p| p.id == profile_id)
            .map(|p| p.mc_version.clone())
            .ok_or_else(|| "Profile not found".to_string())?
    };
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    install_performance_pack(&state.http, &dir, &mc_version).await
}

#[tauri::command]
async fn cmd_import_mrpack_profile(
    state: State<'_, AppState>,
    mrpack_path: String,
    name: Option<String>,
) -> Result<Profile, String> {
    let (existing_ids, concurrency, default_ram_mb, default_gc_preset) = {
        let data = state.data.lock().await;
        (
            data.profiles.iter().map(|p| p.id.clone()).collect::<Vec<_>>(),
            data.settings.download_concurrency,
            data.settings.default_ram_mb,
            data.settings.default_gc_preset,
        )
    };
    let profile = import_mrpack_profile(
        &state.http,
        &state.data_dir,
        &existing_ids,
        &PathBuf::from(mrpack_path.trim()),
        name,
        concurrency,
        default_ram_mb,
        default_gc_preset,
    )
    .await?;

    let mut data = state.data.lock().await;
    data.active_profile_id = Some(profile.id.clone());
    data.profiles.push(profile.clone());
    save_launcher_data(&state.data_dir, &data)?;
    Ok(profile)
}

#[tauri::command]
async fn cmd_export_profile_mrpack(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<String, String> {
    let profile = {
        let data = state.data.lock().await;
        data.profiles
            .iter()
            .find(|p| p.id == profile_id)
            .cloned()
            .ok_or_else(|| "Profile not found".to_string())?
    };
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let ts = chrono::Local::now().format("%Y%m%d-%H%M%S");
    let exports_dir = state.data_dir.join("exports");
    let out_path = exports_dir.join(format!("{}-{}.mrpack", profile.id, ts));
    export_profile_mrpack(&state.http, &profile, &dir, &out_path).await
}

#[tauri::command]
async fn cmd_check_for_updates(
    state: State<'_, AppState>,
    profile_id: Option<String>,
) -> Result<UpdateCheckResult, String> {
    let (settings, active_profile) = {
        let data = state.data.lock().await;
        let target_id = profile_id
            .or_else(|| data.active_profile_id.clone())
            .or_else(|| data.profiles.first().map(|p| p.id.clone()));
        let prof = target_id
            .as_deref()
            .and_then(|id| data.profiles.iter().find(|p| p.id == id))
            .cloned();
        (data.settings.clone(), prof)
    };
    Ok(crate::updater::check_for_updates(
        &state.http,
        &state.data_dir,
        &settings,
        active_profile.as_ref(),
    )
    .await)
}

#[tauri::command]
async fn cmd_apply_starclient_mod_update(
    state: State<'_, AppState>,
    profile_id: String,
    source: String,
) -> Result<String, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    crate::updater::apply_starclient_mod_update(&state.http, &dir, &source).await
}

#[tauri::command]
async fn cmd_list_starclient_backups(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<Vec<StarClientBackupEntry>, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    Ok(list_starclient_backups(&dir))
}

#[tauri::command]
async fn cmd_create_starclient_backup(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<StarClientBackupEntry, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    create_starclient_backup(&dir)
}

#[tauri::command]
async fn cmd_restore_starclient_backup(
    state: State<'_, AppState>,
    profile_id: String,
    file_name: String,
) -> Result<(), String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    restore_starclient_backup(&dir, &file_name)
}

#[tauri::command]
async fn cmd_delete_starclient_backup(
    state: State<'_, AppState>,
    profile_id: String,
    file_name: String,
) -> Result<(), String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    delete_starclient_backup(&dir, &file_name)
}

#[tauri::command]
async fn cmd_get_starclient_profiles(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<(Vec<StarClientModuleProfile>, String), String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    get_starclient_profiles(&dir)
}

#[tauri::command]
async fn cmd_set_active_starclient_profile(
    state: State<'_, AppState>,
    profile_id: String,
    star_profile_id: String,
) -> Result<(), String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    set_active_starclient_profile(&dir, &star_profile_id)
}

#[tauri::command]
async fn cmd_list_screenshots(
    state: State<'_, AppState>,
    profile_id: Option<String>,
) -> Result<Vec<ScreenshotItem>, String> {
    let data_dir = state.data_dir.clone();
    tokio::task::spawn_blocking(move || list_screenshots(&data_dir, profile_id.as_deref()))
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
async fn cmd_delete_screenshot(
    state: State<'_, AppState>,
    path: String,
) -> Result<(), String> {
    delete_screenshot(&state.data_dir, &path)
}

#[tauri::command]
async fn cmd_list_saved_servers(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<Vec<SavedServer>, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    list_saved_servers(&dir)
}

#[tauri::command]
async fn cmd_add_saved_server(
    state: State<'_, AppState>,
    profile_id: String,
    name: String,
    ip: String,
) -> Result<Vec<SavedServer>, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    add_saved_server(&dir, name, ip)
}

#[tauri::command]
async fn cmd_remove_saved_server(
    state: State<'_, AppState>,
    profile_id: String,
    ip: String,
) -> Result<Vec<SavedServer>, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    remove_saved_server(&dir, &ip)
}

// --- Milestone 3 Commands ---

#[tauri::command]
async fn cmd_list_wardrobe_skins(state: State<'_, AppState>) -> Result<Vec<WardrobeSkin>, String> {
    list_wardrobe_skins(&state.data_dir)
}

#[tauri::command]
async fn cmd_save_wardrobe_skin(
    state: State<'_, AppState>,
    name: String,
    variant: String,
    png_base64: String,
    existing_id: Option<String>,
) -> Result<WardrobeSkin, String> {
    save_wardrobe_skin(&state.data_dir, name, variant, png_base64, existing_id)
}

#[tauri::command]
async fn cmd_delete_wardrobe_skin(
    state: State<'_, AppState>,
    skin_id: String,
) -> Result<(), String> {
    delete_wardrobe_skin(&state.data_dir, &skin_id)
}

#[tauri::command]
async fn cmd_fetch_player_skin(
    state: State<'_, AppState>,
    username: String,
) -> Result<FetchedPlayerSkin, String> {
    fetch_player_skin(&state.http, &username).await
}

#[tauri::command]
async fn cmd_upload_skin_to_mojang(
    state: State<'_, AppState>,
    account_uuid: String,
    variant: String,
    png_base64: String,
) -> Result<(), String> {
    let acc = {
        let data = state.data.lock().await;
        data.accounts
            .iter()
            .find(|a| a.uuid == account_uuid)
            .cloned()
            .ok_or_else(|| "Account not found".to_string())?
    };
    upload_skin_to_mojang(&state.http, &acc, &variant, &png_base64).await
}

#[tauri::command]
async fn cmd_get_mojang_capes(
    state: State<'_, AppState>,
    account_uuid: String,
) -> Result<Vec<MojangCape>, String> {
    let acc = {
        let data = state.data.lock().await;
        data.accounts
            .iter()
            .find(|a| a.uuid == account_uuid)
            .cloned()
            .ok_or_else(|| "Account not found".to_string())?
    };
    get_mojang_capes(&state.http, &acc).await
}

#[tauri::command]
async fn cmd_set_mojang_cape(
    state: State<'_, AppState>,
    account_uuid: String,
    cape_id: Option<String>,
) -> Result<(), String> {
    let acc = {
        let data = state.data.lock().await;
        data.accounts
            .iter()
            .find(|a| a.uuid == account_uuid)
            .cloned()
            .ok_or_else(|| "Account not found".to_string())?
    };
    set_mojang_cape(&state.http, &acc, cape_id).await
}

async fn find_account_username(state: &State<'_, AppState>, account_uuid: &str) -> Option<String> {
    let target_hex: String = account_uuid
        .trim()
        .chars()
        .filter(|c| *c != '-')
        .collect::<String>()
        .to_ascii_lowercase();
    let guard = state.data.lock().await;
    guard
        .accounts
        .iter()
        .find(|a| {
            let acc_hex: String = a
                .uuid
                .trim()
                .chars()
                .filter(|c| *c != '-')
                .collect::<String>()
                .to_ascii_lowercase();
            a.uuid == account_uuid || (!target_hex.is_empty() && acc_hex == target_hex)
        })
        .map(|a| a.username.clone())
}

#[tauri::command]
async fn cmd_get_starclient_cosmetics(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
) -> Result<StarCosmeticsBundle, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        get_starclient_cosmetics(&dir, &account_uuid, username.as_deref(), &settings)
    })
    .await
    .map_err(|e| e.to_string())
}

#[tauri::command]
async fn cmd_save_starclient_cosmetics(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
    cosmetics: StarAccountCosmetics,
) -> Result<(), String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    save_starclient_cosmetics(&dir, &account_uuid, &cosmetics)
}

#[tauri::command]
async fn cmd_buy_starclient_cosmetic(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
    cosmetic_id: String,
) -> Result<StarCosmeticsBundle, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        buy_starclient_cosmetic(
            &dir,
            &account_uuid,
            username.as_deref(),
            &cosmetic_id,
            &settings,
        )
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_claim_daily_star_coins(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
) -> Result<DailyClaimResponse, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        claim_daily_star_coins(&dir, &account_uuid, username.as_deref(), &settings)
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_purchase_star_coins_bundle(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
    sku: String,
) -> Result<StarCoinsBundlePurchaseResponse, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        purchase_star_coins_bundle(&dir, &account_uuid, username.as_deref(), &sku, &settings)
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_get_starclient_store_url(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<String, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    Ok(get_starclient_store_url(&dir))
}

#[tauri::command]
async fn get_star_pass_state(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
) -> Result<star_pass::StarPassStateDto, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        star_pass::get_star_pass_state(&dir, &account_uuid, username.as_deref(), &settings)
    })
    .await
    .map_err(|e| e.to_string())
}

#[tauri::command]
async fn claim_star_pass_reward(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
    tier_number: u32,
    premium_track: bool,
) -> Result<star_pass::StarPassStateDto, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        star_pass::claim_star_pass_reward(
            &dir,
            &account_uuid,
            username.as_deref(),
            tier_number,
            premium_track,
            &settings,
        )
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn claim_all_star_pass_rewards(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
) -> Result<star_pass::StarPassStateDto, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        star_pass::claim_all_star_pass_rewards(&dir, &account_uuid, username.as_deref(), &settings)
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn buy_star_pass_premium(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
) -> Result<star_pass::StarPassStateDto, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        star_pass::buy_star_pass_premium(&dir, &account_uuid, username.as_deref(), &settings)
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn buy_star_pass_tier_skip(
    state: State<'_, AppState>,
    profile_id: String,
    account_uuid: String,
) -> Result<star_pass::StarPassStateDto, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let settings = state.data.lock().await.settings.clone();
    let username = find_account_username(&state, &account_uuid).await;
    tokio::task::spawn_blocking(move || {
        star_pass::buy_star_pass_tier_skip(&dir, &account_uuid, username.as_deref(), &settings)
    })
    .await
    .map_err(|e| e.to_string())?
}

// --- Milestone 4 Commands ---

#[tauri::command]
async fn cmd_list_worlds(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<Vec<WorldSummary>, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || list_worlds(&dir))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_load_world_details(
    state: State<'_, AppState>,
    profile_id: String,
    world_folder: String,
) -> Result<WorldDetails, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || load_world_details(&dir, &world_folder))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_save_world_details(
    state: State<'_, AppState>,
    profile_id: String,
    world_folder: String,
    details: WorldDetails,
) -> Result<(), String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || save_world_details(&dir, &world_folder, &details))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_backup_world(
    state: State<'_, AppState>,
    profile_id: String,
    world_folder: String,
) -> Result<String, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || backup_world(&dir, &world_folder))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_clone_world(
    state: State<'_, AppState>,
    profile_id: String,
    world_folder: String,
    new_name: String,
) -> Result<String, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || clone_world(&dir, &world_folder, &new_name))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_delete_world(
    state: State<'_, AppState>,
    profile_id: String,
    world_folder: String,
) -> Result<(), String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || delete_world(&dir, &world_folder))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_import_world_zip(
    state: State<'_, AppState>,
    profile_id: String,
    zip_path: String,
) -> Result<String, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || import_world_zip(&dir, &PathBuf::from(zip_path)))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_list_world_regions(
    state: State<'_, AppState>,
    profile_id: String,
    world_folder: String,
    dimension: String,
) -> Result<Vec<RegionFileInfo>, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || list_world_regions(&dir, &world_folder, &dimension))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_render_region_map(
    state: State<'_, AppState>,
    profile_id: String,
    world_folder: String,
    dimension: String,
    rx: i32,
    rz: i32,
) -> Result<RegionMapData, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || render_region_map(&dir, &world_folder, &dimension, rx, rz))
        .await
        .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn cmd_prune_region_chunks(
    state: State<'_, AppState>,
    profile_id: String,
    world_folder: String,
    dimension: String,
    rx: i32,
    rz: i32,
    chunks: Vec<(u8, u8)>,
) -> Result<usize, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    tokio::task::spawn_blocking(move || {
        prune_region_chunks(&dir, &world_folder, &dimension, rx, rz, &chunks)
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn disable_profile_mod(
    state: State<'_, AppState>,
    profile_id: String,
    jar_filename: String,
) -> Result<String, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let mods_dir = get_instance_dir(&state.data_dir, &profile_id).join("mods");
    let clean_name = std::path::Path::new(&jar_filename)
        .file_name()
        .and_then(|n| n.to_str())
        .ok_or_else(|| "Invalid mod filename".to_string())?
        .to_string();
    let src = mods_dir.join(&clean_name);
    if !src.is_file() {
        return Err(format!("Mod file not found: {clean_name}"));
    }
    let dst_name = format!("{clean_name}.disabled");
    let dst = mods_dir.join(&dst_name);
    std::fs::rename(&src, &dst).map_err(|e| format!("Failed disabling mod {clean_name}: {e}"))?;
    Ok(dst_name)
}

#[tauri::command]
async fn update_profile_ram(
    state: State<'_, AppState>,
    profile_id: String,
    ram_mb: u32,
) -> Result<Profile, String> {
    let mut data = state.data.lock().await;
    let clamped = ram_mb.clamp(1024, 32768);
    let Some(slot) = data.profiles.iter_mut().find(|p| p.id == profile_id) else {
        return Err("Profile not found".to_string());
    };
    slot.ram_mb = clamped;
    let updated = slot.clone();
    save_launcher_data(&state.data_dir, &data)?;
    Ok(updated)
}

#[tauri::command]
async fn inspect_profile_aot_cache(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<crate::models::AotCacheStatus, String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    let data = state.data.lock().await;
    let profile = data
        .profiles
        .iter()
        .find(|p| p.id == profile_id)
        .cloned()
        .ok_or_else(|| "Profile not found".to_string())?;
    drop(data);
    Ok(crate::launch::inspect_aot_cache(&dir, &profile))
}

#[tauri::command]
async fn clear_profile_aot_cache(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<(), String> {
    let dir = get_instance_dir(&state.data_dir, &profile_id);
    crate::launch::clear_aot_cache(&dir)
}

#[tauri::command]
async fn open_crash_log_file(app: AppHandle, path: String) -> Result<(), String> {
    let target = std::path::PathBuf::from(path.trim());
    if !target.exists() {
        return Err("Crash log file not found".to_string());
    }
    app.opener()
        .open_path(target.to_string_lossy(), None::<&str>)
        .map_err(|e| e.to_string())
}

// --- OneClient Milestones 1 & 2 Tauri Commands ---

#[tauri::command]
async fn cmd_list_mod_bundles(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<Vec<crate::models::ModBundleStatus>, String> {
    let profile_dir = get_instance_dir(&state.data_dir, &profile_id);
    let custom = state.data.lock().await.custom_bundles.clone();
    Ok(crate::bundles::list_mod_bundles(&profile_dir, &custom))
}

#[tauri::command]
async fn cmd_toggle_mod_bundle(
    state: State<'_, AppState>,
    profile_id: String,
    bundle_id: String,
    enable: bool,
) -> Result<crate::models::BundleToggleResult, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let profile_dir = get_instance_dir(&state.data_dir, &profile_id);
    let (mc_version, bundle, cf_key) = {
        let data = state.data.lock().await;
        let prof = data
            .profiles
            .iter()
            .find(|p| p.id == profile_id)
            .ok_or_else(|| "Profile not found".to_string())?;
        let bundle = crate::bundles::all_bundles(&data.custom_bundles)
            .into_iter()
            .find(|b| b.id == bundle_id)
            .ok_or_else(|| "Bundle not found".to_string())?;
        let key = crate::curseforge::resolve_curseforge_api_key(&data.settings);
        (prof.mc_version.clone(), bundle, key)
    };
    crate::bundles::toggle_mod_bundle(
        &state.http,
        &profile_dir,
        &mc_version,
        &bundle,
        enable,
        cf_key.as_deref(),
    )
    .await
}

#[tauri::command]
async fn cmd_save_custom_bundle(
    state: State<'_, AppState>,
    profile_id: String,
    name: String,
    description: String,
    category: String,
    file_names: Vec<String>,
) -> Result<crate::models::ModBundleDefinition, String> {
    let profile_dir = get_instance_dir(&state.data_dir, &profile_id);
    let bundle = crate::bundles::create_custom_bundle_from_files(
        &profile_dir,
        name,
        description,
        category,
        &file_names,
    )?;
    let mut data = state.data.lock().await;
    data.custom_bundles.push(bundle.clone());
    save_launcher_data(&state.data_dir, &data)?;
    Ok(bundle)
}

#[tauri::command]
async fn cmd_delete_custom_bundle(
    state: State<'_, AppState>,
    bundle_id: String,
) -> Result<(), String> {
    let mut data = state.data.lock().await;
    let before = data.custom_bundles.len();
    data.custom_bundles.retain(|b| b.id != bundle_id);
    if data.custom_bundles.len() == before {
        return Err("Custom bundle not found".to_string());
    }
    save_launcher_data(&state.data_dir, &data)?;
    Ok(())
}

#[tauri::command]
async fn cmd_export_bundle_json(
    state: State<'_, AppState>,
    bundle_id: String,
) -> Result<String, String> {
    let data = state.data.lock().await;
    let bundle = crate::bundles::all_bundles(&data.custom_bundles)
        .into_iter()
        .find(|b| b.id == bundle_id)
        .ok_or_else(|| "Bundle not found".to_string())?;
    serde_json::to_string_pretty(&bundle).map_err(|e| format!("Failed serializing bundle: {e}"))
}

#[tauri::command]
async fn cmd_import_bundle_json(
    state: State<'_, AppState>,
    raw_json: String,
) -> Result<crate::models::ModBundleDefinition, String> {
    let mut bundle: crate::models::ModBundleDefinition = serde_json::from_str(&raw_json)
        .map_err(|e| format!("Invalid bundle JSON: {e}"))?;
    if bundle.name.trim().is_empty() || bundle.items.is_empty() {
        return Err("Bundle must include a name and at least one mod item.".to_string());
    }
    bundle.builtin = false;
    bundle.id = format!(
        "custom_{}_{}",
        bundle
            .name
            .to_ascii_lowercase()
            .chars()
            .map(|c| if c.is_ascii_alphanumeric() { c } else { '_' })
            .collect::<String>()
            .trim_matches('_'),
        &uuid::Uuid::new_v4().simple().to_string()[..6]
    );
    let mut data = state.data.lock().await;
    data.custom_bundles.push(bundle.clone());
    save_launcher_data(&state.data_dir, &data)?;
    Ok(bundle)
}

#[tauri::command]
async fn cmd_upgrade_profile_mc_version(
    state: State<'_, AppState>,
    profile_id: String,
    target_mc_version: String,
    target_fabric_version: String,
    new_name: String,
) -> Result<crate::models::ProfileUpgradeResult, String> {
    let data_dir = state.data_dir.clone();
    let (src_profile, existing_ids) = {
        let data = state.data.lock().await;
        let src = data
            .profiles
            .iter()
            .find(|p| p.id == profile_id)
            .cloned()
            .ok_or_else(|| "Source profile not found".to_string())?;
        let ids: Vec<String> = data.profiles.iter().map(|p| p.id.clone()).collect();
        (src, ids)
    };
    let clean_name = if new_name.trim().is_empty() {
        format!("{} ({target_mc_version})", src_profile.name)
    } else {
        new_name.trim().to_string()
    };
    let new_id = unique_profile_id(&existing_ids, &clean_name);
    let src_dir = get_instance_dir(&data_dir, &src_profile.id);
    let dst_dir = get_instance_dir(&data_dir, &new_id);

    let result = crate::bundles::upgrade_profile_mc_version(
        &state.http,
        &src_profile,
        &src_dir,
        new_id,
        clean_name,
        &dst_dir,
        target_mc_version,
        target_fabric_version,
    )
    .await?;

    let mut data = state.data.lock().await;
    data.profiles.push(result.new_profile.clone());
    save_launcher_data(&data_dir, &data)?;
    Ok(result)
}

#[tauri::command]
async fn cmd_search_curseforge(
    state: State<'_, AppState>,
    query: String,
    kind: String,
    mc_version: String,
) -> Result<Vec<crate::models::CurseForgeSearchHit>, String> {
    let api_key = {
        let data = state.data.lock().await;
        crate::curseforge::require_curseforge_api_key(&data.settings)?
    };
    crate::curseforge::search_curseforge(&state.http, &api_key, &query, &kind, &mc_version).await
}

#[tauri::command]
async fn cmd_install_curseforge_project(
    state: State<'_, AppState>,
    profile_id: String,
    project_id: u64,
    kind: String,
    mc_version: String,
) -> Result<crate::models::CurseForgeInstallResult, String> {
    assert_profile_not_running(&state, &profile_id).await?;
    let profile_dir = get_instance_dir(&state.data_dir, &profile_id);
    let api_key = {
        let data = state.data.lock().await;
        crate::curseforge::require_curseforge_api_key(&data.settings)?
    };
    crate::curseforge::install_curseforge_project(
        &state.http,
        &api_key,
        &profile_dir,
        project_id,
        &kind,
        &mc_version,
    )
    .await
}

#[tauri::command]
async fn cmd_import_curseforge_zip_profile(
    state: State<'_, AppState>,
    zip_path: String,
    name: Option<String>,
) -> Result<crate::models::CurseForgeModpackImportResult, String> {
    let (api_key, existing_ids, default_ram, default_gc) = {
        let data = state.data.lock().await;
        let key = crate::curseforge::require_curseforge_api_key(&data.settings)?;
        let ids: Vec<String> = data.profiles.iter().map(|p| p.id.clone()).collect();
        (
            key,
            ids,
            data.settings.default_ram_mb,
            data.settings.default_gc_preset,
        )
    };
    let result = crate::curseforge::import_curseforge_zip_profile(
        &state.http,
        &api_key,
        &state.data_dir,
        &existing_ids,
        Path::new(zip_path.trim()),
        name,
        default_ram,
        default_gc,
    )
    .await?;

    let mut data = state.data.lock().await;
    data.profiles.push(result.profile.clone());
    save_launcher_data(&state.data_dir, &data)?;
    Ok(result)
}

#[tauri::command]
async fn cmd_get_jvm_auto_tune(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<crate::models::JvmAutoTuneRecommendation, String> {
    let profile_dir = get_instance_dir(&state.data_dir, &profile_id);
    let profile = {
        let data = state.data.lock().await;
        data.profiles
            .iter()
            .find(|p| p.id == profile_id)
            .cloned()
            .ok_or_else(|| "Profile not found".to_string())?
    };
    let mut sys = System::new();
    sys.refresh_memory();
    let total_mb = (sys.total_memory() / (1024 * 1024)) as u32;
    let cores = std::thread::available_parallelism()
        .map(|n| n.get())
        .unwrap_or(4);
    let runtimes = discover_java_runtimes(&state.data_dir);
    let java_major = runtimes
        .iter()
        .find(|r| profile.java_path.as_deref() == Some(r.path.as_str()))
        .map(|r| r.major_version)
        .or_else(|| runtimes.iter().map(|r| r.major_version).max())
        .unwrap_or(25);

    Ok(crate::launch::compute_jvm_auto_tune(
        &profile_dir,
        &profile,
        total_mb,
        cores,
        java_major,
    ))
}

#[tauri::command]
async fn cmd_apply_jvm_auto_tune(
    state: State<'_, AppState>,
    profile_id: String,
) -> Result<Profile, String> {
    let rec = cmd_get_jvm_auto_tune(state.clone(), profile_id.clone()).await?;
    let mut data = state.data.lock().await;
    let Some(slot) = data.profiles.iter_mut().find(|p| p.id == profile_id) else {
        return Err("Profile not found".to_string());
    };
    slot.ram_mb = rec.recommended_ram_mb;
    slot.gc_preset = crate::models::GcPreset::Auto;
    let updated = slot.clone();
    save_launcher_data(&state.data_dir, &data)?;
    Ok(updated)
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let data_dir = get_data_dir().expect("Failed resolving launcher data directory");
    cleanup_orphaned_sandboxes(&data_dir);
    let data = load_launcher_data(&data_dir).unwrap_or_default();

    let http = Client::builder()
        .user_agent("StarClientLauncher/0.2.0")
        .connect_timeout(std::time::Duration::from_secs(15))
        .build()
        .expect("Failed building HTTP client");

    let app_state = AppState {
        data_dir,
        data: Arc::new(Mutex::new(data)),
        http,
        running_instances: Arc::new(Mutex::new(HashMap::new())),
        auth_cancel: Arc::new(Mutex::new(None)),
    };

    tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .manage(app_state)
        .invoke_handler(tauri::generate_handler![
            get_system_info,
            get_dev_jar_info,
            get_profiles,
            create_profile,
            update_profile,
            delete_profile,
            duplicate_profile,
            set_active_profile,
            get_minecraft_versions,
            get_fabric_loaders,
            scan_modrinth_candidates,
            import_modrinth_profile,
            get_accounts,
            add_offline_account,
            start_microsoft_login,
            poll_microsoft_login,
            cancel_microsoft_login,
            refresh_account_token,
            set_active_account,
            remove_account,
            list_java_runtimes,
            install_java_runtime,
            inspect_profile_dlss,
            copy_dlss_from_folder,
            open_profile_folder,
            open_dlss_folder,
            open_launcher_data_folder,
            get_settings,
            update_settings,
            get_running_instances,
            launch_game,
            kill_running_instance,
            kill_all_running_instances,
            cmd_list_installed_content,
            cmd_toggle_content_item,
            cmd_delete_content_item,
            cmd_import_content_file,
            cmd_search_modrinth,
            cmd_install_modrinth_project,
            cmd_install_modrinth_project_with_deps,
            cmd_check_mod_updates,
            cmd_apply_mod_updates,
            cmd_inspect_mod_compatibility,
            cmd_install_performance_pack,
            cmd_import_mrpack_profile,
            cmd_export_profile_mrpack,
            cmd_check_for_updates,
            cmd_apply_starclient_mod_update,
            cmd_list_starclient_backups,
            cmd_create_starclient_backup,
            cmd_restore_starclient_backup,
            cmd_delete_starclient_backup,
            cmd_get_starclient_profiles,
            cmd_set_active_starclient_profile,
            cmd_list_screenshots,
            cmd_delete_screenshot,
            cmd_list_saved_servers,
            cmd_add_saved_server,
            cmd_remove_saved_server,
            cmd_list_wardrobe_skins,
            cmd_save_wardrobe_skin,
            cmd_delete_wardrobe_skin,
            cmd_fetch_player_skin,
            cmd_upload_skin_to_mojang,
            cmd_get_mojang_capes,
            cmd_set_mojang_cape,
            cmd_get_starclient_cosmetics,
            cmd_save_starclient_cosmetics,
            cmd_buy_starclient_cosmetic,
            cmd_claim_daily_star_coins,
            cmd_purchase_star_coins_bundle,
            cmd_get_starclient_store_url,
            get_star_pass_state,
            claim_star_pass_reward,
            claim_all_star_pass_rewards,
            buy_star_pass_premium,
            buy_star_pass_tier_skip,
            cmd_list_worlds,
            cmd_load_world_details,
            cmd_save_world_details,
            cmd_backup_world,
            cmd_clone_world,
            cmd_delete_world,
            cmd_import_world_zip,
            cmd_list_world_regions,
            cmd_render_region_map,
            cmd_prune_region_chunks,
            disable_profile_mod,
            update_profile_ram,
            inspect_profile_aot_cache,
            clear_profile_aot_cache,
            open_crash_log_file,
            cmd_list_mod_bundles,
            cmd_toggle_mod_bundle,
            cmd_save_custom_bundle,
            cmd_delete_custom_bundle,
            cmd_export_bundle_json,
            cmd_import_bundle_json,
            cmd_upgrade_profile_mc_version,
            cmd_search_curseforge,
            cmd_install_curseforge_project,
            cmd_import_curseforge_zip_profile,
            cmd_get_jvm_auto_tune,
            cmd_apply_jvm_auto_tune,
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
