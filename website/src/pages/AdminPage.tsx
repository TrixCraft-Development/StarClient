import React, { useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { Shield, Users, ShoppingBag, Download, Coins, Plus, Trash2 } from 'lucide-react';
import { apiFetch, formatEur } from '../api';
import { useAuth } from '../context/AuthContext';

export const AdminPage: React.FC = () => {
  const { loading, user, pushToast } = useAuth();
  const [tab, setTab] = useState<'PLAYERS' | 'PROMOS' | 'NEWS' | 'CHANGELOG'>('PLAYERS');
  const [data, setData] = useState<any>(null);

  // Player Grant form
  const [grantTarget, setGrantTarget] = useState('');
  const [grantCoins, setGrantCoins] = useState('500');
  const [grantRank, setGrantRank] = useState('');
  const [grantCosmetic, setGrantCosmetic] = useState('');

  // Promo form
  const [promoCode, setPromoCode] = useState('');
  const [promoCoins, setPromoCoins] = useState('250');
  const [promoCosmetic, setPromoCosmetic] = useState('');
  const [promoRank, setPromoRank] = useState('');
  const [promoMaxUses, setPromoMaxUses] = useState('100');

  // News form
  const [newsTitle, setNewsTitle] = useState('');
  const [newsSummary, setNewsSummary] = useState('');
  const [newsCategory, setNewsCategory] = useState('Update');
  const [newsContent, setNewsContent] = useState('');
  const [newsPinned, setNewsPinned] = useState(false);

  // Changelog form
  const [clVersion, setClVersion] = useState('v0.16');
  const [clTitle, setClTitle] = useState('');
  const [clSummary, setClSummary] = useState('');
  const [clLines, setClLines] = useState('NEW: Added awesome new feature\nFIXED: Squashed a tricky bug');

  const loadOverview = async () => {
    try {
      const res = await apiFetch('/api/admin/overview');
      setData(res);
    } catch {
      // ignore if non-admin
    }
  };

  useEffect(() => {
    if (user?.isAdmin) loadOverview();
  }, [user]);

  if (!loading && (!user || !user.isAdmin)) {
    return <Navigate to="/" replace />;
  }

  const submitPlayerGrant = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const res = await apiFetch<any>('/api/admin/player-grant', {
        method: 'POST',
        body: JSON.stringify({
          usernameOrUuid: grantTarget,
          addCoins: Number(grantCoins) || 0,
          setRank: grantRank || undefined,
          cosmeticId: grantCosmetic || undefined,
        }),
      });
      pushToast(res.message || 'Player updated!', 'success');
      setGrantTarget('');
      loadOverview();
    } catch (err: any) {
      pushToast(err.message, 'error');
    }
  };

  const submitPromo = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await apiFetch('/api/admin/promo-codes', {
        method: 'POST',
        body: JSON.stringify({
          code: promoCode,
          coinsReward: Number(promoCoins) || 0,
          cosmeticId: promoCosmetic || null,
          grantRank: promoRank || null,
          maxUses: Number(promoMaxUses) || 100,
        }),
      });
      pushToast(`Promo code ${promoCode.toUpperCase()} saved!`, 'success');
      setPromoCode('');
      loadOverview();
    } catch (err: any) {
      pushToast(err.message, 'error');
    }
  };

  const deletePromo = async (code: string) => {
    try {
      await apiFetch(`/api/admin/promo-codes/${encodeURIComponent(code)}`, { method: 'DELETE' });
      pushToast(`Deleted promo ${code}`, 'info');
      loadOverview();
    } catch (err: any) {
      pushToast(err.message, 'error');
    }
  };

  const submitNews = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await apiFetch('/api/admin/news', {
        method: 'POST',
        body: JSON.stringify({
          title: newsTitle,
          summary: newsSummary,
          category: newsCategory,
          contentMd: newsContent,
          pinned: newsPinned,
        }),
      });
      pushToast('News post published!', 'success');
      setNewsTitle('');
      setNewsSummary('');
      setNewsContent('');
    } catch (err: any) {
      pushToast(err.message, 'error');
    }
  };

  const submitChangelog = async (e: React.FormEvent) => {
    e.preventDefault();
    const entries = clLines
      .split('\n')
      .map((l) => l.trim())
      .filter(Boolean)
      .map((line) => {
        const idx = line.indexOf(':');
        if (idx > 0 && idx <= 10) {
          return { tag: line.slice(0, idx).trim().toUpperCase(), text: line.slice(idx + 1).trim() };
        }
        return { tag: 'NEW', text: line };
      });
    try {
      await apiFetch('/api/admin/changelogs', {
        method: 'POST',
        body: JSON.stringify({
          version: clVersion,
          title: clTitle,
          summary: clSummary,
          entries,
        }),
      });
      pushToast(`Changelog ${clVersion} published!`, 'success');
      setClTitle('');
      setClSummary('');
    } catch (err: any) {
      pushToast(err.message, 'error');
    }
  };

  const m = data?.metrics || { totalUsers: 0, totalMc: 0, totalOrders: 0, revenueCents: 0, totalDownloads: 0 };

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 py-10 space-y-8">
      <div className="flex items-center gap-3">
        <div className="w-10 h-10 rounded-xl bg-rose-500/15 border border-rose-400/35 flex items-center justify-center text-rose-300">
          <Shield className="w-5 h-5" />
        </div>
        <div>
          <h1 className="font-display text-3xl font-bold text-white">Star Client Owner Admin</h1>
          <p className="text-xs text-slate-400">
            Manage live player ranks, Star Coins grants, promo codes, news, and release changelogs.
          </p>
        </div>
      </div>

      {/* Metrics */}
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-4">
        {[
          { label: 'Web Users', value: m.totalUsers, icon: Users, color: 'text-sky-400' },
          { label: 'MC Accounts', value: m.totalMc, icon: Shield, color: 'text-sky-400' },
          { label: 'Store Orders', value: m.totalOrders, icon: ShoppingBag, color: 'text-slate-300' },
          { label: 'Revenue (Sandbox)', value: formatEur(m.revenueCents), icon: Coins, color: 'text-amber-300' },
          { label: 'JAR Downloads', value: m.totalDownloads, icon: Download, color: 'text-slate-300' },
        ].map((card) => {
          const Icon = card.icon;
          return (
            <div key={card.label} className="glass-card rounded-xl p-4 space-y-1">
              <div className="flex items-center justify-between text-xs text-slate-400">
                <span>{card.label}</span>
                <Icon className={`w-4 h-4 ${card.color}`} />
              </div>
              <div className="font-display text-2xl font-bold text-white">{card.value}</div>
            </div>
          );
        })}
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap gap-2">
        {(['PLAYERS', 'PROMOS', 'NEWS', 'CHANGELOG'] as const).map((t) => (
          <button
            key={t}
            onClick={() => setTab(t)}
            className={`px-4 py-2 rounded-xl text-xs font-bold border transition ${
              tab === t
                ? 'bg-rose-500/20 text-rose-200 border-rose-400/50'
                : 'bg-slate-900/70 text-slate-400 border-slate-800 hover:text-white'
            }`}
          >
            {t === 'PLAYERS'
              ? 'Players & Grants'
              : t === 'PROMOS'
              ? 'Promo Codes'
              : t === 'NEWS'
              ? 'Publish News'
              : 'Publish Changelog'}
          </button>
        ))}
      </div>

      {tab === 'PLAYERS' && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <form onSubmit={submitPlayerGrant} className="glass-card rounded-xl p-6 space-y-4">
            <h2 className="font-display text-base font-bold text-white">Grant Coins / Rank / Cosmetic</h2>
            <div>
              <label className="block text-xs text-slate-300 mb-1">Minecraft Username or UUID</label>
              <input
                required
                value={grantTarget}
                onChange={(e) => setGrantTarget(e.target.value)}
                placeholder="e.g. Nitrox_XD"
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
              />
            </div>
            <div>
              <label className="block text-xs text-slate-300 mb-1">Add / Subtract Star Coins</label>
              <input
                type="number"
                value={grantCoins}
                onChange={(e) => setGrantCoins(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
              />
            </div>
            <div>
              <label className="block text-xs text-slate-300 mb-1">Set Rank (optional)</label>
              <select
                value={grantRank}
                onChange={(e) => setGrantRank(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
              >
                <option value="">(Keep current rank)</option>
                {['USER', 'PREMIUM', 'PARTNER', 'QA', 'MODERATOR', 'DEVELOPER', 'ADMIN', 'OWNER'].map((r) => (
                  <option key={r} value={r}>
                    {r}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs text-slate-300 mb-1">Unlock Cosmetic ID (optional)</label>
              <input
                value={grantCosmetic}
                onChange={(e) => setGrantCosmetic(e.target.value)}
                placeholder="e.g. dragon_void, 2011, angel_halo"
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm font-mono text-white"
              />
            </div>
            <button
              type="submit"
              className="w-full py-2.5 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-extrabold text-sm transition"
            >
              Apply Player Grant
            </button>
          </form>

          <div className="glass-card rounded-xl p-6 lg:col-span-2 overflow-x-auto">
            <h2 className="font-display text-base font-bold text-white mb-4">Registered Minecraft Accounts</h2>
            <table className="w-full text-left text-xs">
              <thead className="text-slate-400 border-b border-slate-800">
                <tr>
                  <th className="py-2 pr-3">MC Username</th>
                  <th className="py-2 pr-3">Web User</th>
                  <th className="py-2 pr-3">Rank</th>
                  <th className="py-2 pr-3">Star Coins</th>
                  <th className="py-2">Verified</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60 text-slate-200">
                {(data?.players || []).map((p: any) => (
                  <tr
                    key={p.uuid}
                    onClick={() => setGrantTarget(p.mc_username)}
                    className="hover:bg-slate-800/40 cursor-pointer"
                  >
                    <td className="py-2.5 pr-3 font-bold text-white">{p.mc_username}</td>
                    <td className="py-2.5 pr-3 text-slate-400">{p.web_username || '—'}</td>
                    <td className="py-2.5 pr-3 font-bold text-sky-300">{p.rank}</td>
                    <td className="py-2.5 pr-3 font-bold text-amber-300">🪙 {(p.star_coins || 0).toLocaleString()}</td>
                    <td className="py-2.5 text-slate-400">{p.verified_via}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'PROMOS' && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <form onSubmit={submitPromo} className="glass-card rounded-xl p-6 space-y-4">
            <h2 className="font-display text-base font-bold text-white flex items-center gap-2">
              <Plus className="w-4 h-4 text-amber-400" /> Create Promo / Gift Code
            </h2>
            <input
              required
              value={promoCode}
              onChange={(e) => setPromoCode(e.target.value.toUpperCase())}
              placeholder="CODE (e.g. WINTER500)"
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm font-mono text-white"
            />
            <div className="grid grid-cols-2 gap-3">
              <input
                type="number"
                value={promoCoins}
                onChange={(e) => setPromoCoins(e.target.value)}
                placeholder="Coins"
                className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
              />
              <input
                type="number"
                value={promoMaxUses}
                onChange={(e) => setPromoMaxUses(e.target.value)}
                placeholder="Max Uses"
                className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
              />
            </div>
            <input
              value={promoCosmetic}
              onChange={(e) => setPromoCosmetic(e.target.value)}
              placeholder="Optional Cosmetic ID (e.g. galaxy_nebula)"
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs font-mono text-white"
            />
            <select
              value={promoRank}
              onChange={(e) => setPromoRank(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white"
            >
              <option value="">No Rank Reward</option>
              <option value="PREMIUM">Grant PREMIUM Rank</option>
              <option value="PARTNER">Grant PARTNER Rank</option>
            </select>
            <button
              type="submit"
              className="w-full py-2.5 rounded-xl bg-amber-500 hover:bg-amber-400 text-slate-950 font-extrabold text-sm"
            >
              Save Promo Code
            </button>
          </form>

          <div className="glass-card rounded-xl p-6 lg:col-span-2 space-y-3">
            <h2 className="font-display text-base font-bold text-white">Active Promo Codes</h2>
            {(data?.promoCodes || []).map((c: any) => (
              <div
                key={c.code}
                className="flex items-center justify-between gap-4 p-3.5 rounded-xl bg-slate-950/80 border border-slate-800 text-xs"
              >
                <div>
                  <span className="font-mono font-bold text-amber-300 text-sm">{c.code}</span>
                  <div className="text-slate-400 mt-0.5">
                    +{c.coins_reward} 🪙 {c.cosmetic_id ? `• +${c.cosmetic_id}` : ''}{' '}
                    {c.grant_rank ? `• +${c.grant_rank}` : ''} • Used {c.used_count}/{c.max_uses}
                  </div>
                </div>
                <button
                  onClick={() => deletePromo(c.code)}
                  className="p-2 rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-500/15"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'NEWS' && (
        <form onSubmit={submitNews} className="glass-card rounded-xl p-6 max-w-3xl space-y-4">
          <h2 className="font-display text-lg font-bold text-white">Publish News Article</h2>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <input
              required
              value={newsTitle}
              onChange={(e) => setNewsTitle(e.target.value)}
              placeholder="Article Title"
              className="sm:col-span-2 px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
            />
            <select
              value={newsCategory}
              onChange={(e) => setNewsCategory(e.target.value)}
              className="px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
            >
              <option value="Update">Update</option>
              <option value="Release">Release</option>
              <option value="Store">Store</option>
              <option value="Event">Event</option>
              <option value="Community">Community</option>
            </select>
          </div>
          <input
            required
            value={newsSummary}
            onChange={(e) => setNewsSummary(e.target.value)}
            placeholder="Short summary shown on news cards..."
            className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
          />
          <textarea
            required
            rows={7}
            value={newsContent}
            onChange={(e) => setNewsContent(e.target.value)}
            placeholder="Full Markdown content (supports ### headings, **bold**, `code`, and - lists)..."
            className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white font-mono"
          />
          <label className="inline-flex items-center gap-2 text-xs text-slate-300">
            <input type="checkbox" checked={newsPinned} onChange={(e) => setNewsPinned(e.target.checked)} />
            <span>Pin as Featured Banner on /news</span>
          </label>
          <div>
            <button
              type="submit"
              className="px-6 py-2.5 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-extrabold text-sm"
            >
              Publish Article
            </button>
          </div>
        </form>
      )}

      {tab === 'CHANGELOG' && (
        <form onSubmit={submitChangelog} className="glass-card rounded-xl p-6 max-w-3xl space-y-4">
          <h2 className="font-display text-lg font-bold text-white">Publish Version Changelog</h2>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <input
              required
              value={clVersion}
              onChange={(e) => setClVersion(e.target.value)}
              placeholder="v0.16"
              className="px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm font-mono text-white"
            />
            <input
              required
              value={clTitle}
              onChange={(e) => setClTitle(e.target.value)}
              placeholder="Release Headline"
              className="sm:col-span-2 px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
            />
          </div>
          <input
            required
            value={clSummary}
            onChange={(e) => setClSummary(e.target.value)}
            placeholder="One-sentence summary of this update..."
            className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
          />
          <textarea
            rows={6}
            value={clLines}
            onChange={(e) => setClLines(e.target.value)}
            placeholder="One entry per line: TAG: Description (NEW / PERF / IMPROVED / FIXED)"
            className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-xs font-mono text-white"
          />
          <button
            type="submit"
            className="px-6 py-2.5 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-extrabold text-sm"
          >
            Publish Changelog
          </button>
        </form>
      )}
    </div>
  );
};
