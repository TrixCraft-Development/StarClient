import React, { useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { Download, ShoppingBag, Shield, User, LogOut, Menu, X, ChevronDown } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { McAvatar } from './CapePreview';

export const Navbar: React.FC = () => {
  const { user, mcAccounts, activeMc, setActiveMcUuid, logout } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [acctDropdown, setAcctDropdown] = useState(false);

  const navItemClass = ({ isActive }: { isActive: boolean }) =>
    `px-3.5 py-2 rounded-lg text-sm font-medium transition-all ${
      isActive
        ? 'bg-sky-500/15 text-sky-300 border border-sky-400/30 shadow-[0_0_20px_rgba(56,189,248,0.12)]'
        : 'text-slate-300 hover:text-white hover:bg-slate-800/60 border border-transparent'
    }`;

  return (
    <header className="sticky top-0 z-40 border-b border-slate-800/80 bg-[#070B14]/85 backdrop-blur-xl">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4">
        {/* Brand Logo */}
        <Link to="/" className="flex items-center gap-3 group shrink-0">
          <img
            src="/assets/brand/logo.png"
            alt="Star Client"
            className="w-9 h-9 rounded-xl shadow-[0_0_20px_rgba(56,189,248,0.35)] group-hover:scale-105 transition-transform"
          />
          <div className="leading-tight">
            <div className="font-extrabold tracking-tight text-white flex items-center gap-1.5">
              <span>STAR CLIENT</span>
              <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-sky-500/20 text-sky-300 border border-sky-400/30">
                26.2
              </span>
            </div>
            <div className="text-[11px] text-slate-400">Next-Gen Fabric Client</div>
          </div>
        </Link>

        {/* Desktop Nav */}
        <nav className="hidden md:flex items-center gap-1">
          <NavLink to="/" end className={navItemClass}>
            Home
          </NavLink>
          <NavLink to="/store" className={navItemClass}>
            <span className="inline-flex items-center gap-1.5">
              <ShoppingBag className="w-3.5 h-3.5 text-amber-400" />
              Store
            </span>
          </NavLink>
          <NavLink to="/news" className={navItemClass}>
            News
          </NavLink>
          <NavLink to="/changelog" className={navItemClass}>
            Changelog
          </NavLink>
          <NavLink to="/download" className={navItemClass}>
            Download
          </NavLink>
          {user?.isAdmin && (
            <NavLink to="/admin" className={navItemClass}>
              <span className="inline-flex items-center gap-1.5 text-rose-300">
                <Shield className="w-3.5 h-3.5" />
                Admin
              </span>
            </NavLink>
          )}
        </nav>

        {/* Right Wallet & Account Controls */}
        <div className="hidden md:flex items-center gap-2.5">
          {user && activeMc && (
            <div className="relative">
              <button
                onClick={() => setAcctDropdown((v) => !v)}
                className="flex items-center gap-2 px-3 py-1.5 rounded-xl bg-slate-900/90 border border-amber-400/30 hover:border-amber-400/60 transition text-xs"
              >
                <McAvatar username={activeMc.username} size={20} />
                <span className="font-semibold text-slate-200">{activeMc.username}</span>
                <span className="px-1.5 py-0.5 rounded bg-amber-500/20 text-amber-300 font-bold">
                  🪙 {activeMc.starCoins.toLocaleString()}
                </span>
                {mcAccounts.length > 1 && <ChevronDown className="w-3.5 h-3.5 text-slate-400" />}
              </button>

              {acctDropdown && mcAccounts.length > 1 && (
                <div
                  onMouseLeave={() => setAcctDropdown(false)}
                  className="absolute right-0 mt-2 w-60 rounded-xl glass-card p-1.5 z-50"
                >
                  <div className="px-2.5 py-1 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                    Switch Active MC Account
                  </div>
                  {mcAccounts.map((acc) => (
                    <button
                      key={acc.uuid}
                      onClick={() => {
                        setActiveMcUuid(acc.uuid);
                        setAcctDropdown(false);
                      }}
                      className={`w-full flex items-center justify-between px-2.5 py-2 rounded-lg text-xs transition ${
                        acc.uuid === activeMc.uuid
                          ? 'bg-sky-500/20 text-white'
                          : 'text-slate-300 hover:bg-slate-800/70'
                      }`}
                    >
                      <span className="flex items-center gap-2">
                        <McAvatar username={acc.username} size={20} />
                        <span className="font-medium">{acc.username}</span>
                      </span>
                      <span className="text-amber-300 font-semibold">🪙 {acc.starCoins.toLocaleString()}</span>
                    </button>
                  ))}
                </div>
              )}
            </div>
          )}

          {user ? (
            <div className="flex items-center gap-2">
              <Link
                to="/account"
                className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-slate-800/80 hover:bg-slate-700/80 border border-slate-700 text-sm font-medium text-slate-100 transition"
              >
                <User className="w-4 h-4 text-sky-400" />
                <span>{user.username}</span>
              </Link>
              <button
                onClick={logout}
                title="Sign Out"
                className="p-2 rounded-xl bg-slate-900/80 hover:bg-rose-500/20 border border-slate-800 hover:border-rose-500/40 text-slate-400 hover:text-rose-300 transition"
              >
                <LogOut className="w-4 h-4" />
              </button>
            </div>
          ) : (
            <Link
              to="/login"
              className="px-4 py-2 rounded-xl bg-slate-800/80 hover:bg-slate-700/80 border border-slate-700 text-sm font-semibold text-white transition"
            >
              Sign In
            </Link>
          )}

          <Link
            to="/download"
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-sm font-bold text-white shadow-[0_0_24px_rgba(56,189,248,0.35)] transition"
          >
            <Download className="w-4 h-4" />
            <span>Download</span>
          </Link>
        </div>

        {/* Mobile menu button */}
        <button
          onClick={() => setMobileOpen((v) => !v)}
          className="md:hidden p-2 rounded-lg bg-slate-900 border border-slate-800 text-slate-300"
        >
          {mobileOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
        </button>
      </div>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div className="md:hidden border-t border-slate-800 bg-[#0B1120] px-4 py-4 flex flex-col gap-2">
          <NavLink onClick={() => setMobileOpen(false)} to="/" end className={navItemClass}>
            Home
          </NavLink>
          <NavLink onClick={() => setMobileOpen(false)} to="/store" className={navItemClass}>
            Store
          </NavLink>
          <NavLink onClick={() => setMobileOpen(false)} to="/news" className={navItemClass}>
            News
          </NavLink>
          <NavLink onClick={() => setMobileOpen(false)} to="/changelog" className={navItemClass}>
            Changelog
          </NavLink>
          <NavLink onClick={() => setMobileOpen(false)} to="/download" className={navItemClass}>
            Download
          </NavLink>
          <NavLink onClick={() => setMobileOpen(false)} to={user ? '/account' : '/login'} className={navItemClass}>
            {user ? `Account (${user.username})` : 'Sign In / Register'}
          </NavLink>
          {user?.isAdmin && (
            <NavLink onClick={() => setMobileOpen(false)} to="/admin" className={navItemClass}>
              Admin Panel
            </NavLink>
          )}
        </div>
      )}
    </header>
  );
};
