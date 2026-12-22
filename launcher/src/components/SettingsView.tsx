import { useEffect, useState } from 'react';
import {
  ArrowUpCircle,
  CheckCircle2,
  Coffee,
  Download,
  ExternalLink,
  FolderOpen,
  RefreshCw,
  Save,
  Sparkles,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  DevJarInfo,
  GcPreset,
  JavaRuntime,
  LauncherSettings,
  LaunchProgressEvent,
  Profile,
  SystemInfo,
  UpdateCheckResult,
} from '../types/launcher';

interface SettingsViewProps {
  settings: LauncherSettings;
  systemInfo: SystemInfo | null;
  devJar: DevJarInfo | null;
  activeProfile: Profile | null;
  isActiveProfileRunning: boolean;
  javaRuntimes: JavaRuntime[];
  progress: LaunchProgressEvent | null;
  onSettingsSaved: (next: LauncherSettings) => void;
  onUpdateCheckResult?: (res: UpdateCheckResult) => void;
  onRefreshJava: () => Promise<void>;
  onError: (msg: string) => void;
}

export function SettingsView({
  settings,
  systemInfo,
  devJar,
  activeProfile,
  isActiveProfileRunning,
  javaRuntimes,
  progress,
  onSettingsSaved,
  onUpdateCheckResult,
  onRefreshJava,
  onError,
}: SettingsViewProps) {
  const [draft, setDraft] = useState<LauncherSettings>(settings);
  const [saving, setSaving] = useState(false);
  const [installingJava, setInstallingJava] = useState<number | null>(null);
  const [checkingUpdates, setCheckingUpdates] = useState(false);
  const [applyingModUpdate, setApplyingModUpdate] = useState(false);
  const [updateResult, setUpdateResult] = useState<UpdateCheckResult | null>(null);
  const [updateStatusMsg, setUpdateStatusMsg] = useState<string>('');
  const [showCfKey, setShowCfKey] = useState(false);

  useEffect(() => {
    setDraft(settings);
  }, [settings]);

  const handleSave = async () => {
    setSaving(true);
    try {
      const saved = await launcherApi.updateSettings(draft);
      onSettingsSaved(saved);
    } catch (e) {
      onError(String(e));
    } finally {
      setSaving(false);
    }
  };

  const handleInstallJdk = async (major: number) => {
    setInstallingJava(major);
    try {
      await launcherApi.installJavaRuntime(major);
      await onRefreshJava();
    } catch (e) {
      onError(String(e));
    } finally {
      setInstallingJava(null);
    }
  };

  const maxRam = systemInfo?.recommendedMaxRamMb ?? 12288;

  return (
    <div className="p-6 xl:p-8 space-y-6 w-full max-w-[1600px] mx-auto">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Launcher Settings</h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Managed Adoptium JDK 21 / 25 runtimes, download concurrency & Star Client dev-jar sync.
          </p>
        </div>
        <button
          onClick={() => launcherApi.openLauncherDataFolder()}
          className="px-3.5 py-2 rounded-xl text-xs font-semibold surface-subtle text-slate-200 hover:border-sky-400/40 flex items-center gap-2 cursor-pointer"
        >
          <FolderOpen className="w-3.5 h-3.5 text-sky-400" />
          Open Launcher Folder
        </button>
      </div>

      {/* Global Defaults */}
      <div className="glass-card rounded-2xl p-5 space-y-5">
        <div className="flex items-center justify-between">
          <h2 className="font-display text-base font-bold text-white">Global Profile Defaults</h2>
          <button
            disabled={saving}
            onClick={handleSave}
            className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-50 text-slate-950 font-semibold text-xs flex items-center gap-1.5 cursor-pointer"
          >
            <Save className="w-3.5 h-3.5" />
            {saving ? 'Saving...' : 'Save Settings'}
          </button>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
          <div className="space-y-2">
            <div className="flex justify-between text-xs">
              <label className="font-semibold text-slate-300">Default RAM</label>
              <span className="font-mono text-sky-300">
                {draft.defaultRamMb} MB ({(draft.defaultRamMb / 1024).toFixed(1)} GB)
              </span>
            </div>
            <input
              type="range"
              min={1024}
              max={maxRam}
              step={512}
              value={Math.min(draft.defaultRamMb, maxRam)}
              onChange={(e) => setDraft({ ...draft, defaultRamMb: Number(e.target.value) })}
              className="w-full accent-sky-400 cursor-pointer"
            />
          </div>

          <div className="space-y-2">
            <div className="flex justify-between text-xs">
              <label className="font-semibold text-slate-300">Parallel Download Concurrency</label>
              <span className="font-mono text-sky-300">{draft.downloadConcurrency} streams</span>
            </div>
            <input
              type="range"
              min={2}
              max={20}
              step={2}
              value={draft.downloadConcurrency}
              onChange={(e) =>
                setDraft({ ...draft, downloadConcurrency: Number(e.target.value) })
              }
              className="w-full accent-sky-400 cursor-pointer"
            />
          </div>
        </div>

        <div className="space-y-1.5">
          <label className="text-xs font-semibold text-slate-300">Default GC Preset</label>
          <div className="flex flex-wrap gap-2">
            {(['auto', 'zgc', 'g1gc', 'custom'] as GcPreset[]).map((gc) => (
              <button
                key={gc}
                onClick={() => setDraft({ ...draft, defaultGcPreset: gc })}
                className={`px-4 py-2 rounded-xl text-xs font-semibold border cursor-pointer ${
                  draft.defaultGcPreset === gc
                    ? 'bg-sky-500/20 border-sky-400/50 text-sky-300'
                    : 'surface-subtle text-slate-300'
                }`}
              >
                {gc === 'auto' ? 'AUTO (Hardware-Tuned)' : gc.toUpperCase()}
              </button>
            ))}
          </div>
        </div>

        {/* CurseForge Integration */}
        <div className="pt-3 border-t border-slate-800/70 space-y-2">
          <div className="flex items-center justify-between gap-2">
            <div>
              <div className="text-xs font-bold text-white">CurseForge Integration</div>
              <div className="text-[11px] text-slate-400">
                Optional Eternal API key override (or set <span className="font-mono">STARCLIENT_CURSEFORGE_API_KEY</span> env var).
              </div>
            </div>
            <button
              onClick={() => launcherApi.openExternalUrl('https://console.curseforge.com/')}
              className="px-2.5 py-1 rounded-lg surface-subtle text-[11px] text-sky-300 hover:border-sky-400/40 flex items-center gap-1 cursor-pointer shrink-0"
            >
              <ExternalLink className="w-3 h-3" />
              Get API Key
            </button>
          </div>
          <div className="flex gap-2">
            <input
              type={showCfKey ? 'text' : 'password'}
              value={draft.curseforgeApiKey ?? ''}
              onChange={(e) =>
                setDraft({
                  ...draft,
                  curseforgeApiKey: e.target.value.trim() ? e.target.value : null,
                })
              }
              placeholder="Paste CurseForge Eternal API key ($2a$10$...)"
              className="flex-1 px-3 py-2 rounded-xl surface-subtle text-xs font-mono text-white"
            />
            <button
              onClick={() => setShowCfKey((s) => !s)}
              className="px-3 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-300 hover:text-white cursor-pointer"
            >
              {showCfKey ? 'Hide' : 'Show'}
            </button>
          </div>
        </div>

        {/* Dev Workspace Auto-Sync */}
        <div className="pt-3 border-t border-slate-800/70 space-y-3">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Sparkles className="w-4 h-4 text-sky-400" />
              <span className="text-xs font-bold text-white">Star Client Dev Build Sync</span>
            </div>
            <input
              type="checkbox"
              checked={draft.autoSyncDevStarclient}
              onChange={(e) =>
                setDraft({ ...draft, autoSyncDevStarclient: e.target.checked })
              }
              className="w-4 h-4 accent-sky-400"
            />
          </div>

          <input
            value={draft.devBuildLibsDir ?? ''}
            onChange={(e) =>
              setDraft({
                ...draft,
                devBuildLibsDir: e.target.value.trim() ? e.target.value : null,
              })
            }
            placeholder="Auto-detect repo build/libs (or override path)"
            className="w-full px-3 py-2 rounded-xl surface-subtle text-xs font-mono text-white"
          />

          <div className="text-[11px] text-slate-400 font-mono">
            {devJar
              ? `Detected: ${devJar.fileName} (${(devJar.sizeBytes / 1_048_576).toFixed(2)} MB)`
              : 'No compiled StarClient-*.jar detected in build/libs yet.'}
          </div>
        </div>
      </div>

      {/* Launcher & Mod Updates */}
      <div className="glass-card rounded-2xl p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <ArrowUpCircle className="w-4 h-4 text-sky-400" />
            <div>
              <h2 className="font-display text-base font-bold text-white">
                Launcher &amp; Star Client Updates
              </h2>
              <p className="text-[11px] text-slate-400">
                Launcher v{updateResult?.currentLauncherVersion ?? '0.2.0'}
                {activeProfile ? ` • Checking mod sync for ${activeProfile.name} (MC ${activeProfile.mcVersion})` : ''}
              </p>
            </div>
          </div>
          <button
            disabled={checkingUpdates}
            onClick={async () => {
              setCheckingUpdates(true);
              setUpdateStatusMsg('');
              try {
                const res = await launcherApi.checkForUpdates(activeProfile?.id ?? null);
                setUpdateResult(res);
                onUpdateCheckResult?.(res);
              } catch (e) {
                onError(String(e));
              } finally {
                setCheckingUpdates(false);
              }
            }}
            className="px-3.5 py-2 rounded-xl bg-sky-500/20 hover:bg-sky-500/30 disabled:opacity-50 border border-sky-400/40 text-xs font-semibold text-sky-300 flex items-center gap-1.5 cursor-pointer"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${checkingUpdates ? 'animate-spin' : ''}`} />
            {checkingUpdates ? 'Checking...' : 'Check for Updates'}
          </button>
        </div>

        <div className="flex items-center justify-between surface-subtle rounded-xl px-4 py-2.5">
          <div>
            <div className="text-xs font-semibold text-white">Auto-check updates on launcher startup</div>
            <div className="text-[11px] text-slate-400">
              Checks local compiled JARs and optional remote manifest automatically.
            </div>
          </div>
          <input
            type="checkbox"
            checked={draft.autoCheckUpdates ?? true}
            onChange={(e) => setDraft({ ...draft, autoCheckUpdates: e.target.checked })}
            className="w-4 h-4 accent-sky-400"
          />
        </div>

        <div className="space-y-1.5">
          <label className="text-xs font-semibold text-slate-300">
            Remote Update Manifest URL (Optional)
          </label>
          <input
            value={draft.updateManifestUrl ?? ''}
            onChange={(e) =>
              setDraft({
                ...draft,
                updateManifestUrl: e.target.value.trim() ? e.target.value : null,
              })
            }
            placeholder="https://example.com/starclient/releases.json"
            className="w-full px-3 py-2 rounded-xl surface-subtle text-xs font-mono text-white"
          />
          <div className="text-[11px] text-slate-500">
            Click &ldquo;Save Settings&rdquo; above after editing the manifest URL or auto-check toggle.
          </div>
        </div>

        {updateResult && (
          <div className="surface-subtle rounded-xl p-3.5 space-y-2.5 text-xs">
            <div className="flex items-center gap-2 text-slate-200 font-semibold">
              {updateResult.launcherUpdateAvailable || updateResult.modUpdateAvailable ? (
                <ArrowUpCircle className="w-4 h-4 text-amber-300 shrink-0" />
              ) : (
                <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0" />
              )}
              <span>{updateResult.note}</span>
            </div>

            {updateResult.currentModJar && (
              <div className="text-[11px] text-slate-400 font-mono">
                Installed Star Client JAR: {updateResult.currentModJar}
              </div>
            )}

            {updateResult.launcherChangelog && (
              <pre className="text-[11px] font-mono text-slate-300 bg-slate-950/60 p-2.5 rounded-lg whitespace-pre-wrap">
                {updateResult.launcherChangelog}
              </pre>
            )}

            <div className="flex flex-wrap gap-2">
              {updateResult.launcherUpdateAvailable && updateResult.launcherDownloadUrl && (
                <button
                  onClick={() => launcherApi.openExternalUrl(updateResult.launcherDownloadUrl!)}
                  className="px-3 py-1.5 rounded-lg bg-amber-400 hover:bg-amber-300 text-slate-950 font-bold text-xs flex items-center gap-1.5 cursor-pointer"
                >
                  <ExternalLink className="w-3.5 h-3.5" />
                  Download Launcher v{updateResult.latestLauncherVersion}
                </button>
              )}
              {updateResult.modUpdateAvailable &&
                updateResult.latestModSource &&
                activeProfile && (
                  <button
                    disabled={isActiveProfileRunning || applyingModUpdate}
                    onClick={async () => {
                      setApplyingModUpdate(true);
                      setUpdateStatusMsg('');
                      try {
                        const file = await launcherApi.applyStarclientModUpdate(
                          activeProfile.id,
                          updateResult.latestModSource!,
                        );
                        setUpdateStatusMsg(`Updated ${activeProfile.name} mod JAR to ${file}`);
                        const refreshed = await launcherApi.checkForUpdates(activeProfile.id);
                        setUpdateResult(refreshed);
                        onUpdateCheckResult?.(refreshed);
                      } catch (e) {
                        onError(String(e));
                      } finally {
                        setApplyingModUpdate(false);
                      }
                    }}
                    className="px-3 py-1.5 rounded-lg bg-emerald-500/20 hover:bg-emerald-500/30 disabled:opacity-40 border border-emerald-400/40 text-emerald-200 font-semibold text-xs cursor-pointer"
                  >
                    {applyingModUpdate
                      ? 'Updating Mod...'
                      : `Update Star Client Mod (${updateResult.latestModLabel})`}
                  </button>
                )}
            </div>
            {updateStatusMsg && (
              <div className="text-[11px] text-emerald-300 font-medium">{updateStatusMsg}</div>
            )}
          </div>
        )}
      </div>

      {/* Managed Java Runtimes */}
      <div className="glass-card rounded-2xl p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <Coffee className="w-4 h-4 text-sky-400" />
            <h2 className="font-display text-base font-bold text-white">Java Runtimes</h2>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <button
              onClick={onRefreshJava}
              className="px-3 py-1.5 rounded-xl surface-subtle text-xs text-slate-200 hover:border-sky-400/40 flex items-center gap-1.5 cursor-pointer"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              Rescan
            </button>
            <button
              disabled={installingJava !== null}
              onClick={() => handleInstallJdk(21)}
              className="px-3 py-1.5 rounded-xl bg-sky-500/15 hover:bg-sky-500/25 border border-sky-400/35 text-xs text-sky-300 font-semibold flex items-center gap-1.5 cursor-pointer"
            >
              <Download className="w-3.5 h-3.5" />
              {installingJava === 21 ? 'Installing JDK 21...' : 'Install Adoptium JDK 21'}
            </button>
            <button
              disabled={installingJava !== null}
              onClick={() => handleInstallJdk(25)}
              className="px-3 py-1.5 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-50 text-slate-950 text-xs font-bold flex items-center gap-1.5 cursor-pointer"
            >
              <Download className="w-3.5 h-3.5" />
              {installingJava === 25 ? 'Installing JDK 25...' : 'Install Adoptium JDK 25'}
            </button>
          </div>
        </div>

        {installingJava !== null && progress && progress.stage === 'java' && (
          <div className="surface-subtle rounded-xl p-3 space-y-1.5">
            <div className="text-xs text-sky-300 font-medium">{progress.message}</div>
            <div className="h-1.5 w-full rounded-full bg-slate-900 overflow-hidden">
              <div
                className="h-full bg-sky-400 transition-all"
                style={{
                  width: progress.indeterminate
                    ? '55%'
                    : `${Math.min(100, (progress.current / Math.max(1, progress.total)) * 100)}%`,
                }}
              />
            </div>
          </div>
        )}

        <div className="space-y-2">
          {javaRuntimes.length === 0 ? (
            <div className="text-xs text-slate-400 py-4 text-center">
              No JDKs detected yet — click &ldquo;Install Adoptium JDK 25&rdquo; or let launch auto-install it.
            </div>
          ) : (
            javaRuntimes.map((rt) => (
              <div
                key={rt.path}
                className="surface-subtle rounded-xl px-4 py-2.5 flex items-center justify-between gap-4"
              >
                <div className="min-w-0">
                  <div className="text-xs font-semibold text-white flex items-center gap-2">
                    <span>
                      JDK {rt.majorVersion} ({rt.version})
                    </span>
                    <span className="text-slate-400 font-normal">• {rt.vendor}</span>
                    {rt.managed && (
                      <span className="px-1.5 py-0.5 rounded bg-sky-500/15 text-sky-300 text-[10px]">
                        Managed
                      </span>
                    )}
                  </div>
                  <div className="text-[11px] font-mono text-slate-500 truncate mt-0.5">
                    {rt.path}
                  </div>
                </div>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
}
