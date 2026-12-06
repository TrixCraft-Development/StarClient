import { useEffect, useState } from 'react';
import {
  Check,
  Copy,
  ExternalLink,
  KeyRound,
  RefreshCw,
  ShieldCheck,
  Trash2,
  UserPlus,
  X,
} from 'lucide-react';
import { launcherApi } from '../api/tauri';
import type { AccountPublic, DeviceCodeSession } from '../types/launcher';
import { getRankColorTheme } from '../utils/cosmeticArt';

interface AccountsViewProps {
  accounts: AccountPublic[];
  onAccountsUpdated: (next: AccountPublic[]) => void;
  onError: (msg: string) => void;
}

export function AccountsView({
  accounts,
  onAccountsUpdated,
  onError,
}: AccountsViewProps) {
  const [msSession, setMsSession] = useState<DeviceCodeSession | null>(null);
  const [authStatus, setAuthStatus] = useState('');
  const [msBusy, setMsBusy] = useState(false);
  const [copiedCode, setCopiedCode] = useState(false);

  const [showOfflineModal, setShowOfflineModal] = useState(false);
  const [offlineName, setOfflineName] = useState('');
  const [refreshingUuid, setRefreshingUuid] = useState<string | null>(null);

  useEffect(() => {
    let unlisten: (() => void) | undefined;
    launcherApi.onAuthStatus((msg) => setAuthStatus(msg)).then((fn) => {
      unlisten = fn;
    });
    return () => {
      if (unlisten) unlisten();
    };
  }, []);

  const beginMicrosoftLogin = async () => {
    setMsBusy(true);
    setAuthStatus('Requesting Microsoft device code...');
    try {
      const session = await launcherApi.startMicrosoftLogin();
      setMsSession(session);
      setAuthStatus('Enter the code at microsoft.com/link to continue...');
      const updated = await launcherApi.pollMicrosoftLogin(session);
      onAccountsUpdated(updated);
      setMsSession(null);
      setAuthStatus('');
    } catch (e) {
      const msg = String(e);
      if (!msg.toLowerCase().includes('cancel')) {
        onError(msg);
      }
      setMsSession(null);
    } finally {
      setMsBusy(false);
    }
  };

  const cancelMicrosoftLogin = async () => {
    await launcherApi.cancelMicrosoftLogin();
    setMsSession(null);
    setMsBusy(false);
    setAuthStatus('');
  };

  const handleAddOffline = async () => {
    if (!offlineName.trim()) return;
    try {
      const updated = await launcherApi.addOfflineAccount(offlineName.trim());
      onAccountsUpdated(updated);
      setOfflineName('');
      setShowOfflineModal(false);
    } catch (e) {
      onError(String(e));
    }
  };

  return (
    <div className="p-6 xl:p-8 space-y-6 w-full max-w-[1600px] mx-auto">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Accounts</h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Microsoft OAuth tokens are encrypted in Windows Credential Manager & synced to Star Client.
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <button
            onClick={() => setShowOfflineModal(true)}
            className="px-3.5 py-2 rounded-xl text-xs font-semibold surface-subtle text-slate-200 hover:border-sky-400/40 transition flex items-center gap-2 cursor-pointer"
          >
            <UserPlus className="w-3.5 h-3.5 text-slate-300" />
            + Offline Account
          </button>
          <button
            disabled={msBusy}
            onClick={beginMicrosoftLogin}
            className="px-4 py-2 rounded-xl text-xs font-semibold bg-sky-500 hover:bg-sky-400 disabled:opacity-50 text-slate-950 transition flex items-center gap-2 cursor-pointer"
          >
            <KeyRound className="w-3.5 h-3.5" />
            + Sign in with Microsoft
          </button>
        </div>
      </div>

      {/* Accounts List */}
      {accounts.length === 0 ? (
        <div className="glass-card rounded-2xl p-10 text-center space-y-3">
          <ShieldCheck className="w-10 h-10 text-sky-400/60 mx-auto" />
          <div className="text-base font-semibold text-white">No Accounts Added</div>
          <p className="text-sm text-slate-400">
            Sign in with your Microsoft account for multiplayer servers, or create an offline profile.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {accounts.map((acc) => {
            const rankTheme =
              acc.rank && acc.rank !== 'USER' ? getRankColorTheme(acc.rank) : null;
            return (
              <div
                key={acc.uuid}
                className={`glass-card glass-card-hover rounded-2xl p-4 flex items-center justify-between gap-4 ${
                  acc.active ? 'border-sky-400/50 ring-1 ring-sky-400/25' : ''
                }`}
              >
                <div className="flex items-center gap-3.5 min-w-0">
                  <img
                    src={`https://mc-heads.net/avatar/${acc.uuid}/64`}
                    alt={acc.username}
                    className="w-12 h-12 rounded-xl bg-slate-800 pixelated shrink-0 border border-slate-700/70"
                  />
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-display font-bold text-base text-white truncate">
                        {acc.username}
                      </span>
                      {rankTheme && acc.rank && (
                        <span
                          className="px-2 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider border inline-flex items-center gap-1"
                          style={{
                            backgroundColor: rankTheme.bg,
                            borderColor: rankTheme.border,
                            color: rankTheme.text,
                            boxShadow: `0 0 10px ${rankTheme.glow}`,
                          }}
                        >
                          <span style={{ color: rankTheme.hex }}>★</span>
                          {acc.rank}
                        </span>
                      )}
                      {acc.active && (
                        <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-emerald-500/15 text-emerald-300 border border-emerald-400/25">
                          ACTIVE
                        </span>
                      )}
                    </div>
                  <div className="text-xs text-slate-400 flex items-center gap-2 mt-0.5">
                    <span className={acc.accountType === 'microsoft' ? 'text-sky-300' : 'text-slate-400'}>
                      {acc.accountType === 'microsoft' ? 'Microsoft Account' : 'Offline Account'}
                    </span>
                    <span className="font-mono text-[10px] text-slate-500 truncate">
                      {acc.uuid.slice(0, 8)}…
                    </span>
                  </div>
                </div>
              </div>

              <div className="flex items-center gap-1.5 shrink-0">
                {!acc.active && (
                  <button
                    onClick={async () => {
                      try {
                        onAccountsUpdated(await launcherApi.setActiveAccount(acc.uuid));
                      } catch (e) {
                        onError(String(e));
                      }
                    }}
                    className="px-3 py-1.5 rounded-lg bg-sky-500/15 hover:bg-sky-500/25 border border-sky-400/30 text-sky-300 text-xs font-semibold cursor-pointer"
                  >
                    Use
                  </button>
                )}
                {acc.accountType === 'microsoft' && acc.hasRefreshToken && (
                  <button
                    disabled={refreshingUuid === acc.uuid}
                    onClick={async () => {
                      setRefreshingUuid(acc.uuid);
                      try {
                        onAccountsUpdated(await launcherApi.refreshAccountToken(acc.uuid));
                      } catch (e) {
                        onError(String(e));
                      } finally {
                        setRefreshingUuid(null);
                      }
                    }}
                    className="p-2 rounded-lg surface-subtle text-slate-300 hover:text-sky-300 cursor-pointer"
                    title="Refresh Microsoft Session"
                  >
                    <RefreshCw
                      className={`w-3.5 h-3.5 ${refreshingUuid === acc.uuid ? 'animate-spin' : ''}`}
                    />
                  </button>
                )}
                <button
                  onClick={async () => {
                    try {
                      onAccountsUpdated(await launcherApi.removeAccount(acc.uuid));
                    } catch (e) {
                      onError(String(e));
                    }
                  }}
                  className="p-2 rounded-lg surface-subtle text-slate-400 hover:text-rose-400 cursor-pointer"
                  title="Remove Account"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                </button>
              </div>
            </div>
            );
          })}
        </div>
      )}

      {/* Microsoft Device-Code Modal */}
      {msSession && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="glass-card rounded-2xl w-full max-w-md p-6 space-y-5 text-center">
            <div className="flex items-center justify-between text-left">
              <h2 className="font-display text-lg font-bold text-white">Microsoft Sign-In</h2>
              <button
                onClick={cancelMicrosoftLogin}
                className="text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <p className="text-xs text-slate-300">
              Open Microsoft Link in your browser and enter this one-time code:
            </p>

            <div className="surface-subtle rounded-2xl p-4 flex items-center justify-center gap-3">
              <span className="font-mono text-2xl font-bold tracking-widest text-sky-300">
                {msSession.userCode}
              </span>
              <button
                onClick={() => {
                  navigator.clipboard.writeText(msSession.userCode);
                  setCopiedCode(true);
                  setTimeout(() => setCopiedCode(false), 1800);
                }}
                className="p-2 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 cursor-pointer"
                title="Copy Code"
              >
                {copiedCode ? (
                  <Check className="w-4 h-4 text-emerald-400" />
                ) : (
                  <Copy className="w-4 h-4" />
                )}
              </button>
            </div>

            <button
              onClick={() => launcherApi.openExternalUrl(msSession.verificationUri)}
              className="w-full py-2.5 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-semibold text-sm flex items-center justify-center gap-2 cursor-pointer"
            >
              <ExternalLink className="w-4 h-4" />
              Open {msSession.verificationUri}
            </button>

            <div className="text-xs text-slate-400 flex items-center justify-center gap-2">
              <RefreshCw className="w-3.5 h-3.5 animate-spin text-sky-400" />
              <span>{authStatus || 'Waiting for Microsoft authorization...'}</span>
            </div>
          </div>
        </div>
      )}

      {/* Offline Account Modal */}
      {showOfflineModal && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="glass-card rounded-2xl w-full max-w-sm p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-lg font-bold text-white">Add Offline Account</h2>
              <button
                onClick={() => setShowOfflineModal(false)}
                className="text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-slate-300">Username (1–16 chars)</label>
              <input
                maxLength={16}
                value={offlineName}
                onChange={(e) => setOfflineName(e.target.value)}
                onKeyDown={(e) => e.key === 'Enter' && handleAddOffline()}
                placeholder="PlayerName"
                className="w-full px-3 py-2 rounded-xl surface-subtle text-sm text-white focus:outline-none focus:border-sky-400"
              />
            </div>
            <div className="flex justify-end gap-2">
              <button
                onClick={() => setShowOfflineModal(false)}
                className="px-4 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-300 cursor-pointer"
              >
                Cancel
              </button>
              <button
                disabled={!offlineName.trim()}
                onClick={handleAddOffline}
                className="px-5 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 disabled:opacity-45 text-slate-950 text-xs font-bold cursor-pointer"
              >
                Add Account
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
