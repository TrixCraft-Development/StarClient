import { DatabaseSync } from 'node:sqlite';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DATA_DIR = path.join(__dirname, 'data');
if (!fs.existsSync(DATA_DIR)) {
  fs.mkdirSync(DATA_DIR, { recursive: true });
}

const DB_PATH = process.env.STARCLIENT_DB_PATH || path.join(DATA_DIR, 'starclient.db');
export const db = new DatabaseSync(DB_PATH);

db.exec('PRAGMA journal_mode = WAL;');
db.exec('PRAGMA foreign_keys = ON;');

export function hashPassword(password, salt = crypto.randomBytes(16).toString('hex')) {
  const derived = crypto.scryptSync(password, salt, 64).toString('hex');
  return `${salt}:${derived}`;
}

export function verifyPassword(password, storedHash) {
  if (!storedHash || !storedHash.includes(':')) return false;
  const [salt, keyHex] = storedHash.split(':');
  const derived = crypto.scryptSync(password, salt, 64);
  const storedBuf = Buffer.from(keyHex, 'hex');
  if (derived.length !== storedBuf.length) return false;
  return crypto.timingSafeEqual(derived, storedBuf);
}

export function normalizeUuid(raw) {
  if (!raw) return '';
  const hex = String(raw).trim().toLowerCase().replace(/-/g, '');
  if (!/^[0-9a-f]{32}$/.test(hex)) return '';
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

export function createOfflineUuid(username) {
  const md5 = crypto.createHash('md5').update(`OfflinePlayer:${username}`, 'utf8').digest();
  md5[6] = (md5[6] & 0x0f) | 0x30;
  md5[8] = (md5[8] & 0x3f) | 0x80;
  const hex = md5.toString('hex');
  return normalizeUuid(hex);
}

export function initDatabase() {
  db.exec(`
    CREATE TABLE IF NOT EXISTS users (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      email TEXT NOT NULL UNIQUE COLLATE NOCASE,
      username TEXT NOT NULL UNIQUE COLLATE NOCASE,
      password_hash TEXT NOT NULL,
      is_admin INTEGER NOT NULL DEFAULT 0,
      created_at TEXT NOT NULL DEFAULT (datetime('now'))
    );

    CREATE TABLE IF NOT EXISTS mc_accounts (
      uuid TEXT PRIMARY KEY,
      mc_username TEXT NOT NULL,
      user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
      rank TEXT NOT NULL DEFAULT 'USER',
      star_coins INTEGER NOT NULL DEFAULT 0,
      verified_via TEXT NOT NULL DEFAULT 'UNVERIFIED',
      updated_at TEXT NOT NULL DEFAULT (datetime('now'))
    );

    CREATE TABLE IF NOT EXISTS mc_cosmetic_unlocks (
      mc_uuid TEXT NOT NULL,
      cosmetic_id TEXT NOT NULL,
      source TEXT NOT NULL DEFAULT 'STORE',
      unlocked_at TEXT NOT NULL DEFAULT (datetime('now')),
      PRIMARY KEY (mc_uuid, cosmetic_id)
    );

    CREATE TABLE IF NOT EXISTS coin_grants (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      mc_uuid TEXT NOT NULL,
      amount INTEGER NOT NULL,
      reason TEXT NOT NULL,
      claimed_by_client INTEGER NOT NULL DEFAULT 0,
      created_at TEXT NOT NULL DEFAULT (datetime('now'))
    );

    CREATE TABLE IF NOT EXISTS link_codes (
      code TEXT PRIMARY KEY,
      mc_uuid TEXT NOT NULL,
      mc_username TEXT NOT NULL,
      expires_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS store_products (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      sku TEXT NOT NULL UNIQUE,
      category TEXT NOT NULL,
      name TEXT NOT NULL,
      subtitle TEXT NOT NULL DEFAULT '',
      description TEXT NOT NULL DEFAULT '',
      price_cents INTEGER NOT NULL,
      coins_amount INTEGER NOT NULL DEFAULT 0,
      grant_rank TEXT,
      cosmetics_json TEXT NOT NULL DEFAULT '[]',
      badge TEXT,
      featured INTEGER NOT NULL DEFAULT 0,
      active INTEGER NOT NULL DEFAULT 1,
      sort_order INTEGER NOT NULL DEFAULT 0
    );

    CREATE TABLE IF NOT EXISTS orders (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      order_number TEXT NOT NULL UNIQUE,
      user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
      target_mc_uuid TEXT NOT NULL,
      target_mc_username TEXT NOT NULL,
      product_sku TEXT NOT NULL,
      product_name TEXT NOT NULL,
      amount_cents INTEGER NOT NULL,
      coins_granted INTEGER NOT NULL DEFAULT 0,
      rank_granted TEXT,
      provider TEXT NOT NULL DEFAULT 'DEMO',
      status TEXT NOT NULL DEFAULT 'COMPLETED',
      is_gift INTEGER NOT NULL DEFAULT 0,
      created_at TEXT NOT NULL DEFAULT (datetime('now'))
    );

    CREATE TABLE IF NOT EXISTS promo_codes (
      code TEXT PRIMARY KEY COLLATE NOCASE,
      coins_reward INTEGER NOT NULL DEFAULT 0,
      cosmetic_id TEXT,
      grant_rank TEXT,
      max_uses INTEGER NOT NULL DEFAULT 100,
      used_count INTEGER NOT NULL DEFAULT 0,
      active INTEGER NOT NULL DEFAULT 1,
      created_at TEXT NOT NULL DEFAULT (datetime('now'))
    );

    CREATE TABLE IF NOT EXISTS promo_redemptions (
      code TEXT NOT NULL COLLATE NOCASE,
      mc_uuid TEXT NOT NULL,
      redeemed_at TEXT NOT NULL DEFAULT (datetime('now')),
      PRIMARY KEY (code, mc_uuid)
    );

    CREATE TABLE IF NOT EXISTS news_posts (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      slug TEXT NOT NULL UNIQUE,
      title TEXT NOT NULL,
      summary TEXT NOT NULL,
      content_md TEXT NOT NULL,
      category TEXT NOT NULL DEFAULT 'Update',
      author_name TEXT NOT NULL DEFAULT 'Nitrox_XD',
      author_rank TEXT NOT NULL DEFAULT 'OWNER',
      pinned INTEGER NOT NULL DEFAULT 0,
      published_at TEXT NOT NULL DEFAULT (datetime('now'))
    );

    CREATE TABLE IF NOT EXISTS changelogs (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      version TEXT NOT NULL UNIQUE,
      title TEXT NOT NULL,
      mc_version TEXT NOT NULL DEFAULT '26.2',
      summary TEXT NOT NULL,
      entries_json TEXT NOT NULL DEFAULT '[]',
      released_at TEXT NOT NULL DEFAULT (datetime('now'))
    );

    CREATE TABLE IF NOT EXISTS releases (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      version TEXT NOT NULL UNIQUE,
      mc_version TEXT NOT NULL DEFAULT '26.2',
      loader TEXT NOT NULL DEFAULT 'Fabric 0.19.5+',
      java_version TEXT NOT NULL DEFAULT 'Java 25',
      file_name TEXT NOT NULL,
      file_path TEXT NOT NULL,
      file_size INTEGER NOT NULL DEFAULT 0,
      sha256 TEXT NOT NULL DEFAULT '',
      is_latest INTEGER NOT NULL DEFAULT 0,
      download_count INTEGER NOT NULL DEFAULT 0,
      notes TEXT NOT NULL DEFAULT '',
      created_at TEXT NOT NULL DEFAULT (datetime('now'))
    );
  `);

  seedInitialData();
}

function seedInitialData() {
  // 1. Seed Default Owner Admin Web User (Nitrox_XD)
  const existingAdmin = db.prepare('SELECT id FROM users WHERE username = ?').get('Nitrox_XD');
  let adminId = existingAdmin?.id;
  if (!adminId) {
    const res = db
      .prepare('INSERT INTO users (email, username, password_hash, is_admin) VALUES (?, ?, ?, 1)')
      .run('admin@starclient.gg', 'Nitrox_XD', hashPassword('starclient-admin'));
    adminId = Number(res.lastInsertRowid);
  }

  // 2. Seed Staff & Partner Ranks matching assets/starclient/ranks.json
  const seededRanks = [
    { name: 'Nitrox_XD', rank: 'OWNER', userId: adminId, coins: 10000 },
    { name: 'GommeHDnetGD', rank: 'DEVELOPER', userId: null, coins: 5000 },
    { name: 'MonoAG', rank: 'QA', userId: null, coins: 2500 },
    { name: 'NewsWeekly', rank: 'PARTNER', userId: null, coins: 2500 },
    { name: 'XArtilleryX', rank: 'PARTNER', userId: null, coins: 2500 },
  ];
  const upsertMc = db.prepare(`
    INSERT INTO mc_accounts (uuid, mc_username, user_id, rank, star_coins, verified_via)
    VALUES (?, ?, ?, ?, ?, 'STAFF_SEED')
    ON CONFLICT(uuid) DO NOTHING
  `);
  const insertStarter = db.prepare(`
    INSERT OR IGNORE INTO mc_cosmetic_unlocks (mc_uuid, cosmetic_id, source)
    VALUES (?, 'starclient_official', 'STARTER')
  `);
  for (const r of seededRanks) {
    const uuid = createOfflineUuid(r.name);
    upsertMc.run(uuid, r.name, r.userId, r.rank, r.coins);
    insertStarter.run(uuid);
  }

  // 3. Seed Store Products
  const prodCount = db.prepare('SELECT COUNT(*) AS cnt FROM store_products').get().cnt;
  if (prodCount === 0) {
    const insProd = db.prepare(`
      INSERT INTO store_products
        (sku, category, name, subtitle, description, price_cents, coins_amount, grant_rank, cosmetics_json, badge, featured, sort_order)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    `);

    insProd.run('coins_500', 'COINS', '500 Star Coins', 'Starter Pouch', 'Unlock Common & Rare capes or particle trails for your Minecraft account.', 499, 500, null, '[]', null, 0, 1);
    insProd.run('coins_1200', 'COINS', '1,200 Star Coins', 'Adventurer Pack (+20% Bonus)', '1,000 base coins + 200 bonus Star Coins. Great for Epic capes & headwear.', 999, 1200, null, '[]', '+20% BONUS', 0, 2);
    insProd.run('coins_2800', 'COINS', '2,800 Star Coins', 'Star Vault (+40% Bonus)', '2,000 base coins + 800 bonus Star Coins. Unlock Legendary 3D Wings & rare Minecon capes!', 1999, 2800, null, '[]', 'MOST POPULAR', 1, 3);
    insProd.run('coins_6500', 'COINS', '6,500 Star Coins', 'Celestial Treasury (+62% Bonus)', '4,000 base coins + 2,500 bonus Star Coins. Ultimate collector bundle for your entire wardrobe.', 3999, 6500, null, '[]', 'BEST VALUE', 1, 4);

    insProd.run('rank_premium_monthly', 'RANK', 'Premium / Plus (30 Days)', 'Monthly Supporter Pass', 'Unlocks Mythic Animated Capes, 16-Segment Wavey Cape Physics, 25% Star Coin Shop Discount, colored ⭐ Nametag & Tab badge, plus +250 bonus Star Coins!', 499, 250, 'PREMIUM', '[]', '+250 🪙 INCLUDED', 0, 10);
    insProd.run('rank_premium_lifetime', 'RANK', 'Premium / Plus (Lifetime)', 'Permanent Supporter Upgrade', 'Own Star Client Premium forever! Permanent access to Mythic Animated Capes, Wavey Cape Physics, 25% Store Discount, ⭐ Pink Supporter Badge, plus +1,000 bonus Star Coins!', 1499, 1000, 'PREMIUM', '[]', 'LIFETIME • +1,000 🪙', 1, 11);

    insProd.run(
      'bundle_celestial_origins',
      'BUNDLE',
      'Celestial Origins Bundle',
      '4 Signature Cosmetics + 500 Star Coins',
      'Instantly unlocks Galaxy Nebula Cape, Cyber Neon Cape, Archangel Light 3D Wings, Golden Halo Headwear, and 500 bonus Star Coins!',
      1299,
      500,
      null,
      JSON.stringify(['galaxy_nebula', 'cyber_neon', 'angel_light', 'angel_halo']),
      'SAVE 45%',
      1,
      20
    );
  }

  // 4. Seed Starter Promo Codes
  const promoCount = db.prepare('SELECT COUNT(*) AS cnt FROM promo_codes').get().cnt;
  if (promoCount === 0) {
    const insPromo = db.prepare(`
      INSERT INTO promo_codes (code, coins_reward, cosmetic_id, grant_rank, max_uses)
      VALUES (?, ?, ?, ?, ?)
    `);
    insPromo.run('STARLAUNCH', 500, null, null, 10000);
    insPromo.run('WELCOME2026', 250, 'galaxy_nebula', null, 10000);
  }

  // 5. Seed News Articles
  const newsCount = db.prepare('SELECT COUNT(*) AS cnt FROM news_posts').get().cnt;
  if (newsCount === 0) {
    const insNews = db.prepare(`
      INSERT INTO news_posts (slug, title, summary, content_md, category, author_name, author_rank, pinned, published_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
    `);

    insNews.run(
      'star-coins-cosmetic-store-launch',
      'Introducing Star Coins, Cosmetic Rarities & the Official Web Store',
      'Unlock 105+ capes, 3D wings, headwear, and particle trails per Minecraft account with Daily Login Streaks and our new Web Store.',
      `We are thrilled to unveil the **Star Client Cosmetic Progression & Store Update**!\n\n### 🪙 Earn & Unlock Cosmetics Per Account\nEvery Minecraft account now starts with the signature **Celestial Star** cape for free and its own persistent **Star Coins (🪙)** wallet. Log in each day to build your **Daily Streak** — scaling from **+100 🪙 on Day 1** all the way up to **+350 🪙 per day** at Day 7+!\n\n### 👁 Live 3D Try-On in Cosmetics Studio\nClick any locked Cape, 3D Wings, or Headwear inside the in-game Cosmetics Studio to preview it live on your rotating 3D skin before spending a single coin.\n\n### 🌐 Instant Website ↔ Game Sync\nLink your Minecraft account in **Account** using an in-game 6-character code. Any Star Coin pack, Premium Rank upgrade, or Cosmetic Bundle purchased on this website automatically syncs straight into your client!`,
      'Store',
      'Nitrox_XD',
      'OWNER',
      1,
      '2026-12-02 14:00:00'
    );

    insNews.run(
      'performance-engine-v2-occlusion-and-leaf-culling',
      'Performance Engine 2.0: Behind-Walls Occlusion, Leaf Culling & Zero-GC',
      'Massive FPS gains in survival bases, forests, and lobbies with 3D DDA voxel occlusion culling, hollow inner leaves, and adaptive frame protection.',
      `Star Client **v0.15** brings our biggest framerate leap yet!\n\n- **Behind-Walls 3D Occlusion Culling**: Entities and block entities completely hidden behind solid walls are skipped using a zero-allocation Amanatides-Woo voxel ray-marcher.\n- **Smart Leaf Culling**: Keeps outer tree leaves Fancy-transparent while stripping hidden inner faces — cutting forest triangle counts by up to **4×**.\n- **Visual Item/XP Clustering & Hard Particle Cap**: Spilled chests and TNT blasts will never tank your FPS again.\n- **Zero-GC Client Hot Paths**: Eliminated per-frame string and map allocations across all 129 modules for rock-steady 1% lows.`,
      'Update',
      'GommeHDnetGD',
      'DEVELOPER',
      0,
      '2026-11-30 18:30:00'
    );

    insNews.run(
      'technical-survival-suite-mount-mobcap-loom',
      'New Technical & Survival Tools: Mount Inspector, Mob Cap Spheres & Loom Studio',
      'Breed perfect horses, visualize 24m/32m/128m mob despawn spheres around your AFK spot, and design multi-layer banners with 1-click Loom selection.',
      `Our Survival & Technical suite keeps growing with three community-requested modules:\n\n1. **Mount & Pet Stat Inspector**: View exact Speed (b/s), simulated Jump Height (blocks), Health, Llama Strength, and a **0–100% S+ Tier badge** on the HUD, inside Horse/Camel/Llama inventories, and floating above the **★ BEST** mount in a herd.\n2. **Mob Cap & Despawn Spheres**: Live Hostile/Passive/Water/Ambient mob cap bars paired with 3D **24m No-Spawn**, **32m Random Despawn**, and **128m Instant Despawn** spheres that you can pin at your AFK platform with \`'\`.\n3. **Loom Banner Designer & Storage Finder**: Craft complex banners step-by-step and locate items across every chest and nested Shulker Box in your base.`,
      'Release',
      'Nitrox_XD',
      'OWNER',
      0,
      '2026-11-29 16:00:00'
    );
  }

  db.prepare(`
    INSERT INTO news_posts (slug, title, summary, content_md, category, author_name, author_rank, pinned, published_at)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(slug) DO UPDATE SET
      title = excluded.title,
      summary = excluded.summary,
      content_md = excluded.content_md
  `).run(
    'performance-engine-v3-resolution-scale',
    'Performance Engine 3.5, Dynamic 3D Resolution Scale & Live Client Profiler',
    'Stacks on top of Sodium, Distant Horizons, Lithium & EntityCulling with Smart HUD Caching, Lobby Player LOD, Adaptive DH tuning, Resolution Scale, and GC Diagnostics.',
    `Star Client **v0.18** delivers **Performance Engine 3.5** and **Dynamic 3D Resolution Scaling**!\n\n### ⚡ Performance Engine 3.5\n- **Stacks on Top of Your Modpack**: Adds toggleable **Smart HUD Caching** (\`~10 Hz\` string/width caching), **Player Cosmetic Layer LOD** & optional **Hide Distant Player Armor** for crowded hubs, and **Adaptive Distant Horizons** (\`DhApi\` dynamic LOD radius + load-aware background gen pause, cleanly restored on exit).\n- **Zero-GC Internal Overhaul**: Eliminated hot-path allocations across \`RankManager\`, \`ModuleManager\`, \`HudOverlay\`, and \`GuiRenderUtils\` alongside a shared \`0.6 ms\` \`ScannerBudget\`.\n- **Invisible Hooks & Presets**: Smart Animated Textures, Expanded Face Culling, Particle Frustum/Fog/Occlusion culling, Client-Side Tick & Sound throttling, plus **Vanilla+**, **Balanced**, **Esports**, **Potato**, and **Custom** presets.\n\n### 🖥 Dynamic 3D Resolution Scaling\nEnable **Resolution Scale** in \`Render\` to scale the 3D world (\`50%–100%\` in 5% steps, **Auto Dynamic** or **Fixed Scale**) on top of **Sodium** and **Distant Horizons** while keeping your HUD, chat, and ClickGUI at **100% native sharpness**.\n\n### 📊 Live Client Profiler & Stack Advisor\nOpen **Lag Inspector (\`;\`) → ⚡ Profiler** to monitor average frame time, **1% Low FPS**, allocation rate (MB/s), subsystem timings, **60s GC Pause & Stutter diagnostics**, companion mod pills, and **1-click Copy Java 25 ZGC Flags**.`,
    'Update',
    'GommeHDnetGD',
    'DEVELOPER',
    1,
    '2026-12-05 13:30:00'
  );

  // 6. Seed Changelogs
  const clCount = db.prepare('SELECT COUNT(*) AS cnt FROM changelogs').get().cnt;
  if (clCount === 0) {
    const insCl = db.prepare(`
      INSERT INTO changelogs (version, title, mc_version, summary, entries_json, released_at)
      VALUES (?, ?, ?, ?, ?, ?)
    `);

    insCl.run(
      'v0.15',
      'Star Coins Economy, Performance 2.0 & Technical Inspectors',
      '26.2',
      'Introduces per-account Star Coins & cosmetic rarities, Behind-Walls Occlusion & Smart Leaf Culling, Mount Inspector, Mob Cap & Despawn Spheres, and Website Sync.',
      JSON.stringify([
        { tag: 'NEW', text: 'Star Coins (🪙) Per-Account Economy with Daily Login & 7-Day Streak rewards (+100 to +350 🪙/day) and live 3D try-on previews for locked cosmetics.' },
        { tag: 'NEW', text: 'Website & Store Sync Bridge — link your Minecraft account via a 6-character code and receive web-purchased Star Coins, Cosmetics, and Ranks automatically in-game.' },
        { tag: 'PERF', text: 'Behind-Walls 3D DDA Occlusion Culling for entities and block entities with zero heap allocations.' },
        { tag: 'PERF', text: 'Smart Leaf Culling, Entity Shadow/Equipment/Animation LOD, Fog-Aware Auto-Culling, Hidden Back-Face Culling, Dropped Item/XP Clustering, Hard Particle Cap, and Adaptive/AFK FPS Protection.' },
        { tag: 'NEW', text: 'Mob Cap & Spheres (WORLD — Hotkey \') — live Hostile/Passive/Water/Ambient mob cap HUD and pinnable 24m / 32m / 128m 3D despawn spheres.' },
        { tag: 'NEW', text: 'Mount Inspector (WORLD) — exact Speed (b/s), Jump Height (blocks), Health, Chest Slots, ★ BEST Herd 3D badge, and Mount Inventory side panel.' },
        { tag: 'IMPROVED', text: 'Stats Screen Playtime cards now display total hours (XX hours) alongside days/hours/minutes with auto-fitted typography.' },
      ]),
      '2026-12-02'
    );

    insCl.run(
      'v0.14',
      'World Map, Base Utilities & Workstation Helpers',
      '26.2',
      'Full-screen interactive World Map, Storage Finder, Death History, Loom Designer, Gear Comparison, and Elytra Cape support.',
      JSON.stringify([
        { tag: 'NEW', text: 'World Map (M) — interactive zoomable surface terrain explorer with chunk persistence and Waypoint integration.' },
        { tag: 'NEW', text: 'Storage Finder (X) — indexes opened Chests, Barrels, and nested Shulker Boxes with instant search and 3D highlights.' },
        { tag: 'NEW', text: 'Death History (]), Sign Templates ([), Lag Inspector (;), and Loom Banner Designer.' },
        { tag: 'NEW', text: 'Gear Comparison tooltips, Brewing Guide, Furnace Helper, Beacon Helper, Enchant & Grindstone Helper, and Redstone Inspector.' },
        { tag: 'FIXED', text: 'Cosmetic Capes now properly hide when wearing an Elytra and apply custom cape textures onto Elytra wings.' },
      ]),
      '2026-11-28'
    );

    insCl.run(
      'v0.13',
      'Glassmorphic Studio, 105+ Cosmetics, Profiles & Yearly Rewind',
      '26.2',
      'Core Star Client foundation for Minecraft 26.2 & Java 25 with 120+ modules, HUD Editor, Saved Profiles, Friends, Screenshot Gallery, and Quick Server Switcher.',
      JSON.stringify([
        { tag: 'NEW', text: 'Glassmorphic ClickGUI (Right Shift) & Magnetic HUD Editor with per-widget scroll scaling (0.50x – 2.00x).' },
        { tag: 'NEW', text: '3D Cosmetics Studio with 82+ Official Capes, Star Client Originals, 16-segment Wavey Cape Physics, 3D Wings, Headwear, and Trails.' },
        { tag: 'NEW', text: 'Saved Profiles with STAR-PROFILE clipboard share codes and automatic per-world / per-server switching.' },
        { tag: 'NEW', text: 'In-Game Screenshot Gallery, Quick Server Switcher, Account Switcher, Client Friends, and Yearly Rewind story.' },
      ]),
      '2026-11-15'
    );
  }

  db.prepare(`
    INSERT INTO changelogs (version, title, mc_version, summary, entries_json, released_at)
    VALUES (?, ?, ?, ?, ?, ?)
    ON CONFLICT(version) DO UPDATE SET
      title = excluded.title,
      summary = excluded.summary,
      entries_json = excluded.entries_json
  `).run(
    'v0.18',
    'Performance Engine 3.5, Resolution Scale & Client Profiler',
    '26.2',
    'Introduces Dynamic 3D Resolution Scaling, Performance Engine 3.5 (Smart HUD Caching, Lobby Player LOD, Adaptive Distant Horizons, GC & Stutter Diagnostics), one-click presets, and the live Client Profiler.',
    JSON.stringify([
      { tag: 'NEW', text: 'Resolution Scale (RENDER) — cross-backend Blaze3D FSR 1.0 (EASU+RCAS) & CAS Sharp on OpenGL/Vulkan plus backend-locked Vulkan DLSS Super Resolution & Experimental Frame Gen (RTX 40/50) with Iris auto-pause.' },
      { tag: 'PERF', text: 'Performance Engine 3.5 — individually toggleable Smart HUD Caching (~10 Hz text/width cache), Player Cosmetic Layer LOD + Hide Distant Player Armor, and Adaptive Distant Horizons (DhApi radius stepping & load-aware gen pause).' },
      { tag: 'PERF', text: 'Zero-GC hot paths, 9-slice procedural GPU drop shadow, shared 0.6ms ScannerBudget, Smart Animated Textures, Particle Frustum/Fog/Occlusion culling, Entity/BlockEntity tick throttling, Sound culling, and Expanded Face Culling.' },
      { tag: 'NEW', text: 'One-click Performance Presets (Vanilla+, Balanced, Esports, Potato, Custom) plus opt-in Dynamic Render Distance (Min/Max sliders), Fast Clouds, Simplified Distant Mobs, Reduce Biome Blend, Hide Sheltered Weather, and Disable Distant Glint.' },
      { tag: 'NEW', text: 'Client Profiler & Stack Advisor (⚡ Profiler tab in Lag Inspector ;) — 1% Low FPS, alloc rate, subsystem timings, 60s GC Pause & Stutter diagnostics, companion mod pills, and 1-click Copy Java 25 ZGC Flags.' },
      { tag: 'FIXED', text: 'Fixed SoundEngineMixin resolving SoundInstance volume prior to Sound resolution and eliminated world-entry geometry invalidation stalls.' },
    ]),
    '2026-12-05'
  );

  // 7. Seed Latest Client JAR Release pointing to ../build/libs/StarClient-0.13.jar
  syncJarRelease();
}

export function syncJarRelease() {
  const repoRoot = path.resolve(__dirname, '..', '..');
  const jarPath = path.join(repoRoot, 'build', 'libs', 'StarClient-0.13.jar');
  let fileSize = 0;
  let sha256 = '';
  if (fs.existsSync(jarPath)) {
    const buf = fs.readFileSync(jarPath);
    fileSize = buf.length;
    sha256 = crypto.createHash('sha256').update(buf).digest('hex');
  }

  const existing = db.prepare('SELECT id FROM releases WHERE version = ?').get('v0.18');
  if (!existing) {
    db.prepare('UPDATE releases SET is_latest = 0').run();
    db.prepare(`
      INSERT INTO releases (version, mc_version, loader, java_version, file_name, file_path, file_size, sha256, is_latest, notes)
      VALUES (?, '26.2', 'Fabric 0.19.5+', 'Java 25', 'StarClient-0.18-mc26.2.jar', ?, ?, ?, 1, 'Latest Star Client release featuring 130 modules, Performance Engine 3.0, Dynamic 3D Resolution Scaling, Client Profiler, and Star Coins store sync.')
    `).run('v0.18', jarPath, fileSize, sha256);
  } else if (fileSize > 0) {
    db.prepare('UPDATE releases SET file_path = ?, file_size = ?, sha256 = ? WHERE id = ?').run(jarPath, fileSize, sha256, existing.id);
  }
}
