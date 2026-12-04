import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Download,
  ShoppingBag,
  ArrowRight,
  Check,
  Cpu,
  Sliders,
  Compass,
  Sparkles,
  Crown,
} from 'lucide-react';
import { apiFetch, formatEur, StoreProduct } from '../api';
import { ClientPreview, SHOWCASE_CAPES } from '../components/ClientPreview';
import { CapeThumbnail } from '../components/CapePreview';

interface NewsPost {
  id: number;
  slug: string;
  title: string;
  summary: string;
  category: string;
  author_name: string;
  author_rank: string;
  pinned: number;
  published_at: string;
}

const PERF_CHIPS = [
  '3D DDA Occlusion',
  'Smart Leaf Culling',
  'Shadow & Armor LOD',
  'Item & XP Clustering',
  'Fog Auto-Cull',
  'Adaptive AFK FPS',
  'Zero-GC Lookups',
];

const SURVIVAL_TOOLS = [
  'World Map & Waypoints',
  'Storage Finder',
  'Mob Cap & 24/32/128m Spheres',
  'Mount & Pet Inspector',
  'Loom Banner Studio',
  'Lag Inspector',
  'Death History',
  'Yearly Rewind',
];

export const HomePage: React.FC = () => {
  const [news, setNews] = useState<NewsPost[]>([]);
  const [featuredProducts, setFeaturedProducts] = useState<StoreProduct[]>([]);

  useEffect(() => {
    apiFetch<{ posts: NewsPost[] }>('/api/news')
      .then((d) => setNews((d.posts || []).slice(0, 3)))
      .catch(() => {});
    apiFetch<{ products: StoreProduct[] }>('/api/store/catalog')
      .then((d) => setFeaturedProducts((d.products || []).filter((p) => p.featured).slice(0, 3)))
      .catch(() => {});
  }, []);

  const heroProduct = featuredProducts[0];
  const secondaryProducts = featuredProducts.slice(1, 3);
  const leadNews = news[0];
  const sideNews = news.slice(1, 3);

  return (
    <div className="space-y-20 pb-12">
      {/* Split Hero over real title_background.png */}
      <section className="relative overflow-hidden border-b border-slate-800/70">
        <img
          src="/assets/brand/hero-bg.png"
          alt=""
          className="absolute inset-0 w-full h-full object-cover object-center opacity-38 pointer-events-none select-none"
        />
        <div className="absolute inset-0 bg-gradient-to-r from-[#080D18] via-[#080D18]/88 to-[#080D18]/72 pointer-events-none" />
        <div className="absolute inset-0 bg-gradient-to-t from-[#080D18] via-transparent to-[#080D18]/60 pointer-events-none" />

        <div className="max-w-7xl mx-auto px-4 sm:px-6 pt-12 pb-16 sm:pt-16 sm:pb-20 relative z-10">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-10 lg:gap-12 items-center">
            {/* Left Copy */}
            <div className="lg:col-span-6 space-y-6">
              <div className="inline-flex flex-wrap items-center gap-2 text-xs font-mono text-slate-300 bg-slate-900/80 border border-slate-700/80 px-3 py-1.5 rounded-md">
                <span className="text-sky-300 font-semibold">v0.15</span>
                <span className="text-slate-600">·</span>
                <span>Minecraft 26.2</span>
                <span className="text-slate-600">·</span>
                <span>Fabric 0.19.5+</span>
                <span className="text-slate-600">·</span>
                <span>Java 25</span>
              </div>

              <h1 className="font-display text-4xl sm:text-5xl lg:text-[54px] font-bold text-white leading-[1.07]">
                Built for high FPS, survival tools, and capes that sync.
              </h1>

              <p className="text-base sm:text-[17px] text-slate-300 max-w-xl leading-relaxed">
                Star Client is a Fabric client for Minecraft 26.2 with 129 toggleable modules, a 3D DDA occlusion
                engine, and a per-account Cosmetics Studio connected directly to this store.
              </p>

              <div className="flex flex-wrap items-center gap-3.5 pt-1">
                <Link
                  to="/download"
                  className="inline-flex items-center gap-2.5 px-6 py-3 rounded-lg bg-sky-500 hover:bg-sky-400 text-slate-950 font-bold text-sm sm:text-base shadow-[0_0_24px_rgba(56,189,248,0.28)] hover:shadow-[0_0_32px_rgba(56,189,248,0.42)] transition"
                >
                  <Download className="w-4 h-4" />
                  <span>Download JAR (v0.15)</span>
                </Link>
                <Link
                  to="/store"
                  className="inline-flex items-center gap-2.5 px-6 py-3 rounded-lg glass-card glass-card-gold-hover text-amber-200 font-semibold text-sm sm:text-base border-amber-400/35"
                >
                  <ShoppingBag className="w-4 h-4 text-amber-400" />
                  <span>Cosmetics Store</span>
                </Link>
              </div>
            </div>

            {/* Right Interactive Client Preview */}
            <div className="lg:col-span-6">
              <ClientPreview />
            </div>
          </div>
        </div>

        {/* Inline Spec Strip */}
        <div className="relative z-10 border-t border-slate-800/80 bg-[#0B1221]/75 backdrop-blur-md">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 grid grid-cols-2 lg:grid-cols-4 divide-y lg:divide-y-0 lg:divide-x divide-slate-800/80">
            {[
              { value: '129', label: 'Built-In Modules', accent: 'text-sky-300' },
              { value: '32', label: 'HUD Overlays & Snap Grid', accent: 'text-white' },
              { value: '105+', label: 'Capes, Wings & Trails', accent: 'text-amber-300' },
              { value: 'Zero-GC', label: 'Occlusion & Leaf Engine', accent: 'text-emerald-300' },
            ].map((spec) => (
              <div key={spec.label} className="py-4 px-4 sm:px-6 flex items-baseline gap-3">
                <span className={`font-display text-xl sm:text-2xl font-bold ${spec.accent}`}>{spec.value}</span>
                <span className="text-xs sm:text-sm text-slate-400">{spec.label}</span>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* Asymmetric Bento Showcase */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
          <div>
            <span className="text-xs font-mono uppercase tracking-widest text-sky-400">Client Architecture</span>
            <h2 className="font-display text-2xl sm:text-3xl font-bold text-white mt-1">
              What&apos;s inside Star Client
            </h2>
          </div>
          <Link to="/changelog" className="inline-flex items-center gap-1.5 text-sm font-semibold text-sky-400 hover:text-sky-300">
            <span>Read Release Notes</span>
            <ArrowRight className="w-4 h-4" />
          </Link>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
          {/* Card 1: Performance Engine 2.0 */}
          <div className="lg:col-span-7 glass-card glass-card-hover rounded-xl p-6 sm:p-7 flex flex-col justify-between space-y-5">
            <div className="space-y-3">
              <div className="inline-flex items-center gap-2 text-xs font-mono text-sky-300">
                <Cpu className="w-4 h-4" />
                <span>PERFORMANCE ENGINE 2.0</span>
              </div>
              <h3 className="font-display text-xl sm:text-2xl font-bold text-white">
                Framerate gains without breaking vanilla visuals
              </h3>
              <p className="text-sm text-slate-400 leading-relaxed max-w-2xl">
                Seven targeted rendering passes skip hidden geometry behind walls, trim hollow interior leaves, scale
                distant entity shadows, and clamp background window FPS automatically.
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              {PERF_CHIPS.map((chip) => (
                <span
                  key={chip}
                  className="text-xs font-mono px-2.5 py-1 rounded-md bg-slate-950/80 border border-slate-800 text-slate-300"
                >
                  {chip}
                </span>
              ))}
            </div>
          </div>

          {/* Card 2: ClickGUI & Smart Profiles */}
          <div className="lg:col-span-5 glass-card glass-card-hover rounded-xl p-6 sm:p-7 flex flex-col justify-between space-y-4">
            <div className="space-y-3">
              <div className="inline-flex items-center gap-2 text-xs font-mono text-sky-300">
                <Sliders className="w-4 h-4" />
                <span>CLICKGUI &amp; PROFILES</span>
              </div>
              <h3 className="font-display text-xl font-bold text-white">
                Server-aware loadouts &amp; magnetic HUD grid
              </h3>
              <p className="text-sm text-slate-400 leading-relaxed">
                Press Right Shift to search 129 modules, switch between 10 dark/slate theme palettes, drag any of 32 HUD
                widgets with alignment snaps, and share configs with <code className="text-sky-300">STAR-PROFILE</code> codes.
              </p>
            </div>
            <div className="surface-subtle rounded-lg px-3.5 py-2.5 flex items-center justify-between text-xs font-mono">
              <span className="text-slate-400">Active Profile Hook</span>
              <span className="text-sky-300">Hypixel / Singleplayer Auto</span>
            </div>
          </div>

          {/* Card 3: Survival & Technical Suite */}
          <div className="lg:col-span-5 glass-card glass-card-hover rounded-xl p-6 sm:p-7 space-y-4">
            <div className="space-y-2">
              <div className="inline-flex items-center gap-2 text-xs font-mono text-sky-300">
                <Compass className="w-4 h-4" />
                <span>SURVIVAL &amp; TECHNICAL</span>
              </div>
              <h3 className="font-display text-xl font-bold text-white">
                Farm radii, chest search, and mount stats built in
              </h3>
            </div>
            <ul className="grid grid-cols-1 sm:grid-cols-2 gap-x-4 gap-y-2 text-xs sm:text-sm text-slate-300">
              {SURVIVAL_TOOLS.map((tool) => (
                <li key={tool} className="flex items-center gap-2">
                  <Check className="w-3.5 h-3.5 text-sky-400 shrink-0" />
                  <span className="truncate">{tool}</span>
                </li>
              ))}
            </ul>
          </div>

          {/* Card 4: 3D Cosmetics Studio & Live Cape Strip */}
          <div className="lg:col-span-7 glass-card glass-card-gold-hover rounded-xl p-6 sm:p-7 flex flex-col justify-between space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="space-y-1.5">
                <div className="inline-flex items-center gap-2 text-xs font-mono text-amber-300">
                  <Sparkles className="w-4 h-4" />
                  <span>3D COSMETICS STUDIO</span>
                </div>
                <h3 className="font-display text-xl font-bold text-white">
                  105+ unlockable capes, wings &amp; Wavey Physics
                </h3>
                <p className="text-xs sm:text-sm text-slate-400">
                  Earn <strong className="text-amber-200">+100 to +350 🪙</strong> per day in-game or unlock straight on
                  the web store.
                </p>
              </div>
              <Link
                to="/store"
                className="inline-flex items-center gap-1.5 text-xs font-semibold text-amber-300 hover:text-amber-200 shrink-0"
              >
                <span>Open Shop</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            </div>

            <div className="grid grid-cols-3 sm:grid-cols-6 gap-2.5">
              {SHOWCASE_CAPES.map((cape) => (
                <Link
                  key={cape.id}
                  to="/store"
                  className="surface-subtle rounded-lg p-2 flex flex-col items-center gap-1.5 hover:border-amber-400/45 transition group"
                >
                  <CapeThumbnail item={cape} size="sm" />
                  <span className="text-[11px] font-medium text-slate-300 group-hover:text-white truncate w-full text-center">
                    {cape.displayName}
                  </span>
                </Link>
              ))}
            </div>
          </div>
        </div>
      </section>

      {/* Store Spotlight — Featured Banner + 2-Card Row */}
      {featuredProducts.length > 0 && (
        <section className="max-w-7xl mx-auto px-4 sm:px-6 space-y-6">
          <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
            <div>
              <span className="text-xs font-mono uppercase tracking-widest text-amber-400">Official Web Store</span>
              <h2 className="font-display text-2xl sm:text-3xl font-bold text-white mt-1">
                Star Coins, Premium &amp; Bundles
              </h2>
            </div>
            <Link
              to="/store"
              className="inline-flex items-center gap-1.5 text-sm font-semibold text-amber-300 hover:text-amber-200"
            >
              <span>View Full Store</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>

          {heroProduct && (
            <Link
              to="/store"
              className="block glass-card glass-card-gold-hover rounded-xl p-6 sm:p-8 border-amber-400/35"
            >
              <div className="flex flex-col md:flex-row md:items-center justify-between gap-6">
                <div className="space-y-2.5 max-w-2xl">
                  <div className="flex items-center gap-2.5">
                    <span className="inline-flex items-center gap-1.5 text-[11px] font-mono font-semibold px-2.5 py-0.5 rounded bg-amber-500/15 text-amber-300 border border-amber-400/35">
                      <Crown className="w-3 h-3" />
                      {heroProduct.badge || 'FEATURED'}
                    </span>
                    <span className="text-xs text-sky-300 font-medium">{heroProduct.subtitle}</span>
                  </div>
                  <h3 className="font-display text-2xl font-bold text-white">{heroProduct.name}</h3>
                  <p className="text-sm text-slate-300 leading-relaxed">{heroProduct.description}</p>
                </div>

                <div className="flex md:flex-col items-center md:items-end justify-between gap-3 shrink-0">
                  <div className="font-display text-3xl font-bold text-amber-300">
                    {formatEur(heroProduct.price_cents)}
                  </div>
                  <span className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-amber-400 text-slate-950 font-bold text-xs sm:text-sm">
                    <span>Open in Store</span>
                    <ArrowRight className="w-4 h-4" />
                  </span>
                </div>
              </div>
            </Link>
          )}

          {secondaryProducts.length > 0 && (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
              {secondaryProducts.map((p) => (
                <Link
                  key={p.sku}
                  to="/store"
                  className="glass-card glass-card-gold-hover rounded-xl p-6 flex items-center justify-between gap-5"
                >
                  <div className="space-y-1.5 min-w-0">
                    <div className="flex items-center gap-2">
                      {p.badge && (
                        <span className="text-[10px] font-mono font-bold px-2 py-0.5 rounded bg-amber-500/15 text-amber-300 border border-amber-400/30">
                          {p.badge}
                        </span>
                      )}
                      <span className="text-xs text-slate-400 truncate">{p.subtitle}</span>
                    </div>
                    <h3 className="font-display text-lg font-bold text-white">{p.name}</h3>
                    <p className="text-xs sm:text-sm text-slate-400 line-clamp-2">{p.description}</p>
                  </div>

                  <div className="text-right shrink-0 space-y-1">
                    <div className="font-display text-xl font-bold text-white">{formatEur(p.price_cents)}</div>
                    <div className="text-xs font-semibold text-sky-400">View →</div>
                  </div>
                </Link>
              ))}
            </div>
          )}
        </section>
      )}

      {/* Editorial News Split */}
      {news.length > 0 && (
        <section className="max-w-7xl mx-auto px-4 sm:px-6 space-y-6">
          <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
            <div>
              <span className="text-xs font-mono uppercase tracking-widest text-sky-400">Devblog &amp; Updates</span>
              <h2 className="font-display text-2xl sm:text-3xl font-bold text-white mt-1">Latest News</h2>
            </div>
            <Link
              to="/news"
              className="inline-flex items-center gap-1.5 text-sm font-semibold text-sky-400 hover:text-sky-300"
            >
              <span>All News</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-stretch">
            {leadNews && (
              <Link
                to={`/news/${leadNews.slug}`}
                className="lg:col-span-7 glass-card glass-card-hover rounded-xl p-6 sm:p-7 flex flex-col justify-between"
              >
                <div className="space-y-3">
                  <div className="flex items-center justify-between gap-2 text-xs">
                    <span className="font-mono px-2.5 py-0.5 rounded bg-sky-500/15 text-sky-300 border border-sky-400/30 font-semibold">
                      {leadNews.category}
                    </span>
                    <span className="font-mono text-slate-500">{leadNews.published_at?.slice(0, 10)}</span>
                  </div>
                  <h3 className="font-display text-xl sm:text-2xl font-bold text-white leading-snug">
                    {leadNews.title}
                  </h3>
                  <p className="text-sm text-slate-300 leading-relaxed">{leadNews.summary}</p>
                </div>
                <div className="mt-6 pt-4 border-t border-slate-800/80 flex items-center justify-between text-xs text-slate-400">
                  <span>By {leadNews.author_name}</span>
                  <span className="text-sky-400 font-semibold">Read Post →</span>
                </div>
              </Link>
            )}

            <div className="lg:col-span-5 glass-card rounded-xl divide-y divide-slate-800/80 flex flex-col justify-between">
              {sideNews.map((post) => (
                <Link
                  key={post.id}
                  to={`/news/${post.slug}`}
                  className="p-5 sm:p-6 hover:bg-slate-800/35 transition flex flex-col justify-between gap-2.5 flex-1 first:rounded-t-xl last:rounded-b-xl"
                >
                  <div className="flex items-center justify-between text-xs">
                    <span className="font-mono text-sky-300 font-semibold">{post.category}</span>
                    <span className="font-mono text-slate-500">{post.published_at?.slice(0, 10)}</span>
                  </div>
                  <h3 className="font-display text-base sm:text-lg font-bold text-white leading-snug">
                    {post.title}
                  </h3>
                  <p className="text-xs sm:text-sm text-slate-400 line-clamp-2">{post.summary}</p>
                  <div className="text-xs text-sky-400 font-semibold pt-1">Read more →</div>
                </Link>
              ))}
            </div>
          </div>
        </section>
      )}
    </div>
  );
};
