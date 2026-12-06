import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  Archive,
  Copy,
  Globe,
  Map as MapIcon,
  Package,
  RefreshCw,
  Save,
  Scissors,
  Trash2,
  Upload,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  InventorySlotItem,
  Profile,
  RegionFileInfo,
  RegionMapData,
  WorldDetails,
  WorldSummary,
} from '../types/launcher';

interface WorldEditorViewProps {
  activeProfile: Profile | null;
  isProfileRunning: boolean;
  onError: (msg: string) => void;
}

export function WorldEditorView({ activeProfile, isProfileRunning, onError }: WorldEditorViewProps) {
  const [worlds, setWorlds] = useState<WorldSummary[]>([]);
  const [selectedFolder, setSelectedFolder] = useState<string | null>(null);
  const [details, setDetails] = useState<WorldDetails | null>(null);
  const [subTab, setSubTab] = useState<'world' | 'player' | 'chunks'>('world');

  // Chunk Map & Pruner
  const [dimension, setDimension] = useState<'overworld' | 'nether' | 'end'>('overworld');
  const [regions, setRegions] = useState<RegionFileInfo[]>([]);
  const [selectedRegion, setSelectedRegion] = useState<RegionFileInfo | null>(null);
  const [regionMap, setRegionMap] = useState<RegionMapData | null>(null);
  const [selectedChunks, setSelectedChunks] = useState<Set<string>>(new Set());
  const [renderingMap, setRenderingMap] = useState(false);

  // Inventory slot quick edit
  const [editSlotModal, setEditSlotModal] = useState<{
    bag: 'inventory' | 'enderItems';
    slot: number;
    itemId: string;
    count: number;
  } | null>(null);

  const [importZipPath, setImportZipPath] = useState('');
  const [statusMsg, setStatusMsg] = useState('');

  const refreshWorlds = useCallback(async () => {
    if (!activeProfile) return;
    try {
      const list = await launcherApi.listWorlds(activeProfile.id);
      setWorlds(list);
      if (list.length > 0 && !list.some((w) => w.folderName === selectedFolder)) {
        setSelectedFolder(list[0].folderName);
      } else if (list.length === 0) {
        setSelectedFolder(null);
        setDetails(null);
      }
    } catch (e) {
      onError(String(e));
    }
  }, [activeProfile, selectedFolder, onError]);

  useEffect(() => {
    refreshWorlds();
  }, [activeProfile?.id]);

  useEffect(() => {
    if (!activeProfile || !selectedFolder) {
      setDetails(null);
      return;
    }
    launcherApi
      .loadWorldDetails(activeProfile.id, selectedFolder)
      .then(setDetails)
      .catch((e) => onError(String(e)));
  }, [activeProfile?.id, selectedFolder]);

  useEffect(() => {
    if (!activeProfile || !selectedFolder || subTab !== 'chunks') return;
    setSelectedChunks(new Set());
    launcherApi
      .listWorldRegions(activeProfile.id, selectedFolder, dimension)
      .then((list) => {
        setRegions(list);
        const origin = list.find((r) => r.rx === 0 && r.rz === 0) ?? list[0] ?? null;
        setSelectedRegion(origin);
      })
      .catch((e) => onError(String(e)));
  }, [activeProfile?.id, selectedFolder, dimension, subTab]);

  useEffect(() => {
    if (!activeProfile || !selectedFolder || !selectedRegion || subTab !== 'chunks') {
      setRegionMap(null);
      return;
    }
    setRenderingMap(true);
    setSelectedChunks(new Set());
    launcherApi
      .renderRegionMap(
        activeProfile.id,
        selectedFolder,
        dimension,
        selectedRegion.rx,
        selectedRegion.rz,
      )
      .then(setRegionMap)
      .catch((e) => onError(String(e)))
      .finally(() => setRenderingMap(false));
  }, [activeProfile?.id, selectedFolder, dimension, selectedRegion?.fileName, subTab]);

  if (!activeProfile) {
    return (
      <div className="p-8 text-center text-sm text-slate-400">
        Select a profile first to edit worlds and chunk regions.
      </div>
    );
  }

  const toggleChunk = (cx: number, cz: number) => {
    const key = `${cx},${cz}`;
    setSelectedChunks((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  };

  const handleSaveDetails = async () => {
    if (!details) return;
    try {
      await launcherApi.saveWorldDetails(activeProfile.id, details.folderName, details);
      setStatusMsg(`Saved level.dat & player NBT for "${details.levelName}"`);
      await refreshWorlds();
    } catch (e) {
      onError(String(e));
    }
  };

  const renderSlotGrid = (bag: 'inventory' | 'enderItems', totalSlots: number) => {
    if (!details) return null;
    const list = details.player[bag];
    const bySlot = new Map<number, InventorySlotItem>();
    list.forEach((i) => bySlot.set(i.slot, i));

    return (
      <div className="grid grid-cols-9 gap-1.5">
        {Array.from({ length: totalSlots }, (_, slot) => {
          const item = bySlot.get(slot);
          const shortName = item ? item.itemId.replace('minecraft:', '') : '';
          return (
            <button
              key={slot}
              onClick={() =>
                setEditSlotModal({
                  bag,
                  slot,
                  itemId: item?.itemId ?? 'minecraft:diamond',
                  count: item?.count ?? 1,
                })
              }
              className={`h-14 rounded-lg border p-1 flex flex-col justify-between text-left transition cursor-pointer ${
                item
                  ? 'bg-sky-500/10 border-sky-400/35 hover:border-sky-300'
                  : 'surface-subtle hover:border-slate-600'
              }`}
              title={`Slot ${slot}: ${item ? `${item.itemId} x${item.count}` : 'Empty'}`}
            >
              <span className="text-[9px] font-mono text-slate-500">{slot}</span>
              {item && (
                <>
                  <span className="text-[10px] font-mono text-slate-100 truncate w-full">
                    {shortName}
                  </span>
                  <span className="text-[10px] font-mono text-sky-300 font-bold self-end">
                    x{item.count}
                  </span>
                </>
              )}
            </button>
          );
        })}
      </div>
    );
  };

  return (
    <div className="p-6 xl:p-8 space-y-5 w-full">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">
            Rust World & Chunk Editor
          </h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Edit level.dat NBT, GameRules, Player Inventories & prune `.mca` chunks with multi-threaded decoding.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <input
            value={importZipPath}
            onChange={(e) => setImportZipPath(e.target.value)}
            placeholder="World .zip path to import..."
            className="px-3 py-2 rounded-xl surface-subtle text-xs text-white w-56"
          />
          <button
            disabled={isProfileRunning || !importZipPath.trim()}
            onClick={async () => {
              try {
                const folder = await launcherApi.importWorldZip(
                  activeProfile.id,
                  importZipPath.trim(),
                );
                setImportZipPath('');
                setStatusMsg(`Imported world into saves/${folder}`);
                await refreshWorlds();
                setSelectedFolder(folder);
              } catch (e) {
                onError(String(e));
              }
            }}
            className="px-3.5 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-200 hover:border-sky-400/40 disabled:opacity-40 flex items-center gap-1.5 cursor-pointer"
          >
            <Upload className="w-3.5 h-3.5 text-sky-400" />
            Import ZIP
          </button>
          <button
            onClick={refreshWorlds}
            className="p-2 rounded-xl surface-subtle text-slate-300 hover:text-sky-300 cursor-pointer"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
      </div>

      {isProfileRunning && (
        <div className="px-4 py-3 rounded-xl bg-amber-500/15 border border-amber-400/40 text-amber-200 text-xs flex items-center gap-2.5">
          <AlertTriangle className="w-4 h-4 text-amber-300 shrink-0" />
          <span>
            Stop all running instances of <strong>{activeProfile.name}</strong> before saving NBT, pruning chunks, importing, or deleting worlds.
          </span>
        </div>
      )}

      {statusMsg && (
        <div className="px-4 py-2 rounded-xl bg-emerald-500/15 border border-emerald-500/30 text-xs text-emerald-300">
          {statusMsg}
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        {/* Worlds List */}
        <div className="lg:col-span-4 glass-card rounded-2xl p-4 space-y-3">
          <div className="text-xs font-bold uppercase tracking-wider text-slate-400">
            Saves ({worlds.length})
          </div>
          {worlds.length === 0 ? (
            <div className="py-10 text-center text-xs text-slate-500">
              No singleplayer worlds found in {activeProfile.name}/saves.
            </div>
          ) : (
            <div className="space-y-2 max-h-[calc(100vh-220px)] min-h-[340px] overflow-y-auto pr-1">
              {worlds.map((w) => {
                const selected = w.folderName === selectedFolder;
                return (
                  <div
                    key={w.folderName}
                    onClick={() => setSelectedFolder(w.folderName)}
                    className={`p-3 rounded-xl border transition cursor-pointer space-y-2 ${
                      selected
                        ? 'bg-sky-500/15 border-sky-400/45'
                        : 'surface-subtle hover:border-slate-600'
                    }`}
                  >
                    <div className="flex items-center gap-3">
                      {w.iconDataUrl ? (
                        <img
                          src={w.iconDataUrl}
                          alt={w.levelName}
                          className="w-11 h-11 rounded-lg object-cover shrink-0 border border-slate-700"
                        />
                      ) : (
                        <div className="w-11 h-11 rounded-lg bg-slate-800 flex items-center justify-center shrink-0">
                          <Globe className="w-5 h-5 text-slate-500" />
                        </div>
                      )}
                      <div className="min-w-0 flex-1">
                        <div className="text-xs font-bold text-white truncate">{w.levelName}</div>
                        <div className="text-[11px] font-mono text-slate-400 truncate">
                          {w.folderName} • {(w.sizeBytes / 1_048_576).toFixed(1)} MB
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center justify-end gap-1.5">
                      <button
                        onClick={async (e) => {
                          e.stopPropagation();
                          try {
                            const zip = await launcherApi.backupWorld(
                              activeProfile.id,
                              w.folderName,
                            );
                            setStatusMsg(`World backup created: ${zip}`);
                          } catch (err) {
                            onError(String(err));
                          }
                        }}
                        className="px-2 py-1 rounded bg-slate-800 hover:bg-slate-700 text-[10px] text-slate-200 flex items-center gap-1 cursor-pointer"
                      >
                        <Archive className="w-3 h-3 text-sky-400" />
                        Backup
                      </button>
                      <button
                        onClick={async (e) => {
                          e.stopPropagation();
                          try {
                            const cloned = await launcherApi.cloneWorld(
                              activeProfile.id,
                              w.folderName,
                              `${w.levelName} Copy`,
                            );
                            setStatusMsg(`Cloned world to saves/${cloned}`);
                            await refreshWorlds();
                          } catch (err) {
                            onError(String(err));
                          }
                        }}
                        className="px-2 py-1 rounded bg-slate-800 hover:bg-slate-700 text-[10px] text-slate-200 flex items-center gap-1 cursor-pointer"
                      >
                        <Copy className="w-3 h-3" />
                        Clone
                      </button>
                      <button
                        disabled={isProfileRunning}
                        onClick={async (e) => {
                          e.stopPropagation();
                          try {
                            await launcherApi.deleteWorld(activeProfile.id, w.folderName);
                            await refreshWorlds();
                          } catch (err) {
                            onError(String(err));
                          }
                        }}
                        className="p-1 rounded bg-slate-800 disabled:opacity-40 hover:text-rose-400 text-slate-400 cursor-pointer"
                      >
                        <Trash2 className="w-3 h-3" />
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Editor Panel */}
        <div className="lg:col-span-8 glass-card rounded-2xl p-5 space-y-4">
          {!details ? (
            <div className="py-20 text-center text-sm text-slate-400">
              Select a world on the left to inspect its NBT, Player Inventory, or 2D Chunk Map.
            </div>
          ) : (
            <>
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-800 pb-3">
                <div className="flex gap-1.5">
                  {(
                    [
                      ['world', 'World & GameRules', Globe],
                      ['player', 'Player & Inventory', Package],
                      ['chunks', '2D Chunk Map & Pruner', MapIcon],
                    ] as const
                  ).map(([id, label, Icon]) => (
                    <button
                      key={id}
                      onClick={() => setSubTab(id)}
                      className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold flex items-center gap-1.5 border cursor-pointer ${
                        subTab === id
                          ? 'bg-sky-500/20 border-sky-400/45 text-sky-300'
                          : 'surface-subtle text-slate-400 hover:text-white'
                      }`}
                    >
                      <Icon className="w-3.5 h-3.5" />
                      {label}
                    </button>
                  ))}
                </div>

                {subTab !== 'chunks' && (
                  <button
                    disabled={isProfileRunning}
                    onClick={handleSaveDetails}
                    className="px-4 py-1.5 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-40 text-slate-950 font-bold text-xs flex items-center gap-1.5 cursor-pointer"
                  >
                    <Save className="w-3.5 h-3.5" />
                    Save NBT Changes
                  </button>
                )}
              </div>

              {/* World & GameRules */}
              {subTab === 'world' && (
                <div className="space-y-4 max-h-[calc(100vh-240px)] min-h-[340px] overflow-y-auto pr-1">
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                    <div className="space-y-1">
                      <label className="text-slate-300 font-semibold">World Name</label>
                      <input
                        value={details.levelName}
                        onChange={(e) => setDetails({ ...details, levelName: e.target.value })}
                        className="w-full px-3 py-2 rounded-xl surface-subtle text-white"
                      />
                    </div>
                    <div className="space-y-1">
                      <label className="text-slate-300 font-semibold">World Seed</label>
                      <input
                        value={details.seed}
                        onChange={(e) => setDetails({ ...details, seed: e.target.value })}
                        className="w-full px-3 py-2 rounded-xl surface-subtle font-mono text-white"
                      />
                    </div>
                    <div className="space-y-1">
                      <label className="text-slate-300 font-semibold">Default GameMode</label>
                      <select
                        value={details.gameType}
                        onChange={(e) =>
                          setDetails({ ...details, gameType: Number(e.target.value) })
                        }
                        className="w-full px-3 py-2 rounded-xl bg-[#080D18] border border-slate-800 text-white"
                      >
                        <option value={0}>Survival (0)</option>
                        <option value={1}>Creative (1)</option>
                        <option value={2}>Adventure (2)</option>
                        <option value={3}>Spectator (3)</option>
                      </select>
                    </div>
                    <div className="space-y-1">
                      <label className="text-slate-300 font-semibold">Difficulty</label>
                      <select
                        value={details.difficulty}
                        onChange={(e) =>
                          setDetails({ ...details, difficulty: Number(e.target.value) })
                        }
                        className="w-full px-3 py-2 rounded-xl bg-[#080D18] border border-slate-800 text-white"
                      >
                        <option value={0}>Peaceful (0)</option>
                        <option value={1}>Easy (1)</option>
                        <option value={2}>Normal (2)</option>
                        <option value={3}>Hard (3)</option>
                      </select>
                    </div>
                  </div>

                  <div className="flex flex-wrap gap-3 text-xs">
                    {[
                      ['hardcore', 'Hardcore'],
                      ['allowCommands', 'Allow Cheats'],
                      ['raining', 'Raining'],
                      ['thundering', 'Thundering'],
                    ].map(([key, label]) => (
                      <label
                        key={key}
                        className="surface-subtle px-3 py-2 rounded-xl flex items-center gap-2 cursor-pointer"
                      >
                        <input
                          type="checkbox"
                          checked={Boolean(details[key as keyof WorldDetails])}
                          onChange={(e) =>
                            setDetails({ ...details, [key]: e.target.checked })
                          }
                          className="accent-sky-400"
                        />
                        <span className="text-slate-200">{label}</span>
                      </label>
                    ))}
                  </div>

                  <div className="grid grid-cols-3 gap-2.5 text-xs">
                    <div className="space-y-1">
                      <label className="text-slate-400">Spawn X</label>
                      <input
                        type="number"
                        value={details.spawnX}
                        onChange={(e) => setDetails({ ...details, spawnX: Number(e.target.value) })}
                        className="w-full px-3 py-1.5 rounded-lg surface-subtle font-mono text-white"
                      />
                    </div>
                    <div className="space-y-1">
                      <label className="text-slate-400">Spawn Y</label>
                      <input
                        type="number"
                        value={details.spawnY}
                        onChange={(e) => setDetails({ ...details, spawnY: Number(e.target.value) })}
                        className="w-full px-3 py-1.5 rounded-lg surface-subtle font-mono text-white"
                      />
                    </div>
                    <div className="space-y-1">
                      <label className="text-slate-400">Spawn Z</label>
                      <input
                        type="number"
                        value={details.spawnZ}
                        onChange={(e) => setDetails({ ...details, spawnZ: Number(e.target.value) })}
                        className="w-full px-3 py-1.5 rounded-lg surface-subtle font-mono text-white"
                      />
                    </div>
                  </div>

                  {/* GameRules */}
                  <div className="space-y-2 pt-2 border-t border-slate-800">
                    <div className="text-xs font-bold text-sky-300 uppercase tracking-wider">
                      GameRules ({Object.keys(details.gameRules).length})
                    </div>
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                      {Object.entries(details.gameRules)
                        .sort(([a], [b]) => a.localeCompare(b))
                        .map(([rule, val]) => (
                          <div
                            key={rule}
                            className="surface-subtle rounded-lg px-3 py-1.5 flex items-center justify-between gap-2 text-xs"
                          >
                            <span className="font-mono text-slate-300 truncate">{rule}</span>
                            {val === 'true' || val === 'false' ? (
                              <input
                                type="checkbox"
                                checked={val === 'true'}
                                onChange={(e) =>
                                  setDetails({
                                    ...details,
                                    gameRules: {
                                      ...details.gameRules,
                                      [rule]: e.target.checked ? 'true' : 'false',
                                    },
                                  })
                                }
                                className="accent-sky-400"
                              />
                            ) : (
                              <input
                                value={val}
                                onChange={(e) =>
                                  setDetails({
                                    ...details,
                                    gameRules: { ...details.gameRules, [rule]: e.target.value },
                                  })
                                }
                                className="w-20 px-2 py-0.5 rounded bg-slate-900 border border-slate-700 font-mono text-white text-right"
                              />
                            )}
                          </div>
                        ))}
                    </div>
                  </div>
                </div>
              )}

              {/* Player & Inventory */}
              {subTab === 'player' && (
                <div className="space-y-4 max-h-[calc(100vh-240px)] min-h-[340px] overflow-y-auto pr-1">
                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-xs">
                    {[
                      ['posX', 'Pos X'],
                      ['posY', 'Pos Y'],
                      ['posZ', 'Pos Z'],
                      ['xpLevel', 'XP Level'],
                      ['health', 'Health'],
                      ['foodLevel', 'Hunger'],
                    ].map(([field, label]) => (
                      <div key={field} className="space-y-1">
                        <label className="text-slate-400">{label}</label>
                        <input
                          type="number"
                          value={Number(details.player[field as keyof typeof details.player] ?? 0)}
                          onChange={(e) =>
                            setDetails({
                              ...details,
                              player: { ...details.player, [field]: Number(e.target.value) },
                            })
                          }
                          className="w-full px-2.5 py-1.5 rounded-lg surface-subtle font-mono text-white"
                        />
                      </div>
                    ))}
                  </div>

                  <div className="space-y-2">
                    <div className="text-xs font-bold text-sky-300 uppercase tracking-wider">
                      Inventory (Click any slot to edit or clear)
                    </div>
                    {renderSlotGrid('inventory', 36)}
                  </div>

                  <div className="space-y-2">
                    <div className="text-xs font-bold text-sky-300 uppercase tracking-wider">
                      Ender Chest
                    </div>
                    {renderSlotGrid('enderItems', 27)}
                  </div>
                </div>
              )}

              {/* 2D Overhead Chunk Map & Pruner */}
              {subTab === 'chunks' && (
                <div className="space-y-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      {(['overworld', 'nether', 'end'] as const).map((dim) => (
                        <button
                          key={dim}
                          onClick={() => setDimension(dim)}
                          className={`px-3 py-1 rounded-lg text-xs font-semibold capitalize cursor-pointer ${
                            dimension === dim
                              ? 'bg-sky-500/20 text-sky-300 border border-sky-400/40'
                              : 'surface-subtle text-slate-400'
                          }`}
                        >
                          {dim}
                        </button>
                      ))}

                      <select
                        value={selectedRegion?.fileName ?? ''}
                        onChange={(e) =>
                          setSelectedRegion(
                            regions.find((r) => r.fileName === e.target.value) ?? null,
                          )
                        }
                        className="px-3 py-1.5 rounded-xl bg-[#080D18] border border-slate-800 text-xs font-mono text-white"
                      >
                        {regions.map((r) => (
                          <option key={r.fileName} value={r.fileName}>
                            {r.fileName} ({(r.sizeBytes / 1024).toFixed(0)} KB)
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="flex items-center gap-2">
                      {selectedChunks.size > 0 && (
                        <button
                          onClick={() => setSelectedChunks(new Set())}
                          className="px-2.5 py-1.5 rounded-lg surface-subtle text-xs text-slate-300 cursor-pointer"
                        >
                          Clear ({selectedChunks.size})
                        </button>
                      )}
                      <button
                        disabled={isProfileRunning || selectedChunks.size === 0 || !selectedRegion}
                        onClick={async () => {
                          if (!selectedRegion) return;
                          const coords: [number, number][] = Array.from(selectedChunks).map((k) => {
                            const [cx, cz] = k.split(',').map(Number);
                            return [cx, cz];
                          });
                          try {
                            const pruned = await launcherApi.pruneRegionChunks(
                              activeProfile.id,
                              details.folderName,
                              dimension,
                              selectedRegion.rx,
                              selectedRegion.rz,
                              coords,
                            );
                            setStatusMsg(
                              `Pruned ${pruned} chunk(s) from ${selectedRegion.fileName} (saved .mca.bak safety copy)`,
                            );
                            const updated = await launcherApi.renderRegionMap(
                              activeProfile.id,
                              details.folderName,
                              dimension,
                              selectedRegion.rx,
                              selectedRegion.rz,
                            );
                            setRegionMap(updated);
                            setSelectedChunks(new Set());
                          } catch (e) {
                            onError(String(e));
                          }
                        }}
                        className="px-3.5 py-1.5 rounded-xl bg-rose-500 hover:bg-rose-400 disabled:opacity-40 text-white font-semibold text-xs flex items-center gap-1.5 cursor-pointer"
                      >
                        <Scissors className="w-3.5 h-3.5" />
                        Prune Selected ({selectedChunks.size})
                      </button>
                    </div>
                  </div>

                  <div className="flex flex-col lg:flex-row gap-5 items-start">
                    <div className="relative w-full max-w-[680px] aspect-square bg-[#050812] rounded-xl border border-slate-700 overflow-hidden shrink-0 select-none">
                      {renderingMap ? (
                        <div className="w-full h-full flex items-center justify-center text-xs text-slate-400">
                          Decoding 32×32 chunks in parallel with Rust...
                        </div>
                      ) : regionMap ? (
                        <>
                          <img
                            src={regionMap.imageDataUrl}
                            alt="Region map"
                            className="w-full h-full pixelated pointer-events-none"
                          />
                          <div
                            className="absolute inset-0 grid"
                            style={{
                              gridTemplateColumns: 'repeat(32, minmax(0, 1fr))',
                              gridTemplateRows: 'repeat(32, minmax(0, 1fr))',
                            }}
                          >
                            {Array.from({ length: 1024 }, (_, idx) => {
                              const cx = idx % 32;
                              const cz = Math.floor(idx / 32);
                              const pop = regionMap.populatedChunks[idx];
                              const sel = selectedChunks.has(`${cx},${cz}`);
                              return (
                                <div
                                  key={idx}
                                  onClick={() => pop && toggleChunk(cx, cz)}
                                  title={`Chunk (${selectedRegion!.rx * 32 + cx}, ${selectedRegion!.rz * 32 + cz})`}
                                  className={`border border-white/5 ${
                                    sel
                                      ? 'bg-rose-500/60 ring-1 ring-rose-300'
                                      : pop
                                      ? 'hover:bg-sky-400/35 cursor-pointer'
                                      : ''
                                  }`}
                                />
                              );
                            })}
                          </div>
                        </>
                      ) : (
                        <div className="w-full h-full flex items-center justify-center text-xs text-slate-500">
                          No region files found in this dimension.
                        </div>
                      )}
                    </div>

                    <div className="text-xs text-slate-400 space-y-2">
                      <div className="text-white font-semibold">
                        Click chunks on the 32×32 region grid to select them for pruning.
                      </div>
                      <p>
                        Pruned chunks are cleanly removed from the `.mca` file and repacked so Minecraft regenerates fresh terrain next time you explore them.
                      </p>
                      {regionMap && (
                        <div className="font-mono text-sky-300">
                          Populated chunks: {regionMap.populatedCount} / 1024
                        </div>
                      )}
                    </div>
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      </div>

      {/* Slot Edit Modal */}
      {editSlotModal && details && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="glass-card rounded-2xl w-full max-w-sm p-5 space-y-4">
            <h3 className="font-display font-bold text-white text-sm">
              Edit Slot {editSlotModal.slot}
            </h3>
            <div className="space-y-2 text-xs">
              <label className="text-slate-300 font-semibold">Item ID</label>
              <input
                value={editSlotModal.itemId}
                onChange={(e) =>
                  setEditSlotModal({ ...editSlotModal, itemId: e.target.value })
                }
                className="w-full px-3 py-2 rounded-xl surface-subtle font-mono text-white"
              />
              <label className="text-slate-300 font-semibold block pt-1">Count</label>
              <input
                type="number"
                min={0}
                max={99}
                value={editSlotModal.count}
                onChange={(e) =>
                  setEditSlotModal({ ...editSlotModal, count: Number(e.target.value) })
                }
                className="w-full px-3 py-2 rounded-xl surface-subtle font-mono text-white"
              />
            </div>
            <div className="flex justify-between pt-2">
              <button
                onClick={() => {
                  const filtered = details.player[editSlotModal.bag].filter(
                    (i) => i.slot !== editSlotModal.slot,
                  );
                  setDetails({
                    ...details,
                    player: { ...details.player, [editSlotModal.bag]: filtered },
                  });
                  setEditSlotModal(null);
                }}
                className="px-3 py-1.5 rounded-lg bg-rose-500/20 text-rose-300 text-xs font-semibold cursor-pointer"
              >
                Clear Slot
              </button>
              <div className="flex gap-2">
                <button
                  onClick={() => setEditSlotModal(null)}
                  className="px-3 py-1.5 rounded-lg surface-subtle text-xs text-slate-300 cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  onClick={() => {
                    const rest = details.player[editSlotModal.bag].filter(
                      (i) => i.slot !== editSlotModal.slot,
                    );
                    if (editSlotModal.count > 0 && editSlotModal.itemId.trim()) {
                      rest.push({
                        slot: editSlotModal.slot,
                        itemId: editSlotModal.itemId.trim(),
                        count: editSlotModal.count,
                      });
                    }
                    setDetails({
                      ...details,
                      player: { ...details.player, [editSlotModal.bag]: rest },
                    });
                    setEditSlotModal(null);
                  }}
                  className="px-4 py-1.5 rounded-lg bg-sky-500 text-slate-950 font-bold text-xs cursor-pointer"
                >
                  Set Item
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
