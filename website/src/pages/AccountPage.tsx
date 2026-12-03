import React, { useEffect, useMemo, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import {
  CheckCircle2,
  Gift,
  KeyRound,
  Link2,
  ShoppingBag,
  Sparkles,
  Trash2,
  UserPlus,
} from 'lucide-react';
import { apiFetch, CosmeticCatalogItem, formatEur } from '../api';
import { useAuth } from '../context/AuthContext';
import { CapeThumbnail, McAvatar, RARITY_COLORS } from '../components/CapePreview';

export const AccountPage: React.FC = () => {
  const { loading, user, mcAccounts, activeMc, setActiveMcUuid, orders, applySessionPayload, pushToast } = useAuth();
  const [linkCode, setLinkCode] = useState('');
  const [linkUsername, setLinkUsername] = useState('');
  const [promoCode, setPromoCode] = useState('');
  const [catalog, setCatalog] = useState<CosmeticCatalogItem[]>([]);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    apiFetch<{ cosmetics: CosmeticCatalogItem[] }>('/api/store/catalog')
      .then((d) => setCatalog(d.cosmetics || []))
      .catch(() => {});
  }, []);

  const ownedCosmetics = useMemo(() => {
    if (!activeMc) return [];
    const staffAll = ['DEVELOPER', 'ADMIN', 'OWNER'].includes(activeMc.rank);
    const set = new Set(activeMc.unlockedCosmetics || ['starclient_official']);
    return catalog.filter((c) => staffAll || set.has(c.id));
  }, [activeMc, catalog]);

  if (!loading && !user) {
    return <Navigate to="/login" replace />;
  }

  const handleLinkCode = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!linkCode.trim()) return;
    setBusy(true);
    try {
      const res = await apiFetch<any>('/api/account/link-code', {
        method: 'POST',
        body: JSON.stringify({ code: linkCode.trim() }),
      });
      applySessionPayload(res);
      setLinkCode('');
      pushToast(res.message || 'Minecraft account verified & linked!', 'success');
    } catch (err: any) {
      pushToast(err.message || 'Invalid link code.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleLinkUsername = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!linkUsername.trim()) return;
    setBusy(true);
    try {
      const res = await apiFetch<any>('/api/account/link-username', {
        method: 'POST',
        body: JSON.stringify({ username: linkUsername.trim() }),
      });
      applySessionPayload(res);
      setLinkUsername('');
      pushToast(res.message || 'Minecraft account linked!', 'success');
    } catch (err: any) {
      pushToast(err.message || 'Could not link username.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleUnlink = async (uuid: string) => {
    setBusy(true);
    try {
      const res = await apiFetch<any>(`/api/account/unlink/${encodeURIComponent(uuid)}`, { method: 'DELETE' });
      applySessionPayload(res);
      pushToast('Unlinked Minecraft account.', 'info');
    } catch (err: any) {
      pushToast(err.message || 'Failed to unlink.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleRedeem = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeMc) {
      pushToast('Link a Minecraft account first to redeem promo codes!', 'error');
      return;
    }
    if (!promoCode.trim()) return;
    setBusy(true);
    try {
      const res = await apiFetch<any>('/api/account/redeem', {
        method: 'POST',
        body: JSON.stringify({ code: promoCode.trim(), mcUuid: activeMc.uuid }),
      });
      applySessionPayload(res);
      setPromoCode('');
      pushToast(res.message || 'Promo code redeemed!', 'success');
    } catch (err: any) {
      pushToast(err.message || 'Failed to redeem promo code.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 py-12 space-y-8">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <span className="text-xs font-bold uppercase tracking-widest text-sky-400">Account Portal</span>
          <h1 className="text-3xl sm:text-4xl font-black text-white mt-1">
            Welcome, {user?.username || 'Player'}
          </h1>
          <p className="text-sm text-slate-400 mt-1">
            {user?.email} • Manage linked Minecraft accounts, Star Coins, cosmetics wardrobe &amp; receipts.
          </p>
        </div>
        <Link
          to="/store"
          className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-gradient-to-r from-amber-500 to-orange-500 hover:from-amber-400 hover:to-orange-400 text-slate-950 font-extrabold text-sm transition self-start sm:self-auto"
        >
          <ShoppingBag className="w-4 h-4" />
          <span>Open Store</span>
        </Link>
      </div>

      {/* Top Grid: Linked MC Accounts + Link Forms + Promo Code */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Column 1: Linked Minecraft Accounts */}
        <div className="glass-card rounded-2xl p-6 space-y-4 lg:col-span-2">
          <div className="flex items-center justify-between">
            <h2 className="text-lg font-extrabold text-white">Linked Minecraft Accounts ({mcAccounts.length})</h2>
            <span className="text-xs text-slate-400">Click an account to inspect its wardrobe</span>
          </div>

          {mcAccounts.length === 0 ? (
            <div className="rounded-xl bg-slate-950/70 border border-dashed border-slate-700 p-6 text-center text-sm text-slate-400">
              No Minecraft accounts linked yet. Link one on the right using an in-game 6-character code or your Minecraft
              username!
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
              {mcAccounts.map((acc) => {
                const selected = activeMc?.uuid === acc.uuid;
                return (
                  <div
                    key={acc.uuid}
                    onClick={() => setActiveMcUuid(acc.uuid)}
                    className={`cursor-pointer rounded-xl p-4 border transition flex items-start justify-between gap-3 ${
                      selected
                        ? 'bg-sky-500/15 border-sky-400/60 shadow-[0_0_24px_rgba(56,189,248,0.14)]'
                        : 'bg-slate-950/70 border-slate-800 hover:border-slate-600'
                    }`}
                  >
                    <div className="flex items-start gap-3 min-w-0">
                      <McAvatar username={acc.username} size={42} />
                      <div className="min-w-0">
                        <div className="flex items-center gap-2 flex-wrap">
                          <span className="font-bold text-white truncate">{acc.username}</span>
                          <span
                            className="text-[10px] font-extrabold px-1.5 py-0.5 rounded uppercase"
                            style={{
                              color: acc.rankMeta.color,
                              backgroundColor: `${acc.rankMeta.color}22`,
                            }}
                          >
                            {acc.rank}
                          </span>
                        </div>
                        <div className="text-xs text-amber-300 font-bold mt-1">
                          🪙 {acc.starCoins.toLocaleString()} Star Coins
                        </div>
                        <div className="text-[10px] font-mono text-slate-500 mt-1 truncate">{acc.uuid}</div>
                        {acc.verifiedVia === 'INGAME_CODE' && (
                          <div className="inline-flex items-center gap-1 text-[10px] text-emerald-400 mt-1">
                            <CheckCircle2 className="w-3 h-3" /> Verified In-Game
                          </div>
                        )}
                      </div>
                    </div>

                    <button
                      onClick={(e) => {
                        e.stopPropagation();
                        handleUnlink(acc.uuid);
                      }}
                      title="Unlink account"
                      className="p-1.5 rounded-lg text-slate-500 hover:text-rose-400 hover:bg-rose-500/15 transition"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                );
              })}
            </div>
          )}

          {/* Promo / Gift Code Redeemer */}
          <form onSubmit={handleRedeem} className="pt-4 border-t border-slate-800 space-y-2.5">
            <div className="flex items-center justify-between text-xs">
              <span className="font-bold text-amber-300 inline-flex items-center gap-1.5">
                <Gift className="w-3.5 h-3.5" /> Redeem Promo or Gift Code
              </span>
              <span className="text-slate-500">Try: STARLAUNCH or WELCOME2026</span>
            </div>
            <div className="flex gap-2">
              <input
                type="text"
                value={promoCode}
                onChange={(e) => setPromoCode(e.target.value.toUpperCase())}
                placeholder="Enter code (e.g. STARLAUNCH)..."
                className="flex-1 px-3.5 py-2 rounded-xl bg-slate-950/90 border border-slate-700 focus:border-amber-400 focus:outline-none text-sm font-mono text-white"
              />
              <button
                disabled={busy || !activeMc}
                type="submit"
                className="px-5 py-2 rounded-xl bg-amber-500/20 hover:bg-amber-500/35 border border-amber-400/50 text-amber-200 font-bold text-sm transition disabled:opacity-40"
              >
                Redeem
              </button>
            </div>
          </form>
        </div>

        {/* Column 2: Link New Minecraft Account */}
        <div className="glass-card rounded-2xl p-6 space-y-5">
          <h2 className="text-lg font-extrabold text-white flex items-center gap-2">
            <Link2 className="w-5 h-5 text-sky-400" />
            <span>Link Minecraft Account</span>
          </h2>

          {/* Verified In-Game Link Code */}
          <form onSubmit={handleLinkCode} className="space-y-2.5">
            <label className="block text-xs font-bold text-emerald-300 flex items-center gap-1.5">
              <KeyRound className="w-3.5 h-3.5" /> Verified In-Game Link Code
            </label>
            <p className="text-[11px] text-slate-400 leading-relaxed">
              In Star Client, open <strong>Cosmetics Studio → 🪙 Wallet (+) → Generate Link Code</strong> and paste the
              code here.
            </p>
            <div className="flex gap-2">
              <input
                type="text"
                value={linkCode}
                onChange={(e) => setLinkCode(e.target.value.toUpperCase())}
                placeholder="STAR-XXXXXX"
                className="flex-1 px-3 py-2 rounded-xl bg-slate-950/90 border border-slate-700 focus:border-emerald-400 focus:outline-none text-xs font-mono text-white"
              />
              <button
                disabled={busy}
                type="submit"
                className="px-4 py-2 rounded-xl bg-emerald-500/20 hover:bg-emerald-500/30 border border-emerald-400/40 text-emerald-200 font-bold text-xs transition"
              >
                Verify
              </button>
            </div>
          </form>

          <div className="border-t border-slate-800 pt-4">
            <form onSubmit={handleLinkUsername} className="space-y-2.5">
              <label className="block text-xs font-bold text-sky-300 flex items-center gap-1.5">
                <UserPlus className="w-3.5 h-3.5" /> Quick Username / UUID Link
              </label>
              <div className="flex gap-2">
                <input
                  type="text"
                  value={linkUsername}
                  onChange={(e) => setLinkUsername(e.target.value)}
                  placeholder="Minecraft username or UUID"
                  className="flex-1 px-3 py-2 rounded-xl bg-slate-950/90 border border-slate-700 focus:border-sky-400 focus:outline-none text-xs text-white"
                />
                <button
                  disabled={busy}
                  type="submit"
                  className="px-4 py-2 rounded-xl bg-sky-500/20 hover:bg-sky-500/30 border border-sky-400/40 text-sky-200 font-bold text-xs transition"
                >
                  Link
                </button>
              </div>
            </form>
          </div>
        </div>
      </div>

      {/* Unlocked Cosmetics Wardrobe */}
      {activeMc && (
        <div className="glass-card rounded-2xl p-6 space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2.5">
              <Sparkles className="w-5 h-5 text-amber-400" />
              <h2 className="text-lg font-extrabold text-white">
                {activeMc.username}&apos;s Unlocked Wardrobe ({ownedCosmetics.length} / {catalog.length})
              </h2>
            </div>
            <Link to="/store" className="text-xs font-semibold text-sky-400 hover:underline">
              Browse more in Store →
            </Link>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6 gap-3.5">
            {ownedCosmetics.slice(0, 24).map((item) => {
              const color = RARITY_COLORS[item.rarity] || '#94A3B8';
              return (
                <div
                  key={item.id}
                  className="rounded-xl bg-slate-950/75 border border-slate-800 p-3 flex flex-col items-center text-center gap-2"
                >
                  <CapeThumbnail item={item} size="sm" />
                  <div className="text-xs font-bold text-white line-clamp-1">{item.displayName}</div>
                  <span
                    className="text-[9px] font-extrabold px-1.5 py-0.5 rounded"
                    style={{ color, backgroundColor: `${color}22` }}
                  >
                    {item.rarity}
                  </span>
                </div>
              );
            })}
          </div>
          {ownedCosmetics.length > 24 && (
            <div className="text-xs text-slate-400 text-center">
              + {ownedCosmetics.length - 24} more unlocked cosmetics available in-game!
            </div>
          )}
        </div>
      )}

      {/* Order History */}
      <div className="glass-card rounded-2xl p-6 space-y-4">
        <h2 className="text-lg font-extrabold text-white">Order &amp; Receipt History</h2>
        {orders.length === 0 ? (
          <p className="text-sm text-slate-400">No store orders yet.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="text-slate-400 border-b border-slate-800">
                <tr>
                  <th className="py-2.5 pr-4">Order #</th>
                  <th className="py-2.5 pr-4">Item</th>
                  <th className="py-2.5 pr-4">Recipient</th>
                  <th className="py-2.5 pr-4">Price</th>
                  <th className="py-2.5 pr-4">Status</th>
                  <th className="py-2.5">Date</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {orders.map((o) => (
                  <tr key={o.id}>
                    <td className="py-3 pr-4 font-mono text-sky-300">{o.order_number}</td>
                    <td className="py-3 pr-4 font-semibold">
                      {o.product_name} {o.is_gift ? <span className="text-purple-300">(Gift)</span> : null}
                    </td>
                    <td className="py-3 pr-4">{o.target_mc_username}</td>
                    <td className="py-3 pr-4 font-bold text-amber-300">{formatEur(o.amount_cents)}</td>
                    <td className="py-3 pr-4">
                      <span className="px-2 py-0.5 rounded bg-emerald-500/20 text-emerald-300 font-bold">
                        {o.status}
                      </span>
                    </td>
                    <td className="py-3 text-slate-400">{o.created_at?.slice(0, 16)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};
