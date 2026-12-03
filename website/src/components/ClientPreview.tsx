import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { Sliders, Sparkles, LayoutGrid, ArrowUpRight } from 'lucide-react';
import { CosmeticCatalogItem } from '../api';
import { CapeThumbnail, RARITY_COLORS } from './CapePreview';

export const SHOWCASE_CAPES: CosmeticCatalogItem[] = [
  {
    id: '2011',
    displayName: 'Minecon 2011',
    type: 'CAPE',
    rarity: 'LEGENDARY',
    basePrice: 1200,
    requiresPremium: false,
    isAnimated: false,
    description: 'Classic red creeper emblem from Minecon 2011.',
    icon: '🎟',
    capeTexture: '/assets/capes/2011.png',
  },
  {
    id: 'aurora_cape',
    displayName: 'Aurora Cape',
    type: 'CAPE',
    rarity: 'EPIC',
    basePrice: 900,
    requiresPremium: false,
    isAnimated: false,
    description: 'Polar night cyan & emerald ribbons with star dust.',
    icon: '✦',
    capeTexture: '/assets/capes/aurora_cape.png',
  },
  {
    id: 'galaxy',
    displayName: 'Galaxy Cape',
    type: 'CAPE',
    rarity: 'EPIC',
    basePrice: 950,
    requiresPremium: false,
    isAnimated: false,
    description: 'Deep space nebula and distant star clusters.',
    icon: '🌌',
    capeTexture: '/assets/capes/galaxy.png',
  },
  {
    id: 'black_sword',
    displayName: 'Black Sword',
    type: 'CAPE',
    rarity: 'EPIC',
    basePrice: 850,
    requiresPremium: false,
    isAnimated: false,
    description: 'Obsidian blade crest designed for PvP mains.',
    icon: '⚔',
    capeTexture: '/assets/capes/black_sword.png',
  },
  {
    id: 'dark_gold',
    displayName: 'Dark Gold',
    type: 'CAPE',
    rarity: 'EPIC',
    basePrice: 900,
    requiresPremium: false,
    isAnimated: false,
    description: 'Brushed dark slate trim inlaid with gilded gold.',
    icon: '✦',
    capeTexture: '/assets/capes/dark_gold.png',
  },
  {
    id: '1mill',
    displayName: '1 Million',
    type: 'CAPE',
    rarity: 'LEGENDARY',
    basePrice: 1200,
    requiresPremium: false,
    isAnimated: false,
    description: 'Golden-trimmed legacy milestone cape.',
    icon: '🎟',
    capeTexture: '/assets/capes/1mill.png',
  },
];

interface DemoModule {
  id: string;
  name: string;
  category: string;
  keybind?: string;
  defaultOn: boolean;
}

const DEMO_MODULES: DemoModule[] = [
  { id: 'perf', name: 'Performance Engine 2.0', category: 'Render', defaultOn: true },
  { id: 'mobcap', name: 'Mob Cap & Spheres', category: 'Technical', keybind: "'", defaultOn: true },
  { id: 'mount', name: 'Mount Inspector', category: 'Survival', defaultOn: true },
  { id: 'freelook', name: 'Freelook', category: 'Player', keybind: 'V', defaultOn: false },
  { id: 'fullbright', name: 'Fullbright', category: 'Visual', defaultOn: true },
  { id: 'sprint', name: 'Toggle Sprint', category: 'Movement', defaultOn: true },
];

type PreviewTab = 'modules' | 'capes' | 'hud';

export const ClientPreview: React.FC = () => {
  const [tab, setTab] = useState<PreviewTab>('modules');
  const [enabledModules, setEnabledModules] = useState<Record<string, boolean>>(() =>
    Object.fromEntries(DEMO_MODULES.map((m) => [m.id, m.defaultOn]))
  );
  const [selectedCapeId, setSelectedCapeId] = useState<string>('aurora_cape');
  const [hudWidgets, setHudWidgets] = useState<Record<string, boolean>>({
    fps: true,
    cps: true,
    coords: true,
    mobcap: true,
  });

  const toggleModule = (id: string) => {
    setEnabledModules((prev) => ({ ...prev, [id]: !prev[id] }));
  };

  const toggleHud = (id: string) => {
    setHudWidgets((prev) => ({ ...prev, [id]: !prev[id] }));
  };

  const activeCount = Object.values(enabledModules).filter(Boolean).length;
  const selectedCape = SHOWCASE_CAPES.find((c) => c.id === selectedCapeId) || SHOWCASE_CAPES[0];
  const selectedRarityColor = RARITY_COLORS[selectedCape.rarity] || '#94A3B8';

  return (
    <div className="rounded-xl bg-[#0B1120]/95 border border-slate-700/70 shadow-[0_20px_50px_-15px_rgba(2,6,23,0.9)] overflow-hidden backdrop-blur-md">
      {/* Window Titlebar */}
      <div className="px-4 py-2.5 bg-[#0F172A]/95 border-b border-slate-800 flex items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <img src="/assets/brand/logo.png" alt="" className="w-4 h-4 rounded-sm" />
          <span className="font-display font-bold text-xs tracking-wide text-slate-100">STAR CLIENT</span>
          <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-slate-800 text-sky-300 border border-slate-700/80">
            v0.15
          </span>
        </div>

        <div className="flex items-center gap-2 text-[11px] font-mono text-slate-400">
          <span className="hidden sm:inline">MC 26.2</span>
          <span className="px-1.5 py-0.5 rounded bg-slate-900 border border-slate-700/80 text-slate-300">
            RSHIFT
          </span>
        </div>
      </div>

      {/* Tab Bar */}
      <div className="px-3 pt-2.5 pb-2 bg-[#090E1B] border-b border-slate-800/80 flex items-center justify-between gap-2">
        <div className="flex items-center gap-1">
          {[
            { id: 'modules' as PreviewTab, label: 'Modules', icon: Sliders },
            { id: 'capes' as PreviewTab, label: 'Capes', icon: Sparkles },
            { id: 'hud' as PreviewTab, label: 'HUD', icon: LayoutGrid },
          ].map((t) => {
            const Icon = t.icon;
            const active = tab === t.id;
            return (
              <button
                key={t.id}
                type="button"
                onClick={() => setTab(t.id)}
                className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold transition ${
                  active
                    ? 'bg-sky-500/15 text-sky-300 border border-sky-400/35'
                    : 'text-slate-400 hover:text-slate-200 border border-transparent hover:bg-slate-800/50'
                }`}
              >
                <Icon className="w-3.5 h-3.5" />
                <span>{t.label}</span>
              </button>
            );
          })}
        </div>

        <span className="text-[11px] font-mono text-amber-300 bg-amber-500/10 border border-amber-400/25 px-2 py-0.5 rounded-md">
          🪙 2,450
        </span>
      </div>

      {/* Tab Content */}
      <div className="p-4 min-h-[270px] flex flex-col justify-between">
        {tab === 'modules' && (
          <div className="space-y-3">
            <div className="flex items-center justify-between text-[11px] text-slate-400">
              <span>ClickGUI Preview · Toggle modules</span>
              <span className="font-mono text-sky-300">{activeCount}/129 active</span>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
              {DEMO_MODULES.map((mod) => {
                const on = Boolean(enabledModules[mod.id]);
                return (
                  <button
                    key={mod.id}
                    type="button"
                    onClick={() => toggleModule(mod.id)}
                    className={`text-left p-2.5 rounded-lg border transition flex items-center justify-between gap-2 ${
                      on
                        ? 'bg-sky-500/10 border-sky-400/40 text-white'
                        : 'bg-slate-900/70 border-slate-800 text-slate-400 hover:border-slate-700'
                    }`}
                  >
                    <div className="min-w-0">
                      <div className="text-xs font-semibold truncate">{mod.name}</div>
                      <div className="text-[10px] text-slate-400 flex items-center gap-1.5 mt-0.5">
                        <span>{mod.category}</span>
                        {mod.keybind && (
                          <span className="font-mono px-1 rounded bg-slate-800 text-slate-300">[{mod.keybind}]</span>
                        )}
                      </div>
                    </div>

                    <span
                      className={`w-8 h-4.5 rounded-full p-0.5 transition flex items-center shrink-0 ${
                        on ? 'bg-sky-400 justify-end' : 'bg-slate-700 justify-start'
                      }`}
                    >
                      <span className="w-3.5 h-3.5 rounded-full bg-slate-950 block" />
                    </span>
                  </button>
                );
              })}
            </div>

            <div className="pt-1 flex items-center justify-between text-[11px] text-slate-500">
              <span>Configs auto-save to profile</span>
              <span className="font-mono text-slate-400">STAR-PROFILE sync ready</span>
            </div>
          </div>
        )}

        {tab === 'capes' && (
          <div className="grid grid-cols-1 sm:grid-cols-12 gap-3.5 items-stretch">
            <div className="sm:col-span-7 grid grid-cols-3 gap-2">
              {SHOWCASE_CAPES.map((cape) => {
                const selected = cape.id === selectedCape.id;
                return (
                  <button
                    key={cape.id}
                    type="button"
                    onClick={() => setSelectedCapeId(cape.id)}
                    className={`p-2 rounded-lg border flex flex-col items-center gap-1.5 transition ${
                      selected
                        ? 'bg-slate-800/80 border-amber-400/60 shadow-[0_0_16px_rgba(245,184,46,0.14)]'
                        : 'bg-slate-900/70 border-slate-800 hover:border-slate-700'
                    }`}
                  >
                    <CapeThumbnail item={cape} size="sm" />
                    <span className="text-[10px] font-semibold text-slate-200 truncate w-full text-center">
                      {cape.displayName}
                    </span>
                  </button>
                );
              })}
            </div>

            <div className="sm:col-span-5 rounded-lg bg-[#080D18] border border-slate-800 p-3 flex flex-col items-center justify-between text-center">
              <div className="space-y-1">
                <span
                  className="text-[9px] font-mono font-bold px-1.5 py-0.5 rounded uppercase"
                  style={{ color: selectedRarityColor, backgroundColor: `${selectedRarityColor}20` }}
                >
                  {selectedCape.rarity}
                </span>
                <div className="font-display font-bold text-sm text-white">{selectedCape.displayName}</div>
              </div>

              <div className="my-2">
                <CapeThumbnail item={selectedCape} size="lg" />
              </div>

              <div className="w-full space-y-2">
                <div className="text-xs font-bold text-amber-300">🪙 {selectedCape.basePrice.toLocaleString()}</div>
                <Link
                  to="/store"
                  className="w-full inline-flex items-center justify-center gap-1 py-1.5 rounded-md bg-amber-400/15 hover:bg-amber-400/25 border border-amber-400/40 text-amber-200 text-[11px] font-semibold transition"
                >
                  <span>View in Store</span>
                  <ArrowUpRight className="w-3 h-3" />
                </Link>
              </div>
            </div>
          </div>
        )}

        {tab === 'hud' && (
          <div className="space-y-3">
            <div className="flex items-center justify-between text-[11px] text-slate-400">
              <span>Live HUD Editor · Toggle overlays</span>
              <span className="font-mono text-sky-300">32 widgets supported</span>
            </div>

            <div className="relative h-44 rounded-lg overflow-hidden border border-slate-800 bg-[#070B14]">
              <img
                src="/assets/brand/hero-bg.png"
                alt=""
                className="absolute inset-0 w-full h-full object-cover opacity-45"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-[#070B14]/85 via-[#070B14]/35 to-[#070B14]/70" />

              {hudWidgets.fps && (
                <div className="absolute top-2.5 left-2.5 px-2.5 py-1 rounded bg-slate-950/85 border border-sky-400/40 font-mono text-[11px] text-white">
                  <span className="text-sky-400">FPS</span> 482
                </div>
              )}
              {hudWidgets.cps && (
                <div className="absolute top-2.5 right-2.5 px-2.5 py-1 rounded bg-slate-950/85 border border-slate-700 font-mono text-[11px] text-white">
                  <span className="text-sky-400">CPS</span> 12 | 8
                </div>
              )}
              {hudWidgets.coords && (
                <div className="absolute bottom-2.5 left-2.5 px-2.5 py-1 rounded bg-slate-950/85 border border-slate-700 font-mono text-[11px] text-slate-200">
                  XYZ 248, 64, -112
                </div>
              )}
              {hudWidgets.mobcap && (
                <div className="absolute bottom-2.5 right-2.5 px-2.5 py-1 rounded bg-slate-950/85 border border-amber-400/40 font-mono text-[11px] text-amber-200">
                  HOSTILE 41/70
                </div>
              )}
            </div>

            <div className="flex flex-wrap gap-1.5">
              {[
                { key: 'fps', label: 'FPS' },
                { key: 'cps', label: 'CPS' },
                { key: 'coords', label: 'Coordinates' },
                { key: 'mobcap', label: 'Mob Cap' },
              ].map((w) => {
                const active = Boolean(hudWidgets[w.key]);
                return (
                  <button
                    key={w.key}
                    type="button"
                    onClick={() => toggleHud(w.key)}
                    className={`px-2.5 py-1 rounded-md text-[11px] font-medium border transition ${
                      active
                        ? 'bg-sky-500/15 text-sky-300 border-sky-400/40'
                        : 'bg-slate-900 text-slate-400 border-slate-800 hover:text-white'
                    }`}
                  >
                    {w.label}
                  </button>
                );
              })}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
