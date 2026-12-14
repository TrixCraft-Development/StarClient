import type { StarCosmeticPreset } from '../types/launcher';

const proceduralCapeCache = new Map<string, string>();
const croppedCapeCache = new Map<string, string>();

export interface RarityTheme {
  badge: string;
  border: string;
  glow: string;
  accentText: string;
}

export function getRarityTheme(rarity: string): RarityTheme {
  switch (rarity.toUpperCase()) {
    case 'MYTHIC':
      return {
        badge: 'bg-fuchsia-500/20 text-fuchsia-300 border border-fuchsia-400/40',
        border: 'border-fuchsia-500/40 hover:border-fuchsia-400/70',
        glow: 'from-fuchsia-500/20 via-purple-500/10 to-cyan-500/15',
        accentText: 'text-fuchsia-300',
      };
    case 'LEGENDARY':
      return {
        badge: 'bg-amber-500/20 text-amber-300 border border-amber-400/40',
        border: 'border-amber-500/35 hover:border-amber-400/70',
        glow: 'from-amber-500/20 via-orange-500/10 to-slate-900/60',
        accentText: 'text-amber-300',
      };
    case 'EPIC':
      return {
        badge: 'bg-violet-500/20 text-violet-300 border border-violet-400/40',
        border: 'border-violet-500/35 hover:border-violet-400/70',
        glow: 'from-violet-500/20 via-indigo-500/10 to-slate-900/60',
        accentText: 'text-violet-300',
      };
    case 'RARE':
      return {
        badge: 'bg-sky-500/20 text-sky-300 border border-sky-400/40',
        border: 'border-sky-500/30 hover:border-sky-400/65',
        glow: 'from-sky-500/15 via-cyan-500/10 to-slate-900/60',
        accentText: 'text-sky-300',
      };
    case 'STARTER':
      return {
        badge: 'bg-emerald-500/20 text-emerald-300 border border-emerald-400/40',
        border: 'border-emerald-500/35 hover:border-emerald-400/65',
        glow: 'from-emerald-500/15 via-sky-500/10 to-slate-900/60',
        accentText: 'text-emerald-300',
      };
    default:
      return {
        badge: 'bg-slate-700/60 text-slate-300 border border-slate-600/50',
        border: 'border-slate-700/70 hover:border-slate-500',
        glow: 'from-slate-700/20 via-slate-800/20 to-slate-900/60',
        accentText: 'text-slate-300',
      };
  }
}

/**
 * Generates a crisp 64x32 Minecraft cape UV sheet for Star Client's procedural capes
 * so they appear sharp both in 2D locker/shop cards and on the Three.js 3D cape mesh.
 */
export function getProceduralCapeDataUrl(capeId: string): string | null {
  if (typeof document === 'undefined') return null;
  const cached = proceduralCapeCache.get(capeId);
  if (cached) return cached;

  const known = new Set([
    'starclient_official',
    'galaxy_nebula',
    'cyber_neon',
    'crimson_flame',
    'sakura_blossom',
    'void_abyssal',
    'emerald_matrix',
    'animated_chroma',
    'animated_cosmic',
    'pass_frostfall_mythic',
    'pass_astral_nova',
    'pass_solstice_flare',
    'pass_phantom_eclipse',
  ]);
  if (!known.has(capeId)) return null;

  const c = document.createElement('canvas');
  c.width = 64;
  c.height = 32;
  const ctx = c.getContext('2d')!;
  ctx.imageSmoothingEnabled = false;

  const fillFace = (drawFn: (ox: number, oy: number) => void) => {
    // Front face (1,1 10x16) and back face (12,1 10x16)
    drawFn(1, 1);
    drawFn(12, 1);
    // Side & top/bottom trim so 3D cape edges look seamless
    ctx.fillStyle = '#0b1020';
    ctx.fillRect(0, 1, 1, 16);
    ctx.fillRect(11, 1, 1, 16);
    ctx.fillRect(1, 0, 20, 1);
  };

  fillFace((ox, oy) => {
    if (capeId === 'starclient_official') {
      const grad = ctx.createLinearGradient(ox, oy, ox, oy + 16);
      grad.addColorStop(0, '#09142b');
      grad.addColorStop(0.55, '#0f254f');
      grad.addColorStop(1, '#071327');
      ctx.fillStyle = grad;
      ctx.fillRect(ox, oy, 10, 16);
      // Border trim
      ctx.fillStyle = '#38bdf8';
      ctx.fillRect(ox, oy, 10, 1);
      ctx.fillRect(ox, oy + 15, 10, 1);
      // Four-point star emblem
      ctx.fillStyle = '#fbbf24';
      ctx.fillRect(ox + 4, oy + 4, 2, 7);
      ctx.fillRect(ox + 2, oy + 7, 6, 1);
      ctx.fillStyle = '#fef08a';
      ctx.fillRect(ox + 4, oy + 6, 2, 3);
      ctx.fillRect(ox + 3, oy + 7, 4, 1);
      // Corner stars
      ctx.fillStyle = '#7dd3fc';
      ctx.fillRect(ox + 1, oy + 2, 1, 1);
      ctx.fillRect(ox + 8, oy + 3, 1, 1);
      ctx.fillRect(ox + 2, oy + 12, 1, 1);
      ctx.fillRect(ox + 7, oy + 13, 1, 1);
    } else if (capeId === 'galaxy_nebula') {
      const grad = ctx.createLinearGradient(ox, oy, ox + 10, oy + 16);
      grad.addColorStop(0, '#120829');
      grad.addColorStop(0.5, '#3b1566');
      grad.addColorStop(1, '#0d1b3e');
      ctx.fillStyle = grad;
      ctx.fillRect(ox, oy, 10, 16);
      ctx.fillStyle = '#c084fc';
      ctx.fillRect(ox + 2, oy + 4, 5, 4);
      ctx.fillStyle = '#22d3ee';
      ctx.fillRect(ox + 4, oy + 8, 4, 4);
      ctx.fillStyle = '#f8fafc';
      ctx.fillRect(ox + 1, oy + 2, 1, 1);
      ctx.fillRect(ox + 7, oy + 3, 1, 1);
      ctx.fillRect(ox + 5, oy + 6, 1, 1);
      ctx.fillRect(ox + 2, oy + 11, 1, 1);
      ctx.fillRect(ox + 8, oy + 13, 1, 1);
    } else if (capeId === 'cyber_neon') {
      ctx.fillStyle = '#090d1a';
      ctx.fillRect(ox, oy, 10, 16);
      ctx.fillStyle = '#06b6d4';
      ctx.fillRect(ox, oy, 10, 1);
      ctx.fillRect(ox, oy + 15, 10, 1);
      ctx.fillRect(ox + 1, oy + 2, 1, 12);
      ctx.fillRect(ox + 2, oy + 6, 6, 1);
      ctx.fillStyle = '#ec4899';
      ctx.fillRect(ox + 8, oy + 2, 1, 12);
      ctx.fillRect(ox + 3, oy + 9, 5, 1);
      ctx.fillStyle = '#a5f3fc';
      ctx.fillRect(ox + 4, oy + 4, 2, 2);
    } else if (capeId === 'crimson_flame') {
      const grad = ctx.createLinearGradient(ox, oy, ox, oy + 16);
      grad.addColorStop(0, '#1f0b12');
      grad.addColorStop(0.45, '#991b1b');
      grad.addColorStop(0.8, '#ea580c');
      grad.addColorStop(1, '#facc15');
      ctx.fillStyle = grad;
      ctx.fillRect(ox, oy, 10, 16);
      ctx.fillStyle = '#fb923c';
      ctx.fillRect(ox + 2, oy + 7, 2, 5);
      ctx.fillRect(ox + 6, oy + 6, 2, 6);
      ctx.fillStyle = '#fef08a';
      ctx.fillRect(ox + 4, oy + 10, 2, 5);
    } else if (capeId === 'sakura_blossom') {
      const grad = ctx.createLinearGradient(ox, oy, ox, oy + 16);
      grad.addColorStop(0, '#2b102f');
      grad.addColorStop(0.6, '#831843');
      grad.addColorStop(1, '#f472b6');
      ctx.fillStyle = grad;
      ctx.fillRect(ox, oy, 10, 16);
      ctx.fillStyle = '#fbcfe8';
      ctx.fillRect(ox + 2, oy + 3, 2, 2);
      ctx.fillRect(ox + 6, oy + 5, 2, 2);
      ctx.fillRect(ox + 3, oy + 9, 2, 2);
      ctx.fillRect(ox + 7, oy + 11, 2, 2);
      ctx.fillStyle = '#fdf2f8';
      ctx.fillRect(ox + 5, oy + 7, 1, 1);
      ctx.fillRect(ox + 1, oy + 13, 1, 1);
    } else if (capeId === 'void_abyssal') {
      ctx.fillStyle = '#06070d';
      ctx.fillRect(ox, oy, 10, 16);
      ctx.fillStyle = '#14b8a6';
      ctx.fillRect(ox + 3, oy + 3, 4, 9);
      ctx.fillStyle = '#a855f7';
      ctx.fillRect(ox + 4, oy + 4, 2, 7);
      ctx.fillStyle = '#5eead4';
      ctx.fillRect(ox + 1, oy + 2, 1, 1);
      ctx.fillRect(ox + 8, oy + 12, 1, 1);
    } else if (capeId === 'emerald_matrix') {
      ctx.fillStyle = '#04120a';
      ctx.fillRect(ox, oy, 10, 16);
      ctx.fillStyle = '#10b981';
      ctx.fillRect(ox + 1, oy + 1, 1, 8);
      ctx.fillRect(ox + 4, oy + 3, 1, 10);
      ctx.fillRect(ox + 7, oy + 2, 1, 9);
      ctx.fillStyle = '#6ee7b7';
      ctx.fillRect(ox + 2, oy + 7, 1, 6);
      ctx.fillRect(ox + 5, oy + 9, 1, 5);
      ctx.fillRect(ox + 8, oy + 6, 1, 8);
    } else if (capeId === 'animated_chroma') {
      const colors = ['#ef4444', '#f97316', '#facc15', '#22c55e', '#06b6d4', '#3b82f6', '#a855f7', '#ec4899'];
      for (let y = 0; y < 16; y++) {
        for (let x = 0; x < 10; x++) {
          ctx.fillStyle = colors[(x + y) % colors.length];
          ctx.fillRect(ox + x, oy + y, 1, 1);
        }
      }
    } else if (capeId === 'animated_cosmic') {
      const grad = ctx.createLinearGradient(ox, oy, ox, oy + 16);
      grad.addColorStop(0, '#0b0724');
      grad.addColorStop(0.5, '#1d1459');
      grad.addColorStop(1, '#091e3a');
      ctx.fillStyle = grad;
      ctx.fillRect(ox, oy, 10, 16);
      ctx.fillStyle = '#38bdf8';
      ctx.fillRect(ox + 2, oy + 4, 6, 1);
      ctx.fillRect(ox + 2, oy + 11, 6, 1);
      ctx.fillStyle = '#c084fc';
      ctx.fillRect(ox + 4, oy + 6, 2, 4);
      ctx.fillStyle = '#f8fafc';
      ctx.fillRect(ox + 4, oy + 7, 2, 2);
    } else if (
      capeId === 'pass_frostfall_mythic' ||
      capeId === 'pass_astral_nova' ||
      capeId === 'pass_solstice_flare' ||
      capeId === 'pass_phantom_eclipse'
    ) {
      const palette: Record<string, [string, string, string]> = {
        pass_frostfall_mythic: ['#0b1f3a', '#38bdf8', '#e0f2fe'],
        pass_astral_nova: ['#1a103d', '#a855f7', '#22d3ee'],
        pass_solstice_flare: ['#291406', '#f97316', '#fde047'],
        pass_phantom_eclipse: ['#1e0b18', '#ef4444', '#fbbf24'],
      };
      const [bg, pri, acc] = palette[capeId];
      const grad = ctx.createLinearGradient(ox, oy, ox, oy + 16);
      grad.addColorStop(0, bg);
      grad.addColorStop(0.5, pri);
      grad.addColorStop(1, acc);
      ctx.fillStyle = grad;
      ctx.fillRect(ox, oy, 10, 16);
      ctx.fillStyle = acc;
      ctx.fillRect(ox + 4, oy + 6, 2, 2);
      ctx.fillStyle = pri;
      ctx.fillRect(ox + 4, oy + 4, 2, 1);
      ctx.fillRect(ox + 4, oy + 9, 2, 1);
      ctx.fillRect(ox + 2, oy + 6, 1, 2);
      ctx.fillRect(ox + 7, oy + 6, 1, 2);
    }
  });

  const url = c.toDataURL('image/png');
  proceduralCapeCache.set(capeId, url);
  return url;
}

export function resolveCapeTextureUrl(preset: Pick<StarCosmeticPreset, 'id' | 'textureDataUrl'>): string | null {
  return preset.textureDataUrl || getProceduralCapeDataUrl(preset.id);
}

/**
 * Crops the front face (x=1, y=1, w=10, h=16 on a standard 64x32 cape UV sheet)
 * and renders a razor-sharp pixelated thumbnail data URL.
 */
export function cropCapeFrontDataUrl(sourceDataUrl: string): Promise<string> {
  const cached = croppedCapeCache.get(sourceDataUrl);
  if (cached) return Promise.resolve(cached);

  return new Promise((resolve) => {
    const img = new Image();
    img.onload = () => {
      const w = img.naturalWidth || img.width;
      const h = img.naturalHeight || img.height;
      const out = document.createElement('canvas');
      out.width = 100;
      out.height = 160;
      const ctx = out.getContext('2d')!;
      ctx.imageSmoothingEnabled = false;

      // Standard Minecraft / OptiFine cape UV layout has 2:1 aspect ratio
      const isCapeSheet = w >= 64 && h >= 32 && w / h >= 1.85 && w / h <= 2.15;
      if (isCapeSheet) {
        const sx = Math.round(w / 64);
        const sy = Math.round(h / 32);
        const sw = Math.max(1, Math.round((w * 10) / 64));
        const sh = Math.max(1, Math.round((h * 16) / 32));
        ctx.drawImage(img, sx, sy, sw, sh, 0, 0, out.width, out.height);

        // Verify the cropped face has visible pixels; if blank, draw full image
        const sample = ctx.getImageData(0, 0, out.width, out.height).data;
        let hasOpaque = false;
        for (let i = 3; i < sample.length; i += 16) {
          if (sample[i] > 10) {
            hasOpaque = true;
            break;
          }
        }
        if (!hasOpaque) {
          ctx.clearRect(0, 0, out.width, out.height);
          ctx.drawImage(img, 0, 0, out.width, out.height);
        }
      } else {
        ctx.drawImage(img, 0, 0, out.width, out.height);
      }

      const result = out.toDataURL('image/png');
      croppedCapeCache.set(sourceDataUrl, result);
      resolve(result);
    };
    img.onerror = () => resolve(sourceDataUrl);
    img.src = sourceDataUrl;
  });
}

export interface CosmeticArtworkSpec {
  primary: string;
  secondary: string;
  glyph: string;
  tag: string;
}

export interface RankColorTheme {
  hex: string;
  bg: string;
  border: string;
  text: string;
  glow: string;
}

/**
 * Exact colors from net.starclient.rank.Rank.java
 */
export function getRankColorTheme(rank: string): RankColorTheme {
  switch (rank.toUpperCase()) {
    case 'OWNER':
      return {
        hex: '#AA0000',
        bg: 'rgba(138, 12, 12, 0.42)',
        border: '#AA0000',
        text: '#FCA5A5',
        glow: 'rgba(170, 0, 0, 0.35)',
      };
    case 'ADMIN':
      return {
        hex: '#FF5555',
        bg: 'rgba(255, 85, 85, 0.18)',
        border: '#FF5555',
        text: '#FCA5A5',
        glow: 'rgba(255, 85, 85, 0.25)',
      };
    case 'DEVELOPER':
      return {
        hex: '#55FFFF',
        bg: 'rgba(85, 255, 255, 0.14)',
        border: '#55FFFF',
        text: '#A5F3FC',
        glow: 'rgba(85, 255, 255, 0.22)',
      };
    case 'MODERATOR':
      return {
        hex: '#00AAAA',
        bg: 'rgba(0, 170, 170, 0.22)',
        border: '#00AAAA',
        text: '#5EEAD4',
        glow: 'rgba(0, 170, 170, 0.24)',
      };
    case 'QA':
      return {
        hex: '#FFFF55',
        bg: 'rgba(255, 255, 85, 0.14)',
        border: '#EAB308',
        text: '#FEF08A',
        glow: 'rgba(255, 255, 85, 0.2)',
      };
    case 'PARTNER':
      return {
        hex: '#AA00AA',
        bg: 'rgba(170, 0, 170, 0.28)',
        border: '#C026D3',
        text: '#F0ABFC',
        glow: 'rgba(170, 0, 170, 0.28)',
      };
    case 'PREMIUM':
      return {
        hex: '#FF55FF',
        bg: 'rgba(255, 85, 255, 0.18)',
        border: '#FF55FF',
        text: '#F5D0FE',
        glow: 'rgba(255, 85, 255, 0.25)',
      };
    default:
      return {
        hex: '#FFFFFF',
        bg: 'rgba(148, 163, 184, 0.12)',
        border: 'rgba(148, 163, 184, 0.4)',
        text: '#E2E8F0',
        glow: 'rgba(148, 163, 184, 0.12)',
      };
  }
}

export interface StarCoinBundleProduct {
  sku: string;
  category: 'COINS' | 'BUNDLE' | 'RANK';
  name: string;
  subtitle: string;
  description: string;
  priceEur: string;
  coinsAmount: number;
  cosmeticsIncluded: string[];
  badge: string | null;
  featured: boolean;
}

export const STAR_COIN_BUNDLES: StarCoinBundleProduct[] = [
  {
    sku: 'coins_500',
    category: 'COINS',
    name: '500 Star Coins',
    subtitle: 'Starter Pouch',
    description: 'Unlock Common & Rare capes or particle trails for your Minecraft account.',
    priceEur: '€4.99',
    coinsAmount: 500,
    cosmeticsIncluded: [],
    badge: null,
    featured: false,
  },
  {
    sku: 'coins_1200',
    category: 'COINS',
    name: '1,200 Star Coins',
    subtitle: 'Adventurer Pack (+20% Bonus)',
    description: '1,000 base coins + 200 bonus Star Coins. Great for Epic capes & headwear.',
    priceEur: '€9.99',
    coinsAmount: 1200,
    cosmeticsIncluded: [],
    badge: '+20% BONUS',
    featured: false,
  },
  {
    sku: 'coins_2800',
    category: 'COINS',
    name: '2,800 Star Coins',
    subtitle: 'Star Vault (+40% Bonus)',
    description: '2,000 base coins + 800 bonus Star Coins. Unlock Legendary 3D Wings & rare Minecon capes!',
    priceEur: '€19.99',
    coinsAmount: 2800,
    cosmeticsIncluded: [],
    badge: 'MOST POPULAR',
    featured: true,
  },
  {
    sku: 'coins_6500',
    category: 'COINS',
    name: '6,500 Star Coins',
    subtitle: 'Celestial Treasury (+62% Bonus)',
    description: '4,000 base coins + 2,500 bonus Star Coins. Ultimate collector bundle for your entire wardrobe.',
    priceEur: '€39.99',
    coinsAmount: 6500,
    cosmeticsIncluded: [],
    badge: 'BEST VALUE',
    featured: true,
  },
];

export const STAR_FEATURED_BUNDLES: StarCoinBundleProduct[] = [
  {
    sku: 'bundle_celestial_origins',
    category: 'BUNDLE',
    name: 'Celestial Origins Bundle',
    subtitle: '4 Signature Cosmetics + 500 Star Coins',
    description:
      'Instantly unlocks Galaxy Nebula Cape, Cyber Neon Cape, Archangel Light 3D Wings, Golden Halo Headwear, and 500 bonus Star Coins!',
    priceEur: '€12.99',
    coinsAmount: 500,
    cosmeticsIncluded: ['galaxy_nebula', 'cyber_neon', 'angel_light', 'angel_halo'],
    badge: 'SAVE 45%',
    featured: true,
  },
  {
    sku: 'rank_premium_monthly',
    category: 'RANK',
    name: 'Premium / Plus (30 Days)',
    subtitle: 'Monthly Supporter Pass',
    description:
      'Unlocks Mythic Animated Capes, 16-Segment Wavey Cape Physics, 25% Star Coin Shop Discount, colored ⭐ Nametag & Tab badge, plus +250 bonus Star Coins!',
    priceEur: '€4.99',
    coinsAmount: 250,
    cosmeticsIncluded: [],
    badge: '+250 COINS INCLUDED',
    featured: false,
  },
  {
    sku: 'rank_premium_lifetime',
    category: 'RANK',
    name: 'Premium / Plus (Lifetime)',
    subtitle: 'Permanent Supporter Upgrade',
    description:
      'Own Star Client Premium forever! Permanent access to Mythic Animated Capes, Wavey Cape Physics, 25% Store Discount, ⭐ Pink Supporter Badge, plus +1,000 bonus Star Coins!',
    priceEur: '€14.99',
    coinsAmount: 1000,
    cosmeticsIncluded: [],
    badge: 'LIFETIME • +1,000 COINS',
    featured: true,
  },
];

export function getNonCapeArtwork(preset: StarCosmeticPreset): CosmeticArtworkSpec {
  switch (preset.id) {
    case 'dragon_void':
      return { primary: '#9333ea', secondary: '#1e1b4b', glyph: '🐉', tag: 'VOID WINGS' };
    case 'angel_light':
      return { primary: '#fde68a', secondary: '#0ea5e9', glyph: '🕊️', tag: 'SERAPH WINGS' };
    case 'demon_flame':
      return { primary: '#ef4444', secondary: '#450a0a', glyph: '🔥', tag: 'INFERNAL WINGS' };
    case 'fairy_prismatic':
      return { primary: '#f472b6', secondary: '#38bdf8', glyph: '🦋', tag: 'FAIRY WINGS' };
    case 'cyber_mecha':
      return { primary: '#22d3ee', secondary: '#0f172a', glyph: '⚡', tag: 'MECHA WINGS' };
    case 'phoenix_solar':
      return { primary: '#f97316', secondary: '#7c2d12', glyph: '🔥', tag: 'PHOENIX' };
    case 'frost_crystal':
      return { primary: '#38bdf8', secondary: '#0c4a6e', glyph: '❄', tag: 'FROST SHARDS' };
    case 'celestial_starlight':
      return { primary: '#a855f7', secondary: '#1e1b4b', glyph: '✦', tag: 'STARLIGHT' };
    case 'monarch_butterfly':
      return { primary: '#fb923c', secondary: '#18181b', glyph: '🦋', tag: 'MONARCH' };
    case 'bone_wither':
      return { primary: '#e7e5e4', secondary: '#18181b', glyph: '☠', tag: 'WITHER BONE' };
    case 'sakura_petals':
      return { primary: '#f472b6', secondary: '#831843', glyph: '🌸', tag: 'SAKURA' };
    case 'steampunk_clockwork':
      return { primary: '#fbbf24', secondary: '#451a03', glyph: '⚙', tag: 'CLOCKWORK' };
    case 'angel_halo':
      return { primary: '#fbbf24', secondary: '#fef08a', glyph: '😇', tag: 'DIVINE HALO' };
    case 'demon_horns':
      return { primary: '#dc2626', secondary: '#1f2937', glyph: '😈', tag: 'HORNS' };
    case 'ninja_bandana':
      return { primary: '#38bdf8', secondary: '#0f172a', glyph: '🥷', tag: 'SHINOBI' };
    case 'cat_ears':
      return { primary: '#f472b6', secondary: '#4c1d95', glyph: '🐱', tag: 'NEKO EARS' };
    case 'royal_crown':
      return { primary: '#facc15', secondary: '#7f1d1d', glyph: '👑', tag: 'ROYAL CROWN' };
    case 'gaming_headset':
      return { primary: '#22d3ee', secondary: '#1e293b', glyph: '🎧', tag: 'RGB HEADSET' };
    case 'wizard_hat':
      return { primary: '#a855f7', secondary: '#1e1b4b', glyph: '🧙', tag: 'ARCANE HAT' };
    case 'samurai_kabuto':
      return { primary: '#facc15', secondary: '#991b1b', glyph: '⚔', tag: 'KABUTO' };
    case 'cyber_visor':
      return { primary: '#22d3ee', secondary: '#0f172a', glyph: '🕶', tag: 'CYBER VISOR' };
    case 'straw_hat':
      return { primary: '#fde047', secondary: '#991b1b', glyph: '👒', tag: 'STRAW HAT' };
    case 'bunny_ears':
      return { primary: '#f472b6', secondary: '#312e81', glyph: '🐰', tag: 'BUNNY EARS' };
    case 'astral_orbit':
      return { primary: '#38bdf8', secondary: '#1e1b4b', glyph: '✦', tag: 'ASTRAL ORBIT' };
    case 'pet_star_wisp':
      return { primary: '#fde047', secondary: '#0c4a6e', glyph: '✦', tag: 'AERIAL PET' };
    case 'pet_mini_dragon':
      return { primary: '#c084fc', secondary: '#18181b', glyph: '🐉', tag: 'AERIAL PET' };
    case 'pet_cyber_drone':
      return { primary: '#22d3ee', secondary: '#0f172a', glyph: '🤖', tag: 'AERIAL PET' };
    case 'pet_phoenix_chick':
      return { primary: '#f97316', secondary: '#7c2d12', glyph: '🔥', tag: 'AERIAL PET' };
    case 'pet_mini_wolf':
      return { primary: '#e2e8f0', secondary: '#7f1d1d', glyph: '🐺', tag: 'GROUND PET' };
    case 'pet_arctic_fox':
      return { primary: '#bae6fd', secondary: '#0f172a', glyph: '🦊', tag: 'GROUND PET' };
    case 'pet_calico_cat':
      return { primary: '#fb923c', secondary: '#292524', glyph: '🐱', tag: 'GROUND PET' };
    case 'pet_mini_golem':
      return { primary: '#cbd5e1', secondary: '#14532d', glyph: '🛡', tag: 'GROUND PET' };
    case 'stardust':
      return { primary: '#fde047', secondary: '#0c4a6e', glyph: '⭐', tag: 'STAR ORBIT' };
    case 'flame':
      return { primary: '#f97316', secondary: '#ef4444', glyph: '🔥', tag: 'FIRE HELIX' };
    case 'hearts':
      return { primary: '#fb7185', secondary: '#be123c', glyph: '💖', tag: 'HEART HALO' };
    case 'portal':
      return { primary: '#a855f7', secondary: '#3b0764', glyph: '🌀', tag: 'VOID VORTEX' };
    case 'chroma':
      return { primary: '#22d3ee', secondary: '#c084fc', glyph: '🔮', tag: 'CHROMA RUNES' };
    case 'snow':
      return { primary: '#bae6fd', secondary: '#0284c7', glyph: '❄️', tag: 'FROST FLURRY' };
    case 'sakura_swirl':
      return { primary: '#f472b6', secondary: '#831843', glyph: '🌸', tag: 'SAKURA SWIRL' };
    case 'emerald_wisps':
      return { primary: '#34d399', secondary: '#064e3b', glyph: '💚', tag: 'SPIRIT WISPS' };
    case 'cyber_matrix':
      return { primary: '#22d3ee', secondary: '#065f46', glyph: '⚡', tag: 'CYBER MATRIX' };
    case 'lightning_storm':
      return { primary: '#38bdf8', secondary: '#1e293b', glyph: '🌩', tag: 'STORM AURA' };
    case 'solar_eclipse':
      return { primary: '#fbbf24', secondary: '#18181b', glyph: '☀', tag: 'ECLIPSE' };
    case 'celestial_nova':
      return { primary: '#818cf8', secondary: '#1e1b4b', glyph: '🌌', tag: 'GALAXY NOVA' };
    case 'badge_star':
      return { primary: '#fbbf24', secondary: '#784808', glyph: '★', tag: 'STAR BADGE' };
    case 'badge_shield':
      return { primary: '#38bdf8', secondary: '#1e293b', glyph: '🛡', tag: 'FAIR-PLAY' };
    case 'badge_heart':
      return { primary: '#f43f5e', secondary: '#73122a', glyph: '❤', tag: 'HEART BADGE' };
    case 'badge_sword':
      return { primary: '#7dd3fc', secondary: '#1c2638', glyph: '⚔', tag: 'DUELIST' };
    case 'badge_emerald':
      return { primary: '#34d399', secondary: '#064e3b', glyph: '❖', tag: 'EMERALD' };
    case 'badge_lightning':
      return { primary: '#38e1ff', secondary: '#0e4e78', glyph: '⚡', tag: 'STORM BOLT' };
    case 'badge_flame':
      return { primary: '#f97316', secondary: '#731c0c', glyph: '🔥', tag: 'BLAZE' };
    case 'badge_sun':
      return { primary: '#fbbf24', secondary: '#92400e', glyph: '☀', tag: 'SOLAR FLARE' };
    case 'badge_moon':
      return { primary: '#fde68a', secondary: '#4c1d95', glyph: '☾', tag: 'LUNAR' };
    case 'badge_diamond':
      return { primary: '#22d3ee', secondary: '#0e5f82', glyph: '◆', tag: 'DIAMOND' };
    case 'badge_snowflake':
      return { primary: '#93e5ff', secondary: '#1e3a8a', glyph: '❄', tag: 'FROSTFALL' };
    case 'badge_verified':
      return { primary: '#38bdf8', secondary: '#0c4a6e', glyph: '✔', tag: 'VERIFIED' };
    case 'badge_crown':
      return { primary: '#f59e0b', secondary: '#78350f', glyph: '♛', tag: 'ROYAL CROWN' };
    case 'badge_og':
      return { primary: '#fbbf24', secondary: '#201812', glyph: 'OG', tag: 'FOUNDERS OG' };
    case 'badge_cosmic':
      return { primary: '#c084fc', secondary: '#2e1065', glyph: '✦', tag: 'ASTRAL NOVA' };
    case 'badge_staff':
      return { primary: '#ef4444', secondary: '#7f1d1d', glyph: '⚜', tag: 'STAFF CREST' };
    default:
      return { primary: '#38bdf8', secondary: '#1e293b', glyph: '✦', tag: preset.category };
  }
}
