import { useState } from 'react';
import {
  AlertTriangle,
  Check,
  Copy,
  Cpu,
  FileText,
  ShieldAlert,
  Wrench,
  X,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type { CrashDiagnosis } from '../types/launcher';

interface CrashDoctorModalProps {
  diagnosis: CrashDiagnosis;
  onClose: () => void;
  onProfilesChanged: () => Promise<void>;
  onError: (msg: string) => void;
}

export function CrashDoctorModal({
  diagnosis,
  onClose,
  onProfilesChanged,
  onError,
}: CrashDoctorModalProps) {
  const [copied, setCopied] = useState(false);
  const [actionStatus, setActionStatus] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [showExcerpt, setShowExcerpt] = useState(false);

  const steps =
    diagnosis.fixSteps && diagnosis.fixSteps.length > 0
      ? diagnosis.fixSteps
      : [diagnosis.recommendation].filter(Boolean);

  const handleCopy = () => {
    const lines = [
      `Star Client Crash Doctor: ${diagnosis.title}`,
      diagnosis.suspectedMod ? `Suspected Source: ${diagnosis.suspectedMod}` : '',
      diagnosis.suspectedJar ? `Suspected JAR: ${diagnosis.suspectedJar}` : '',
      `Summary: ${diagnosis.explanation}`,
      ...steps.map((s, idx) => `${idx + 1}. ${s}`),
      diagnosis.rawExcerpt ? `\nRaw Excerpt:\n${diagnosis.rawExcerpt}` : '',
    ].filter(Boolean);
    navigator.clipboard.writeText(lines.join('\n'));
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  const handleDisableSuspectedMod = async () => {
    if (!diagnosis.suspectedJar) return;
    setBusy(true);
    try {
      const renamed = await launcherApi.disableProfileMod(
        diagnosis.profileId,
        diagnosis.suspectedJar,
      );
      setActionStatus(`Disabled ${diagnosis.suspectedJar} (${renamed})`);
    } catch (e) {
      onError(String(e));
    } finally {
      setBusy(false);
    }
  };

  const handleIncreaseRam = async () => {
    if (!diagnosis.suggestedRamMb) return;
    setBusy(true);
    try {
      await launcherApi.updateProfileRam(diagnosis.profileId, diagnosis.suggestedRamMb);
      await onProfilesChanged();
      setActionStatus(
        `Updated profile RAM to ${(diagnosis.suggestedRamMb / 1024).toFixed(0)} GB (${diagnosis.suggestedRamMb} MB)`,
      );
    } catch (e) {
      onError(String(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div
      onClick={onClose}
      className="fixed inset-0 z-50 bg-slate-950/80 backdrop-blur-sm flex items-center justify-center p-4"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="glass-card rounded-2xl w-full max-w-2xl p-6 border border-rose-500/40 space-y-4 shadow-2xl max-h-[88vh] overflow-y-auto"
      >
        <div className="flex items-start justify-between gap-4">
          <div className="space-y-1">
            <div className="flex items-center gap-2">
              <span className="px-2 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider bg-rose-500/20 border border-rose-400/40 text-rose-300 flex items-center gap-1">
                <ShieldAlert className="w-3 h-3" />
                {diagnosis.severity || 'CRASH DOCTOR'}
              </span>
              {diagnosis.suspectedMod && (
                <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-amber-500/15 border border-amber-400/35 text-amber-300">
                  Source: {diagnosis.suspectedMod}
                </span>
              )}
              {diagnosis.exitCode !== null && (
                <span className="text-[11px] font-mono text-slate-400">
                  Exit {diagnosis.exitCode}
                </span>
              )}
            </div>
            <h2 className="font-display text-xl font-bold text-white flex items-center gap-2">
              <AlertTriangle className="w-5 h-5 text-rose-400 shrink-0" />
              {diagnosis.title}
            </h2>
          </div>

          <button
            onClick={onClose}
            className="p-1.5 rounded-lg surface-subtle text-slate-400 hover:text-white cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <p className="text-sm text-slate-200 leading-relaxed">{diagnosis.explanation}</p>

        {steps.length > 0 && (
          <div className="space-y-2">
            <div className="text-[11px] font-bold uppercase tracking-wider text-sky-300 flex items-center gap-1.5">
              <Wrench className="w-3.5 h-3.5" />
              Recommended Fix Steps
            </div>
            <div className="space-y-1.5">
              {steps.map((step, i) => (
                <div
                  key={i}
                  className="px-3.5 py-2.5 rounded-xl surface-subtle text-xs text-slate-200 flex items-start gap-2.5"
                >
                  <span className="w-5 h-5 rounded-full bg-sky-500/20 border border-sky-400/35 text-sky-300 text-[10px] font-bold flex items-center justify-center shrink-0">
                    {i + 1}
                  </span>
                  <span className="pt-0.5">{step}</span>
                </div>
              ))}
            </div>
          </div>
        )}

        {diagnosis.rawExcerpt && (
          <div className="space-y-1.5">
            <button
              onClick={() => setShowExcerpt((v) => !v)}
              className="text-xs font-semibold text-slate-400 hover:text-slate-200 cursor-pointer"
            >
              {showExcerpt ? '▾ Hide Raw Crash Excerpt' : '▸ Show Raw Crash Excerpt'}
            </button>
            {showExcerpt && (
              <pre className="p-3 rounded-xl bg-slate-950/90 border border-slate-800 text-[11px] font-mono text-rose-200/90 whitespace-pre-wrap max-h-48 overflow-y-auto">
                {diagnosis.rawExcerpt}
              </pre>
            )}
          </div>
        )}

        {actionStatus && (
          <div className="px-3.5 py-2.5 rounded-xl bg-emerald-500/15 border border-emerald-400/35 text-emerald-300 text-xs font-medium flex items-center gap-2">
            <Check className="w-4 h-4 shrink-0" />
            <span>{actionStatus}</span>
          </div>
        )}

        <div className="flex flex-wrap items-center gap-2 pt-2 border-t border-slate-800/80">
          {diagnosis.suspectedJar && (
            <button
              disabled={busy}
              onClick={handleDisableSuspectedMod}
              className="px-3.5 py-2 rounded-xl bg-rose-500/20 hover:bg-rose-500/30 border border-rose-400/40 text-rose-200 text-xs font-semibold transition cursor-pointer disabled:opacity-50"
            >
              Disable {diagnosis.suspectedJar}
            </button>
          )}
          {diagnosis.suggestedRamMb && (
            <button
              disabled={busy}
              onClick={handleIncreaseRam}
              className="px-3.5 py-2 rounded-xl bg-sky-500/20 hover:bg-sky-500/30 border border-sky-400/40 text-sky-200 text-xs font-semibold flex items-center gap-1.5 transition cursor-pointer disabled:opacity-50"
            >
              <Cpu className="w-3.5 h-3.5" />
              Increase RAM to {(diagnosis.suggestedRamMb / 1024).toFixed(0)} GB
            </button>
          )}
          <button
            onClick={handleCopy}
            className="px-3.5 py-2 rounded-xl surface-subtle text-slate-200 hover:border-sky-400/40 text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
          >
            {copied ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
            {copied ? 'Copied' : 'Copy Diagnosis'}
          </button>
          {diagnosis.crashReportPath && (
            <button
              onClick={() =>
                launcherApi.openCrashLogFile(diagnosis.crashReportPath!).catch((e) => onError(String(e)))
              }
              className="px-3.5 py-2 rounded-xl surface-subtle text-slate-200 hover:border-sky-400/40 text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
            >
              <FileText className="w-3.5 h-3.5 text-sky-400" />
              Open Crash Log
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
