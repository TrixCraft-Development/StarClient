import { useEffect, useState } from 'react';
import {
  ArrowUpCircle,
  CheckCircle2,
  Copy,
  Cpu,
  Download,
  FolderOpen,
  Layers,
  Play,
  Sliders,
  Sparkles,
  Trash2,
  X,
  XCircle,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  AotCacheStatus,
  DlssStatus,
  FabricLoaderInfo,
  GcPreset,
  JavaRuntime,
  JvmAutoTuneRecommendation,
  McVersionInfo,
  ModrinthCandidate,
  Profile,
  ProfileUpgradeResult,
  SystemInfo,
} from '../types/launcher';

interface ProfilesViewProps {
  profiles: Profile[];
  activeProfileId: string | null;
  systemInfo: SystemInfo | null;
  javaRuntimes: JavaRuntime[];
  showCreateModal: boolean;
  showImportModal: boolean;
  onSetShowCreateModal: (open: boolean) => void;
  onSetShowImportModal: (open: boolean) => void;
  onProfilesChanged: () => Promise<void>;
  onSelectAndPlay: (id: string) => void;
  onError: (msg: string) => void;
}

export function ProfilesView({
  profiles,
  activeProfileId,
  systemInfo,
  javaRuntimes,
  showCreateModal,
  showImportModal,
  onSetShowCreateModal,
  onSetShowImportModal,
  onProfilesChanged,
  onSelectAndPlay,
  onError,
}: ProfilesViewProps) {
  const [editing, setEditing] = useState<Profile | null>(null);
  const [dlssStatus, setDlssStatus] = useState<DlssStatus | null>(null);
  const [aotStatus, setAotStatus] = useState<AotCacheStatus | null>(null);
  const [aotError, setAotError] = useState<string | null>(null);
  const [aotBusy, setAotBusy] = useState(false);
  const [customDllFolder, setCustomDllFolder] = useState('');
  const [dlssBusy, setDlssBusy] = useState(false);

  // JVM Auto-Tuner state
  const [autoTune, setAutoTune] = useState<JvmAutoTuneRecommendation | null>(null);
  const [autoTuneBusy, setAutoTuneBusy] = useState(false);

  // Upgrade MC Version Wizard state
  const [upgradingProfile, setUpgradingProfile] = useState<Profile | null>(null);
  const [upgradeVersions, setUpgradeVersions] = useState<McVersionInfo[]>([]);
  const [upgradeTargetMc, setUpgradeTargetMc] = useState('');
  const [upgradeLoaders, setUpgradeLoaders] = useState<FabricLoaderInfo[]>([]);
  const [upgradeTargetFabric, setUpgradeTargetFabric] = useState('');
  const [upgradeNewName, setUpgradeNewName] = useState('');
  const [upgradeBusy, setUpgradeBusy] = useState(false);
  const [upgradeResult, setUpgradeResult] = useState<ProfileUpgradeResult | null>(null);

  // Create modal state
  const [newName, setNewName] = useState('Star Client 26.2');
  const [mcVersions, setMcVersions] = useState<McVersionInfo[]>([]);
  const [includeSnapshots, setIncludeSnapshots] = useState(false);
  const [selectedMc, setSelectedMc] = useState('26.2');
  const [fabricLoaders, setFabricLoaders] = useState<FabricLoaderInfo[]>([]);
  const [selectedFabric, setSelectedFabric] = useState('');
  const [creating, setCreating] = useState(false);

  // Modrinth import modal state
  const [candidates, setCandidates] = useState<ModrinthCandidate[]>([]);
  const [scanningMr, setScanningMr] = useState(false);
  const [importingPath, setImportingPath] = useState<string | null>(null);

  useEffect(() => {
    if (!showCreateModal) return;
    launcherApi
      .getMinecraftVersions(includeSnapshots)
      .then((list) => {
        setMcVersions(list);
        if (list.length > 0 && !list.some((v) => v.id === selectedMc)) {
          const star = list.find((v) => v.starClientCompatible);
          setSelectedMc(star ? star.id : list[0].id);
        }
      })
      .catch((e) => onError(String(e)));
  }, [showCreateModal, includeSnapshots]);

  useEffect(() => {
    if (!showCreateModal || !selectedMc) return;
    launcherApi
      .getFabricLoaders(selectedMc)
      .then((list) => {
        setFabricLoaders(list);
        const stable = list.find((l) => l.stable) ?? list[0];
        setSelectedFabric(stable ? stable.version : '');
      })
      .catch(() => setFabricLoaders([]));
  }, [showCreateModal, selectedMc]);

  useEffect(() => {
    if (!showImportModal) return;
    setScanningMr(true);
    launcherApi
      .scanModrinthCandidates()
      .then(setCandidates)
      .catch((e) => onError(String(e)))
      .finally(() => setScanningMr(false));
  }, [showImportModal]);

  useEffect(() => {
    if (!editing) {
      setDlssStatus(null);
      setAotStatus(null);
      setAotError(null);
      setAutoTune(null);
      return;
    }
    setAotError(null);
    launcherApi
      .inspectProfileDlss(editing.id)
      .then(setDlssStatus)
      .catch(() => setDlssStatus(null));
    launcherApi
      .inspectProfileAotCache(editing.id)
      .then((res) => {
        setAotStatus(res);
        setAotError(null);
      })
      .catch((e) => {
        setAotStatus(null);
        setAotError(String(e));
      });
    launcherApi
      .getJvmAutoTune(editing.id)
      .then(setAutoTune)
      .catch(() => setAutoTune(null));
  }, [editing?.id, editing?.dlssInterposerArg, editing?.aotFastBoot, editing?.gcPreset]);

  useEffect(() => {
    if (!upgradingProfile) return;
    setUpgradeResult(null);
    launcherApi
      .getMinecraftVersions(false)
      .then((list) => {
        setUpgradeVersions(list);
        const preferred =
          list.find((v) => v.starClientCompatible && v.id !== upgradingProfile.mcVersion) ??
          list.find((v) => v.id !== upgradingProfile.mcVersion) ??
          list[0];
        if (preferred) {
          setUpgradeTargetMc(preferred.id);
          setUpgradeNewName(`${upgradingProfile.name} (MC ${preferred.id})`);
        }
      })
      .catch((e) => onError(String(e)));
  }, [upgradingProfile?.id]);

  useEffect(() => {
    if (!upgradingProfile || !upgradeTargetMc) return;
    launcherApi
      .getFabricLoaders(upgradeTargetMc)
      .then((list) => {
        setUpgradeLoaders(list);
        const stable = list.find((l) => l.stable) ?? list[0];
        setUpgradeTargetFabric(stable ? stable.version : '');
      })
      .catch(() => setUpgradeLoaders([]));
  }, [upgradingProfile?.id, upgradeTargetMc]);

  const handleCreate = async () => {
    if (!newName.trim() || !selectedMc || !selectedFabric) return;
    setCreating(true);
    try {
      await launcherApi.createProfile(newName.trim(), selectedMc, selectedFabric);
      await onProfilesChanged();
      onSetShowCreateModal(false);
    } catch (e) {
      onError(String(e));
    } finally {
      setCreating(false);
    }
  };

  const handleImportModrinth = async (c: ModrinthCandidate) => {
    setImportingPath(c.sourcePath);
    try {
      await launcherApi.importModrinthProfile(
        c.sourcePath,
        c.name,
        c.mcVersion,
        c.fabricVersion,
      );
      await onProfilesChanged();
      onSetShowImportModal(false);
    } catch (e) {
      onError(String(e));
    } finally {
      setImportingPath(null);
    }
  };

  const handleSaveProfile = async (updated: Profile) => {
    try {
      const saved = await launcherApi.updateProfile(updated);
      setEditing(saved);
      await onProfilesChanged();
      launcherApi
        .inspectProfileAotCache(saved.id)
        .then((res) => {
          setAotStatus(res);
          setAotError(null);
        })
        .catch((e) => {
          setAotStatus(null);
          setAotError(String(e));
        });
    } catch (e) {
      onError(String(e));
    }
  };

  const handleCopyDlss = async (sourcePath: string) => {
    if (!editing || !sourcePath.trim()) return;
    setDlssBusy(true);
    try {
      const status = await launcherApi.copyDlssFromFolder(editing.id, sourcePath.trim());
      setDlssStatus(status);
    } catch (e) {
      onError(String(e));
    } finally {
      setDlssBusy(false);
    }
  };

  const maxRam = systemInfo?.recommendedMaxRamMb ?? 12288;

  return (
    <div className="p-6 xl:p-8 space-y-6 w-full">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Profiles & Instances</h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Isolated Fabric instances with RAM, GC presets, Star Client jar sync & Vulkan DLSS tools.
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <button
            onClick={() => onSetShowImportModal(true)}
            className="px-3.5 py-2 rounded-xl text-xs font-semibold surface-subtle text-slate-200 hover:border-sky-400/40 transition flex items-center gap-2 cursor-pointer"
          >
            <Download className="w-3.5 h-3.5 text-sky-400" />
            Import Modrinth
          </button>
          <button
            onClick={() => onSetShowCreateModal(true)}
            className="px-4 py-2 rounded-xl text-xs font-semibold bg-sky-500 hover:bg-sky-400 text-slate-950 transition cursor-pointer"
          >
            + New Profile
          </button>
        </div>
      </div>

      {/* Profiles Grid */}
      {profiles.length === 0 ? (
        <div className="glass-card rounded-2xl p-10 text-center space-y-3">
          <Layers className="w-10 h-10 text-sky-400/60 mx-auto" />
          <div className="text-base font-semibold text-white">No Profiles Yet</div>
          <p className="text-sm text-slate-400">
            Click &ldquo;Import Modrinth&rdquo; to copy your existing Fabric 26.2 profile or create a fresh one.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-4 gap-4">
          {profiles.map((p) => {
            const isActive = p.id === activeProfileId;
            return (
              <div
                key={p.id}
                className={`glass-card glass-card-hover rounded-2xl p-5 flex flex-col justify-between gap-4 ${
                  isActive ? 'border-sky-400/45 ring-1 ring-sky-400/20' : ''
                }`}
              >
                <div className="space-y-2">
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <h3 className="font-display font-bold text-lg text-white truncate">
                          {p.name}
                        </h3>
                        {isActive && (
                          <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-sky-500/20 text-sky-300">
                            ACTIVE
                          </span>
                        )}
                      </div>
                      <div className="text-xs font-mono text-slate-400 mt-0.5">
                        MC {p.mcVersion} • Fabric {p.fabricVersion || 'Auto'}
                      </div>
                    </div>

                    {p.starClientCompatible && (
                      <span
                        className={`px-2 py-1 rounded-lg text-[11px] font-semibold border flex items-center gap-1 shrink-0 ${
                          p.starClientEdition === 'lite'
                            ? 'bg-emerald-500/15 text-emerald-300 border-emerald-400/25'
                            : 'bg-sky-500/15 text-sky-300 border-sky-400/25'
                        }`}
                      >
                        <Sparkles className="w-3 h-3" />
                        {p.starClientEdition === 'lite' ? 'Lite' : 'Full'}
                      </span>
                    )}
                  </div>

                  <div className="flex flex-wrap gap-2 pt-1 text-[11px] text-slate-300">
                    <span className="surface-subtle px-2 py-1 rounded-lg font-mono">
                      {(p.ramMb / 1024).toFixed(1)} GB • {p.gcPreset.toUpperCase()}
                    </span>
                    {p.dlssInterposerArg && (
                      <span className="surface-subtle px-2 py-1 rounded-lg text-sky-300">
                        DLSS Interposer
                      </span>
                    )}
                    {p.importedFrom && (
                      <span className="surface-subtle px-2 py-1 rounded-lg text-slate-400">
                        Imported
                      </span>
                    )}
                  </div>
                </div>

                <div className="flex flex-wrap items-center justify-between gap-2 pt-3 border-t border-slate-800/70">
                  <div className="flex items-center gap-1.5">
                    <button
                      onClick={() => setEditing(p)}
                      className="px-3 py-1.5 rounded-lg text-xs font-medium surface-subtle text-slate-200 hover:border-sky-400/40 hover:text-sky-300 transition flex items-center gap-1.5 cursor-pointer"
                    >
                      <Sliders className="w-3.5 h-3.5" />
                      Settings & DLSS
                    </button>
                    <button
                      onClick={() => setUpgradingProfile(p)}
                      className="px-2.5 py-1.5 rounded-lg text-xs font-medium surface-subtle text-emerald-300 hover:border-emerald-400/40 transition flex items-center gap-1 cursor-pointer"
                      title="Upgrade MC Version"
                    >
                      <ArrowUpCircle className="w-3.5 h-3.5" />
                      Upgrade MC
                    </button>
                    <button
                      onClick={() => launcherApi.openProfileFolder(p.id)}
                      className="p-1.5 rounded-lg surface-subtle text-slate-300 hover:text-sky-300 transition cursor-pointer"
                      title="Open Folder"
                    >
                      <FolderOpen className="w-3.5 h-3.5" />
                    </button>
                    <button
                      onClick={async () => {
                        try {
                          await launcherApi.duplicateProfile(p.id);
                          await onProfilesChanged();
                        } catch (e) {
                          onError(String(e));
                        }
                      }}
                      className="p-1.5 rounded-lg surface-subtle text-slate-300 hover:text-sky-300 transition cursor-pointer"
                      title="Duplicate Profile"
                    >
                      <Copy className="w-3.5 h-3.5" />
                    </button>
                    <button
                      onClick={async () => {
                        try {
                          await launcherApi.deleteProfile(p.id);
                          if (editing?.id === p.id) setEditing(null);
                          await onProfilesChanged();
                        } catch (e) {
                          onError(String(e));
                        }
                      }}
                      className="p-1.5 rounded-lg surface-subtle text-slate-400 hover:text-rose-400 transition cursor-pointer"
                      title="Delete Profile"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>

                  <button
                    onClick={() => onSelectAndPlay(p.id)}
                    className="px-4 py-1.5 rounded-lg bg-sky-500 hover:bg-sky-400 text-slate-950 font-semibold text-xs transition flex items-center gap-1.5 cursor-pointer"
                  >
                    <Play className="w-3.5 h-3.5 fill-current" />
                    Play
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Profile Settings & Vulkan/DLSS Drawer */}
      {editing && (
        <div className="fixed inset-0 z-50 bg-black/65 backdrop-blur-sm flex justify-end">
          <div className="w-full max-w-lg h-full bg-[#0B1120] border-l border-slate-800 p-6 overflow-y-auto space-y-5">
            <div className="flex items-center justify-between border-b border-slate-800 pb-4">
              <div>
                <h2 className="font-display text-lg font-bold text-white">{editing.name}</h2>
                <div className="text-xs font-mono text-slate-400">
                  MC {editing.mcVersion} • Fabric {editing.fabricVersion}
                </div>
              </div>
              <button
                onClick={() => setEditing(null)}
                className="p-2 rounded-lg surface-subtle text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {/* Name */}
            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-slate-300">Profile Name</label>
              <input
                value={editing.name}
                onChange={(e) => setEditing({ ...editing, name: e.target.value })}
                className="w-full px-3 py-2 rounded-xl surface-subtle text-sm text-white focus:outline-none focus:border-sky-400"
              />
            </div>

            {/* RAM Slider */}
            <div className="space-y-2">
              <div className="flex justify-between text-xs">
                <label className="font-semibold text-slate-300">Allocated Memory (RAM)</label>
                <span className="font-mono text-sky-300 font-semibold">
                  {editing.ramMb} MB ({(editing.ramMb / 1024).toFixed(1)} GB)
                </span>
              </div>
              <input
                type="range"
                min={1024}
                max={maxRam}
                step={512}
                value={Math.min(editing.ramMb, maxRam)}
                onChange={(e) => setEditing({ ...editing, ramMb: Number(e.target.value) })}
                className="w-full accent-sky-400 cursor-pointer"
              />
            </div>

            {/* GC Preset */}
            <div className="space-y-2">
              <div className="flex items-center justify-between gap-2">
                <label className="text-xs font-semibold text-slate-300">Garbage Collector Preset</label>
                <button
                  disabled={autoTuneBusy}
                  onClick={async () => {
                    if (!editing) return;
                    setAutoTuneBusy(true);
                    try {
                      const updated = await launcherApi.applyJvmAutoTune(editing.id);
                      setEditing(updated);
                      setAutoTune(await launcherApi.getJvmAutoTune(editing.id));
                      await onProfilesChanged();
                    } catch (e) {
                      onError(String(e));
                    } finally {
                      setAutoTuneBusy(false);
                    }
                  }}
                  className="px-2.5 py-1 rounded-lg bg-emerald-500/20 hover:bg-emerald-500/30 disabled:opacity-45 border border-emerald-400/40 text-[11px] font-bold text-emerald-200 flex items-center gap-1 cursor-pointer"
                >
                  <Cpu className="w-3 h-3" />
                  {autoTuneBusy ? 'Tuning...' : 'Auto-Tune for My PC'}
                </button>
              </div>
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                {(['auto', 'zgc', 'g1gc', 'custom'] as GcPreset[]).map((preset) => (
                  <button
                    key={preset}
                    onClick={() => setEditing({ ...editing, gcPreset: preset })}
                    className={`py-2 px-2.5 rounded-xl text-xs font-semibold border transition cursor-pointer ${
                      editing.gcPreset === preset
                        ? 'bg-sky-500/20 border-sky-400/50 text-sky-300'
                        : 'surface-subtle text-slate-300 hover:border-slate-600'
                    }`}
                  >
                    {preset === 'auto'
                      ? 'Auto'
                      : preset === 'zgc'
                      ? 'ZGC'
                      : preset === 'g1gc'
                      ? 'G1GC'
                      : 'Custom'}
                  </button>
                ))}
              </div>
              {autoTune && (
                <div className="rounded-xl bg-slate-900/80 border border-slate-800 p-3 space-y-1.5 text-[11px]">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-semibold text-emerald-300">
                      Recommended: {(autoTune.recommendedRamMb / 1024).toFixed(1)} GB • {autoTune.effectiveGcLabel}
                    </span>
                    <span className="font-mono text-slate-400">
                      {(autoTune.totalSystemRamMb / 1024).toFixed(0)} GB RAM • {autoTune.cpuCores}T • {autoTune.modCount} mods
                    </span>
                  </div>
                  <ul className="space-y-0.5 text-slate-400 list-disc list-inside">
                    {autoTune.reasons.map((r, idx) => (
                      <li key={idx}>{r}</li>
                    ))}
                  </ul>
                </div>
              )}
            </div>

            {/* Java Runtime */}
            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-slate-300">Java Runtime</label>
              <select
                value={editing.javaPath ?? ''}
                onChange={(e) =>
                  setEditing({
                    ...editing,
                    javaPath: e.target.value ? e.target.value : null,
                  })
                }
                className="w-full px-3 py-2 rounded-xl bg-[#080D18] border border-slate-800 text-xs text-slate-100 focus:outline-none focus:border-sky-400"
              >
                <option value="">Auto (Recommended JDK for MC {editing.mcVersion})</option>
                {javaRuntimes.map((rt) => (
                  <option key={rt.path} value={rt.path}>
                    JDK {rt.majorVersion} ({rt.version}) — {rt.vendor} {rt.managed ? '[Managed]' : ''}
                  </option>
                ))}
              </select>
            </div>

            {/* Custom JVM Args */}
            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-slate-300">Custom JVM Arguments</label>
              <input
                value={editing.customJvmArgs}
                onChange={(e) => setEditing({ ...editing, customJvmArgs: e.target.value })}
                placeholder="e.g. -XX:+UseStringDeduplication"
                className="w-full px-3 py-2 rounded-xl surface-subtle text-xs font-mono text-white focus:outline-none focus:border-sky-400"
              />
            </div>

            {/* Star Client Edition & Dev Sync */}
            {editing.starClientCompatible && (
              <div className="space-y-2.5">
                <div className="space-y-1.5">
                  <label className="text-xs font-semibold text-slate-300">Star Client Build Edition</label>
                  <div className="grid grid-cols-2 gap-2">
                    <button
                      onClick={() => setEditing({ ...editing, starClientEdition: 'full' })}
                      className={`py-2 px-3 rounded-xl text-xs font-semibold border transition cursor-pointer ${
                        (editing.starClientEdition ?? 'full') === 'full'
                          ? 'bg-sky-500/20 border-sky-400/50 text-sky-300'
                          : 'surface-subtle text-slate-300 hover:border-slate-600'
                      }`}
                    >
                      Star Client Full
                    </button>
                    <button
                      onClick={() => setEditing({ ...editing, starClientEdition: 'lite' })}
                      className={`py-2 px-3 rounded-xl text-xs font-semibold border transition cursor-pointer ${
                        editing.starClientEdition === 'lite'
                          ? 'bg-emerald-500/20 border-emerald-400/50 text-emerald-300'
                          : 'surface-subtle text-slate-300 hover:border-slate-600'
                      }`}
                    >
                      🛡 Star Client Lite
                    </button>
                  </div>
                </div>
                <label className="flex items-center justify-between p-3 rounded-xl surface-subtle cursor-pointer">
                  <div>
                    <div className="text-xs font-semibold text-white">Auto-Sync Dev StarClient Jar</div>
                    <div className="text-[11px] text-slate-400">
                      Copies latest build/libs/StarClient-{(editing.starClientEdition ?? 'full') === 'lite' ? 'Lite' : 'Full'}-*.jar into mods/ before launch
                    </div>
                  </div>
                  <input
                    type="checkbox"
                    checked={editing.autoSyncDevJar}
                    onChange={(e) => setEditing({ ...editing, autoSyncDevJar: e.target.checked })}
                    className="w-4 h-4 accent-sky-400"
                  />
                </label>
              </div>
            )}

            {/* Java 25 AOT Fast-Boot & Compact Object Headers */}
            <div className="p-4 rounded-2xl surface-subtle space-y-2.5 border border-emerald-500/20">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <div className="text-xs font-bold text-emerald-300 uppercase tracking-wider">
                    Java 25 Fast-Boot &amp; AOT Cache
                  </div>
                  <div className="text-[11px] text-slate-400 mt-0.5">
                    Java 25 Compact Object Headers &amp; Fast ZGC are always active. Experimental AOT Cache requires G1GC.
                  </div>
                </div>
                {(() => {
                  const effectiveEnabled = editing.aotFastBoot ?? false;
                  const state = aotStatus?.state;
                  let badgeText = 'Checking...';
                  let badgeClass = 'bg-slate-800 text-slate-400 border border-slate-700';

                  if (!effectiveEnabled) {
                    badgeText = 'Disabled';
                  } else if (editing.gcPreset !== 'g1gc' || state === 'zgc_incompatible') {
                    badgeText = 'G1GC Only';
                    badgeClass = 'bg-amber-500/20 text-amber-300 border border-amber-400/35';
                  } else if (state === 'active') {
                    badgeText = `Active (${((aotStatus?.sizeBytes ?? 0) / (1024 * 1024)).toFixed(1)} MB)`;
                    badgeClass = 'bg-emerald-500/20 text-emerald-300 border border-emerald-400/35';
                  } else if (state === 'stale') {
                    badgeText = 'Mods Changed (Re-Trains)';
                    badgeClass = 'bg-amber-500/20 text-amber-300 border border-amber-400/35';
                  } else if (state === 'training') {
                    badgeText = 'Trains Next Launch';
                    badgeClass = 'bg-amber-500/20 text-amber-300 border border-amber-400/35';
                  } else if (state === 'disabled') {
                    badgeText = 'Save to Enable';
                    badgeClass = 'bg-amber-500/20 text-amber-300 border border-amber-400/35';
                  } else if (aotError) {
                    badgeText = 'Restart Launcher';
                    badgeClass = 'bg-amber-500/20 text-amber-300 border border-amber-400/35';
                  }

                  return (
                    <span
                      title={aotError ?? undefined}
                      className={`px-2 py-0.5 rounded-lg text-[10px] font-bold uppercase ${badgeClass}`}
                    >
                      {badgeText}
                    </span>
                  );
                })()}
              </div>

              <div className="flex items-center justify-between gap-3 pt-1">
                <label className="flex items-center gap-2 text-xs font-semibold text-white cursor-pointer">
                  <input
                    type="checkbox"
                    checked={editing.aotFastBoot ?? false}
                    onChange={(e) =>
                      setEditing({ ...editing, aotFastBoot: e.target.checked })
                    }
                    className="w-4 h-4 accent-emerald-400"
                  />
                  Enable Java 25 AOT Cache (Experimental — G1GC only)
                </label>

                <button
                  disabled={aotBusy || !aotStatus?.exists}
                  onClick={async () => {
                    if (!editing) return;
                    setAotBusy(true);
                    try {
                      await launcherApi.clearProfileAotCache(editing.id);
                      setAotStatus(await launcherApi.inspectProfileAotCache(editing.id));
                    } catch (e) {
                      onError(String(e));
                    } finally {
                      setAotBusy(false);
                    }
                  }}
                  className="px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 disabled:opacity-40 text-[11px] font-semibold text-slate-200 cursor-pointer"
                >
                  Rebuild Cache
                </button>
              </div>
            </div>

            {/* Vulkan / DLSS Setup Helper */}
            <div className="p-4 rounded-2xl surface-subtle space-y-3 border border-sky-500/20">
              <div className="flex items-center justify-between">
                <div>
                  <div className="text-xs font-bold text-sky-300 uppercase tracking-wider">
                    Vulkan / DLSS Setup Helper
                  </div>
                  <div className="text-[11px] text-slate-400 mt-0.5">
                    Manage NVIDIA Streamline DLLs & Frame Gen JVM argument safely
                  </div>
                </div>
                <button
                  onClick={() => launcherApi.openDlssFolder(editing.id)}
                  className="px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs text-slate-200 flex items-center gap-1 cursor-pointer"
                >
                  <FolderOpen className="w-3.5 h-3.5 text-sky-400" />
                  DLSS Folder
                </button>
              </div>

              {dlssStatus && (
                <div className="grid grid-cols-2 gap-1.5 text-[11px] font-mono">
                  {[
                    ['sl.interposer.dll', dlssStatus.hasInterposer],
                    ['sl.dlss.dll', dlssStatus.hasDlssSr],
                    ['sl.dlss_g.dll (FG)', dlssStatus.hasDlssFg],
                    ['sl.pcl.dll / reflex', dlssStatus.hasPcl && dlssStatus.hasReflex],
                  ].map(([label, ok]) => (
                    <div
                      key={String(label)}
                      className="flex items-center gap-1.5 px-2 py-1 rounded bg-slate-900/80"
                    >
                      {ok ? (
                        <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400 shrink-0" />
                      ) : (
                        <XCircle className="w-3.5 h-3.5 text-slate-500 shrink-0" />
                      )}
                      <span className={ok ? 'text-slate-200' : 'text-slate-500'}>{label}</span>
                    </div>
                  ))}
                </div>
              )}

              <label className="flex items-center justify-between pt-1 cursor-pointer">
                <div>
                  <div className="text-xs font-semibold text-white">
                    Enable Streamline Interposer JVM Arg
                  </div>
                  <div className="text-[11px] font-mono text-slate-400">
                    -Dorg.lwjgl.vulkan.libname=config\starclient\dlss\sl.interposer.dll
                  </div>
                </div>
                <input
                  type="checkbox"
                  checked={editing.dlssInterposerArg}
                  onChange={(e) =>
                    setEditing({ ...editing, dlssInterposerArg: e.target.checked })
                  }
                  className="w-4 h-4 accent-sky-400"
                />
              </label>

              {dlssStatus && dlssStatus.availableDonorSources.length > 0 && (
                <div className="space-y-1.5 pt-2 border-t border-slate-800/80">
                  <div className="text-[11px] font-semibold text-slate-300">
                    One-Click Copy DLLs From Existing Profile:
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {dlssStatus.availableDonorSources.map((src) => (
                      <button
                        key={src.path}
                        disabled={dlssBusy}
                        onClick={() => handleCopyDlss(src.path)}
                        className="px-2.5 py-1 rounded-lg bg-sky-500/15 hover:bg-sky-500/25 border border-sky-400/30 text-[11px] text-sky-300 cursor-pointer"
                      >
                        {src.label} ({src.fileCount} files)
                      </button>
                    ))}
                  </div>
                </div>
              )}

              <div className="flex gap-2 pt-1">
                <input
                  value={customDllFolder}
                  onChange={(e) => setCustomDllFolder(e.target.value)}
                  placeholder="Or paste Streamline DLL folder path..."
                  className="flex-1 px-2.5 py-1.5 rounded-lg bg-slate-900 border border-slate-800 text-xs text-white"
                />
                <button
                  disabled={dlssBusy || !customDllFolder.trim()}
                  onClick={() => handleCopyDlss(customDllFolder)}
                  className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 disabled:opacity-40 text-xs text-slate-100 cursor-pointer"
                >
                  Copy DLLs
                </button>
              </div>
            </div>

            <div className="flex justify-end gap-2.5 pt-2">
              <button
                onClick={() => setEditing(null)}
                className="px-4 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-300 cursor-pointer"
              >
                Close
              </button>
              <button
                onClick={() => handleSaveProfile(editing)}
                className="px-5 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 text-xs font-bold cursor-pointer"
              >
                Save Changes
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Create Profile Modal */}
      {showCreateModal && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="glass-card rounded-2xl w-full max-w-md p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-lg font-bold text-white">Create New Profile</h2>
              <button
                onClick={() => onSetShowCreateModal(false)}
                className="text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-slate-300">Profile Name</label>
              <input
                value={newName}
                onChange={(e) => setNewName(e.target.value)}
                className="w-full px-3 py-2 rounded-xl surface-subtle text-sm text-white focus:outline-none focus:border-sky-400"
              />
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between">
                <label className="text-xs font-semibold text-slate-300">Minecraft Version</label>
                <label className="flex items-center gap-1.5 text-[11px] text-slate-400 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={includeSnapshots}
                    onChange={(e) => setIncludeSnapshots(e.target.checked)}
                    className="accent-sky-400"
                  />
                  Show Snapshots
                </label>
              </div>
              <select
                value={selectedMc}
                onChange={(e) => setSelectedMc(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-[#080D18] border border-slate-800 text-sm text-white"
              >
                {mcVersions.map((v) => (
                  <option key={v.id} value={v.id}>
                    {v.id} {v.starClientCompatible ? '★ Star Client Ready' : `(${v.versionType})`}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-slate-300">Fabric Loader Version</label>
              <select
                value={selectedFabric}
                onChange={(e) => setSelectedFabric(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-[#080D18] border border-slate-800 text-sm text-white"
              >
                {fabricLoaders.map((l) => (
                  <option key={l.version} value={l.version}>
                    {l.version} {l.stable ? '(Stable)' : '(Beta)'}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                onClick={() => onSetShowCreateModal(false)}
                className="px-4 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-300 cursor-pointer"
              >
                Cancel
              </button>
              <button
                disabled={creating || !newName.trim() || !selectedMc || !selectedFabric}
                onClick={handleCreate}
                className="px-5 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-45 text-slate-950 text-xs font-bold cursor-pointer"
              >
                {creating ? 'Creating...' : 'Create Profile'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Upgrade MC Version Wizard Modal */}
      {upgradingProfile && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="glass-card rounded-2xl w-full max-w-lg p-6 space-y-4">
            <div className="flex items-center justify-between">
              <div>
                <h2 className="font-display text-lg font-bold text-white flex items-center gap-2">
                  <ArrowUpCircle className="w-5 h-5 text-emerald-400" />
                  Upgrade MC Version Wizard
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Clones &ldquo;{upgradingProfile.name}&rdquo; (MC {upgradingProfile.mcVersion}), updates compatible Modrinth mods, and disables incompatible JARs.
                </p>
              </div>
              <button
                onClick={() => setUpgradingProfile(null)}
                className="text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {!upgradeResult ? (
              <>
                <div className="space-y-1.5">
                  <label className="text-xs font-semibold text-slate-300">New Profile Name</label>
                  <input
                    value={upgradeNewName}
                    onChange={(e) => setUpgradeNewName(e.target.value)}
                    className="w-full px-3 py-2 rounded-xl surface-subtle text-sm text-white focus:outline-none focus:border-emerald-400"
                  />
                </div>
                <div className="grid grid-cols-2 gap-3">
                  <div className="space-y-1.5">
                    <label className="text-xs font-semibold text-slate-300">Target Minecraft Version</label>
                    <select
                      value={upgradeTargetMc}
                      onChange={(e) => {
                        setUpgradeTargetMc(e.target.value);
                        setUpgradeNewName(`${upgradingProfile.name} (MC ${e.target.value})`);
                      }}
                      className="w-full px-3 py-2 rounded-xl bg-[#080D18] border border-slate-800 text-xs text-white"
                    >
                      {upgradeVersions.map((v) => (
                        <option key={v.id} value={v.id}>
                          {v.id} {v.starClientCompatible ? '★ Star Client' : ''}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="space-y-1.5">
                    <label className="text-xs font-semibold text-slate-300">Fabric Loader</label>
                    <select
                      value={upgradeTargetFabric}
                      onChange={(e) => setUpgradeTargetFabric(e.target.value)}
                      className="w-full px-3 py-2 rounded-xl bg-[#080D18] border border-slate-800 text-xs text-white"
                    >
                      {upgradeLoaders.map((l) => (
                        <option key={l.version} value={l.version}>
                          {l.version} {l.stable ? '(Stable)' : ''}
                        </option>
                      ))}
                    </select>
                  </div>
                </div>
                <div className="flex justify-end gap-2 pt-2">
                  <button
                    onClick={() => setUpgradingProfile(null)}
                    className="px-4 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-300 cursor-pointer"
                  >
                    Cancel
                  </button>
                  <button
                    disabled={upgradeBusy || !upgradeTargetMc || !upgradeTargetFabric}
                    onClick={async () => {
                      setUpgradeBusy(true);
                      try {
                        const res = await launcherApi.upgradeProfileMcVersion(
                          upgradingProfile.id,
                          upgradeTargetMc,
                          upgradeTargetFabric,
                          upgradeNewName,
                        );
                        setUpgradeResult(res);
                        await onProfilesChanged();
                      } catch (e) {
                        onError(String(e));
                      } finally {
                        setUpgradeBusy(false);
                      }
                    }}
                    className="px-5 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 disabled:opacity-45 text-slate-950 text-xs font-bold cursor-pointer"
                  >
                    {upgradeBusy ? 'Cloning & Upgrading...' : 'Clone & Upgrade'}
                  </button>
                </div>
              </>
            ) : (
              <div className="space-y-3 text-xs">
                <div className="rounded-xl bg-emerald-500/15 border border-emerald-400/40 p-3 text-emerald-200 font-semibold">
                  Created &ldquo;{upgradeResult.newProfile.name}&rdquo; for MC {upgradeResult.newProfile.mcVersion}!
                </div>
                <div className="grid grid-cols-3 gap-2 text-center">
                  <div className="surface-subtle rounded-xl p-2.5">
                    <div className="text-base font-bold text-sky-300">{upgradeResult.updatedMods.length}</div>
                    <div className="text-[10px] text-slate-400">Updated</div>
                  </div>
                  <div className="surface-subtle rounded-xl p-2.5">
                    <div className="text-base font-bold text-emerald-300">{upgradeResult.keptCompatible.length}</div>
                    <div className="text-[10px] text-slate-400">Kept</div>
                  </div>
                  <div className="surface-subtle rounded-xl p-2.5">
                    <div className="text-base font-bold text-amber-300">{upgradeResult.disabledIncompatible.length}</div>
                    <div className="text-[10px] text-slate-400">Disabled</div>
                  </div>
                </div>
                {upgradeResult.disabledIncompatible.length > 0 && (
                  <div className="rounded-xl bg-amber-500/10 border border-amber-400/30 p-3 space-y-1 max-h-36 overflow-y-auto">
                    <div className="font-semibold text-amber-200">Auto-disabled incompatible JARs:</div>
                    {upgradeResult.disabledIncompatible.map((f) => (
                      <div key={f} className="font-mono text-[11px] text-slate-300">{f}</div>
                    ))}
                  </div>
                )}
                <div className="flex justify-end gap-2 pt-1">
                  <button
                    onClick={() => setUpgradingProfile(null)}
                    className="px-4 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-200 cursor-pointer"
                  >
                    Close
                  </button>
                  <button
                    onClick={() => {
                      const id = upgradeResult.newProfile.id;
                      setUpgradingProfile(null);
                      onSelectAndPlay(id);
                    }}
                    className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 text-xs font-bold cursor-pointer"
                  >
                    Play Upgraded Profile
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Modrinth Importer Modal */}
      {showImportModal && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="glass-card rounded-2xl w-full max-w-xl p-6 space-y-4">
            <div className="flex items-center justify-between">
              <div>
                <h2 className="font-display text-lg font-bold text-white">
                  Import from Modrinth App
                </h2>
                <p className="text-xs text-slate-400">
                  Safely copies mods, configs, worlds, resource packs & shaders into an isolated Star Client profile.
                </p>
              </div>
              <button
                onClick={() => onSetShowImportModal(false)}
                className="text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="max-h-80 overflow-y-auto space-y-2.5 pr-1">
              {scanningMr ? (
                <div className="py-8 text-center text-sm text-slate-400">
                  Scanning Modrinth profiles...
                </div>
              ) : candidates.length === 0 ? (
                <div className="py-8 text-center text-sm text-slate-400">
                  No Modrinth App profiles detected in AppData.
                </div>
              ) : (
                candidates.map((c) => (
                  <div
                    key={c.sourcePath}
                    className="surface-subtle rounded-xl p-4 flex items-center justify-between gap-4"
                  >
                    <div className="min-w-0">
                      <div className="font-semibold text-sm text-white truncate">{c.name}</div>
                      <div className="text-xs font-mono text-sky-300 mt-0.5">
                        MC {c.mcVersion} {c.fabricVersion ? `• Fabric ${c.fabricVersion}` : ''}
                      </div>
                      <div className="text-[11px] text-slate-400 mt-1">
                        {c.modCount} mods • {c.worldCount} worlds • {c.resourcepackCount} packs •{' '}
                        {c.shaderCount} shaders
                      </div>
                    </div>
                    <button
                      disabled={importingPath !== null}
                      onClick={() => handleImportModrinth(c)}
                      className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-45 text-slate-950 font-semibold text-xs shrink-0 cursor-pointer"
                    >
                      {importingPath === c.sourcePath ? 'Copying...' : 'Import'}
                    </button>
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
