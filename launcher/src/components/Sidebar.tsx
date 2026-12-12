import {
  Globe,
  Layers,
  Package,
  Paintbrush,
  Play,
  Settings,
  Shield,
  Sparkles,
  Terminal,
  UserCheck,
  Users,
} from 'lucide-react';
import type { AccountPublic, NavTab, RunningInstanceState } from '../types/launcher';
import { getRankColorTheme } from '../utils/cosmeticArt';

interface SidebarProps {
  activeTab: NavTab;
  onSelectTab: (tab: NavTab) => void;
  activeAccount: AccountPublic | null;
  runningInstances: RunningInstanceState[];
  hasCrash: boolean;
}

const NAV_ITEMS: { id: NavTab; label: string; icon: typeof Play }[] = [
  { id: 'play', label: 'Play', icon: Play },
  { id: 'profiles', label: 'Profiles', icon: Layers },
  { id: 'content', label: 'Mods & Packs', icon: Package },
  { id: 'studio', label: 'Skin & Cosmetics', icon: Paintbrush },
  { id: 'starpass', label: 'Star Pass', icon: Sparkles },
  { id: 'worlds', label: 'World Editor', icon: Globe },
  { id: 'starclient', label: 'Hub & Gallery', icon: Shield },
  { id: 'accounts', label: 'Accounts', icon: Users },
  { id: 'console', label: 'Console', icon: Terminal },
  { id: 'settings', label: 'Settings', icon: Settings },
];

export function Sidebar({
  activeTab,
  onSelectTab,
  activeAccount,
  runningInstances,
  hasCrash,
}: SidebarProps) {
  const totalRamGb = (
    runningInstances.reduce((sum, i) => sum + i.ramMb, 0) / 1024
  ).toFixed(1);
  return (
    <aside className="w-60 shrink-0 h-screen flex flex-col border-r border-slate-800/80 bg-[#070B15]/95 select-none">
      {/* Brand */}
      <div className="px-5 pt-5 pb-4 flex items-center gap-3 border-b border-slate-800/60">
        <div className="w-10 h-10 rounded-xl bg-sky-500/15 border border-sky-400/30 flex items-center justify-center overflow-hidden shadow-inner">
          <img
            src="/star-logo.png"
            alt="Star Client"
            className="w-7 h-7 object-contain pixelated"
          />
        </div>
        <div className="min-w-0">
          <div className="font-display font-bold text-base text-white tracking-tight truncate">
            Star Client
          </div>
          <div className="text-[11px] font-medium text-sky-400/90 tracking-wide uppercase">
            Launcher • v0.1
          </div>
        </div>
      </div>

      {/* Navigation */}
      <nav className="flex-1 px-3 py-4 space-y-1.5 overflow-y-auto">
        {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
          const isActive = activeTab === id;
          return (
            <button
              key={id}
              onClick={() => onSelectTab(id)}
              className={`w-full flex items-center justify-between px-3.5 py-2.5 rounded-xl text-sm font-medium transition-all cursor-pointer ${
                isActive
                  ? 'bg-sky-500/15 text-sky-300 border border-sky-400/30 shadow-sm shadow-sky-500/10'
                  : 'text-slate-400 hover:text-slate-100 hover:bg-slate-800/50 border border-transparent'
              }`}
            >
              <span className="flex items-center gap-3">
                <Icon className={`w-4 h-4 ${isActive ? 'text-sky-400' : 'text-slate-400'}`} />
                {label}
              </span>
              {id === 'console' && runningInstances.length > 0 && (
                <span className="w-2 h-2 rounded-full bg-emerald-400 animate-pulse" title="Game running" />
              )}
              {id === 'console' && runningInstances.length === 0 && hasCrash && (
                <span className="w-2 h-2 rounded-full bg-rose-400" title="Crash detected" />
              )}
            </button>
          );
        })}
      </nav>

      {/* Running Pill */}
      {runningInstances.length > 0 && (
        <button
          onClick={() => onSelectTab('console')}
          className="mx-3 mb-3 px-3 py-2 rounded-xl bg-emerald-500/10 hover:bg-emerald-500/15 border border-emerald-500/25 flex items-center gap-2.5 text-left cursor-pointer transition"
        >
          <span className="w-2 h-2 rounded-full bg-emerald-400 animate-ping shrink-0" />
          <div className="min-w-0">
            <div className="text-xs font-semibold text-emerald-300 truncate">
              {runningInstances.length} {runningInstances.length === 1 ? 'Instance' : 'Instances'} Running
            </div>
            <div className="text-[11px] font-mono text-emerald-400/80">
              {runningInstances.length === 1
                ? `PID ${runningInstances[0].pid} • ${totalRamGb} GB`
                : `${totalRamGb} GB Allocated`}
            </div>
          </div>
        </button>
      )}

      {/* Active Account Footer */}
      <div className="p-3 border-t border-slate-800/70">
        <button
          onClick={() => onSelectTab('accounts')}
          className="w-full p-2.5 rounded-xl surface-subtle hover:border-sky-400/35 transition flex items-center gap-3 text-left cursor-pointer"
        >
          {activeAccount ? (
            (() => {
              const rankTheme =
                activeAccount.rank && activeAccount.rank !== 'USER'
                  ? getRankColorTheme(activeAccount.rank)
                  : null;
              return (
                <>
                  <img
                    src={`https://mc-heads.net/avatar/${activeAccount.uuid}/40`}
                    alt={activeAccount.username}
                    className="w-8 h-8 rounded-lg bg-slate-800 pixelated shrink-0"
                  />
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-1.5 min-w-0">
                      {rankTheme && (
                        <span
                          className="text-xs leading-none shrink-0"
                          style={{
                            color: rankTheme.hex,
                            textShadow: `0 0 8px ${rankTheme.glow}`,
                          }}
                          title={`${activeAccount.rank} Rank`}
                        >
                          ★
                        </span>
                      )}
                      <span className="text-xs font-semibold text-slate-100 truncate">
                        {activeAccount.username}
                      </span>
                    </div>
                    <div className="text-[11px] text-slate-400 flex items-center gap-1.5 mt-0.5">
                      <span className="flex items-center gap-1 truncate">
                        <UserCheck className="w-3 h-3 text-sky-400 shrink-0" />
                        {activeAccount.accountType === 'microsoft' ? 'Microsoft' : 'Offline'}
                      </span>
                      {rankTheme && activeAccount.rank && (
                        <span
                          className="px-1.5 py-0 rounded text-[9px] font-bold uppercase tracking-wider border shrink-0"
                          style={{
                            backgroundColor: rankTheme.bg,
                            borderColor: rankTheme.border,
                            color: rankTheme.text,
                          }}
                        >
                          {activeAccount.rank}
                        </span>
                      )}
                    </div>
                  </div>
                </>
              );
            })()
          ) : (
            <div className="py-1 px-1 text-xs text-amber-300 font-medium">
              + Sign in / Add Account
            </div>
          )}
        </button>
      </div>
    </aside>
  );
}
