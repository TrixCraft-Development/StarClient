import { Component, type ReactNode, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  ArrowUpCircle,
  Cpu,
  ExternalLink,
  Play,
  ShieldAlert,
  Users,
  X,
} from 'lucide-react';
import { launcherApi } from './api/tauri';
import { AccountsView } from './components/AccountsView';
import { ConsoleView } from './components/ConsoleView';
import { ContentView } from './components/ContentView';
import { CrashDoctorModal } from './components/CrashDoctorModal';
import { HomePlayView } from './components/HomePlayView';
import { ProfilesView } from './components/ProfilesView';
import { SettingsView } from './components/SettingsView';
import { Sidebar } from './components/Sidebar';
import { SkinStudioView } from './components/SkinStudioView';
import { StarHubGalleryView } from './components/StarHubGalleryView';
import { StarPassView } from './components/StarPassView';
import { WorldEditorView } from './components/WorldEditorView';
import type {
  AccountPublic,
  ConsoleSession,
  CrashDiagnosis,
  DevJarInfo,
  JavaRuntime,
  LauncherSettings,
  LaunchProgressEvent,
  ModCompatIssue,
  NavTab,
  Profile,
  RunningInstanceState,
  StartupTiming,
  SystemInfo,
  UpdateCheckResult,
} from './types/launcher';
import { getRankColorTheme } from './utils/cosmeticArt';

class ViewErrorBoundary extends Component<
  { viewKey: string; children: ReactNode },
  { error: Error | null }
> {
  state: { error: Error | null } = { error: null };

  static getDerivedStateFromError(error: Error) {
    return { error };
  }

  componentDidUpdate(prevProps: { viewKey: string }) {
    if (prevProps.viewKey !== this.props.viewKey && this.state.error) {
      this.setState({ error: null });
    }
  }

  render() {
    if (this.state.error) {
      return (
        <div className="m-7 p-6 rounded-2xl glass-card border border-rose-500/40 text-sm text-rose-200 space-y-3">
          <div className="font-bold text-rose-300 flex items-center gap-2">
            <AlertCircle className="w-4 h-4" />
            View Error ({this.props.viewKey})
          </div>
          <pre className="text-xs font-mono text-rose-200/90 whitespace-pre-wrap bg-slate-950/60 p-3 rounded-xl">
            {this.state.error.message}
          </pre>
          <button
            onClick={() => this.setState({ error: null })}
            className="px-3.5 py-1.5 rounded-xl bg-rose-500/20 border border-rose-400/40 text-xs font-semibold cursor-pointer"
          >
            Retry View
          </button>
        </div>
      );
    }
    return this.props.children;
  }
}

export function App() {
  const [activeTab, setActiveTab] = useState<NavTab>('play');
  const [profiles, setProfiles] = useState<Profile[]>([]);
  const [activeProfileId, setActiveProfileId] = useState<string | null>(null);
  const [accounts, setAccounts] = useState<AccountPublic[]>([]);
  const [settings, setSettings] = useState<LauncherSettings>({
    defaultRamMb: 4096,
    defaultGcPreset: 'zgc',
    downloadConcurrency: 10,
    devBuildLibsDir: null,
    autoSyncDevStarclient: true,
    updateManifestUrl: null,
    autoCheckUpdates: true,
  });
  const [systemInfo, setSystemInfo] = useState<SystemInfo | null>(null);
  const [devJar, setDevJar] = useState<DevJarInfo | null>(null);
  const [javaRuntimes, setJavaRuntimes] = useState<JavaRuntime[]>([]);

  const [launchProgressByProfile, setLaunchProgressByProfile] = useState<
    Record<string, LaunchProgressEvent>
  >({});
  const [runningInstances, setRunningInstances] = useState<RunningInstanceState[]>([]);
  const [consoleSessions, setConsoleSessions] = useState<Record<string, ConsoleSession>>({});
  const [activeConsoleTab, setActiveConsoleTab] = useState<string>('ALL');
  const [latestStartupTiming, setLatestStartupTiming] = useState<StartupTiming | null>(null);
  const [errorBanner, setErrorBanner] = useState<string | null>(null);
  const [crashDoctorDiag, setCrashDoctorDiag] = useState<CrashDiagnosis | null>(null);

  const [showCreateModal, setShowCreateModal] = useState(false);
  const [showImportModal, setShowImportModal] = useState(false);

  const [pendingAccountPick, setPendingAccountPick] = useState<{
    profile: Profile;
    quickPlayServer: string | null;
  } | null>(null);

  const [pendingCompatWarning, setPendingCompatWarning] = useState<{
    profile: Profile;
    quickPlayServer: string | null;
    issues: ModCompatIssue[];
  } | null>(null);
  const [disablingCompat, setDisablingCompat] = useState(false);

  const [updateInfo, setUpdateInfo] = useState<UpdateCheckResult | null>(null);
  const [updateBannerDismissed, setUpdateBannerDismissed] = useState(false);

  const [ramWarning, setRamWarning] = useState<{
    profile: Profile;
    accountUuid: string | null;
    quickPlayServer: string | null;
    currentRamMb: number;
    projectedRamMb: number;
    totalRamMb: number;
  } | null>(null);

  const profilesRef = useRef<Profile[]>([]);
  profilesRef.current = profiles;

  const refreshProfiles = useCallback(async () => {
    const [list, activeId] = await launcherApi.getProfiles();
    setProfiles(list);
    setActiveProfileId(activeId);
  }, []);

  const refreshJava = useCallback(async () => {
    const runtimes = await launcherApi.listJavaRuntimes();
    setJavaRuntimes(runtimes);
  }, []);

  useEffect(() => {
    Promise.all([
      refreshProfiles(),
      launcherApi.getAccounts().then(setAccounts),
      launcherApi.getSettings().then((loadedSettings) => {
        setSettings(loadedSettings);
        if (loadedSettings.autoCheckUpdates !== false) {
          launcherApi
            .checkForUpdates(null)
            .then((res) => {
              if (res.launcherUpdateAvailable || res.modUpdateAvailable) {
                setUpdateInfo(res);
              }
            })
            .catch(() => {});
        }
      }),
      launcherApi.getSystemInfo().then(setSystemInfo),
      launcherApi.getDevJarInfo().then(setDevJar),
      refreshJava(),
      launcherApi.getRunningInstances().then((list) => {
        setRunningInstances(list);
        if (list.length > 0) {
          setConsoleSessions((prev) => {
            const next = { ...prev };
            for (const inst of list) {
              if (!next[inst.instanceId]) {
                next[inst.instanceId] = {
                  instanceId: inst.instanceId,
                  profileId: inst.profileId,
                  profileName: inst.profileName,
                  slotNumber: inst.slotNumber,
                  accountUsername: inst.accountUsername,
                  isSandbox: inst.isSandbox,
                  pid: inst.pid,
                  ramMb: inst.ramMb,
                  status: 'running',
                  exitCode: null,
                  logs: [],
                  startupTiming: null,
                  crashDiagnosis: null,
                };
              }
            }
            return next;
          });
        }
      }),
    ]).catch((e) => setErrorBanner(String(e)));
  }, [refreshProfiles, refreshJava]);

  useEffect(() => {
    const unsubs: Promise<() => void>[] = [
      launcherApi.onLaunchProgress((ev) => {
        setLaunchProgressByProfile((prev) => ({ ...prev, [ev.profileId]: ev }));
      }),
      launcherApi.onGameStarted((ev) => {
        setRunningInstances((prev) => [
          ...prev.filter((i) => i.instanceId !== ev.instanceId),
          ev,
        ]);
        setLaunchProgressByProfile((prev) => {
          const next = { ...prev };
          delete next[ev.profileId];
          return next;
        });
        setConsoleSessions((prev) => ({
          ...prev,
          [ev.instanceId]: {
            instanceId: ev.instanceId,
            profileId: ev.profileId,
            profileName: ev.profileName,
            slotNumber: ev.slotNumber,
            accountUsername: ev.accountUsername,
            isSandbox: ev.isSandbox,
            pid: ev.pid,
            ramMb: ev.ramMb,
            status: 'running',
            exitCode: null,
            logs: prev[ev.instanceId]?.logs ?? [],
            startupTiming: prev[ev.instanceId]?.startupTiming ?? null,
            crashDiagnosis: prev[ev.instanceId]?.crashDiagnosis ?? null,
          },
        }));
      }),
      launcherApi.onGameLog((ev) => {
        setConsoleSessions((prev) => {
          const existing = prev[ev.instanceId];
          const prof = profilesRef.current.find((p) => p.id === ev.profileId);
          const session: ConsoleSession = existing ?? {
            instanceId: ev.instanceId,
            profileId: ev.profileId,
            profileName: prof?.name ?? ev.profileId,
            slotNumber: 1,
            accountUsername: '',
            isSandbox: false,
            pid: 0,
            ramMb: prof?.ramMb ?? 4096,
            status: 'running',
            exitCode: null,
            logs: [],
            startupTiming: null,
            crashDiagnosis: null,
          };
          const logs =
            session.logs.length >= 1500
              ? [...session.logs.slice(session.logs.length - 1200), ev]
              : [...session.logs, ev];
          return {
            ...prev,
            [ev.instanceId]: { ...session, logs },
          };
        });
      }),
      launcherApi.onStartupTiming((timing) => {
        setLatestStartupTiming(timing);
        setConsoleSessions((prev) => {
          const existing = prev[timing.instanceId];
          if (!existing) return prev;
          return {
            ...prev,
            [timing.instanceId]: { ...existing, startupTiming: timing },
          };
        });
      }),
      launcherApi.onCrashDiagnosis((diag: CrashDiagnosis) => {
        setConsoleSessions((prev) => {
          const existing = prev[diag.instanceId];
          if (!existing) return prev;
          return {
            ...prev,
            [diag.instanceId]: {
              ...existing,
              status: 'crashed',
              crashDiagnosis: diag,
            },
          };
        });
        setActiveConsoleTab(diag.instanceId);
        setActiveTab('console');
        setCrashDoctorDiag(diag);
      }),
      launcherApi.onGameExit((ev) => {
        setRunningInstances((prev) => prev.filter((i) => i.instanceId !== ev.instanceId));
        setConsoleSessions((prev) => {
          const existing = prev[ev.instanceId];
          if (!existing) return prev;
          return {
            ...prev,
            [ev.instanceId]: {
              ...existing,
              status: existing.status === 'crashed' ? 'crashed' : 'exited',
              exitCode: ev.exitCode,
            },
          };
        });
      }),
      launcherApi.onLaunchError(([profileId, msg]) => {
        setLaunchProgressByProfile((prev) => {
          const next = { ...prev };
          delete next[profileId];
          return next;
        });
        setErrorBanner(msg);
      }),
    ];

    return () => {
      unsubs.forEach((p) => p.then((fn) => fn()));
    };
  }, []);

  const activeProfile = useMemo(
    () => profiles.find((p) => p.id === activeProfileId) ?? profiles[0] ?? null,
    [profiles, activeProfileId],
  );

  const activeAccount = useMemo(
    () => accounts.find((a) => a.active) ?? accounts[0] ?? null,
    [accounts],
  );

  const runningProfileIds = useMemo(
    () => new Set(runningInstances.map((i) => i.profileId)),
    [runningInstances],
  );

  const runningAccountUuids = useMemo(
    () => new Set(runningInstances.map((i) => i.accountUuid.toLowerCase())),
    [runningInstances],
  );

  const hasAnyCrash = useMemo(
    () => Object.values(consoleSessions).some((s) => s.status === 'crashed'),
    [consoleSessions],
  );

  const handleSelectProfile = async (id: string) => {
    setActiveProfileId(id);
    try {
      await launcherApi.setActiveProfile(id);
    } catch (e) {
      setErrorBanner(String(e));
    }
  };

  const executeLaunch = useCallback(
    async (
      profileId: string,
      accountUuid: string | null,
      quickPlayServer: string | null,
    ) => {
      setErrorBanner(null);
      setLaunchProgressByProfile((prev) => ({
        ...prev,
        [profileId]: {
          profileId,
          stage: 'init',
          message: quickPlayServer
            ? `Launching & joining ${quickPlayServer}...`
            : 'Starting launch sequence...',
          current: 0,
          total: 1,
          indeterminate: true,
        },
      }));
      try {
        await launcherApi.launchGame(profileId, accountUuid, quickPlayServer);
      } catch (e) {
        setLaunchProgressByProfile((prev) => {
          const next = { ...prev };
          delete next[profileId];
          return next;
        });
        setErrorBanner(String(e));
      }
    },
    [],
  );

  const checkRamAndLaunch = useCallback(
    (profile: Profile, accountUuid: string | null, quickPlayServer: string | null) => {
      const currentRamMb = runningInstances.reduce((sum, inst) => sum + inst.ramMb, 0);
      const projectedRamMb = currentRamMb + profile.ramMb;
      if (systemInfo && runningInstances.length > 0 && projectedRamMb > systemInfo.totalRamMb * 0.8) {
        setRamWarning({
          profile,
          accountUuid,
          quickPlayServer,
          currentRamMb,
          projectedRamMb,
          totalRamMb: systemInfo.totalRamMb,
        });
        return;
      }
      void executeLaunch(profile.id, accountUuid, quickPlayServer);
    },
    [runningInstances, systemInfo, executeLaunch],
  );

  const proceedAfterCompat = useCallback(
    (profile: Profile, quickPlayServer: string | null) => {
      // Pop up Account Picker when launching another instance while >=1 is running and multiple accounts exist
      if (runningInstances.length > 0 && accounts.length > 1) {
        setPendingAccountPick({ profile, quickPlayServer });
        return;
      }

      checkRamAndLaunch(profile, activeAccount?.uuid ?? null, quickPlayServer);
    },
    [runningInstances.length, accounts.length, activeAccount?.uuid, checkRamAndLaunch],
  );

  const handleRequestLaunch = useCallback(
    async (profileId: string, quickPlayServer?: string | null) => {
      const profile = profiles.find((p) => p.id === profileId);
      if (!profile) return;
      const srv = quickPlayServer ?? null;

      try {
        const report = await launcherApi.inspectModCompatibility(profileId);
        const errors = report.issues.filter((i) => i.severity === 'error');
        if (errors.length > 0) {
          setPendingCompatWarning({ profile, quickPlayServer: srv, issues: errors });
          return;
        }
      } catch {
        // Non-fatal: continue launch if compat check fails unexpectedly
      }

      proceedAfterCompat(profile, srv);
    },
    [profiles, proceedAfterCompat],
  );

  const anyProgress = Object.values(launchProgressByProfile)[0] ?? null;

  return (
    <div className="flex h-screen w-screen bg-[#080D18] text-slate-100 overflow-hidden">
      <Sidebar
        activeTab={activeTab}
        onSelectTab={setActiveTab}
        activeAccount={activeAccount}
        runningInstances={runningInstances}
        hasCrash={hasAnyCrash}
      />

      <main className="flex-1 min-w-0 h-screen overflow-y-auto flex flex-col relative">
        <ViewErrorBoundary viewKey={activeTab}>
          {updateInfo &&
            !updateBannerDismissed &&
            (updateInfo.launcherUpdateAvailable || updateInfo.modUpdateAvailable) && (
              <div className="mx-7 mt-5 px-4 py-3 rounded-xl bg-sky-500/15 border border-sky-400/40 text-sky-100 text-xs flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-2.5 min-w-0">
                  <ArrowUpCircle className="w-4 h-4 text-sky-300 shrink-0" />
                  <div className="min-w-0">
                    <span className="font-bold text-white">
                      {updateInfo.launcherUpdateAvailable
                        ? `Launcher v${updateInfo.latestLauncherVersion} available`
                        : `Star Client mod update ready (${updateInfo.latestModLabel})`}
                    </span>
                    <span className="text-slate-300 ml-2">{updateInfo.note}</span>
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  {updateInfo.modUpdateAvailable &&
                    updateInfo.latestModSource &&
                    activeProfile &&
                    !runningProfileIds.has(activeProfile.id) && (
                      <button
                        onClick={async () => {
                          try {
                            await launcherApi.applyStarclientModUpdate(
                              activeProfile.id,
                              updateInfo.latestModSource!,
                            );
                            const refreshed = await launcherApi.checkForUpdates(activeProfile.id);
                            setUpdateInfo(refreshed);
                          } catch (e) {
                            setErrorBanner(String(e));
                          }
                        }}
                        className="px-2.5 py-1 rounded-lg bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-[11px] cursor-pointer"
                      >
                        Update Mod Now
                      </button>
                    )}
                  {updateInfo.launcherUpdateAvailable && updateInfo.launcherDownloadUrl && (
                    <button
                      onClick={() => launcherApi.openExternalUrl(updateInfo.launcherDownloadUrl!)}
                      className="px-2.5 py-1 rounded-lg bg-sky-400 hover:bg-sky-300 text-slate-950 font-bold text-[11px] flex items-center gap-1 cursor-pointer"
                    >
                      <ExternalLink className="w-3 h-3" />
                      Download
                    </button>
                  )}
                  <button
                    onClick={() => setActiveTab('settings')}
                    className="px-2.5 py-1 rounded-lg surface-subtle text-[11px] font-semibold text-slate-200 cursor-pointer"
                  >
                    Details
                  </button>
                  <button
                    onClick={() => setUpdateBannerDismissed(true)}
                    className="p-1 text-slate-400 hover:text-white cursor-pointer"
                    title="Dismiss"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            )}

          {errorBanner && (
            <div className="mx-7 mt-5 px-4 py-3 rounded-xl bg-rose-500/15 border border-rose-500/35 text-rose-200 text-xs flex items-center justify-between gap-3">
              <span className="flex items-center gap-2">
                <AlertCircle className="w-4 h-4 text-rose-400 shrink-0" />
                <span>{errorBanner}</span>
              </span>
              <button
                onClick={() => setErrorBanner(null)}
                className="text-rose-300 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          )}

          {activeTab === 'play' && (
            <HomePlayView
              profiles={profiles}
              activeProfile={activeProfile}
              activeAccount={activeAccount}
              devJar={devJar}
              launchProgressByProfile={launchProgressByProfile}
              runningInstances={runningInstances}
              startupTiming={latestStartupTiming}
              onSelectProfile={handleSelectProfile}
              onUpdateProfile={(updated) => {
                launcherApi
                  .updateProfile(updated)
                  .then(() => refreshProfiles())
                  .catch((e) => setErrorBanner(String(e)));
              }}
              onLaunch={handleRequestLaunch}
              onKillInstance={(instanceId) =>
                launcherApi.killRunningInstance(instanceId).catch((e) => setErrorBanner(String(e)))
              }
              onKillAll={() =>
                launcherApi.killAllRunningInstances().catch((e) => setErrorBanner(String(e)))
              }
              onOpenInstanceLogs={(instanceId) => {
                setActiveConsoleTab(instanceId);
                setActiveTab('console');
              }}
              onOpenFolder={(id) => launcherApi.openProfileFolder(id)}
              onNavigate={setActiveTab}
              onOpenModrinthImport={() => {
                setActiveTab('profiles');
                setShowImportModal(true);
              }}
              onOpenCreateProfile={() => {
                setActiveTab('profiles');
                setShowCreateModal(true);
              }}
            />
          )}

          {activeTab === 'profiles' && (
            <ProfilesView
              profiles={profiles}
              activeProfileId={activeProfile?.id ?? null}
              systemInfo={systemInfo}
              javaRuntimes={javaRuntimes}
              showCreateModal={showCreateModal}
              showImportModal={showImportModal}
              onSetShowCreateModal={setShowCreateModal}
              onSetShowImportModal={setShowImportModal}
              onProfilesChanged={refreshProfiles}
              onSelectAndPlay={(id) => {
                handleSelectProfile(id);
                setActiveTab('play');
                handleRequestLaunch(id);
              }}
              onError={setErrorBanner}
            />
          )}

          {activeTab === 'accounts' && (
            <AccountsView
              accounts={accounts}
              onAccountsUpdated={setAccounts}
              onError={setErrorBanner}
            />
          )}

          {activeTab === 'content' && (
            <ContentView
              activeProfile={activeProfile}
              isProfileRunning={
                activeProfile ? runningProfileIds.has(activeProfile.id) : false
              }
              onProfileImported={refreshProfiles}
              onError={setErrorBanner}
            />
          )}

          {activeTab === 'studio' && (
            <SkinStudioView
              activeProfile={activeProfile}
              activeAccount={activeAccount}
              onError={setErrorBanner}
            />
          )}

          {activeTab === 'worlds' && (
            <WorldEditorView
              activeProfile={activeProfile}
              isProfileRunning={
                activeProfile ? runningProfileIds.has(activeProfile.id) : false
              }
              onError={setErrorBanner}
            />
          )}

          {activeTab === 'starclient' && (
            <StarHubGalleryView activeProfile={activeProfile} onError={setErrorBanner} />
          )}

          {activeTab === 'starpass' && (
            <StarPassView
              activeProfile={activeProfile}
              activeAccount={activeAccount}
              onError={setErrorBanner}
            />
          )}

          {activeTab === 'console' && (
            <ConsoleView
              sessions={consoleSessions}
              activeTabId={activeConsoleTab}
              onSelectTab={setActiveConsoleTab}
              onDismissSession={(instanceId) => {
                setConsoleSessions((prev) => {
                  const next = { ...prev };
                  delete next[instanceId];
                  return next;
                });
                if (activeConsoleTab === instanceId) {
                  setActiveConsoleTab('ALL');
                }
              }}
              onClearLogs={(instanceId) => {
                if (!instanceId || instanceId === 'ALL') {
                  setConsoleSessions((prev) => {
                    const next: Record<string, ConsoleSession> = {};
                    for (const [id, sess] of Object.entries(prev)) {
                      if (sess.status === 'running') {
                        next[id] = { ...sess, logs: [], crashDiagnosis: null };
                      }
                    }
                    return next;
                  });
                } else {
                  setConsoleSessions((prev) => {
                    const target = prev[instanceId];
                    if (!target) return prev;
                    return {
                      ...prev,
                      [instanceId]: { ...target, logs: [], crashDiagnosis: null },
                    };
                  });
                }
              }}
              onKillInstance={(instanceId) =>
                launcherApi.killRunningInstance(instanceId).catch((e) => setErrorBanner(String(e)))
              }
              onKillAll={() =>
                launcherApi.killAllRunningInstances().catch((e) => setErrorBanner(String(e)))
              }
              onOpenCrashDoctor={(diag) => setCrashDoctorDiag(diag)}
            />
          )}

          {activeTab === 'settings' && (
            <SettingsView
              settings={settings}
              systemInfo={systemInfo}
              devJar={devJar}
              activeProfile={activeProfile}
              isActiveProfileRunning={
                activeProfile ? runningProfileIds.has(activeProfile.id) : false
              }
              javaRuntimes={javaRuntimes}
              progress={anyProgress}
              onSettingsSaved={async (next) => {
                setSettings(next);
                setDevJar(await launcherApi.getDevJarInfo());
              }}
              onUpdateCheckResult={(res) => {
                setUpdateInfo(res);
                setUpdateBannerDismissed(false);
              }}
              onRefreshJava={refreshJava}
              onError={setErrorBanner}
            />
          )}
        </ViewErrorBoundary>
      </main>

      {/* Secondary Instance Account Picker Modal */}
      {crashDoctorDiag && (
        <CrashDoctorModal
          diagnosis={crashDoctorDiag}
          onClose={() => setCrashDoctorDiag(null)}
          onProfilesChanged={refreshProfiles}
          onError={(msg) => setErrorBanner(msg)}
        />
      )}

      {pendingCompatWarning && (
        <div
          onClick={() => setPendingCompatWarning(null)}
          className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="glass-card rounded-2xl w-full max-w-lg p-6 border border-rose-400/50 space-y-4 shadow-2xl"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <div className="w-10 h-10 rounded-xl bg-rose-500/20 border border-rose-400/40 flex items-center justify-center text-rose-300 shrink-0">
                  <ShieldAlert className="w-5 h-5" />
                </div>
                <div>
                  <h2 className="font-display text-lg font-bold text-white">
                    Incompatible Mods Detected
                  </h2>
                  <div className="text-xs text-rose-300">
                    {pendingCompatWarning.profile.name} • MC {pendingCompatWarning.profile.mcVersion}
                  </div>
                </div>
              </div>
              <button
                onClick={() => setPendingCompatWarning(null)}
                className="p-1.5 rounded-lg surface-subtle text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-2 max-h-60 overflow-y-auto pr-1">
              {pendingCompatWarning.issues.map((iss, idx) => (
                <div
                  key={`${iss.jarFileName}-${iss.modId}-${idx}`}
                  className="surface-subtle rounded-xl p-3 text-xs space-y-1"
                >
                  <div className="font-mono font-semibold text-white">{iss.jarFileName}</div>
                  <div className="text-rose-200/90">{iss.reason}</div>
                </div>
              ))}
            </div>

            <div className="flex flex-wrap items-center justify-end gap-2 pt-1">
              <button
                onClick={() => setPendingCompatWarning(null)}
                className="px-4 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-200 cursor-pointer"
              >
                Cancel
              </button>
              <button
                onClick={() => {
                  const pending = pendingCompatWarning;
                  setPendingCompatWarning(null);
                  proceedAfterCompat(pending.profile, pending.quickPlayServer);
                }}
                className="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-slate-200 cursor-pointer"
              >
                Launch Anyway
              </button>
              <button
                disabled={disablingCompat || runningProfileIds.has(pendingCompatWarning.profile.id)}
                onClick={async () => {
                  const pending = pendingCompatWarning;
                  setDisablingCompat(true);
                  try {
                    const uniqueJars = Array.from(
                      new Set(pending.issues.map((i) => i.jarFileName)),
                    );
                    for (const jar of uniqueJars) {
                      await launcherApi.disableProfileMod(pending.profile.id, jar);
                    }
                    setPendingCompatWarning(null);
                    proceedAfterCompat(pending.profile, pending.quickPlayServer);
                  } catch (e) {
                    setErrorBanner(String(e));
                  } finally {
                    setDisablingCompat(false);
                  }
                }}
                className="px-4 py-2 rounded-xl bg-rose-500 hover:bg-rose-400 disabled:opacity-45 text-slate-950 font-bold text-xs cursor-pointer"
              >
                {disablingCompat ? 'Disabling...' : 'Disable Incompatible & Continue'}
              </button>
            </div>
          </div>
        </div>
      )}

      {pendingAccountPick && (
        <div
          onClick={() => setPendingAccountPick(null)}
          className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="glass-card rounded-2xl w-full max-w-md p-6 border border-sky-400/40 space-y-4 shadow-2xl"
          >
            <div className="flex items-start justify-between gap-3">
              <div>
                <div className="text-[11px] font-bold uppercase tracking-wider text-sky-300 flex items-center gap-1.5">
                  <Users className="w-3.5 h-3.5" />
                  Select Account for New Instance
                </div>
                <h2 className="font-display text-lg font-bold text-white mt-0.5">
                  {pendingAccountPick.profile.name}
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  {pendingAccountPick.quickPlayServer
                    ? `Direct connect: ${pendingAccountPick.quickPlayServer}`
                    : runningProfileIds.has(pendingAccountPick.profile.id)
                    ? 'Launching into an isolated sandbox folder (#2+)'
                    : 'Choose which account to sign into this instance with'}
                </p>
              </div>
              <button
                onClick={() => setPendingAccountPick(null)}
                className="p-1.5 rounded-lg surface-subtle text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-2 max-h-72 overflow-y-auto pr-1">
              {accounts.map((acc) => {
                const inGame = runningAccountUuids.has(acc.uuid.toLowerCase());
                const rankTheme =
                  acc.rank && acc.rank !== 'USER' ? getRankColorTheme(acc.rank) : null;
                return (
                  <button
                    key={acc.uuid}
                    onClick={() => {
                      const target = pendingAccountPick;
                      setPendingAccountPick(null);
                      checkRamAndLaunch(target.profile, acc.uuid, target.quickPlayServer);
                    }}
                    className="w-full p-3 rounded-xl surface-subtle hover:border-sky-400/50 transition flex items-center justify-between gap-3 text-left cursor-pointer"
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <img
                        src={`https://mc-heads.net/avatar/${acc.uuid}/48`}
                        alt={acc.username}
                        className="w-9 h-9 rounded-lg bg-slate-800 pixelated shrink-0"
                      />
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5">
                          {rankTheme && (
                            <span style={{ color: rankTheme.hex }} className="text-xs leading-none">
                              ★
                            </span>
                          )}
                          <span className="text-sm font-bold text-white truncate">
                            {acc.username}
                          </span>
                          {rankTheme && acc.rank && (
                            <span
                              className="px-1.5 py-0 rounded text-[9px] font-bold uppercase border"
                              style={{
                                backgroundColor: rankTheme.bg,
                                borderColor: rankTheme.border,
                                color: rankTheme.text,
                              }}
                            >
                              {acc.rank}
                            </span>
                          )}
                        </div>
                        <div className="text-[11px] text-slate-400">
                          {acc.accountType === 'microsoft' ? 'Microsoft' : 'Offline'}
                        </div>
                      </div>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      {inGame && (
                        <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-amber-500/20 text-amber-300 border border-amber-400/35">
                          In-Game
                        </span>
                      )}
                      <span className="p-1.5 rounded-lg bg-sky-500/15 text-sky-300">
                        <Play className="w-3.5 h-3.5 fill-current" />
                      </span>
                    </div>
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* 80% System RAM Budget Warning Modal */}
      {ramWarning && (
        <div
          onClick={() => setRamWarning(null)}
          className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="glass-card rounded-2xl w-full max-w-md p-6 border border-amber-400/50 space-y-4 shadow-2xl"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <div className="w-10 h-10 rounded-xl bg-amber-500/20 border border-amber-400/40 flex items-center justify-center text-amber-300 shrink-0">
                  <AlertTriangle className="w-5 h-5" />
                </div>
                <div>
                  <h2 className="font-display text-lg font-bold text-white">
                    High Memory Allocation
                  </h2>
                  <div className="text-xs text-amber-300">
                    Exceeds 80% of system RAM
                  </div>
                </div>
              </div>
              <button
                onClick={() => setRamWarning(null)}
                className="p-1.5 rounded-lg surface-subtle text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="surface-subtle rounded-xl p-3.5 space-y-2 text-xs">
              <div className="flex justify-between">
                <span className="text-slate-400">Currently Running ({runningInstances.length})</span>
                <span className="font-mono text-slate-200">
                  {(ramWarning.currentRamMb / 1024).toFixed(1)} GB
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">New ({ramWarning.profile.name})</span>
                <span className="font-mono text-sky-300">
                  +{(ramWarning.profile.ramMb / 1024).toFixed(1)} GB
                </span>
              </div>
              <div className="flex justify-between pt-2 border-t border-slate-800 font-bold">
                <span className="text-amber-300 flex items-center gap-1.5">
                  <Cpu className="w-3.5 h-3.5" />
                  Projected Total
                </span>
                <span className="font-mono text-amber-200">
                  {(ramWarning.projectedRamMb / 1024).toFixed(1)} /{' '}
                  {(ramWarning.totalRamMb / 1024).toFixed(1)} GB
                </span>
              </div>
            </div>

            <p className="text-xs text-slate-400 leading-relaxed">
              Running all of these instances together may cause stuttering or out-of-memory crashes
              if other apps are open.
            </p>

            <div className="flex items-center justify-end gap-2 pt-1">
              <button
                onClick={() => setRamWarning(null)}
                className="px-4 py-2 rounded-xl surface-subtle text-xs font-semibold text-slate-200 cursor-pointer"
              >
                Cancel
              </button>
              <button
                onClick={() => {
                  const w = ramWarning;
                  setRamWarning(null);
                  void executeLaunch(w.profile.id, w.accountUuid, w.quickPlayServer);
                }}
                className="px-4 py-2 rounded-xl bg-amber-400 hover:bg-amber-300 text-slate-950 font-bold text-xs cursor-pointer"
              >
                Launch Anyway
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export default App;
