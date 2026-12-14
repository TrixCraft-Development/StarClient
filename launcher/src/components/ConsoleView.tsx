import { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  Check,
  Copy,
  Gauge,
  Search,
  Square,
  Trash2,
  X,
} from 'lucide-react';
import type { ConsoleSession } from '../types/launcher';

interface ConsoleViewProps {
  sessions: Record<string, ConsoleSession>;
  activeTabId: string;
  onSelectTab: (tabId: string) => void;
  onDismissSession: (instanceId: string) => void;
  onClearLogs: (instanceId?: string) => void;
  onKillInstance: (instanceId: string) => void;
  onKillAll: () => void;
  onOpenCrashDoctor?: (diag: import('../types/launcher').CrashDiagnosis) => void;
}

export function ConsoleView({
  sessions,
  activeTabId,
  onSelectTab,
  onDismissSession,
  onClearLogs,
  onKillInstance,
  onKillAll,
  onOpenCrashDoctor,
}: ConsoleViewProps) {
  const [levelFilter, setLevelFilter] = useState<'ALL' | 'INFO' | 'WARN' | 'ERROR'>('ALL');
  const [query, setQuery] = useState('');
  const [autoScroll, setAutoScroll] = useState(true);
  const [copied, setCopied] = useState(false);
  const endRef = useRef<HTMLDivElement | null>(null);

  const sessionList = useMemo(() => Object.values(sessions), [sessions]);
  const runningCount = useMemo(
    () => sessionList.filter((s) => s.status === 'running').length,
    [sessionList],
  );

  const effectiveTabId =
    activeTabId === 'ALL' || sessions[activeTabId] ? activeTabId : 'ALL';
  const activeSession = effectiveTabId === 'ALL' ? null : sessions[effectiveTabId] ?? null;

  const displayedLogs = useMemo(() => {
    const q = query.trim().toLowerCase();
    const source = activeSession
      ? activeSession.logs
      : sessionList.flatMap((s) => s.logs);

    return source.filter((entry) => {
      if (levelFilter !== 'ALL' && entry.level !== levelFilter) return false;
      if (q && !entry.line.toLowerCase().includes(q)) return false;
      return true;
    });
  }, [activeSession, sessionList, levelFilter, query]);

  const activeCrash = useMemo(() => {
    if (activeSession) return activeSession.crashDiagnosis;
    return sessionList.find((s) => s.crashDiagnosis)?.crashDiagnosis ?? null;
  }, [activeSession, sessionList]);

  const activeTiming = useMemo(() => {
    if (activeSession) return activeSession.startupTiming;
    const withTiming = sessionList.filter((s) => s.startupTiming !== null);
    return withTiming.length > 0 ? withTiming[withTiming.length - 1].startupTiming : null;
  }, [activeSession, sessionList]);

  useEffect(() => {
    if (autoScroll && endRef.current) {
      endRef.current.scrollIntoView({ behavior: 'auto' });
    }
  }, [displayedLogs.length, autoScroll, effectiveTabId]);

  const handleCopyAll = () => {
    const text = displayedLogs
      .map((l) => {
        const sess = sessions[l.instanceId];
        const prefix = !activeSession && sess ? `[${sess.profileName} #${sess.slotNumber}] ` : '';
        return `${prefix}[${l.timestamp}] [${l.level}] ${l.line}`;
      })
      .join('\n');
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  return (
    <div className="p-6 xl:p-8 h-screen flex flex-col gap-4 w-full">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 shrink-0">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">
            Live Console & Diagnostics
          </h1>
          <p className="text-sm text-slate-400">
            Per-instance stdout/stderr streams, Star Client startup timings & crash analyzer.
          </p>
        </div>

        <div className="flex items-center gap-2">
          {activeSession && activeSession.status === 'running' && (
            <button
              onClick={() => onKillInstance(activeSession.instanceId)}
              className="px-3.5 py-2 rounded-xl bg-rose-500/20 hover:bg-rose-500/30 border border-rose-500/40 text-rose-300 text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
            >
              <Square className="w-3.5 h-3.5 fill-current" />
              Stop Instance
            </button>
          )}
          {!activeSession && runningCount > 0 && (
            <button
              onClick={onKillAll}
              className="px-3.5 py-2 rounded-xl bg-rose-500/20 hover:bg-rose-500/30 border border-rose-500/40 text-rose-300 text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
            >
              <Square className="w-3.5 h-3.5 fill-current" />
              Stop All ({runningCount})
            </button>
          )}
          <button
            onClick={handleCopyAll}
            className="px-3 py-2 rounded-xl surface-subtle text-xs text-slate-200 hover:border-sky-400/40 flex items-center gap-1.5 cursor-pointer"
          >
            {copied ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
            Copy
          </button>
          <button
            onClick={() => onClearLogs(effectiveTabId)}
            className="px-3 py-2 rounded-xl surface-subtle text-xs text-slate-300 hover:text-rose-300 flex items-center gap-1.5 cursor-pointer"
          >
            <Trash2 className="w-3.5 h-3.5" />
            Clear
          </button>
        </div>
      </div>

      {/* Per-Instance Console Tabs */}
      {sessionList.length > 0 && (
        <div className="flex flex-wrap items-center gap-1.5 shrink-0">
          <button
            onClick={() => onSelectTab('ALL')}
            className={`px-3 py-1.5 rounded-xl text-xs font-semibold border cursor-pointer transition ${
              effectiveTabId === 'ALL'
                ? 'bg-sky-500/20 border-sky-400/45 text-sky-300'
                : 'surface-subtle text-slate-400 hover:text-white'
            }`}
          >
            All ({sessionList.length})
          </button>

          {sessionList.map((sess) => {
            const selected = effectiveTabId === sess.instanceId;
            const dotClass =
              sess.status === 'running'
                ? 'bg-emerald-400 animate-pulse'
                : sess.status === 'crashed'
                ? 'bg-rose-400'
                : 'bg-slate-500';
            return (
              <div
                key={sess.instanceId}
                onClick={() => onSelectTab(sess.instanceId)}
                className={`px-3 py-1.5 rounded-xl text-xs font-semibold border cursor-pointer transition inline-flex items-center gap-2 ${
                  selected
                    ? 'bg-sky-500/20 border-sky-400/45 text-sky-200'
                    : 'surface-subtle text-slate-300 hover:border-slate-600'
                }`}
              >
                <span className={`w-2 h-2 rounded-full ${dotClass} shrink-0`} />
                <span>
                  {sess.profileName} #{sess.slotNumber}
                </span>
                {sess.isSandbox && (
                  <span className="px-1.5 py-0 rounded bg-cyan-500/15 border border-cyan-400/35 text-[9px] font-bold uppercase text-cyan-300">
                    Sandbox
                  </span>
                )}
                {sess.accountUsername && (
                  <span className="text-[10px] text-slate-400 font-normal">
                    ({sess.accountUsername})
                  </span>
                )}
                {sess.status !== 'running' && (
                  <button
                    onClick={(e) => {
                      e.stopPropagation();
                      onDismissSession(sess.instanceId);
                    }}
                    className="p-0.5 rounded hover:bg-slate-800 text-slate-400 hover:text-white cursor-pointer"
                    title="Dismiss finished console tab"
                  >
                    <X className="w-3 h-3" />
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Crash Analyzer Alert */}
      {activeCrash && (
        <div className="rounded-2xl p-4 bg-rose-500/10 border border-rose-500/35 space-y-1.5 shrink-0">
          <div className="flex items-center justify-between gap-3">
            <div className="flex items-center gap-2 text-rose-300 font-display font-bold text-sm">
              <AlertTriangle className="w-4 h-4 shrink-0" />
              <span>Crash Doctor: {activeCrash.title}</span>
            </div>
            {onOpenCrashDoctor && (
              <button
                onClick={() => onOpenCrashDoctor(activeCrash)}
                className="px-3 py-1 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 border border-rose-400/40 text-rose-200 text-xs font-semibold cursor-pointer"
              >
                Open Crash Doctor
              </button>
            )}
          </div>
          <p className="text-xs text-slate-200">{activeCrash.explanation}</p>
          <p className="text-xs text-amber-300 font-medium">
            Suggested Fix: {activeCrash.recommendation}
          </p>
        </div>
      )}

      {/* Startup Timing Bars */}
      {activeTiming && (
        <div className="glass-card rounded-2xl p-4 space-y-2.5 shrink-0">
          <div className="flex items-center justify-between text-xs gap-2 flex-wrap">
            <span className="font-semibold text-white flex items-center gap-2">
              <Gauge className="w-4 h-4 text-sky-400" />
              Startup Timing Summary
              {activeTiming.aotMode && (
                <span className="px-2 py-0.5 rounded-full text-[10px] font-bold uppercase bg-emerald-500/15 text-emerald-300 border border-emerald-400/35">
                  AOT: {activeTiming.aotMode}
                </span>
              )}
            </span>
            <span className="font-mono text-emerald-300 font-semibold">
              Total to Title Screen: {(activeTiming.totalMs / 1000).toFixed(2)}s
            </span>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-6 gap-2 text-[11px]">
            {[
              ['Pre-Window', `${activeTiming.preWindowMs.toFixed(1)} ms`, activeTiming.preWindowMs],
              [
                'Resource Reload',
                activeTiming.resourceReloadMs != null
                  ? `${activeTiming.resourceReloadMs.toFixed(1)} ms`
                  : activeTiming.streamlineText,
                activeTiming.resourceReloadMs ?? activeTiming.streamlineMs ?? 0,
              ],
              ['DataFixer (BG)', activeTiming.datafixerText, activeTiming.datafixerMs ?? 0],
              [
                'SoundEngine',
                activeTiming.soundInitText ?? 'n/a',
                activeTiming.soundInitMs ?? 0,
              ],
              ['StarClient Init', `${activeTiming.starclientInitMs.toFixed(1)} ms`, activeTiming.starclientInitMs],
              ['Config Load', `${activeTiming.configLoadMs.toFixed(1)} ms`, activeTiming.configLoadMs],
            ].map(([label, text, ms]) => {
              const widthPct =
                activeTiming.totalMs > 0
                  ? Math.min(100, Math.max(4, (Number(ms) / activeTiming.totalMs) * 100))
                  : 10;
              return (
                <div key={String(label)} className="surface-subtle rounded-lg p-2 space-y-1">
                  <div className="text-slate-400">{label}</div>
                  <div className="font-mono text-slate-100 truncate" title={String(text)}>
                    {text}
                  </div>
                  <div className="h-1 w-full rounded bg-slate-800 overflow-hidden">
                    <div
                      className="h-full bg-sky-400 rounded"
                      style={{ width: `${widthPct}%` }}
                    />
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Filter Bar */}
      <div className="flex flex-wrap items-center justify-between gap-2 shrink-0">
        <div className="flex items-center gap-1.5">
          {(['ALL', 'INFO', 'WARN', 'ERROR'] as const).map((lvl) => (
            <button
              key={lvl}
              onClick={() => setLevelFilter(lvl)}
              className={`px-3 py-1 rounded-lg text-xs font-semibold transition cursor-pointer ${
                levelFilter === lvl
                  ? 'bg-sky-500/20 text-sky-300 border border-sky-400/35'
                  : 'surface-subtle text-slate-400 hover:text-slate-200'
              }`}
            >
              {lvl}
            </button>
          ))}
        </div>

        <div className="flex items-center gap-3">
          <div className="relative">
            <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-2" />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Filter logs..."
              className="pl-8 pr-3 py-1.5 rounded-lg surface-subtle text-xs text-white focus:outline-none focus:border-sky-400"
            />
          </div>
          <label className="flex items-center gap-1.5 text-xs text-slate-300 cursor-pointer">
            <input
              type="checkbox"
              checked={autoScroll}
              onChange={(e) => setAutoScroll(e.target.checked)}
              className="accent-sky-400"
            />
            Auto-scroll
          </label>
        </div>
      </div>

      {/* Log Stream */}
      <div className="flex-1 min-h-0 rounded-2xl bg-[#050811] border border-slate-800/80 p-3 overflow-y-auto font-mono text-[11.5px] leading-relaxed space-y-0.5">
        {displayedLogs.length === 0 ? (
          <div className="h-full flex items-center justify-center text-slate-500">
            Launch Minecraft to stream live console output here.
          </div>
        ) : (
          displayedLogs.slice(-1500).map((entry, idx) => {
            const color =
              entry.level === 'ERROR'
                ? 'text-rose-300'
                : entry.level === 'WARN'
                ? 'text-amber-200'
                : 'text-slate-300';
            const sess = !activeSession ? sessions[entry.instanceId] : null;
            return (
              <div key={idx} className={`${color} whitespace-pre-wrap break-all`}>
                {sess && (
                  <span className="text-sky-400/80 mr-1.5">
                    [{sess.profileName} #{sess.slotNumber}]
                  </span>
                )}
                <span className="text-slate-500 mr-2">[{entry.timestamp}]</span>
                {entry.line}
              </div>
            );
          })
        )}
        <div ref={endRef} />
      </div>
    </div>
  );
}
