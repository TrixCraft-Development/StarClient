import React, { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Check,
  Gift,
  Lock,
  Search,
  ShoppingCart,
  Sparkles,
  Crown,
  X,
  CreditCard,
  Coins,
} from 'lucide-react';
import {
  apiFetch,
  computeEffectivePrice,
  CosmeticCatalogItem,
  formatEur,
  StoreProduct,
} from '../api';
import { useAuth } from '../context/AuthContext';
import { CapeThumbnail, McAvatar, RARITY_COLORS } from '../components/CapePreview';

type StoreTab = 'COINS' | 'RANKS' | 'COSMETICS';

export const StorePage: React.FC = () => {
  const { user, activeMc, applySessionPayload, refreshSession, pushToast } = useAuth();

  const [tab, setTab] = useState<StoreTab>('COINS');
  const [products, setProducts] = useState<StoreProduct[]>([]);
  const [cosmetics, setCosmetics] = useState<CosmeticCatalogItem[]>([]);
  const [stripeConfigured, setStripeConfigured] = useState(false);

  // Gift / Target Recipient state
  const [giftMode, setGiftMode] = useState(false);
  const [giftUsername, setGiftUsername] = useState('');

  // Cosmetics catalog filters
  const [cosType, setCosType] = useState<'ALL' | 'CAPE' | 'WINGS' | 'HEADWEAR' | 'PET' | 'AURA'>('ALL');
  const [cosRarity, setCosRarity] = useState<string>('ALL');
  const [cosQuery, setCosQuery] = useState('');

  // Checkout Modal
  const [checkoutProduct, setCheckoutProduct] = useState<StoreProduct | null>(null);
  const [busy, setBusy] = useState(false);
  const [receipt, setReceipt] = useState<{ order_number: string; product_name: string; target_mc_username: string } | null>(null);

  useEffect(() => {
    apiFetch<{ products: StoreProduct[]; cosmetics: CosmeticCatalogItem[]; stripeConfigured: boolean }>('/api/store/catalog')
      .then((d) => {
        setProducts(d.products || []);
        setCosmetics(d.cosmetics || []);
        setStripeConfigured(Boolean(d.stripeConfigured));
      })
      .catch(() => {});
  }, []);

  const coinPacks = useMemo(() => products.filter((p) => p.category === 'COINS'), [products]);
  const rankAndBundles = useMemo(
    () => products.filter((p) => p.category === 'RANK' || p.category === 'BUNDLE'),
    [products]
  );

  const ownedSet = useMemo(() => {
    const s = new Set<string>(['starclient_official']);
    if (activeMc?.unlockedCosmetics) {
      for (const id of activeMc.unlockedCosmetics) s.add(id);
    }
    return s;
  }, [activeMc]);

  const isStaffFree = activeMc ? ['DEVELOPER', 'ADMIN', 'OWNER'].includes(activeMc.rank) : false;
  const hasPremium = activeMc
    ? ['PREMIUM', 'PARTNER', 'QA', 'MODERATOR', 'DEVELOPER', 'ADMIN', 'OWNER'].includes(activeMc.rank)
    : false;

  const filteredCosmetics = useMemo(() => {
    const q = cosQuery.trim().toLowerCase();
    return cosmetics.filter((c) => {
      if (cosType !== 'ALL' && c.type !== cosType) return false;
      if (cosRarity !== 'ALL' && c.rarity !== cosRarity) return false;
      if (q && !c.displayName.toLowerCase().includes(q) && !c.description.toLowerCase().includes(q)) {
        return false;
      }
      return true;
    });
  }, [cosmetics, cosType, cosRarity, cosQuery]);

  const handleCheckout = async () => {
    if (!checkoutProduct) return;
    if (!giftMode && !activeMc && !giftUsername.trim()) {
      pushToast('Link a Minecraft account or enable Gift Mode with a username first!', 'error');
      return;
    }

    setBusy(true);
    try {
      const res = await apiFetch<any>('/api/store/checkout', {
        method: 'POST',
        body: JSON.stringify({
          productSku: checkoutProduct.sku,
          targetMcUuid: giftMode ? '' : activeMc?.uuid || '',
          isGift: giftMode || !activeMc,
          giftUsername: giftMode || !activeMc ? giftUsername.trim() : '',
        }),
      });
      if (res.session) applySessionPayload(res.session);
      else await refreshSession();
      setReceipt(res.order);
      setCheckoutProduct(null);
      pushToast(res.message || 'Purchase completed!', 'success');
    } catch (e: any) {
      pushToast(e.message || 'Checkout failed.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleUnlockCosmetic = async (item: CosmeticCatalogItem) => {
    if (!user || !activeMc) {
      pushToast('Sign in and link a Minecraft account to unlock cosmetics with Star Coins!', 'error');
      return;
    }
    setBusy(true);
    try {
      const res = await apiFetch<any>('/api/store/unlock-cosmetic', {
        method: 'POST',
        body: JSON.stringify({ cosmeticId: item.id, mcUuid: activeMc.uuid }),
      });
      applySessionPayload(res);
      pushToast(res.message || `Unlocked ${item.displayName}!`, 'success');
    } catch (e: any) {
      pushToast(e.message || 'Could not unlock cosmetic.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 py-10 space-y-8">
      {/* Header */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-6">
        <div>
          <span className="text-xs font-mono uppercase tracking-widest text-amber-400">Official Web Store</span>
          <h1 className="font-display text-3xl sm:text-4xl font-bold text-white mt-1">
            Star Coins, Ranks &amp; Cosmetics
          </h1>
          <p className="text-sm sm:text-base text-slate-400 mt-2 max-w-2xl">
            Every purchase is attached to a Minecraft Account UUID and syncs into Star Client when you open the game.
          </p>
        </div>

        {/* Target Recipient Bar */}
        <div className="glass-card rounded-xl p-4 min-w-[300px] space-y-3 border-amber-400/25">
          <div className="flex items-center justify-between gap-3">
            <span className="text-[11px] font-mono uppercase tracking-wider text-slate-400">
              {giftMode || !activeMc ? 'Recipient Username' : 'Delivering To Account'}
            </span>
            <button
              onClick={() => setGiftMode((v) => !v)}
              className={`inline-flex items-center gap-1.5 text-xs font-semibold px-2.5 py-1 rounded-md border transition ${
                giftMode
                  ? 'bg-sky-500/15 text-sky-300 border-sky-400/45'
                  : 'bg-slate-900 text-slate-300 border-slate-700 hover:text-white'
              }`}
            >
              <Gift className="w-3.5 h-3.5" />
              <span>{giftMode ? 'Buying as Gift' : 'Gift a Friend'}</span>
            </button>
          </div>

          {!giftMode && activeMc ? (
            <div className="flex items-center justify-between gap-3 surface-subtle rounded-lg px-3 py-2">
              <div className="flex items-center gap-2.5">
                <McAvatar username={activeMc.username} size={28} />
                <div>
                  <div className="text-sm font-bold text-white flex items-center gap-1.5">
                    <span>{activeMc.username}</span>
                    <span
                      className="text-[10px] font-mono font-bold px-1.5 py-0.5 rounded"
                      style={{
                        color: activeMc.rankMeta.color,
                        backgroundColor: `${activeMc.rankMeta.color}22`,
                      }}
                    >
                      {activeMc.rank}
                    </span>
                  </div>
                  <div className="text-[11px] text-amber-300 font-semibold">
                    🪙 {activeMc.starCoins.toLocaleString()} Star Coins
                  </div>
                </div>
              </div>
              <Link to="/account" className="text-xs text-sky-400 hover:underline">
                Switch
              </Link>
            </div>
          ) : (
            <div className="space-y-2">
              <input
                type="text"
                value={giftUsername}
                onChange={(e) => setGiftUsername(e.target.value)}
                placeholder="Enter Minecraft username..."
                className="w-full px-3 py-2 rounded-lg bg-slate-950/90 border border-slate-700 focus:border-amber-400 focus:outline-none text-sm text-white"
              />
              {!user && (
                <div className="text-[11px] text-slate-400">
                  Have a Star Client account?{' '}
                  <Link to="/login" className="text-sky-400 hover:underline">
                    Sign in
                  </Link>{' '}
                  to link your MC account &amp; spend Star Coins.
                </div>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Store Category Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-slate-800/80 pb-4">
        <button
          onClick={() => setTab('COINS')}
          className={`inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-semibold border transition ${
            tab === 'COINS'
              ? 'bg-amber-500/15 text-amber-200 border-amber-400/45 shadow-[0_0_18px_rgba(245,184,46,0.12)]'
              : 'bg-slate-900/70 text-slate-400 border-slate-800 hover:text-white'
          }`}
        >
          <Coins className="w-4 h-4 text-amber-400" />
          <span>Star Coin Packs</span>
        </button>

        <button
          onClick={() => setTab('RANKS')}
          className={`inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-semibold border transition ${
            tab === 'RANKS'
              ? 'bg-amber-500/15 text-amber-200 border-amber-400/45 shadow-[0_0_18px_rgba(245,184,46,0.12)]'
              : 'bg-slate-900/70 text-slate-400 border-slate-800 hover:text-white'
          }`}
        >
          <Crown className="w-4 h-4 text-amber-400" />
          <span>Ranks &amp; Bundles</span>
        </button>

        <button
          onClick={() => setTab('COSMETICS')}
          className={`inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-semibold border transition ${
            tab === 'COSMETICS'
              ? 'bg-sky-500/15 text-sky-200 border-sky-400/45 shadow-[0_0_18px_rgba(56,189,248,0.12)]'
              : 'bg-slate-900/70 text-slate-400 border-slate-800 hover:text-white'
          }`}
        >
          <Sparkles className="w-4 h-4 text-sky-400" />
          <span>Cosmetics Shop ({cosmetics.length})</span>
        </button>
      </div>

      {/* Receipt Banner after purchase */}
      {receipt && (
        <div className="glass-card rounded-xl p-5 border-emerald-400/45 bg-emerald-950/25 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-lg bg-emerald-500/20 border border-emerald-400/40 flex items-center justify-center text-emerald-300">
              <Check className="w-4 h-4" />
            </div>
            <div>
              <div className="font-display font-bold text-white">
                Order <span className="font-mono text-emerald-300">{receipt.order_number}</span> Delivered
              </div>
              <div className="text-xs text-slate-300">
                <strong>{receipt.product_name}</strong> credited to <strong>{receipt.target_mc_username}</strong>.
                Open Star Client in-game (or click Sync in Cosmetics Studio) to receive immediately.
              </div>
            </div>
          </div>
          <button onClick={() => setReceipt(null)} className="text-slate-400 hover:text-white">
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* TAB 1: STAR COIN PACKS */}
      {tab === 'COINS' && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
          {coinPacks.map((pack) => (
            <div
              key={pack.sku}
              className={`glass-card glass-card-gold-hover rounded-xl p-6 flex flex-col justify-between relative ${
                pack.featured ? 'border-amber-400/45' : ''
              }`}
            >
              <div>
                <div className="flex items-center justify-between gap-2 mb-4">
                  <span className="text-2xl leading-none">🪙</span>
                  {pack.badge && (
                    <span className="text-[10px] font-mono font-bold px-2 py-0.5 rounded bg-amber-500/15 text-amber-300 border border-amber-400/35">
                      {pack.badge}
                    </span>
                  )}
                </div>
                <div className="font-display text-2xl font-bold text-amber-300">
                  {pack.coins_amount.toLocaleString()} 🪙
                </div>
                <div className="text-sm font-semibold text-white mt-0.5">{pack.subtitle}</div>
                <p className="text-xs text-slate-400 mt-3 leading-relaxed">{pack.description}</p>
              </div>

              <div className="mt-6 pt-4 border-t border-slate-800/80 space-y-3">
                <div className="flex items-baseline justify-between">
                  <span className="font-display text-2xl font-bold text-white">{formatEur(pack.price_cents)}</span>
                  <span className="text-[11px] text-slate-500 font-mono">ONE-TIME</span>
                </div>
                <button
                  onClick={() => setCheckoutProduct(pack)}
                  className="w-full py-2.5 rounded-lg bg-amber-400 hover:bg-amber-300 text-slate-950 font-bold text-sm transition flex items-center justify-center gap-2"
                >
                  <ShoppingCart className="w-4 h-4" />
                  <span>Buy Coins</span>
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* TAB 2: RANKS & BUNDLES */}
      {tab === 'RANKS' && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
          {rankAndBundles.map((prod) => {
            const isRank = prod.category === 'RANK';
            const isGoldFeatured = Boolean(prod.featured);
            return (
              <div
                key={prod.sku}
                className={`glass-card ${
                  isGoldFeatured ? 'glass-card-gold-hover border-amber-400/45' : 'glass-card-hover'
                } rounded-xl p-6 sm:p-7 flex flex-col justify-between`}
              >
                <div>
                  <div className="flex items-center justify-between gap-2 mb-4">
                    <div
                      className={`w-10 h-10 rounded-lg border flex items-center justify-center ${
                        isGoldFeatured
                          ? 'bg-amber-500/15 border-amber-400/35 text-amber-300'
                          : 'bg-sky-500/15 border-sky-400/35 text-sky-300'
                      }`}
                    >
                      {isRank ? <Crown className="w-5 h-5" /> : <Sparkles className="w-5 h-5" />}
                    </div>
                    {prod.badge && (
                      <span
                        className={`text-[10px] font-mono font-bold px-2 py-0.5 rounded border ${
                          isGoldFeatured
                            ? 'bg-amber-500/15 text-amber-300 border-amber-400/35'
                            : 'bg-sky-500/15 text-sky-300 border-sky-400/35'
                        }`}
                      >
                        {prod.badge}
                      </span>
                    )}
                  </div>

                  <h3 className="font-display text-xl font-bold text-white">{prod.name}</h3>
                  <div className={`text-xs font-semibold mt-0.5 ${isGoldFeatured ? 'text-amber-300' : 'text-sky-300'}`}>
                    {prod.subtitle}
                  </div>
                  <p className="text-sm text-slate-300 mt-3 leading-relaxed">{prod.description}</p>

                  {isRank && (
                    <ul className="mt-5 space-y-2 text-xs text-slate-200">
                      <li className="flex items-center gap-2">
                        <Check className="w-3.5 h-3.5 text-emerald-400 shrink-0" />
                        <span>Access to Mythic Animated Capes</span>
                      </li>
                      <li className="flex items-center gap-2">
                        <Check className="w-3.5 h-3.5 text-emerald-400 shrink-0" />
                        <span>16-Segment Wavey Cape Physics Controls</span>
                      </li>
                      <li className="flex items-center gap-2">
                        <Check className="w-3.5 h-3.5 text-emerald-400 shrink-0" />
                        <span>Permanent 25% Star Coin Shop Discount</span>
                      </li>
                      <li className="flex items-center gap-2">
                        <Check className="w-3.5 h-3.5 text-emerald-400 shrink-0" />
                        <span>Colored Premium Nametag &amp; Tab Badge</span>
                      </li>
                      <li className="flex items-center gap-2">
                        <Check className="w-3.5 h-3.5 text-amber-400 shrink-0" />
                        <span>Bonus +{prod.coins_amount.toLocaleString()} 🪙 Star Coins</span>
                      </li>
                    </ul>
                  )}
                </div>

                <div className="mt-7 pt-4 border-t border-slate-800/80 flex items-center justify-between gap-4">
                  <div className="font-display text-2xl font-bold text-white">{formatEur(prod.price_cents)}</div>
                  <button
                    onClick={() => setCheckoutProduct(prod)}
                    className={`px-5 py-2.5 rounded-lg font-bold text-sm transition ${
                      isGoldFeatured
                        ? 'bg-amber-400 hover:bg-amber-300 text-slate-950'
                        : 'bg-sky-500 hover:bg-sky-400 text-slate-950'
                    }`}
                  >
                    Purchase
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* TAB 3: WEB COSMETICS SHOP (SPEND STAR COINS) */}
      {tab === 'COSMETICS' && (
        <div className="space-y-6">
          <div className="glass-card rounded-xl p-4 flex flex-col lg:flex-row gap-3 items-stretch lg:items-center justify-between">
            <div className="flex flex-wrap gap-1.5">
              {(['ALL', 'CAPE', 'WINGS', 'HEADWEAR', 'PET', 'AURA'] as const).map((tp) => (
                <button
                  key={tp}
                  onClick={() => setCosType(tp)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold border transition ${
                    cosType === tp
                      ? 'bg-sky-500/15 text-sky-300 border-sky-400/45'
                      : 'bg-slate-950/70 text-slate-400 border-slate-800 hover:text-white'
                  }`}
                >
                  {tp === 'ALL' ? 'All Types' : tp}
                </button>
              ))}
            </div>

            <div className="flex flex-wrap gap-2 items-center">
              <select
                value={cosRarity}
                onChange={(e) => setCosRarity(e.target.value)}
                className="px-3 py-1.5 rounded-lg bg-slate-950/80 border border-slate-800 text-xs text-slate-200 focus:outline-none focus:border-sky-400"
              >
                <option value="ALL">All Rarities</option>
                <option value="STARTER">Starter</option>
                <option value="COMMON">Common</option>
                <option value="RARE">Rare</option>
                <option value="EPIC">Epic</option>
                <option value="LEGENDARY">Legendary</option>
                <option value="MYTHIC">Mythic</option>
              </select>

              <div className="relative flex-1 sm:w-56">
                <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={cosQuery}
                  onChange={(e) => setCosQuery(e.target.value)}
                  placeholder="Search cosmetics..."
                  className="w-full pl-8 pr-3 py-1.5 rounded-lg bg-slate-950/80 border border-slate-800 text-xs text-white focus:outline-none focus:border-sky-400"
                />
              </div>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            {filteredCosmetics.map((item) => {
              const owned = isStaffFree || ownedSet.has(item.id);
              const price = computeEffectivePrice(item, activeMc?.rank || 'USER');
              const discounted = hasPremium && !isStaffFree && price < item.basePrice;
              const lockedByRank = item.requiresPremium && !hasPremium;
              const rarityColor = RARITY_COLORS[item.rarity] || '#94A3B8';
              const canAfford = (activeMc?.starCoins || 0) >= price;

              return (
                <div
                  key={item.id}
                  className="glass-card glass-card-hover rounded-xl overflow-hidden flex flex-col"
                >
                  <div className="h-[2px] w-full" style={{ backgroundColor: rarityColor }} />
                  <div className="p-4 flex items-center gap-4 flex-1">
                    <CapeThumbnail item={item} size="md" />

                    <div className="flex-1 min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <span className="font-display font-bold text-white text-sm truncate">{item.displayName}</span>
                        <span
                          className="text-[10px] font-mono font-bold px-1.5 py-0.5 rounded"
                          style={{ color: rarityColor, backgroundColor: `${rarityColor}1e` }}
                        >
                          {item.isAnimated ? 'MYTHIC ANIM' : item.rarity}
                        </span>
                      </div>
                      <p className="text-xs text-slate-400 mt-1 line-clamp-2">{item.description}</p>

                      <div className="mt-3 flex items-center justify-between gap-2">
                        {owned ? (
                          <span className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-400">
                            <Check className="w-3.5 h-3.5" /> {isStaffFree ? 'Staff Unlocked' : 'Owned'}
                          </span>
                        ) : lockedByRank ? (
                          <button
                            onClick={() => setTab('RANKS')}
                            className="inline-flex items-center gap-1 text-xs font-semibold px-2.5 py-1 rounded-md bg-amber-500/15 text-amber-300 border border-amber-400/35 hover:bg-amber-500/25 transition"
                          >
                            <Lock className="w-3 h-3" /> Requires Premium
                          </button>
                        ) : (
                          <button
                            disabled={busy}
                            onClick={() => handleUnlockCosmetic(item)}
                            className={`inline-flex items-center gap-1.5 text-xs font-bold px-3 py-1.5 rounded-md border transition ${
                              activeMc && canAfford
                                ? 'bg-amber-400/15 hover:bg-amber-400/25 text-amber-200 border-amber-400/45'
                                : 'bg-slate-900 hover:bg-slate-800 text-slate-300 border-slate-700'
                            }`}
                          >
                            <span>Unlock 🪙 {price.toLocaleString()}</span>
                            {discounted && (
                              <span className="text-[10px] line-through text-slate-500">{item.basePrice}</span>
                            )}
                          </button>
                        )}
                      </div>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Checkout Confirmation Modal */}
      {checkoutProduct && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="glass-card rounded-xl max-w-md w-full p-6 space-y-5 border-sky-400/35">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 font-display font-bold text-white">
                <CreditCard className="w-5 h-5 text-sky-400" />
                <span>Confirm Store Checkout</span>
              </div>
              <button onClick={() => setCheckoutProduct(null)} className="text-slate-400 hover:text-white">
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="surface-subtle rounded-lg p-4 space-y-2">
              <div className="flex items-center justify-between">
                <span className="font-display font-bold text-white">{checkoutProduct.name}</span>
                <span className="font-display text-lg font-bold text-amber-300">
                  {formatEur(checkoutProduct.price_cents)}
                </span>
              </div>
              <p className="text-xs text-slate-400">{checkoutProduct.description}</p>
              <div className="pt-2 border-t border-slate-800/80 text-xs flex items-center justify-between">
                <span className="text-slate-400">Recipient MC Account:</span>
                <span className="font-semibold text-sky-300">
                  {giftMode || !activeMc ? giftUsername || '(Enter username below)' : activeMc.username}
                </span>
              </div>
            </div>

            {(giftMode || !activeMc) && (
              <div>
                <label className="block text-xs font-semibold text-slate-300 mb-1.5">
                  Minecraft Username to Receive Items
                </label>
                <input
                  type="text"
                  value={giftUsername}
                  onChange={(e) => setGiftUsername(e.target.value)}
                  placeholder="e.g. Steve"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-slate-950 border border-slate-700 text-sm text-white focus:border-sky-400 focus:outline-none"
                />
              </div>
            )}

            <div className="rounded-lg bg-sky-500/10 border border-sky-400/25 p-3 text-xs text-sky-200 leading-relaxed">
              {stripeConfigured
                ? 'Live Stripe Checkout is configured.'
                : 'Sandbox / Demo Checkout is active — completes instantly with zero real charge so you can test live Web → Minecraft sync right away.'}
            </div>

            <div className="flex gap-3">
              <button
                disabled={busy}
                onClick={handleCheckout}
                className="flex-1 py-2.5 rounded-lg bg-emerald-400 hover:bg-emerald-300 text-slate-950 font-bold text-sm transition disabled:opacity-50"
              >
                {busy ? 'Processing...' : `Complete Checkout (${formatEur(checkoutProduct.price_cents)})`}
              </button>
              <button
                onClick={() => setCheckoutProduct(null)}
                className="px-4 py-2.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 font-semibold text-sm transition"
              >
                Cancel
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
