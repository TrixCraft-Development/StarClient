import React, { createContext, useContext, useEffect, useState, useCallback } from 'react';
import { apiFetch, LinkedMcAccount, OrderRecord, WebUser } from '../api';

interface ToastItem {
  id: number;
  message: string;
  type: 'success' | 'error' | 'info';
}

interface AuthContextValue {
  loading: boolean;
  user: WebUser | null;
  mcAccounts: LinkedMcAccount[];
  activeMc: LinkedMcAccount | null;
  setActiveMcUuid: (uuid: string) => void;
  orders: OrderRecord[];
  refreshSession: () => Promise<void>;
  applySessionPayload: (payload: any) => void;
  logout: () => Promise<void>;
  pushToast: (message: string, type?: 'success' | 'error' | 'info') => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [loading, setLoading] = useState(true);
  const [user, setUser] = useState<WebUser | null>(null);
  const [mcAccounts, setMcAccounts] = useState<LinkedMcAccount[]>([]);
  const [orders, setOrders] = useState<OrderRecord[]>([]);
  const [selectedUuid, setSelectedUuid] = useState<string>(() => localStorage.getItem('sc_active_mc') || '');
  const [toasts, setToasts] = useState<ToastItem[]>([]);

  const pushToast = useCallback((message: string, type: 'success' | 'error' | 'info' = 'success') => {
    const id = Date.now() + Math.random();
    setToasts((prev) => [...prev.slice(-3), { id, message, type }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4200);
  }, []);

  const applySessionPayload = useCallback((data: any) => {
    setUser(data?.user || null);
    const accounts: LinkedMcAccount[] = data?.mcAccounts || [];
    setMcAccounts(accounts);
    setOrders(data?.orders || []);
    if (accounts.length > 0) {
      setSelectedUuid((prev) => {
        if (prev && accounts.some((a) => a.uuid === prev)) return prev;
        localStorage.setItem('sc_active_mc', accounts[0].uuid);
        return accounts[0].uuid;
      });
    }
  }, []);

  const refreshSession = useCallback(async () => {
    try {
      const data = await apiFetch('/api/auth/me');
      applySessionPayload(data);
    } catch {
      setUser(null);
      setMcAccounts([]);
      setOrders([]);
    } finally {
      setLoading(false);
    }
  }, [applySessionPayload]);

  useEffect(() => {
    refreshSession();
  }, [refreshSession]);

  const setActiveMcUuid = (uuid: string) => {
    setSelectedUuid(uuid);
    localStorage.setItem('sc_active_mc', uuid);
  };

  const logout = async () => {
    await apiFetch('/api/auth/logout', { method: 'POST' });
    setUser(null);
    setMcAccounts([]);
    setOrders([]);
    pushToast('Signed out successfully.', 'info');
  };

  const activeMc = mcAccounts.find((a) => a.uuid === selectedUuid) || mcAccounts[0] || null;

  return (
    <AuthContext.Provider
      value={{
        loading,
        user,
        mcAccounts,
        activeMc,
        setActiveMcUuid,
        orders,
        refreshSession,
        applySessionPayload,
        logout,
        pushToast,
      }}
    >
      {children}

      {/* Global Slide-in Glassmorphic Toast Stack */}
      <div className="fixed bottom-5 right-5 z-50 flex flex-col gap-2.5 pointer-events-none max-w-sm">
        {toasts.map((t) => {
          const border =
            t.type === 'error'
              ? 'border-rose-500/60 bg-rose-950/85 text-rose-100'
              : t.type === 'info'
              ? 'border-sky-500/60 bg-slate-900/90 text-sky-100'
              : 'border-emerald-500/60 bg-slate-900/90 text-emerald-100';
          return (
            <div
              key={t.id}
              className={`pointer-events-auto px-4 py-3 rounded-xl border backdrop-blur-xl shadow-2xl text-sm font-medium flex items-center gap-2.5 ${border}`}
            >
              <span>{t.type === 'error' ? '✕' : t.type === 'info' ? '✦' : '✓'}</span>
              <span>{t.message}</span>
            </div>
          );
        })}
      </div>
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
