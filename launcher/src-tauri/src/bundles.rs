use std::collections::{HashMap, HashSet};
use std::fs;
use std::path::Path;

use reqwest::Client;
use zip::ZipArchive;

use crate::content::{
    apply_mod_updates, check_mod_updates, inspect_profile_mod_compatibility,
    install_modrinth_project_with_deps, read_fabric_mod_json_from_zip,
    scan_installed_fabric_mod_ids,
};
use crate::curseforge::install_curseforge_project;
use crate::models::{
    BundleToggleResult, ModBundleDefinition, ModBundleItem, ModBundleStatus, Profile,
    ProfileBundleState, ProfileUpgradeResult,
};
use crate::storage::is_starclient_compatible;

const BUNDLES_STATE_FILE: &str = "starclient_bundles.json";

pub fn builtin_bundles() -> Vec<ModBundleDefinition> {
    vec![
        ModBundleDefinition {
            id: "performance".to_string(),
            name: "FPS Boost Core".to_string(),
            description: "High-FPS rendering, physics, memory & entity culling essentials.".to_string(),
            category: "Performance".to_string(),
            icon: "zap".to_string(),
            builtin: true,
            items: vec![
                mr_item("P7dR8mSH", "fabric-api", "Fabric API"),
                mr_item("AANobbMI", "sodium", "Sodium"),
                mr_item("gvQqBUqZ", "lithium", "Lithium"),
                mr_item("5ZwdcRci", "immediatelyfast", "ImmediatelyFast"),
                mr_item("uXXizFIs", "ferritecore", "FerriteCore"),
                mr_item("NNAgCjsB", "entityculling", "Entity Culling"),
            ],
        },
        ModBundleDefinition {
            id: "visuals".to_string(),
            name: "Shaders & Visuals".to_string(),
            description: "Iris shaders, connected textures, dynamic lights & 3D skins.".to_string(),
            category: "Visuals".to_string(),
            icon: "sparkles".to_string(),
            builtin: true,
            items: vec![
                mr_item("P7dR8mSH", "fabric-api", "Fabric API"),
                mr_item("AANobbMI", "sodium", "Sodium"),
                mr_item("YL57xq9U", "iris", "Iris Shaders"),
                mr_item("PtjYWJkn", "sodium-extra", "Sodium Extra"),
                mr_item("1IjD5062", "continuity", "Continuity"),
                mr_item("yBW8D80W", "lambdynlights", "LambDynamicLights"),
                mr_item("zV5r3pPn", "skinlayers3d", "3D Skin Layers"),
            ],
        },
        ModBundleDefinition {
            id: "survival_qol".to_string(),
            name: "Survival QoL".to_string(),
            description: "Mod Menu, Mouse Tweaks, XP Clumps & immersive Sound Physics.".to_string(),
            category: "QoL".to_string(),
            icon: "compass".to_string(),
            builtin: true,
            items: vec![
                mr_item("P7dR8mSH", "fabric-api", "Fabric API"),
                mr_item("mOgUt4GM", "modmenu", "Mod Menu"),
                mr_item("aC3cM3Vq", "mousetweaks", "Mouse Tweaks"),
                mr_item("Wnxd13zP", "clumps", "Clumps"),
                mr_item("qyVF9oeo", "sound_physics_remastered", "Sound Physics Remastered"),
            ],
        },
        ModBundleDefinition {
            id: "pvp_hypixel".to_string(),
            name: "PvP & Minigames".to_string(),
            description: "Ultra-low-latency competitive bundle for Hypixel, Bedwars & Duels.".to_string(),
            category: "PvP".to_string(),
            icon: "swords".to_string(),
            builtin: true,
            items: vec![
                mr_item("P7dR8mSH", "fabric-api", "Fabric API"),
                mr_item("AANobbMI", "sodium", "Sodium"),
                mr_item("gvQqBUqZ", "lithium", "Lithium"),
                mr_item("5ZwdcRci", "immediatelyfast", "ImmediatelyFast"),
                mr_item("mOgUt4GM", "modmenu", "Mod Menu"),
                mr_item("9mtu0sUO", "fastipping", "Fast IP Ping"),
            ],
        },
    ]
}

fn mr_item(project_id: &str, mod_id: &str, label: &str) -> ModBundleItem {
    ModBundleItem {
        modrinth_project_id: Some(project_id.to_string()),
        curseforge_project_id: None,
        mod_id: mod_id.to_string(),
        label: label.to_string(),
        file_name: None,
    }
}

pub fn load_profile_bundle_state(profile_dir: &Path) -> ProfileBundleState {
    let p = profile_dir.join(BUNDLES_STATE_FILE);
    let Ok(raw) = fs::read_to_string(&p) else {
        return ProfileBundleState::default();
    };
    serde_json::from_str(&raw).unwrap_or_default()
}

pub fn save_profile_bundle_state(profile_dir: &Path, state: &ProfileBundleState) -> Result<(), String> {
    fs::create_dir_all(profile_dir)
        .map_err(|e| format!("Failed creating profile directory: {e}"))?;
    let p = profile_dir.join(BUNDLES_STATE_FILE);
    let raw = serde_json::to_string_pretty(state)
        .map_err(|e| format!("Failed serializing bundle state: {e}"))?;
    fs::write(&p, raw).map_err(|e| format!("Failed writing bundle state: {e}"))?;
    Ok(())
}

pub fn all_bundles(custom_bundles: &[ModBundleDefinition]) -> Vec<ModBundleDefinition> {
    let mut out = builtin_bundles();
    out.extend(custom_bundles.iter().cloned());
    out
}

pub fn list_mod_bundles(
    profile_dir: &Path,
    custom_bundles: &[ModBundleDefinition],
) -> Vec<ModBundleStatus> {
    let state = load_profile_bundle_state(profile_dir);
    let mods_dir = profile_dir.join("mods");
    let installed_ids = scan_installed_fabric_mod_ids(&mods_dir);
    let enabled_set: HashSet<&str> = state
        .enabled_bundle_ids
        .iter()
        .map(|s| s.as_str())
        .collect();

    all_bundles(custom_bundles)
        .into_iter()
        .map(|bundle| {
            let owned = state
                .bundle_owned_files
                .get(&bundle.id)
                .cloned()
                .unwrap_or_default();
            let total_count = bundle.items.len();
            let installed_count = bundle
                .items
                .iter()
                .filter(|item| {
                    let mod_match = installed_ids.contains(&item.mod_id.to_ascii_lowercase())
                        || installed_ids
                            .contains(&item.mod_id.to_ascii_lowercase().replace('_', "-"));
                    let file_match = item
                        .file_name
                        .as_deref()
                        .map(|f| mods_dir.join(f).is_file())
                        .unwrap_or(false);
                    mod_match || file_match
                })
                .count();
            let enabled = enabled_set.contains(bundle.id.as_str());
            ModBundleStatus {
                bundle,
                enabled,
                installed_count,
                total_count,
                owned_files: owned,
            }
        })
        .collect()
}

pub async fn toggle_mod_bundle(
    client: &Client,
    profile_dir: &Path,
    mc_version: &str,
    bundle: &ModBundleDefinition,
    enable: bool,
    cf_api_key: Option<&str>,
) -> Result<BundleToggleResult, String> {
    let mods_dir = profile_dir.join("mods");
    fs::create_dir_all(&mods_dir)
        .map_err(|e| format!("Failed creating mods directory: {e}"))?;

    let mut state = load_profile_bundle_state(profile_dir);
    let mut installed = Vec::new();
    let mut reenabled = Vec::new();
    let mut disabled = Vec::new();
    let mut unavailable = Vec::new();
    let mut failed = Vec::new();

    if enable {
        // 1. Re-enable any previously owned .jar.disabled files for this bundle
        let owned_list = state
            .bundle_owned_files
            .entry(bundle.id.clone())
            .or_default()
            .clone();
        for fname in &owned_list {
            let disabled_path = mods_dir.join(format!("{fname}.disabled"));
            let active_path = mods_dir.join(fname);
            if !active_path.exists() && disabled_path.is_file() {
                if fs::rename(&disabled_path, &active_path).is_ok() {
                    reenabled.push(fname.clone());
                }
            }
        }

        // 2. Ensure each item in the bundle is installed (without claiming ownership of manual user mods)
        let mut installed_ids = scan_installed_fabric_mod_ids(&mods_dir);
        let mut owned_set: HashSet<String> = state
            .bundle_owned_files
            .get(&bundle.id)
            .cloned()
            .unwrap_or_default()
            .into_iter()
            .collect();

        for item in &bundle.items {
            let mod_id_lc = item.mod_id.to_ascii_lowercase();
            let already_by_id = installed_ids.contains(&mod_id_lc)
                || installed_ids.contains(&mod_id_lc.replace('_', "-"));
            let already_by_file = item
                .file_name
                .as_deref()
                .map(|f| mods_dir.join(f).is_file())
                .unwrap_or(false);

            if already_by_id || already_by_file {
                continue;
            }

            // For custom bundles referencing a local disabled file
            if let Some(ref fname) = item.file_name {
                let dis = mods_dir.join(format!("{fname}.disabled"));
                let act = mods_dir.join(fname);
                if dis.is_file() && !act.exists() && fs::rename(&dis, &act).is_ok() {
                    reenabled.push(fname.clone());
                    owned_set.insert(fname.clone());
                    installed_ids = scan_installed_fabric_mod_ids(&mods_dir);
                    continue;
                }
            }

            if let Some(ref pid) = item.modrinth_project_id {
                match install_modrinth_project_with_deps(
                    client,
                    profile_dir,
                    pid,
                    "mods",
                    mc_version,
                )
                .await
                {
                    Ok(res) => {
                        installed.push(format!("{} ({})", item.label, res.primary_file));
                        owned_set.insert(res.primary_file);
                        installed_ids = scan_installed_fabric_mod_ids(&mods_dir);
                    }
                    Err(err) => {
                        if err.contains("No compatible release") {
                            unavailable.push(format!("{} (no MC {} build)", item.label, mc_version));
                        } else {
                            failed.push(format!("{}: {}", item.label, err));
                        }
                    }
                }
            } else if let Some(cf_id) = item.curseforge_project_id {
                if let Some(key) = cf_api_key {
                    match install_curseforge_project(
                        client,
                        key,
                        profile_dir,
                        cf_id,
                        "mods",
                        mc_version,
                    )
                    .await
                    {
                        Ok(res) => {
                            if let Some(pf) = res.primary_file {
                                installed.push(format!("{} ({pf})", item.label));
                                owned_set.insert(pf);
                                installed_ids = scan_installed_fabric_mod_ids(&mods_dir);
                            } else if !res.restricted_items.is_empty() {
                                unavailable.push(format!("{} (CurseForge download restricted)", item.label));
                            }
                        }
                        Err(err) => failed.push(format!("{}: {}", item.label, err)),
                    }
                } else {
                    unavailable.push(format!("{} (CurseForge API key required)", item.label));
                }
            } else {
                unavailable.push(format!("{} (no download source)", item.label));
            }
        }

        let mut updated_owned: Vec<String> = owned_set.into_iter().collect();
        updated_owned.sort();
        state
            .bundle_owned_files
            .insert(bundle.id.clone(), updated_owned);
        if !state.enabled_bundle_ids.iter().any(|id| id == &bundle.id) {
            state.enabled_bundle_ids.push(bundle.id.clone());
        }
        save_profile_bundle_state(profile_dir, &state)?;
    } else {
        // Disabling bundle: disable only files owned by this bundle and NOT shared by another enabled bundle
        let mut protected_files: HashSet<String> = HashSet::new();
        for other_id in &state.enabled_bundle_ids {
            if other_id == &bundle.id {
                continue;
            }
            if let Some(files) = state.bundle_owned_files.get(other_id) {
                for f in files {
                    protected_files.insert(f.to_ascii_lowercase());
                }
            }
        }

        let owned_files = state
            .bundle_owned_files
            .get(&bundle.id)
            .cloned()
            .unwrap_or_default();
        for fname in owned_files {
            if protected_files.contains(&fname.to_ascii_lowercase()) {
                continue;
            }
            let active_path = mods_dir.join(&fname);
            let disabled_path = mods_dir.join(format!("{fname}.disabled"));
            if active_path.is_file() && !disabled_path.exists() {
                if fs::rename(&active_path, &disabled_path).is_ok() {
                    disabled.push(fname);
                }
            }
        }

        state.enabled_bundle_ids.retain(|id| id != &bundle.id);
        save_profile_bundle_state(profile_dir, &state)?;
    }

    Ok(BundleToggleResult {
        bundle_id: bundle.id.clone(),
        enabled: enable,
        installed,
        reenabled,
        disabled,
        unavailable,
        failed,
    })
}

pub fn create_custom_bundle_from_files(
    profile_dir: &Path,
    name: String,
    description: String,
    category: String,
    selected_file_names: &[String],
) -> Result<ModBundleDefinition, String> {
    let clean_name = name.trim();
    if clean_name.is_empty() {
        return Err("Bundle name cannot be empty".to_string());
    }
    if selected_file_names.is_empty() {
        return Err("Select at least one mod for the custom bundle".to_string());
    }

    let mods_dir = profile_dir.join("mods");
    let mut items = Vec::new();
    let mut owned_files = Vec::new();

    for raw_name in selected_file_names {
        let base_name = raw_name
            .strip_suffix(".disabled")
            .unwrap_or(raw_name)
            .to_string();
        let active_path = mods_dir.join(&base_name);
        let read_path = if active_path.is_file() {
            active_path
        } else {
            mods_dir.join(format!("{base_name}.disabled"))
        };

        let mut mod_id = base_name
            .trim_end_matches(".jar")
            .to_ascii_lowercase();
        let mut label = base_name.trim_end_matches(".jar").to_string();

        if read_path.is_file() {
            if let Ok(file) = fs::File::open(&read_path) {
                if let Ok(mut zip) = ZipArchive::new(file) {
                    if let Some(val) = read_fabric_mod_json_from_zip(&mut zip) {
                        if let Some(id) = val.get("id").and_then(|v| v.as_str()) {
                            mod_id = id.to_string();
                        }
                        if let Some(n) = val.get("name").and_then(|v| v.as_str()) {
                            label = n.to_string();
                        }
                    }
                }
            }
        }

        items.push(ModBundleItem {
            modrinth_project_id: None,
            curseforge_project_id: None,
            mod_id,
            label,
            file_name: Some(base_name.clone()),
        });
        owned_files.push(base_name);
    }

    let slug: String = clean_name
        .to_ascii_lowercase()
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() { c } else { '_' })
        .collect();
    let id = format!(
        "custom_{}_{}",
        slug.trim_matches('_'),
        &uuid::Uuid::new_v4().simple().to_string()[..6]
    );

    let bundle = ModBundleDefinition {
        id: id.clone(),
        name: clean_name.to_string(),
        description: if description.trim().is_empty() {
            format!("Custom bundle with {} mod(s).", items.len())
        } else {
            description.trim().to_string()
        },
        category: if category.trim().is_empty() {
            "Custom".to_string()
        } else {
            category.trim().to_string()
        },
        icon: "layers".to_string(),
        builtin: false,
        items,
    };

    let mut state = load_profile_bundle_state(profile_dir);
    state.bundle_owned_files.insert(id.clone(), owned_files);
    if !state.enabled_bundle_ids.iter().any(|b| b == &id) {
        state.enabled_bundle_ids.push(id);
    }
    save_profile_bundle_state(profile_dir, &state)?;

    Ok(bundle)
}

pub fn copy_dir_all_bundles(src: &Path, dst: &Path) -> Result<(), String> {
    fs::create_dir_all(dst).map_err(|e| format!("Failed creating {}: {e}", dst.display()))?;
    for entry in fs::read_dir(src)
        .map_err(|e| format!("Failed reading {}: {e}", src.display()))?
        .flatten()
    {
        let p = entry.path();
        let target = dst.join(entry.file_name());
        if p.is_dir() {
            copy_dir_all_bundles(&p, &target)?;
        } else if p.is_file() {
            fs::copy(&p, &target)
                .map_err(|e| format!("Failed copying {}: {e}", p.display()))?;
        }
    }
    Ok(())
}

pub async fn upgrade_profile_mc_version(
    client: &Client,
    src_profile: &Profile,
    src_dir: &Path,
    new_id: String,
    new_name: String,
    dst_dir: &Path,
    target_mc_version: String,
    target_fabric_version: String,
) -> Result<ProfileUpgradeResult, String> {
    let src_dir_owned = src_dir.to_path_buf();
    let dst_dir_owned = dst_dir.to_path_buf();
    tokio::task::spawn_blocking(move || -> Result<(), String> {
        if src_dir_owned.is_dir() {
            copy_dir_all_bundles(&src_dir_owned, &dst_dir_owned)?;
        } else {
            fs::create_dir_all(dst_dir_owned.join("mods")).map_err(|e| e.to_string())?;
        }
        Ok(())
    })
    .await
    .map_err(|e| e.to_string())??;

    // Update target Star Client compatibility flags
    let compat = is_starclient_compatible(&target_mc_version);
    let new_profile = Profile {
        id: new_id,
        name: new_name,
        mc_version: target_mc_version.clone(),
        fabric_version: target_fabric_version,
        star_client_compatible: compat,
        star_client_edition: src_profile.star_client_edition,
        auto_sync_dev_jar: compat && src_profile.auto_sync_dev_jar,
        aot_fast_boot: src_profile.aot_fast_boot,
        ram_mb: src_profile.ram_mb,
        gc_preset: src_profile.gc_preset,
        custom_jvm_args: src_profile.custom_jvm_args.clone(),
        java_path: src_profile.java_path.clone(),
        dlss_interposer_arg: src_profile.dlss_interposer_arg,
        imported_from: Some(format!("Upgraded from {} (MC {})", src_profile.name, src_profile.mc_version)),
        last_played_at: None,
        created_at: chrono::Utc::now().to_rfc3339(),
    };

    // 1. Check Modrinth for target_mc_version builds and apply updates (skipping StarClient-*.jar)
    let mut updated_mods = Vec::new();
    let mut failed_updates = Vec::new();
    let mut updated_source_names: HashSet<String> = HashSet::new();

    if let Ok(candidates) = check_mod_updates(client, dst_dir, &target_mc_version).await {
        let filtered: Vec<_> = candidates
            .into_iter()
            .filter(|u| !u.file_name.to_ascii_lowercase().starts_with("starclient-"))
            .collect();
        for u in &filtered {
            updated_source_names.insert(u.file_name.to_ascii_lowercase());
        }
        if !filtered.is_empty() {
            if let Ok(batch) = apply_mod_updates(client, dst_dir, filtered).await {
                updated_mods = batch.updated;
                failed_updates = batch.failed;
            }
        }
    }

    // 2. Inspect compatibility against target MC version and auto-disable error-severity JARs
    let pre_report = inspect_profile_mod_compatibility(dst_dir, &target_mc_version)?;
    let mods_dir = dst_dir.join("mods");
    let mut disabled_set: HashSet<String> = HashSet::new();
    let mut disabled_incompatible = Vec::new();

    for issue in &pre_report.issues {
        if issue.severity == "error" && issue.can_disable {
            let key = issue.jar_file_name.to_ascii_lowercase();
            if key.starts_with("starclient-") {
                continue;
            }
            if disabled_set.insert(key) {
                let src = mods_dir.join(&issue.jar_file_name);
                let dst = mods_dir.join(format!("{}.disabled", issue.jar_file_name));
                if src.is_file() && !dst.exists() && fs::rename(&src, &dst).is_ok() {
                    disabled_incompatible.push(issue.jar_file_name.clone());
                }
            }
        }
    }

    // 3. Collect kept compatible enabled JARs
    let mut kept_compatible = Vec::new();
    let updated_lower: HashSet<String> = updated_mods
        .iter()
        .map(|s| s.to_ascii_lowercase())
        .collect();
    if let Ok(entries) = fs::read_dir(&mods_dir) {
        for entry in entries.flatten() {
            let name = entry.file_name().to_string_lossy().to_string();
            let lc = name.to_ascii_lowercase();
            if lc.ends_with(".jar")
                && !updated_lower.contains(&lc)
                && !updated_source_names.contains(&lc)
                && !disabled_set.contains(&lc)
            {
                kept_compatible.push(name);
            }
        }
    }
    kept_compatible.sort();

    // 4. Final clean compatibility report
    let report = inspect_profile_mod_compatibility(dst_dir, &target_mc_version)?;
    let _ = HashMap::<String, ()>::new();

    Ok(ProfileUpgradeResult {
        new_profile,
        kept_compatible,
        updated_mods,
        disabled_incompatible,
        failed_updates,
        report,
    })
}
