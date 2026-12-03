import React, { useEffect, useState } from 'react';
import { Download, Check, Copy, ShieldCheck, Cpu, FolderOpen, HelpCircle } from 'lucide-react';
import { apiFetch } from '../api';
import { useAuth } from '../context/AuthContext';

interface ReleaseInfo {
  id: number;
  version: string;
  mc_version: string;
  loader: string;
  java_version: string;
  file_name: string;
  file_size: number;
  sha256: string;
  is_latest: number;
  download_count: number;
  notes: string;
  created_at: string;
}

const LAUNCHER_GUIDES: Record<string, { title: string; steps: string[] }> = {
  fabric: {
    title: 'Vanilla Launcher + Fabric',
    steps: [
      'Install Fabric Loader (0.19.5+) for Minecraft 26.2 from fabricmc.net.',
      'Download Fabric API for Minecraft 26.2 and place it in your .minecraft/mods folder.',
      'Download StarClient-0.15-mc26.2.jar above and copy it into .minecraft/mods.',
      'Launch Minecraft with the Fabric 26.2 profile (Java 25) and press Right Shift in-game to open ClickGUI!',
    ],
  },
  modrinth: {
    title: 'Modrinth App',
    steps: [
      'Create a new Fabric instance for Minecraft 26.2 in Modrinth App.',
      'Install Fabric API from the Modrinth mod search inside that instance.',
      'Click "Open Folder" → open the mods/ directory and drop StarClient-0.15-mc26.2.jar inside.',
      'Hit Play! Star Client loads natively alongside Sodium, Lithium, or your other Fabric mods.',
    ],
  },
  prism: {
    title: 'Prism Launcher',
    steps: [
      'Add a new Minecraft 26.2 instance with Fabric Loader enabled (ensure Java 25 is selected in Instance Settings).',
      'Go to Edit → Mods → Download Mods and add Fabric API.',
      'Click "Add file" and choose the downloaded StarClient JAR.',
      'Launch and press Right Shift to customize all 129 modules and your HUD!',
    ],
  },
};

function formatBytes(bytes: number): string {
  if (!bytes) return 'Ready to build';
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export const DownloadPage: React.FC = () => {
  const { pushToast } = useAuth();
  const [releases, setReleases] = useState<ReleaseInfo[]>([]);
  const [launcherTab, setLauncherTab] = useState<'fabric' | 'modrinth' | 'prism'>('fabric');
  const [copiedSha, setCopiedSha] = useState(false);

  useEffect(() => {
    apiFetch<{ releases: ReleaseInfo[] }>('/api/releases')
      .then((d) => setReleases(d.releases || []))
      .catch(() => {});
  }, []);

  const latest = releases[0];

  const copySha = () => {
    if (!latest?.sha256) return;
    navigator.clipboard.writeText(latest.sha256);
    setCopiedSha(true);
    pushToast('SHA-256 checksum copied to clipboard!', 'info');
    setTimeout(() => setCopiedSha(false), 2000);
  };

  return (
    <div className="max-w-5xl mx-auto px-4 sm:px-6 py-12 space-y-10">
      <div className="text-center max-w-2xl mx-auto">
        <span className="text-xs font-bold uppercase tracking-widest text-sky-400">Official Releases</span>
        <h1 className="text-3xl sm:text-5xl font-black text-white mt-2">Download Star Client</h1>
        <p className="text-slate-400 mt-3 text-sm sm:text-base">
          Drop-in Fabric mod for Minecraft 26.2 &amp; Java 25. Free forever with full module access.
        </p>
      </div>

      {/* Primary Download Card */}
      <div className="glass-card rounded-3xl p-7 sm:p-9 border-sky-400/35 bg-gradient-to-br from-slate-900/95 via-slate-900/85 to-sky-950/40">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6">
          <div className="space-y-3">
            <div className="flex flex-wrap items-center gap-2">
              <span className="px-3 py-1 rounded-full bg-emerald-500/20 text-emerald-300 border border-emerald-400/40 text-xs font-bold">
                LATEST STABLE
              </span>
              <span className="px-2.5 py-1 rounded-lg bg-slate-800 text-sky-300 font-mono text-xs font-bold">
                {latest?.version || 'v0.15'}
              </span>
              <span className="px-2.5 py-1 rounded-lg bg-slate-800 text-slate-300 text-xs">
                MC {latest?.mc_version || '26.2'}
              </span>
              <span className="px-2.5 py-1 rounded-lg bg-slate-800 text-amber-300 text-xs">
                {latest?.java_version || 'Java 25'}
              </span>
            </div>

            <h2 className="text-2xl sm:text-3xl font-black text-white">
              {latest?.file_name || 'StarClient-0.15-mc26.2.jar'}
            </h2>
            <p className="text-sm text-slate-300 max-w-xl leading-relaxed">
              {latest?.notes ||
                'Includes 129 modules, 32 HUD widgets, Performance Engine 2.0, Star Coins Cosmetics Studio, and live Website Store Sync.'}
            </p>

            <div className="flex flex-wrap items-center gap-4 text-xs text-slate-400 pt-1">
              <span className="inline-flex items-center gap-1.5">
                <FolderOpen className="w-3.5 h-3.5 text-sky-400" />
                Size: <strong className="text-slate-200">{formatBytes(latest?.file_size || 0)}</strong>
              </span>
              <span className="inline-flex items-center gap-1.5">
                <Cpu className="w-3.5 h-3.5 text-sky-400" />
                Loader: <strong className="text-slate-200">{latest?.loader || 'Fabric 0.19.5+'}</strong>
              </span>
              <span>
                Downloads: <strong className="text-slate-200">{(latest?.download_count || 0).toLocaleString()}</strong>
              </span>
            </div>
          </div>

          <div className="flex flex-col gap-3 shrink-0">
            <a
              href="/downloads/latest"
              className="inline-flex items-center justify-center gap-2.5 px-7 py-4 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white font-extrabold text-base shadow-[0_0_28px_rgba(56,189,248,0.4)] transition"
            >
              <Download className="w-5 h-5" />
              <span>Download JAR</span>
            </a>

            {latest?.sha256 && (
              <button
                onClick={copySha}
                className="inline-flex items-center justify-center gap-2 px-4 py-2 rounded-xl bg-slate-950/80 hover:bg-slate-800 border border-slate-800 text-xs text-slate-400 hover:text-slate-200 font-mono transition"
              >
                {copiedSha ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                <span>SHA-256: {latest.sha256.slice(0, 14)}…</span>
              </button>
            )}
          </div>
        </div>
      </div>

      {/* Installation Guide Tabs */}
      <div className="glass-card rounded-2xl p-6 sm:p-8 space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-slate-800 pb-4">
          <div>
            <h3 className="text-xl font-extrabold text-white">Installation Guide</h3>
            <p className="text-xs text-slate-400 mt-0.5">Choose your launcher below for quick setup</p>
          </div>
          <div className="flex gap-2">
            {(['fabric', 'modrinth', 'prism'] as const).map((tab) => (
              <button
                key={tab}
                onClick={() => setLauncherTab(tab)}
                className={`px-3.5 py-1.5 rounded-lg text-xs font-bold capitalize border transition ${
                  launcherTab === tab
                    ? 'bg-sky-500/20 text-sky-300 border-sky-400/50'
                    : 'bg-slate-950/70 text-slate-400 border-slate-800 hover:text-white'
                }`}
              >
                {tab === 'fabric' ? 'Vanilla + Fabric' : tab === 'modrinth' ? 'Modrinth App' : 'Prism Launcher'}
              </button>
            ))}
          </div>
        </div>

        <ol className="space-y-3.5">
          {LAUNCHER_GUIDES[launcherTab].steps.map((step, idx) => (
            <li key={idx} className="flex items-start gap-3.5 text-sm text-slate-200 leading-relaxed">
              <span className="w-6 h-6 rounded-full bg-sky-500/20 border border-sky-400/40 text-sky-300 font-bold text-xs flex items-center justify-center shrink-0 mt-0.5">
                {idx + 1}
              </span>
              <span>{step}</span>
            </li>
          ))}
        </ol>
      </div>

      {/* Requirements & FAQ */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
        <div className="glass-card rounded-2xl p-6 space-y-3">
          <div className="flex items-center gap-2 text-emerald-400 font-bold text-sm">
            <ShieldCheck className="w-4 h-4" />
            <span>Requirements &amp; Compatibility</span>
          </div>
          <ul className="space-y-2 text-sm text-slate-300">
            <li>• <strong>Minecraft:</strong> Java Edition 26.2</li>
            <li>• <strong>Mod Loader:</strong> Fabric Loader 0.19.5 or newer + Fabric API</li>
            <li>• <strong>Runtime:</strong> Java 25 (64-bit)</li>
            <li>• <strong>Mods:</strong> Compatible with standard Fabric performance &amp; QoL mods</li>
          </ul>
        </div>

        <div className="glass-card rounded-2xl p-6 space-y-3">
          <div className="flex items-center gap-2 text-sky-400 font-bold text-sm">
            <HelpCircle className="w-4 h-4" />
            <span>How Store Sync Works</span>
          </div>
          <p className="text-sm text-slate-300 leading-relaxed">
            Open <strong>Cosmetics Studio</strong> in-game, click the <strong>🪙 Balance / +</strong> button, and click{' '}
            <strong>Generate Link Code</strong>. Enter that 6-character code in your{' '}
            <strong className="text-sky-300">Account</strong> page here so your Star Coins, Premium Rank, and unlocked
            cosmetics sync automatically!
          </p>
        </div>
      </div>
    </div>
  );
};
