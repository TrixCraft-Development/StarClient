import express from 'express';
import http from 'node:http';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { attachSocialHub } from './socialHub.js';
import {
  db,
  initDatabase,
  syncJarRelease,
  hashPassword,
  verifyPassword,
  normalizeUuid,
  createOfflineUuid,
} from './db.js';
import {
  COSMETICS_CATALOG,
  COSMETICS_BY_ID,
  RANKS_META,
  RARITY_META,
  computeEffectiveCoinPrice,
} from './cosmeticsCatalog.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PORT || 3001);
const JWT_SECRET = process.env.JWT_SECRET || 'starclient-dev-hmac-secret-2026-change-in-prod';
const PUBLIC_WEB_URL = process.env.PUBLIC_WEB_URL || 'http://localhost:3001';

initDatabase();

const app = express();
app.use(express.json({ limit: '2mb' }));

app.get('/api/health', (_req, res) => {
  res.json({ ok: true, service: 'starclient-website', timestamp: Date.now() });
});

// --- LIGHTWEIGHT SIGNED JWT & COOKIE HELPERS ---

function signToken(payload, expiresInSec = 60 * 60 * 24 * 14) {
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const body = Buffer.from(
    JSON.stringify({ ...payload, exp: Math.floor(Date.now() / 1000) + expiresInSec })
  ).toString('base64url');
  const sig = crypto.createHmac('sha256', JWT_SECRET).update(`${header}.${body}`).digest('base64url');
  return `${header}.${body}.${sig}`;
}

function verifyToken(token) {
  if (!token || typeof token !== 'string') return null;
  const parts = token.split('.');
  if (parts.length !== 3) return null;
  const [header, body, sig] = parts;
  const expected = crypto.createHmac('sha256', JWT_SECRET).update(`${header}.${body}`).digest('base64url');
  if (sig.length !== expected.length || !crypto.timingSafeEqual(Buffer.from(sig), Buffer.from(expected))) {
    return null;
  }
  try {
    const data = JSON.parse(Buffer.from(body, 'base64url').toString('utf8'));
    if (!data.exp || data.exp < Math.floor(Date.now() / 1000)) return null;
    return data;
  } catch {
    return null;
  }
}

function parseCookies(req) {
  const raw = req.headers.cookie || '';
  const out = {};
  for (const pair of raw.split(';')) {
    const idx = pair.indexOf('=');
    if (idx > 0) {
      const k = pair.slice(0, idx).trim();
      const v = decodeURIComponent(pair.slice(idx + 1).trim());
      out[k] = v;
    }
  }
  return out;
}

function setSessionCookie(res, token) {
  res.setHeader(
    'Set-Cookie',
    `sc_session=${encodeURIComponent(token)}; Path=/; HttpOnly; SameSite=Lax; Max-Age=${60 * 60 * 24 * 14}`
  );
}

function clearSessionCookie(res) {
  res.setHeader('Set-Cookie', 'sc_session=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0');
}

function getAuthUser(req) {
  const cookies = parseCookies(req);
  let token = cookies.sc_session;
  if (!token && req.headers.authorization?.startsWith('Bearer ')) {
    token = req.headers.authorization.slice(7).trim();
  }
  const decoded = verifyToken(token);
  if (!decoded?.uid) return null;
  const user = db
    .prepare('SELECT id, email, username, is_admin, created_at FROM users WHERE id = ?')
    .get(decoded.uid);
  return user || null;
}

function requireAuth(req, res, next) {
  const user = getAuthUser(req);
  if (!user) return res.status(401).json({ error: 'Please sign in first.' });
  req.user = user;
  next();
}

function requireAdmin(req, res, next) {
  const user = getAuthUser(req);
  if (!user || !user.is_admin) {
    return res.status(403).json({ error: 'Staff Admin permissions required.' });
  }
  req.user = user;
  next();
}

// --- MINECRAFT PROFILE & ACCOUNT HELPERS ---

async function resolveMinecraftIdentity(usernameOrUuid) {
  const clean = String(usernameOrUuid || '').trim();
  if (!clean) return null;

  const maybeUuid = normalizeUuid(clean);
  if (maybeUuid) {
    const existing = db.prepare('SELECT uuid, mc_username FROM mc_accounts WHERE uuid = ?').get(maybeUuid);
    return { uuid: maybeUuid, username: existing?.mc_username || clean.slice(0, 8) };
  }

  // Check if already known in local DB by username
  const byName = db
    .prepare('SELECT uuid, mc_username FROM mc_accounts WHERE LOWER(mc_username) = LOWER(?)')
    .get(clean);
  if (byName) {
    return { uuid: byName.uuid, username: byName.mc_username };
  }

  // Try official Mojang API lookup with short timeout, falling back to deterministic offline UUID
  try {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), 2200);
    const resp = await fetch(`https://api.mojang.com/users/profiles/minecraft/${encodeURIComponent(clean)}`, {
      signal: ctrl.signal,
    });
    clearTimeout(timer);
    if (resp.ok) {
      const data = await resp.json();
      if (data?.id && data?.name) {
        return { uuid: normalizeUuid(data.id), username: data.name };
      }
    }
  } catch {
    // Offline or unreachable — fall back cleanly
  }

  const safeName = clean.slice(0, 16);
  return { uuid: createOfflineUuid(safeName), username: safeName };
}

function ensureMcAccountRow(uuid, username) {
  const norm = normalizeUuid(uuid);
  if (!norm) return null;
  db.prepare(`
    INSERT INTO mc_accounts (uuid, mc_username)
    VALUES (?, ?)
    ON CONFLICT(uuid) DO UPDATE SET
      mc_username = COALESCE(NULLIF(excluded.mc_username, ''), mc_accounts.mc_username),
      updated_at = datetime('now')
  `).run(norm, username || 'Player');

  db.prepare(`
    INSERT OR IGNORE INTO mc_cosmetic_unlocks (mc_uuid, cosmetic_id, source)
    VALUES (?, 'starclient_official', 'STARTER')
  `).run(norm);

  return db.prepare('SELECT * FROM mc_accounts WHERE uuid = ?').get(norm);
}

function getUnlockedIdsForMc(uuid) {
  const rows = db
    .prepare('SELECT cosmetic_id FROM mc_cosmetic_unlocks WHERE mc_uuid = ? ORDER BY unlocked_at ASC')
    .all(uuid);
  const ids = rows.map((r) => r.cosmetic_id);
  if (!ids.includes('starclient_official')) ids.unshift('starclient_official');
  return ids;
}

function upgradeRankIfHigher(uuid, newRank) {
  if (!newRank || !RANKS_META[newRank]) return;
  const cur = db.prepare('SELECT rank FROM mc_accounts WHERE uuid = ?').get(uuid);
  const curOrder = RANKS_META[cur?.rank]?.order ?? 0;
  const nextOrder = RANKS_META[newRank].order;
  if (nextOrder > curOrder) {
    db.prepare("UPDATE mc_accounts SET rank = ?, updated_at = datetime('now') WHERE uuid = ?").run(newRank, uuid);
  }
}

function buildUserSessionPayload(user) {
  const mcRows = db
    .prepare('SELECT uuid, mc_username, rank, star_coins, verified_via, updated_at FROM mc_accounts WHERE user_id = ? ORDER BY updated_at DESC')
    .all(user.id);

  const mcAccounts = mcRows.map((row) => ({
    uuid: row.uuid,
    username: row.mc_username,
    rank: row.rank,
    rankMeta: RANKS_META[row.rank] || RANKS_META.USER,
    starCoins: row.star_coins,
    verifiedVia: row.verified_via,
    unlockedCosmetics: getUnlockedIdsForMc(row.uuid),
  }));

  const orders = db
    .prepare('SELECT * FROM orders WHERE user_id = ? ORDER BY id DESC LIMIT 25')
    .all(user.id);

  return {
    user: {
      id: user.id,
      email: user.email,
      username: user.username,
      isAdmin: Boolean(user.is_admin),
      createdAt: user.created_at,
    },
    mcAccounts,
    orders,
  };
}

// ============================================================================
// 1. AUTH ENDPOINTS
// ============================================================================

app.post('/api/auth/register', async (req, res) => {
  const email = String(req.body?.email || '').trim().toLowerCase();
  const username = String(req.body?.username || '').trim();
  const password = String(req.body?.password || '');
  const mcUsername = String(req.body?.mcUsername || '').trim();

  if (!email.includes('@') || email.length < 5) {
    return res.status(400).json({ error: 'Please enter a valid email address.' });
  }
  if (!/^[a-zA-Z0-9_.-]{3,24}$/.test(username)) {
    return res.status(400).json({ error: 'Username must be 3–24 characters (letters, numbers, _ . -).' });
  }
  if (password.length < 6) {
    return res.status(400).json({ error: 'Password must be at least 6 characters.' });
  }

  const clash = db
    .prepare('SELECT id FROM users WHERE LOWER(email) = LOWER(?) OR LOWER(username) = LOWER(?)')
    .get(email, username);
  if (clash) {
    return res.status(409).json({ error: 'An account with that email or username already exists.' });
  }

  const ins = db
    .prepare('INSERT INTO users (email, username, password_hash, is_admin) VALUES (?, ?, ?, 0)')
    .run(email, username, hashPassword(password));
  const userId = Number(ins.lastInsertRowid);

  // Optionally link initial Minecraft username on signup if unclaimed
  if (mcUsername) {
    const resolved = await resolveMinecraftIdentity(mcUsername);
    if (resolved) {
      const row = ensureMcAccountRow(resolved.uuid, resolved.username);
      if (row && !row.user_id) {
        db.prepare("UPDATE mc_accounts SET user_id = ?, verified_via = 'USERNAME_LOOKUP', updated_at = datetime('now') WHERE uuid = ?")
          .run(userId, resolved.uuid);
      }
    }
  }

  const user = db.prepare('SELECT id, email, username, is_admin, created_at FROM users WHERE id = ?').get(userId);
  const token = signToken({ uid: user.id });
  setSessionCookie(res, token);
  return res.json(buildUserSessionPayload(user));
});

app.post('/api/auth/login', (req, res) => {
  const login = String(req.body?.login || '').trim();
  const password = String(req.body?.password || '');
  if (!login || !password) {
    return res.status(400).json({ error: 'Enter your email/username and password.' });
  }

  const user = db
    .prepare('SELECT * FROM users WHERE LOWER(email) = LOWER(?) OR LOWER(username) = LOWER(?)')
    .get(login, login);
  if (!user || !verifyPassword(password, user.password_hash)) {
    return res.status(401).json({ error: 'Invalid credentials.' });
  }

  const token = signToken({ uid: user.id });
  setSessionCookie(res, token);
  return res.json(buildUserSessionPayload(user));
});

app.post('/api/auth/logout', (_req, res) => {
  clearSessionCookie(res);
  return res.json({ ok: true });
});

app.get('/api/auth/me', (req, res) => {
  const user = getAuthUser(req);
  if (!user) return res.json({ user: null, mcAccounts: [], orders: [] });
  return res.json(buildUserSessionPayload(user));
});

// ============================================================================
// 2. MINECRAFT ACCOUNT LINKING & PROMO REDEMPTION
// ============================================================================

app.post('/api/account/link-code', requireAuth, (req, res) => {
  let code = String(req.body?.code || '').trim().toUpperCase();
  if (code.startsWith('STAR-')) code = code.slice(5);
  if (!code) return res.status(400).json({ error: 'Enter the 6-character link code from Star Client.' });

  const fullCode = `STAR-${code}`;
  const row = db
    .prepare('SELECT * FROM link_codes WHERE code = ? OR code = ?')
    .get(fullCode, code);

  if (!row || row.expires_at < Date.now()) {
    return res.status(400).json({ error: 'Invalid or expired link code. Generate a fresh code in Cosmetics Studio.' });
  }

  ensureMcAccountRow(row.mc_uuid, row.mc_username);
  db.prepare("UPDATE mc_accounts SET user_id = ?, mc_username = ?, verified_via = 'INGAME_CODE', updated_at = datetime('now') WHERE uuid = ?")
    .run(req.user.id, row.mc_username, row.mc_uuid);
  db.prepare('DELETE FROM link_codes WHERE code = ?').run(row.code);

  return res.json({
    message: `Verified & linked Minecraft account ${row.mc_username}!`,
    ...buildUserSessionPayload(req.user),
  });
});

app.post('/api/account/link-username', requireAuth, async (req, res) => {
  const mcUsername = String(req.body?.username || '').trim();
  if (!mcUsername) return res.status(400).json({ error: 'Enter a Minecraft username or UUID.' });

  const resolved = await resolveMinecraftIdentity(mcUsername);
  if (!resolved) return res.status(400).json({ error: 'Could not resolve Minecraft account.' });

  const existing = ensureMcAccountRow(resolved.uuid, resolved.username);
  if (existing.user_id && existing.user_id !== req.user.id) {
    return res.status(409).json({
      error: 'That Minecraft account is already linked to another user. Use an In-Game Link Code from Star Client to transfer ownership.',
    });
  }

  db.prepare("UPDATE mc_accounts SET user_id = ?, mc_username = ?, verified_via = CASE WHEN verified_via = 'INGAME_CODE' THEN 'INGAME_CODE' ELSE 'USERNAME_LOOKUP' END, updated_at = datetime('now') WHERE uuid = ?")
    .run(req.user.id, resolved.username, resolved.uuid);

  return res.json({
    message: `Linked ${resolved.username} to your Star Client account!`,
    ...buildUserSessionPayload(req.user),
  });
});

app.delete('/api/account/unlink/:uuid', requireAuth, (req, res) => {
  const uuid = normalizeUuid(req.params.uuid);
  db.prepare('UPDATE mc_accounts SET user_id = NULL WHERE uuid = ? AND user_id = ?').run(uuid, req.user.id);
  return res.json(buildUserSessionPayload(req.user));
});

app.post('/api/account/redeem', requireAuth, (req, res) => {
  const code = String(req.body?.code || '').trim().toUpperCase();
  const targetUuid = normalizeUuid(req.body?.mcUuid);
  if (!code) return res.status(400).json({ error: 'Enter a promo or gift code.' });
  if (!targetUuid) return res.status(400).json({ error: 'Select a linked Minecraft account first.' });

  const mc = db.prepare('SELECT * FROM mc_accounts WHERE uuid = ? AND user_id = ?').get(targetUuid, req.user.id);
  if (!mc) return res.status(403).json({ error: 'That Minecraft account is not linked to your profile.' });

  const promo = db.prepare('SELECT * FROM promo_codes WHERE UPPER(code) = ? AND active = 1').get(code);
  if (!promo) return res.status(404).json({ error: 'Invalid or inactive promo code.' });
  if (promo.used_count >= promo.max_uses) {
    return res.status(400).json({ error: 'This promo code has reached its maximum redemptions.' });
  }

  const already = db
    .prepare('SELECT 1 FROM promo_redemptions WHERE UPPER(code) = ? AND mc_uuid = ?')
    .get(code, targetUuid);
  if (already) {
    return res.status(400).json({ error: `${mc.mc_username} has already redeemed ${code}.` });
  }

  db.prepare('INSERT INTO promo_redemptions (code, mc_uuid) VALUES (?, ?)').run(promo.code, targetUuid);
  db.prepare('UPDATE promo_codes SET used_count = used_count + 1 WHERE code = ?').run(promo.code);

  const rewards = [];
  if (promo.coins_reward > 0) {
    db.prepare("UPDATE mc_accounts SET star_coins = star_coins + ?, updated_at = datetime('now') WHERE uuid = ?")
      .run(promo.coins_reward, targetUuid);
    db.prepare('INSERT INTO coin_grants (mc_uuid, amount, reason) VALUES (?, ?, ?)').run(
      targetUuid,
      promo.coins_reward,
      `Promo code ${promo.code}`
    );
    rewards.push(`+${promo.coins_reward.toLocaleString()} 🪙`);
  }
  if (promo.cosmetic_id && COSMETICS_BY_ID[promo.cosmetic_id]) {
    db.prepare('INSERT OR IGNORE INTO mc_cosmetic_unlocks (mc_uuid, cosmetic_id, source) VALUES (?, ?, ?)')
      .run(targetUuid, promo.cosmetic_id, `PROMO:${promo.code}`);
    rewards.push(COSMETICS_BY_ID[promo.cosmetic_id].displayName);
  }
  if (promo.grant_rank) {
    upgradeRankIfHigher(targetUuid, promo.grant_rank);
    rewards.push(`${promo.grant_rank} Rank`);
  }

  return res.json({
    message: `Redeemed ${promo.code} for ${mc.mc_username}: ${rewards.join(' + ')}!`,
    ...buildUserSessionPayload(req.user),
  });
});

// ============================================================================
// 3. STORE, CHECKOUT & WEB COSMETIC UNLOCKS
// ============================================================================

app.get('/api/store/catalog', (_req, res) => {
  const products = db
    .prepare('SELECT * FROM store_products WHERE active = 1 ORDER BY sort_order ASC, id ASC')
    .all()
    .map((p) => ({
      ...p,
      featured: Boolean(p.featured),
      cosmetics: JSON.parse(p.cosmetics_json || '[]'),
    }));

  return res.json({
    products,
    cosmetics: COSMETICS_CATALOG,
    ranksMeta: RANKS_META,
    rarityMeta: RARITY_META,
    stripeConfigured: Boolean(process.env.STRIPE_SECRET_KEY),
  });
});

app.post('/api/store/checkout', async (req, res) => {
  const authUser = getAuthUser(req);
  const sku = String(req.body?.productSku || '').trim();
  const isGift = Boolean(req.body?.isGift);
  const giftUsername = String(req.body?.giftUsername || '').trim();
  const targetMcUuidRaw = String(req.body?.targetMcUuid || '').trim();

  const product = db.prepare('SELECT * FROM store_products WHERE sku = ? AND active = 1').get(sku);
  if (!product) return res.status(404).json({ error: 'Product not found.' });

  let recipient = null;
  if (isGift || !targetMcUuidRaw) {
    if (!giftUsername) {
      return res.status(400).json({ error: 'Select a linked Minecraft account or enter a recipient Minecraft username.' });
    }
    recipient = await resolveMinecraftIdentity(giftUsername);
  } else {
    const norm = normalizeUuid(targetMcUuidRaw);
    const row = db.prepare('SELECT uuid, mc_username FROM mc_accounts WHERE uuid = ?').get(norm);
    if (row) recipient = { uuid: row.uuid, username: row.mc_username };
  }

  if (!recipient) {
    return res.status(400).json({ error: 'Could not resolve target Minecraft account.' });
  }

  ensureMcAccountRow(recipient.uuid, recipient.username);

  // Credit coins, rank & bundle cosmetics atomically
  if (product.coins_amount > 0) {
    db.prepare("UPDATE mc_accounts SET star_coins = star_coins + ?, updated_at = datetime('now') WHERE uuid = ?")
      .run(product.coins_amount, recipient.uuid);
    db.prepare('INSERT INTO coin_grants (mc_uuid, amount, reason) VALUES (?, ?, ?)').run(
      recipient.uuid,
      product.coins_amount,
      `Web Store: ${product.name}`
    );
  }

  if (product.grant_rank) {
    upgradeRankIfHigher(recipient.uuid, product.grant_rank);
  }

  const bundleCosmetics = JSON.parse(product.cosmetics_json || '[]');
  for (const cid of bundleCosmetics) {
    if (COSMETICS_BY_ID[cid]) {
      db.prepare('INSERT OR IGNORE INTO mc_cosmetic_unlocks (mc_uuid, cosmetic_id, source) VALUES (?, ?, ?)')
        .run(recipient.uuid, cid, 'STORE_BUNDLE');
    }
  }

  const orderNumber = `SC-${Date.now().toString(36).toUpperCase()}-${crypto.randomBytes(2).toString('hex').toUpperCase()}`;
  db.prepare(`
    INSERT INTO orders
      (order_number, user_id, target_mc_uuid, target_mc_username, product_sku, product_name, amount_cents, coins_granted, rank_granted, provider, status, is_gift)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'SANDBOX_STORE', 'COMPLETED', ?)
  `).run(
    orderNumber,
    authUser?.id || null,
    recipient.uuid,
    recipient.username,
    product.sku,
    product.name,
    product.price_cents,
    product.coins_amount,
    product.grant_rank || null,
    isGift ? 1 : 0
  );

  const order = db.prepare('SELECT * FROM orders WHERE order_number = ?').get(orderNumber);
  const session = authUser ? buildUserSessionPayload(authUser) : null;

  return res.json({
    ok: true,
    order,
    recipient,
    session,
    message: `Delivered ${product.name} to ${recipient.username}! Open Star Client in-game to auto-sync.`,
  });
});

app.post('/api/store/unlock-cosmetic', requireAuth, (req, res) => {
  const cosmeticId = String(req.body?.cosmeticId || '').trim();
  const mcUuid = normalizeUuid(req.body?.mcUuid);
  const cosmetic = COSMETICS_BY_ID[cosmeticId];

  if (!cosmetic) return res.status(404).json({ error: 'Cosmetic item not found.' });
  if (!mcUuid) return res.status(400).json({ error: 'Select a linked Minecraft account first.' });

  const mc = db.prepare('SELECT * FROM mc_accounts WHERE uuid = ? AND user_id = ?').get(mcUuid, req.user.id);
  if (!mc) return res.status(403).json({ error: 'That Minecraft account is not linked to your profile.' });

  const rankMeta = RANKS_META[mc.rank] || RANKS_META.USER;
  if (cosmetic.requiresPremium && rankMeta.order < RANKS_META.PREMIUM.order) {
    return res.status(403).json({ error: 'Premium Rank is required to unlock Mythic Animated Capes.' });
  }

  const already = db
    .prepare('SELECT 1 FROM mc_cosmetic_unlocks WHERE mc_uuid = ? AND cosmetic_id = ?')
    .get(mcUuid, cosmeticId);
  if (already) {
    return res.status(400).json({ error: `${mc.mc_username} already owns ${cosmetic.displayName}.` });
  }

  const effectivePrice = computeEffectiveCoinPrice(cosmetic, mc.rank);
  if (mc.star_coins < effectivePrice) {
    return res.status(400).json({
      error: `Insufficient Star Coins! Need ${(effectivePrice - mc.star_coins).toLocaleString()} more 🪙.`,
    });
  }

  if (effectivePrice > 0) {
    db.prepare("UPDATE mc_accounts SET star_coins = star_coins - ?, updated_at = datetime('now') WHERE uuid = ?")
      .run(effectivePrice, mcUuid);
    db.prepare('INSERT INTO coin_grants (mc_uuid, amount, reason) VALUES (?, ?, ?)').run(
      mcUuid,
      -effectivePrice,
      `Web Unlock: ${cosmetic.displayName}`
    );
  }

  db.prepare('INSERT OR IGNORE INTO mc_cosmetic_unlocks (mc_uuid, cosmetic_id, source) VALUES (?, ?, ?)')
    .run(mcUuid, cosmeticId, 'WEB_SHOP');

  return res.json({
    ok: true,
    message: `Unlocked ${cosmetic.displayName} for ${mc.mc_username}!`,
    ...buildUserSessionPayload(req.user),
  });
});

// ============================================================================
// 4. PUBLIC CONTENT: NEWS, CHANGELOGS & DOWNLOADS
// ============================================================================

app.get('/api/news', (_req, res) => {
  const posts = db
    .prepare('SELECT * FROM news_posts ORDER BY pinned DESC, published_at DESC, id DESC')
    .all();
  return res.json({ posts });
});

app.get('/api/news/:slug', (req, res) => {
  const post = db.prepare('SELECT * FROM news_posts WHERE slug = ?').get(req.params.slug);
  if (!post) return res.status(404).json({ error: 'Article not found.' });
  return res.json({ post });
});

app.get('/api/changelogs', (_req, res) => {
  const rows = db.prepare('SELECT * FROM changelogs ORDER BY released_at DESC, id DESC').all();
  const changelogs = rows.map((r) => ({
    ...r,
    entries: JSON.parse(r.entries_json || '[]'),
  }));
  return res.json({ changelogs });
});

app.get('/api/releases', (_req, res) => {
  syncJarRelease();
  const releases = db.prepare('SELECT * FROM releases ORDER BY is_latest DESC, id DESC').all();
  return res.json({ releases });
});

app.get('/downloads/:versionOrLatest', (req, res) => {
  syncJarRelease();
  const param = req.params.versionOrLatest;
  const release =
    param === 'latest'
      ? db.prepare('SELECT * FROM releases WHERE is_latest = 1 ORDER BY id DESC LIMIT 1').get()
      : db.prepare('SELECT * FROM releases WHERE version = ? OR id = ?').get(param, Number(param) || -1);

  if (!release || !release.file_path || !fs.existsSync(release.file_path)) {
    return res.status(404).json({ error: 'Release JAR file not found on server.' });
  }

  db.prepare('UPDATE releases SET download_count = download_count + 1 WHERE id = ?').run(release.id);
  res.download(release.file_path, release.file_name);
});

// ============================================================================
// 5. MINECRAFT CLIENT LIVE SYNC & GLOBAL RANKS API
// ============================================================================

app.get('/api/ranks', (_req, res) => {
  const rows = db.prepare("SELECT uuid, mc_username, rank FROM mc_accounts WHERE rank != 'USER'").all();
  const ranks = {};
  const players = {};
  for (const r of rows) {
    if (!ranks[r.rank]) ranks[r.rank] = [];
    ranks[r.rank].push(r.mc_username);
    players[r.uuid] = r.rank;
    players[r.mc_username] = r.rank;
  }
  return res.json({ ranks, players });
});

app.post('/api/client/link-code', (req, res) => {
  const uuid = normalizeUuid(req.body?.uuid);
  const username = String(req.body?.username || 'Player').trim();
  if (!uuid) return res.status(400).json({ error: 'Valid Minecraft UUID required.' });

  ensureMcAccountRow(uuid, username);
  db.prepare('DELETE FROM link_codes WHERE mc_uuid = ? OR expires_at < ?').run(uuid, Date.now());

  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let suffix = '';
  for (let i = 0; i < 6; i++) {
    suffix += chars[crypto.randomInt(0, chars.length)];
  }
  const code = `STAR-${suffix}`;
  const expiresAt = Date.now() + 10 * 60 * 1000;

  db.prepare('INSERT INTO link_codes (code, mc_uuid, mc_username, expires_at) VALUES (?, ?, ?, ?)')
    .run(code, uuid, username, expiresAt);

  return res.json({
    code,
    expiresInSeconds: 600,
    accountUrl: `${PUBLIC_WEB_URL}/account`,
    storeUrl: `${PUBLIC_WEB_URL}/store`,
  });
});

app.post('/api/client/sync', (req, res) => {
  const uuid = normalizeUuid(req.body?.uuid);
  const username = String(req.body?.username || 'Player').trim();
  const localBalance = Number.isFinite(Number(req.body?.localBalance)) ? Math.max(0, Math.floor(Number(req.body.localBalance))) : null;
  const localUnlocked = Array.isArray(req.body?.unlockedCosmetics) ? req.body.unlockedCosmetics : [];

  if (!uuid) return res.status(400).json({ error: 'Valid Minecraft UUID required.' });

  const mc = ensureMcAccountRow(uuid, username);

  // 1. Merge any cosmetics unlocked in-game into the web database
  const insUnlock = db.prepare(
    'INSERT OR IGNORE INTO mc_cosmetic_unlocks (mc_uuid, cosmetic_id, source) VALUES (?, ?, ?)'
  );
  for (const cid of localUnlocked) {
    if (typeof cid === 'string' && COSMETICS_BY_ID[cid]) {
      insUnlock.run(uuid, cid, 'INGAME');
    }
  }

  // 2. Claim any pending web coin deltas (purchases, promos, admin grants, or web shop spends)
  const unclaimed = db
    .prepare('SELECT id, amount FROM coin_grants WHERE mc_uuid = ? AND claimed_by_client = 0')
    .all(uuid);

  let pendingCoinDelta = 0;
  if (unclaimed.length > 0) {
    const markClaimed = db.prepare('UPDATE coin_grants SET claimed_by_client = 1 WHERE id = ?');
    for (const g of unclaimed) {
      pendingCoinDelta += g.amount;
      markClaimed.run(g.id);
    }
  }

  // 3. Reconcile authoritative balance so Website displays live in-game Daily Streak + Store coins
  let finalBalance = mc.star_coins;
  if (localBalance !== null) {
    finalBalance = Math.max(0, localBalance + pendingCoinDelta);
    db.prepare("UPDATE mc_accounts SET star_coins = ?, mc_username = ?, updated_at = datetime('now') WHERE uuid = ?")
      .run(finalBalance, username, uuid);
  }

  const unlockedCosmetics = getUnlockedIdsForMc(uuid);
  const updatedMc = db.prepare('SELECT rank, user_id FROM mc_accounts WHERE uuid = ?').get(uuid);

  return res.json({
    uuid,
    username,
    rank: updatedMc?.rank || 'USER',
    linkedToWeb: Boolean(updatedMc?.user_id),
    pendingCoinDelta,
    authoritativeBalance: finalBalance,
    unlockedCosmetics,
    storeUrl: `${PUBLIC_WEB_URL}/store`,
  });
});

// ============================================================================
// 6. OWNER / STAFF ADMIN ENDPOINTS
// ============================================================================

app.get('/api/admin/overview', requireAdmin, (_req, res) => {
  const totalUsers = db.prepare('SELECT COUNT(*) AS c FROM users').get().c;
  const totalMc = db.prepare('SELECT COUNT(*) AS c FROM mc_accounts').get().c;
  const orderStats = db
    .prepare('SELECT COUNT(*) AS count, COALESCE(SUM(amount_cents), 0) AS revenueCents FROM orders')
    .get();
  const dlStats = db
    .prepare('SELECT COALESCE(SUM(download_count), 0) AS downloads FROM releases')
    .get();

  const recentOrders = db.prepare('SELECT * FROM orders ORDER BY id DESC LIMIT 20').all();
  const players = db
    .prepare(`
      SELECT m.*, u.username AS web_username
      FROM mc_accounts m
      LEFT JOIN users u ON u.id = m.user_id
      ORDER BY m.updated_at DESC LIMIT 50
    `)
    .all();
  const promoCodes = db.prepare('SELECT * FROM promo_codes ORDER BY created_at DESC').all();

  return res.json({
    metrics: {
      totalUsers,
      totalMc,
      totalOrders: orderStats.count,
      revenueCents: orderStats.revenueCents,
      totalDownloads: dlStats.downloads,
    },
    recentOrders,
    players,
    promoCodes,
  });
});

app.post('/api/admin/news', requireAdmin, (req, res) => {
  const title = String(req.body?.title || '').trim();
  const summary = String(req.body?.summary || '').trim();
  const contentMd = String(req.body?.contentMd || '').trim();
  const category = String(req.body?.category || 'Update').trim();
  const pinned = req.body?.pinned ? 1 : 0;

  if (!title || !summary || !contentMd) {
    return res.status(400).json({ error: 'Title, summary, and content are required.' });
  }

  const baseSlug = title
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '')
    .slice(0, 64);
  const slug = `${baseSlug}-${Date.now().toString(36).slice(-4)}`;

  db.prepare(`
    INSERT INTO news_posts (slug, title, summary, content_md, category, author_name, author_rank, pinned)
    VALUES (?, ?, ?, ?, ?, ?, 'OWNER', ?)
  `).run(slug, title, summary, contentMd, category, req.user.username, pinned);

  return res.json({ ok: true, slug });
});

app.delete('/api/admin/news/:id', requireAdmin, (req, res) => {
  db.prepare('DELETE FROM news_posts WHERE id = ?').run(Number(req.params.id));
  return res.json({ ok: true });
});

app.post('/api/admin/changelogs', requireAdmin, (req, res) => {
  const version = String(req.body?.version || '').trim();
  const title = String(req.body?.title || '').trim();
  const mcVersion = String(req.body?.mcVersion || '26.2').trim();
  const summary = String(req.body?.summary || '').trim();
  const entries = Array.isArray(req.body?.entries) ? req.body.entries : [];

  if (!version || !title || !summary) {
    return res.status(400).json({ error: 'Version, title, and summary are required.' });
  }

  db.prepare(`
    INSERT INTO changelogs (version, title, mc_version, summary, entries_json, released_at)
    VALUES (?, ?, ?, ?, ?, date('now'))
    ON CONFLICT(version) DO UPDATE SET
      title = excluded.title,
      mc_version = excluded.mc_version,
      summary = excluded.summary,
      entries_json = excluded.entries_json
  `).run(version, title, mcVersion, summary, JSON.stringify(entries));

  return res.json({ ok: true });
});

app.post('/api/admin/player-grant', requireAdmin, async (req, res) => {
  const target = String(req.body?.usernameOrUuid || '').trim();
  const addCoins = Number(req.body?.addCoins || 0);
  const setRank = String(req.body?.setRank || '').trim();
  const cosmeticId = String(req.body?.cosmeticId || '').trim();

  if (!target) return res.status(400).json({ error: 'Enter a Minecraft username or UUID.' });
  const resolved = await resolveMinecraftIdentity(target);
  if (!resolved) return res.status(400).json({ error: 'Could not resolve player.' });

  ensureMcAccountRow(resolved.uuid, resolved.username);

  if (Number.isFinite(addCoins) && addCoins !== 0) {
    db.prepare("UPDATE mc_accounts SET star_coins = MAX(0, star_coins + ?), updated_at = datetime('now') WHERE uuid = ?")
      .run(Math.trunc(addCoins), resolved.uuid);
    db.prepare('INSERT INTO coin_grants (mc_uuid, amount, reason) VALUES (?, ?, ?)').run(
      resolved.uuid,
      Math.trunc(addCoins),
      `Admin grant by ${req.user.username}`
    );
  }

  if (setRank && RANKS_META[setRank]) {
    db.prepare("UPDATE mc_accounts SET rank = ?, updated_at = datetime('now') WHERE uuid = ?")
      .run(setRank, resolved.uuid);
  }

  if (cosmeticId && COSMETICS_BY_ID[cosmeticId]) {
    db.prepare('INSERT OR IGNORE INTO mc_cosmetic_unlocks (mc_uuid, cosmetic_id, source) VALUES (?, ?, ?)')
      .run(resolved.uuid, cosmeticId, 'ADMIN_GRANT');
  }

  return res.json({ ok: true, message: `Updated ${resolved.username} (${resolved.uuid}).` });
});

app.post('/api/admin/promo-codes', requireAdmin, (req, res) => {
  const code = String(req.body?.code || '').trim().toUpperCase();
  const coinsReward = Math.max(0, Math.trunc(Number(req.body?.coinsReward || 0)));
  const cosmeticId = String(req.body?.cosmeticId || '').trim() || null;
  const grantRank = String(req.body?.grantRank || '').trim() || null;
  const maxUses = Math.max(1, Math.trunc(Number(req.body?.maxUses || 100)));

  if (!/^[A-Z0-9_-]{3,24}$/.test(code)) {
    return res.status(400).json({ error: 'Promo code must be 3–24 uppercase letters/numbers.' });
  }

  db.prepare(`
    INSERT INTO promo_codes (code, coins_reward, cosmetic_id, grant_rank, max_uses, active)
    VALUES (?, ?, ?, ?, ?, 1)
    ON CONFLICT(code) DO UPDATE SET
      coins_reward = excluded.coins_reward,
      cosmetic_id = excluded.cosmetic_id,
      grant_rank = excluded.grant_rank,
      max_uses = excluded.max_uses,
      active = 1
  `).run(code, coinsReward, cosmeticId, grantRank, maxUses);

  return res.json({ ok: true });
});

app.delete('/api/admin/promo-codes/:code', requireAdmin, (req, res) => {
  db.prepare('DELETE FROM promo_codes WHERE UPPER(code) = UPPER(?)').run(req.params.code);
  return res.json({ ok: true });
});

// ============================================================================
// 7. STATIC ASSETS & SPA FALLBACK
// ============================================================================

const publicDir = path.resolve(__dirname, '..', 'public');
const distDir = path.resolve(__dirname, '..', 'dist');

app.use(express.static(publicDir));
if (fs.existsSync(distDir)) {
  app.use(express.static(distDir));
  app.get('/{*splat}', (req, res, next) => {
    if (req.path.startsWith('/api/') || req.path.startsWith('/downloads/')) return next();
    res.sendFile(path.join(distDir, 'index.html'));
  });
}

const server = http.createServer(app);
const socialHub = attachSocialHub(server);

app.get('/api/social/status', (_req, res) => {
  res.json({ ok: true, ...socialHub.getStats() });
});

server.listen(PORT, () => {
  console.log(`⭐ Star Client Website, Sync API & Live Social Hub running on http://localhost:${PORT} (ws://localhost:${PORT}/ws/social)`);
});
