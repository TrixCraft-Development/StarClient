use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub enum GcPreset {
    Zgc,
    G1gc,
    Auto,
    Custom,
}

impl Default for GcPreset {
    fn default() -> Self {
        Self::Zgc
    }
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "camelCase")]
pub enum StarClientEdition {
    #[default]
    Full,
    #[serde(alias = "legit")]
    Lite,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Profile {
    pub id: String,
    pub name: String,
    pub mc_version: String,
    pub fabric_version: String,
    pub star_client_compatible: bool,
    #[serde(default)]
    pub star_client_edition: StarClientEdition,
    pub auto_sync_dev_jar: bool,
    #[serde(default)]
    pub aot_fast_boot: bool,
    pub ram_mb: u32,
    pub gc_preset: GcPreset,
    pub custom_jvm_args: String,
    pub java_path: Option<String>,
    pub dlss_interposer_arg: bool,
    pub imported_from: Option<String>,
    pub last_played_at: Option<String>,
    pub created_at: String,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub enum AccountType {
    Microsoft,
    Offline,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountStored {
    pub id: String,
    pub account_type: AccountType,
    pub username: String,
    pub uuid: String,
    pub has_refresh_token: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountPublic {
    pub id: String,
    pub account_type: AccountType,
    pub username: String,
    pub uuid: String,
    pub active: bool,
    pub has_refresh_token: bool,
    pub rank: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct StoredSecrets {
    pub access_token: String,
    pub refresh_token: String,
    pub client_id: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DeviceCodeSession {
    pub client_id: String,
    pub device_code: String,
    pub user_code: String,
    pub verification_uri: String,
    pub expires_in: u64,
    pub interval_seconds: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct JavaRuntime {
    pub path: String,
    pub version: String,
    pub major_version: u32,
    pub vendor: String,
    pub managed: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct McVersionInfo {
    pub id: String,
    pub version_type: String,
    pub url: String,
    pub release_time: String,
    pub star_client_compatible: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FabricLoaderInfo {
    pub version: String,
    pub stable: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModrinthCandidate {
    pub source_path: String,
    pub name: String,
    pub mc_version: String,
    pub fabric_version: String,
    pub mod_count: usize,
    pub world_count: usize,
    pub resourcepack_count: usize,
    pub shader_count: usize,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DlssDonorSource {
    pub label: String,
    pub path: String,
    pub file_count: usize,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DlssStatus {
    pub dlss_dir: String,
    pub has_interposer: bool,
    pub has_dlss_sr: bool,
    pub has_dlss_fg: bool,
    pub has_pcl: bool,
    pub has_reflex: bool,
    pub interposer_jvm_arg_enabled: bool,
    pub available_donor_sources: Vec<DlssDonorSource>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AotCacheStatus {
    pub enabled: bool,
    pub exists: bool,
    pub valid: bool,
    pub size_bytes: u64,
    pub cache_path: String,
    pub state: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LaunchProgressEvent {
    pub profile_id: String,
    pub stage: String,
    pub message: String,
    pub current: u64,
    pub total: u64,
    pub indeterminate: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GameLogEvent {
    pub instance_id: String,
    pub profile_id: String,
    pub timestamp: String,
    pub level: String,
    pub stream: String,
    pub line: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StartupTiming {
    pub instance_id: String,
    pub profile_id: String,
    pub pre_window_ms: f64,
    pub datafixer_text: String,
    pub datafixer_ms: Option<f64>,
    pub streamline_text: String,
    pub streamline_ms: Option<f64>,
    pub starclient_init_ms: f64,
    pub config_load_ms: f64,
    pub total_ms: f64,
    #[serde(default)]
    pub resource_reload_ms: Option<f64>,
    #[serde(default)]
    pub sound_init_text: Option<String>,
    #[serde(default)]
    pub sound_init_ms: Option<f64>,
    #[serde(default)]
    pub aot_mode: Option<String>,
    pub raw_line: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CrashDiagnosis {
    pub instance_id: String,
    pub profile_id: String,
    pub title: String,
    pub explanation: String,
    pub recommendation: String,
    pub exit_code: Option<i32>,
    #[serde(default)]
    pub severity: String,
    #[serde(default)]
    pub suspected_mod: Option<String>,
    #[serde(default)]
    pub suspected_jar: Option<String>,
    #[serde(default)]
    pub fix_steps: Vec<String>,
    #[serde(default)]
    pub suggested_ram_mb: Option<u32>,
    #[serde(default)]
    pub crash_report_path: Option<String>,
    #[serde(default)]
    pub raw_excerpt: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LauncherSettings {
    pub default_ram_mb: u32,
    pub default_gc_preset: GcPreset,
    pub download_concurrency: usize,
    pub dev_build_libs_dir: Option<String>,
    pub auto_sync_dev_starclient: bool,
    #[serde(default)]
    pub update_manifest_url: Option<String>,
    #[serde(default = "default_true")]
    pub auto_check_updates: bool,
    #[serde(default)]
    pub curseforge_api_key: Option<String>,
}

impl Default for LauncherSettings {
    fn default() -> Self {
        Self {
            default_ram_mb: 4096,
            default_gc_preset: GcPreset::Zgc,
            download_concurrency: 10,
            dev_build_libs_dir: None,
            auto_sync_dev_starclient: true,
            update_manifest_url: None,
            auto_check_updates: true,
            curseforge_api_key: None,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct LauncherData {
    pub profiles: Vec<Profile>,
    pub accounts: Vec<AccountStored>,
    pub active_profile_id: Option<String>,
    pub active_account_uuid: Option<String>,
    pub settings: LauncherSettings,
    #[serde(default)]
    pub custom_bundles: Vec<ModBundleDefinition>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SystemInfo {
    pub total_ram_mb: u32,
    pub recommended_max_ram_mb: u32,
    #[serde(default)]
    pub cpu_cores: usize,
    pub data_dir: String,
    pub dev_jar_path: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RunningInstanceState {
    pub instance_id: String,
    pub profile_id: String,
    pub profile_name: String,
    pub slot_number: u32,
    pub account_uuid: String,
    pub account_username: String,
    pub ram_mb: u32,
    pub pid: u32,
    pub is_sandbox: bool,
    pub sandbox_dir: Option<String>,
    pub started_at_ms: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GameExitEvent {
    pub instance_id: String,
    pub profile_id: String,
    pub exit_code: Option<i32>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DevJarInfo {
    pub path: String,
    pub file_name: String,
    pub size_bytes: u64,
    pub modified_ms: u64,
}

// --- Milestone 2: Content, Star Client Config Center, Gallery, Servers ---

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InstalledContentItem {
    pub file_name: String,
    pub path: String,
    pub size_bytes: u64,
    pub enabled: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModrinthSearchHit {
    pub project_id: String,
    pub slug: String,
    pub title: String,
    pub description: String,
    pub author: String,
    pub icon_url: Option<String>,
    pub downloads: u64,
    pub categories: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarClientBackupEntry {
    pub file_name: String,
    pub kind: String,
    pub last_modified_ms: u64,
    pub size_bytes: u64,
    pub enabled_modules: usize,
    pub profile_count: usize,
    pub is_last_good_bak: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarClientModuleProfile {
    pub id: String,
    pub name: String,
    pub icon: String,
    pub active: bool,
    pub enabled_modules: usize,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ScreenshotItem {
    pub profile_id: String,
    pub file_name: String,
    pub path: String,
    pub size_bytes: u64,
    pub modified_ms: u64,
    pub data_url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SavedServer {
    pub name: String,
    pub ip: String,
    pub icon: Option<String>,
}

// --- Milestone 3: 3D Skin & Cosmetic Studio ---

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WardrobeSkin {
    pub id: String,
    pub name: String,
    pub variant: String,
    pub created_at: String,
    pub data_url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FetchedPlayerSkin {
    pub username: String,
    pub uuid: String,
    pub variant: String,
    pub skin_data_url: String,
    pub cape_data_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MojangCape {
    pub id: String,
    pub state: String,
    pub url: String,
    pub alias: String,
    pub data_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarCosmeticPreset {
    pub id: String,
    pub name: String,
    pub category: String,
    pub rarity: String,
    pub description: String,
    pub texture_data_url: Option<String>,
    pub price: u64,
    pub owned: bool,
    pub animated: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct StarWalletInfo {
    pub star_coins: u64,
    pub lifetime_earned: u64,
    pub lifetime_spent: u64,
    pub daily_streak: i32,
    pub best_daily_streak: i32,
    pub can_claim_daily: bool,
    pub next_daily_reward: u64,
    pub unlocked_ids: Vec<String>,
    pub account_rank: String,
    pub has_staff_free_unlock: bool,
    pub has_premium_access: bool,
    pub has_premium_discount: bool,
}

fn default_true() -> bool {
    true
}

fn default_always() -> String {
    "Always".to_string()
}

fn default_normal() -> String {
    "Normal".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct StarAccountCosmetics {
    pub equipped_cape: Option<String>,
    pub equipped_wings: Option<String>,
    pub equipped_headwear: Option<String>,
    #[serde(default)]
    pub equipped_pet: Option<String>,
    #[serde(default, alias = "equippedTrail")]
    pub equipped_aura: Option<String>,
    pub equipped_badge: Option<String>,
    #[serde(default = "default_always", alias = "trailMode")]
    pub aura_mode: String,
    #[serde(default = "default_normal")]
    pub aura_intensity: String,
    #[serde(default)]
    pub hide_aura_in_first_person: bool,
    pub cape_wave_speed: f32,
    pub cape_wave_amplitude: f32,
    pub cape_wind_sway: bool,
    #[serde(default)]
    pub auto_hide_helmet_headwear: bool,
    #[serde(default = "default_true")]
    pub auto_hide_elytra_wings: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarCosmeticsBundle {
    pub account_cosmetics: StarAccountCosmetics,
    pub wallet: StarWalletInfo,
    pub presets: Vec<StarCosmeticPreset>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DailyClaimResponse {
    pub claimed: bool,
    pub coins_awarded: u64,
    pub new_streak: i32,
    pub bundle: StarCosmeticsBundle,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarCoinsBundlePurchaseResponse {
    pub sku: String,
    pub product_name: String,
    pub coins_added: u64,
    pub unlocked_cosmetics: Vec<String>,
    pub order_number: String,
    pub bundle: StarCosmeticsBundle,
}

// --- Milestone 4: World Editor & .mca Chunk Map ---

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WorldSummary {
    pub folder_name: String,
    pub level_name: String,
    pub game_type: i32,
    pub difficulty: i32,
    pub hardcore: bool,
    pub allow_commands: bool,
    pub last_played_ms: i64,
    pub size_bytes: u64,
    pub icon_data_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InventorySlotItem {
    pub slot: i32,
    pub item_id: String,
    pub count: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlayerEditData {
    pub player_file: Option<String>,
    pub pos_x: f64,
    pub pos_y: f64,
    pub pos_z: f64,
    pub dimension: String,
    pub health: f32,
    pub food_level: i32,
    pub xp_level: i32,
    pub game_mode: Option<i32>,
    pub inventory: Vec<InventorySlotItem>,
    pub ender_items: Vec<InventorySlotItem>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WorldDetails {
    pub folder_name: String,
    pub level_name: String,
    pub seed: String,
    pub game_type: i32,
    pub difficulty: i32,
    pub difficulty_locked: bool,
    pub hardcore: bool,
    pub allow_commands: bool,
    pub day_time: i64,
    pub raining: bool,
    pub thundering: bool,
    pub border_size: f64,
    pub spawn_x: i32,
    pub spawn_y: i32,
    pub spawn_z: i32,
    pub game_rules: std::collections::BTreeMap<String, String>,
    pub player: PlayerEditData,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RegionFileInfo {
    pub file_name: String,
    pub rx: i32,
    pub rz: i32,
    pub size_bytes: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RegionMapData {
    pub rx: i32,
    pub rz: i32,
    pub dimension: String,
    pub image_data_url: String,
    pub populated_chunks: Vec<bool>,
    pub populated_count: usize,
}

// --- Ecosystem Polish: Dependencies, Updates, Compatibility, Updater ---

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModInstallResult {
    pub primary_file: String,
    pub installed_dependencies: Vec<String>,
    pub skipped_dependencies: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModUpdateEntry {
    pub file_name: String,
    pub project_id: String,
    pub project_name: String,
    pub current_version: String,
    pub latest_version: String,
    pub latest_file_name: String,
    pub download_url: String,
    pub changelog: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModBatchUpdateResult {
    pub updated: Vec<String>,
    pub failed: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModCompatIssue {
    pub severity: String,
    pub jar_file_name: String,
    pub mod_id: String,
    pub mod_name: String,
    pub mod_version: String,
    pub nested_jar: Option<String>,
    pub required_constraint: String,
    pub reason: String,
    pub can_disable: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModCompatibilityReport {
    pub mc_version: String,
    pub checked_jars: usize,
    pub issues: Vec<ModCompatIssue>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PerformancePackResult {
    pub installed: Vec<String>,
    pub already_present: Vec<String>,
    pub unavailable: Vec<String>,
    pub failed: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateCheckResult {
    pub current_launcher_version: String,
    pub latest_launcher_version: Option<String>,
    pub launcher_update_available: bool,
    pub launcher_download_url: Option<String>,
    pub launcher_changelog: String,
    pub mod_update_available: bool,
    pub current_mod_jar: Option<String>,
    pub latest_mod_label: Option<String>,
    pub latest_mod_source: Option<String>,
    pub checked_remote: bool,
    pub note: String,
}

// --- OneClient Milestones 1 & 2: Bundles, Upgrade Wizard, CurseForge, JVM Auto-Tuner ---

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModBundleItem {
    #[serde(default)]
    pub modrinth_project_id: Option<String>,
    #[serde(default)]
    pub curseforge_project_id: Option<u64>,
    pub mod_id: String,
    pub label: String,
    #[serde(default)]
    pub file_name: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModBundleDefinition {
    pub id: String,
    pub name: String,
    pub description: String,
    pub category: String,
    pub icon: String,
    #[serde(default)]
    pub builtin: bool,
    pub items: Vec<ModBundleItem>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct ProfileBundleState {
    #[serde(default)]
    pub enabled_bundle_ids: Vec<String>,
    #[serde(default)]
    pub bundle_owned_files: std::collections::HashMap<String, Vec<String>>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModBundleStatus {
    pub bundle: ModBundleDefinition,
    pub enabled: bool,
    pub installed_count: usize,
    pub total_count: usize,
    pub owned_files: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BundleToggleResult {
    pub bundle_id: String,
    pub enabled: bool,
    pub installed: Vec<String>,
    pub reenabled: Vec<String>,
    pub disabled: Vec<String>,
    pub unavailable: Vec<String>,
    pub failed: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ProfileUpgradeResult {
    pub new_profile: Profile,
    pub kept_compatible: Vec<String>,
    pub updated_mods: Vec<String>,
    pub disabled_incompatible: Vec<String>,
    pub failed_updates: Vec<String>,
    pub report: ModCompatibilityReport,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeSearchHit {
    pub project_id: u64,
    pub slug: String,
    pub title: String,
    pub description: String,
    pub author: String,
    pub icon_url: Option<String>,
    pub downloads: u64,
    pub website_url: String,
    pub categories: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RestrictedModInfo {
    pub name: String,
    pub file_name: String,
    pub website_url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeInstallResult {
    pub primary_file: Option<String>,
    pub installed_dependencies: Vec<String>,
    pub restricted_items: Vec<RestrictedModInfo>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeModpackImportResult {
    pub profile: Profile,
    pub installed_count: usize,
    pub restricted_items: Vec<RestrictedModInfo>,
    pub failed: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct JvmAutoTuneRecommendation {
    pub recommended_ram_mb: u32,
    pub recommended_gc: GcPreset,
    pub effective_gc_label: String,
    pub recommended_flags: Vec<String>,
    pub mod_count: usize,
    pub total_system_ram_mb: u32,
    pub cpu_cores: usize,
    pub reasons: Vec<String>,
}

