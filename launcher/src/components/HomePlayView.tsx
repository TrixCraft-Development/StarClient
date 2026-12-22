import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  Cpu,
  Download,
  FolderOpen,
  Gauge,
  Layers,
  Play,
  Plus,
  Server,
  ShieldAlert,
  Sliders,
  Square,
  Terminal,
  Trash2,
  Zap,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  AccountPublic,
  DevJarInfo,
  LaunchProgressEvent,
  ModCompatIssue,
  NavTab,
  Profile,
  RunningInstanceState,
  SavedServer,
  StartupTiming,
} from '../types/launcher';

interface HomePlayViewProps {
  profiles: Profile[];
  activeProfile: Profile | null;
  activeAccount: AccountPublic | null;
  devJar: DevJarInfo | null;
  launchProgressByProfile: Record<string, LaunchProgressEvent>;
  runningInstances: RunningInstanceState[];
  startupTiming: StartupTiming | null;
  onSelectProfile: (id: string) => void;
  onUpdateProfile: (profile: Profile) => void;
  onLaunch: (profileId: string, quickPlayServer?: string | null) => void;
  onKillInstance: (instanceId: string) => void;
  onKillAll: () => void;
  onOpenInstanceLogs: (instanceId: string) => void;
  onOpenFolder: (profileId: string) => void;
  onNavigate: (tab: NavTab) => void;
  onOpenModrinthImport: () => void;
  onOpenCreateProfile: () => void;
}

export function HomePlayView({
  profiles,
  activeProfile,
  activeAccount,
  devJar,
  launchProgressByProfile,
  runningInstances,
  startupTiming,
  onSelectProfile,
  onUpdateProfile,
  onLaunch,
  onKillInstance,
  onKillAll,
  onOpenInstanceLogs,
  onOpenFolder,
  onNavigate,
  onOpenModrinthImport,
  onOpenCreateProfile,
}: HomePlayViewProps) {
  const [servers, setServers] = useState<SavedServer[]>([]);
  const [srvName, setSrvName] = useState('');
  const [srvIp, setSrvIp] = useState('');
  const [compatErrors, setCompatErrors] = useState<ModCompatIssue[]>([]);
  const [disablingBroken, setDisablingBroken] = useState(false);

  const refreshServers = useCallback(async () => {
    if (!activeProfile) {
      setServers([]);
      return;
    }
    try {
      setServers(await launcherApi.listSavedServers(activeProfile.id));
    } catch {
      setServers([]);
    }
  }, [activeProfile]);

  const refreshCompat = useCallback(async () => {
    if (!activeProfile) {
      setCompatErrors([]);
      return;
    }
    try {
      const report = await launcherApi.inspectModCompatibility(activeProfile.id);
      setCompatErrors(report.issues.filter((i) => i.severity === 'error'));
    } catch {
      setCompatErrors([]);
    }
  }, [activeProfile]);

  useEffect(() => {
    refreshServers();
    refreshCompat();
  }, [refreshServers, refreshCompat]);

  const activeProfileRunningCount = activeProfile
    ? runningInstances.filter((i) => i.profileId === activeProfile.id).length
    : 0;
  const activeProfileProgress = activeProfile
    ? launchProgressByProfile[activeProfile.id] ?? null
    : null;
  const allProgressList = Object.values(launchProgressByProfile);

  return (
    <div className="p-6 xl:p-8 space-y-6 w-full">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Ready to Launch</h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Star Client-first Fabric launcher with multi-instance sandboxes, parallel downloads &amp; DLSS tools.
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <button
            onClick={onOpenModrinthImport}
            className="px-3.5 py-2 rounded-xl text-xs font-semibold surface-subtle text-slate-200 hover:border-sky-400/40 hover:text-sky-300 transition flex items-center gap-2 cursor-pointer"
          >
            <Download className="w-3.5 h-3.5 text-sky-400" />
            Import from Modrinth
          </button>
          <button
            onClick={onOpenCreateProfile}
            className="px-3.5 py-2 rounded-xl text-xs font-semibold bg-sky-500/15 border border-sky-400/35 text-sky-300 hover:bg-sky-500/25 transition cursor-pointer"
          >
            + New Profile
          </button>
        </div>
      </div>

      {/* Main Hero */}
      {activeProfile && compatErrors.length > 0 && (
        <div className="rounded-2xl bg-rose-500/10 border border-rose-400/40 px-5 py-3.5 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-start gap-3 min-w-0">
            <ShieldAlert className="w-5 h-5 text-rose-400 shrink-0 mt-0.5" />
            <div className="min-w-0">
              <div className="text-xs font-bold text-rose-200 flex items-center gap-1.5">
                <AlertTriangle className="w-3.5 h-3.5" />
                {compatErrors.length} incompatible mod(s) detected for MC {activeProfile.mcVersion}
              </div>
              <div className="text-[11px] text-rose-100/80 mt-0.5 truncate">
                {compatErrors
                  .slice(0, 3)
                  .map((i) => i.jarFileName)
                  .join(', ')}
                {compatErrors.length > 3 ? ` +${compatErrors.length - 3} more` : ''}
              </div>
            </div>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            <button
              onClick={() => onNavigate('content')}
              className="px-3 py-1.5 rounded-xl surface-subtle text-xs font-semibold text-slate-200 hover:text-white cursor-pointer"
            >
              Inspect Mods
            </button>
            <button
              disabled={disablingBroken || activeProfileRunningCount > 0}
              onClick={async () => {
                setDisablingBroken(true);
                try {
                  const uniqueJars = Array.from(
                    new Set(compatErrors.filter((i) => i.canDisable).map((i) => i.jarFileName)),
                  );
                  for (const jar of uniqueJars) {
                    await launcherApi.disableProfileMod(activeProfile.id, jar);
                  }
                  await refreshCompat();
                  onLaunch(activeProfile.id);
                } finally {
                  setDisablingBroken(false);
                }
              }}
              className="px-3.5 py-1.5 rounded-xl bg-rose-500 hover:bg-rose-400 disabled:opacity-45 text-slate-950 text-xs font-bold cursor-pointer"
            >
              {disablingBroken ? 'Disabling...' : 'Disable Broken Mods & Launch'}
            </button>
          </div>
        </div>
      )}

      {activeProfile ? (
        <div className="glass-card rounded-2xl p-6 relative overflow-hidden">
          <div className="absolute -right-24 -top-24 w-72 h-72 bg-sky-500/10 rounded-full blur-3xl pointer-events-none" />

          <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6 relative z-10">
            <div className="space-y-3 min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <span className="px-2.5 py-1 rounded-full text-[11px] font-semibold bg-sky-500/15 text-sky-300 border border-sky-400/30">
                  MC {activeProfile.mcVersion} • Fabric {activeProfile.fabricVersion || 'Auto'}
                </span>
                {activeProfile.starClientCompatible ? (
                  <div className="flex items-center gap-1 rounded-full bg-slate-900/80 border border-slate-700/70 p-0.5">
                    <button
                      onClick={() =>
                        onUpdateProfile({ ...activeProfile, starClientEdition: 'full' })
                      }
                      className={`px-2.5 py-0.5 rounded-full text-[11px] font-semibold transition cursor-pointer ${
                        (activeProfile.starClientEdition ?? 'full') === 'full'
                          ? 'bg-sky-500/25 text-sky-200 border border-sky-400/40'
                          : 'text-slate-400 hover:text-slate-200'
                      }`}
                    >
                      Full Edition
                    </button>
                    <button
                      onClick={() =>
                        onUpdateProfile({ ...activeProfile, starClientEdition: 'lite' })
                      }
                      className={`px-2.5 py-0.5 rounded-full text-[11px] font-semibold transition cursor-pointer ${
                        activeProfile.starClientEdition === 'lite'
                          ? 'bg-emerald-500/25 text-emerald-200 border border-emerald-400/40'
                          : 'text-slate-400 hover:text-slate-200'
                      }`}
                    >
                      🛡 Lite Edition
                    </button>
                  </div>
                ) : (
                  <span className="px-2.5 py-1 rounded-full text-[11px] font-semibold bg-slate-700/60 text-slate-300 border border-slate-600/50">
                    Vanilla / Custom Fabric
                  </span>
                )}
                {activeProfileRunningCount > 0 && (
                  <span className="px-2.5 py-1 rounded-full text-[11px] font-semibold bg-emerald-500/20 text-emerald-300 border border-emerald-400/40">
                    {activeProfileRunningCount} Running
                  </span>
                )}
                {activeProfile.starClientCompatible && activeProfile.autoSyncDevJar && devJar && (
                  <span className="px-2.5 py-1 rounded-full text-[11px] font-mono bg-amber-500/10 text-amber-300 border border-amber-400/25">
                    Auto-sync: {devJar.fileName}
                  </span>
                )}
              </div>

              <h2 className="font-display text-3xl font-bold text-white truncate">
                {activeProfile.name}
              </h2>

              <div className="flex flex-wrap items-center gap-4 text-xs text-slate-400">
                <span className="flex items-center gap-1.5">
                  <Cpu className="w-3.5 h-3.5 text-sky-400" />
                  {(activeProfile.ramMb / 1024).toFixed(1)} GB RAM ({activeProfile.gcPreset.toUpperCase()})
                </span>
                <span className="flex items-center gap-1.5">
                  <Zap className="w-3.5 h-3.5 text-sky-400" />
                  {activeProfile.dlssInterposerArg ? 'DLSS Interposer On' : 'Standard Vulkan / GL'}
                </span>
                <button
                  onClick={() => onOpenFolder(activeProfile.id)}
                  className="hover:text-sky-300 transition flex items-center gap-1 cursor-pointer"
                >
                  <FolderOpen className="w-3.5 h-3.5" />
                  Open Instance Folder
                </button>
                <button
                  onClick={() => onNavigate('profiles')}
                  className="hover:text-sky-300 transition flex items-center gap-1 cursor-pointer"
                >
                  <Sliders className="w-3.5 h-3.5" />
                  Configure Profile
                </button>
              </div>
            </div>

            {/* Play / Launch Another Button */}
            <div className="flex flex-col items-stretch sm:items-end gap-2 shrink-0">
              <button
                disabled={Boolean(activeProfileProgress) || !activeAccount}
                onClick={() => onLaunch(activeProfile.id)}
                className={`px-9 py-4 rounded-2xl disabled:opacity-45 disabled:cursor-not-allowed font-display font-bold text-base tracking-wide shadow-lg transition flex items-center justify-center gap-3 cursor-pointer ${
                  activeProfileRunningCount > 0
                    ? 'bg-gradient-to-r from-cyan-400 to-indigo-400 hover:from-cyan-300 hover:to-indigo-300 text-slate-950 shadow-cyan-500/25'
                    : 'bg-gradient-to-r from-sky-500 to-cyan-400 hover:from-sky-400 hover:to-cyan-300 text-slate-950 shadow-sky-500/25'
                }`}
              >
                <Play className="w-5 h-5 fill-current" />
                {activeProfileProgress
                  ? 'PREPARING...'
                  : activeProfileRunningCount > 0
                  ? 'LAUNCH ANOTHER (SANDBOX)'
                  : 'PLAY NOW'}
              </button>
              {!activeAccount && (
                <button
                  onClick={() => onNavigate('accounts')}
                  className="text-xs text-amber-300 hover:underline cursor-pointer"
                >
                  Select or add a Minecraft account to launch →
                </button>
              )}
            </div>
          </div>

          {/* Per-Profile Live Download / Launch Progress Bars */}
          {allProgressList.length > 0 && (
            <div className="mt-5 pt-4 border-t border-slate-800/70 space-y-3">
              {allProgressList.map((prog) => {
                const pct =
                  !prog.indeterminate && prog.total > 0
                    ? Math.min(100, Math.round((prog.current / prog.total) * 100))
                    : 0;
                const profName =
                  profiles.find((p) => p.id === prog.profileId)?.name ?? prog.profileId;
                return (
                  <div key={prog.profileId} className="space-y-1.5">
                    <div className="flex items-center justify-between text-xs">
                      <span className="font-medium text-sky-300">
                        [{profName}] {prog.message}
                      </span>
                      {!prog.indeterminate && (
                        <span className="font-mono text-slate-400">{pct}%</span>
                      )}
                    </div>
                    <div className="h-2 w-full rounded-full bg-slate-900 overflow-hidden border border-slate-800">
                      <div
                        className={`h-full bg-gradient-to-r from-sky-500 to-cyan-400 transition-all duration-200 ${
                          prog.indeterminate ? 'w-1/2 animate-pulse' : ''
                        }`}
                        style={!prog.indeterminate ? { width: `${pct}%` } : undefined}
                      />
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      ) : (
        <div className="glass-card rounded-2xl p-8 text-center space-y-4">
          <div className="font-display text-xl font-semibold text-white">
            Create or Import Your First Profile
          </div>
          <p className="text-sm text-slate-400 max-w-lg mx-auto">
            Create a fresh Star Client 26.2 profile with automatic Fabric &amp; Java setup, or import your existing Modrinth profile in one click.
          </p>
          <div className="flex justify-center gap-3 pt-1">
            <button
              onClick={onOpenModrinthImport}
              className="px-5 py-2.5 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-semibold text-sm transition cursor-pointer"
            >
              Import Modrinth Profile
            </button>
            <button
              onClick={onOpenCreateProfile}
              className="px-5 py-2.5 rounded-xl surface-subtle hover:border-sky-400/40 text-slate-100 font-semibold text-sm transition cursor-pointer"
            >
              + Create Blank Profile
            </button>
          </div>
        </div>
      )}

      {/* Active Running Instances Panel */}
      {runningInstances.length > 0 && (
        <div className="glass-card rounded-2xl p-5 space-y-3 border border-emerald-500/25">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <span className="w-2.5 h-2.5 rounded-full bg-emerald-400 animate-pulse" />
              <h3 className="font-display text-sm font-bold text-white flex items-center gap-2">
                <Layers className="w-4 h-4 text-emerald-400" />
                Running Instances ({runningInstances.length})
              </h3>
              <span className="text-xs font-mono text-slate-400">
                Total RAM:{' '}
                {(runningInstances.reduce((s, i) => s + i.ramMb, 0) / 1024).toFixed(1)} GB
              </span>
            </div>

            {runningInstances.length > 1 && (
              <button
                onClick={onKillAll}
                className="px-3 py-1.5 rounded-xl bg-rose-500/20 hover:bg-rose-500/30 border border-rose-500/40 text-rose-300 text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
              >
                <Square className="w-3 h-3 fill-current" />
                Stop All
              </button>
            )}
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-4 gap-3">
            {runningInstances.map((inst) => (
              <div
                key={inst.instanceId}
                className="surface-subtle rounded-xl p-3.5 flex items-center justify-between gap-3"
              >
                <div className="min-w-0 space-y-0.5">
                  <div className="flex items-center gap-1.5 min-w-0">
                    <span className="text-xs font-bold text-white truncate">
                      {inst.profileName} #{inst.slotNumber}
                    </span>
                    {inst.isSandbox && (
                      <span className="px-1.5 py-0.5 rounded bg-cyan-500/15 border border-cyan-400/35 text-[9px] font-bold uppercase text-cyan-300 shrink-0">
                        Sandbox
                      </span>
                    )}
                  </div>
                  <div className="text-[11px] text-slate-400 truncate">
                    {inst.accountUsername} • {(inst.ramMb / 1024).toFixed(1)} GB • PID{' '}
                    <span className="font-mono">{inst.pid}</span>
                  </div>
                </div>

                <div className="flex items-center gap-1.5 shrink-0">
                  <button
                    onClick={() => onOpenInstanceLogs(inst.instanceId)}
                    className="px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-[11px] font-semibold flex items-center gap-1 cursor-pointer"
                    title="View instance console logs"
                  >
                    <Terminal className="w-3 h-3 text-sky-400" />
                    Logs
                  </button>
                  <button
                    onClick={() => onKillInstance(inst.instanceId)}
                    className="px-2.5 py-1.5 rounded-lg bg-rose-500/20 hover:bg-rose-500/35 border border-rose-500/40 text-rose-300 text-[11px] font-semibold flex items-center gap-1 cursor-pointer"
                    title="Stop this instance"
                  >
                    <Square className="w-3 h-3 fill-current" />
                    Stop
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Quick Profile Switcher */}
      {profiles.length > 0 && (
        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="font-display text-sm font-semibold text-slate-300 uppercase tracking-wider">
              Quick Switch Profile
            </h3>
            <button
              onClick={() => onNavigate('profiles')}
              className="text-xs text-sky-400 hover:text-sky-300 cursor-pointer"
            >
              Manage all ({profiles.length}) →
            </button>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 2xl:grid-cols-5 gap-3">
            {profiles.slice(0, 6).map((p) => {
              const selected = activeProfile?.id === p.id;
              const runCount = runningInstances.filter((i) => i.profileId === p.id).length;
              return (
                <button
                  key={p.id}
                  onClick={() => onSelectProfile(p.id)}
                  className={`p-4 rounded-xl text-left transition cursor-pointer ${
                    selected
                      ? 'glass-card border-sky-400/45 ring-1 ring-sky-400/30'
                      : 'glass-card glass-card-hover'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-semibold text-sm text-white truncate">{p.name}</span>
                    <div className="flex items-center gap-1 shrink-0">
                      {runCount > 0 && (
                        <span className="px-1.5 py-0.5 rounded text-[10px] font-semibold bg-emerald-500/20 text-emerald-300">
                          {runCount}×
                        </span>
                      )}
                      {p.starClientCompatible && (
                        <span className="px-1.5 py-0.5 rounded text-[10px] font-semibold bg-sky-500/15 text-sky-300">
                          STAR
                        </span>
                      )}
                    </div>
                  </div>
                  <div className="text-xs text-slate-400 mt-1 font-mono">
                    MC {p.mcVersion} • {(p.ramMb / 1024).toFixed(1)} GB
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* Server Quick-Launch */}
      {activeProfile && (
        <div className="glass-card rounded-2xl p-5 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <Server className="w-4 h-4 text-sky-400" />
              <h3 className="font-display text-sm font-semibold text-white">
                Server Quick-Launch (servers.dat)
              </h3>
            </div>
            <div className="flex items-center gap-2">
              <input
                value={srvName}
                onChange={(e) => setSrvName(e.target.value)}
                placeholder="Name"
                className="px-2.5 py-1.5 rounded-lg surface-subtle text-xs text-white w-28"
              />
              <input
                value={srvIp}
                onChange={(e) => setSrvIp(e.target.value)}
                placeholder="play.example.net"
                className="px-2.5 py-1.5 rounded-lg surface-subtle text-xs font-mono text-white w-44"
              />
              <button
                disabled={!srvIp.trim()}
                onClick={async () => {
                  try {
                    const next = await launcherApi.addSavedServer(
                      activeProfile.id,
                      srvName.trim() || srvIp.trim(),
                      srvIp.trim(),
                    );
                    setServers(next);
                    setSrvName('');
                    setSrvIp('');
                  } catch {
                    // handled on reload
                  }
                }}
                className="px-3 py-1.5 rounded-lg bg-sky-500/20 hover:bg-sky-500/30 border border-sky-400/35 disabled:opacity-40 text-sky-300 text-xs font-semibold flex items-center gap-1 cursor-pointer"
              >
                <Plus className="w-3.5 h-3.5" />
                Add
              </button>
            </div>
          </div>

          {servers.length === 0 ? (
            <div className="text-xs text-slate-500 py-1">
              No saved servers in {activeProfile.name}/servers.dat yet. Add one above to direct-connect on launch.
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 2xl:grid-cols-5 gap-2.5">
              {servers.map((srv) => (
                <div
                  key={srv.ip}
                  className="surface-subtle rounded-xl p-3 flex items-center justify-between gap-2"
                >
                  <div className="min-w-0">
                    <div className="text-xs font-semibold text-white truncate">{srv.name}</div>
                    <div className="text-[11px] font-mono text-slate-400 truncate">{srv.ip}</div>
                  </div>
                  <div className="flex items-center gap-1 shrink-0">
                    <button
                      disabled={!activeAccount}
                      onClick={() => onLaunch(activeProfile.id, srv.ip)}
                      className="px-2.5 py-1.5 rounded-lg bg-sky-500 hover:bg-sky-400 disabled:opacity-40 text-slate-950 font-bold text-[11px] cursor-pointer"
                    >
                      Join
                    </button>
                    <button
                      onClick={async () => {
                        setServers(
                          await launcherApi.removeSavedServer(activeProfile.id, srv.ip),
                        );
                      }}
                      className="p-1.5 rounded-lg bg-slate-900 text-slate-500 hover:text-rose-400 cursor-pointer"
                    >
                      <Trash2 className="w-3 h-3" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Latest Startup Timing Breakdown */}
      {startupTiming && (
        <div className="glass-card rounded-2xl p-5 space-y-3">
          <div className="flex items-center justify-between gap-2 flex-wrap">
            <div className="flex items-center gap-2">
              <Gauge className="w-4 h-4 text-sky-400" />
              <h3 className="font-display text-sm font-semibold text-white">
                Last Star Client Startup Timing Breakdown
              </h3>
              {startupTiming.aotMode && (
                <span
                  className={`px-2 py-0.5 rounded-full text-[10px] font-bold uppercase border ${
                    startupTiming.aotMode === 'active'
                      ? 'bg-emerald-500/15 text-emerald-300 border-emerald-400/35'
                      : startupTiming.aotMode === 'training'
                      ? 'bg-amber-500/15 text-amber-300 border-amber-400/35'
                      : 'bg-slate-800 text-slate-400 border-slate-700'
                  }`}
                >
                  Java 25 AOT: {startupTiming.aotMode}
                </span>
              )}
            </div>
            <span className="font-mono text-xs text-emerald-300 font-semibold">
              Total: {(startupTiming.totalMs / 1000).toFixed(2)}s ({startupTiming.totalMs.toFixed(0)} ms)
            </span>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-2.5 text-xs">
            <div className="surface-subtle rounded-xl p-2.5">
              <div className="text-slate-400 text-[11px]">Pre-Window</div>
              <div className="font-mono font-semibold text-slate-100 mt-0.5">
                {startupTiming.preWindowMs.toFixed(0)} ms
              </div>
            </div>
            <div className="surface-subtle rounded-xl p-2.5">
              <div className="text-slate-400 text-[11px]">Resource Reload</div>
              <div className="font-mono font-semibold text-slate-100 mt-0.5">
                {startupTiming.resourceReloadMs != null
                  ? `${startupTiming.resourceReloadMs.toFixed(0)} ms`
                  : startupTiming.streamlineText}
              </div>
            </div>
            <div className="surface-subtle rounded-xl p-2.5">
              <div className="text-slate-400 text-[11px]">DataFixer (BG)</div>
              <div className="font-mono font-semibold text-sky-300 mt-0.5 truncate" title={startupTiming.datafixerText}>
                {startupTiming.datafixerText}
              </div>
            </div>
            <div className="surface-subtle rounded-xl p-2.5">
              <div className="text-slate-400 text-[11px]">SoundEngine</div>
              <div
                className="font-mono font-semibold text-slate-100 mt-0.5 truncate"
                title={startupTiming.soundInitText ?? startupTiming.streamlineText}
              >
                {startupTiming.soundInitText ?? startupTiming.streamlineText}
              </div>
            </div>
            <div className="surface-subtle rounded-xl p-2.5">
              <div className="text-slate-400 text-[11px]">StarClient Init</div>
              <div className="font-mono font-semibold text-slate-100 mt-0.5">
                {startupTiming.starclientInitMs.toFixed(0)} ms
              </div>
            </div>
            <div className="surface-subtle rounded-xl p-2.5">
              <div className="text-slate-400 text-[11px]">Config Load</div>
              <div className="font-mono font-semibold text-slate-100 mt-0.5">
                {startupTiming.configLoadMs.toFixed(0)} ms
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
