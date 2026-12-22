export type GcPreset = 'zgc' | 'g1gc' | 'auto' | 'custom';
export type StarClientEdition = 'full' | 'lite';

export interface Profile {
  id: string;
  name: string;
  mcVersion: string;
  fabricVersion: string;
  starClientCompatible: boolean;
  starClientEdition?: StarClientEdition;
  autoSyncDevJar: boolean;
  aotFastBoot?: boolean;
  ramMb: number;
  gcPreset: GcPreset;
  customJvmArgs: string;
  javaPath: string | null;
  dlssInterposerArg: boolean;
  importedFrom: string | null;
  lastPlayedAt: string | null;
  createdAt: string;
}

export type AccountType = 'microsoft' | 'offline';

export interface AccountPublic {
  id: string;
  accountType: AccountType;
  username: string;
  uuid: string;
  active: boolean;
  hasRefreshToken: boolean;
  rank?: string;
}

export interface DeviceCodeSession {
  clientId: string;
  deviceCode: string;
  userCode: string;
  verificationUri: string;
  expiresIn: number;
  intervalSeconds: number;
}

export interface JavaRuntime {
  path: string;
  version: string;
  majorVersion: number;
  vendor: string;
  managed: boolean;
}

export interface McVersionInfo {
  id: string;
  versionType: string;
  url: string;
  releaseTime: string;
  starClientCompatible: boolean;
}

export interface FabricLoaderInfo {
  version: string;
  stable: boolean;
}

export interface ModrinthCandidate {
  sourcePath: string;
  name: string;
  mcVersion: string;
  fabricVersion: string;
  modCount: number;
  worldCount: number;
  resourcepackCount: number;
  shaderCount: number;
}

export interface DlssDonorSource {
  label: string;
  path: string;
  fileCount: number;
}

export interface DlssStatus {
  dlssDir: string;
  hasInterposer: boolean;
  hasDlssSr: boolean;
  hasDlssFg: boolean;
  hasPcl: boolean;
  hasReflex: boolean;
  interposerJvmArgEnabled: boolean;
  availableDonorSources: DlssDonorSource[];
}

export interface LaunchProgressEvent {
  profileId: string;
  stage: string;
  message: string;
  current: number;
  total: number;
  indeterminate: boolean;
}

export interface GameLogEvent {
  instanceId: string;
  profileId: string;
  timestamp: string;
  level: 'INFO' | 'WARN' | 'ERROR' | string;
  stream: string;
  line: string;
}

export interface StartupTiming {
  instanceId: string;
  profileId: string;
  preWindowMs: number;
  datafixerText: string;
  datafixerMs: number | null;
  streamlineText: string;
  streamlineMs: number | null;
  starclientInitMs: number;
  configLoadMs: number;
  totalMs: number;
  resourceReloadMs?: number | null;
  soundInitText?: string | null;
  soundInitMs?: number | null;
  aotMode?: string | null;
  rawLine: string;
}

export interface AotCacheStatus {
  enabled: boolean;
  exists: boolean;
  valid: boolean;
  sizeBytes: number;
  cachePath: string;
  state: 'active' | 'training' | 'stale' | 'disabled' | string;
}

export interface CrashDiagnosis {
  instanceId: string;
  profileId: string;
  title: string;
  explanation: string;
  recommendation: string;
  exitCode: number | null;
  severity?: string;
  suspectedMod?: string | null;
  suspectedJar?: string | null;
  fixSteps?: string[];
  suggestedRamMb?: number | null;
  crashReportPath?: string | null;
  rawExcerpt?: string;
}

export interface LauncherSettings {
  defaultRamMb: number;
  defaultGcPreset: GcPreset;
  downloadConcurrency: number;
  devBuildLibsDir: string | null;
  autoSyncDevStarclient: boolean;
  updateManifestUrl?: string | null;
  autoCheckUpdates?: boolean;
  curseforgeApiKey?: string | null;
}

export interface SystemInfo {
  totalRamMb: number;
  recommendedMaxRamMb: number;
  cpuCores?: number;
  dataDir: string;
  devJarPath: string | null;
}

export interface RunningInstanceState {
  instanceId: string;
  profileId: string;
  profileName: string;
  slotNumber: number;
  accountUuid: string;
  accountUsername: string;
  ramMb: number;
  pid: number;
  isSandbox: boolean;
  sandboxDir: string | null;
  startedAtMs: number;
}

export interface GameExitEvent {
  instanceId: string;
  profileId: string;
  exitCode: number | null;
}

export interface ConsoleSession {
  instanceId: string;
  profileId: string;
  profileName: string;
  slotNumber: number;
  accountUsername: string;
  isSandbox: boolean;
  pid: number;
  ramMb: number;
  status: 'running' | 'exited' | 'crashed';
  exitCode: number | null;
  logs: GameLogEvent[];
  startupTiming: StartupTiming | null;
  crashDiagnosis: CrashDiagnosis | null;
}

export interface DevJarInfo {
  path: string;
  fileName: string;
  sizeBytes: number;
  modifiedMs: number;
}

export type NavTab =
  | 'play'
  | 'profiles'
  | 'content'
  | 'studio'
  | 'starpass'
  | 'worlds'
  | 'starclient'
  | 'accounts'
  | 'console'
  | 'settings';

export interface InstalledContentItem {
  fileName: string;
  path: string;
  sizeBytes: number;
  enabled: boolean;
}

export interface ModrinthSearchHit {
  projectId: string;
  slug: string;
  title: string;
  description: string;
  author: string;
  iconUrl: string | null;
  downloads: number;
  categories: string[];
}

export interface StarClientBackupEntry {
  fileName: string;
  kind: string;
  lastModifiedMs: number;
  sizeBytes: number;
  enabledModules: number;
  profileCount: number;
  isLastGoodBak: boolean;
}

export interface StarClientModuleProfile {
  id: string;
  name: string;
  icon: string;
  active: boolean;
  enabledModules: number;
}

export interface ScreenshotItem {
  profileId: string;
  fileName: string;
  path: string;
  sizeBytes: number;
  modifiedMs: number;
  dataUrl: string;
}

export interface SavedServer {
  name: string;
  ip: string;
  icon: string | null;
}

export interface WardrobeSkin {
  id: string;
  name: string;
  variant: 'classic' | 'slim' | string;
  createdAt: string;
  dataUrl: string;
}

export interface FetchedPlayerSkin {
  username: string;
  uuid: string;
  variant: 'classic' | 'slim' | string;
  skinDataUrl: string;
  capeDataUrl: string | null;
}

export interface MojangCape {
  id: string;
  state: string;
  url: string;
  alias: string;
  dataUrl: string | null;
}

export interface StarCosmeticPreset {
  id: string;
  name: string;
  category: 'CAPE' | 'WINGS' | 'HEADWEAR' | 'PET' | 'AURA' | 'BADGE' | string;
  rarity: string;
  description: string;
  textureDataUrl: string | null;
  price: number;
  owned: boolean;
  animated: boolean;
}

export interface StarWalletInfo {
  starCoins: number;
  lifetimeEarned: number;
  lifetimeSpent: number;
  dailyStreak: number;
  bestDailyStreak: number;
  canClaimDaily: boolean;
  nextDailyReward: number;
  unlockedIds: string[];
  accountRank: string;
  hasStaffFreeUnlock: boolean;
  hasPremiumAccess: boolean;
  hasPremiumDiscount: boolean;
}

export interface StarAccountCosmetics {
  equippedCape: string | null;
  equippedWings: string | null;
  equippedHeadwear: string | null;
  equippedPet?: string | null;
  equippedAura: string | null;
  equippedBadge: string | null;
  auraMode: string;
  auraIntensity?: string;
  hideAuraInFirstPerson?: boolean;
  capeWaveSpeed: number;
  capeWaveAmplitude: number;
  capeWindSway: boolean;
  autoHideHelmetHeadwear?: boolean;
  autoHideElytraWings?: boolean;
}

export interface StarCosmeticsBundle {
  accountCosmetics: StarAccountCosmetics;
  wallet: StarWalletInfo;
  presets: StarCosmeticPreset[];
}

export interface DailyClaimResponse {
  claimed: boolean;
  coinsAwarded: number;
  newStreak: number;
  bundle: StarCosmeticsBundle;
}

export interface StarCoinsBundlePurchaseResponse {
  sku: string;
  productName: string;
  coinsAdded: number;
  unlockedCosmetics: string[];
  orderNumber: string;
  bundle: StarCosmeticsBundle;
}

export interface WorldSummary {
  folderName: string;
  levelName: string;
  gameType: number;
  difficulty: number;
  hardcore: boolean;
  allowCommands: boolean;
  lastPlayedMs: number;
  sizeBytes: number;
  iconDataUrl: string | null;
}

export interface InventorySlotItem {
  slot: number;
  itemId: string;
  count: number;
}

export interface PlayerEditData {
  playerFile: string | null;
  posX: number;
  posY: number;
  posZ: number;
  dimension: string;
  health: number;
  foodLevel: number;
  xpLevel: number;
  gameMode: number | null;
  inventory: InventorySlotItem[];
  enderItems: InventorySlotItem[];
}

export interface WorldDetails {
  folderName: string;
  levelName: string;
  seed: string;
  gameType: number;
  difficulty: number;
  difficultyLocked: boolean;
  hardcore: boolean;
  allowCommands: boolean;
  dayTime: number;
  raining: boolean;
  thundering: boolean;
  borderSize: number;
  spawnX: number;
  spawnY: number;
  spawnZ: number;
  gameRules: Record<string, string>;
  player: PlayerEditData;
}

export interface RegionFileInfo {
  fileName: string;
  rx: number;
  rz: number;
  sizeBytes: number;
}

export interface RegionMapData {
  rx: number;
  rz: number;
  dimension: string;
  imageDataUrl: string;
  populatedChunks: boolean[];
  populatedCount: number;
}

export interface StarPassReward {
  rewardType: 'COINS' | 'COSMETIC' | 'BADGE' | string;
  coins: number;
  cosmeticId: string | null;
  label: string;
  icon: string;
}

export interface StarPassTier {
  tier: number;
  freeReward: StarPassReward | null;
  premiumReward: StarPassReward | null;
  freeClaimed: boolean;
  premiumClaimed: boolean;
}

export interface StarPassQuest {
  id: string;
  cadence: 'DAILY' | 'WEEKLY' | 'MONTHLY' | string;
  title: string;
  statKey: string;
  progress: number;
  targetDelta: number;
  xpReward: number;
  completed: boolean;
}

export interface StarPassState {
  seasonId: string;
  themeName: string;
  themeSubtitle: string;
  primaryColor: string;
  secondaryColor: string;
  dateRange: string;
  countdown: string;
  xp: number;
  currentTier: number;
  maxTier: number;
  xpPerTier: number;
  xpIntoTier: number;
  premiumCost: number;
  tierSkipCost: number;
  premiumActive: boolean;
  rankFreePremium: boolean;
  starCoins: number;
  claimableCount: number;
  lastRolloverSummary: string;
  statusMessage: string | null;
  tiers: StarPassTier[];
  quests: StarPassQuest[];
}

export interface ModInstallResult {
  primaryFile: string;
  installedDependencies: string[];
  skippedDependencies: string[];
}

export interface ModUpdateEntry {
  fileName: string;
  projectId: string;
  projectName: string;
  currentVersion: string;
  latestVersion: string;
  latestFileName: string;
  downloadUrl: string;
  changelog: string;
}

export interface ModBatchUpdateResult {
  updated: string[];
  failed: string[];
}

export interface ModCompatIssue {
  severity: 'error' | 'warning' | string;
  jarFileName: string;
  modId: string;
  modName: string;
  modVersion: string;
  nestedJar: string | null;
  requiredConstraint: string;
  reason: string;
  canDisable: boolean;
}

export interface ModCompatibilityReport {
  mcVersion: string;
  checkedJars: number;
  issues: ModCompatIssue[];
}

export interface PerformancePackResult {
  installed: string[];
  alreadyPresent: string[];
  unavailable: string[];
  failed: string[];
}

export interface UpdateCheckResult {
  currentLauncherVersion: string;
  latestLauncherVersion: string | null;
  launcherUpdateAvailable: boolean;
  launcherDownloadUrl: string | null;
  launcherChangelog: string;
  modUpdateAvailable: boolean;
  currentModJar: string | null;
  latestModLabel: string | null;
  latestModSource: string | null;
  checkedRemote: boolean;
  note: string;
}

export interface ModBundleItem {
  modrinthProjectId?: string | null;
  curseforgeProjectId?: number | null;
  modId: string;
  label: string;
  fileName?: string | null;
}

export interface ModBundleDefinition {
  id: string;
  name: string;
  description: string;
  category: string;
  icon: string;
  builtin: boolean;
  items: ModBundleItem[];
}

export interface ModBundleStatus {
  bundle: ModBundleDefinition;
  enabled: boolean;
  installedCount: number;
  totalCount: number;
  ownedFiles: string[];
}

export interface BundleToggleResult {
  bundleId: string;
  enabled: boolean;
  installed: string[];
  reenabled: string[];
  disabled: string[];
  unavailable: string[];
  failed: string[];
}

export interface ProfileUpgradeResult {
  newProfile: Profile;
  keptCompatible: string[];
  updatedMods: string[];
  disabledIncompatible: string[];
  failedUpdates: string[];
  report: ModCompatibilityReport;
}

export interface CurseForgeSearchHit {
  projectId: number;
  slug: string;
  title: string;
  description: string;
  author: string;
  iconUrl: string | null;
  downloads: number;
  websiteUrl: string;
  categories: string[];
}

export interface RestrictedModInfo {
  name: string;
  fileName: string;
  websiteUrl: string;
}

export interface CurseForgeInstallResult {
  primaryFile: string | null;
  installedDependencies: string[];
  restrictedItems: RestrictedModInfo[];
}

export interface CurseForgeModpackImportResult {
  profile: Profile;
  installedCount: number;
  restrictedItems: RestrictedModInfo[];
  failed: string[];
}

export interface JvmAutoTuneRecommendation {
  recommendedRamMb: number;
  recommendedGc: GcPreset;
  effectiveGcLabel: string;
  recommendedFlags: string[];
  modCount: number;
  totalSystemRamMb: number;
  cpuCores: number;
  reasons: string[];
}
