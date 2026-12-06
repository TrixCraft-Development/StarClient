import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  Download,
  FolderOpen,
  Package,
  Palette,
  Power,
  RefreshCw,
  Search,
  Sparkles,
  Trash2,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type { InstalledContentItem, ModrinthSearchHit, Profile } from '../types/launcher';

interface ContentViewProps {
  activeProfile: Profile | null;
  isProfileRunning: boolean;
  onError: (msg: string) => void;
}

type ContentKind = 'mods' | 'resourcepacks' | 'shaderpacks';

const COMPANION_PRESETS: { id: string; title: string; desc: string }[] = [
  { id: 'P7dR8mSH', title: 'Fabric API', desc: 'Essential core library for Fabric mods' },
  { id: 'AANobbMI', title: 'Sodium', desc: 'Modern high-FPS rendering engine' },
  { id: 'gvQqBUqZ', title: 'Lithium', desc: 'Tick & physics optimization mod' },
  { id: 'uCdwSXHc', title: 'Distant Horizons', desc: 'Ultra-far LOD terrain rendering' },
];

export function ContentView({ activeProfile, isProfileRunning, onError }: ContentViewProps) {
  const [kind, setKind] = useState<ContentKind>('mods');
  const [installed, setInstalled] = useState<InstalledContentItem[]>([]);
  const [loadingInstalled, setLoadingInstalled] = useState(false);

  const [query, setQuery] = useState('');
  const [hits, setHits] = useState<ModrinthSearchHit[]>([]);
  const [searching, setSearching] = useState(false);
  const [installingId, setInstallingId] = useState<string | null>(null);
  const [localImportPath, setLocalImportPath] = useState('');
  const [statusMsg, setStatusMsg] = useState('');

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
  }, [activeProfile?.id, kind]);

  if (!activeProfile) {
    return (
      <div className="p-8 text-center text-sm text-slate-400">
        Create or select a profile first to manage mods, resource packs, and shaders.
      </div>
    );
  }

  const handleInstall = async (projectId: string, title?: string) => {
    setInstallingId(projectId);
    setStatusMsg('');
    try {
      const fileName = await launcherApi.installModrinthProject(
        activeProfile.id,
        projectId,
        kind,
        activeProfile.mcVersion,
      );
      setStatusMsg(`Installed ${title ?? projectId} (${fileName})`);
      await refreshInstalled();
    } catch (e) {
      onError(String(e));
    } finally {
      setInstallingId(null);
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

      {/* Companion Presets (Mods only) */}
      {kind === 'mods' && (
        <div className="glass-card rounded-2xl p-4 space-y-3">
          <div className="text-xs font-bold uppercase tracking-wider text-sky-300">
            One-Click Companion Mod Presets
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
                  disabled={isProfileRunning || installingId !== null}
                  onClick={() => handleInstall(preset.id, preset.title)}
                  className="px-2.5 py-1.5 rounded-lg bg-sky-500/20 hover:bg-sky-500/30 disabled:opacity-40 border border-sky-400/35 text-[11px] font-semibold text-sky-300 shrink-0 cursor-pointer"
                >
                  {installingId === preset.id ? '...' : 'Install'}
                </button>
              </div>
            ))}
          </div>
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
