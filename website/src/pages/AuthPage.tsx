import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { LogIn, UserPlus } from 'lucide-react';
import { apiFetch } from '../api';
import { useAuth } from '../context/AuthContext';

export const AuthPage: React.FC<{ defaultMode?: 'login' | 'register' }> = ({ defaultMode = 'login' }) => {
  const [mode, setMode] = useState<'login' | 'register'>(defaultMode);
  const [email, setEmail] = useState('');
  const [username, setUsername] = useState('');
  const [loginId, setLoginId] = useState('');
  const [password, setPassword] = useState('');
  const [mcUsername, setMcUsername] = useState('');
  const [busy, setBusy] = useState(false);

  const { applySessionPayload, pushToast } = useAuth();
  const navigate = useNavigate();

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      const payload =
        mode === 'login'
          ? await apiFetch('/api/auth/login', {
              method: 'POST',
              body: JSON.stringify({ login: loginId, password }),
            })
          : await apiFetch('/api/auth/register', {
              method: 'POST',
              body: JSON.stringify({ email, username, password, mcUsername }),
            });
      applySessionPayload(payload);
      pushToast(mode === 'login' ? 'Welcome back!' : 'Account created!', 'success');
      navigate('/account');
    } catch (err: any) {
      pushToast(err.message || 'Authentication failed.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="max-w-md mx-auto px-4 py-16">
      <div className="glass-card rounded-3xl p-7 sm:p-8 space-y-6">
        <div className="text-center space-y-2">
          <img src="/assets/brand/logo.png" alt="Star Client" className="w-12 h-12 rounded-2xl mx-auto" />
          <h1 className="text-2xl font-black text-white">
            {mode === 'login' ? 'Sign In to Star Client' : 'Create Star Client Account'}
          </h1>
          <p className="text-xs text-slate-400">
            Link your Minecraft account to manage Star Coins, unlocked cosmetics, and store orders.
          </p>
        </div>

        <div className="grid grid-cols-2 gap-2 p-1 rounded-xl bg-slate-950/80 border border-slate-800">
          <button
            type="button"
            onClick={() => setMode('login')}
            className={`py-2 rounded-lg text-xs font-bold transition ${
              mode === 'login' ? 'bg-sky-500/20 text-sky-300' : 'text-slate-400 hover:text-white'
            }`}
          >
            Sign In
          </button>
          <button
            type="button"
            onClick={() => setMode('register')}
            className={`py-2 rounded-lg text-xs font-bold transition ${
              mode === 'register' ? 'bg-sky-500/20 text-sky-300' : 'text-slate-400 hover:text-white'
            }`}
          >
            Create Account
          </button>
        </div>

        <form onSubmit={submit} className="space-y-4">
          {mode === 'login' ? (
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1.5">Email or Username</label>
              <input
                required
                type="text"
                value={loginId}
                onChange={(e) => setLoginId(e.target.value)}
                placeholder="admin@starclient.gg or Nitrox_XD"
                className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950/90 border border-slate-700 focus:border-sky-400 focus:outline-none text-sm text-white"
              />
            </div>
          ) : (
            <>
              <div>
                <label className="block text-xs font-semibold text-slate-300 mb-1.5">Email Address</label>
                <input
                  required
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="you@example.com"
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950/90 border border-slate-700 focus:border-sky-400 focus:outline-none text-sm text-white"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-slate-300 mb-1.5">Website Username</label>
                <input
                  required
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="YourHandle"
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950/90 border border-slate-700 focus:border-sky-400 focus:outline-none text-sm text-white"
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-slate-300 mb-1.5">
                  Minecraft Username <span className="text-slate-500 font-normal">(optional — can link later)</span>
                </label>
                <input
                  type="text"
                  value={mcUsername}
                  onChange={(e) => setMcUsername(e.target.value)}
                  placeholder="e.g. Notch"
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950/90 border border-slate-700 focus:border-sky-400 focus:outline-none text-sm text-white"
                />
              </div>
            </>
          )}

          <div>
            <label className="block text-xs font-semibold text-slate-300 mb-1.5">Password</label>
            <input
              required
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
              className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950/90 border border-slate-700 focus:border-sky-400 focus:outline-none text-sm text-white"
            />
          </div>

          <button
            disabled={busy}
            type="submit"
            className="w-full py-3 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white font-bold text-sm flex items-center justify-center gap-2 shadow-[0_0_24px_rgba(56,189,248,0.3)] transition disabled:opacity-50"
          >
            {mode === 'login' ? <LogIn className="w-4 h-4" /> : <UserPlus className="w-4 h-4" />}
            <span>{busy ? 'Please wait...' : mode === 'login' ? 'Sign In' : 'Create Account'}</span>
          </button>
        </form>

        {mode === 'login' && (
          <div className="rounded-xl bg-slate-950/70 border border-slate-800 p-3 text-[11px] text-slate-400">
            <strong className="text-sky-300">Owner Dev Login:</strong>{' '}
            <code className="text-slate-200">Nitrox_XD</code> / <code className="text-slate-200">starclient-admin</code>
          </div>
        )}
      </div>
    </div>
  );
};
