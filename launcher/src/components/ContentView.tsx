import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  Archive,
  ArrowUpCircle,
  CheckCircle2,
  Download,
  FolderOpen,
  Package,
  Palette,
  Power,
  RefreshCw,
  Search,
  ShieldAlert,
  Sparkles,
  Trash2,
  Zap,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  InstalledContentItem,
  ModCompatibilityReport,
  ModrinthSearchHit,
  ModUpdateEntry,
  Profile,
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

  const runSearch = useCallback(async (q: string) => {
    if (!activeProfile) return;
    setSearching(true);
    try {
      setHits(await launcherApi.searchModrinth(q, kind, activeProfile.mcVersion));
    } catch (e) {
      onError(String(e));
    } finally {
      setSearching(false);
    }
  }, [activeProfile, kind, onError]);

  useEffect(() => {
    refreshInstalled();
    runSearch(query);
    setModUpdates(null);
    if (activeProfile && kind === 'mods') {
      launcherApi
        .inspectModCompatibility(activeProfile.id)
        .then(setCompatReport)
        .catch(() => {});
    } else {
      setCompatReport(null);
    }
  }, [activeProfile?.id, kind]);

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
            <div className="text-xs font-bold uppercase tracking-wider text-sky-300">
              One-Click Companion &amp; Performance Presets
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                disabled={isProfileRunning || installingPerfPack || installingId !== null}
                onClick={handleInstallPerfPack}
                className="px-3 py-1.5 rounded-xl bg-emerald-500/20 hover:bg-emerald-500/30 disabled:opacity-40 border border-emerald-400/40 text-xs font-semibold text-emerald-200 flex items-center gap-1.5 cursor-pointer"
              >
                <Zap className="w-3.5 h-3.5" />
                {installingPerfPack ? 'Installing Pack...' : 'Install Performance Pack'}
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

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-2.5">
            {COMPANION_PRESETS.map((preset) => (
              <div
                key={preset.id}
                className="surface-subtle rounded-xl p-3 flex items-center justify-between gap-2"
              >
                <div className="min-w-0">
                  <div className="text-xs font-semibold text-white truncate">{preset.title}</div>
                  <div className="text-[11px] text-slate-400 truncate">{preset.desc}</div>
                </div>
                <button
                  disabled={isProfileRunning || installingId !== null || installingPerfPack}
                  onClick={() => handleInstall(preset.id, preset.title)}
                  className="px-2.5 py-1.5 rounded-lg bg-sky-500/20 hover:bg-sky-500/30 disabled:opacity-40 border border-sky-400/35 text-[11px] font-semibold text-sky-300 shrink-0 cursor-pointer"
                >
                  {installingId === preset.id ? '...' : 'Install'}
                </button>
              </div>
            ))}
          </div>

          {/* Modpack .mrpack Import / Export */}
          <div className="pt-2 border-t border-slate-800/70 flex flex-wrap items-center gap-2">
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

        {/* Modrinth Browser Column */}
        <div className="glass-card rounded-2xl p-5 space-y-3 flex flex-col">
          <h2 className="font-display text-base font-bold text-white">Modrinth Browser</h2>

          <div className="flex gap-2">
            <div className="relative flex-1">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-2.5" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && runSearch(query)}
                placeholder={`Search Modrinth ${kind}...`}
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
            {hits.map((hit) => (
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
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
