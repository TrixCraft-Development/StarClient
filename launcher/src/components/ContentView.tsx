import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  Archive,
  ArrowUpCircle,
  CheckCircle2,
  Compass,
  Download,
  ExternalLink,
  FolderOpen,
  Layers,
  Package,
  Palette,
  Plus,
  Power,
  RefreshCw,
  Search,
  ShieldAlert,
  Sparkles,
  Swords,
  Trash2,
  X,
  Zap,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  CurseForgeSearchHit,
  InstalledContentItem,
  ModBundleStatus,
  ModCompatibilityReport,
  ModrinthSearchHit,
  ModUpdateEntry,
  Profile,
  RestrictedModInfo,
} from '../types/launcher';

interface ContentViewProps {
  activeProfile: Profile | null;
  isProfileRunning: boolean;
  onProfileImported?: () => Promise<void>;
  onError: (msg: string) => void;
}

type ContentKind = 'mods' | 'resourcepacks' | 'shaderpacks';

const COMPANION_PRESETS: { id: string; title: string; desc: string }[] = [
  { id: 'P7dR8mSH', title: 'Fabric API', desc: 'Essential core library for Fabric mods' },
  { id: 'AANobbMI', title: 'Sodium', desc: 'Modern high-FPS rendering engine' },
  { id: 'gvQqBUqZ', title: 'Lithium', desc: 'Tick & physics optimization mod' },
  { id: 'uCdwSXHc', title: 'Distant Horizons', desc: 'Ultra-far LOD terrain rendering' },
];

export function ContentView({
  activeProfile,
  isProfileRunning,
  onProfileImported,
  onError,
}: ContentViewProps) {
  const [kind, setKind] = useState<ContentKind>('mods');
  const [installed, setInstalled] = useState<InstalledContentItem[]>([]);
  const [loadingInstalled, setLoadingInstalled] = useState(false);

  const [query, setQuery] = useState('');
  const [hits, setHits] = useState<ModrinthSearchHit[]>([]);
  const [searching, setSearching] = useState(false);
  const [installingId, setInstallingId] = useState<string | null>(null);
  const [installingPerfPack, setInstallingPerfPack] = useState(false);
  const [localImportPath, setLocalImportPath] = useState('');
  const [statusMsg, setStatusMsg] = useState('');

  const [modUpdates, setModUpdates] = useState<ModUpdateEntry[] | null>(null);
  const [checkingModUpdates, setCheckingModUpdates] = useState(false);
  const [applyingModUpdates, setApplyingModUpdates] = useState(false);

  const [compatReport, setCompatReport] = useState<ModCompatibilityReport | null>(null);
  const [checkingCompat, setCheckingCompat] = useState(false);

  const [mrpackPath, setMrpackPath] = useState('');
  const [mrpackBusy, setMrpackBusy] = useState(false);

  // Managed Mod Bundles state
  const [bundles, setBundles] = useState<ModBundleStatus[]>([]);
  const [togglingBundleId, setTogglingBundleId] = useState<string | null>(null);
  const [showCreateBundleModal, setShowCreateBundleModal] = useState(false);
  const [newBundleName, setNewBundleName] = useState('');
  const [newBundleDesc, setNewBundleDesc] = useState('');
  const [newBundleCategory, setNewBundleCategory] = useState('Custom');
  const [newBundleFiles, setNewBundleFiles] = useState<string[]>([]);
  const [bundleImportJson, setBundleImportJson] = useState('');
  const [showImportBundleBox, setShowImportBundleBox] = useState(false);

  // CurseForge Browser & Modpack Import state
  const [source, setSource] = useState<'modrinth' | 'curseforge'>('modrinth');
  const [cfHits, setCfHits] = useState<CurseForgeSearchHit[]>([]);
  const [cfInstallingId, setCfInstallingId] = useState<number | null>(null);
  const [restrictedItems, setRestrictedItems] = useState<RestrictedModInfo[]>([]);
  const [cfZipPath, setCfZipPath] = useState('');

  const refreshBundles = useCallback(async () => {
    if (!activeProfile) {
      setBundles([]);
      return;
    }
    try {
      setBundles(await launcherApi.listModBundles(activeProfile.id));
    } catch {
      setBundles([]);
    }
  }, [activeProfile]);

  const refreshInstalled = useCallback(async () => {
    if (!activeProfile) return;
    setLoadingInstalled(true);
    try {
      setInstalled(await launcherApi.listInstalledContent(activeProfile.id, kind));
    } catch (e) {
      onError(String(e));
    } finally {
      setLoadingInstalled(false);
    }
  }, [activeProfile, kind, onError]);

  const runSearch = useCallback(
    async (q: string) => {
      if (!activeProfile) return;
      setSearching(true);
      try {
        if (source === 'modrinth') {
          setHits(await launcherApi.searchModrinth(q, kind, activeProfile.mcVersion));
        } else {
          setCfHits(await launcherApi.searchCurseForge(q, kind, activeProfile.mcVersion));
        }
      } catch (e) {
        onError(String(e));
      } finally {
        setSearching(false);
      }
    },
    [activeProfile, kind, source, onError],
  );

  useEffect(() => {
    refreshInstalled();
    runSearch(query);
    setModUpdates(null);
    if (activeProfile && kind === 'mods') {
      refreshBundles();
      launcherApi
        .inspectModCompatibility(activeProfile.id)
        .then(setCompatReport)
        .catch(() => {});
    } else {
      setCompatReport(null);
    }
  }, [activeProfile?.id, kind, source]);

  if (!activeProfile) {
    return (
      <div className="p-8 text-center text-sm text-slate-400">
        Create or select a profile first to manage mods, resource packs, and shaders.
      </div>
    );
  }

  const refreshCompat = async () => {
    if (!activeProfile || kind !== 'mods') return;
    setCheckingCompat(true);
    try {
      setCompatReport(await launcherApi.inspectModCompatibility(activeProfile.id));
    } catch (e) {
      onError(String(e));
    } finally {
      setCheckingCompat(false);
    }
  };

  const handleInstall = async (projectId: string, title?: string) => {
    setInstallingId(projectId);
    setStatusMsg('');
    try {
      const res = await launcherApi.installModrinthProjectWithDeps(
        activeProfile.id,
        projectId,
        kind,
        activeProfile.mcVersion,
      );
      const depNote =
        res.installedDependencies.length > 0
          ? ` + ${res.installedDependencies.length} dep(s): ${res.installedDependencies.join(', ')}`
          : '';
      setStatusMsg(`Installed ${title ?? projectId} (${res.primaryFile})${depNote}`);
      await refreshInstalled();
      await refreshCompat();
    } catch (e) {
      onError(String(e));
    } finally {
      setInstallingId(null);
    }
  };

  const handleInstallPerfPack = async () => {
    setInstallingPerfPack(true);
    setStatusMsg('');
    try {
      const res = await launcherApi.installPerformancePack(activeProfile.id);
      const parts: string[] = [];
      if (res.installed.length > 0) parts.push(`Installed: ${res.installed.join(', ')}`);
      if (res.alreadyPresent.length > 0)
        parts.push(`Already installed: ${res.alreadyPresent.join(', ')}`);
      if (res.unavailable.length > 0)
        parts.push(`Skipped (no MC ${activeProfile.mcVersion} build): ${res.unavailable.join(', ')}`);
      if (res.failed.length > 0) parts.push(`Failed: ${res.failed.join('; ')}`);
      setStatusMsg(parts.join(' • ') || 'Performance Pack check complete.');
      await refreshInstalled();
      await refreshCompat();
    } catch (e) {
      onError(String(e));
    } finally {
      setInstallingPerfPack(false);
    }
  };

  const handleCheckModUpdates = async () => {
    setCheckingModUpdates(true);
    setStatusMsg('');
    try {
      const updates = await launcherApi.checkModUpdates(
        activeProfile.id,
        activeProfile.mcVersion,
      );
      setModUpdates(updates);
      if (updates.length === 0) {
        setStatusMsg(`All Modrinth mods for MC ${activeProfile.mcVersion} are up to date.`);
      }
    } catch (e) {
      onError(String(e));
    } finally {
      setCheckingModUpdates(false);
    }
  };

  const handleApplyModUpdates = async () => {
    if (!modUpdates || modUpdates.length === 0) return;
    setApplyingModUpdates(true);
    try {
      const res = await launcherApi.applyModUpdates(activeProfile.id, modUpdates);
      setStatusMsg(
        `Updated ${res.updated.length} mod(s)${res.failed.length > 0 ? ` (${res.failed.length} failed)` : ''}.`,
      );
      setModUpdates([]);
      await refreshInstalled();
      await refreshCompat();
    } catch (e) {
      onError(String(e));
    } finally {
      setApplyingModUpdates(false);
    }
  };

  return (
    <div className="p-6 xl:p-8 space-y-6 w-full">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">
            Mods, Packs & Shaders
          </h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Managing <span className="text-sky-300 font-semibold">{activeProfile.name}</span> (MC{' '}
            {activeProfile.mcVersion} • Fabric)
          </p>
        </div>

        <button
          onClick={() => launcherApi.openProfileFolder(activeProfile.id)}
          className="px-3.5 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-200 hover:border-sky-400/40 flex items-center gap-2 cursor-pointer"
        >
          <FolderOpen className="w-3.5 h-3.5 text-sky-400" />
          Open Profile Folder
        </button>
      </div>

      {isProfileRunning && (
        <div className="px-4 py-3 rounded-xl bg-amber-500/15 border border-amber-400/40 text-amber-200 text-xs flex items-center gap-2.5">
          <AlertTriangle className="w-4 h-4 text-amber-300 shrink-0" />
          <span>
            Stop all running instances of <strong>{activeProfile.name}</strong> before toggling, adding, installing, or removing mods and packs.
          </span>
        </div>
      )}

      {/* Category Switcher */}
      <div className="flex items-center gap-2">
        {(
          [
            ['mods', 'Mods (.jar)', Package],
            ['resourcepacks', 'Resource Packs', Palette],
            ['shaderpacks', 'Shaders', Sparkles],
          ] as const
        ).map(([k, label, Icon]) => (
          <button
            key={k}
            onClick={() => setKind(k)}
            className={`px-4 py-2 rounded-xl text-xs font-semibold flex items-center gap-2 border transition cursor-pointer ${
              kind === k
                ? 'bg-sky-500/20 border-sky-400/45 text-sky-300'
                : 'surface-subtle text-slate-300 hover:text-white'
            }`}
          >
            <Icon className="w-3.5 h-3.5" />
            {label}
          </button>
        ))}
      </div>

      {statusMsg && (
        <div className="px-4 py-2.5 rounded-xl bg-emerald-500/15 border border-emerald-500/30 text-xs text-emerald-300">
          {statusMsg}
        </div>
      )}

      {/* Companion Presets & Ecosystem Tools (Mods only) */}
      {kind === 'mods' && (
        <div className="glass-card rounded-2xl p-4 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="text-xs font-bold uppercase tracking-wider text-sky-300 flex items-center gap-1.5">
              <Layers className="w-3.5 h-3.5" />
              Managed Mod Bundles &amp; Ecosystem Tools
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                onClick={() => {
                  setNewBundleFiles([]);
                  setNewBundleName('');
                  setNewBundleDesc('');
                  setShowCreateBundleModal(true);
                }}
                className="px-3 py-1.5 rounded-xl bg-sky-500/20 hover:bg-sky-500/30 border border-sky-400/40 text-xs font-semibold text-sky-200 flex items-center gap-1.5 cursor-pointer"
              >
                <Plus className="w-3.5 h-3.5" />
                New Custom Bundle
              </button>
              <button
                onClick={() => setShowImportBundleBox((v) => !v)}
                className="px-3 py-1.5 rounded-xl surface-subtle hover:border-sky-400/40 text-xs font-semibold text-slate-200 cursor-pointer"
              >
                Import Bundle JSON
              </button>
              <button
                disabled={isProfileRunning || installingPerfPack || installingId !== null}
                onClick={handleInstallPerfPack}
                className="px-3 py-1.5 rounded-xl bg-emerald-500/20 hover:bg-emerald-500/30 disabled:opacity-40 border border-emerald-400/40 text-xs font-semibold text-emerald-200 flex items-center gap-1.5 cursor-pointer"
              >
                <Zap className="w-3.5 h-3.5" />
                {installingPerfPack ? 'Installing Pack...' : 'Quick Perf Pack'}
              </button>
              <button
                disabled={checkingModUpdates || applyingModUpdates}
                onClick={handleCheckModUpdates}
                className="px-3 py-1.5 rounded-xl surface-subtle hover:border-sky-400/40 disabled:opacity-40 text-xs font-semibold text-slate-200 flex items-center gap-1.5 cursor-pointer"
              >
                <RefreshCw className={`w-3.5 h-3.5 text-sky-400 ${checkingModUpdates ? 'animate-spin' : ''}`} />
                {checkingModUpdates ? 'Checking...' : 'Check Mod Updates'}
              </button>
              {modUpdates && modUpdates.length > 0 && (
                <button
                  disabled={isProfileRunning || applyingModUpdates}
                  onClick={handleApplyModUpdates}
                  className="px-3 py-1.5 rounded-xl bg-amber-400 hover:bg-amber-300 disabled:opacity-40 text-slate-950 text-xs font-bold flex items-center gap-1.5 cursor-pointer"
                >
                  <ArrowUpCircle className="w-3.5 h-3.5" />
                  {applyingModUpdates ? 'Updating...' : `Update All (${modUpdates.length})`}
                </button>
              )}
              <button
                disabled={checkingCompat}
                onClick={refreshCompat}
                className="px-3 py-1.5 rounded-xl surface-subtle hover:border-sky-400/40 disabled:opacity-40 text-xs font-semibold text-slate-200 flex items-center gap-1.5 cursor-pointer"
              >
                <ShieldAlert className="w-3.5 h-3.5 text-amber-300" />
                {checkingCompat ? 'Scanning...' : 'Check Compat'}
              </button>
            </div>
          </div>

          {showImportBundleBox && (
            <div className="surface-subtle rounded-xl p-3 space-y-2">
              <textarea
                value={bundleImportJson}
                onChange={(e) => setBundleImportJson(e.target.value)}
                rows={3}
                placeholder="Paste exported Star Client bundle JSON here..."
                className="w-full px-3 py-2 rounded-lg bg-slate-950/70 border border-slate-800 text-xs font-mono text-white focus:outline-none focus:border-sky-400"
              />
              <div className="flex justify-end gap-2">
                <button
                  onClick={() => setShowImportBundleBox(false)}
                  className="px-3 py-1 rounded-lg surface-subtle text-xs text-slate-300 cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  disabled={!bundleImportJson.trim()}
                  onClick={async () => {
                    try {
                      const imported = await launcherApi.importBundleJson(bundleImportJson);
                      setBundleImportJson('');
                      setShowImportBundleBox(false);
                      setStatusMsg(`Imported custom bundle "${imported.name}"`);
                      await refreshBundles();
                    } catch (e) {
                      onError(String(e));
                    }
                  }}
                  className="px-3 py-1 rounded-lg bg-sky-500 hover:bg-sky-400 disabled:opacity-40 text-slate-950 text-xs font-bold cursor-pointer"
                >
                  Import
                </button>
              </div>
            </div>
          )}

          {/* Managed Built-In & Custom Bundles Grid */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-2.5">
            {bundles.map((bs) => {
              const IconComp =
                bs.bundle.icon === 'zap'
                  ? Zap
                  : bs.bundle.icon === 'sparkles'
                  ? Sparkles
                  : bs.bundle.icon === 'swords'
                  ? Swords
                  : bs.bundle.icon === 'compass'
                  ? Compass
                  : Layers;
              return (
                <div
                  key={bs.bundle.id}
                  className={`rounded-xl p-3 border flex flex-col justify-between gap-2.5 transition ${
                    bs.enabled
                      ? 'bg-sky-500/10 border-sky-400/40'
                      : 'surface-subtle border-slate-800/80'
                  }`}
                >
                  <div className="space-y-1">
                    <div className="flex items-start justify-between gap-2">
                      <div className="flex items-center gap-1.5 min-w-0">
                        <IconComp className="w-3.5 h-3.5 text-sky-400 shrink-0" />
                        <span className="text-xs font-bold text-white truncate">
                          {bs.bundle.name}
                        </span>
                      </div>
                      <button
                        disabled={isProfileRunning || togglingBundleId !== null}
                        onClick={async () => {
                          setTogglingBundleId(bs.bundle.id);
                          setStatusMsg('');
                          try {
                            const res = await launcherApi.toggleModBundle(
                              activeProfile.id,
                              bs.bundle.id,
                              !bs.enabled,
                            );
                            const parts: string[] = [];
                            if (res.installed.length > 0)
                              parts.push(`Installed ${res.installed.length}`);
                            if (res.reenabled.length > 0)
                              parts.push(`Re-enabled ${res.reenabled.length}`);
                            if (res.disabled.length > 0)
                              parts.push(`Disabled ${res.disabled.length}`);
                            if (res.unavailable.length > 0)
                              parts.push(`Unavailable: ${res.unavailable.join(', ')}`);
                            setStatusMsg(
                              `Bundle "${bs.bundle.name}" ${res.enabled ? 'ON' : 'OFF'}${
                                parts.length ? ` — ${parts.join(' • ')}` : ''
                              }`,
                            );
                            await refreshBundles();
                            await refreshInstalled();
                            await refreshCompat();
                          } catch (e) {
                            onError(String(e));
                          } finally {
                            setTogglingBundleId(null);
                          }
                        }}
                        className={`px-2 py-0.5 rounded-full text-[10px] font-bold border shrink-0 cursor-pointer disabled:opacity-40 ${
                          bs.enabled
                            ? 'bg-emerald-500/25 border-emerald-400/50 text-emerald-200'
                            : 'bg-slate-800 border-slate-700 text-slate-400 hover:text-white'
                        }`}
                      >
                        {togglingBundleId === bs.bundle.id ? '...' : bs.enabled ? 'ON' : 'OFF'}
                      </button>
                    </div>
                    <div className="text-[11px] text-slate-400 line-clamp-2">
                      {bs.bundle.description}
                    </div>
                  </div>
                  <div className="flex items-center justify-between text-[10px] pt-1 border-t border-slate-800/60">
                    <span className="font-mono text-slate-400">
                      {bs.bundle.category} • {bs.installedCount}/{bs.totalCount} active
                    </span>
                    <div className="flex items-center gap-1">
                      <button
                        onClick={async () => {
                          try {
                            const json = await launcherApi.exportBundleJson(bs.bundle.id);
                            await navigator.clipboard.writeText(json);
                            setStatusMsg(`Copied "${bs.bundle.name}" bundle JSON to clipboard.`);
                          } catch (e) {
                            onError(String(e));
                          }
                        }}
                        className="px-1.5 py-0.5 rounded bg-slate-800/80 hover:bg-slate-700 text-slate-300 cursor-pointer"
                        title="Copy Bundle JSON"
                      >
                        Export
                      </button>
                      {!bs.bundle.builtin && (
                        <button
                          onClick={async () => {
                            try {
                              await launcherApi.deleteCustomBundle(bs.bundle.id);
                              await refreshBundles();
                            } catch (e) {
                              onError(String(e));
                            }
                          }}
                          className="p-0.5 text-slate-400 hover:text-rose-400 cursor-pointer"
                          title="Delete Custom Bundle"
                        >
                          <Trash2 className="w-3 h-3" />
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-2.5">
            {COMPANION_PRESETS.map((preset) => (
              <div
                key={preset.id}
                className="surface-subtle rounded-xl p-2.5 flex items-center justify-between gap-2"
              >
                <div className="min-w-0">
                  <div className="text-[11px] font-semibold text-white truncate">{preset.title}</div>
                  <div className="text-[10px] text-slate-400 truncate">{preset.desc}</div>
                </div>
                <button
                  disabled={isProfileRunning || installingId !== null || installingPerfPack}
                  onClick={() => handleInstall(preset.id, preset.title)}
                  className="px-2 py-1 rounded-lg bg-sky-500/20 hover:bg-sky-500/30 disabled:opacity-40 border border-sky-400/35 text-[10px] font-semibold text-sky-300 shrink-0 cursor-pointer"
                >
                  {installingId === preset.id ? '...' : 'Install'}
                </button>
              </div>
            ))}
          </div>

          {/* Modpack .mrpack & CurseForge .zip Import / Export */}
          <div className="pt-2 border-t border-slate-800/70 space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <Archive className="w-3.5 h-3.5 text-sky-400 shrink-0" />
              <input
                value={mrpackPath}
                onChange={(e) => setMrpackPath(e.target.value)}
                placeholder="Paste .mrpack modpack file path to import as a new profile..."
                className="flex-1 min-w-[220px] px-3 py-1.5 rounded-xl surface-subtle text-xs font-mono text-white focus:outline-none focus:border-sky-400"
              />
              <button
                disabled={mrpackBusy || !mrpackPath.trim()}
                onClick={async () => {
                  setMrpackBusy(true);
                  setStatusMsg('');
                  try {
                    const prof = await launcherApi.importMrpackProfile(mrpackPath.trim());
                    setMrpackPath('');
                    setStatusMsg(`Imported modpack profile "${prof.name}" (MC ${prof.mcVersion})`);
                    await onProfileImported?.();
                  } catch (e) {
                    onError(String(e));
                  } finally {
                    setMrpackBusy(false);
                  }
                }}
                className="px-3 py-1.5 rounded-xl bg-sky-500/20 hover:bg-sky-500/30 disabled:opacity-40 border border-sky-400/35 text-xs font-semibold text-sky-200 cursor-pointer"
              >
                {mrpackBusy ? 'Working...' : 'Import .mrpack'}
              </button>
              <button
                disabled={mrpackBusy}
                onClick={async () => {
                  setMrpackBusy(true);
                  setStatusMsg('');
                  try {
                    const outPath = await launcherApi.exportProfileMrpack(activeProfile.id);
                    setStatusMsg(`Exported .mrpack to ${outPath}`);
                  } catch (e) {
                    onError(String(e));
                  } finally {
                    setMrpackBusy(false);
                  }
                }}
                className="px-3 py-1.5 rounded-xl surface-subtle hover:border-sky-400/40 disabled:opacity-40 text-xs font-semibold text-slate-200 cursor-pointer"
              >
                Export .mrpack
              </button>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Archive className="w-3.5 h-3.5 text-orange-400 shrink-0" />
              <input
                value={cfZipPath}
                onChange={(e) => setCfZipPath(e.target.value)}
                placeholder="Paste CurseForge modpack .zip file path to import..."
                className="flex-1 min-w-[220px] px-3 py-1.5 rounded-xl surface-subtle text-xs font-mono text-white focus:outline-none focus:border-orange-400"
              />
              <button
                disabled={mrpackBusy || !cfZipPath.trim()}
                onClick={async () => {
                  setMrpackBusy(true);
                  setStatusMsg('');
                  setRestrictedItems([]);
                  try {
                    const res = await launcherApi.importCurseForgeZipProfile(cfZipPath.trim());
                    setCfZipPath('');
                    setRestrictedItems(res.restrictedItems);
                    setStatusMsg(
                      `Imported CurseForge pack "${res.profile.name}" (${res.installedCount} mod(s) downloaded${
                        res.restrictedItems.length > 0
                          ? `, ${res.restrictedItems.length} restricted`
                          : ''
                      })`,
                    );
                    await onProfileImported?.();
                  } catch (e) {
                    onError(String(e));
                  } finally {
                    setMrpackBusy(false);
                  }
                }}
                className="px-3 py-1.5 rounded-xl bg-orange-500/20 hover:bg-orange-500/30 disabled:opacity-40 border border-orange-400/35 text-xs font-semibold text-orange-200 cursor-pointer"
              >
                {mrpackBusy ? 'Importing...' : 'Import CurseForge .zip'}
              </button>
            </div>
          </div>

          {restrictedItems.length > 0 && (
            <div className="rounded-xl bg-orange-500/10 border border-orange-400/35 p-3 space-y-2">
              <div className="flex items-center justify-between gap-2">
                <div className="text-xs font-bold text-orange-200 flex items-center gap-1.5">
                  <AlertTriangle className="w-3.5 h-3.5" />
                  CurseForge Restricted Downloads ({restrictedItems.length})
                </div>
                <button
                  onClick={() => launcherApi.openProfileFolder(activeProfile.id)}
                  className="px-2.5 py-1 rounded-lg surface-subtle text-[11px] text-slate-200 flex items-center gap-1 cursor-pointer"
                >
                  <FolderOpen className="w-3 h-3" />
                  Open Mods Folder
                </button>
              </div>
              <div className="space-y-1 max-h-36 overflow-y-auto">
                {restrictedItems.map((ri) => (
                  <div
                    key={`${ri.name}-${ri.fileName}`}
                    className="surface-subtle rounded-lg px-2.5 py-1.5 flex items-center justify-between gap-2 text-[11px]"
                  >
                    <span className="text-slate-200 truncate">
                      {ri.name} <span className="font-mono text-slate-400">({ri.fileName})</span>
                    </span>
                    <button
                      onClick={() => launcherApi.openExternalUrl(ri.websiteUrl)}
                      className="px-2 py-0.5 rounded bg-orange-500/20 text-orange-200 flex items-center gap-1 shrink-0 cursor-pointer"
                    >
                      <ExternalLink className="w-3 h-3" />
                      Download
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Available Mod Updates List */}
          {modUpdates && modUpdates.length > 0 && (
            <div className="rounded-xl bg-amber-500/10 border border-amber-400/35 p-3 space-y-2">
              <div className="text-xs font-bold text-amber-200 flex items-center gap-1.5">
                <ArrowUpCircle className="w-3.5 h-3.5" />
                {modUpdates.length} Modrinth update(s) ready for MC {activeProfile.mcVersion}
              </div>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-1.5 max-h-36 overflow-y-auto">
                {modUpdates.map((u) => (
                  <div
                    key={u.fileName}
                    className="surface-subtle rounded-lg px-2.5 py-1.5 text-[11px] flex items-center justify-between gap-2"
                  >
                    <span className="font-semibold text-white truncate">{u.projectName}</span>
                    <span className="font-mono text-amber-300 shrink-0">
                      {u.currentVersion} → {u.latestVersion}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Compatibility Issues Report */}
          {compatReport && compatReport.issues.length > 0 && (
            <div className="rounded-xl bg-rose-500/10 border border-rose-400/35 p-3 space-y-2">
              <div className="text-xs font-bold text-rose-200 flex items-center gap-1.5">
                <ShieldAlert className="w-3.5 h-3.5 text-rose-400" />
                Pre-Launch Mod Compatibility Findings ({compatReport.issues.length})
              </div>
              <div className="space-y-1.5 max-h-44 overflow-y-auto pr-1">
                {compatReport.issues.map((iss, idx) => (
                  <div
                    key={`${iss.jarFileName}-${iss.modId}-${idx}`}
                    className="surface-subtle rounded-lg px-3 py-2 flex items-center justify-between gap-3 text-xs"
                  >
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <span
                          className={`px-1.5 py-0.5 rounded text-[10px] font-bold uppercase ${
                            iss.severity === 'error'
                              ? 'bg-rose-500/25 text-rose-200'
                              : 'bg-amber-500/20 text-amber-200'
                          }`}
                        >
                          {iss.severity}
                        </span>
                        <span className="font-mono text-white truncate">{iss.jarFileName}</span>
                      </div>
                      <div className="text-[11px] text-slate-300 mt-0.5">{iss.reason}</div>
                    </div>
                    {iss.canDisable && (
                      <button
                        disabled={isProfileRunning}
                        onClick={async () => {
                          try {
                            await launcherApi.disableProfileMod(activeProfile.id, iss.jarFileName);
                            setStatusMsg(`Disabled ${iss.jarFileName}`);
                            await refreshInstalled();
                            await refreshCompat();
                          } catch (e) {
                            onError(String(e));
                          }
                        }}
                        className="px-2.5 py-1 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 disabled:opacity-40 border border-rose-400/40 text-[11px] font-semibold text-rose-200 shrink-0 cursor-pointer"
                      >
                        Disable
                      </button>
                    )}
                  </div>
                ))}
              </div>
            </div>
          )}

          {compatReport && compatReport.issues.length === 0 && compatReport.checkedJars > 0 && (
            <div className="text-[11px] text-emerald-300/90 flex items-center gap-1.5">
              <CheckCircle2 className="w-3.5 h-3.5" />
              Checked {compatReport.checkedJars} mod JAR(s) for MC {compatReport.mcVersion}: no compatibility conflicts found.
            </div>
          )}
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        {/* Installed Column */}
        <div className="glass-card rounded-2xl p-5 space-y-3 flex flex-col">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-base font-bold text-white">
              Installed ({installed.length})
            </h2>
            <button
              onClick={refreshInstalled}
              className="p-1.5 rounded-lg surface-subtle text-slate-300 hover:text-sky-300 cursor-pointer"
              title="Refresh"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${loadingInstalled ? 'animate-spin' : ''}`} />
            </button>
          </div>

          <div className="flex gap-2">
            <input
              value={localImportPath}
              onChange={(e) => setLocalImportPath(e.target.value)}
              placeholder="Paste local .jar or .zip path to add..."
              className="flex-1 px-3 py-1.5 rounded-xl surface-subtle text-xs text-white focus:outline-none focus:border-sky-400"
            />
            <button
              disabled={isProfileRunning || !localImportPath.trim()}
              onClick={async () => {
                try {
                  const name = await launcherApi.importContentFile(
                    activeProfile.id,
                    localImportPath.trim(),
                    kind,
                  );
                  setLocalImportPath('');
                  setStatusMsg(`Imported ${name}`);
                  await refreshInstalled();
                } catch (e) {
                  onError(String(e));
                }
              }}
              className="px-3 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 disabled:opacity-40 text-xs font-semibold text-slate-100 cursor-pointer"
            >
              Add File
            </button>
          </div>

          <div className="space-y-2 max-h-[calc(100vh-300px)] min-h-[320px] overflow-y-auto pr-1">
            {installed.length === 0 ? (
              <div className="py-10 text-center text-xs text-slate-500">
                Nothing installed in {kind}/ yet.
              </div>
            ) : (
              installed.map((item) => (
                <div
                  key={item.path}
                  className="surface-subtle rounded-xl px-3 py-2.5 flex items-center justify-between gap-3"
                >
                  <div className="min-w-0">
                    <div
                      className={`text-xs font-mono truncate ${
                        item.enabled ? 'text-slate-100' : 'text-slate-500 line-through'
                      }`}
                    >
                      {item.fileName}
                    </div>
                    <div className="text-[10px] text-slate-500">
                      {item.sizeBytes > 0 ? `${(item.sizeBytes / 1024).toFixed(0)} KB` : 'Folder'}
                    </div>
                  </div>
                  <div className="flex items-center gap-1.5 shrink-0">
                    <button
                      disabled={isProfileRunning}
                      onClick={async () => {
                        try {
                          await launcherApi.toggleContentItem(activeProfile.id, item.path);
                          await refreshInstalled();
                        } catch (e) {
                          onError(String(e));
                        }
                      }}
                      className={`p-1.5 rounded-lg border disabled:opacity-40 cursor-pointer ${
                        item.enabled
                          ? 'bg-emerald-500/15 border-emerald-500/35 text-emerald-300'
                          : 'bg-slate-800 border-slate-700 text-slate-400'
                      }`}
                      title={item.enabled ? 'Disable' : 'Enable'}
                    >
                      <Power className="w-3.5 h-3.5" />
                    </button>
                    <button
                      disabled={isProfileRunning}
                      onClick={async () => {
                        try {
                          await launcherApi.deleteContentItem(activeProfile.id, item.path);
                          await refreshInstalled();
                        } catch (e) {
                          onError(String(e));
                        }
                      }}
                      className="p-1.5 rounded-lg surface-subtle disabled:opacity-40 text-slate-400 hover:text-rose-400 cursor-pointer"
                      title="Delete"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>

        {/* Modrinth / CurseForge Browser Column */}
        <div className="glass-card rounded-2xl p-5 space-y-3 flex flex-col">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="font-display text-base font-bold text-white">
              {source === 'modrinth' ? 'Modrinth' : 'CurseForge'} Browser
            </h2>
            <div className="flex items-center gap-1 rounded-xl bg-slate-900/80 border border-slate-800 p-0.5">
              <button
                onClick={() => setSource('modrinth')}
                className={`px-3 py-1 rounded-lg text-[11px] font-semibold cursor-pointer ${
                  source === 'modrinth'
                    ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-400/40'
                    : 'text-slate-400 hover:text-white'
                }`}
              >
                Modrinth
              </button>
              <button
                onClick={() => setSource('curseforge')}
                className={`px-3 py-1 rounded-lg text-[11px] font-semibold cursor-pointer ${
                  source === 'curseforge'
                    ? 'bg-orange-500/20 text-orange-300 border border-orange-400/40'
                    : 'text-slate-400 hover:text-white'
                }`}
              >
                CurseForge
              </button>
            </div>
          </div>

          <div className="flex gap-2">
            <div className="relative flex-1">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-2.5" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && runSearch(query)}
                placeholder={`Search ${source === 'modrinth' ? 'Modrinth' : 'CurseForge'} ${kind}...`}
                className="w-full pl-8 pr-3 py-2 rounded-xl surface-subtle text-xs text-white focus:outline-none focus:border-sky-400"
              />
            </div>
            <button
              disabled={searching}
              onClick={() => runSearch(query)}
              className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-45 text-slate-950 font-semibold text-xs cursor-pointer"
            >
              {searching ? '...' : 'Search'}
            </button>
          </div>

          <div className="space-y-2.5 max-h-[calc(100vh-300px)] min-h-[320px] overflow-y-auto pr-1">
            {source === 'modrinth'
              ? hits.map((hit) => (
                  <div
                    key={hit.projectId}
                    className="surface-subtle rounded-xl p-3 flex items-start justify-between gap-3"
                  >
                    <div className="flex items-start gap-3 min-w-0">
                      {hit.iconUrl ? (
                        <img
                          src={hit.iconUrl}
                          alt={hit.title}
                          className="w-10 h-10 rounded-lg bg-slate-800 object-cover shrink-0"
                        />
                      ) : (
                        <div className="w-10 h-10 rounded-lg bg-slate-800 shrink-0" />
                      )}
                      <div className="min-w-0">
                        <div className="text-xs font-bold text-white truncate">{hit.title}</div>
                        <div className="text-[11px] text-slate-400 line-clamp-2 mt-0.5">
                          {hit.description}
                        </div>
                        <div className="text-[10px] font-mono text-slate-500 mt-1">
                          by {hit.author} • {hit.downloads.toLocaleString()} downloads
                        </div>
                      </div>
                    </div>
                    <button
                      disabled={isProfileRunning || installingId !== null}
                      onClick={() => handleInstall(hit.projectId, hit.title)}
                      className="px-3 py-1.5 rounded-lg bg-sky-500/20 hover:bg-sky-500/30 disabled:opacity-40 border border-sky-400/35 text-sky-300 text-xs font-semibold flex items-center gap-1 shrink-0 cursor-pointer"
                    >
                      <Download className="w-3 h-3" />
                      {installingId === hit.projectId ? '...' : 'Install'}
                    </button>
                  </div>
                ))
              : cfHits.map((hit) => (
                  <div
                    key={hit.projectId}
                    className="surface-subtle rounded-xl p-3 flex items-start justify-between gap-3"
                  >
                    <div className="flex items-start gap-3 min-w-0">
                      {hit.iconUrl ? (
                        <img
                          src={hit.iconUrl}
                          alt={hit.title}
                          className="w-10 h-10 rounded-lg bg-slate-800 object-cover shrink-0"
                        />
                      ) : (
                        <div className="w-10 h-10 rounded-lg bg-slate-800 shrink-0" />
                      )}
                      <div className="min-w-0">
                        <div className="text-xs font-bold text-white truncate">{hit.title}</div>
                        <div className="text-[11px] text-slate-400 line-clamp-2 mt-0.5">
                          {hit.description}
                        </div>
                        <div className="text-[10px] font-mono text-slate-500 mt-1">
                          by {hit.author} • {hit.downloads.toLocaleString()} downloads
                        </div>
                      </div>
                    </div>
                    <button
                      disabled={isProfileRunning || cfInstallingId !== null}
                      onClick={async () => {
                        setCfInstallingId(hit.projectId);
                        setStatusMsg('');
                        try {
                          const res = await launcherApi.installCurseForgeProject(
                            activeProfile.id,
                            hit.projectId,
                            kind,
                            activeProfile.mcVersion,
                          );
                          if (res.restrictedItems.length > 0) {
                            setRestrictedItems((prev) => [...prev, ...res.restrictedItems]);
                          }
                          if (res.primaryFile) {
                            setStatusMsg(
                              `Installed ${hit.title} (${res.primaryFile})${
                                res.installedDependencies.length > 0
                                  ? ` + ${res.installedDependencies.length} dep(s)`
                                  : ''
                              }`,
                            );
                          } else if (res.restrictedItems.length > 0) {
                            setStatusMsg(
                              `${hit.title} restricts third-party downloads — use the link above.`,
                            );
                          }
                          await refreshInstalled();
                          await refreshCompat();
                        } catch (e) {
                          onError(String(e));
                        } finally {
                          setCfInstallingId(null);
                        }
                      }}
                      className="px-3 py-1.5 rounded-lg bg-orange-500/20 hover:bg-orange-500/30 disabled:opacity-40 border border-orange-400/35 text-orange-300 text-xs font-semibold flex items-center gap-1 shrink-0 cursor-pointer"
                    >
                      <Download className="w-3 h-3" />
                      {cfInstallingId === hit.projectId ? '...' : 'Install'}
                    </button>
                  </div>
                ))}
          </div>
        </div>
      </div>

      {/* Create Custom Bundle Modal */}
      {showCreateBundleModal && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="glass-card rounded-2xl w-full max-w-lg p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-lg font-bold text-white">New Custom Mod Bundle</h2>
              <button
                onClick={() => setShowCreateBundleModal(false)}
                className="text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="grid grid-cols-2 gap-3">
              <input
                value={newBundleName}
                onChange={(e) => setNewBundleName(e.target.value)}
                placeholder="Bundle Name (e.g. SkyBlock Kit)"
                className="px-3 py-2 rounded-xl surface-subtle text-xs text-white focus:outline-none focus:border-sky-400"
              />
              <input
                value={newBundleCategory}
                onChange={(e) => setNewBundleCategory(e.target.value)}
                placeholder="Category (e.g. SkyBlock)"
                className="px-3 py-2 rounded-xl surface-subtle text-xs text-white focus:outline-none focus:border-sky-400"
              />
            </div>
            <input
              value={newBundleDesc}
              onChange={(e) => setNewBundleDesc(e.target.value)}
              placeholder="Short description..."
              className="w-full px-3 py-2 rounded-xl surface-subtle text-xs text-white focus:outline-none focus:border-sky-400"
            />
            <div className="space-y-1.5">
              <div className="text-xs font-semibold text-slate-300">
                Select Installed Mods ({newBundleFiles.length} selected)
              </div>
              <div className="max-h-52 overflow-y-auto space-y-1 pr-1">
                {installed.map((item) => {
                  const checked = newBundleFiles.includes(item.fileName);
                  return (
                    <label
                      key={item.path}
                      className="surface-subtle rounded-lg px-3 py-1.5 flex items-center gap-2 text-xs cursor-pointer"
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() =>
                          setNewBundleFiles((prev) =>
                            checked
                              ? prev.filter((f) => f !== item.fileName)
                              : [...prev, item.fileName],
                          )
                        }
                        className="accent-sky-400"
                      />
                      <span className="font-mono text-slate-200 truncate">{item.fileName}</span>
                    </label>
                  );
                })}
              </div>
            </div>
            <div className="flex justify-end gap-2">
              <button
                onClick={() => setShowCreateBundleModal(false)}
                className="px-4 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-300 cursor-pointer"
              >
                Cancel
              </button>
              <button
                disabled={!newBundleName.trim() || newBundleFiles.length === 0}
                onClick={async () => {
                  try {
                    const created = await launcherApi.saveCustomBundle(
                      activeProfile.id,
                      newBundleName,
                      newBundleDesc,
                      newBundleCategory,
                      newBundleFiles,
                    );
                    setShowCreateBundleModal(false);
                    setStatusMsg(`Created custom bundle "${created.name}"`);
                    await refreshBundles();
                  } catch (e) {
                    onError(String(e));
                  }
                }}
                className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-45 text-slate-950 text-xs font-bold cursor-pointer"
              >
                Create Bundle
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
