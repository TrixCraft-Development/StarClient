import { useCallback, useEffect, useState } from 'react';
import {
  Camera,
  CheckCircle2,
  Plus,
  RefreshCw,
  RotateCcw,
  Shield,
  Trash2,
  X,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  Profile,
  ScreenshotItem,
  StarClientBackupEntry,
  StarClientModuleProfile,
} from '../types/launcher';

interface StarHubGalleryViewProps {
  activeProfile: Profile | null;
  onError: (msg: string) => void;
}

export function StarHubGalleryView({ activeProfile, onError }: StarHubGalleryViewProps) {
  const [subTab, setSubTab] = useState<'backups' | 'gallery'>('backups');
  const [backups, setBackups] = useState<StarClientBackupEntry[]>([]);
  const [starProfiles, setStarProfiles] = useState<StarClientModuleProfile[]>([]);
  const [screenshots, setScreenshots] = useState<ScreenshotItem[]>([]);
  const [lightbox, setLightbox] = useState<ScreenshotItem | null>(null);
  const [statusMsg, setStatusMsg] = useState('');
  const [busy, setBusy] = useState(false);

  const loadBackupsAndProfiles = useCallback(async () => {
    if (!activeProfile) return;
    try {
      const [bks, [profs]] = await Promise.all([
        launcherApi.listStarclientBackups(activeProfile.id),
        launcherApi.getStarclientProfiles(activeProfile.id),
      ]);
      setBackups(bks);
      setStarProfiles(profs);
    } catch (e) {
      onError(String(e));
    }
  }, [activeProfile, onError]);

  const loadScreenshots = useCallback(async () => {
    try {
      setScreenshots(await launcherApi.listScreenshots(null));
    } catch (e) {
      onError(String(e));
    }
  }, [onError]);

  useEffect(() => {
    loadBackupsAndProfiles();
    loadScreenshots();
  }, [loadBackupsAndProfiles, loadScreenshots]);

  return (
    <div className="p-6 xl:p-8 space-y-6 w-full">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">
            Star Client Hub & Gallery
          </h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Switch Star Client module profiles, restore crash backups, and browse screenshots.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={() => setSubTab('backups')}
            className={`px-4 py-2 rounded-xl text-xs font-semibold flex items-center gap-2 border cursor-pointer ${
              subTab === 'backups'
                ? 'bg-sky-500/20 border-sky-400/45 text-sky-300'
                : 'surface-subtle text-slate-300'
            }`}
          >
            <Shield className="w-3.5 h-3.5" />
            Config & Backups
          </button>
          <button
            onClick={() => setSubTab('gallery')}
            className={`px-4 py-2 rounded-xl text-xs font-semibold flex items-center gap-2 border cursor-pointer ${
              subTab === 'gallery'
                ? 'bg-sky-500/20 border-sky-400/45 text-sky-300'
                : 'surface-subtle text-slate-300'
            }`}
          >
            <Camera className="w-3.5 h-3.5" />
            Screenshots ({screenshots.length})
          </button>
        </div>
      </div>

      {statusMsg && (
        <div className="px-4 py-2.5 rounded-xl bg-emerald-500/15 border border-emerald-500/30 text-xs text-emerald-300">
          {statusMsg}
        </div>
      )}

      {subTab === 'backups' && activeProfile && (
        <div className="space-y-5">
          {/* Star Client Module Profiles */}
          <div className="glass-card rounded-2xl p-5 space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-base font-bold text-white">
                Pre-Launch Star Client Module Profiles ({activeProfile.name})
              </h2>
              <button
                onClick={loadBackupsAndProfiles}
                className="p-1.5 rounded-lg surface-subtle text-slate-300 hover:text-sky-300 cursor-pointer"
              >
                <RefreshCw className="w-3.5 h-3.5" />
              </button>
            </div>

            {starProfiles.length === 0 ? (
              <div className="text-xs text-slate-400 py-3">
                Launch Star Client at least once on this instance to generate client_config.json profiles.
              </div>
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
                {starProfiles.map((sp) => (
                  <button
                    key={sp.id}
                    onClick={async () => {
                      try {
                        await launcherApi.setActiveStarclientProfile(activeProfile.id, sp.id);
                        setStatusMsg(`Switched Star Client module profile to "${sp.name}"`);
                        await loadBackupsAndProfiles();
                      } catch (e) {
                        onError(String(e));
                      }
                    }}
                    className={`p-3.5 rounded-xl text-left border transition cursor-pointer ${
                      sp.active
                        ? 'bg-sky-500/15 border-sky-400/45'
                        : 'surface-subtle hover:border-sky-400/35'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-semibold text-white">
                        {sp.icon} {sp.name}
                      </span>
                      {sp.active && <CheckCircle2 className="w-4 h-4 text-emerald-400" />}
                    </div>
                    <div className="text-[11px] text-slate-400 mt-1">
                      {sp.enabledModules} enabled modules
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>

          {/* Crash Backups */}
          <div className="glass-card rounded-2xl p-5 space-y-4">
            <div className="flex items-center justify-between">
              <div>
                <h2 className="font-display text-base font-bold text-white">
                  Config Backups & Crash Recovery
                </h2>
                <p className="text-xs text-slate-400">
                  Snapshots from config/starclient/backups/ and client_config.json.bak
                </p>
              </div>
              <button
                disabled={busy}
                onClick={async () => {
                  setBusy(true);
                  try {
                    const created = await launcherApi.createStarclientBackup(activeProfile.id);
                    setStatusMsg(`Created backup: ${created.fileName}`);
                    await loadBackupsAndProfiles();
                  } catch (e) {
                    onError(String(e));
                  } finally {
                    setBusy(false);
                  }
                }}
                className="px-3.5 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-semibold text-xs flex items-center gap-1.5 cursor-pointer"
              >
                <Plus className="w-3.5 h-3.5" />
                Backup Now
              </button>
            </div>

            {backups.length === 0 ? (
              <div className="text-xs text-slate-500 py-6 text-center">
                No Star Client backups found in this profile yet.
              </div>
            ) : (
              <div className="space-y-2 max-h-[calc(100vh-320px)] min-h-[280px] overflow-y-auto pr-1">
                {backups.map((b) => (
                  <div
                    key={b.fileName}
                    className="surface-subtle rounded-xl px-4 py-3 flex items-center justify-between gap-4"
                  >
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <span className="text-xs font-mono font-semibold text-white truncate">
                          {b.fileName}
                        </span>
                        <span className="px-1.5 py-0.5 rounded bg-sky-500/15 text-sky-300 text-[10px] uppercase font-semibold">
                          {b.kind}
                        </span>
                      </div>
                      <div className="text-[11px] text-slate-400 mt-0.5">
                        {b.enabledModules} modules enabled • {b.profileCount} profiles •{' '}
                        {(b.sizeBytes / 1024).toFixed(1)} KB •{' '}
                        {new Date(b.lastModifiedMs).toLocaleString()}
                      </div>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        onClick={async () => {
                          try {
                            await launcherApi.restoreStarclientBackup(activeProfile.id, b.fileName);
                            setStatusMsg(`Restored ${b.fileName} (saved pre-restore snapshot)`);
                            await loadBackupsAndProfiles();
                          } catch (e) {
                            onError(String(e));
                          }
                        }}
                        className="px-3 py-1.5 rounded-lg bg-emerald-500/15 hover:bg-emerald-500/25 border border-emerald-500/35 text-emerald-300 text-xs font-semibold flex items-center gap-1 cursor-pointer"
                      >
                        <RotateCcw className="w-3 h-3" />
                        Restore
                      </button>
                      {!b.isLastGoodBak && (
                        <button
                          onClick={async () => {
                            try {
                              await launcherApi.deleteStarclientBackup(activeProfile.id, b.fileName);
                              await loadBackupsAndProfiles();
                            } catch (e) {
                              onError(String(e));
                            }
                          }}
                          className="p-1.5 rounded-lg surface-subtle text-slate-400 hover:text-rose-400 cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {subTab === 'gallery' && (
        <div className="space-y-4">
          {screenshots.length === 0 ? (
            <div className="glass-card rounded-2xl p-10 text-center text-sm text-slate-400">
              No screenshots found across your launcher profiles yet. Press F2 in-game to capture!
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 2xl:grid-cols-5 gap-4">
              {screenshots.map((ss) => (
                <div
                  key={ss.path}
                  className="glass-card glass-card-hover rounded-2xl overflow-hidden flex flex-col"
                >
                  <button
                    onClick={() => setLightbox(ss)}
                    className="aspect-video w-full bg-slate-950 overflow-hidden cursor-pointer"
                  >
                    <img
                      src={ss.dataUrl}
                      alt={ss.fileName}
                      className="w-full h-full object-cover hover:scale-105 transition-transform duration-300"
                    />
                  </button>
                  <div className="p-3 flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <div className="text-xs font-mono text-white truncate">{ss.fileName}</div>
                      <div className="text-[10px] text-slate-400">
                        {ss.profileId} • {new Date(ss.modifiedMs).toLocaleDateString()}
                      </div>
                    </div>
                    <button
                      onClick={async () => {
                        try {
                          await launcherApi.deleteScreenshot(ss.path);
                          await loadScreenshots();
                        } catch (e) {
                          onError(String(e));
                        }
                      }}
                      className="p-1.5 rounded-lg surface-subtle text-slate-400 hover:text-rose-400 cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {lightbox && (
        <div
          onClick={() => setLightbox(null)}
          className="fixed inset-0 z-50 bg-black/85 backdrop-blur-sm flex items-center justify-center p-6"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="max-w-5xl w-full space-y-3 text-center"
          >
            <div className="flex items-center justify-between text-xs text-slate-300">
              <span className="font-mono">
                {lightbox.profileId} / {lightbox.fileName}
              </span>
              <button
                onClick={() => setLightbox(null)}
                className="p-1.5 rounded-lg bg-slate-800 text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <img
              src={lightbox.dataUrl}
              alt={lightbox.fileName}
              className="w-full max-h-[82vh] object-contain rounded-xl border border-slate-700"
            />
          </div>
        </div>
      )}
    </div>
  );
}
