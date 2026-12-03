import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Download,
  ShoppingBag,
  Sparkles,
  Zap,
  Layers,
  ShieldCheck,
  Compass,
  Sliders,
  ArrowRight,
  Cpu,
} from 'lucide-react';
import { apiFetch, formatEur, StoreProduct } from '../api';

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

const FEATURES = [
  {
    icon: Cpu,
    color: 'text-emerald-400 bg-emerald-500/15 border-emerald-400/30',
    title: 'Performance Engine 2.0',
    desc: 'Behind-walls 3D DDA occlusion culling, hollow smart leaf culling, shadow/equipment LOD, item clustering, and zero-GC hot paths.',
  },
  {
    icon: Sliders,
    color: 'text-sky-400 bg-sky-500/15 border-sky-400/30',
    title: 'Glassmorphic ClickGUI & HUD',
    desc: '129 built-in modules and 32 draggable, scroll-scalable HUD widgets with magnetic snap guides and 10 custom theme palettes.',
  },
  {
    icon: Sparkles,
    color: 'text-amber-400 bg-amber-500/15 border-amber-400/30',
    title: '3D Cosmetics Studio & Star Coins',
    desc: '105+ unlockable capes, 3D wings, headwear, and particle trails with 16-segment Wavey Cape physics, live 3D try-on, and Daily Streaks.',
  },
  {
    icon: Compass,
    color: 'text-purple-400 bg-purple-500/15 border-purple-400/30',
    title: 'Technical & Survival Suite',
    desc: 'World Map, Storage Finder, Mount & Pet Stat Inspector, Mob Cap & Despawn Spheres, Loom Banner Studio, and Lag Inspector.',
  },
  {
    icon: Layers,
    color: 'text-cyan-400 bg-cyan-500/15 border-cyan-400/30',
    title: 'Smart Profiles & Yearly Rewind',
    desc: 'Share loadouts via STAR-PROFILE codes, auto-switch per server/world, and relive your year with the interactive Rewind story.',
  },
  {
    icon: ShieldCheck,
    color: 'text-rose-400 bg-rose-500/15 border-rose-400/30',
    title: 'Native Fabric 26.2 Mod',
    desc: 'Built cleanly on Fabric for Minecraft 26.2 & Java 25 — drop straight into your mods folder alongside your favorite mods.',
  },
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

  return (
    <div className="space-y-24 pb-10">
      {/* Hero Section */}
      <section className="relative pt-14 sm:pt-20 pb-8 overflow-hidden">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 text-center relative z-10">
          <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-sky-500/10 border border-sky-400/30 text-sky-300 text-xs font-semibold mb-6">
            <Zap className="w-3.5 h-3.5" />
            <span>Star Client v0.15 • Minecraft 26.2 • Fabric 0.19.5+ • Java 25</span>
          </div>

          <h1 className="text-4xl sm:text-6xl lg:text-7xl font-black tracking-tight text-white leading-[1.06] max-w-4xl mx-auto">
            Elevate Minecraft with{' '}
            <span className="bg-gradient-to-r from-sky-400 via-cyan-300 to-purple-400 bg-clip-text text-transparent">
              Star Client
            </span>
          </h1>

          <p className="mt-6 text-base sm:text-lg text-slate-300 max-w-2xl mx-auto leading-relaxed">
            A modern glassmorphic Fabric client engineered for maximum FPS, 129 customizable modules, technical
            survival tools, and a per-account 3D Cosmetics Studio synced right with our web store.
          </p>

          <div className="mt-9 flex flex-wrap items-center justify-center gap-4">
            <Link
              to="/download"
              className="inline-flex items-center gap-2.5 px-7 py-3.5 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white font-bold text-base shadow-[0_0_32px_rgba(56,189,248,0.4)] transition"
            >
              <Download className="w-5 h-5" />
              <span>Download Free (v0.15)</span>
            </Link>
            <Link
              to="/store"
              className="inline-flex items-center gap-2.5 px-7 py-3.5 rounded-xl glass-card hover:border-amber-400/50 text-amber-200 font-bold text-base transition"
            >
              <ShoppingBag className="w-5 h-5 text-amber-400" />
              <span>Explore Cosmetics Store</span>
            </Link>
          </div>

          {/* Metrics Strip */}
          <div className="mt-14 grid grid-cols-2 lg:grid-cols-4 gap-4 max-w-4xl mx-auto">
            {[
              { value: '129', label: 'Built-In Modules', accent: 'text-sky-400' },
              { value: '32', label: 'Draggable HUD Widgets', accent: 'text-cyan-300' },
              { value: '105+', label: 'Unlockable Cosmetics', accent: 'text-amber-300' },
              { value: 'Zero-GC', label: 'Occlusion & Leaf Engine', accent: 'text-emerald-400' },
            ].map((stat) => (
              <div key={stat.label} className="glass-card rounded-2xl p-4 sm:p-5">
                <div className={`text-2xl sm:text-3xl font-black ${stat.accent}`}>{stat.value}</div>
                <div className="text-xs sm:text-sm text-slate-400 mt-1">{stat.label}</div>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* Feature Grid */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6">
        <div className="text-center max-w-2xl mx-auto mb-12">
          <h2 className="text-3xl sm:text-4xl font-extrabold text-white tracking-tight">
            Built for PvP, Survival &amp; Technical Players
          </h2>
          <p className="text-slate-400 mt-3 text-sm sm:text-base">
            Everything works out of the box with zero cluttered external mods required.
          </p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
          {FEATURES.map((f) => {
            const Icon = f.icon;
            return (
              <div key={f.title} className="glass-card glass-card-hover rounded-2xl p-6 space-y-3.5">
                <div className={`w-11 h-11 rounded-xl border flex items-center justify-center ${f.color}`}>
                  <Icon className="w-5 h-5" />
                </div>
                <h3 className="text-lg font-bold text-white">{f.title}</h3>
                <p className="text-sm text-slate-400 leading-relaxed">{f.desc}</p>
              </div>
            );
          })}
        </div>
      </section>

      {/* Featured Store Spotlight */}
      {featuredProducts.length > 0 && (
        <section className="max-w-7xl mx-auto px-4 sm:px-6">
          <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-8">
            <div>
              <span className="text-xs font-bold uppercase tracking-widest text-amber-400">Official Store</span>
              <h2 className="text-2xl sm:text-3xl font-extrabold text-white mt-1">
                Star Coins, Premium &amp; Bundles
              </h2>
            </div>
            <Link
              to="/store"
              className="inline-flex items-center gap-1.5 text-sm font-semibold text-sky-400 hover:text-sky-300"
            >
              <span>View Full Store</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
            {featuredProducts.map((p) => (
              <Link
                key={p.sku}
                to="/store"
                className="glass-card glass-card-hover rounded-2xl p-6 flex flex-col justify-between relative overflow-hidden"
              >
                {p.badge && (
                  <span className="self-start text-[11px] font-bold px-2.5 py-1 rounded-full bg-amber-500/20 text-amber-300 border border-amber-400/40 mb-4">
                    {p.badge}
                  </span>
                )}
                <div>
                  <h3 className="text-xl font-extrabold text-white">{p.name}</h3>
                  <div className="text-xs font-semibold text-sky-300 mt-0.5">{p.subtitle}</div>
                  <p className="text-sm text-slate-400 mt-3 leading-relaxed">{p.description}</p>
                </div>
                <div className="mt-6 pt-4 border-t border-slate-800 flex items-center justify-between">
                  <span className="text-2xl font-black text-white">{formatEur(p.price_cents)}</span>
                  <span className="text-xs font-bold px-3 py-1.5 rounded-lg bg-sky-500/20 text-sky-300 border border-sky-400/30">
                    Open in Store →
                  </span>
                </div>
              </Link>
            ))}
          </div>
        </section>
      )}

      {/* Latest News */}
      {news.length > 0 && (
        <section className="max-w-7xl mx-auto px-4 sm:px-6">
          <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-8">
            <div>
              <span className="text-xs font-bold uppercase tracking-widest text-sky-400">Latest Announcements</span>
              <h2 className="text-2xl sm:text-3xl font-extrabold text-white mt-1">Star Client News</h2>
            </div>
            <Link
              to="/news"
              className="inline-flex items-center gap-1.5 text-sm font-semibold text-sky-400 hover:text-sky-300"
            >
              <span>All News</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
            {news.map((post) => (
              <Link
                key={post.id}
                to={`/news/${post.slug}`}
                className="glass-card glass-card-hover rounded-2xl p-6 flex flex-col justify-between"
              >
                <div>
                  <div className="flex items-center justify-between gap-2 text-xs mb-3">
                    <span className="px-2.5 py-0.5 rounded-full bg-sky-500/15 text-sky-300 border border-sky-400/30 font-semibold">
                      {post.category}
                    </span>
                    <span className="text-slate-500">{post.published_at?.slice(0, 10)}</span>
                  </div>
                  <h3 className="text-lg font-bold text-white leading-snug">{post.title}</h3>
                  <p className="text-sm text-slate-400 mt-2.5 line-clamp-3 leading-relaxed">{post.summary}</p>
                </div>
                <div className="mt-5 pt-3 border-t border-slate-800/80 flex items-center justify-between text-xs text-slate-400">
                  <span>By {post.author_name}</span>
                  <span className="text-sky-400 font-semibold">Read more →</span>
                </div>
              </Link>
            ))}
          </div>
        </section>
      )}
    </div>
  );
};
