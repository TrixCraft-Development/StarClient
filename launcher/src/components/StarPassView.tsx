import { useCallback, useEffect, useRef, useState } from 'react';
import {
  CheckCircle2,
  Clock,
  Coins,
  Crown,
  Gift,
  Lock,
  RefreshCw,
  Sparkles,
  Zap,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type {
  AccountPublic,
  Profile,
  StarPassQuest,
  StarPassReward,
  StarPassState,
} from '../types/launcher';

interface StarPassViewProps {
  activeProfile: Profile | null;
  activeAccount: AccountPublic | null;
  onError: (msg: string) => void;
}

function formatQuestProgress(q: StarPassQuest): string {
  if (q.statKey === 'multiplayerTimeSec' || q.statKey === 'playtimeSec') {
    const pMin = Math.floor(q.progress / 60);
    const tMin = Math.floor(q.targetDelta / 60);
    return `${pMin.toLocaleString()} / ${tMin.toLocaleString()} min`;
  }
  return `${q.progress.toLocaleString()} / ${q.targetDelta.toLocaleString()}`;
}

export function StarPassView({
  activeProfile,
  activeAccount,
  onError,
}: StarPassViewProps) {
  const [pass, setPass] = useState<StarPassState | null>(null);
  const [loading, setLoading] = useState(false);
  const [busyAction, setBusyAction] = useState<string | null>(null);
  const [subTab, setSubTab] = useState<'track' | 'quests'>('track');
  const [statusBanner, setStatusBanner] = useState<string | null>(null);
  const trackScrollRef = useRef<HTMLDivElement | null>(null);

  const loadState = useCallback(async () => {
    if (!activeProfile || !activeAccount) {
      setPass(null);
      return;
    }
    setLoading(true);
    try {
      const dto = await launcherApi.getStarPassState(activeProfile.id, activeAccount.uuid);
      setPass(dto);
    } catch (e) {
      onError(String(e));
    } finally {
      setLoading(false);
    }
  }, [activeProfile, activeAccount, onError]);

  useEffect(() => {
    loadState();
  }, [loadState]);

  const applyResponse = (dto: StarPassState) => {
    setPass(dto);
    if (dto.statusMessage) {
      setStatusBanner(dto.statusMessage);
    }
  };

  const handleClaim = async (tierNumber: number, premiumTrack: boolean) => {
    if (!activeProfile || !activeAccount) return;
    setBusyAction(`claim-${tierNumber}-${premiumTrack}`);
    try {
      const dto = await launcherApi.claimStarPassReward(
        activeProfile.id,
        activeAccount.uuid,
        tierNumber,
        premiumTrack,
      );
      applyResponse(dto);
    } catch (e) {
      onError(String(e));
    } finally {
      setBusyAction(null);
    }
  };

  const handleClaimAll = async () => {
    if (!activeProfile || !activeAccount) return;
    setBusyAction('claim-all');
    try {
      const dto = await launcherApi.claimAllStarPassRewards(activeProfile.id, activeAccount.uuid);
      applyResponse(dto);
    } catch (e) {
      onError(String(e));
    } finally {
      setBusyAction(null);
    }
  };

  const handleBuyPremium = async () => {
    if (!activeProfile || !activeAccount) return;
    setBusyAction('buy-premium');
    try {
      const dto = await launcherApi.buyStarPassPremium(activeProfile.id, activeAccount.uuid);
      applyResponse(dto);
    } catch (e) {
      onError(String(e));
    } finally {
      setBusyAction(null);
    }
  };

  const handleTierSkip = async () => {
    if (!activeProfile || !activeAccount) return;
    setBusyAction('tier-skip');
    try {
      const dto = await launcherApi.buyStarPassTierSkip(activeProfile.id, activeAccount.uuid);
      applyResponse(dto);
    } catch (e) {
      onError(String(e));
    } finally {
      setBusyAction(null);
    }
  };

  if (!activeProfile || !activeAccount) {
    return (
      <div className="h-full flex items-center justify-center p-8">
        <div className="glass-card rounded-2xl p-8 max-w-md text-center space-y-3 border border-slate-700/60">
          <Sparkles className="w-10 h-10 text-sky-400 mx-auto" />
          <h2 className="font-display text-xl font-bold text-white">Seasonal Star Pass</h2>
          <p className="text-sm text-slate-400">
            Select an active Profile and Minecraft Account to inspect your monthly Star Pass track,
            50-tier rewards, and live Quests.
          </p>
        </div>
      </div>
    );
  }

  if (!pass && loading) {
    return (
      <div className="h-full flex items-center justify-center text-slate-400 text-sm">
        Loading Seasonal Star Pass...
      </div>
    );
  }

  if (!pass) {
    return (
      <div className="h-full flex items-center justify-center p-8">
        <button
          onClick={loadState}
          className="px-4 py-2 rounded-xl bg-sky-500/20 border border-sky-400/40 text-sky-300 text-sm font-semibold cursor-pointer"
        >
          Load Star Pass
        </button>
      </div>
    );
  }

  const xpFrac =
    pass.currentTier >= pass.maxTier
      ? 100
      : Math.min(100, Math.round((pass.xpIntoTier / Math.max(1, pass.xpPerTier)) * 100));

  const renderRewardSlot = (
    tierNum: number,
    reward: StarPassReward | null,
    isPremiumSlot: boolean,
    claimed: boolean,
  ) => {
    if (!reward) {
      return (
        <div className="h-28 rounded-xl border border-slate-800/70 bg-slate-950/35 flex items-center justify-center text-xs text-slate-600">
          —
        </div>
      );
    }
    const reached = tierNum <= pass.currentTier;
    const trackOpen = !isPremiumSlot || pass.premiumActive;
    const canClaim = reached && trackOpen && !claimed;
    const isMythic50 = tierNum === pass.maxTier && isPremiumSlot;

    return (
      <div
        className={`h-28 rounded-xl p-2.5 flex flex-col justify-between border transition relative ${
          claimed
            ? 'bg-emerald-500/12 border-emerald-400/45'
            : canClaim
            ? isPremiumSlot
              ? 'bg-amber-500/15 border-amber-400/60 shadow-lg shadow-amber-500/10'
              : 'bg-sky-500/15 border-sky-400/60 shadow-lg shadow-sky-500/10'
            : isMythic50
            ? 'bg-fuchsia-500/10 border-fuchsia-400/50'
            : 'bg-slate-900/70 border-slate-800/80'
        }`}
      >
        <div className="flex items-start justify-between gap-1">
          <span className="text-lg leading-none">{reward.icon}</span>
          {isMythic50 && (
            <span className="text-[9px] font-bold px-1.5 py-0.5 rounded bg-fuchsia-500/25 text-fuchsia-200 border border-fuchsia-400/40">
              MYTHIC
            </span>
          )}
        </div>

        <div className="text-[11px] font-semibold text-slate-100 leading-tight line-clamp-2">
          {reward.label}
        </div>

        {claimed ? (
          <div className="text-[10px] font-bold text-emerald-300 flex items-center gap-1">
            <CheckCircle2 className="w-3 h-3" />
            Claimed
          </div>
        ) : !trackOpen ? (
          <div className="text-[10px] font-semibold text-amber-300/80 flex items-center gap-1">
            <Lock className="w-3 h-3" />
            Premium
          </div>
        ) : canClaim ? (
          <button
            disabled={busyAction !== null}
            onClick={() => handleClaim(tierNum, isPremiumSlot)}
            className={`w-full py-1 rounded-lg text-[10px] font-bold cursor-pointer transition ${
              isPremiumSlot
                ? 'bg-amber-400 hover:bg-amber-300 text-slate-950'
                : 'bg-sky-400 hover:bg-sky-300 text-slate-950'
            }`}
          >
            Claim
          </button>
        ) : (
          <div className="text-[10px] text-slate-500">Locked</div>
        )}
      </div>
    );
  };

  return (
    <div className="h-full flex flex-col gap-4 overflow-hidden">
      {/* Season Hero Banner */}
      <div
        className="glass-card rounded-2xl p-5 border relative overflow-hidden shrink-0"
        style={{
          borderColor: `${pass.primaryColor}55`,
          background: `linear-gradient(125deg, ${pass.primaryColor}1E 0%, rgba(15,23,42,0.92) 55%, ${pass.secondaryColor}14 100%)`,
        }}
      >
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="space-y-1.5">
            <div className="flex flex-wrap items-center gap-2">
              <span
                className="px-2.5 py-0.5 rounded-full text-[11px] font-bold uppercase tracking-wider border"
                style={{
                  color: pass.primaryColor,
                  borderColor: `${pass.primaryColor}66`,
                  backgroundColor: `${pass.primaryColor}22`,
                }}
              >
                ★ Monthly Season • {pass.seasonId}
              </span>
              <span className="px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-slate-900/80 border border-slate-700/70 text-slate-300 flex items-center gap-1">
                <Clock className="w-3 h-3 text-sky-400" />
                {pass.dateRange} ({pass.countdown})
              </span>
            </div>
            <h1 className="font-display text-2xl font-bold text-white tracking-tight">
              Season: {pass.themeName}
            </h1>
            <p className="text-xs text-slate-300">{pass.themeSubtitle}</p>
          </div>

          {/* Right Wallet & Pass Actions */}
          <div className="flex flex-wrap items-center gap-2">
            <div className="px-3 py-1.5 rounded-xl bg-amber-500/15 border border-amber-400/40 text-amber-200 text-xs font-bold flex items-center gap-1.5">
              <Coins className="w-3.5 h-3.5 text-amber-300" />
              {pass.starCoins.toLocaleString()} Coins
            </div>

            {pass.premiumActive ? (
              <div className="px-3 py-1.5 rounded-xl bg-emerald-500/15 border border-emerald-400/40 text-emerald-300 text-xs font-bold flex items-center gap-1.5">
                <Crown className="w-3.5 h-3.5" />
                {pass.rankFreePremium ? 'Premium (Rank Free)' : 'Premium Active'}
              </div>
            ) : (
              <button
                disabled={busyAction !== null || pass.starCoins < pass.premiumCost}
                onClick={handleBuyPremium}
                className="px-3.5 py-1.5 rounded-xl bg-amber-400 hover:bg-amber-300 disabled:opacity-45 text-slate-950 text-xs font-bold flex items-center gap-1.5 cursor-pointer transition"
              >
                <Crown className="w-3.5 h-3.5" />
                Unlock Premium ({pass.premiumCost.toLocaleString()} 🪙)
              </button>
            )}

            {pass.currentTier < pass.maxTier && (
              <button
                disabled={busyAction !== null || pass.starCoins < pass.tierSkipCost}
                onClick={handleTierSkip}
                className="px-3 py-1.5 rounded-xl surface-subtle hover:bg-slate-800 border border-slate-700/80 disabled:opacity-45 text-slate-200 text-xs font-semibold flex items-center gap-1 cursor-pointer transition"
              >
                <Zap className="w-3.5 h-3.5 text-amber-300" />
                +1 Tier ({pass.tierSkipCost} 🪙)
              </button>
            )}

            <button
              disabled={busyAction !== null || pass.claimableCount === 0}
              onClick={handleClaimAll}
              className="px-3.5 py-1.5 rounded-xl bg-emerald-500/20 hover:bg-emerald-500/30 border border-emerald-400/50 disabled:opacity-45 text-emerald-200 text-xs font-bold flex items-center gap-1.5 cursor-pointer transition"
            >
              <Gift className="w-3.5 h-3.5" />
              Claim All ({pass.claimableCount})
            </button>

            <button
              onClick={loadState}
              className="p-2 rounded-xl surface-subtle hover:text-white text-slate-400 cursor-pointer"
              title="Refresh stats & quests"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
            </button>
          </div>
        </div>

        {/* Tier & XP Bar */}
        <div className="mt-4 pt-3 border-t border-slate-800/80 flex flex-wrap items-center gap-4">
          <div className="text-sm font-bold text-white">
            Tier {pass.currentTier} <span className="text-slate-400 font-normal">/ {pass.maxTier}</span>
          </div>
          <div className="flex-1 min-w-[200px] h-3 rounded-full bg-slate-950/90 border border-slate-800 overflow-hidden">
            <div
              className="h-full rounded-full transition-all duration-300"
              style={{
                width: `${xpFrac}%`,
                background: `linear-gradient(90deg, ${pass.primaryColor}, ${pass.secondaryColor})`,
              }}
            />
          </div>
          <div className="text-xs font-semibold text-slate-300">
            {pass.currentTier >= pass.maxTier
              ? 'MAX TIER'
              : `${pass.xpIntoTier} / ${pass.xpPerTier} XP`}
          </div>
        </div>
      </div>

      {/* Optional Rollover or Status Toast */}
      {(statusBanner || pass.lastRolloverSummary) && (
        <div className="px-4 py-2 rounded-xl bg-sky-500/12 border border-sky-400/35 text-xs text-sky-200 flex items-center justify-between gap-3 shrink-0">
          <span>{statusBanner || pass.lastRolloverSummary}</span>
          {statusBanner && (
            <button
              onClick={() => setStatusBanner(null)}
              className="text-slate-400 hover:text-white cursor-pointer"
            >
              Dismiss
            </button>
          )}
        </div>
      )}

      {/* Sub-Tabs */}
      <div className="flex items-center justify-between gap-3 shrink-0">
        <div className="flex items-center gap-2">
          <button
            onClick={() => setSubTab('track')}
            className={`px-4 py-2 rounded-xl text-xs font-bold cursor-pointer transition flex items-center gap-1.5 ${
              subTab === 'track'
                ? 'bg-sky-500/20 border border-sky-400/50 text-sky-200'
                : 'surface-subtle text-slate-400 hover:text-white'
            }`}
          >
            <Gift className="w-3.5 h-3.5" />
            Rewards Track (1–50)
          </button>
          <button
            onClick={() => setSubTab('quests')}
            className={`px-4 py-2 rounded-xl text-xs font-bold cursor-pointer transition flex items-center gap-1.5 ${
              subTab === 'quests'
                ? 'bg-sky-500/20 border border-sky-400/50 text-sky-200'
                : 'surface-subtle text-slate-400 hover:text-white'
            }`}
          >
            <Sparkles className="w-3.5 h-3.5" />
            Quests & Stats ({pass.quests.filter((q) => q.completed).length}/{pass.quests.length})
          </button>
        </div>

        <span className="text-[11px] text-slate-400">
          Synced live with <code className="text-slate-300">config/starclient/star_pass.json</code> &{' '}
          <code className="text-slate-300">stats.json</code>
        </span>
      </div>

      {/* Main Content Body */}
      {subTab === 'track' ? (
        <div className="glass-card rounded-2xl p-4 flex-1 min-h-0 flex flex-col gap-3">
          <div
            ref={trackScrollRef}
            onWheel={(e) => {
              if (trackScrollRef.current && Math.abs(e.deltaY) > Math.abs(e.deltaX)) {
                trackScrollRef.current.scrollLeft += e.deltaY;
              }
            }}
            className="flex-1 overflow-x-auto overflow-y-hidden flex gap-2.5 pb-2 items-start"
          >
            <div className="w-20 shrink-0 flex flex-col gap-2 pt-7">
              <div className="h-28 flex items-center justify-center rounded-xl bg-slate-900/60 border border-slate-800 text-[11px] font-bold tracking-wider text-slate-300">
                FREE
              </div>
              <div className="h-28 flex items-center justify-center rounded-xl bg-amber-500/10 border border-amber-400/35 text-[11px] font-bold tracking-wider text-amber-300">
                PREMIUM
              </div>
            </div>

            {pass.tiers.map((t) => {
              const reached = t.tier <= pass.currentTier;
              return (
                <div key={t.tier} className="w-36 shrink-0 flex flex-col gap-2">
                  <div
                    className={`h-6 rounded-lg flex items-center justify-center text-[11px] font-bold border ${
                      reached
                        ? 'bg-sky-500/20 border-sky-400/50 text-white'
                        : 'bg-slate-900/70 border-slate-800 text-slate-500'
                    }`}
                  >
                    Tier {t.tier}
                  </div>
                  {renderRewardSlot(t.tier, t.freeReward, false, t.freeClaimed)}
                  {renderRewardSlot(t.tier, t.premiumReward, true, t.premiumClaimed)}
                </div>
              );
            })}
          </div>
        </div>
      ) : (
        <div className="flex-1 min-h-0 overflow-y-auto pr-1 space-y-4">
          {(['DAILY', 'WEEKLY', 'MONTHLY'] as const).map((cadence) => {
            const list = pass.quests.filter((q) => q.cadence === cadence);
            const accent =
              cadence === 'DAILY'
                ? 'text-sky-300 border-sky-400/35 bg-sky-500/10'
                : cadence === 'WEEKLY'
                ? 'text-violet-300 border-violet-400/35 bg-violet-500/10'
                : 'text-amber-300 border-amber-400/35 bg-amber-500/10';
            const barCol =
              cadence === 'DAILY'
                ? 'bg-sky-400'
                : cadence === 'WEEKLY'
                ? 'bg-violet-400'
                : 'bg-amber-400';

            return (
              <div key={cadence} className="glass-card rounded-2xl p-4 space-y-2.5">
                <div className="flex items-center justify-between">
                  <span className={`px-2.5 py-0.5 rounded-lg text-[11px] font-bold border ${accent}`}>
                    {cadence} QUESTS
                  </span>
                  <span className="text-[11px] text-slate-400">
                    Progress tracks across any Singleplayer world & Multiplayer server
                  </span>
                </div>
                <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
                  {list.map((q) => {
                    const pct = q.completed
                      ? 100
                      : Math.min(100, Math.round((q.progress / Math.max(1, q.targetDelta)) * 100));
                    return (
                      <div
                        key={q.id}
                        className={`rounded-xl p-3 border space-y-2 ${
                          q.completed
                            ? 'bg-emerald-500/10 border-emerald-400/40'
                            : 'bg-slate-900/65 border-slate-800/80'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-xs font-semibold text-white">{q.title}</span>
                          <span
                            className={`text-[11px] font-bold shrink-0 ${
                              q.completed ? 'text-emerald-300' : 'text-amber-300'
                            }`}
                          >
                            {q.completed ? `✓ +${q.xpReward} XP` : `+${q.xpReward} XP`}
                          </span>
                        </div>
                        <div className="flex items-center gap-2.5">
                          <div className="flex-1 h-2 rounded-full bg-slate-950 overflow-hidden">
                            <div
                              className={`h-full rounded-full ${q.completed ? 'bg-emerald-400' : barCol}`}
                              style={{ width: `${pct}%` }}
                            />
                          </div>
                          <span className="text-[11px] text-slate-300 shrink-0 tabular-nums">
                            {formatQuestProgress(q)}
                          </span>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
