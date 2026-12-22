import { invoke } from '@tauri-apps/api/core';
import { listen, type UnlistenFn } from '@tauri-apps/api/event';
import { openUrl } from '@tauri-apps/plugin-opener';
import type {
  AccountPublic,
  AotCacheStatus,
  BundleToggleResult,
  CrashDiagnosis,
  CurseForgeInstallResult,
  CurseForgeModpackImportResult,
  CurseForgeSearchHit,
  DailyClaimResponse,
  DeviceCodeSession,
  DevJarInfo,
  DlssStatus,
  FabricLoaderInfo,
  FetchedPlayerSkin,
  GameExitEvent,
  GameLogEvent,
  InstalledContentItem,
  JavaRuntime,
  JvmAutoTuneRecommendation,
  LauncherSettings,
  LaunchProgressEvent,
  McVersionInfo,
  ModBatchUpdateResult,
  ModBundleDefinition,
  ModBundleStatus,
  ModCompatibilityReport,
  ModInstallResult,
  ModrinthCandidate,
  ModrinthSearchHit,
  ModUpdateEntry,
  MojangCape,
  PerformancePackResult,
  Profile,
  ProfileUpgradeResult,
  RegionFileInfo,
  RegionMapData,
  RunningInstanceState,
  SavedServer,
  ScreenshotItem,
  StarAccountCosmetics,
  StarClientBackupEntry,
  StarClientModuleProfile,
  StarCoinsBundlePurchaseResponse,
  StarCosmeticsBundle,
  StarPassState,
  StartupTiming,
  SystemInfo,
  UpdateCheckResult,
  WardrobeSkin,
  WorldDetails,
  WorldSummary,
} from '../types/launcher';

export const launcherApi = {
  getSystemInfo: () => invoke<SystemInfo>('get_system_info'),
  getDevJarInfo: () => invoke<DevJarInfo | null>('get_dev_jar_info'),
  getProfiles: () => invoke<[Profile[], string | null]>('get_profiles'),
  createProfile: (name: string, mcVersion: string, fabricVersion: string) =>
    invoke<Profile>('create_profile', { name, mcVersion, fabricVersion }),
  updateProfile: (profile: Profile) => invoke<Profile>('update_profile', { profile }),
  deleteProfile: (profileId: string) => invoke<void>('delete_profile', { profileId }),
  duplicateProfile: (profileId: string) => invoke<Profile>('duplicate_profile', { profileId }),
  setActiveProfile: (profileId: string) => invoke<void>('set_active_profile', { profileId }),

  getMinecraftVersions: (includeSnapshots: boolean) =>
    invoke<McVersionInfo[]>('get_minecraft_versions', { includeSnapshots }),
  getFabricLoaders: (mcVersion: string) =>
    invoke<FabricLoaderInfo[]>('get_fabric_loaders', { mcVersion }),

  scanModrinthCandidates: () => invoke<ModrinthCandidate[]>('scan_modrinth_candidates'),
  importModrinthProfile: (
    sourcePath: string,
    name: string,
    mcVersion: string,
    fabricVersion: string,
  ) => invoke<Profile>('import_modrinth_profile', { sourcePath, name, mcVersion, fabricVersion }),

  getAccounts: () => invoke<AccountPublic[]>('get_accounts'),
  addOfflineAccount: (username: string) =>
    invoke<AccountPublic[]>('add_offline_account', { username }),
  startMicrosoftLogin: () => invoke<DeviceCodeSession>('start_microsoft_login'),
  pollMicrosoftLogin: (session: DeviceCodeSession) =>
    invoke<AccountPublic[]>('poll_microsoft_login', { session }),
  cancelMicrosoftLogin: () => invoke<void>('cancel_microsoft_login'),
  refreshAccountToken: (uuid: string) => invoke<AccountPublic[]>('refresh_account_token', { uuid }),
  setActiveAccount: (uuid: string) => invoke<AccountPublic[]>('set_active_account', { uuid }),
  removeAccount: (uuid: string) => invoke<AccountPublic[]>('remove_account', { uuid }),

  listJavaRuntimes: () => invoke<JavaRuntime[]>('list_java_runtimes'),
  installJavaRuntime: (majorVersion: number) =>
    invoke<JavaRuntime>('install_java_runtime', { majorVersion }),

  inspectProfileDlss: (profileId: string) =>
    invoke<DlssStatus>('inspect_profile_dlss', { profileId }),
  copyDlssFromFolder: (profileId: string, sourceDir: string) =>
    invoke<DlssStatus>('copy_dlss_from_folder', { profileId, sourceDir }),

  openProfileFolder: (profileId: string) => invoke<void>('open_profile_folder', { profileId }),
  openDlssFolder: (profileId: string) => invoke<void>('open_dlss_folder', { profileId }),
  openLauncherDataFolder: () => invoke<void>('open_launcher_data_folder'),
  disableProfileMod: (profileId: string, jarFilename: string) =>
    invoke<string>('disable_profile_mod', { profileId, jarFilename }),
  updateProfileRam: (profileId: string, ramMb: number) =>
    invoke<Profile>('update_profile_ram', { profileId, ramMb }),
  inspectProfileAotCache: (profileId: string) =>
    invoke<AotCacheStatus>('inspect_profile_aot_cache', { profileId }),
  clearProfileAotCache: (profileId: string) =>
    invoke<void>('clear_profile_aot_cache', { profileId }),
  openCrashLogFile: (path: string) => invoke<void>('open_crash_log_file', { path }),
  openExternalUrl: (url: string) => openUrl(url),

  getSettings: () => invoke<LauncherSettings>('get_settings'),
  updateSettings: (settings: LauncherSettings) =>
    invoke<LauncherSettings>('update_settings', { settings }),

  getRunningInstances: () => invoke<RunningInstanceState[]>('get_running_instances'),
  launchGame: (
    profileId: string,
    accountUuid?: string | null,
    quickPlayServer?: string | null,
  ) =>
    invoke<void>('launch_game', {
      profileId,
      accountUuid: accountUuid ?? null,
      quickPlayServer: quickPlayServer ?? null,
    }),
  killRunningInstance: (instanceId: string) =>
    invoke<void>('kill_running_instance', { instanceId }),
  killAllRunningInstances: () => invoke<void>('kill_all_running_instances'),

  // Milestone 2
  listInstalledContent: (profileId: string, kind: 'mods' | 'resourcepacks' | 'shaderpacks') =>
    invoke<InstalledContentItem[]>('cmd_list_installed_content', { profileId, kind }),
  toggleContentItem: (profileId: string, path: string) =>
    invoke<boolean>('cmd_toggle_content_item', { profileId, path }),
  deleteContentItem: (profileId: string, path: string) =>
    invoke<void>('cmd_delete_content_item', { profileId, path }),
  importContentFile: (
    profileId: string,
    sourcePath: string,
    kind: 'mods' | 'resourcepacks' | 'shaderpacks',
  ) => invoke<string>('cmd_import_content_file', { profileId, sourcePath, kind }),
  searchModrinth: (
    query: string,
    kind: 'mods' | 'resourcepacks' | 'shaderpacks',
    mcVersion: string,
  ) => invoke<ModrinthSearchHit[]>('cmd_search_modrinth', { query, kind, mcVersion }),
  installModrinthProject: (
    profileId: string,
    projectId: string,
    kind: 'mods' | 'resourcepacks' | 'shaderpacks',
    mcVersion: string,
  ) => invoke<string>('cmd_install_modrinth_project', { profileId, projectId, kind, mcVersion }),
  installModrinthProjectWithDeps: (
    profileId: string,
    projectId: string,
    kind: 'mods' | 'resourcepacks' | 'shaderpacks',
    mcVersion: string,
  ) =>
    invoke<ModInstallResult>('cmd_install_modrinth_project_with_deps', {
      profileId,
      projectId,
      kind,
      mcVersion,
    }),
  checkModUpdates: (profileId: string, mcVersion: string) =>
    invoke<ModUpdateEntry[]>('cmd_check_mod_updates', { profileId, mcVersion }),
  applyModUpdates: (profileId: string, updates: ModUpdateEntry[]) =>
    invoke<ModBatchUpdateResult>('cmd_apply_mod_updates', { profileId, updates }),
  inspectModCompatibility: (profileId: string) =>
    invoke<ModCompatibilityReport>('cmd_inspect_mod_compatibility', { profileId }),
  installPerformancePack: (profileId: string) =>
    invoke<PerformancePackResult>('cmd_install_performance_pack', { profileId }),
  importMrpackProfile: (mrpackPath: string, name?: string | null) =>
    invoke<Profile>('cmd_import_mrpack_profile', { mrpackPath, name: name ?? null }),
  exportProfileMrpack: (profileId: string) =>
    invoke<string>('cmd_export_profile_mrpack', { profileId }),
  checkForUpdates: (profileId?: string | null) =>
    invoke<UpdateCheckResult>('cmd_check_for_updates', { profileId: profileId ?? null }),
  applyStarclientModUpdate: (profileId: string, source: string) =>
    invoke<string>('cmd_apply_starclient_mod_update', { profileId, source }),

  // OneClient Milestones 1 & 2
  listModBundles: (profileId: string) =>
    invoke<ModBundleStatus[]>('cmd_list_mod_bundles', { profileId }),
  toggleModBundle: (profileId: string, bundleId: string, enable: boolean) =>
    invoke<BundleToggleResult>('cmd_toggle_mod_bundle', { profileId, bundleId, enable }),
  saveCustomBundle: (
    profileId: string,
    name: string,
    description: string,
    category: string,
    fileNames: string[],
  ) =>
    invoke<ModBundleDefinition>('cmd_save_custom_bundle', {
      profileId,
      name,
      description,
      category,
      fileNames,
    }),
  deleteCustomBundle: (bundleId: string) =>
    invoke<void>('cmd_delete_custom_bundle', { bundleId }),
  exportBundleJson: (bundleId: string) =>
    invoke<string>('cmd_export_bundle_json', { bundleId }),
  importBundleJson: (rawJson: string) =>
    invoke<ModBundleDefinition>('cmd_import_bundle_json', { rawJson }),
  upgradeProfileMcVersion: (
    profileId: string,
    targetMcVersion: string,
    targetFabricVersion: string,
    newName: string,
  ) =>
    invoke<ProfileUpgradeResult>('cmd_upgrade_profile_mc_version', {
      profileId,
      targetMcVersion,
      targetFabricVersion,
      newName,
    }),
  searchCurseForge: (
    query: string,
    kind: 'mods' | 'resourcepacks' | 'shaderpacks',
    mcVersion: string,
  ) => invoke<CurseForgeSearchHit[]>('cmd_search_curseforge', { query, kind, mcVersion }),
  installCurseForgeProject: (
    profileId: string,
    projectId: number,
    kind: 'mods' | 'resourcepacks' | 'shaderpacks',
    mcVersion: string,
  ) =>
    invoke<CurseForgeInstallResult>('cmd_install_curseforge_project', {
      profileId,
      projectId,
      kind,
      mcVersion,
    }),
  importCurseForgeZipProfile: (zipPath: string, name?: string | null) =>
    invoke<CurseForgeModpackImportResult>('cmd_import_curseforge_zip_profile', {
      zipPath,
      name: name ?? null,
    }),
  getJvmAutoTune: (profileId: string) =>
    invoke<JvmAutoTuneRecommendation>('cmd_get_jvm_auto_tune', { profileId }),
  applyJvmAutoTune: (profileId: string) =>
    invoke<Profile>('cmd_apply_jvm_auto_tune', { profileId }),

  listStarclientBackups: (profileId: string) =>
    invoke<StarClientBackupEntry[]>('cmd_list_starclient_backups', { profileId }),
  createStarclientBackup: (profileId: string) =>
    invoke<StarClientBackupEntry>('cmd_create_starclient_backup', { profileId }),
  restoreStarclientBackup: (profileId: string, fileName: string) =>
    invoke<void>('cmd_restore_starclient_backup', { profileId, fileName }),
  deleteStarclientBackup: (profileId: string, fileName: string) =>
    invoke<void>('cmd_delete_starclient_backup', { profileId, fileName }),
  getStarclientProfiles: (profileId: string) =>
    invoke<[StarClientModuleProfile[], string]>('cmd_get_starclient_profiles', { profileId }),
  setActiveStarclientProfile: (profileId: string, starProfileId: string) =>
    invoke<void>('cmd_set_active_starclient_profile', { profileId, starProfileId }),

  listScreenshots: (profileId?: string | null) =>
    invoke<ScreenshotItem[]>('cmd_list_screenshots', { profileId: profileId ?? null }),
  deleteScreenshot: (path: string) => invoke<void>('cmd_delete_screenshot', { path }),

  listSavedServers: (profileId: string) =>
    invoke<SavedServer[]>('cmd_list_saved_servers', { profileId }),
  addSavedServer: (profileId: string, name: string, ip: string) =>
    invoke<SavedServer[]>('cmd_add_saved_server', { profileId, name, ip }),
  removeSavedServer: (profileId: string, ip: string) =>
    invoke<SavedServer[]>('cmd_remove_saved_server', { profileId, ip }),

  // Milestone 3
  listWardrobeSkins: () => invoke<WardrobeSkin[]>('cmd_list_wardrobe_skins'),
  saveWardrobeSkin: (
    name: string,
    variant: string,
    pngBase64: string,
    existingId?: string | null,
  ) =>
    invoke<WardrobeSkin>('cmd_save_wardrobe_skin', {
      name,
      variant,
      pngBase64,
      existingId: existingId ?? null,
    }),
  deleteWardrobeSkin: (skinId: string) => invoke<void>('cmd_delete_wardrobe_skin', { skinId }),
  fetchPlayerSkin: (username: string) =>
    invoke<FetchedPlayerSkin>('cmd_fetch_player_skin', { username }),
  uploadSkinToMojang: (accountUuid: string, variant: string, pngBase64: string) =>
    invoke<void>('cmd_upload_skin_to_mojang', { accountUuid, variant, pngBase64 }),
  getMojangCapes: (accountUuid: string) =>
    invoke<MojangCape[]>('cmd_get_mojang_capes', { accountUuid }),
  setMojangCape: (accountUuid: string, capeId: string | null) =>
    invoke<void>('cmd_set_mojang_cape', { accountUuid, capeId }),
  getStarclientCosmetics: (profileId: string, accountUuid: string) =>
    invoke<StarCosmeticsBundle>('cmd_get_starclient_cosmetics', { profileId, accountUuid }),
  saveStarclientCosmetics: (
    profileId: string,
    accountUuid: string,
    cosmetics: StarAccountCosmetics,
  ) => invoke<void>('cmd_save_starclient_cosmetics', { profileId, accountUuid, cosmetics }),
  buyStarclientCosmetic: (
    profileId: string,
    accountUuid: string,
    cosmeticId: string,
  ) =>
    invoke<StarCosmeticsBundle>('cmd_buy_starclient_cosmetic', {
      profileId,
      accountUuid,
      cosmeticId,
    }),
  claimDailyStarCoins: (profileId: string, accountUuid: string) =>
    invoke<DailyClaimResponse>('cmd_claim_daily_star_coins', { profileId, accountUuid }),
  purchaseStarCoinsBundle: (profileId: string, accountUuid: string, sku: string) =>
    invoke<StarCoinsBundlePurchaseResponse>('cmd_purchase_star_coins_bundle', {
      profileId,
      accountUuid,
      sku,
    }),
  getStarclientStoreUrl: (profileId: string) =>
    invoke<string>('cmd_get_starclient_store_url', { profileId }),
  getStarPassState: (profileId: string, accountUuid: string) =>
    invoke<StarPassState>('get_star_pass_state', { profileId, accountUuid }),
  claimStarPassReward: (
    profileId: string,
    accountUuid: string,
    tierNumber: number,
    premiumTrack: boolean,
  ) =>
    invoke<StarPassState>('claim_star_pass_reward', {
      profileId,
      accountUuid,
      tierNumber,
      premiumTrack,
    }),
  claimAllStarPassRewards: (profileId: string, accountUuid: string) =>
    invoke<StarPassState>('claim_all_star_pass_rewards', { profileId, accountUuid }),
  buyStarPassPremium: (profileId: string, accountUuid: string) =>
    invoke<StarPassState>('buy_star_pass_premium', { profileId, accountUuid }),
  buyStarPassTierSkip: (profileId: string, accountUuid: string) =>
    invoke<StarPassState>('buy_star_pass_tier_skip', { profileId, accountUuid }),

  // Milestone 4
  listWorlds: (profileId: string) => invoke<WorldSummary[]>('cmd_list_worlds', { profileId }),
  loadWorldDetails: (profileId: string, worldFolder: string) =>
    invoke<WorldDetails>('cmd_load_world_details', { profileId, worldFolder }),
  saveWorldDetails: (profileId: string, worldFolder: string, details: WorldDetails) =>
    invoke<void>('cmd_save_world_details', { profileId, worldFolder, details }),
  backupWorld: (profileId: string, worldFolder: string) =>
    invoke<string>('cmd_backup_world', { profileId, worldFolder }),
  cloneWorld: (profileId: string, worldFolder: string, newName: string) =>
    invoke<string>('cmd_clone_world', { profileId, worldFolder, newName }),
  deleteWorld: (profileId: string, worldFolder: string) =>
    invoke<void>('cmd_delete_world', { profileId, worldFolder }),
  importWorldZip: (profileId: string, zipPath: string) =>
    invoke<string>('cmd_import_world_zip', { profileId, zipPath }),
  listWorldRegions: (profileId: string, worldFolder: string, dimension: string) =>
    invoke<RegionFileInfo[]>('cmd_list_world_regions', { profileId, worldFolder, dimension }),
  renderRegionMap: (
    profileId: string,
    worldFolder: string,
    dimension: string,
    rx: number,
    rz: number,
  ) => invoke<RegionMapData>('cmd_render_region_map', { profileId, worldFolder, dimension, rx, rz }),
  pruneRegionChunks: (
    profileId: string,
    worldFolder: string,
    dimension: string,
    rx: number,
    rz: number,
    chunks: [number, number][],
  ) =>
    invoke<number>('cmd_prune_region_chunks', {
      profileId,
      worldFolder,
      dimension,
      rx,
      rz,
      chunks,
    }),

  onLaunchProgress: (cb: (e: LaunchProgressEvent) => void): Promise<UnlistenFn> =>
    listen<LaunchProgressEvent>('launch-progress', (ev) => cb(ev.payload)),
  onGameStarted: (cb: (e: RunningInstanceState) => void): Promise<UnlistenFn> =>
    listen<RunningInstanceState>('game-started', (ev) => cb(ev.payload)),
  onGameLog: (cb: (e: GameLogEvent) => void): Promise<UnlistenFn> =>
    listen<GameLogEvent>('game-log', (ev) => cb(ev.payload)),
  onStartupTiming: (cb: (e: StartupTiming) => void): Promise<UnlistenFn> =>
    listen<StartupTiming>('startup-timing', (ev) => cb(ev.payload)),
  onCrashDiagnosis: (cb: (e: CrashDiagnosis) => void): Promise<UnlistenFn> =>
    listen<CrashDiagnosis>('crash-diagnosis', (ev) => cb(ev.payload)),
  onGameExit: (cb: (e: GameExitEvent) => void): Promise<UnlistenFn> =>
    listen<GameExitEvent>('game-exit', (ev) => cb(ev.payload)),
  onLaunchError: (cb: (e: [string, string]) => void): Promise<UnlistenFn> =>
    listen<[string, string]>('launch-error', (ev) => cb(ev.payload)),
  onAuthStatus: (cb: (msg: string) => void): Promise<UnlistenFn> =>
    listen<string>('auth-status', (ev) => cb(ev.payload)),
};
