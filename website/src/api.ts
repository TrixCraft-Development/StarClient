export interface RankMeta {
  id: string;
  name: string;
  color: string;
  order: number;
}

export interface LinkedMcAccount {
  uuid: string;
  username: string;
  rank: string;
  rankMeta: RankMeta;
  starCoins: number;
  verifiedVia: string;
  unlockedCosmetics: string[];
}

export interface WebUser {
  id: number;
  email: string;
  username: string;
  isAdmin: boolean;
  createdAt: string;
}

export interface OrderRecord {
  id: number;
  order_number: string;
  target_mc_uuid: string;
  target_mc_username: string;
  product_sku: string;
  product_name: string;
  amount_cents: number;
  coins_granted: number;
  rank_granted: string | null;
  provider: string;
  status: string;
  is_gift: number;
  created_at: string;
}

export interface CosmeticCatalogItem {
  id: string;
  displayName: string;
  type: 'CAPE' | 'WINGS' | 'HEADWEAR' | 'PET' | 'AURA' | 'BADGE';
  rarity: 'STARTER' | 'COMMON' | 'RARE' | 'EPIC' | 'LEGENDARY' | 'MYTHIC';
  basePrice: number;
  requiresPremium: boolean;
  isAnimated: boolean;
  description: string;
  icon: string;
  capeTexture?: string;
  gradient?: string;
}

export interface StoreProduct {
  id: number;
  sku: string;
  category: 'COINS' | 'RANK' | 'BUNDLE';
  name: string;
  subtitle: string;
  description: string;
  price_cents: number;
  coins_amount: number;
  grant_rank: string | null;
  cosmetics: string[];
  badge: string | null;
  featured: boolean;
}

export async function apiFetch<T = any>(url: string, options?: RequestInit): Promise<T> {
  const res = await fetch(url, {
    credentials: 'include',
    headers: {
      'Content-Type': 'application/json',
      ...(options?.headers || {}),
    },
    ...options,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data?.error || `Request failed (${res.status})`);
  }
  return data as T;
}

export function formatEur(cents: number): string {
  return `€${(cents / 100).toFixed(2)}`;
}

export function computeEffectivePrice(item: CosmeticCatalogItem, rank = 'USER'): number {
  if (item.basePrice <= 0 || item.rarity === 'STARTER') return 0;
  if (['DEVELOPER', 'ADMIN', 'OWNER'].includes(rank)) return 0;
  if (['PREMIUM', 'PARTNER', 'QA', 'MODERATOR'].includes(rank)) {
    const disc = Math.round(item.basePrice * 0.75);
    return Math.max(5, Math.round(disc / 5) * 5);
  }
  return item.basePrice;
}
